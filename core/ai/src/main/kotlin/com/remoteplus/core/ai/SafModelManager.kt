package com.remoteplus.core.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelDownloadProgress
import com.remoteplus.core.model.ModelMetadata
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface LocalModelController {
    val status: StateFlow<LocalModelStatus>
    val discoveredModels: StateFlow<List<ModelMetadata>> get() = MutableStateFlow(emptyList())
    suspend fun refreshFromStorage()
    suspend fun importModelFromUri(uri: Uri): LocalModelStatus
    suspend fun selectModel(fileName: String): LocalModelStatus = status.value
    suspend fun removeImportedModel()
    suspend fun startModelDownload() {}
    suspend fun pauseModelDownload() {}
    suspend fun resumeModelDownload() {}
    suspend fun cancelModelDownload() {}
    suspend fun retryModelDownload() {}
}

/**
 * Manages local `.litertlm` model lifecycle:
 * 1) One-click resumable WorkManager download (Gemma 4 E2B IT, verified SHA-256),
 * 2) Auto-discovery in app-private storage or configured SAF `RemotePlus/models/` folder,
 * 3) Optional manual SAF import (`OpenDocument`) for external/custom `.litertlm` bundles.
 */
class SafModelManager(
    private val context: Context,
    private val repository: DeviceRepository,
    private val safWorkspaceManager: SafWorkspaceManager? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LocalModelController {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "models").apply { mkdirs() }
    private val mutableStatus = MutableStateFlow<LocalModelStatus>(LocalModelStatus.NotImported)
    override val status: StateFlow<LocalModelStatus> = mutableStatus.asStateFlow()
    private val mutableDiscoveredModels = MutableStateFlow<List<ModelMetadata>>(emptyList())
    override val discoveredModels: StateFlow<List<ModelMetadata>> = mutableDiscoveredModels.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    init {
        ModelDownloadRuntime.repositoryOverride = repository
        ModelDownloadRuntime.safWorkspaceManager = safWorkspaceManager
        scope.launch {
            ModelDownloadRuntime.activeStatus.collect { active ->
                if (active != null) {
                    mutableStatus.value = active
                }
            }
        }
    }

    override suspend fun refreshFromStorage() = withContext(ioDispatcher) {
        val currentRuntime = ModelDownloadRuntime.activeStatus.value
        if (currentRuntime is LocalModelStatus.Downloading || currentRuntime is LocalModelStatus.Verifying) {
            mutableStatus.value = currentRuntime
            return@withContext
        }

        // 1. Enumerate all valid local + SAF `.litertlm` models (preserving user choices & Edge Gallery exports)
        val localFiles = modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) && it.length() > MIN_MODEL_BYTES }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        val safDocs = safWorkspaceManager?.listModelsInSaf().orEmpty()
        val combinedList = buildList {
            localFiles.forEach { file ->
                add(
                    ModelMetadata(
                        modelId = inferModelId(file.name),
                        fileName = file.name,
                        filePath = file.absolutePath,
                        sizeBytes = file.length(),
                        sha256Hex = "",
                        verifiedAtEpochMs = file.lastModified(),
                    ),
                )
            }
            safDocs.forEach { doc ->
                if (none { it.fileName.equals(doc.fileName, ignoreCase = true) }) {
                    add(
                        ModelMetadata(
                            modelId = inferModelId(doc.fileName) + " (${doc.sourceLabel})",
                            fileName = doc.fileName,
                            filePath = doc.uri.toString(),
                            sizeBytes = doc.sizeBytes,
                            sha256Hex = "",
                            verifiedAtEpochMs = 0L,
                        ),
                    )
                }
            }
        }
        mutableDiscoveredModels.value = combinedList

        // 2. Registered active metadata & existing private runtime file
        val meta = repository.getActiveModelMetadata()
        if (meta != null) {
            val file = File(meta.filePath)
            if (file.exists() && file.isFile && file.length() > MIN_MODEL_BYTES) {
                mutableStatus.value = LocalModelStatus.Ready(meta)
                return@withContext
            }
            repository.clearModelMetadata()
        }

        // 3. Auto-activate verified private bundle (Gemma 4 or any discovered local `.litertlm`)
        val spec = LocalModelSpec.GEMMA_4_E2B_IT
        val localCanonical = File(modelsDir, spec.fileName)
        if (localCanonical.exists() && localCanonical.isFile && localCanonical.length() == spec.expectedBytes) {
            val sha = LocalModelDownloader.computeSha256Hex(localCanonical)
            if (sha.equals(spec.expectedSha256, ignoreCase = true)) {
                val discovered = ModelMetadata(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    filePath = localCanonical.absolutePath,
                    sizeBytes = localCanonical.length(),
                    sha256Hex = sha,
                    verifiedAtEpochMs = System.currentTimeMillis(),
                )
                repository.saveModelMetadata(discovered)
                mutableStatus.value = LocalModelStatus.Ready(discovered)
                return@withContext
            }
        }
        val firstLocal = localFiles.firstOrNull()
        if (firstLocal != null) {
            val sha = LocalModelDownloader.computeSha256Hex(firstLocal)
            val discovered = ModelMetadata(
                modelId = inferModelId(firstLocal.name),
                fileName = firstLocal.name,
                filePath = firstLocal.absolutePath,
                sizeBytes = firstLocal.length(),
                sha256Hex = sha,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
            repository.saveModelMetadata(discovered)
            mutableStatus.value = LocalModelStatus.Ready(discovered)
            return@withContext
        }

        // 4. Auto-discover valid bundle in configured SAF `RemotePlus/models/` or external SAF / Edge Gallery folder
        val safModel = safDocs.firstOrNull { it.fileName.equals(spec.fileName, ignoreCase = true) } ?: safDocs.firstOrNull()
        if (safModel != null && safModel.sizeBytes > MIN_MODEL_BYTES) {
            syncSafModelIntoPrivate(safModel)?.let { synced ->
                mutableStatus.value = LocalModelStatus.Ready(synced)
                return@withContext
            }
        }

        // 4. Discover paused partial file for instant Resume state
        val partFile = File(modelsDir, "${spec.fileName}.part")
        if (partFile.exists() && partFile.length() > 0L && partFile.length() < spec.expectedBytes) {
            mutableStatus.value = LocalModelStatus.Paused(
                ModelDownloadProgress(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    bytesDownloaded = partFile.length(),
                    totalBytes = spec.expectedBytes,
                    isPaused = true,
                ),
            )
            return@withContext
        }

        mutableStatus.value = if (meta != null) {
            LocalModelStatus.Error("Previously imported model file is missing from storage.", canRetry = true)
        } else {
            LocalModelStatus.NotImported
        }
    }

    override suspend fun startModelDownload() {
        val spec = LocalModelSpec.GEMMA_4_E2B_IT
        val partBytes = File(modelsDir, "${spec.fileName}.part").takeIf { it.exists() }?.length() ?: 0L
        val initial = ModelDownloadProgress(
            modelId = spec.modelId,
            fileName = spec.fileName,
            bytesDownloaded = partBytes,
            totalBytes = spec.expectedBytes,
        )
        ModelDownloadRuntime.activeStatus.value = LocalModelStatus.Downloading(initial)
        mutableStatus.value = LocalModelStatus.Downloading(initial)
        ModelDownloadWorker.enqueue(appContext, replaceExisting = false)
    }

    override suspend fun pauseModelDownload() {
        ModelDownloadRuntime.pauseRequested.set(true)
        ModelDownloadWorker.cancelWork(appContext)
        val current = (mutableStatus.value as? LocalModelStatus.Downloading)?.progress ?: return
        val paused = LocalModelStatus.Paused(current.copy(isPaused = true, bytesPerSecond = 0L, etaSeconds = -1L))
        ModelDownloadRuntime.activeStatus.value = paused
        mutableStatus.value = paused
    }

    override suspend fun resumeModelDownload() {
        startModelDownload()
    }

    override suspend fun cancelModelDownload() = withContext(ioDispatcher) {
        ModelDownloadRuntime.cancelRequested.set(true)
        ModelDownloadWorker.cancelWork(appContext)
        File(modelsDir, "${LocalModelSpec.DEFAULT_FILE_NAME}.part").delete()
        ModelDownloadRuntime.activeStatus.value = LocalModelStatus.NotImported
        mutableStatus.value = LocalModelStatus.NotImported
    }

    override suspend fun retryModelDownload() {
        ModelDownloadRuntime.activeStatus.value = null
        ModelDownloadWorker.enqueue(appContext, replaceExisting = true)
    }

    override suspend fun importModelFromUri(uri: Uri): LocalModelStatus = withContext(ioDispatcher) {
        try {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // One-shot read grants still allow safe copy to private storage.
        }

        val doc = DocumentFile.fromSingleUri(appContext, uri)
        val displayName = doc?.name?.trim().orEmpty().ifEmpty { uri.lastPathSegment ?: "model.litertlm" }
        val reportedSize = doc?.length()?.takeIf { it > 0L }

        val validationError = validateCandidateMetadata(
            fileName = displayName,
            reportedSizeBytes = reportedSize,
            availableStorageBytes = StatFs(modelsDir.absolutePath).availableBytes,
        )
        if (validationError != null) {
            mutableStatus.value = LocalModelStatus.Error(validationError)
            return@withContext mutableStatus.value
        }

        val sanitizedName = File(displayName).name
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifEmpty { "model.litertlm" }
        val destFile = File(modelsDir, sanitizedName)
        val tmpFile = File(modelsDir, "$sanitizedName.tmp")

        mutableStatus.value = LocalModelStatus.Importing(bytesCopied = 0L, totalBytes = reportedSize)

        return@withContext try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalCopied = 0L
            val input = appContext.contentResolver.openInputStream(uri)
            if (input == null) {
                mutableStatus.value = LocalModelStatus.Error("Unable to open selected file stream.")
                return@withContext mutableStatus.value
            }
            input.use { stream ->
                FileOutputStream(tmpFile).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalCopied += read
                        if (totalCopied % (2 * 1024 * 1024) == 0L) {
                            mutableStatus.value = LocalModelStatus.Importing(totalCopied, reportedSize)
                        }
                    }
                    out.flush()
                }
            }

            if (totalCopied < MIN_MODEL_BYTES) {
                tmpFile.delete()
                mutableStatus.value = LocalModelStatus.Error("Selected file is empty or too small to be a .litertlm bundle.")
                return@withContext mutableStatus.value
            }

            // Keep sibling imported `.litertlm` files so user can switch between Gemma 4 / Gemma 3n / Qwen models.
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }

            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
            val metadata = ModelMetadata(
                modelId = inferModelId(sanitizedName),
                fileName = sanitizedName,
                filePath = destFile.absolutePath,
                sizeBytes = totalCopied,
                sha256Hex = shaHex,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
            repository.saveModelMetadata(metadata)
            runCatching {
                safWorkspaceManager?.copyModelFileToSaf(destFile, sanitizedName, shaHex)
            }
            ModelDownloadRuntime.activeStatus.value = LocalModelStatus.Ready(metadata)
            mutableStatus.value = LocalModelStatus.Ready(metadata)
            refreshFromStorage()
            mutableStatus.value
        } catch (ex: Exception) {
            tmpFile.delete()
            mutableStatus.value = LocalModelStatus.Error("SAF import failed: ${ex.message ?: "I/O error"}", canRetry = true)
            mutableStatus.value
        }
    }

    override suspend fun selectModel(fileName: String): LocalModelStatus = withContext(ioDispatcher) {
        val localFile = File(modelsDir, fileName)
        if (localFile.exists() && localFile.isFile && localFile.length() > MIN_MODEL_BYTES) {
            val sha = LocalModelDownloader.computeSha256Hex(localFile)
            val meta = ModelMetadata(
                modelId = inferModelId(localFile.name),
                fileName = localFile.name,
                filePath = localFile.absolutePath,
                sizeBytes = localFile.length(),
                sha256Hex = sha,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
            repository.saveModelMetadata(meta)
            mutableStatus.value = LocalModelStatus.Ready(meta)
            return@withContext mutableStatus.value
        }
        val safDoc = safWorkspaceManager?.listModelsInSaf()?.firstOrNull {
            it.fileName.equals(fileName, ignoreCase = true)
        }
        if (safDoc != null) {
            val synced = syncSafModelIntoPrivate(safDoc)
            if (synced != null) {
                mutableStatus.value = LocalModelStatus.Ready(synced)
                refreshFromStorage()
                return@withContext mutableStatus.value
            }
        }
        LocalModelStatus.Error("Model '$fileName' not found in private or SAF storage.")
    }

    private suspend fun syncSafModelIntoPrivate(safModel: com.remoteplus.core.database.SafModelDocument): ModelMetadata? {
        val spec = LocalModelSpec.GEMMA_4_E2B_IT
        val usable = runCatching { StatFs(modelsDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        if (usable < safModel.sizeBytes + REQUIRED_HEADROOM_BYTES) return null
        mutableStatus.value = LocalModelStatus.Importing(0L, safModel.sizeBytes)
        val dest = File(modelsDir, safModel.fileName)
        val tmp = File(modelsDir, "${safModel.fileName}.safsync")
        val synced = runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            safWorkspaceManager?.openModelInputStream(safModel.uri)?.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        copied += n
                        if (copied % (2 * 1024 * 1024) == 0L) {
                            mutableStatus.value = LocalModelStatus.Importing(copied, safModel.sizeBytes)
                        }
                    }
                    out.flush()
                }
            } ?: return@runCatching null
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            if (safModel.fileName == spec.fileName && (!sha.equals(spec.expectedSha256, ignoreCase = true) || copied != spec.expectedBytes)) {
                tmp.delete()
                return@runCatching null
            }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            ModelMetadata(
                modelId = inferModelId(safModel.fileName),
                fileName = safModel.fileName,
                filePath = dest.absolutePath,
                sizeBytes = dest.length(),
                sha256Hex = sha,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
        }.getOrNull()
        if (synced != null) repository.saveModelMetadata(synced)
        return synced
    }

    override suspend fun removeImportedModel() = withContext(ioDispatcher) {
        ModelDownloadRuntime.cancelRequested.set(true)
        ModelDownloadWorker.cancelWork(appContext)
        modelsDir.listFiles()?.forEach { it.delete() }
        repository.clearModelMetadata()
        ModelDownloadRuntime.activeStatus.value = LocalModelStatus.NotImported
        mutableStatus.value = LocalModelStatus.NotImported
    }

    companion object {
        const val GEMMA_4_E2B_MODEL_ID = LocalModelSpec.DEFAULT_SOURCE_REPO
        const val HUGGING_FACE_MODEL_URL = LocalModelSpec.DEFAULT_REPO_WEB_URL
        const val ESTIMATED_DOWNLOAD_NOTICE = "~2.41 GB · Apache-2.0 / Gemma Terms"
        private const val MIN_MODEL_BYTES = 1_024L
        private const val REQUIRED_HEADROOM_BYTES = 128L * 1024L * 1024L

        internal fun inferModelId(fileName: String): String {
            val lower = fileName.lowercase()
            return when {
                lower.contains("gemma-4") -> GEMMA_4_E2B_MODEL_ID
                lower.contains("gemma-3n") || lower.contains("gemma3n") -> "google/gemma-3n-litertlm"
                lower.contains("qwen") -> "qwen/qwen-litertlm"
                else -> "custom/${fileName.substringBeforeLast('.')}"
            }
        }

        internal fun validateCandidateMetadata(
            fileName: String,
            reportedSizeBytes: Long?,
            availableStorageBytes: Long,
        ): String? {
            if (!fileName.lowercase().endsWith(".litertlm")) {
                return "Unsupported file format '$fileName'. Select a '.litertlm' bundle."
            }
            if (reportedSizeBytes != null && reportedSizeBytes < MIN_MODEL_BYTES) {
                return "File '$fileName' appears corrupted or empty ($reportedSizeBytes bytes)."
            }
            val needed = (reportedSizeBytes ?: 0L) + REQUIRED_HEADROOM_BYTES
            if (reportedSizeBytes != null && availableStorageBytes < needed) {
                return "Insufficient device storage to import '$fileName' into app storage."
            }
            return null
        }
    }
}
