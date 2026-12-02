package com.remoteplus.core.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface AiTurnOutcome {
    data class Reply(
        val text: String,
        val toolResults: List<ToolExecutionResult> = emptyList(),
    ) : AiTurnOutcome
    data class ModelUnavailable(val reason: String) : AiTurnOutcome
    data class TimedOut(val stage: String) : AiTurnOutcome
    data class Failed(val message: String) : AiTurnOutcome
}

sealed interface AiStreamEvent {
    data class Delta(val accumulatedText: String) : AiStreamEvent
    data class Completed(val outcome: AiTurnOutcome) : AiStreamEvent
}

data class AiBenchmarkMetrics(
    val prefillTokens: Int,
    val decodeTokens: Int,
    val timeToFirstTokenMs: Long,
    val prefillTokPerSec: Double,
    val decodeTokPerSec: Double,
)

interface LocalInferenceSession {
    fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit)
    fun prepareTurn(
        bucket: AssistantIntentBucket,
        allowTools: Boolean = true,
        resetConversation: Boolean = false,
    ) {}
    fun sendPrompt(prompt: String): String
    fun sendPromptStreaming(prompt: String): Flow<String> = flow { emit(sendPrompt(prompt)) }
    fun lastTokenCount(): Int? = null
    fun lastBenchmarkMetrics(): AiBenchmarkMetrics? = null
    fun activeMaxNumTokens(): Int = AssistantContextBudget.DEFAULT_ENGINE_MAX_TOKENS
    fun cancelActive()
    fun close()
}

/**
 * Production LiteRT-LM runtime wrapper (`gemma-4-E2B-it-litert-lm`) with bounded init/inference timeouts,
 * intent-scoped tool binding, and automatic context reset/compression recovery.
 */
class LiteRtLmInferenceSession : LocalInferenceSession {
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var boundExecutor: RemoteToolExecutor? = null
    private var boundOnTool: ((ToolExecutionResult) -> Unit)? = null
    private var activeBucket: AssistantIntentBucket? = null
    private var activeAllowTools: Boolean = true
    private var maxTokensInUse: Int = AssistantContextBudget.DEFAULT_ENGINE_MAX_TOKENS

    override fun initialize(
        modelPath: String,
        cacheDir: String,
        toolExecutor: RemoteToolExecutor,
        onTool: (ToolExecutionResult) -> Unit,
    ) {
        close()
        boundExecutor = toolExecutor
        boundOnTool = onTool
        val createdEngine = try {
            maxTokensInUse = AssistantContextBudget.DEFAULT_ENGINE_MAX_TOKENS
            Engine(
                EngineConfig(
                    modelPath = modelPath,
                    backend = Backend.CPU(numOfThreads = 4),
                    maxNumTokens = AssistantContextBudget.DEFAULT_ENGINE_MAX_TOKENS,
                    cacheDir = cacheDir,
                ),
            ).also { it.initialize() }
        } catch (err: UnsatisfiedLinkError) {
            throw err
        } catch (_: RuntimeException) {
            maxTokensInUse = AssistantContextBudget.FALLBACK_ENGINE_MAX_TOKENS
            Engine(
                EngineConfig(
                    modelPath = modelPath,
                    backend = Backend.CPU(numOfThreads = 4),
                    maxNumTokens = AssistantContextBudget.FALLBACK_ENGINE_MAX_TOKENS,
                    cacheDir = cacheDir,
                ),
            ).also { it.initialize() }
        }
        engine = createdEngine
    }

    override fun activeMaxNumTokens(): Int = maxTokensInUse

    override fun prepareTurn(
        bucket: AssistantIntentBucket,
        allowTools: Boolean,
        resetConversation: Boolean,
    ) {
        val currentEngine = engine ?: throw IllegalStateException("Engine not initialized")
        val executor = boundExecutor ?: throw IllegalStateException("Tool executor not bound")
        val onTool = boundOnTool ?: {}
        val currentTokens = runCatching { conversation?.getTokenCount() ?: 0 }.getOrDefault(0)
        val shouldRecreate = conversation == null ||
            conversation?.isAlive == false ||
            resetConversation ||
            activeBucket != bucket ||
            activeAllowTools != allowTools ||
            currentTokens >= AssistantContextBudget.CONVERSATION_RESET_TOKEN_THRESHOLD
        if (!shouldRecreate) return

        try {
            conversation?.close()
        } catch (_: RuntimeException) {
        }
        val tools = if (allowTools) executor.openApiToolProviders(onTool, bucket) else emptyList()
        conversation = currentEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(AssistantContextBudget.COMPACT_SYSTEM_INSTRUCTION),
                tools = tools,
                samplerConfig = SamplerConfig(topK = 32, topP = 0.9, temperature = 0.2, seed = 42),
                automaticToolCalling = allowTools && tools.isNotEmpty(),
            ),
        )
        activeBucket = bucket
        activeAllowTools = allowTools
    }

    override fun sendPrompt(prompt: String): String {
        if (conversation == null || conversation?.isAlive == false) {
            prepareTurn(activeBucket ?: AssistantIntentBucket.GENERAL_CHAT, activeAllowTools, resetConversation = true)
        }
        val conv = conversation ?: throw IllegalStateException("Conversation not initialized")
        val reply: Message = conv.sendMessage(Message.user(prompt), emptyMap())
        return reply.contents.contents
            .filterIsInstance<Content.Text>()
            .joinToString("\n") { it.text }
            .ifBlank { reply.toString() }
    }

    override fun sendPromptStreaming(prompt: String): Flow<String> = flow {
        if (conversation == null || conversation?.isAlive == false) {
            prepareTurn(activeBucket ?: AssistantIntentBucket.GENERAL_CHAT, activeAllowTools, resetConversation = true)
        }
        val conv = conversation ?: throw IllegalStateException("Conversation not initialized")
        val acc = StringBuilder()
        conv.sendMessageAsync(Message.user(prompt), emptyMap()).collect { msg ->
            val piece = msg.contents.contents
                .filterIsInstance<Content.Text>()
                .joinToString("") { it.text }
            if (piece.isNotEmpty()) {
                val accStr = acc.toString()
                if (accStr.isNotEmpty() && piece.startsWith(accStr)) {
                    acc.clear()
                    acc.append(piece)
                } else {
                    acc.append(piece)
                }
                emit(acc.toString())
            }
        }
        if (acc.isEmpty()) {
            emit("")
        }
    }

    override fun lastTokenCount(): Int? = runCatching { conversation?.getTokenCount() }.getOrNull()

    @OptIn(com.google.ai.edge.litertlm.ExperimentalApi::class)
    override fun lastBenchmarkMetrics(): AiBenchmarkMetrics? = runCatching {
        val b = conversation?.getBenchmarkInfo() ?: return@runCatching null
        AiBenchmarkMetrics(
            prefillTokens = b.lastPrefillTokenCount,
            decodeTokens = b.lastDecodeTokenCount,
            timeToFirstTokenMs = (b.timeToFirstTokenInSecond * 1000.0).toLong(),
            prefillTokPerSec = b.lastPrefillTokensPerSecond,
            decodeTokPerSec = b.lastDecodeTokensPerSecond,
        )
    }.getOrNull()

    override fun cancelActive() {
        try {
            conversation?.cancelProcess()
        } catch (_: RuntimeException) {
            // Best-effort abort.
        }
    }

    override fun close() {
        try {
            conversation?.close()
        } catch (_: RuntimeException) {
        }
        try {
            engine?.close()
        } catch (_: RuntimeException) {
        }
        conversation = null
        engine = null
        activeBucket = null
    }
}

class LiteRtAiEngine(
    private val cacheDir: String,
    private val toolExecutor: RemoteToolExecutor,
    private val sessionFactory: () -> LocalInferenceSession = ::LiteRtLmInferenceSession,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private var activeSession: LocalInferenceSession? = null
    private var loadedModelPath: String? = null
    private val recordedToolResults = mutableListOf<ToolExecutionResult>()
    @Volatile
    private var lastDiagnosticSnapshot: AiDiagnosticSnapshot? = null

    fun isModelLoaded(): Boolean = activeSession != null && loadedModelPath != null

    fun latestDiagnostic(): AiDiagnosticSnapshot? = lastDiagnosticSnapshot

    suspend fun loadModel(metadata: ModelMetadata): AiTurnOutcome = withContext(ioDispatcher) {
        if (loadedModelPath == metadata.filePath && activeSession != null) {
            return@withContext AiTurnOutcome.Reply("Model ${metadata.fileName} is loaded and ready.")
        }
        unloadModel()
        val session = sessionFactory()
        val ok = withTimeoutOrNull(RemoteTimeouts.MODEL_INIT_MS) {
            try {
                session.initialize(
                    modelPath = metadata.filePath,
                    cacheDir = cacheDir,
                    toolExecutor = toolExecutor,
                    onTool = { result -> synchronized(recordedToolResults) { recordedToolResults.add(result) } },
                )
                true
            } catch (ex: UnsatisfiedLinkError) {
                throw IllegalStateException("LiteRT native runtime unavailable on this ABI", ex)
            }
        }
        when (ok) {
            null -> {
                session.close()
                AiTurnOutcome.TimedOut("Model initialization exceeded ${RemoteTimeouts.MODEL_INIT_MS / 1000}s.")
            }
            true -> {
                activeSession = session
                loadedModelPath = metadata.filePath
                AiTurnOutcome.Reply("Loaded ${metadata.fileName}.")
            }
            else -> {
                session.close()
                AiTurnOutcome.Failed("Failed to initialize model.")
            }
        }
    }

    suspend fun ask(
        prompt: String,
        history: List<ChatContextTurn> = emptyList(),
        allowTools: Boolean = true,
        isIdLanguage: Boolean = true,
    ): AiTurnOutcome {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return AiTurnOutcome.Failed("Prompt cannot be empty.")
        val session = activeSession
            ?: return AiTurnOutcome.ModelUnavailable("No local Gemma 4 model is currently loaded.")

        val bucket = if (!allowTools) AssistantIntentBucket.GENERAL_CHAT else AssistantContextBudget.classifyIntent(trimmed)
        val schemas = if (allowTools) toolExecutor.toolSchemasForBucket(bucket) else emptyList()
        val overhead = AssistantContextBudget.estimatePromptOverheadTokens(schemas)
        val maxCeiling = minOf(AssistantContextBudget.SAFE_INPUT_TOKEN_CEILING, (session.activeMaxNumTokens() * 3) / 4)
        val bounded = AssistantContextBudget.buildBoundedPrompt(trimmed, history, overhead, maxCeiling)

        synchronized(recordedToolResults) { recordedToolResults.clear() }
        var compressedRetry = false
        return try {
            val responseText = withTimeoutOrNull(RemoteTimeouts.AI_TOTAL_RESPONSE_MS) {
                withContext(ioDispatcher) {
                    try {
                        session.prepareTurn(bucket = bucket, allowTools = allowTools, resetConversation = false)
                        session.sendPrompt(bounded.formattedPrompt)
                    } catch (ex: Exception) {
                        if (ex is CancellationException || !AssistantContextBudget.isContextOverflowError(ex.message)) {
                            throw ex
                        }
                        compressedRetry = true
                        synchronized(recordedToolResults) { recordedToolResults.clear() }
                        session.prepareTurn(bucket = bucket, allowTools = allowTools, resetConversation = true)
                        session.sendPrompt(trimmed)
                    }
                }
            }
            if (responseText == null) {
                session.cancelActive()
                recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, "Timed out")
                AiTurnOutcome.TimedOut("Inference timed out after ${RemoteTimeouts.AI_TOTAL_RESPONSE_MS / 1000}s.")
            } else {
                recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, null)
                val tools = synchronized(recordedToolResults) { recordedToolResults.toList() }
                AiTurnOutcome.Reply(text = responseText, toolResults = tools)
            }
        } catch (cancel: CancellationException) {
            session.cancelActive()
            throw cancel
        } catch (ex: Exception) {
            recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, ex.message)
            AiTurnOutcome.Failed(AssistantContextBudget.sanitizeErrorForChat(ex.message, isIdLanguage))
        }
    }

    fun askStreaming(
        prompt: String,
        history: List<ChatContextTurn> = emptyList(),
        allowTools: Boolean = true,
        isIdLanguage: Boolean = true,
    ): Flow<AiStreamEvent> = flow {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            emit(AiStreamEvent.Completed(AiTurnOutcome.Failed("Prompt cannot be empty.")))
            return@flow
        }
        val session = activeSession
        if (session == null) {
            emit(AiStreamEvent.Completed(AiTurnOutcome.ModelUnavailable("No local Gemma 4 model is currently loaded.")))
            return@flow
        }
        val bucket = if (!allowTools) AssistantIntentBucket.GENERAL_CHAT else AssistantContextBudget.classifyIntent(trimmed)
        val schemas = if (allowTools) toolExecutor.toolSchemasForBucket(bucket) else emptyList()
        val overhead = AssistantContextBudget.estimatePromptOverheadTokens(schemas)
        val maxCeiling = minOf(AssistantContextBudget.SAFE_INPUT_TOKEN_CEILING, (session.activeMaxNumTokens() * 3) / 4)
        val bounded = AssistantContextBudget.buildBoundedPrompt(trimmed, history, overhead, maxCeiling)

        synchronized(recordedToolResults) { recordedToolResults.clear() }
        var latestText = ""
        var compressedRetry = false
        try {
            val completed = withTimeoutOrNull(RemoteTimeouts.AI_TOTAL_RESPONSE_MS) {
                try {
                    session.prepareTurn(bucket = bucket, allowTools = allowTools, resetConversation = false)
                    session.sendPromptStreaming(bounded.formattedPrompt).collect { chunk ->
                        latestText = chunk
                        if (chunk.isNotEmpty()) {
                            emit(AiStreamEvent.Delta(chunk))
                        }
                    }
                } catch (ex: Exception) {
                    if (ex is CancellationException || !AssistantContextBudget.isContextOverflowError(ex.message)) {
                        throw ex
                    }
                    compressedRetry = true
                    latestText = ""
                    synchronized(recordedToolResults) { recordedToolResults.clear() }
                    session.prepareTurn(bucket = bucket, allowTools = allowTools, resetConversation = true)
                    session.sendPromptStreaming(trimmed).collect { chunk ->
                        latestText = chunk
                        if (chunk.isNotEmpty()) {
                            emit(AiStreamEvent.Delta(chunk))
                        }
                    }
                }
                true
            }
            if (completed == null) {
                session.cancelActive()
                recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, "Timed out")
                emit(
                    AiStreamEvent.Completed(
                        AiTurnOutcome.TimedOut("Inference timed out after ${RemoteTimeouts.AI_TOTAL_RESPONSE_MS / 1000}s."),
                    ),
                )
            } else {
                recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, null)
                val tools = synchronized(recordedToolResults) { recordedToolResults.toList() }
                val finalText = latestText.ifBlank {
                    tools.lastOrNull()?.message ?: "Done."
                }
                emit(AiStreamEvent.Completed(AiTurnOutcome.Reply(text = finalText, toolResults = tools)))
            }
        } catch (cancel: CancellationException) {
            session.cancelActive()
            throw cancel
        } catch (ex: Exception) {
            recordDiagnostic(session, bucket, bounded.estimatedTotalTokens, compressedRetry, ex.message)
            emit(AiStreamEvent.Completed(AiTurnOutcome.Failed(AssistantContextBudget.sanitizeErrorForChat(ex.message, isIdLanguage))))
        }
    }.flowOn(ioDispatcher)

    private fun recordDiagnostic(
        session: LocalInferenceSession,
        bucket: AssistantIntentBucket,
        estimatedTokens: Int,
        compressedRetry: Boolean,
        errorDetail: String?,
    ) {
        val bench = session.lastBenchmarkMetrics()
        lastDiagnosticSnapshot = AiDiagnosticSnapshot(
            bucket = bucket.name,
            estimatedInputTokens = estimatedTokens,
            actualTokenCount = session.lastTokenCount(),
            maxNumTokens = session.activeMaxNumTokens(),
            prefillTokens = bench?.prefillTokens,
            decodeTokens = bench?.decodeTokens,
            timeToFirstTokenMs = bench?.timeToFirstTokenMs,
            prefillTokPerSec = bench?.prefillTokPerSec,
            decodeTokPerSec = bench?.decodeTokPerSec,
            compressedRetryUsed = compressedRetry,
            lastErrorDetail = errorDetail,
            routeKind = "LOCAL_LLM",
            timestampEpochMs = System.currentTimeMillis(),
        )
    }

    fun cancelActive() {
        activeSession?.cancelActive()
    }

    fun unloadModel() {
        activeSession?.close()
        activeSession = null
        loadedModelPath = null
    }
}
