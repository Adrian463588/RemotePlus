package com.remoteplus.core.iot

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalDispatcherAutomationLockTest {

    private class InMemorySmartRepo : SmartHomeRepository {
        val devices = mutableMapOf<Long, SmartDevice>()
        val states = mutableMapOf<Long, SmartDeviceState>()
        val groups = mutableMapOf<Long, DeviceGroup>()
        val rules = mutableMapOf<Long, AutomationRule>()
        val scenes = mutableMapOf<Long, Scene>()
        val logs = mutableListOf<ExecutionLog>()

        override suspend fun getDeviceGroup(groupId: Long): DeviceGroup? = groups[groupId]
        override suspend fun getIotDevice(id: Long): SmartDevice? = devices[id]
        override suspend fun saveIotDevice(device: SmartDevice): Long {
            devices[device.id] = device
            return device.id
        }
        override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = states[deviceId]
        override suspend fun saveIotDeviceState(state: SmartDeviceState) { states[state.deviceId] = state }
        override suspend fun recordEnergySample(sample: EnergySample): Boolean = true
        override suspend fun getAutomationRule(id: Long): AutomationRule? = rules[id]
        override suspend fun saveAutomationRule(rule: AutomationRule): Long {
            rules[rule.id] = rule
            return rule.id
        }
        override suspend fun getScene(id: Long): Scene? = scenes[id]
        override suspend fun saveScene(scene: Scene): Long {
            scenes[scene.id] = scene
            return scene.id
        }
        override suspend fun hasExecutionId(executionId: String): Boolean = logs.any { it.executionId == executionId }
        override suspend fun recordExecutionLog(log: ExecutionLog): Boolean {
            if (logs.any { it.executionId == log.executionId }) return false
            logs.add(log)
            return true
        }
    }

    private class FakeDeviceRepo : DeviceRepository {
        val receipts = mutableListOf<CommandReceipt>()
        override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
        override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
        override suspend fun getDevice(id: Long): PairedDevice? = null
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean = true
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) { receipts.add(receipt) }
    }

    private class RecordingTuyaTransport : DeviceTransport {
        override val transportType: TransportType = TransportType.TUYA_LAN
        val executedCommands = mutableListOf<UniversalCommand>()
        var failIds = setOf<Long>()

        override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
            Result.success(SmartDeviceState(device.id, online = true, powerOn = true, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))

        override suspend fun execute(
            device: SmartDevice,
            command: UniversalCommand,
            previousState: SmartDeviceState?,
        ): UniversalDispatchResult {
            if (device.id in failIds) {
                return UniversalDispatchResult(UniversalDispatchStatus.OFFLINE, "Offline", device.universalId, device.name)
            }
            executedCommands.add(command)
            val nextOn = when (command.action) {
                UniversalActionType.POWER_ON -> true
                UniversalActionType.POWER_OFF -> false
                else -> previousState?.powerOn
            }
            return UniversalDispatchResult(
                status = UniversalDispatchStatus.CONFIRMED,
                message = "${device.name} confirmed",
                targetUniversalId = device.universalId,
                deviceName = device.name,
                confirmedState = SmartDeviceState(device.id, online = true, powerOn = nextOn, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
            )
        }
    }

    private fun buildEnv(nowProvider: () -> Long): Triple<InMemorySmartRepo, RecordingTuyaTransport, UniversalDeviceDispatcher> {
        val repo = InMemorySmartRepo()
        val devRepo = FakeDeviceRepo()
        val transport = RecordingTuyaTransport()
        val energy = EnergyEngine(repo, nowProvider)
        val irDisp = IrDispatcher(object : IrTransport {
            override fun capabilities(): IrCapabilities = IrCapabilities.NoEmitter
            override fun transmit(frame: IrFrame) {}
        })
        val catalog = UniversalDeviceCatalog(readAssetBytes = { null }, decodeProfileBytes = { com.remoteplus.core.nativebridge.IrProfileDecodeResult.Rejected })
        val disp = UniversalDeviceDispatcher(
            smartRepo = repo,
            deviceRepo = devRepo,
            irCatalog = catalog,
            irDispatcher = irDisp,
            energyEngine = energy,
            transports = listOf(transport),
            clockMs = nowProvider,
        )
        return Triple(repo, transport, disp)
    }

    @Test
    fun `app child lock and rapid tap block writes across manual ai scenes and schedules`() = runTest {
        var now = 10_000L
        val (repo, transport, disp) = buildEnv { now }
        val pompa = SmartDevice(
            id = 1L,
            externalId = "pompa-1",
            name = "Pompa",
            room = "Yard",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
            appChildLock = true,
            cooldownMs = 1_500L,
        )
        repo.devices[1L] = pompa

        // Manual, AI, Scene, Schedule MUST all be LOCKED when appChildLock = true
        for (src in listOf(CommandSource.MANUAL_UI, CommandSource.AI_ASSISTANT, CommandSource.SCENE, CommandSource.AUTOMATION_SCHEDULE)) {
            val res = disp.dispatch(UniversalCommand("r-$src", "iot:1", UniversalActionType.POWER_OFF, src))
            assertEquals("Source $src must be LOCKED", UniversalDispatchStatus.LOCKED, res.status)
        }
        assertEquals(0, transport.executedCommands.size)

        // Authenticated PIN/Biometric unlock succeeds once, then immediate second tap hits RATE_LIMITED
        val unlocked = disp.dispatch(UniversalCommand("r-auth-1", "iot:1", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI, authenticatedUnlock = true))
        assertEquals(UniversalDispatchStatus.CONFIRMED, unlocked.status)

        now += 400L // within 1500ms cooldown
        val rapid = disp.dispatch(UniversalCommand("r-auth-2", "iot:1", UniversalActionType.POWER_OFF, CommandSource.MANUAL_UI, authenticatedUnlock = true))
        assertEquals(UniversalDispatchStatus.RATE_LIMITED, rapid.status)

        now += 2_000L // past cooldown
        val second = disp.dispatch(UniversalCommand("r-auth-3", "iot:1", UniversalActionType.POWER_OFF, CommandSource.MANUAL_UI, authenticatedUnlock = true))
        assertEquals(UniversalDispatchStatus.CONFIRMED, second.status)
        assertEquals(2, transport.executedCommands.size)
    }

    @Test
    fun `room group batch dispatches multiple living room bulbs and isolates locked or offline bulbs`() = runTest {
        var now = 50_000L
        val (repo, transport, disp) = buildEnv { now }
        val b1 = SmartDevice(id = 11L, externalId = "b1", name = "Bulb 1", room = "Living Room", brand = "Tuya", model = "RGB", category = DeviceCategory.SMART_BULB, transportType = TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER))
        val b2 = b1.copy(id = 12L, externalId = "b2", name = "Bulb 2", appChildLock = true)
        val b3 = b1.copy(id = 13L, externalId = "b3", name = "Bulb 3")
        repo.devices[11L] = b1
        repo.devices[12L] = b2
        repo.devices[13L] = b3
        transport.failIds = setOf(13L)
        repo.groups[1L] = DeviceGroup(1L, 1L, "Living Room Lights", "Living Room", DeviceCategory.SMART_BULB, listOf("iot:11", "iot:12", "iot:13"))

        val batch = disp.dispatch(UniversalCommand("grp-1", "group:1", UniversalActionType.POWER_ON, CommandSource.AI_ASSISTANT))
        assertEquals(UniversalDispatchStatus.ACKNOWLEDGED, batch.status)
        assertEquals(3, batch.childOutcomes.size)
        assertEquals(UniversalDispatchStatus.CONFIRMED, batch.childOutcomes[0].status)
        assertEquals(UniversalDispatchStatus.LOCKED, batch.childOutcomes[1].status)
        assertEquals(UniversalDispatchStatus.OFFLINE, batch.childOutcomes[2].status)
    }

    @Test
    fun `automation handles overcharge cutoff duration and skips stale missed power on schedules`() = runTest {
        val zone = ZoneId.of("Asia/Jakarta")
        val schedTime = ZonedDateTime.of(2026, 11, 30, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
        var now = schedTime
        val (repo, transport, disp) = buildEnv { now }
        val plug = SmartDevice(
            id = 20L,
            externalId = "chg-1",
            name = "Charger Plug",
            room = "Bedroom",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
        )
        repo.devices[20L] = plug

        val engine = AutomationEngine(repo, disp, clockMs = { now })

        // Missed stale POWER_ON (>15 min late) must be skipped safely!
        val schedRule = AutomationRule(
            id = 1L,
            name = "Evening ON",
            ruleType = AutomationRuleType.SCHEDULE,
            hour = 18,
            minute = 0,
            daysOfWeekMask = 127,
            timezoneId = "Asia/Jakarta",
            missedRunPolicy = MissedRunPolicy.SKIP_STALE_ON,
            actions = listOf(AutomationAction("iot:20", "Charger Plug", UniversalActionType.POWER_ON)),
        )
        val missed = engine.evaluateScheduleRule(schedRule, scheduledTimeEpochMs = schedTime, nowEpochMs = schedTime + 20 * 60_000L)
        assertEquals("MISSED_SKIPPED", missed)
        assertEquals(0, transport.executedCommands.size)

        // Overcharge cutoff: < 3W for 40 min
        val cutoffRule = AutomationRule(
            id = 2L,
            name = "Charger Auto-Off",
            ruleType = AutomationRuleType.OVERCHARGE_CUTOFF,
            thresholdWatts = 3.0,
            belowWattsDurationMinutes = 40,
            actions = listOf(AutomationAction("iot:20", "Charger Plug", UniversalActionType.POWER_OFF)),
        )
        val activeState = SmartDeviceState(20L, online = true, powerOn = true, activePowerW = 1.8)
        assertTrue(engine.evaluateTelemetryTriggers(plug, activeState, listOf(cutoffRule), nowEpochMs = now).isEmpty())
        now += 41 * 60_000L
        val fired = engine.evaluateTelemetryTriggers(plug, activeState, listOf(cutoffRule), nowEpochMs = now)
        assertTrue(fired.single().contains("CONFIRMED"))
        assertEquals(UniversalActionType.POWER_OFF, transport.executedCommands.single().action)
    }

    @Test
    fun `ir ac protocol resolution and debounce cooldown status mapping work in universal dispatcher`() = runTest {
        var now = 20_000L
        val daikin = PairedDevice(
            id = 55L,
            pairingId = "p-daikin",
            profileId = "ac-daikin-arc433",
            brand = "Daikin",
            model = "ARC433",
            name = "Daikin AC",
            room = "Study",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        var savedAc: DesiredAcState? = null
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(listOf(daikin))
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(daikin)
            override suspend fun getDevice(id: Long): PairedDevice? = if (id == 55L) daikin else null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(55L)
            override suspend fun deleteDevice(id: Long): Boolean = true
            override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = savedAc
            override suspend fun saveDesiredAcState(state: DesiredAcState) {
                savedAc = state
            }
        }
        val smartRepo = InMemorySmartRepo()
        val irDisp = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities(): IrCapabilities = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) {}
            },
            debounceWindowMs = 120L,
            clockMs = { now },
        )
        val capturedProtos = mutableListOf<AcProtocol>()
        val disp = UniversalDeviceDispatcher(
            smartRepo = smartRepo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = irDisp,
            energyEngine = EnergyEngine(smartRepo),
            transports = emptyList(),
            encodeAcState = { proto, _ ->
                capturedProtos.add(proto)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3_500, 1_750, 450)))
            },
            clockMs = { now },
        )

        val first = disp.dispatch(UniversalCommand("ir-1", "ir:55", UniversalActionType.POWER_ON, CommandSource.AI_ASSISTANT))
        assertEquals(UniversalDispatchStatus.SENT_UNVERIFIED, first.status)
        assertEquals(listOf(AcProtocol.DAIKIN_ARC), capturedProtos)

        // Rapid duplicate tap within 120ms debounce window hits COOLDOWN_DEBOUNCED -> RATE_LIMITED
        now += 40L
        val rapid = disp.dispatch(UniversalCommand("ir-2", "ir:55", UniversalActionType.POWER_ON, CommandSource.MANUAL_UI))
        assertEquals(UniversalDispatchStatus.RATE_LIMITED, rapid.status)
    }

    @Test
    fun `smart off respects startup grace period hysteresis and rejects stale telemetry`() = runTest {
        var now = 1_735_000_000_000L
        val (repo, transport, disp) = buildEnv { now }
        val plug = SmartDevice(
            id = 31L,
            externalId = "chg-grace",
            name = "Desk Charger",
            room = "Study",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
        )
        repo.devices[31L] = plug
        val engine = AutomationEngine(repo, disp, clockMs = { now })
        val rule = AutomationRule(
            id = 9L,
            name = "Smart Off Desk",
            ruleType = AutomationRuleType.OVERCHARGE_CUTOFF,
            thresholdWatts = 5.0,
            belowWattsDurationMinutes = 10,
            durationMinutes = 5, // 5 min startup grace period
            actions = listOf(AutomationAction("iot:31", "Desk Charger", UniversalActionType.POWER_OFF)),
        )

        // 1. Stale telemetry must NOT start or advance cutoff even at very low power
        val staleState = SmartDeviceState(
            deviceId = 31L,
            online = true,
            powerOn = true,
            activePowerW = 1.0,
            lastSeenEpochMs = now - 600_000L,
            confirmationSource = StateConfirmationSource.STALE,
        )
        assertTrue(engine.evaluateTelemetryTriggers(plug, staleState, listOf(rule), nowEpochMs = now).isEmpty())

        // 2. Fresh low-power reading at t=0..4m (within 5m grace period) starts grace clock only
        val freshLow = SmartDeviceState(
            deviceId = 31L,
            online = true,
            powerOn = true,
            activePowerW = 2.0,
            lastSeenEpochMs = now,
            confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
        )
        assertTrue(engine.evaluateTelemetryTriggers(plug, freshLow, listOf(rule), nowEpochMs = now).isEmpty())
        now += 4 * 60_000L
        assertTrue(engine.evaluateTelemetryTriggers(plug, freshLow.copy(lastSeenEpochMs = now), listOf(rule), nowEpochMs = now).isEmpty())

        // 3. Past 5m grace period, observation window starts now; +1.0W spike resets hysteresis cleanly
        now += 2 * 60_000L
        assertTrue(engine.evaluateTelemetryTriggers(plug, freshLow.copy(lastSeenEpochMs = now), listOf(rule), nowEpochMs = now).isEmpty())
        now += 6 * 60_000L
        val normalLoad = freshLow.copy(activePowerW = 18.0, lastSeenEpochMs = now)
        assertTrue(engine.evaluateTelemetryTriggers(plug, normalLoad, listOf(rule), nowEpochMs = now).isEmpty())

        // 4. Restart low-power window: +9m must NOT fire yet, +11m fires exactly once
        now += 1 * 60_000L
        assertTrue(engine.evaluateTelemetryTriggers(plug, freshLow.copy(lastSeenEpochMs = now), listOf(rule), nowEpochMs = now).isEmpty())
        now += 9 * 60_000L
        assertTrue(engine.evaluateTelemetryTriggers(plug, freshLow.copy(lastSeenEpochMs = now), listOf(rule), nowEpochMs = now).isEmpty())
        now += 2 * 60_000L
        val triggered = engine.evaluateTelemetryTriggers(plug, freshLow.copy(lastSeenEpochMs = now), listOf(rule), nowEpochMs = now)
        assertEquals(1, triggered.size)
        assertEquals(UniversalActionType.POWER_OFF, transport.executedCommands.single().action)
    }

    @Test
    fun `universal dispatcher propagates POWER_ON and POWER_OFF triggers for samsung ac`() = runTest {
        val repo = InMemorySmartRepo()
        val samsungAc = PairedDevice(
            id = 41L,
            pairingId = "pair-samsung-41",
            profileId = "ac-samsung-ar09",
            brand = "Samsung",
            model = "Digital Inverter",
            name = "Samsung AC",
            room = "Bedroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        var savedAc: DesiredAcState? = null
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(listOf(samsungAc))
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(if (id == 41L) samsungAc else null)
            override suspend fun getDevice(id: Long): PairedDevice? = if (id == 41L) samsungAc else null
            override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(41L)
            override suspend fun deleteDevice(id: Long): Boolean = true
            override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = savedAc
            override suspend fun saveDesiredAcState(state: DesiredAcState) { savedAc = state }
            override suspend fun recordCommandReceipt(receipt: CommandReceipt) {}
        }
        val recordedTriggers = mutableListOf<Pair<Boolean, AcCommandTrigger>>()
        var now = 1_000L
        val disp = UniversalDeviceDispatcher(
            smartRepo = repo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }, decodeProfileBytes = { com.remoteplus.core.nativebridge.IrProfileDecodeResult.Rejected }),
            irDispatcher = IrDispatcher(object : IrTransport {
                override fun capabilities(): IrCapabilities = IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))
                override fun transmit(frame: IrFrame) {}
            }, clockMs = { now }),
            energyEngine = EnergyEngine(repo, { now }),
            transports = emptyList(),
            encodeAcState = { proto, state ->
                assertEquals(AcProtocol.SAMSUNG_AC, proto)
                recordedTriggers.add(state.powerOn to state.trigger)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(690, 17_844, 3_086, 8_864)), recordedTriggers.size)
            },
            clockMs = { now },
        )

        val onRes = disp.dispatch(UniversalCommand("cmd-on", "ir:41", UniversalActionType.POWER_ON, CommandSource.WIDGET))
        assertEquals(UniversalDispatchStatus.SENT_UNVERIFIED, onRes.status)
        now += 2_000L
        val offRes = disp.dispatch(UniversalCommand("cmd-off", "ir:41", UniversalActionType.POWER_OFF, CommandSource.WIDGET))
        assertEquals(UniversalDispatchStatus.SENT_UNVERIFIED, offRes.status)

        assertEquals(
            listOf(
                true to AcCommandTrigger.POWER_ON,
                false to AcCommandTrigger.POWER_OFF,
            ),
            recordedTriggers,
        )
    }
}
