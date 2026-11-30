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
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.Scene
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteAiAndToolExecutorTest {
    private class FakeTransport : IrTransport {
        val transmitted = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities =
            IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))

        override fun transmit(frame: IrFrame) {
            transmitted.add(frame)
        }
    }

    private class InMemoryAiRepo(initial: List<PairedDevice>) : DeviceRepository {
        private val devices = MutableStateFlow(initial)
        private val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val receipts = mutableListOf<CommandReceipt>()

        override fun observeDevices(): Flow<List<PairedDevice>> = devices
        override fun observeDevice(id: Long): Flow<PairedDevice?> = devices.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = devices.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean = true
        override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = acStates.value[deviceId]
        override suspend fun saveDesiredAcState(state: DesiredAcState) {
            acStates.value = acStates.value + (state.deviceId to state)
        }
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
            receipts.add(receipt)
        }
        override fun observeCustomProfiles(): Flow<List<CustomProfile>> = MutableStateFlow(emptyList())
    }

    private val bedroomAc = PairedDevice(
        id = 1L,
        pairingId = "pair-ac-1",
        profileId = "ac-lg-standard-28",
        brand = "LG",
        model = "Split AC",
        name = "AC Kamar",
        room = "Bedroom",
        createdAtEpochMs = 1L,
        category = DeviceCategory.AC,
    )

    private val livingAc = bedroomAc.copy(
        id = 2L,
        pairingId = "pair-ac-2",
        name = "AC Ruang Tamu",
        room = "Living Room",
    )

    private val sampleFrame = IrFrame(38_000, intArrayOf(8_500, 4_250, 550))

    @Test
    fun `validates model metadata rejects invalid extension and low disk space`() {
        assertNotNull(SafModelManager.validateCandidateMetadata("weights.gguf", 2_000_000L, 10_000_000_000L))
        assertNotNull(SafModelManager.validateCandidateMetadata("gemma.litertlm", 500L, 10_000_000_000L))
        assertNotNull(SafModelManager.validateCandidateMetadata("gemma.litertlm", 2_000_000_000L, 2_050_000_000L))
        assertEquals(null, SafModelManager.validateCandidateMetadata("gemma-4-E2B-it.litertlm", 2_000_000_000L, 3_000_000_000L))
    }

    @Test
    fun `ac control validates range encodes state and dispatches once with unverified notice`() = runTest {
        val repo = InMemoryAiRepo(listOf(bedroomAc))
        val transport = FakeTransport()
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }, decodeProfileBytes = { IrProfileDecodeResult.Rejected }),
            dispatcher = IrDispatcher(transport),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(sampleFrame, 0x880092B) },
        )

        val ok = executor.executeControlDevice(
            """{"device_name":"AC Kamar","power_on":true,"temp_c":24,"mode":"COOL","fan_speed":"AUTO"}""",
        )
        assertEquals("DISPATCHED", ok.status)
        assertEquals("SENT_UNVERIFIED", ok.receiptStatus)
        assertEquals(false, ok.verifiedHardwareFeedback)
        assertEquals(1, transport.transmitted.size)
        assertEquals(1, repo.receipts.size)
        assertEquals(24, repo.getDesiredAcState(1L)?.temperatureC)

        // Out-of-range temperature must be rejected cleanly with zero IR sends.
        val tooCold = executor.executeControlDevice("""{"device_id":1,"temp_c":10}""")
        assertEquals("INVALID_PARAMETERS", tooCold.status)
        assertEquals(1, transport.transmitted.size)
    }

    @Test
    fun `ambiguous device room all toggle power and malformed json are blocked safely`() = runTest {
        val repo = InMemoryAiRepo(listOf(bedroomAc, livingAc))
        val transport = FakeTransport()
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(transport),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(sampleFrame, 0) },
        )

        val ambiguous = executor.executeControlDevice("""{"category":"AC","temp_c":23}""")
        assertEquals("CLARIFICATION_REQUIRED", ambiguous.status)
        assertEquals(2, ambiguous.candidateNames.size)

        val roomAll = executor.executeControlDevice("""{"room":"Bedroom","scope":"all_in_room","action":"power_off"}""")
        assertEquals("CONFIRMATION_REQUIRED", roomAll.status)

        val toggleBlind = executor.executeControlDevice("""{"device_id":1,"action":"toggle_power"}""")
        assertEquals("CLARIFICATION_REQUIRED", toggleBlind.status)

        val badJson = executor.executeControlDevice("{not valid json")
        assertEquals("INVALID_PARAMETERS", badJson.status)

        assertTrue(transport.transmitted.isEmpty())
    }

    @Test
    fun `liteRtAiEngine manages session lifecycle and missing model error`() = runTest {
        val repo = InMemoryAiRepo(listOf(bedroomAc))
        val transport = FakeTransport()
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(transport),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(sampleFrame) },
        )

        val fakeSession = object : LocalInferenceSession {
            private var callback: ((ToolExecutionResult) -> Unit)? = null
            override fun initialize(
                modelPath: String,
                cacheDir: String,
                toolExecutor: RemoteToolExecutor,
                onTool: (ToolExecutionResult) -> Unit,
            ) {
                callback = onTool
            }

            override fun sendPrompt(prompt: String): String {
                val res = ToolExecutionResult("DISPATCHED", "AC Kamar set to 24°C", 1L, "AC Kamar", "SENT_UNVERIFIED")
                callback?.invoke(res)
                return "AC Kamar sudah diatur ke 24°C (status IR belum terverifikasi)."
            }

            override fun cancelActive() {}
            override fun close() {}
        }

        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = { fakeSession },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        assertTrue(aiEngine.ask("Hello") is AiTurnOutcome.ModelUnavailable)

        val loadRes = aiEngine.loadModel(ModelMetadata("gemma4", "gemma.litertlm", "/tmp/gemma.litertlm", 2048L, "abc", 1L))
        assertTrue(loadRes is AiTurnOutcome.Reply)

        val reply = aiEngine.ask("Atur AC kamar ke 24 derajat")
        assertTrue(reply is AiTurnOutcome.Reply)
        assertEquals(1, (reply as AiTurnOutcome.Reply).toolResults.size)

        aiEngine.unloadModel()
        assertEquals(false, aiEngine.isModelLoaded())
    }

    @Test
    fun `smart plug group energy schedule proposal and child lock enforcement work via tools`() = runTest {
        val devRepo = InMemoryAiRepo(listOf(bedroomAc))
        val irTransport = FakeTransport()
        val roomMiddle = HomeRoom(id = 10L, homeId = 1L, name = "Ruang Tengah")
        val pumpPlug = SmartDevice(
            id = 101L,
            homeId = 1L,
            externalId = "plug-pompa-1",
            name = "pompa",
            room = "Yard",
            brand = "Tuya",
            model = "Plug 16A",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(
                DeviceCapability.POWER,
                DeviceCapability.ENERGY_POWER_W,
                DeviceCapability.ENERGY_VOLTAGE_V,
                DeviceCapability.ENERGY_CURRENT_MA,
            ),
            createdAtEpochMs = 1_000L,
        )
        val bulbA = SmartDevice(
            id = 102L,
            homeId = 1L,
            externalId = "bulb-1",
            name = "Lampu 1",
            room = "Ruang Tengah",
            brand = "Tuya",
            model = "Bulb RGB",
            category = DeviceCategory.SMART_BULB,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS),
            createdAtEpochMs = 1_000L,
        )
        val bulbB = bulbA.copy(id = 103L, externalId = "bulb-2", name = "Lampu 2")
        val livingLights = DeviceGroup(
            id = 20L,
            homeId = 1L,
            name = "Lampu Ruang Tengah",
            roomName = "Ruang Tengah",
            category = DeviceCategory.SMART_BULB,
            memberDeviceIds = listOf(bulbA.universalId, bulbB.universalId),
        )

        val now = 1_735_000_000_000L
        val fakeSmartRepo = object : SmartHomeRepository {
            val iotMap = linkedMapOf(
                pumpPlug.id to pumpPlug,
                bulbA.id to bulbA,
                bulbB.id to bulbB,
            )
            val stateMap = linkedMapOf(
                pumpPlug.id to SmartDeviceState(
                    deviceId = pumpPlug.id,
                    online = true,
                    powerOn = true,
                    activePowerW = 124.5,
                    voltageV = 221.0,
                    currentMa = 560.0,
                    lastSeenEpochMs = now,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                ),
            )
            val groupMap = linkedMapOf(livingLights.id to livingLights)
            val savedRules = mutableListOf<AutomationRule>()
            val logs = mutableListOf<ExecutionLog>()

            override fun observeRooms(homeId: Long): Flow<List<HomeRoom>> = flowOf(listOf(roomMiddle))
            override fun observeDeviceGroups(homeId: Long): Flow<List<DeviceGroup>> = flowOf(groupMap.values.toList())
            override suspend fun getDeviceGroup(groupId: Long): DeviceGroup? = groupMap[groupId]
            override fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(iotMap.values.toList())
            override suspend fun getIotDevice(id: Long): SmartDevice? = iotMap[id]
            override suspend fun saveIotDevice(device: SmartDevice): Long {
                iotMap[device.id] = device
                return device.id
            }
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = stateMap[deviceId]
            override suspend fun saveIotDeviceState(state: SmartDeviceState) { stateMap[state.deviceId] = state }
            override suspend fun listEnergySamples(deviceId: Long): List<EnergySample> = listOf(
                EnergySample(deviceId = deviceId, sourceKey = "e1", timestampEpochMs = now - 3_600_000L, powerW = 100.0, voltageV = 220.0, currentMa = 450.0, cumulativeKwh = 1.0, isMeasuredCumulative = true),
                EnergySample(deviceId = deviceId, sourceKey = "e2", timestampEpochMs = now, powerW = 124.5, voltageV = 221.0, currentMa = 560.0, cumulativeKwh = 1.2, isMeasuredCumulative = true),
            )
            override suspend fun recordEnergySample(sample: EnergySample): Boolean = true
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                savedRules.add(rule)
                return savedRules.size.toLong()
            }
            override fun observeScenes(): Flow<List<Scene>> = flowOf(emptyList())
            override suspend fun hasExecutionId(executionId: String): Boolean = logs.any { it.executionId == executionId }
            override suspend fun recordExecutionLog(log: ExecutionLog): Boolean = logs.add(log)
        }

        val recordedCommands = mutableListOf<UniversalCommand>()
        val fakeTuyaTransport = object : DeviceTransport {
            override val transportType: TransportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
                Result.success(fakeSmartRepo.stateMap[device.id] ?: SmartDeviceState(device.id, online = true, powerOn = true, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))

            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult {
                recordedCommands.add(command)
                val nextPower = when (command.action) {
                    com.remoteplus.core.model.UniversalActionType.POWER_ON -> true
                    com.remoteplus.core.model.UniversalActionType.POWER_OFF -> false
                    else -> previousState?.powerOn ?: true
                }
                val nextState = SmartDeviceState(
                    deviceId = device.id,
                    online = true,
                    powerOn = nextPower,
                    brightnessPct = command.intParam ?: previousState?.brightnessPct,
                    activePowerW = if (nextPower) previousState?.activePowerW ?: 85.0 else 0.0,
                    voltageV = previousState?.voltageV ?: 220.0,
                    currentMa = if (nextPower) previousState?.currentMa ?: 380.0 else 0.0,
                    lastSeenEpochMs = now,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                )
                return UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "${device.name} confirmed.", device.universalId, device.name, nextState)
            }
        }

        val energyEngine = EnergyEngine(fakeSmartRepo, clockMs = { now })
        val uniDispatcher = UniversalDeviceDispatcher(
            smartRepo = fakeSmartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = IrDispatcher(irTransport),
            energyEngine = energyEngine,
            transports = listOf(fakeTuyaTransport),
            clockMs = { now },
        )
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport),
            smartRepo = fakeSmartRepo,
            universalDispatcher = uniDispatcher,
            energyEngine = energyEngine,
            clockMs = { now },
        )

        // 1. Query real-time power & energy usage before turning OFF
        val powerRes = executor.executeGetCurrentPower("""{"device_name":"pompa"}""")
        assertEquals("OK", powerRes.status)
        assertTrue("Expected live watt reading in '${powerRes.message}'", powerRes.message.contains("124") && powerRes.message.contains("W"))

        val energyRes = executor.executeGetEnergyUsage("""{"device_name":"pompa","period":"DAY"}""")
        assertEquals("OK", energyRes.status)

        // 2. Control smart plug pompa
        val plugOff = executor.executeControlDevice("""{"device_name":"pompa","power_on":false}""")
        assertEquals("DISPATCHED", plugOff.status)
        assertEquals(true, plugOff.verifiedHardwareFeedback)
        assertEquals(false, fakeSmartRepo.stateMap[pumpPlug.id]?.powerOn)

        // 3. Control room group Lampu Ruang Tengah
        val groupCmd = executor.executeControlDevice("""{"device_name":"Lampu Ruang Tengah","brightness_pct":65}""")
        assertEquals("DISPATCHED", groupCmd.status)
        assertTrue(recordedCommands.count { it.targetUniversalId in listOf(bulbA.universalId, bulbB.universalId) } == 2)

        // 4. Propose persistent schedule (must require UI confirmation, never auto-persist)
        val proposal = executor.executeProposeAutomation("""{"device_name":"pompa","action":"POWER_OFF","hour":23,"minute":0}""", isSchedule = true)
        assertEquals("CONFIRMATION_REQUIRED", proposal.status)
        assertNotNull(proposal.proposalJson)
        assertTrue(fakeSmartRepo.savedRules.isEmpty())

        // 5. Child Lock security: lock succeeds, unlock blocked in AI, subsequent AI control blocked
        val locked = executor.executeSetChildLock("""{"device_name":"pompa","locked":true}""")
        assertEquals("DISPATCHED", locked.status)
        val unlockAttempt = executor.executeSetChildLock("""{"device_name":"pompa","locked":false}""")
        assertEquals("AUTHORIZATION_REQUIRED", unlockAttempt.status)
        val blockedControl = executor.executeControlDevice("""{"device_name":"pompa","power_on":true}""")
        assertEquals("LOCKED", blockedControl.status)
    }

    @Test
    fun `daikin ac extended capabilities and water heater safety confirmation work via ai tools`() = runTest {
        val daikinAc = PairedDevice(
            id = 30L,
            pairingId = "pair-daikin",
            profileId = "ac-daikin-arc433",
            brand = "Daikin",
            model = "ARC433",
            name = "Daikin Study AC",
            room = "Study",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        val heater = PairedDevice(
            id = 31L,
            pairingId = "pair-heater",
            profileId = "heater-delonghi-eco",
            brand = "DeLonghi",
            model = "Tower Heater",
            name = "Bath Heater",
            room = "Bathroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.WATER_HEATER,
        )
        val repo = InMemoryAiRepo(listOf(daikinAc, heater))
        val transport = FakeTransport()
        val encodedProtos = mutableListOf<AcProtocol>()
        val assetRoots = listOf(
            java.io.File("core/remote/src/main/assets"),
            java.io.File("../core/remote/src/main/assets"),
            java.io.File("../../core/remote/src/main/assets"),
        ).filter { it.isDirectory }
        val catalog = UniversalDeviceCatalog(
            readAssetBytes = { p -> assetRoots.map { java.io.File(it, p) }.firstOrNull(java.io.File::exists)?.readBytes() },
            decodeProfileBytes = {
                IrProfileDecodeResult.Ready(
                    listOf(
                        DecodedIrSignal("Power", sampleFrame),
                        DecodedIrSignal("Temp_up", sampleFrame),
                        DecodedIrSignal("Temp_dn", sampleFrame),
                    ),
                )
            },
        )
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = catalog,
            dispatcher = IrDispatcher(transport),
            encodeAcState = { proto, _ ->
                encodedProtos.add(proto)
                NativeEncodeResult.Ready(sampleFrame)
            },
        )

        val capRes = executor.executeGetCapabilities("""{"device_name":"Daikin Study AC"}""")
        assertEquals("OK", capRes.status)
        assertTrue(capRes.message.contains("quiet=true"))
        assertTrue(capRes.message.contains("sleep=false"))

        val unsupportedSleep = executor.executeControlDevice("""{"device_name":"Daikin Study AC","sleep":true}""")
        assertEquals("UNSUPPORTED_COMMAND", unsupportedSleep.status)

        val validQuietTimer = executor.executeControlDevice("""{"device_name":"Daikin Study AC","quiet":true,"timer_minutes":60}""")
        assertEquals("DISPATCHED", validQuietTimer.status)
        assertEquals(listOf(AcProtocol.DAIKIN_ARC), encodedProtos)
        val savedDaikin = repo.getDesiredAcState(daikinAc.id)!!
        assertEquals(AcProtocol.DAIKIN_ARC, savedDaikin.protocol)
        assertEquals(true, savedDaikin.quietMode)
        assertEquals(60, savedDaikin.timerMinutes)

        // Water heater requires confirm_risk=true for Temp_up and Power
        val heaterTempWarn = executor.executeControlDevice("""{"device_name":"Bath Heater","action":"temp_up"}""")
        assertEquals("CONFIRMATION_REQUIRED", heaterTempWarn.status)
        val heaterPowerWarn = executor.executeControlDevice("""{"device_name":"Bath Heater","action":"power"}""")
        assertEquals("CONFIRMATION_REQUIRED", heaterPowerWarn.status)

        val heaterConfirmed = executor.executeControlDevice("""{"device_name":"Bath Heater","action":"temp_up","confirm_risk":true}""")
        assertEquals("DISPATCHED", heaterConfirmed.status)
        assertEquals(2, transport.transmitted.size)
    }

    @Test
    fun `smart pump high risk gate new tuya tools and verified energy clear work end to end`() = runTest {
        val devRepo = InMemoryAiRepo(emptyList())
        val irTransport = FakeTransport()
        val now = 1_735_000_000_000L
        val pump = SmartDevice(
            id = 201L,
            externalId = "tuya-pump-201",
            name = "Pompa Taman",
            room = "Garden",
            brand = "Tuya",
            model = "Pump-20A",
            category = DeviceCategory.SMART_PUMP,
            transportType = TransportType.TUYA_LAN,
            dpsProfile = TuyaDpsProfile.TUYA_PUMP_PLUG,
            capabilities = TuyaDpsProfile.TUYA_PUMP_PLUG.capabilities,
            isHighRiskLoad = true,
        )
        val stateMap = linkedMapOf(
            pump.id to SmartDeviceState(pump.id, online = true, powerOn = false, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED, lastSeenEpochMs = now),
        )
        val samples = mutableListOf(
            EnergySample(deviceId = pump.id, sourceKey = "p1", timestampEpochMs = now - 600_000L, powerW = 450.0, voltageV = 220.0, currentMa = 2000.0, cumulativeKwh = 1.0, isMeasuredCumulative = true),
        )
        val rules = listOf(
            AutomationRule(id = 1L, name = "Garden Pump Off", ruleType = AutomationRuleType.AUTO_OFF, hour = 7, minute = 0, inchingSeconds = 120),
        )
        val fakeSmartRepo = object : SmartHomeRepository {
            override fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(listOf(pump))
            override suspend fun getIotDevice(id: Long): SmartDevice? = if (id == pump.id) pump else null
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = stateMap[deviceId]
            override suspend fun saveIotDeviceState(state: SmartDeviceState) { stateMap[state.deviceId] = state }
            override suspend fun listAutomationRules(): List<AutomationRule> = rules
            override suspend fun clearEnergyForDevice(deviceId: Long) { samples.removeAll { it.deviceId == deviceId } }
            override suspend fun countEnergySamples(deviceId: Long): Int = samples.count { it.deviceId == deviceId }
            override suspend fun recordExecutionLog(log: ExecutionLog): Boolean = true
        }
        val mockTransport = object : DeviceTransport {
            override val transportType: TransportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> = Result.success(stateMap[device.id]!!)
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "OK", device.universalId, device.name, stateMap[device.id]!!.copy(powerOn = command.action == UniversalActionType.POWER_ON))
        }
        val energyEngine = EnergyEngine(fakeSmartRepo, clockMs = { now })
        val uniDispatcher = UniversalDeviceDispatcher(
            smartRepo = fakeSmartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = IrDispatcher(irTransport),
            energyEngine = energyEngine,
            transports = listOf(mockTransport),
            clockMs = { now },
        )
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport),
            smartRepo = fakeSmartRepo,
            universalDispatcher = uniDispatcher,
            energyEngine = energyEngine,
            clockMs = { now },
        )

        val pumpWarn = executor.executeControlDevice("""{"device_name":"Pompa Taman","power_on":true}""")
        assertEquals("CONFIRMATION_REQUIRED", pumpWarn.status)

        val pumpOk = executor.executeControlDevice("""{"device_name":"Pompa Taman","power_on":true,"confirm_risk":true}""")
        assertEquals("DISPATCHED", pumpOk.status)

        val schedList = executor.executeGetSchedules("""{}""")
        assertEquals("OK", schedList.status)
        assertTrue(schedList.message.contains("Garden Pump Off"))

        val relaySet = executor.executeSetRelayStatus("""{"device_name":"Pompa Taman","relay_mode":"OFF"}""")
        assertEquals("DISPATCHED", relaySet.status)

        val ledSet = executor.executeSetLightMode("""{"device_name":"Pompa Taman","light_mode":"ALWAYS_OFF"}""")
        assertEquals("DISPATCHED", ledSet.status)

        val clearWarn = executor.executeClearEnergyData("""{"device_name":"Pompa Taman"}""")
        assertEquals("CONFIRMATION_REQUIRED", clearWarn.status)

        val clearOk = executor.executeClearEnergyData("""{"device_name":"Pompa Taman","confirm_clear":true}""")
        assertEquals("DISPATCHED", clearOk.status)
        assertTrue(clearOk.message.contains("remaining rows: 0"))
    }
}
