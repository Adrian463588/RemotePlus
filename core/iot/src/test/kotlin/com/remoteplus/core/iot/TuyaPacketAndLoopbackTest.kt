package com.remoteplus.core.iot

import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.iot.security.InMemoryCredentialStore
import com.remoteplus.core.iot.security.SafCredentialImportCodec
import com.remoteplus.core.iot.tuya.TuyaCommands
import com.remoteplus.core.iot.tuya.TuyaDpsMapper
import com.remoteplus.core.iot.tuya.TuyaLanTransport
import com.remoteplus.core.iot.tuya.TuyaPacketCodec
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.model.CommandSource
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TuyaPacketAndLoopbackTest {

    private val testLocalKey = "0123456789abcdef" // 16 ASCII bytes

    @Test
    fun `tuya packet codec round trips v3_1 v3_3 v3_4 and v3_5 frames and rejects corruption`() {
        val keyBytes = testLocalKey.toByteArray(Charsets.UTF_8)
        val jsonPayload = """{"devId":"abc","dps":{"1":true,"19":6851}}""".toByteArray(Charsets.UTF_8)

        for (ver in TuyaProtocolVersion.entries) {
            val encoded = TuyaPacketCodec.encodePacket(ver, 12, TuyaCommands.CONTROL, jsonPayload, keyBytes)
            val decoded = TuyaPacketCodec.decodePacket(ver, encoded, keyBytes).getOrThrow()
            assertEquals(12, decoded.sequence)
            assertTrue(decoded.payloadJson.contains("6851"))

            val tampered = encoded.clone().apply { this[size - 6] = (this[size - 6].toInt() xor 0xFF).toByte() }
            assertTrue("Tampered $ver must fail validation", TuyaPacketCodec.decodePacket(ver, tampered, keyBytes).isFailure)
        }
    }

    @Test
    fun `tuya dps mapper scales metering plug values accurately without faking basic plugs`() {
        val meterPlug = SmartDevice(
            id = 5L,
            externalId = "dev-pompa",
            name = "Pompa Air",
            room = "Laundry",
            brand = "Tuya",
            model = "Smart Plug 16A",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V1,
            capabilities = TuyaDpsProfile.TUYA_PLUG_METERING_V1.capabilities,
        )
        val raw = """{"dps":{"1":true,"17":182,"18":3471,"19":6851,"20":2139,"41":true}}"""
        val state = TuyaDpsMapper.decodeStateFromJson(meterPlug, raw, null, 1_000_000L)!!
        assertEquals(true, state.powerOn)
        assertEquals(685.1, state.activePowerW!!, 0.01)
        assertEquals(213.9, state.voltageV!!, 0.01)
        assertEquals(3471.0, state.currentMa!!, 0.01)
        assertEquals(1.82, state.cumulativeKwh!!, 0.001)
        assertTrue(state.physicalChildLock)

        val basicPlug = meterPlug.copy(
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_BASIC,
            capabilities = TuyaDpsProfile.TUYA_PLUG_BASIC.capabilities,
        )
        val basicState = TuyaDpsMapper.decodeStateFromJson(basicPlug, raw, null, 1_000_000L)!!
        assertEquals(true, basicState.powerOn)
        assertEquals(null, basicState.activePowerW)
        assertEquals(null, basicState.voltageV)
        assertEquals(null, basicState.cumulativeKwh)
    }

    @Test
    fun `tuya lan transport authenticates over local loopback socket and confirms relay readback`() = runTest {
        val keyBytes = testLocalKey.toByteArray(Charsets.UTF_8)
        val serverReady = CountDownLatch(1)
        var assignedPort = 0
        val currentRelay = java.util.concurrent.atomic.AtomicBoolean(false)

        val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        assignedPort = serverSocket.localPort
        val serverThread = thread(start = true) {
            serverReady.countDown()
            repeat(2) {
                serverSocket.accept().use { client ->
                    val inp = client.getInputStream()
                    val out = client.getOutputStream()
                    // V3.4 session handshake + control + dp_query
                    while (true) {
                        val pkt = readPacket(inp) ?: break
                        val cmd = ByteBuffer.wrap(pkt, 8, 4).order(ByteOrder.BIG_ENDIAN).int
                        val seq = ByteBuffer.wrap(pkt, 4, 4).order(ByteOrder.BIG_ENDIAN).int
                        if (cmd == TuyaCommands.SESS_KEY_NEG_START) {
                            val dec = TuyaPacketCodec.decodePacket(TuyaProtocolVersion.V3_4, pkt, keyBytes).getOrThrow()
                            val clientNonce = dec.rawPayload
                            val serverNonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
                            val hmac = TuyaPacketCodec.hmacSha256(keyBytes, clientNonce)
                            val respPayload = serverNonce + hmac
                            out.write(TuyaPacketCodec.encodePacket(TuyaProtocolVersion.V3_4, seq, TuyaCommands.SESS_KEY_NEG_RESP, respPayload, keyBytes, includeVersionHeader = false))
                            out.flush()

                            val finishPkt = readPacket(inp) ?: break
                            val finDec = TuyaPacketCodec.decodePacket(TuyaProtocolVersion.V3_4, finishPkt, keyBytes).getOrThrow()
                            val expectedAck = TuyaPacketCodec.hmacSha256(keyBytes, serverNonce)
                            assertTrue(finDec.rawPayload.contentEquals(expectedAck))
                            val sessionKey = TuyaPacketCodec.deriveV34SessionKey(keyBytes, clientNonce, serverNonce)

                            // Now handle control / query inside this session
                            val appPkt = readPacket(inp) ?: break
                            val appSeq = ByteBuffer.wrap(appPkt, 4, 4).order(ByteOrder.BIG_ENDIAN).int
                            val appDec = TuyaPacketCodec.decodePacket(TuyaProtocolVersion.V3_4, appPkt, sessionKey).getOrThrow()
                            if (appDec.command == TuyaCommands.CONTROL_NEW) {
                                currentRelay.set(appDec.payloadJson.contains("true"))
                            }
                            val statusJson = """{"dps":{"1":${currentRelay.get()},"19":864,"20":2200,"18":400,"17":182}}"""
                            out.write(
                                TuyaPacketCodec.encodePacket(
                                    TuyaProtocolVersion.V3_4,
                                    appSeq,
                                    TuyaCommands.DP_QUERY_NEW,
                                    statusJson.toByteArray(Charsets.UTF_8),
                                    sessionKey,
                                    includeVersionHeader = false,
                                ),
                            )
                            out.flush()
                        }
                    }
                }
            }
            serverSocket.close()
        }

        assertTrue(serverReady.await(2, TimeUnit.SECONDS))
        val creds = InMemoryCredentialStore().apply { putSecret("ref-pompa", testLocalKey) }
        val transport = TuyaLanTransport(creds)
        val plug = SmartDevice(
            id = 10L,
            externalId = "bf-pompa-01",
            name = "Smart Plug Pompa",
            room = "Yard",
            brand = "Tuya",
            model = "Plug 16A",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            protocolVersion = TuyaProtocolVersion.V3_4.wireTag,
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V1,
            ipAddress = "127.0.0.1",
            port = assignedPort,
            credentialRef = "ref-pompa",
            capabilities = TuyaDpsProfile.TUYA_PLUG_METERING_V1.capabilities,
        )

        val turnOn = transport.execute(
            plug,
            UniversalCommand("req-1", plug.universalId, UniversalActionType.POWER_ON, CommandSource.MANUAL_UI),
            null,
        )
        assertEquals(UniversalDispatchStatus.CONFIRMED, turnOn.status)
        assertEquals(true, turnOn.confirmedState?.powerOn)
        assertEquals(86.4, turnOn.confirmedState?.activePowerW!!, 0.01)

        // Wrong localKey must fail authentication cleanly
        val badCreds = InMemoryCredentialStore().apply { putSecret("ref-pompa", "wrongwrong123456") }
        val badTransport = TuyaLanTransport(badCreds)
        val rejected = badTransport.execute(
            plug,
            UniversalCommand("req-2", plug.universalId, UniversalActionType.POWER_OFF, CommandSource.MANUAL_UI),
            null,
        )
        assertEquals(UniversalDispatchStatus.FAILED, rejected.status)
        serverThread.join(3000)
    }

    @Test
    fun `lan validator blocks public internet ips and saf credential codec validates imports`() {
        assertTrue(LanAddressValidator.isAllowedLocalHost("192.168.1.45"))
        assertTrue(LanAddressValidator.isAllowedLocalHost("10.0.0.12"))
        assertTrue(LanAddressValidator.isAllowedLocalHost("127.0.0.1"))
        assertFalse(LanAddressValidator.isAllowedLocalHost("8.8.8.8"))
        assertFalse(LanAddressValidator.isAllowedLocalHost("https://api.tuya.com"))

        val parsed = SafCredentialImportCodec.parseAuthorizedJson(
            """[{"deviceId":"dev123","localKey":"abcdef1234567890","ip":"192.168.0.55","version":"3.4","name":"Pompa"}]""",
        )
        assertTrue(parsed.isSuccess)
        assertEquals("Pompa", parsed.getOrThrow().single().name)
        assertTrue(SafCredentialImportCodec.parseAuthorizedJson("""[{"deviceId":"","localKey":"123"}]""").isFailure)
    }

    private fun readPacket(inp: InputStream): ByteArray? {
        val h = ByteArray(16)
        var r = 0
        while (r < 16) {
            val n = inp.read(h, r, 16 - r)
            if (n < 0) return null
            r += n
        }
        val len = ByteBuffer.wrap(h, 12, 4).order(ByteOrder.BIG_ENDIAN).int
        val rest = ByteArray(len)
        var rr = 0
        while (rr < len) {
            val n = inp.read(rest, rr, len - rr)
            if (n < 0) return null
            rr += n
        }
        return h + rest
    }
}
