package com.remoteplus.core.iot.adapters

import com.remoteplus.core.model.RemoteTimeouts
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import javax.net.ssl.SSLSocketFactory

data class LanHttpResponse(
    val statusCode: Int,
    val body: String,
)

/**
 * Lightweight RFC1918/loopback-restricted HTTP/1.1 client over direct [Socket]/[SSLSocketFactory].
 * Works on local LAN HTTP appliances (Shelly, Tasmota, ESPHome, Sonoff DIY, local HA) without
 * permitting internet-wide cleartext traffic in Android NetworkSecurityConfig.
 */
object LanSocketHttpClient {
    private const val MAX_RESPONSE_BYTES = 256 * 1024

    fun request(
        method: String,
        host: String,
        port: Int,
        path: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        useTls: Boolean = false,
        timeoutMs: Int = RemoteTimeouts.IOT_COMMAND_MS.toInt(),
    ): LanHttpResponse {
        val safeHost = LanAddressValidator.requirePrivateLocalIp(host)
        val safePort = port.coerceIn(1, 65_535)
        val safePath = path.replace("\r", "").replace("\n", "").let { if (it.startsWith("/")) it else "/$it" }
        val payloadBytes = body?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)

        val socket = if (useTls) {
            (SSLSocketFactory.getDefault().createSocket() as javax.net.ssl.SSLSocket).apply {
                connect(InetSocketAddress(safeHost, safePort), RemoteTimeouts.IOT_CONNECT_MS.toInt())
                startHandshake()
            }
        } else {
            Socket().apply {
                connect(InetSocketAddress(safeHost, safePort), RemoteTimeouts.IOT_CONNECT_MS.toInt())
            }
        }

        return socket.use { s ->
            s.soTimeout = timeoutMs
            val sb = StringBuilder()
            sb.append(method.uppercase()).append(' ').append(safePath).append(" HTTP/1.1\r\n")
            sb.append("Host: ").append(safeHost).append(':').append(safePort).append("\r\n")
            sb.append("Connection: close\r\n")
            headers.forEach { (k, v) ->
                val ck = k.replace("\r", "").replace("\n", "")
                val cv = v.replace("\r", "").replace("\n", "")
                sb.append(ck).append(": ").append(cv).append("\r\n")
            }
            if (payloadBytes.isNotEmpty()) {
                sb.append("Content-Type: application/json\r\n")
                sb.append("Content-Length: ").append(payloadBytes.size).append("\r\n")
            }
            sb.append("\r\n")
            val out = s.getOutputStream()
            out.write(sb.toString().toByteArray(Charsets.US_ASCII))
            if (payloadBytes.isNotEmpty()) out.write(payloadBytes)
            out.flush()

            val buf = ByteArray(4096)
            val baos = ByteArrayOutputStream()
            val inp = s.getInputStream()
            while (baos.size() < MAX_RESPONSE_BYTES) {
                val n = inp.read(buf)
                if (n <= 0) break
                baos.write(buf, 0, n)
            }
            val raw = baos.toString("UTF-8")
            val splitIdx = raw.indexOf("\r\n\r\n")
            val headerPart = if (splitIdx >= 0) raw.substring(0, splitIdx) else raw
            val rawBody = if (splitIdx >= 0) raw.substring(splitIdx + 4) else ""
            val statusLine = headerPart.lineSequence().firstOrNull().orEmpty()
            val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            val decodedBody = if (headerPart.contains("Transfer-Encoding: chunked", ignoreCase = true)) {
                decodeChunkedBody(rawBody)
            } else {
                rawBody
            }
            LanHttpResponse(statusCode, decodedBody)
        }
    }

    fun basicAuthHeader(user: String, pass: String): Pair<String, String> {
        val token = Base64.getEncoder().encodeToString("$user:$pass".toByteArray(Charsets.UTF_8))
        return "Authorization" to "Basic $token"
    }

    private fun decodeChunkedBody(raw: String): String {
        val sb = StringBuilder()
        var idx = 0
        while (idx < raw.length) {
            val nl = raw.indexOf("\r\n", idx)
            if (nl < 0) {
                sb.append(raw.substring(idx))
                break
            }
            val sizeHex = raw.substring(idx, nl).substringBefore(';').trim()
            val chunkSize = sizeHex.toIntOrNull(16) ?: break
            if (chunkSize <= 0) break
            val start = nl + 2
            val end = (start + chunkSize).coerceAtMost(raw.length)
            sb.append(raw, start, end)
            idx = end + 2
        }
        return sb.toString()
    }
}
