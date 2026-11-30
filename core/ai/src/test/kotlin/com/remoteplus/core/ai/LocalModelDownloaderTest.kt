package com.remoteplus.core.ai

import com.remoteplus.core.model.ModelDownloadProgress
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalModelDownloaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `downloads full model and verifies exact bytes and sha256`() = runTest {
        val payload = ByteArray(128 * 1024) { (it % 251).toByte() }
        val expectedSha = sha256(payload)
        val server = startRangeServer(payload, supportsRanges = true)
        try {
            val dir = tempFolder.newFolder("models")
            val target = File(dir, "gemma-4-E2B-it.litertlm")
            val progressEvents = mutableListOf<ModelDownloadProgress>()
            val downloader = LocalModelDownloader(freeSpaceProvider = { 10L * 1024 * 1024 * 1024 })
            val result = downloader.downloadWithResume(
                spec = LocalModelSpec(
                    modelId = "gemma-test",
                    fileName = target.name,
                    downloadUrl = "http://127.0.0.1:${server.port}/model.litertlm",
                    expectedBytes = payload.size.toLong(),
                    expectedSha256 = expectedSha,
                ),
                destinationFile = target,
                onProgress = { progressEvents += it },
            )

            assertTrue("Expected Completed, got $result", result is DownloadTransferResult.Completed)
            assertTrue(target.exists())
            assertArrayEquals(payload, target.readBytes())
            assertTrue(progressEvents.any { it.isVerifying })
            assertEquals(payload.size.toLong(), progressEvents.last().bytesDownloaded)
        } finally {
            server.close()
        }
    }

    @Test
    fun `resumes from existing part file using http range 206`() = runTest {
        val payload = ByteArray(96 * 1024) { ((it * 7) % 253).toByte() }
        val expectedSha = sha256(payload)
        val server = startRangeServer(payload, supportsRanges = true)
        try {
            val dir = tempFolder.newFolder("models-resume")
            val target = File(dir, "gemma-4-E2B-it.litertlm")
            val part = File(dir, "gemma-4-E2B-it.litertlm.part")
            part.writeBytes(payload.copyOfRange(0, 32 * 1024))

            val downloader = LocalModelDownloader(freeSpaceProvider = { 5L * 1024 * 1024 * 1024 })
            val result = downloader.downloadWithResume(
                spec = LocalModelSpec(
                    modelId = "gemma-test",
                    fileName = target.name,
                    downloadUrl = "http://127.0.0.1:${server.port}/model.litertlm",
                    expectedBytes = payload.size.toLong(),
                    expectedSha256 = expectedSha,
                ),
                destinationFile = target,
                onProgress = {},
            )

            assertTrue("Expected Completed, got $result", result is DownloadTransferResult.Completed)
            assertArrayEquals(payload, target.readBytes())
            assertFalse(part.exists())
        } finally {
            server.close()
        }
    }

    @Test
    fun `rejects checksum mismatch, insufficient space, and pause keeps part file`() = runTest {
        val payload = ByteArray(64 * 1024) { 0x42 }
        val server = startRangeServer(payload, supportsRanges = true)
        try {
            val dir = tempFolder.newFolder("models-fail")
            val target = File(dir, "gemma-4-E2B-it.litertlm")

            val lowSpace = LocalModelDownloader(freeSpaceProvider = { 16L * 1024 })
            val spaceRes = lowSpace.downloadWithResume(
                spec = LocalModelSpec(
                    modelId = "gemma-test",
                    fileName = target.name,
                    downloadUrl = "http://127.0.0.1:${server.port}/model.litertlm",
                    expectedBytes = payload.size.toLong(),
                    expectedSha256 = sha256(payload),
                ),
                destinationFile = target,
                onProgress = {},
            )
            assertTrue(spaceRes is DownloadTransferResult.Failed)

            val downloader = LocalModelDownloader(freeSpaceProvider = { 5L * 1024 * 1024 * 1024 })
            val badHashRes = downloader.downloadWithResume(
                spec = LocalModelSpec(
                    modelId = "gemma-test",
                    fileName = target.name,
                    downloadUrl = "http://127.0.0.1:${server.port}/model.litertlm",
                    expectedBytes = payload.size.toLong(),
                    expectedSha256 = "0".repeat(64),
                ),
                destinationFile = target,
                onProgress = {},
            )
            assertTrue(badHashRes is DownloadTransferResult.Failed)
            assertFalse(target.exists())

            val pauseTarget = File(dir, "pause.litertlm")
            val pausePart = File(dir, "pause.litertlm.part")
            pausePart.writeBytes(payload.copyOfRange(0, 1024))
            val pauseRes = downloader.downloadWithResume(
                spec = LocalModelSpec(
                    modelId = "gemma-test",
                    fileName = pauseTarget.name,
                    downloadUrl = "http://127.0.0.1:${server.port}/model.litertlm",
                    expectedBytes = payload.size.toLong(),
                    expectedSha256 = sha256(payload),
                ),
                destinationFile = pauseTarget,
                shouldPause = { true },
                onProgress = {},
            )
            assertTrue(pauseRes is DownloadTransferResult.Paused)
            assertFalse(pauseTarget.exists())
            assertTrue(pausePart.exists())
        } finally {
            server.close()
        }
    }

    private class TinyRangeServer(private val socket: ServerSocket) : AutoCloseable {
        val port: Int get() = socket.localPort
        override fun close() {
            runCatching { socket.close() }
        }
    }

    private fun startRangeServer(payload: ByteArray, supportsRanges: Boolean): TinyRangeServer {
        val socket = ServerSocket(0)
        val exec = Executors.newCachedThreadPool()
        Thread {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                exec.execute {
                    client.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        var rangeStart: Int? = null
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                rangeStart = line.substringAfter("bytes=").substringBefore("-").trim().toIntOrNull()
                            }
                        }
                        val out = s.getOutputStream()
                        if (supportsRanges && rangeStart != null) {
                            if (rangeStart >= payload.size) {
                                out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            } else {
                                val slice = payload.copyOfRange(rangeStart, payload.size)
                                val hdr = "HTTP/1.1 206 Partial Content\r\nContent-Length: ${slice.size}\r\nContent-Range: bytes $rangeStart-${payload.size - 1}/${payload.size}\r\nConnection: close\r\n\r\n"
                                out.write(hdr.toByteArray())
                                out.write(slice)
                            }
                        } else {
                            val hdr = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                            out.write(hdr.toByteArray())
                            out.write(payload)
                        }
                        out.flush()
                    }
                }
            }
            exec.shutdownNow()
        }.apply { isDaemon = true; start() }
        return TinyRangeServer(socket)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
