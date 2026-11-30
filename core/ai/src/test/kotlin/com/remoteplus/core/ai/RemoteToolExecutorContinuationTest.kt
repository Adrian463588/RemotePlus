package com.remoteplus.core.ai

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteToolExecutorContinuationTest {
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560, 1_690))
    private val json = Json { ignoreUnknownKeys = true }

    private class FakeTransport : IrTransport {
        val sent = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
        override fun transmit(frame: IrFrame) { sent.add(frame) }
    }

    private class FakeDeviceRepo(initial: List<PairedDevice>) : DeviceRepository {
        private val devs = MutableStateFlow(initial)
        private val acMap = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val receipts = mutableListOf<CommandReceipt>()
        override fun observeDevices(): Flow<List<PairedDevice>> = devs
        override fun observeDevice(id: Long): Flow<PairedDevice?> = devs.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = devs.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(device.id)
        override suspend fun deleteDevice(id: Long): Boolean = true
        override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = acMap.value[deviceId]
        override suspend fun saveDesiredAcState(state: DesiredAcState) { acMap.value = acMap.value + (state.deviceId to state) }
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) { receipts.add(receipt) }
        override fun observeCustomProfiles(): Flow<List<CustomProfile>> = flowOf(emptyList())
    }

    private fun bundledCatalog(): UniversalDeviceCatalog {
        val assetRoots = listOf(
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
            File("core/remote/src/main/assets"),
            File("../core/remote/src/main/assets"),
            File("../../core/remote/src/main/assets"),
        ).filter { it.isDirectory }
        return UniversalDeviceCatalog(
            readAssetBytes = { p -> assetRoots.map { File(it, p) }.firstOrNull(File::exists)?.readBytes() },
            decodeProfileBytes = {
                IrProfileDecodeResult.Ready(
                    listOf(
                        DecodedIrSignal("Power", sampleFrame),
                        DecodedIrSignal("Mute", sampleFrame),
                        DecodedIrSignal("Vol_up", sampleFrame),
                        DecodedIrSignal("Ch_next", sampleFrame),
                        DecodedIrSignal("1", sampleFrame),
                    ),
                )
            },
        )
    }

    @Test
    fun `registry exposes 26 tools and validates structured power ac ir search smart off and pairing`() = runTest {
        var now = 1_735_000_000_000L
        val irTrans = FakeTransport()
        val ac = PairedDevice(1L, "p-ac", "ac-lg-standard-28", "LG", "Dual", "AC Kamar", "Bedroom", 1L, category = DeviceCategory.AC, protocolLabel = "LG AC")
        val tv = PairedDevice(2L, "p-tv", "tv-continental-edison-celd55sqldv24b6", "Samsung", "Q70", "TV Ruang Tamu", "Living Room", 1L, category = DeviceCategory.TV, protocolLabel = "NEC")
        val devRepo = FakeDeviceRepo(listOf(ac, tv))

        val plug1 = SmartDevice(10L, 1L, "ext-1", "Pompa Air", "Garage", "Tuya", "Plug 16A", DeviceCategory.SMART_PLUG, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W))
        val plug2 = plug1.copy(id = 11L, externalId = "ext-2", name = "Pompa Taman", room = "Garden")
        val basicBulb = SmartDevice(12L, 1L, "ext-3", "Lampu Teras", "Porch", "Tuya", "Bulb", DeviceCategory.SMART_BULB, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER))
        val stateMap = linkedMapOf(
            10L to SmartDeviceState(10L, online = true, powerOn = false, activePowerW = 0.0, lastSeenEpochMs = now, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
            11L to SmartDeviceState(11L, online = false, powerOn = null, confirmationSource = StateConfirmationSource.OFFLINE),
            12L to SmartDeviceState(12L, online = true, powerOn = true, lastSeenEpochMs = now, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
        )
        val iotExecs = mutableListOf<UniversalCommand>()
        val offlineIds = setOf(11L)

        val smartRepo = object : SmartHomeRepository {
            override fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(listOf(plug1, plug2, basicBulb))
            override suspend fun getIotDevice(id: Long): SmartDevice? = listOf(plug1, plug2, basicBulb).firstOrNull { it.id == id }
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = stateMap[deviceId]
            override suspend fun saveIotDeviceState(state: SmartDeviceState) { stateMap[state.deviceId] = state }
            override suspend fun recordExecutionLog(log: ExecutionLog): Boolean = true
        }
        val mockTransport = object : DeviceTransport {
            override val transportType: TransportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
                if (device.id in offlineIds) Result.failure(IllegalStateException("Offline"))
                else Result.success(stateMap[device.id]!!)
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult {
                if (device.id in offlineIds) return UniversalDispatchResult(UniversalDispatchStatus.OFFLINE, "${device.name} offline", device.universalId, device.name)
                iotExecs.add(command)
                val next = stateMap[device.id]!!.copy(powerOn = command.action == UniversalActionType.POWER_ON)
                return UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed", device.universalId, device.name, next)
            }
        }
        val energyEngine = EnergyEngine(smartRepo, clockMs = { now })
        val uniDisp = UniversalDeviceDispatcher(smartRepo, devRepo, bundledCatalog(), IrDispatcher(irTrans), energyEngine, listOf(mockTransport), clockMs = { now })
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = bundledCatalog(),
            dispatcher = IrDispatcher(irTrans, debounceWindowMs = 0L, minInterFrameCooldownMs = 0L),
            smartRepo = smartRepo,
            universalDispatcher = uniDisp,
            energyEngine = energyEngine,
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(sampleFrame) },
            clockMs = { now },
        )

        // Schema registry covers all 31 structured tools without loading litertlm bytecode on JVM
        val schemas = executor.registeredToolSchemas()
        assertEquals(31, schemas.size)
        assertEquals(
            31,
            schemas.mapNotNull { json.decodeFromString<JsonObject>(it)["name"]?.jsonPrimitive?.content }.toSet().size,
        )

        // 1. find_device exact & missing
        val found = executor.executeFindDevice("""{"query":"AC Kamar"}""")
        assertEquals("OK", found.status)
        val notFound = executor.executeFindDevice("""{"query":"Nonexistent Washer"}""")
        assertEquals("DEVICE_NOT_FOUND", notFound.status)

        // 2. get_device_state honest offline vs confirmed
        val stateOk = executor.executeGetDeviceState("""{"target":"Pompa Air"}""")
        assertEquals("OK", stateOk.status)
        assertEquals("OFF", stateOk.statePill)
        val stateOffline = executor.executeGetDeviceState("""{"target":"Pompa Taman"}""")
        assertEquals("OFFLINE", stateOffline.statePill)

        // 3. Ambiguity returns clickable disambiguationOptions
        val amb = executor.executeSetDevicePower("""{"target":"Pompa","power_on":true}""")
        assertEquals("CLARIFICATION_REQUIRED", amb.status)
        assertEquals(listOf("Pompa Air (Garage)", "Pompa Taman (Garden)"), amb.disambiguationOptions)

        // 4. Choosing an ambiguous label "Pompa Air (Garage)" resolves cleanly & duplicate guard suppresses immediate repeat
        val plugOn1 = executor.executeSetDevicePower("""{"target":"Pompa Air (Garage)","power_on":true}""")
        assertEquals("DISPATCHED", plugOn1.status)
        assertEquals("ON", plugOn1.statePill)
        val plugOnDup = executor.executeSetDevicePower("""{"target":"Pompa Air (Garage)","power_on":true}""")
        assertEquals("DUPLICATE_SUPPRESSED", plugOnDup.status)
        assertEquals(1, iotExecs.size)

        // 5. Offline plug returns honest HARDWARE_ERROR (never faked)
        now += 2_000L
        val offErr = executor.executeSetDevicePower("""{"target":"Pompa Taman","power_on":true}""")
        assertEquals("HARDWARE_ERROR", offErr.status)
        assertEquals("OFFLINE", offErr.statePill)

        // 6. AC structured tools validate bounds, mode, fan, swing & suppress duplicates
        val acTempOk = executor.executeSetAcTemperature("""{"target":"AC Kamar","temperature_c":24}""")
        assertEquals("DISPATCHED", acTempOk.status)
        assertEquals("24°C", acTempOk.statePill)
        assertEquals("SENT_UNVERIFIED", acTempOk.receiptStatus)
        val acTempDup = executor.executeSetAcTemperature("""{"target":"AC Kamar","temperature_c":24}""")
        assertEquals("DUPLICATE_SUPPRESSED", acTempDup.status)
        val acTempOut = executor.executeSetAcTemperature("""{"target":"AC Kamar","temperature_c":10}""")
        assertEquals("INVALID_PARAMETERS", acTempOut.status)

        now += 2_000L
        assertEquals("DISPATCHED", executor.executeSetAcMode("""{"target":"AC Kamar","mode":"DRY"}""").status)
        now += 2_000L
        assertEquals("DISPATCHED", executor.executeSetAcFanSpeed("""{"target":"AC Kamar","fan_speed":"HIGH"}""").status)
        now += 2_000L
        assertEquals("DISPATCHED", executor.executeSetAcSwing("""{"target":"AC Kamar","vertical":true}""").status)

        // 7. send_ir_command valid & unsupported
        now += 2_000L
        val tvMute = executor.executeSendIrCommand("""{"target":"TV Ruang Tamu","signal_name":"Mute"}""")
        assertEquals("DISPATCHED", tvMute.status)
        assertEquals("SENT_UNVERIFIED", tvMute.receiptStatus)
        assertEquals("UNSUPPORTED_COMMAND", executor.executeSendIrCommand("""{"target":"TV Ruang Tamu","signal_name":"DeployRocket"}""").status)

        // 7b. set_tv_volume & set_tv_channel + tool schemas registered
        now += 2_000L
        val volUp = executor.executeSetTvVolume("""{"target":"TV Ruang Tamu","direction":"up","steps":2}""")
        assertEquals("DISPATCHED", volUp.status)
        assertTrue(volUp.message.contains("Vol_up"))
        now += 2_000L
        val chNext = executor.executeSetTvChannel("""{"target":"TV Ruang Tamu","channel":"next"}""")
        assertEquals("DISPATCHED", chNext.status)
        now += 2_000L
        val ch11 = executor.executeSetTvChannel("""{"target":"TV Ruang Tamu","channel":"11"}""")
        assertEquals("DISPATCHED", ch11.status)
        val chBad = executor.executeSetTvChannel("""{"target":"TV Ruang Tamu","channel":"invalid"}""")
        assertEquals("INVALID_PARAMETERS", chBad.status)
        val updatedSchemas = executor.registeredToolSchemas()
        assertTrue(updatedSchemas.any { it.contains("\"set_tv_volume\"") })
        assertTrue(updatedSchemas.any { it.contains("\"set_tv_channel\"") })
        assertTrue(updatedSchemas.any { it.contains("\"set_ac_fan\"") })
        assertTrue(updatedSchemas.any { it.contains("\"find_remote_profiles\"") })
        assertTrue(updatedSchemas.any { it.contains("\"get_energy_consumption\"") })

        // 8. search_ir_profiles finds bundled catalog & returns IR Lab route
        val searchHit = executor.executeSearchIrProfiles("""{"query":"LG","category":"AC"}""")
        assertEquals("OK", searchHit.status)
        assertEquals("ir_lab", searchHit.navigationRoute)
        assertTrue(searchHit.candidateNames.isNotEmpty())

        // 9. set_smart_off requires metering capability & proposes grace period cleanly
        val noMeter = executor.executeSetSmartOff("""{"target":"Lampu Teras"}""")
        assertEquals("UNSUPPORTED", noMeter.status)
        val smartOffProp = executor.executeSetSmartOff("""{"target":"Pompa Air","threshold_watts":4.0,"duration_minutes":15,"grace_period_minutes":5}""")
        assertEquals("CONFIRMATION_REQUIRED", smartOffProp.status)
        assertNotNull(smartOffProp.proposalJson)
        val parsedRule = json.decodeFromString<AutomationProposalDto>(smartOffProp.proposalJson!!).toRule()
        assertEquals(AutomationRuleType.OVERCHARGE_CUTOFF, parsedRule.ruleType)
        assertEquals(4.0, parsedRule.thresholdWatts)
        assertEquals(15, parsedRule.belowWattsDurationMinutes)
        assertEquals(5, parsedRule.durationMinutes)

        // 10. start_pairing routes cleanly
        assertEquals("add_device", executor.executeStartPairing("""{"category":"SMART_PLUG"}""").navigationRoute)
        assertEquals("ir_lab", executor.executeStartPairing("""{"mode":"manual_ir","category":"FAN"}""").navigationRoute)
        assertNull(executor.executeFindDevice("""{"query":"AC Kamar"}""").navigationRoute)
    }
}
