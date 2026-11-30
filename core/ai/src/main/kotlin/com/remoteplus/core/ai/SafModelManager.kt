package com.remoteplus.core.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Abstraction for offline local `.litertlm` lifecycle management so ViewModels can be tested cleanly on JVM.
 */
interface LocalModelController {
    val status: StateFlow<LocalModelStatus>
    suspend fun refreshFromStorage()
    suspend fun importModelFromUri(uri: Uri): LocalModelStatus
    suspend fun removeImportedModel()
}

/**
 * Manages optional offline `.litertlm` model import via Android SAF (`OpenDocument`),
 * validating extension, free space, and SHA-256 digest into private app storage.
 */
class SafModelManager(
    private val context: Context,
    private val repository: DeviceRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LocalModelController {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "models").apply { mkdirs() }
    private val _status = MutableStateFlow<LocalModelStatus>(LocalModelStatus.NotImported)
    override val status: StateFlow<LocalModelStatus> = _status.asStateFlow()

    override suspend fun refreshFromStorage() {
        val meta = repository.getActiveModelMetadata()
        if (meta == null) {
            _status.value = LocalModelStatus.NotImported
            return
        }
        val file = File(meta.filePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            repository.clearModelMetadata()
            _status.value = LocalModelStatus.Error("Previously imported model file is missing from app storage.")
            return
        }
        _status.value = LocalModelStatus.Ready(meta)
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
            _status.value = LocalModelStatus.Error(validationError)
            return@withContext _status.value
        }

        val tempFile = File(modelsDir, "import-staging.tmp")
        val targetFile = File(modelsDir, sanitizeFileName(displayName))
        if (tempFile.exists()) tempFile.delete()

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalCopied = 0L
            _status.value = LocalModelStatus.Importing(bytesCopied = 0L, totalBytes = reportedSize)

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        totalCopied += read
                        _status.value = LocalModelStatus.Importing(totalCopied, reportedSize)
                    }
                    output.fd.sync()
                }
            } ?: run {
                _status.value = LocalModelStatus.Error("Unable to open selected file stream.")
                return@withContext _status.value
            }

            if (totalCopied < MIN_MODEL_BYTES) {
                tempFile.delete()
                _status.value = LocalModelStatus.Error("Selected file is empty or too small to be a .litertlm bundle.")
                return@withContext _status.value
            }

            // Replace previous model files cleanly so only one active bundle consumes disk.
            modelsDir.listFiles()?.forEach { existing ->
                if (existing.absolutePath != tempFile.absolutePath) {
                    existing.delete()
                }
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val metadata = ModelMetadata(
                modelId = GEMMA_4_E2B_MODEL_ID,
                fileName = targetFile.name,
                filePath = targetFile.absolutePath,
                sizeBytes = totalCopied,
                sha256Hex = digest.digest().joinToString("") { "%02x".format(it) },
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
            repository.saveModelMetadata(metadata)
            _status.value = LocalModelStatus.Ready(metadata)
            _status.value
        } catch (cancel: CancellationException) {
            tempFile.delete()
            refreshFromStorage()
            throw cancel
        } catch (ex: Exception) {
            tempFile.delete()
            _status.value = LocalModelStatus.Error(ex.message ?: "Failed to import local model")
            _status.value
        }
    }

    override suspend fun removeImportedModel() = withContext(ioDispatcher) {
        modelsDir.listFiles()?.forEach { it.delete() }
        repository.clearModelMetadata()
        _status.value = LocalModelStatus.NotImported
    }

    companion object {
        const val GEMMA_4_E2B_MODEL_ID = "gemma-4-E2B-it-litert-lm"
        const val HUGGING_FACE_MODEL_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm"
        const val ESTIMATED_DOWNLOAD_NOTICE = "~1.5–2.5 GB · Gemma Terms of Use"
        private const val MIN_MODEL_BYTES = 1_024L
        private const val REQUIRED_HEADROOM_BYTES = 128L * 1024L * 1024L

        internal fun validateCandidateMetadata(
            fileName: String,
            reportedSizeBytes: Long?,
            availableStorageBytes: Long,
        ): String? {
            if (!fileName.lowercase().endsWith(".litertlm")) {
                return "Only .litertlm model bundles are supported."
            }
            if (reportedSizeBytes != null) {
                if (reportedSizeBytes < MIN_MODEL_BYTES) {
                    return "File size ($reportedSizeBytes bytes) is invalid for a local model."
                }
                if (availableStorageBytes < reportedSizeBytes + REQUIRED_HEADROOM_BYTES) {
                    return "Insufficient free internal storage for this model plus 128 MB working headroom."
                }
            }
            return null
        }

        private fun sanitizeFileName(raw: String): String =
            raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "gemma-4-e2b-it.litertlm" }
    }
}
