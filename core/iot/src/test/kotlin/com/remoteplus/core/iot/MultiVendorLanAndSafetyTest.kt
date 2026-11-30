package com.remoteplus.core.iot

import com.remoteplus.core.iot.adapters.KasaTapoLanTransport
import com.remoteplus.core.iot.adapters.ShellyLanTransport
import com.remoteplus.core.iot.adapters.TasmotaOpenBekenTransport
import com.remoteplus.core.iot.adapters.TuyaCloudBridgeTransport
import com.remoteplus.core.iot.adapters.XiaomiMiotLanTransport
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.security.InMemoryCredentialStore
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.iot.tuya.TuyaDynamicDpsCodec
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiVendorLanAndSafetyTest {
    private val inMemoryCreds = InMemoryCredentialStore()

    @Test
    fun `tuya dynamic dps codec enforces readOnly bounds and scales energy and cover positions`() {
        val schemaJson = """
            {
              "profileKey":"test_curtain_plug",
              "entities":[
                {"key":"switch_relay","type":"switch","dpId":1,"dataType":"boolean","access":"rw"},
                {"key":"cover_pos","type":"cover","dpId":2,"dataType":"integer","access":"rw","min":0,"max":100,"unit":"%"},
                {"key":"cur_power","type":"sensor","dpId":19,"dataType":"integer","access":"ro","scale":10.0,"unit":"W"},
                {"key":"cur_voltage","type":"sensor","dpId":20,"dataType":"integer","access":"ro","scale":10.0,"unit":"V"}
              ]
            }
        """.trimIndent()
        val dev = SmartDevice(
            id = 1L,
            externalId = "bf123",
            name = "Curtain + Power",
            room = "Bedroom",
            brand = "MOES",
            model = "MS-108",
            category = DeviceCategory.SMART_CURTAIN,
            transportType = TransportType.TUYA_LAN,
            schemaJson = schemaJson,
        )

        val openCmd = UniversalCommand("r1", "iot:1", UniversalActionType.SET_CURTAIN_POSITION, CommandSource.MANUAL_UI, intParam = 60)
        val encoded = checkNotNull(TuyaDynamicDpsCodec.encodeCommandDps(dev, openCmd))
        assertEquals("60", encoded["2"].toString())

        // Read-only sensor DP 19 must reject writes
        val roWrite = UniversalCommand("r2", "iot:1", UniversalActionType.SET_CUSTOM_DP, CommandSource.MANUAL_UI, intParam = 19, strParam = "100")
        assertNull(TuyaDynamicDpsCodec.encodeCommandDps(dev, roWrite))

        val decoded = checkNotNull(
            TuyaDynamicDpsCodec.decodeStateFromJson(
                device = dev,
                rawJson = """{"dps":{"1":true,"2":60,"19":428,"20":2210}}""",
                previousState = null,
                nowEpochMs = 1_000L,
                confirmation = com.remoteplus.core.model.StateConfirmationSource.READBACK_CONFIRMED,
            ),
        )
        assertEquals(true, decoded.powerOn)
        assertEquals(60, decoded.coverPositionPct)
        assertEquals(42.8, decoded.activePowerW ?: 0.0, 0.01)
        assertEquals(221.0, decoded.voltageV ?: 0.0, 0.01)
    }

    @Test
    fun `shelly gen2 rpc and tasmota http execute cleanly against local loopback server`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val worker = thread(start = true) {
            repeat(4) {
                runCatching { server.accept() }.getOrNull()?.use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    val firstLine = reader.readLine().orEmpty()
                    while (true) {
                        val l = reader.readLine() ?: break
                        if (l.isEmpty()) break
                    }
                    val body = when {
                        firstLine.contains("/rpc/Switch.Set") -> """{"was_on":false}"""
                        firstLine.contains("/rpc/Shelly.GetStatus") ->
                            """{"switch:0":{"output":true,"apower":48.2,"voltage":221.0,"current":0.21,"aenergy":{"total":600.0}}}"""
                        firstLine.contains("Status%2010") ->
                            """{"StatusSNS":{"ENERGY":{"Total":0.38,"Power":42.8,"Voltage":221,"Current":0.194}}}"""
                        else -> """{"POWER":"ON"}"""
                    }
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                    sock.getOutputStream().write(resp.toByteArray())
                }
            }
        }
        try {
            val shelly = ShellyLanTransport(inMemoryCreds, clockMs = { 5_000L })
            val shellyDev = SmartDevice(
                id = 2L, externalId = "shellyplus1pm", name = "Shelly Plug", room = "Study",
                brand = "Shelly", model = "Plus 1PM", category = DeviceCategory.SMART_PLUG,
                transportType = TransportType.SHELLY_HTTP_RPC, protocolVersion = "gen2",
                ipAddress = "127.0.0.1", port = port, capabilities = setOf(DeviceCapability.POWER),
            )
            val sRes = shelly.execute(shellyDev, UniversalCommand("s1", "iot:2", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI), null)
            assertEquals(UniversalDispatchStatus.CONFIRMED, sRes.status)
            assertEquals(true, sRes.confirmedState?.powerOn)
            assertEquals(48.2, sRes.confirmedState?.activePowerW ?: 0.0, 0.01)

            val tasmota = TasmotaOpenBekenTransport(inMemoryCreds, clockMs = { 6_000L })
            val tasmotaDev = shellyDev.copy(id = 3L, transportType = TransportType.TASMOTA_HTTP, name = "Tasmota Plug")
            val tState = tasmota.readState(tasmotaDev, null).getOrThrow()
            assertEquals(true, tState.powerOn)
            assertEquals(42.8, tState.activePowerW ?: 0.0, 0.01)
        } finally {
            worker.join(2_000)
            server.close()
        }
    }

    @Test
    fun `kasa xor tcp works over loopback while tapo klap miio missing token and tuya cloud fail closed`() = runBlocking {
        // Kasa TCP XOR roundtrip + loopback server
        val sample = """{"system":{"get_sysinfo":{"relay_state":1}},"emeter":{"get_realtime":{"power_mw":42800,"voltage_mv":221000,"current_ma":194}}}"""
        val enc = KasaTapoLanTransport.xorEncrypt(sample.toByteArray())
        val dec = KasaTapoLanTransport.xorDecrypt(enc.copyOfRange(4, enc.size)).toString(Charsets.UTF_8)
        assertEquals(sample, dec)

        val server = ServerSocket(0)
        val port = server.localPort
        val worker = thread(start = true) {
            repeat(2) {
                server.accept().use { sock ->
                    val inp = sock.getInputStream()
                    val hdr = ByteArray(4)
                    inp.read(hdr)
                    val len = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN).int
                    inp.read(ByteArray(len))
                    sock.getOutputStream().write(KasaTapoLanTransport.xorEncrypt(sample.toByteArray()))
                }
            }
        }
        val kasa = KasaTapoLanTransport(clockMs = { 7_000L })
        try {
            val kasaDev = SmartDevice(
                id = 4L, externalId = "hs110", name = "Kasa HS110", room = "Office",
                brand = "TP-Link Kasa", model = "HS110", category = DeviceCategory.SMART_PLUG,
                transportType = TransportType.KASA_TCP, ipAddress = "127.0.0.1", port = port,
            )
            val res = kasa.execute(kasaDev, UniversalCommand("k1", "iot:4", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI), null)
            assertEquals(UniversalDispatchStatus.CONFIRMED, res.status)
            assertEquals(42.8, res.confirmedState?.activePowerW ?: 0.0, 0.01)
        } finally {
            worker.join(2_000)
            server.close()
        }

        // Tapo KLAP boundary honest UNSUPPORTED
        val tapoDev = SmartDevice(
            id = 5L, externalId = "p110", name = "Tapo P110", room = "Office",
            brand = "TP-Link Tapo", model = "P110", category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.KASA_TCP, protocolFamily = "TAPO_KLAP_BOUNDARY", ipAddress = "127.0.0.1",
        )
        val tapoRes = kasa.execute(tapoDev, UniversalCommand("k2", "iot:5", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI), null)
        assertEquals(UniversalDispatchStatus.UNSUPPORTED, tapoRes.status)

        // Xiaomi MiIO packet encrypt/decrypt + missing token lock
        val tokenBytes = ByteArray(16) { 0x1A }
        val pkt = XiaomiMiotLanTransport.encodeMiioPacket(byteArrayOf(1, 2, 3, 4), 100, tokenBytes, """{"result":["ok"]}""")
        assertEquals("""{"result":["ok"]}""", XiaomiMiotLanTransport.decodeMiioPayload(pkt, tokenBytes))

        val xiaomi = XiaomiMiotLanTransport(inMemoryCreds)
        val miDev = tapoDev.copy(id = 6L, brand = "Xiaomi", transportType = TransportType.XIAOMI_MIIO, credentialRef = "missing_ref")
        val miRes = xiaomi.execute(miDev, UniversalCommand("m1", "iot:6", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI), null)
        assertEquals(UniversalDispatchStatus.LOCKED, miRes.status)

        // Tuya Cloud never embeds keys & fails closed cleanly
        val cloud = TuyaCloudBridgeTransport(inMemoryCreds)
        val cloudRes = cloud.execute(miDev.copy(id = 7L, transportType = TransportType.TUYA_CLOUD), UniversalCommand("c1", "iot:7", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI), null)
        assertEquals(UniversalDispatchStatus.LOCKED, cloudRes.status)
        assertTrue(cloudRes.message.contains("zero client secrets", ignoreCase = true))
    }

    @Test
    fun `high risk categories enforce confirmation interlock on dispatcher`() = runBlocking {
        val lockDev = SmartDevice(
            id = 10L, externalId = "lock-1", name = "Front Door Lock", room = "Entry",
            brand = "MOES", model = "Smart Lock", category = DeviceCategory.SMART_DOOR_LOCK,
            transportType = TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER),
        )
        val fakeSmartRepo = object : com.remoteplus.core.database.SmartHomeRepository {
            override fun observeIotDevices() = flowOf(listOf(lockDev))
            override suspend fun getIotDevice(id: Long) = if (id == 10L) lockDev else null
            override suspend fun recordExecutionLog(log: ExecutionLog) = true
        }
        val devRepo = object : com.remoteplus.core.database.DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = com.remoteplus.core.database.SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val okTransport = object : DeviceTransport {
            override val transportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?) = Result.success(SmartDeviceState(device.id))
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?) =
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "Unlocked", device.universalId, device.name)
        }
        val dispatcher = UniversalDeviceDispatcher(
            smartRepo = fakeSmartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(
                readAssetBytes = { null },
                decodeProfileBytes = { com.remoteplus.core.nativebridge.IrProfileDecodeResult.Rejected },
            ),
            irDispatcher = IrDispatcher(object : IrTransport {
                override fun capabilities() = IrCapabilities.NoEmitter
                override fun transmit(frame: com.remoteplus.core.model.IrFrame) {}
            }),
            energyEngine = EnergyEngine(fakeSmartRepo),
            transports = listOf(okTransport),
        )
        val blocked = dispatcher.dispatch(
            UniversalCommand("req-lock-1", "iot:10", UniversalActionType.UNLOCK_DEVICE, CommandSource.MANUAL_UI, confirmHighRisk = false),
        )
        assertEquals(UniversalDispatchStatus.LOCKED, blocked.status)

        val confirmed = dispatcher.dispatch(
            UniversalCommand("req-lock-2", "iot:10", UniversalActionType.UNLOCK_DEVICE, CommandSource.MANUAL_UI, confirmHighRisk = true),
        )
        assertEquals(UniversalDispatchStatus.CONFIRMED, confirmed.status)
    }
}
