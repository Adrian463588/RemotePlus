package com.remoteplus.core.ai

import com.remoteplus.core.iot.adapters.LanAddressValidator
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

sealed interface LocalAiServerProbeResult {
    data class Ready(val baseUrl: String, val models: List<String>) : LocalAiServerProbeResult
    data class RejectedHost(val reason: String) : LocalAiServerProbeResult
    data class Unreachable(val reason: String) : LocalAiServerProbeResult
}

/**
 * OpenAI-compatible HTTP client targeting strictly local loopback (`127.0.0.1` / `localhost`)
 * or RFC1918 LAN endpoints (`litert-lm serve` / local Edge Gallery API Server), wired to [RemoteToolExecutor].
 */
class LocalOpenAiServerAiClient(
    private val toolExecutor: RemoteToolExecutor,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = 4_000,
    private val readTimeoutMs: Int = 25_000,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun validateLocalEndpoint(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return "Malformed endpoint URL."
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return "Only http:// or https:// endpoints are permitted."
        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty()) return "Missing server hostname or IP."
        val normalizedHost = if (host.equals("localhost", ignoreCase = true) || host == "::1") "127.0.0.1" else host
        if (!LanAddressValidator.isAllowedLocalHost(normalizedHost)) {
            return "Blocked non-local host '$host'. Only loopback or RFC1918 private LAN addresses are allowed."
        }
        return null
    }

    suspend fun probeServerModels(baseUrl: String): LocalAiServerProbeResult = withContext(ioDispatcher) {
        validateLocalEndpoint(baseUrl)?.let { return@withContext LocalAiServerProbeResult.RejectedHost(it) }
        val normalizedBase = baseUrl.trim().trimEnd('/')
        val modelsUrl = if (normalizedBase.endsWith("/v1")) "$normalizedBase/models" else "$normalizedBase/v1/models"
        runCatching {
            val conn = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@withContext LocalAiServerProbeResult.Unreachable("HTTP $code from local server")
            }
            val obj = json.parseToJsonElement(body).jsonObject
            val ids = (obj["data"] as? JsonArray)?.mapNotNull { el ->
                (el as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull
            }.orEmpty()
            LocalAiServerProbeResult.Ready(normalizedBase, ids)
        }.getOrElse { ex ->
            LocalAiServerProbeResult.Unreachable(ex.message ?: "Unable to connect to $modelsUrl")
        }
    }

    suspend fun ask(
        baseUrl: String,
        modelName: String,
        prompt: String,
    ): AiTurnOutcome = withContext(ioDispatcher) {
        val trimmedPrompt = prompt.trim()
        if (trimmedPrompt.isEmpty()) return@withContext AiTurnOutcome.Failed("Prompt cannot be empty.")
        validateLocalEndpoint(baseUrl)?.let { return@withContext AiTurnOutcome.Failed(it) }

        val normalizedBase = baseUrl.trim().trimEnd('/')
        val chatUrl = if (normalizedBase.endsWith("/v1")) "$normalizedBase/chat/completions" else "$normalizedBase/v1/chat/completions"
        val messages = mutableListOf<JsonObject>(
            buildJsonObject {
                put("role", "system")
                put(
                    "content",
                    "You are RemotePlus local assistant. Use only registered local tools to control IR and Smart IoT devices honestly. Never fabricate state for one-way IR.",
                )
            },
            buildJsonObject {
                put("role", "user")
                put("content", trimmedPrompt)
            },
        )
        val openAiTools = buildOpenAiToolDefinitions()
        val executedTools = ArrayList<ToolExecutionResult>()

        repeat(MAX_TOOL_ROUNDS) {
            val payload = buildJsonObject {
                put("model", modelName.ifBlank { "gemma-4-e2b-it" })
                put("messages", JsonArray(messages))
                put("tools", openAiTools)
                put("tool_choice", "auto")
                put("temperature", 0.2)
            }.toString()

            val responseJson = postJson(chatUrl, payload)
                ?: return@withContext AiTurnOutcome.Failed("Local Edge AI server unreachable at $chatUrl.")
            val choices = (responseJson["choices"] as? JsonArray)?.firstOrNull()?.jsonObject
                ?: return@withContext AiTurnOutcome.Failed("Malformed response from local Edge AI server.")
            val assistantMsg = choices["message"]?.jsonObject
                ?: return@withContext AiTurnOutcome.Failed("Missing assistant message in server response.")
            val toolCalls = assistantMsg["tool_calls"] as? JsonArray
            if (toolCalls.isNullOrEmpty()) {
                val content = assistantMsg["content"]?.jsonPrimitive?.contentOrNull?.trim()
                    .orEmpty()
                    .ifBlank { executedTools.lastOrNull()?.message ?: "Done." }
                return@withContext AiTurnOutcome.Reply(text = content, toolResults = executedTools)
            }

            messages.add(assistantMsg)
            for (tc in toolCalls) {
                val tcObj = tc.jsonObject
                val callId = tcObj["id"]?.jsonPrimitive?.contentOrNull ?: "call_${executedTools.size}"
                val fn = tcObj["function"]?.jsonObject ?: continue
                val fnName = fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawArgs = fn["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}"
                val result = toolExecutor.executeNamedTool(fnName, rawArgs)
                executedTools.add(result)
                messages.add(
                    buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", callId)
                        put("name", fnName)
                        put("content", result.message)
                    },
                )
            }
        }
        AiTurnOutcome.Reply(
            text = executedTools.lastOrNull()?.message ?: "Completed tool calls.",
            toolResults = executedTools,
        )
    }

    private fun buildOpenAiToolDefinitions(): JsonArray = buildJsonArray {
        for (rawSchema in toolExecutor.registeredToolSchemas()) {
            val schemaObj = runCatching { json.parseToJsonElement(rawSchema).jsonObject }.getOrNull() ?: continue
            add(
                buildJsonObject {
                    put("type", "function")
                    put("function", schemaObj)
                },
            )
        }
    }

    private fun postJson(urlStr: String, body: String): JsonObject? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) return null
        json.parseToJsonElement(raw) as? JsonObject
    }.getOrNull()

    companion object {
        private const val MAX_TOOL_ROUNDS = 4
    }
}
