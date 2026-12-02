package com.remoteplus.core.ai

import kotlin.math.ceil
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class AssistantIntentBucket(val label: String) {
    DEVICE_QUERY("DEVICE_QUERY"),
    AC_CONTROL("AC_CONTROL"),
    DEVICE_CONTROL("DEVICE_CONTROL"),
    SCHEDULE_AUTOMATION("SCHEDULE_AUTOMATION"),
    ENERGY_MONITOR("ENERGY_MONITOR"),
    SAFETY_SETTINGS("SAFETY_SETTINGS"),
    PAIRING_CATALOG("PAIRING_CATALOG"),
    GENERAL_CHAT("GENERAL_CHAT"),
}

data class ChatContextTurn(
    val fromUser: Boolean,
    val text: String,
)

data class BoundedPromptResult(
    val formattedPrompt: String,
    val estimatedTotalTokens: Int,
    val includedHistoryCount: Int,
)

@Serializable
data class AiDiagnosticSnapshot(
    val bucket: String,
    val estimatedInputTokens: Int,
    val actualTokenCount: Int? = null,
    val maxNumTokens: Int = AssistantContextBudget.DEFAULT_ENGINE_MAX_TOKENS,
    val prefillTokens: Int? = null,
    val decodeTokens: Int? = null,
    val timeToFirstTokenMs: Long? = null,
    val prefillTokPerSec: Double? = null,
    val decodeTokPerSec: Double? = null,
    val compressedRetryUsed: Boolean = false,
    val lastErrorDetail: String? = null,
    val routeKind: String = "LOCAL_LLM",
    val timestampEpochMs: Long = 0L,
)

object AssistantContextBudget {
    const val DEFAULT_ENGINE_MAX_TOKENS = 4096
    const val FALLBACK_ENGINE_MAX_TOKENS = 2048
    const val SAFE_INPUT_TOKEN_CEILING = 1536
    const val CONVERSATION_RESET_TOKEN_THRESHOLD = 1350

    const val COMPACT_SYSTEM_INSTRUCTION =
        "You are RemotePlus's offline Smart Home & IR assistant. Reply briefly in the user's language (Indonesian or English) without raw JSON. Use provided tools for actions and state IR cannot verify appliance state."

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        return ceil(text.length / 3.1).toInt() + 2
    }

    fun estimatePromptOverheadTokens(
        toolSchemas: List<String>,
        systemInstruction: String = COMPACT_SYSTEM_INSTRUCTION,
    ): Int {
        val totalChars = systemInstruction.length + toolSchemas.sumOf { it.length + 20 }
        return ceil(totalChars / 3.1).toInt() + 16
    }

    fun classifyIntent(prompt: String): AssistantIntentBucket {
        val lower = prompt.lowercase()
        val hasScheduleCue = Regex("""\b(jadwal|jadwalkan|schedule|timer|jam|pukul|besok|tomorrow|every day|setiap hari|tiap hari|countdown|scene|otomatis|smart off|overcharge)\b""")
            .containsMatchIn(lower)
        if (hasScheduleCue) return AssistantIntentBucket.SCHEDULE_AUTOMATION

        val hasSafetyCue = Regex("""\b(child lock|kunci anak|relay|led indicator|clear energy|hapus data energi|pin)\b""")
            .containsMatchIn(lower)
        if (hasSafetyCue) return AssistantIntentBucket.SAFETY_SETTINGS

        val hasPairingCue = Regex("""\b(pair|pairing|profil|profile|ir lab|remote baru|tambah perangkat|add device)\b""")
            .containsMatchIn(lower)
        if (hasPairingCue) return AssistantIntentBucket.PAIRING_CATALOG

        val hasEnergyCue = Regex("""\b(watt|kwh|energi|energy|daya|listrik|biaya|cost|tagihan|power usage|konsumsi)\b""")
            .containsMatchIn(lower)
        if (hasEnergyCue) return AssistantIntentBucket.ENERGY_MONITOR

        val hasAcCue = Regex("""\b(ac|air conditioner|pendingin|suhu|temp|temperature|derajat|cool|dingin|dry|kering|eco|hemat energi|swing|ayun|turbo|quiet|hening|sleep|mode tidur)\b""")
            .containsMatchIn(lower) || lower.contains("°c")
        if (hasAcCue) return AssistantIntentBucket.AC_CONTROL

        val hasDeviceControlCue = Regex("""\b(nyalakan|hidupkan|matikan|turn on|turn off|switch on|switch off|mute|bisukan|volume|channel|saluran|kecerahan|brightness|terang|redup|lampu|lamp|bulb|tv|televisi|pompa|pump|plug|colokan|kipas|fan|heater|pemanas)\b""")
            .containsMatchIn(lower)
        if (hasDeviceControlCue) return AssistantIntentBucket.DEVICE_CONTROL

        val hasQueryCue = Regex("""\b(daftar|list|status|cek|check|cari|find|ruangan|room|device|perangkat|apa saja|saved)\b""")
            .containsMatchIn(lower)
        if (hasQueryCue) return AssistantIntentBucket.DEVICE_QUERY

        return AssistantIntentBucket.GENERAL_CHAT
    }

    fun buildBoundedPrompt(
        userPrompt: String,
        historyTurns: List<ChatContextTurn>,
        systemAndToolsTokens: Int,
        maxInputTokens: Int = SAFE_INPUT_TOKEN_CEILING,
    ): BoundedPromptResult {
        val cleanPrompt = userPrompt.trim()
        val budgetRemaining = (maxInputTokens - systemAndToolsTokens - estimateTokens(cleanPrompt) - 12).coerceAtLeast(0)
        val picked = ArrayDeque<String>()
        var usedHistoryTokens = 0
        for (turn in historyTurns.takeLast(6).asReversed()) {
            val truncated = turn.text.trim().take(220)
            if (truncated.isEmpty()) continue
            val formattedLine = if (turn.fromUser) "User: $truncated" else "Assistant: $truncated"
            val lineTokens = estimateTokens(formattedLine)
            if (picked.isNotEmpty() && usedHistoryTokens + lineTokens > budgetRemaining) break
            if (usedHistoryTokens + lineTokens <= budgetRemaining) {
                picked.addFirst(formattedLine)
                usedHistoryTokens += lineTokens
            } else {
                break
            }
        }
        val formatted = if (picked.isEmpty()) {
            cleanPrompt
        } else {
            buildString {
                append("Recent context:\n")
                picked.forEach { append(it).append('\n') }
                append("Current request: ").append(cleanPrompt)
            }
        }
        return BoundedPromptResult(
            formattedPrompt = formatted,
            estimatedTotalTokens = systemAndToolsTokens + estimateTokens(formatted),
            includedHistoryCount = picked.size,
        )
    }

    fun isContextOverflowError(rawMessage: String?): Boolean {
        if (rawMessage.isNullOrBlank()) return false
        val lower = rawMessage.lowercase()
        return lower.contains("max_num_tokens") ||
            lower.contains("input_tokens") ||
            lower.contains("status code: 3") ||
            lower.contains("ret_check") && lower.contains(">=") ||
            lower.contains("context window") ||
            lower.contains("token limit")
    }

    fun sanitizeErrorForChat(rawMessage: String?, isId: Boolean): String {
        val msg = rawMessage.orEmpty()
        return when {
            isContextOverflowError(msg) -> if (isId) {
                "Percakapan melebihi batas memori AI lokal. Mulai chat baru atau pakai perintah singkat seperti \"nyalakan ac lg\"."
            } else {
                "Conversation exceeded the local AI context budget. Start a new chat or use a direct command like \"turn on AC LG\"."
            }
            msg.contains("UnsatisfiedLinkError", ignoreCase = true) || msg.contains("ABI", ignoreCase = true) -> if (isId) {
                "Runtime AI lokal tidak didukung pada perangkat ini."
            } else {
                "Local AI runtime is unavailable on this device."
            }
            msg.contains("timed out", ignoreCase = true) -> if (isId) {
                "Respons AI lokal melebihi batas waktu. Coba lagi dengan perintah yang lebih singkat."
            } else {
                "Local AI response timed out. Try a shorter command."
            }
            else -> if (isId) {
                "Asisten lokal mengalami kendala memproses permintaan ini. Cek detail di Pengaturan."
            } else {
                "The local assistant could not finish this request. View details in Settings."
            }
        }
    }

    private val diagJson = Json { ignoreUnknownKeys = true }

    fun parseDiagnosticSummary(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        val snap = runCatching { diagJson.decodeFromString<AiDiagnosticSnapshot>(rawJson) }.getOrNull() ?: return null
        return buildString {
            append("${snap.routeKind} · ${snap.bucket} · ")
            append("${snap.actualTokenCount ?: snap.estimatedInputTokens}/${snap.maxNumTokens} tok")
            snap.decodeTokPerSec?.takeIf { it > 0.0 }?.let { tps ->
                append(" · ${"%.1f".format(tps)} tok/s")
            }
            if (snap.compressedRetryUsed) append(" · Compressed retry")
            snap.lastErrorDetail?.takeIf { it.isNotBlank() }?.let { err ->
                append("\nDetail: $err")
            }
        }
    }
}
