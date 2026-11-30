package com.remoteplus.core.ai

import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeGalleryAndLocalServerTest {
    @Test
    fun `inferModelId classifies Gemma 4 Gemma 3n Qwen and custom litertlm models`() {
        assertEquals(SafModelManager.GEMMA_4_E2B_MODEL_ID, SafModelManager.inferModelId("gemma-4-E2B-it.litertlm"))
        assertEquals("google/gemma-3n-litertlm", SafModelManager.inferModelId("gemma-3n-E2B-it-int4.litertlm"))
        assertEquals("qwen/qwen-litertlm", SafModelManager.inferModelId("Qwen2.5-1.5B-Instruct.litertlm"))
        assertEquals("custom/my_local_bundle", SafModelManager.inferModelId("my_local_bundle.litertlm"))
    }

    @Test
    fun `local open ai server client rejects public internet urls and allows loopback or private ip`() {
        val executor = buildTestExecutor()
        val client = LocalOpenAiServerAiClient(executor)

        assertNull(client.validateLocalEndpoint("http://127.0.0.1:8080/v1"))
        assertNull(client.validateLocalEndpoint("http://localhost:11434/v1"))
        assertNull(client.validateLocalEndpoint("http://192.168.1.50:8080/v1"))
        assertTrue(client.validateLocalEndpoint("https://api.openai.com/v1")?.contains("Blocked") == true)
        assertTrue(client.validateLocalEndpoint("ftp://127.0.0.1:8080")?.contains("Only http") == true)
    }

    @Test
    fun `local open ai server client executes registered tool calls over loopback http`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        var requestCount = 0
        val worker = thread(start = true) {
            repeat(2) {
                server.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    if (contentLength > 0) {
                        val buf = CharArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val r = reader.read(buf, read, contentLength - read)
                            if (r <= 0) break
                            read += r
                        }
                    }
                    requestCount++
                    val jsonBody = if (requestCount == 1) {
                        """{"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"c1","type":"function","function":{"name":"list_devices","arguments":"{}"}}]}}]}"""
                    } else {
                        """{"choices":[{"message":{"role":"assistant","content":"All saved devices checked."}}]}"""
                    }
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${jsonBody.toByteArray().size}\r\nConnection: close\r\n\r\n$jsonBody"
                    sock.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                }
            }
        }

        try {
            val client = LocalOpenAiServerAiClient(buildTestExecutor())
            val outcome = client.ask("http://127.0.0.1:$port/v1", "gemma-4-e2b-it", "List devices")
            assertTrue("Expected Reply, got $outcome", outcome is AiTurnOutcome.Reply)
            val reply = outcome as AiTurnOutcome.Reply
            assertEquals("All saved devices checked.", reply.text)
            assertEquals(1, reply.toolResults.size)
        } finally {
            worker.join(2_000)
            server.close()
        }
    }

    private fun buildTestExecutor(): RemoteToolExecutor {
        val repo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long): Boolean = true
        }
        val catalog = UniversalDeviceCatalog(readAssetBytes = { null })
        val transport = object : com.remoteplus.core.remote.IrTransport {
            override fun capabilities() = com.remoteplus.core.model.IrCapabilities.NoEmitter
            override fun transmit(frame: com.remoteplus.core.model.IrFrame) {}
        }
        return RemoteToolExecutor(
            repository = repo,
            catalog = catalog,
            dispatcher = IrDispatcher(transport),
            preferencesRepo = AppPreferencesRepository.TestFactory.create(),
        )
    }
}
