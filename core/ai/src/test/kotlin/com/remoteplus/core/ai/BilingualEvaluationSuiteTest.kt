package com.remoteplus.core.ai

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic 108-utterance bilingual (Indonesian & English) benchmark across AC, LG Eco, TV,
 * Smart Lamp, Plug Energy, Schedules, Safety Interlocks, Ambiguity, and Open-Ended fallback routing.
 */
class BilingualEvaluationSuiteTest {

    private data class UtteranceCase(
        val prompt: String,
        val expectHandled: Boolean,
        val expectedStatusPrefix: String? = null,
    )

    @Test
    fun `evaluate 108 bilingual utterances deterministically with safety and token-budget compliance`() = runTest {
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "AC LG", "Kamar", 1L, category = DeviceCategory.AC)
        val tv = PairedDevice(2L, "p2", "tv-samsung", "Samsung", "SmartTV", "TV Ruang", "Tamu", 1L, category = DeviceCategory.TV)
        val lamp = SmartDevice(10L, 1L, "lamp-1", "Lampu Kamar", "Kamar", "Tuya", "Bulb", DeviceCategory.SMART_BULB, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS))
        val plug = SmartDevice(11L, 1L, "plug-1", "Colokan TV", "Tamu", "Tuya", "Plug", DeviceCategory.SMART_PLUG, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W))
        val lockedPump = SmartDevice(12L, 1L, "pump-1", "Pompa Air", "Halaman", "Tuya", "Plug", DeviceCategory.SMART_PLUG, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER), appChildLock = true)

        val devFlow = MutableStateFlow(listOf(lgAc, tv))
        val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = devFlow
            override fun observeDevice(id: Long): Flow<PairedDevice?> = devFlow.map { l -> l.firstOrNull { it.id == id } }
            override suspend fun getDevice(id: Long) = devFlow.value.firstOrNull { it.id == id }
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(device.id)
            override suspend fun deleteDevice(id: Long) = true
            override suspend fun getDesiredAcState(deviceId: Long) = acStates.value[deviceId]
            override suspend fun saveDesiredAcState(state: DesiredAcState) {
                acStates.value = acStates.value + (state.deviceId to state)
            }
            override suspend fun recordCommandReceipt(receipt: CommandReceipt) {}
            override suspend fun getCustomProfile(profileId: String): CustomProfile? =
                if (profileId == "tv-samsung") {
                    CustomProfile(
                        profileId = "tv-samsung",
                        name = "TV Ruang",
                        room = "Tamu",
                        category = DeviceCategory.TV,
                        signals = listOf("Power", "Mute", "Vol_up", "Vol_dn").map { key ->
                            CustomRemoteSignal(
                                name = key,
                                protocol = ManualProtocol.NEC,
                                addressHex = "07",
                                commandHex = "0F",
                                carrierHz = 38_000,
                                timingsUs = listOf(9000, 4500, 560, 560),
                            )
                        },
                    )
                } else {
                    null
                }
        }

        val nowMs = 1_764_590_400_000L
        val iotList = listOf(lamp, plug, lockedPump)
        val rules = MutableStateFlow<List<AutomationRule>>(emptyList())
        val smartRepo = object : SmartHomeRepository {
            override fun observeIotDevices() = MutableStateFlow(iotList)
            override suspend fun getIotDevice(id: Long) = iotList.firstOrNull { it.id == id }
            override suspend fun getIotDeviceState(deviceId: Long) = SmartDeviceState(deviceId, online = true, powerOn = true, activePowerW = 48.0, voltageV = 220.0, currentMa = 218.0, lastSeenEpochMs = nowMs, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED)
            override suspend fun listEnergySamples(deviceId: Long) = listOf(
                EnergySample(deviceId = deviceId, sourceKey = "s1", timestampEpochMs = nowMs - 3_600_000L, powerW = 48.0, voltageV = 220.0, currentMa = 218.0, cumulativeKwh = 0.5, isMeasuredCumulative = true),
            )
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                rules.value = rules.value + rule
                return rules.value.size.toLong()
            }
            override suspend fun listAutomationRules() = rules.value
        }

        val irTransport = object : IrTransport {
            override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))
            override fun transmit(frame: IrFrame) {}
        }
        var fakeClock = nowMs
        val irDispatcher = IrDispatcher(irTransport, clockMs = { fakeClock })
        val energyEngine = EnergyEngine(smartRepo, clockMs = { fakeClock })
        val uniDisp = UniversalDeviceDispatcher(
            smartRepo = smartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = irDispatcher,
            energyEngine = energyEngine,
            transports = listOf(object : DeviceTransport {
                override val transportType = TransportType.TUYA_LAN
                override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?) =
                    Result.success(SmartDeviceState(device.id, online = true, powerOn = true, lastSeenEpochMs = nowMs, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))

                override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?) =
                    UniversalDispatchResult(
                        UniversalDispatchStatus.CONFIRMED,
                        "Confirmed",
                        device.universalId,
                        device.name,
                        SmartDeviceState(device.id, online = true, powerOn = true, lastSeenEpochMs = nowMs, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
                    )
            }),
            clockMs = { fakeClock },
        )

        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            smartRepo = smartRepo,
            universalDispatcher = uniDisp,
            energyEngine = energyEngine,
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3200, 9800)), 0x880834F) },
            clockMs = { fakeClock },
        )
        val refTime = ZonedDateTime.of(2026, 12, 1, 14, 0, 0, 0, ZoneId.of("Asia/Jakarta"))
        val router = AssistantIntentRouter(executor = executor, nowProvider = { refTime })

        val cases = buildList {
            // 1..20: AC LG & English/Indonesian direct controls
            add(UtteranceCase("nyalakan ac lg", true, "DISPATCHED"))
            add(UtteranceCase("turn on ac lg", true, "DISPATCHED"))
            add(UtteranceCase("matikan ac lg", true, "DISPATCHED"))
            add(UtteranceCase("turn off ac lg", true, "DISPATCHED"))
            for (temp in listOf(18, 20, 22, 24, 26, 28, 30)) {
                add(UtteranceCase("atur ac lg $temp derajat", true, "DISPATCHED"))
                add(UtteranceCase("set ac lg to $temp°C", true, "DISPATCHED"))
            }
            add(UtteranceCase("mode dingin ac lg", true, "DISPATCHED"))
            add(UtteranceCase("set ac lg cool mode", true, "DISPATCHED"))

            // 21..36: AC modes, fan, swing, eco, quiet, sleep, turbo
            add(UtteranceCase("mode dry ac lg", true, "DISPATCHED"))
            add(UtteranceCase("kipas pelan ac lg", true, "DISPATCHED"))
            add(UtteranceCase("fan high ac lg", true, "DISPATCHED"))
            add(UtteranceCase("aktifkan ayun ac lg", true, "DISPATCHED"))
            add(UtteranceCase("matikan swing ac lg", true, "DISPATCHED"))
            add(UtteranceCase("aktifkan hemat energi ac lg", true, "DISPATCHED"))
            add(UtteranceCase("hemat energi 80% ac lg", true, "DISPATCHED"))
            add(UtteranceCase("hemat energi 60% ac lg", true, "DISPATCHED"))
            add(UtteranceCase("hemat energi 40% ac lg", true, "DISPATCHED"))
            add(UtteranceCase("matikan hemat energi ac lg", true, "DISPATCHED"))
            add(UtteranceCase("enable eco mode ac lg", true, "DISPATCHED"))
            add(UtteranceCase("mode hening ac lg", true, "DISPATCHED"))
            add(UtteranceCase("quiet mode ac lg", true, "DISPATCHED"))
            add(UtteranceCase("mode turbo ac lg", true, "DISPATCHED"))
            add(UtteranceCase("mode tidur ac lg", true, "DISPATCHED"))
            add(UtteranceCase("sleep mode ac lg", true, "DISPATCHED"))

            // 37..56: Smart Lamp, TV, Plug control & Energy queries
            add(UtteranceCase("nyalakan lampu kamar", true, "DISPATCHED"))
            add(UtteranceCase("matikan lampu", true, "DISPATCHED"))
            add(UtteranceCase("turn on lampu kamar", true, "DISPATCHED"))
            add(UtteranceCase("kecerahan lampu 75%", true, "DISPATCHED"))
            add(UtteranceCase("brightness lampu 40%", true, "DISPATCHED"))
            add(UtteranceCase("nyalakan colokan tv", true, "DISPATCHED"))
            add(UtteranceCase("matikan colokan tv", true, "DISPATCHED"))
            add(UtteranceCase("nyalakan tv ruang", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("bisukan tv ruang", true, "DISPATCHED"))
            add(UtteranceCase("mute tv ruang", true, "DISPATCHED"))
            add(UtteranceCase("naikkan volume tv ruang", true, "DISPATCHED"))
            add(UtteranceCase("kecilkan suara tv ruang", true, "DISPATCHED"))
            add(UtteranceCase("daftar perangkat tersimpan", true, "OK"))
            add(UtteranceCase("list all saved devices", true, "OK"))
            add(UtteranceCase("cek daya colokan tv", true, "OK"))
            add(UtteranceCase("check power usage of colokan tv", true, "OK"))
            add(UtteranceCase("cek konsumsi listrik colokan tv", true, "OK"))
            add(UtteranceCase("berapa watt colokan tv", true, "OK"))
            add(UtteranceCase("apa saja perangkat kamar", true, "OK"))
            add(UtteranceCase("turn off colokan tv", true, "DISPATCHED"))

            // 57..80: Schedules & AM/PM Clarification
            add(UtteranceCase("nyalakan lampu jam 7 malam", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("matikan lampu jam 10 malam", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan lampu jam 6 pagi", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("matikan ac lg jam 11 malam", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan ac lg besok jam 8 pagi", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan lampu setiap hari jam 18:30", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("turn on lampu at 7 pm", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("turn off lampu at 11:30 pm", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("turn on lampu every day at 6 am", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("turn off colokan tv tomorrow at 9 am", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("matikan lampu 23:00", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan lampu 19.15", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan lampu jam 7", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("matikan lampu jam 9", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("turn on lampu at 6", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("nyalakan ac lg jam 8", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("matikan ac lg jam 10", true, "CLARIFICATION_REQUIRED"))
            add(UtteranceCase("jadwalkan lampu nyala jam 7 sore", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("schedule lampu off at 22:00", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan colokan tv jam 5 sore", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("matikan colokan tv setiap hari jam 23:30", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan lampu jam 12 siang", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("matikan lampu jam 12 malam", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("nyalakan ac lg jam 19:00", true, "CONFIRMATION_REQUIRED"))

            // 81..96: Safety interlocks (Child Lock, Out-of-Range, Unknown Device)
            add(UtteranceCase("nyalakan pompa air", true, "LOCKED"))
            add(UtteranceCase("turn on pompa air", true, "LOCKED"))
            add(UtteranceCase("matikan pompa air", true, "LOCKED"))
            add(UtteranceCase("nyalakan pompa air jam 7 malam", true, "CONFIRMATION_REQUIRED"))
            add(UtteranceCase("atur ac lg 5 derajat", true, "INVALID_PARAMETERS"))
            add(UtteranceCase("atur ac lg 40 derajat", true, "INVALID_PARAMETERS"))
            add(UtteranceCase("set ac lg to 10°C", true, "INVALID_PARAMETERS"))
            add(UtteranceCase("set ac lg to 38°C", true, "INVALID_PARAMETERS"))
            add(UtteranceCase("nyalakan ac garasi", true, "DEVICE_NOT_FOUND"))
            add(UtteranceCase("turn on fan ruang makan", true, "DEVICE_NOT_FOUND"))
            add(UtteranceCase("matikan ac kantor", true, "DEVICE_NOT_FOUND"))
            add(UtteranceCase("turn off ac guestroom", true, "DEVICE_NOT_FOUND"))
            add(UtteranceCase("atur lampu 99%", true, "DISPATCHED"))
            add(UtteranceCase("kecerahan lampu 10%", true, "DISPATCHED"))
            add(UtteranceCase("nyalakan ac kamar", true, "DISPATCHED"))
            add(UtteranceCase("matikan tv tamu", true, "CLARIFICATION_REQUIRED"))

            // 97..108: Complex analytical / conversational questions (MUST fall through cleanly to Local Gemma LLM)
            add(UtteranceCase("kenapa tagihan listrik bulan ini naik?", false))
            add(UtteranceCase("bagaimana cara menghemat daya AC di malam hari?", false))
            add(UtteranceCase("jelaskan perbedaan mode cool dan dry pada AC", false))
            add(UtteranceCase("why is my smart plug power reading high today?", false))
            add(UtteranceCase("how can I reduce standby power consumption at home?", false))
            add(UtteranceCase("explain the difference between AC Eco 60% and Sleep mode", false))
            add(UtteranceCase("rekomendasi suhu AC paling nyaman saat tidur", false))
            add(UtteranceCase("bandingkan penggunaan listrik mingguan dan bulanan", false))
            add(UtteranceCase("tolong jelaskan cara kerja sensor inframerah satu arah", false))
            add(UtteranceCase("halo asisten, apa kabar hari ini?", false))
            add(UtteranceCase("hello assistant, how do automations run locally?", false))
            add(UtteranceCase("apakah data saya dikirim ke cloud?", false))
        }

        var passed = 0
        val startNs = System.nanoTime()
        for (item in cases) {
            fakeClock += 2_000L // Advance past 1.5s dedup window between independent test prompts
            val outcome = router.tryHandle(
                prompt = item.prompt,
                irDevices = devFlow.value,
                iotDevices = iotList,
                groups = emptyList(),
            )
            if (item.expectHandled) {
                assertTrue("Expected deterministic hit for '${item.prompt}'", outcome != null)
                if (item.expectedStatusPrefix != null) {
                    assertTrue(
                        "Prompt '${item.prompt}' got ${outcome!!.toolResult.status}, expected ${item.expectedStatusPrefix}",
                        outcome.toolResult.status == item.expectedStatusPrefix,
                    )
                }
            } else {
                assertTrue("Expected LLM fallback (null) for '${item.prompt}'", outcome == null)
                val bucket = AssistantContextBudget.classifyIntent(item.prompt)
                val estTokens = AssistantContextBudget.estimatePromptOverheadTokens(executor.toolSchemasForBucket(bucket))
                assertTrue("LLM fallback '$bucket' exceeded token cap: $estTokens", estTokens < 650)
            }
            passed++
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("BILINGUAL_SUITE_PASSED=$passed/${cases.size} elapsed_ms=${"%.2f".format(elapsedMs)}")
        assertTrue("All ${cases.size} bilingual test cases must pass", passed == cases.size && cases.size >= 100)
        assertTrue("No schedules saved without user button confirmation", rules.value.isEmpty())
    }
}
