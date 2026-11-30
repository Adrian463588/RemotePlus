package com.remoteplus.core.model

enum class WorkspaceStorageMode {
    APP_PRIVATE_ONLY,
    SAF_CONNECTED,
    SAF_PERMISSION_MISSING,
}

data class WorkspaceStorageStatus(
    val mode: WorkspaceStorageMode = WorkspaceStorageMode.APP_PRIVATE_ONLY,
    val treeUri: String? = null,
    val displayPath: String = "App-private storage",
    val subfolderReady: Boolean = false,
    val lastSyncedAtEpochMs: Long = 0L,
    val lastRestoreSummary: String = "",
    val warningMessage: String? = null,
)

data class ModelDownloadProgress(
    val modelId: String,
    val fileName: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long = -1L,
    val isPaused: Boolean = false,
    val isVerifying: Boolean = false,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) {
            (bytesDownloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class AiChatSession(
    val id: Long = 0L,
    val title: String = "Assistant Session",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

data class AiStoredMessage(
    val id: Long = 0L,
    val sessionId: Long,
    val fromUser: Boolean,
    val text: String,
    val toolResultsJson: String = "[]",
    val originPrompt: String = "",
    val timestampEpochMs: Long = 0L,
)
