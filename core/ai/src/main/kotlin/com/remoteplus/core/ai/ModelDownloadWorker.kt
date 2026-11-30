package com.remoteplus.core.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.RoomDeviceRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelDownloadProgress
import com.remoteplus.core.model.ModelMetadata
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object ModelDownloadRuntime {
    val pauseRequested = AtomicBoolean(false)
    val cancelRequested = AtomicBoolean(false)
    val activeStatus = MutableStateFlow<LocalModelStatus?>(null)

    @Volatile
    var repositoryOverride: DeviceRepository? = null

    @Volatile
    var safWorkspaceManager: SafWorkspaceManager? = null
}

/**
 * WorkManager foreground worker (`DATA_SYNC`) executing resumable HTTP Range download +
 * SHA-256 verification for Gemma 4 E2B IT (`.litertlm`), syncing to SAF workspace when linked.
 */
class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val spec = LocalModelSpec.GEMMA_4_E2B_IT
        val modelsDir = File(applicationContext.filesDir, "models").apply { mkdirs() }
        val destinationFile = File(modelsDir, spec.fileName)
        ensureNotificationChannel()

        runCatching {
            setForeground(
                createForegroundInfo(
                    progressText = "Preparing Gemma 4 E2B IT download…",
                    percent = 0,
                    indeterminate = true,
                ),
            )
        }

        val downloader = LocalModelDownloader()
        var lastNotifiedPct = -1

        val transfer = downloader.downloadWithResume(
            spec = spec,
            destinationFile = destinationFile,
            shouldPause = { ModelDownloadRuntime.pauseRequested.get() || isStopped },
            shouldCancel = { ModelDownloadRuntime.cancelRequested.get() },
            onProgress = { progress ->
                ModelDownloadRuntime.activeStatus.value = if (progress.isVerifying) {
                    LocalModelStatus.Verifying(progress)
                } else {
                    LocalModelStatus.Downloading(progress)
                }
                val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
                if (pct != lastNotifiedPct || progress.isVerifying) {
                    lastNotifiedPct = pct
                    val label = if (progress.isVerifying) {
                        "Verifying Gemma 4 E2B IT SHA-256 checksum…"
                    } else {
                        val mbDone = progress.bytesDownloaded / (1024 * 1024)
                        val mbTotal = progress.totalBytes / (1024 * 1024)
                        "Downloading Gemma 4 E2B IT ($pct% · $mbDone/$mbTotal MB)"
                    }
                    runCatching {
                        setForeground(createForegroundInfo(label, pct, progress.isVerifying))
                    }
                }
            },
        )

        return when (transfer) {
            is DownloadTransferResult.Completed -> {
                val meta = ModelMetadata(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    filePath = transfer.file.absolutePath,
                    sizeBytes = transfer.sizeBytes,
                    sha256Hex = transfer.sha256Hex,
                    verifiedAtEpochMs = System.currentTimeMillis(),
                )
                val repo = ModelDownloadRuntime.repositoryOverride
                    ?: RoomDeviceRepository.open(applicationContext)
                repo.saveModelMetadata(meta)
                runCatching {
                    ModelDownloadRuntime.safWorkspaceManager?.copyModelFileToSaf(
                        sourceFile = transfer.file,
                        fileName = spec.fileName,
                        sha256Hex = transfer.sha256Hex,
                    )
                }
                ModelDownloadRuntime.activeStatus.value = LocalModelStatus.Ready(meta)
                Result.success()
            }
            is DownloadTransferResult.Paused -> {
                ModelDownloadRuntime.activeStatus.value = LocalModelStatus.Paused(transfer.progress)
                Result.success()
            }
            is DownloadTransferResult.Cancelled -> {
                ModelDownloadRuntime.activeStatus.value = LocalModelStatus.NotImported
                Result.success()
            }
            is DownloadTransferResult.Failed -> {
                ModelDownloadRuntime.activeStatus.value = LocalModelStatus.Error(
                    message = transfer.message,
                    canRetry = transfer.recoverable,
                )
                Result.failure()
            }
        }
    }

    private fun createForegroundInfo(
        progressText: String,
        percent: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("RemotePlus Local AI Model")
            .setContentText(progressText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, indeterminate)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Local AI Model Downloads",
                        NotificationManager.IMPORTANCE_LOW,
                    ),
                )
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "remoteplus_local_ai_model_download"
        private const val CHANNEL_ID = "remoteplus_ai_download"
        private const val NOTIFICATION_ID = 5042

        fun enqueue(context: Context, replaceExisting: Boolean = false) {
            ModelDownloadRuntime.pauseRequested.set(false)
            ModelDownloadRuntime.cancelRequested.set(false)
            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }

        fun cancelWork(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
