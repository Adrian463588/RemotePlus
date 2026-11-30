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

interface LocalInferenceSession {
    fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit)
    fun sendPrompt(prompt: String): String
    fun sendPromptStreaming(prompt: String): Flow<String> = flow { emit(sendPrompt(prompt)) }
    fun cancelActive()
    fun close()
}

/**
 * Production LiteRT-LM runtime wrapper (`gemma-4-E2B-it-litert-lm`) with bounded init/inference timeouts.
 */
class LiteRtLmInferenceSession : LocalInferenceSession {
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    override fun initialize(
        modelPath: String,
        cacheDir: String,
        toolExecutor: RemoteToolExecutor,
        onTool: (ToolExecutionResult) -> Unit,
    ) {
        close()
        val createdEngine = Engine(
            EngineConfig(
                modelPath = modelPath,
                backend = Backend.CPU(numOfThreads = 4),
                maxNumTokens = 2048,
                cacheDir = cacheDir,
            ),
        )
        createdEngine.initialize()
        val createdConversation = createdEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(SYSTEM_INSTRUCTION),
                tools = toolExecutor.openApiToolProviders(onTool),
                samplerConfig = SamplerConfig(topK = 32, topP = 0.9, temperature = 0.2, seed = 42),
                automaticToolCalling = true,
            ),
        )
        engine = createdEngine
        conversation = createdConversation
    }

    override fun sendPrompt(prompt: String): String {
        val conv = conversation ?: throw IllegalStateException("Conversation not initialized")
        val reply: Message = conv.sendMessage(Message.user(prompt), emptyMap())
        return reply.contents.contents
            .filterIsInstance<Content.Text>()
            .joinToString("\n") { it.text }
            .ifBlank { reply.toString() }
    }

    override fun sendPromptStreaming(prompt: String): Flow<String> = flow {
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
    }

    private companion object {
        const val SYSTEM_INSTRUCTION =
            "You are RemotePlus's offline Smart Home & IR assistant. Respond concisely in the user's language (Indonesian or English) without echoing raw JSON. " +
                "Only discover or control devices, IR profiles, energy, schedules, or Smart Off via the provided tools (find_device, list_devices, get_room_devices, get_device_state, set_device_power, set_ac_temperature, set_ac_mode, set_ac_fan, set_ac_fan_speed, set_ac_swing, set_tv_volume, set_tv_channel, send_ir_command, find_remote_profiles, search_ir_profiles, set_smart_off, start_pairing, get_current_power, get_energy_usage, get_energy_consumption, run_scene, create_schedule, create_automation, set_child_lock). " +
                "Distinguish confirmed IoT readback from one-way IR transmission (SENT_UNVERIFIED). Never bypass App Child Lock."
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

    fun isModelLoaded(): Boolean = activeSession != null && loadedModelPath != null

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

    suspend fun ask(prompt: String): AiTurnOutcome {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return AiTurnOutcome.Failed("Prompt cannot be empty.")
        val session = activeSession
            ?: return AiTurnOutcome.ModelUnavailable("No local Gemma 4 model is currently loaded.")

        synchronized(recordedToolResults) { recordedToolResults.clear() }
        return try {
            val responseText = withTimeoutOrNull(RemoteTimeouts.AI_TOTAL_RESPONSE_MS) {
                withContext(ioDispatcher) {
                    session.sendPrompt(trimmed)
                }
            }
            if (responseText == null) {
                session.cancelActive()
                AiTurnOutcome.TimedOut("Inference timed out after ${RemoteTimeouts.AI_TOTAL_RESPONSE_MS / 1000}s.")
            } else {
                val tools = synchronized(recordedToolResults) { recordedToolResults.toList() }
                AiTurnOutcome.Reply(text = responseText, toolResults = tools)
            }
        } catch (cancel: CancellationException) {
            session.cancelActive()
            throw cancel
        } catch (ex: Exception) {
            AiTurnOutcome.Failed(ex.message ?: "Local inference error")
        }
    }

    fun askStreaming(prompt: String): Flow<AiStreamEvent> = flow {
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
        synchronized(recordedToolResults) { recordedToolResults.clear() }
        var latestText = ""
        try {
            val completed = withTimeoutOrNull(RemoteTimeouts.AI_TOTAL_RESPONSE_MS) {
                session.sendPromptStreaming(trimmed).collect { chunk ->
                    latestText = chunk
                    if (chunk.isNotEmpty()) {
                        emit(AiStreamEvent.Delta(chunk))
                    }
                }
                true
            }
            if (completed == null) {
                session.cancelActive()
                emit(
                    AiStreamEvent.Completed(
                        AiTurnOutcome.TimedOut("Inference timed out after ${RemoteTimeouts.AI_TOTAL_RESPONSE_MS / 1000}s."),
                    ),
                )
            } else {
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
            emit(AiStreamEvent.Completed(AiTurnOutcome.Failed(ex.message ?: "Local inference error")))
        }
    }.flowOn(ioDispatcher)

    fun cancelActive() {
        activeSession?.cancelActive()
    }

    fun unloadModel() {
        activeSession?.close()
        activeSession = null
        loadedModelPath = null
    }
}
