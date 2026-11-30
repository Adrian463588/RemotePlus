package com.remoteplus.core.iot.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.model.DiscoveredLanDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaProtocolVersion
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Bounded, user-initiated LAN discovery combining:
 * 1. Tuya UDP broadcast beacon listener (6666 plaintext, 6667 AES-ECB MD5("yGAdlopoPVldABfn")).
 * 2. Android NSD / mDNS (_matter._tcp, _esphomelib._tcp, _hap._tcp, _googlecast._tcp).
 * 3. SSDP M-SEARCH on 239.255.255.250:1900.
 * Never performs background continuous scanning or public WAN probes.
 */
class LanDiscoveryManager(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    fun scan(durationMs: Long = RemoteTimeouts.LAN_DISCOVERY_MS): Flow<List<DiscoveredLanDevice>> = channelFlow {
        val discovered = ConcurrentHashMap<String, DiscoveredLanDevice>()
        val wifiManager = appContext.getSystemService(WifiManager::class.java)
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("remoteplus_lan_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        suspend fun publish(device: DiscoveredLanDevice) {
            if (!LanAddressValidator.isAllowedLocalHost(device.ipAddress)) return
            discovered[device.discoveryKey] = device
            send(discovered.values.sortedBy { it.name.lowercase() })
        }

        try {
            withTimeoutOrNull(durationMs.coerceIn(1_500L, 20_000L)) {
                coroutineScope {
                    launch(ioDispatcher) { listenTuyaUdp(6666, encrypted = false, ::publish) }
                    launch(ioDispatcher) { listenTuyaUdp(6667, encrypted = true, ::publish) }
                    launch(ioDispatcher) { runKasaUdpProbe(::publish) }
                    launch(ioDispatcher) { runSsdpProbe(::publish) }
                    launch(ioDispatcher) { runNsdDiscovery(::publish) }
                    delay(durationMs.coerceIn(1_500L, 20_000L))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            runCatching { multicastLock?.release() }
        }
        send(discovered.values.sortedBy { it.name.lowercase() })
    }

    private suspend fun listenTuyaUdp(
        port: Int,
        encrypted: Boolean,
        onFound: suspend (DiscoveredLanDevice) -> Unit,
    ) {
        val socket = try {
            DatagramSocket(port).apply {
                soTimeout = 700
                broadcast = true
            }
        } catch (_: Exception) {
            return
        }
        try {
            val buffer = ByteArray(2048)
            val deadline = clockMs() + RemoteTimeouts.LAN_DISCOVERY_MS
            while (kotlin.coroutines.coroutineContext.isActive && clockMs() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val ip = packet.address?.hostAddress ?: continue
                if (!LanAddressValidator.isAllowedLocalHost(ip)) continue
                val payloadBytes = packet.data.copyOfRange(0, packet.length)
                val parsed = parseTuyaBeaconPayload(payloadBytes, encrypted) ?: continue
                val gwId = parsed["gwId"]?.jsonPrimitive?.content ?: continue
                val version = parsed["version"]?.jsonPrimitive?.content ?: TuyaProtocolVersion.V3_3.wireTag
                val productKey = parsed["productKey"]?.jsonPrimitive?.content.orEmpty()
                onFound(
                    DiscoveredLanDevice(
                        discoveryKey = "tuya:$gwId",
                        externalId = gwId,
                        name = if (productKey.isNotBlank()) "Tuya ($productKey)" else "Tuya LAN Device",
                        ipAddress = ip,
                        port = 6668,
                        transportType = TransportType.TUYA_LAN,
                        protocolVersion = version,
                        productKey = productKey,
                        discoveredAtEpochMs = clockMs(),
                    ),
                )
            }
        } catch (_: Exception) {
            // Best-effort UDP socket termination on cancel/timeout.
        } finally {
            runCatching { socket.close() }
        }
    }

    internal fun parseTuyaBeaconPayload(rawPacket: ByteArray, encrypted: Boolean): JsonObject? {
        if (rawPacket.size < 28 || rawPacket.size > 4096) return null
        val startIdx = if (rawPacket.size > 20) 20 else 0
        val endIdx = (rawPacket.size - 8).coerceAtLeast(startIdx)
        val body = rawPacket.copyOfRange(startIdx, endIdx)
        val text = if (encrypted) {
            decryptTuyaBroadcast(body) ?: return null
        } else {
            String(body, Charsets.UTF_8)
        }
        val jsonStart = text.indexOf('{')
        val jsonEnd = text.lastIndexOf('}')
        if (jsonStart < 0 || jsonEnd <= jsonStart) return null
        return runCatching {
            json.decodeFromString<JsonObject>(text.substring(jsonStart, jsonEnd + 1))
        }.getOrNull()
    }

    private fun decryptTuyaBroadcast(cipherBytes: ByteArray): String? {
        return try {
            val md5 = MessageDigest.getInstance("MD5").digest("yGAdlopoPVldABfn".toByteArray(Charsets.US_ASCII))
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(md5, "AES"))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun runSsdpProbe(onFound: suspend (DiscoveredLanDevice) -> Unit) {
        val socket = try {
            DatagramSocket().apply { soTimeout = 700 }
        } catch (_: Exception) {
            return
        }
        try {
            val query = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: ssdp:all\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
            val target = InetAddress.getByName("239.255.255.250")
            socket.send(DatagramPacket(query, query.size, target, 1900))
            val buf = ByteArray(2048)
            val deadline = clockMs() + 4_000L
            while (kotlin.coroutines.coroutineContext.isActive && clockMs() < deadline) {
                val resp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(resp)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val ip = resp.address?.hostAddress ?: continue
                if (!LanAddressValidator.isAllowedLocalHost(ip)) continue
                val headers = String(resp.data, 0, resp.length, Charsets.UTF_8)
                val usn = headers.lineSequence().firstOrNull { it.startsWith("USN:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                val server = headers.lineSequence().firstOrNull { it.startsWith("SERVER:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                val st = headers.lineSequence().firstOrNull { it.startsWith("ST:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                val transport = if (st.contains("tv", ignoreCase = true) || server.contains("TV", ignoreCase = true)) {
                    TransportType.SMART_TV_LAN
                } else {
                    TransportType.LAN_HTTP
                }
                val stableId = usn.ifBlank { ip }.take(64)
                onFound(
                    DiscoveredLanDevice(
                        discoveryKey = "ssdp:$ip:$stableId",
                        externalId = stableId,
                        name = server.ifBlank { "UPnP / LAN ($ip)" }.take(48),
                        ipAddress = ip,
                        port = 80,
                        transportType = transport,
                        discoveredAtEpochMs = clockMs(),
                    ),
                )
            }
        } catch (_: Exception) {
            // Bounded best effort
        } finally {
            runCatching { socket.close() }
        }
    }

    private suspend fun runNsdDiscovery(onFound: suspend (DiscoveredLanDevice) -> Unit) {
        val nsd = appContext.getSystemService(NsdManager::class.java) ?: return
        val services = listOf(
            "_matter._tcp." to TransportType.MATTER,
            "_esphomelib._tcp." to TransportType.ESPHOME_REST,
            "_shelly._tcp." to TransportType.SHELLY_HTTP_RPC,
            "_home-assistant._tcp." to TransportType.HOME_ASSISTANT,
            "_ewelink._tcp." to TransportType.SONOFF_DIY,
            "_mqtt._tcp." to TransportType.MQTT,
            "_googlecast._tcp." to TransportType.SMART_TV_LAN,
        )
        coroutineScope {
            for ((serviceType, transport) in services) {
                launch(ioDispatcher) {
                    val listener = object : NsdManager.DiscoveryListener {
                        override fun onDiscoveryStarted(regType: String) {}
                        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                            runCatching {
                                @Suppress("DEPRECATION")
                                nsd.resolveService(
                                    serviceInfo,
                                    object : NsdManager.ResolveListener {
                                        override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                                            @Suppress("DEPRECATION")
                                            val hostIp = resolved.host?.hostAddress ?: return
                                            if (!LanAddressValidator.isAllowedLocalHost(hostIp)) return
                                            val svcName = resolved.serviceName.orEmpty().ifBlank { hostIp }
                                            discoveredEmitHelper(
                                                DiscoveredLanDevice(
                                                    discoveryKey = "nsd:$serviceType:$svcName",
                                                    externalId = svcName,
                                                    name = svcName,
                                                    ipAddress = hostIp,
                                                    port = resolved.port.takeIf { it > 0 } ?: 80,
                                                    transportType = transport,
                                                    discoveredAtEpochMs = clockMs(),
                                                ),
                                                onFound,
                                            )
                                        }
                                    },
                                )
                            }
                        }

                        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                        override fun onDiscoveryStopped(serviceType: String) {}
                        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    }
                    runCatching {
                        nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                        delay(RemoteTimeouts.LAN_DISCOVERY_MS - 400L)
                    }
                    runCatching { nsd.stopServiceDiscovery(listener) }
                }
            }
        }
    }

    private suspend fun runKasaUdpProbe(onFound: suspend (DiscoveredLanDevice) -> Unit) {
        val socket = try {
            DatagramSocket().apply {
                soTimeout = 700
                broadcast = true
            }
        } catch (_: Exception) {
            return
        }
        try {
            val probePlain = """{"system":{"get_sysinfo":{}}}""".toByteArray(Charsets.UTF_8)
            val xorPayload = ByteArray(probePlain.size)
            var key = 171
            for (i in probePlain.indices) {
                key = key xor (probePlain[i].toInt() and 0xFF)
                xorPayload[i] = key.toByte()
            }
            val bcast = InetAddress.getByName("255.255.255.255")
            socket.send(DatagramPacket(xorPayload, xorPayload.size, bcast, 9999))
            val buf = ByteArray(2048)
            val deadline = clockMs() + 3_000L
            while (kotlin.coroutines.coroutineContext.isActive && clockMs() < deadline) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(pkt)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val ip = pkt.address?.hostAddress ?: continue
                if (!LanAddressValidator.isAllowedLocalHost(ip)) continue
                val dec = com.remoteplus.core.iot.adapters.KasaTapoLanTransport
                    .xorDecrypt(pkt.data.copyOfRange(0, pkt.length))
                    .toString(Charsets.UTF_8)
                val obj = runCatching { json.decodeFromString<JsonObject>(dec) }.getOrNull() ?: continue
                val sys = obj["system"] as? JsonObject ?: continue
                val info = sys["get_sysinfo"] as? JsonObject ?: continue
                val model = info["model"]?.jsonPrimitive?.content ?: "Kasa"
                val alias = info["alias"]?.jsonPrimitive?.content ?: model
                onFound(
                    DiscoveredLanDevice(
                        discoveryKey = "kasa:$ip:$model",
                        externalId = info["deviceId"]?.jsonPrimitive?.content ?: ip,
                        name = "$alias ($model)",
                        ipAddress = ip,
                        port = 9999,
                        transportType = TransportType.KASA_TCP,
                        productKey = model,
                        discoveredAtEpochMs = clockMs(),
                    ),
                )
            }
        } catch (_: Exception) {
            // Best-effort LAN UDP discovery
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun discoveredEmitHelper(
        item: DiscoveredLanDevice,
        onFound: suspend (DiscoveredLanDevice) -> Unit,
    ) {
        kotlinx.coroutines.runBlocking { onFound(item) }
    }
}
