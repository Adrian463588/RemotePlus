package com.remoteplus.core.ai

import com.remoteplus.core.model.ModelDownloadProgress
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalModelSpec(
    val modelId: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val expectedSha256: String,
    val sourceRepo: String = DEFAULT_SOURCE_REPO,
    val pinnedRevision: String = DEFAULT_PINNED_REVISION,
    val repoWebUrl: String = DEFAULT_REPO_WEB_URL,
) {
    companion object {
        const val DEFAULT_SOURCE_REPO = "litert-community/gemma-4-E2B-it-litert-lm"
        const val DEFAULT_PINNED_REVISION = "2e12bfd869b2962984f97a1f2a26807316d534cc"
        const val DEFAULT_FILE_NAME = "gemma-4-E2B-it.litertlm"
        const val DEFAULT_EXPECTED_BYTES = 2_588_147_712L
        const val DEFAULT_EXPECTED_SHA256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c"
        const val DEFAULT_REPO_WEB_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm"
        const val DEFAULT_DOWNLOAD_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/2e12bfd869b2962984f97a1f2a26807316d534cc/gemma-4-E2B-it.litertlm"

        val GEMMA_4_E2B_IT = LocalModelSpec(
            modelId = DEFAULT_SOURCE_REPO,
            fileName = DEFAULT_FILE_NAME,
            downloadUrl = DEFAULT_DOWNLOAD_URL,
            expectedBytes = DEFAULT_EXPECTED_BYTES,
            expectedSha256 = DEFAULT_EXPECTED_SHA256,
        )
    }
}

sealed interface DownloadTransferResult {
    data class Completed(
        val file: File,
        val sizeBytes: Long,
        val sha256Hex: String,
    ) : DownloadTransferResult

    data class Paused(val progress: ModelDownloadProgress) : DownloadTransferResult
    data object Cancelled : DownloadTransferResult
    data class Failed(
        val message: String,
        val recoverable: Boolean = true,
    ) : DownloadTransferResult
}

/**
 * Resumable HTTP Range downloader + SHA-256 verifier for verified local LiteRT-LM bundles.
 * Pure JVM + java.net so automated tests verify 200/206/416/corruption/pause behavior offline.
 */
class LocalModelDownloader(
    private val freeSpaceProvider: (File) -> Long = { dir -> dir.usableSpace },
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    suspend fun downloadWithResume(
        spec: LocalModelSpec,
        destinationFile: File,
        shouldPause: () -> Boolean = { false },
        shouldCancel: () -> Boolean = { false },
        onProgress: suspend (ModelDownloadProgress) -> Unit,
    ): DownloadTransferResult = withContext(Dispatchers.IO) {
        val parentDir = destinationFile.parentFile ?: return@withContext DownloadTransferResult.Failed(
            message = "Invalid model directory path.",
            recoverable = false,
        )
        parentDir.mkdirs()
        val partFile = File(parentDir, "${destinationFile.name}.part")

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (existingBytes > spec.expectedBytes) {
            partFile.delete()
            existingBytes = 0L
        }

        // Preflight available storage before opening a multi-gigabyte socket
        val neededBytes = (spec.expectedBytes - existingBytes).coerceAtLeast(0L) + STORAGE_HEADROOM_BYTES
        val usableBytes = freeSpaceProvider(parentDir)
        if (usableBytes < neededBytes) {
            val needGb = String.format("%.2f", neededBytes / (1024.0 * 1024.0 * 1024.0))
            val freeGb = String.format("%.2f", usableBytes / (1024.0 * 1024.0 * 1024.0))
            return@withContext DownloadTransferResult.Failed(
                message = "Insufficient storage: need $needGb GB free (available: $freeGb GB).",
                recoverable = false,
            )
        }

        if (shouldCancel()) {
            partFile.delete()
            return@withContext DownloadTransferResult.Cancelled
        }
        if (shouldPause()) {
            return@withContext DownloadTransferResult.Paused(
                ModelDownloadProgress(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    bytesDownloaded = existingBytes,
                    totalBytes = spec.expectedBytes,
                    isPaused = true,
                ),
            )
        }

        var conn: HttpURLConnection? = null
        try {
            val openResult = openWithRedirects(spec.downloadUrl, existingBytes)
            conn = openResult.connection
            val code = openResult.responseCode
            val resumeAccepted = openResult.resumeAccepted

            when (code) {
                HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> {
                    return@withContext DownloadTransferResult.Failed(
                        message = "Model download rejected by host (HTTP $code). Verify repository license/access.",
                        recoverable = false,
                    )
                }
                416 -> {
                    // Range mismatch: reset partial file and report retryable error cleanly.
                    partFile.delete()
                    return@withContext DownloadTransferResult.Failed(
                        message = "Server range mismatch (HTTP 416). Partial file reset; tap Retry.",
                        recoverable = true,
                    )
                }
                in 200..299 -> Unit
                else -> {
                    return@withContext DownloadTransferResult.Failed(
                        message = "Download server returned HTTP $code.",
                        recoverable = true,
                    )
                }
            }

            if (!resumeAccepted && existingBytes > 0L) {
                partFile.delete()
                existingBytes = 0L
            }

            var downloaded = existingBytes
            val totalExpected = spec.expectedBytes
            val startWindowMs = clockMs()
            var lastEmitMs = startWindowMs
            var lastWindowBytes = downloaded

            onProgress(
                ModelDownloadProgress(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    bytesDownloaded = downloaded,
                    totalBytes = totalExpected,
                ),
            )

            FileOutputStream(partFile, resumeAccepted).use { out ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        if (shouldCancel()) {
                            out.flush()
                            partFile.delete()
                            return@withContext DownloadTransferResult.Cancelled
                        }
                        if (shouldPause()) {
                            out.flush()
                            return@withContext DownloadTransferResult.Paused(
                                ModelDownloadProgress(
                                    modelId = spec.modelId,
                                    fileName = spec.fileName,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalExpected,
                                    isPaused = true,
                                ),
                            )
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        out.write(buffer, 0, read)
                        downloaded += read

                        val now = clockMs()
                        val elapsed = now - lastEmitMs
                        if (elapsed >= PROGRESS_EMIT_INTERVAL_MS || downloaded >= totalExpected) {
                            val bytesDelta = (downloaded - lastWindowBytes).coerceAtLeast(0L)
                            val bps = if (elapsed > 0L) (bytesDelta * 1000L) / elapsed else 0L
                            val eta = if (bps > 0L && totalExpected > downloaded) {
                                (totalExpected - downloaded) / bps
                            } else {
                                -1L
                            }
                            onProgress(
                                ModelDownloadProgress(
                                    modelId = spec.modelId,
                                    fileName = spec.fileName,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalExpected,
                                    bytesPerSecond = bps,
                                    etaSeconds = eta,
                                ),
                            )
                            lastEmitMs = now
                            lastWindowBytes = downloaded
                        }
                    }
                    out.flush()
                }
            }

            if (downloaded != totalExpected) {
                return@withContext DownloadTransferResult.Failed(
                    message = "Incomplete model transfer ($downloaded of $totalExpected bytes). Tap Retry to resume.",
                    recoverable = true,
                )
            }

            onProgress(
                ModelDownloadProgress(
                    modelId = spec.modelId,
                    fileName = spec.fileName,
                    bytesDownloaded = downloaded,
                    totalBytes = totalExpected,
                    isVerifying = true,
                ),
            )

            val actualSha = computeSha256Hex(partFile)
            if (!actualSha.equals(spec.expectedSha256, ignoreCase = true)) {
                partFile.delete()
                return@withContext DownloadTransferResult.Failed(
                    message = "Downloaded bundle failed SHA-256 verification and was discarded.",
                    recoverable = true,
                )
            }

            if (destinationFile.exists()) destinationFile.delete()
            if (!partFile.renameTo(destinationFile)) {
                partFile.copyTo(destinationFile, overwrite = true)
                partFile.delete()
            }

            DownloadTransferResult.Completed(
                file = destinationFile,
                sizeBytes = destinationFile.length(),
                sha256Hex = actualSha,
            )
        } catch (io: IOException) {
            DownloadTransferResult.Failed(
                message = "Network error while downloading model: ${io.message ?: "Connection interrupted"}",
                recoverable = true,
            )
        } finally {
            conn?.disconnect()
        }
    }

    private data class OpenHttpResult(
        val connection: HttpURLConnection,
        val responseCode: Int,
        val resumeAccepted: Boolean,
    )

    private fun openWithRedirects(rawUrl: String, offsetBytes: Long): OpenHttpResult {
        var currentUrl = rawUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "RemotePlus-Android/1.0")
                if (offsetBytes > 0L) {
                    setRequestProperty("Range", "bytes=$offsetBytes-")
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IOException("HTTP redirect ($code) without Location header")
                }
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return OpenHttpResult(
                    connection = conn,
                    responseCode = code,
                    resumeAccepted = offsetBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL,
                )
            }
        }
        throw IOException("Too many HTTP redirects")
    }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val MAX_REDIRECTS = 6
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 45_000
        private const val PROGRESS_EMIT_INTERVAL_MS = 250L
        private const val STORAGE_HEADROOM_BYTES = 64L * 1024L * 1024L

        fun computeSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
