package com.remoteplus.core.iot.transport

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

interface DeviceTransport {
    val transportType: TransportType
    suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState>
    suspend fun execute(
        device: SmartDevice,
        command: UniversalCommand,
        previousState: SmartDeviceState?,
    ): UniversalDispatchResult
}

/**
 * Single unified dispatcher across both Infrared (`IrDispatcher`) and Smart Home IoT (`DeviceTransport`).
 * Enforces in deterministic order:
 * 1. Request ID deduplication
 * 2. Device capability check
 * 3. Distinct App Child Lock & Physical Child Lock (un-bypassable by AI or standard scenes)
 * 4. Anti Rapid-Tap cooldown per device
 * 5. High-risk load guard
 * 6. Bounded per-device serial queue & deadline without blind write retries
 */
class UniversalDeviceDispatcher(
    private val smartRepo: SmartHomeRepository,
    private val deviceRepo: DeviceRepository,
    private val irCatalog: UniversalDeviceCatalog,
    private val irDispatcher: IrDispatcher,
    private val energyEngine: EnergyEngine,
    transports: List<DeviceTransport>,
    private val encodeAcState: (AcProtocol, DesiredAcState) -> NativeEncodeResult = NativeBridge::encodeAcState,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val transportMap: Map<TransportType, DeviceTransport> = transports.associateBy { it.transportType }
    private val deviceMutexes = ConcurrentHashMap<Long, Mutex>()
    private val queuedCounts = ConcurrentHashMap<Long, Int>()
    private val lastMutateTimestampMs = ConcurrentHashMap<Long, Long>()
    private val seenLock = Any()
    private val seenRequestIds = LinkedHashSet<String>()

    suspend fun refreshIotDeviceState(deviceId: Long): UniversalDispatchResult {
        val device = smartRepo.getIotDevice(deviceId)
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "IoT device not found.", "iot:$deviceId")
        val transport = transportMap[device.transportType]
            ?: return UniversalDispatchResult(
                UniversalDispatchStatus.UNSUPPORTED,
                "Transport ${device.transportType.label} unsupported.",
                device.universalId,
                device.name,
            )
        val prev = smartRepo.getIotDeviceState(deviceId)
        return transport.readState(device, prev).fold(
            onSuccess = { nextState ->
                smartRepo.saveIotDeviceState(nextState)
                recordTelemetryIfPresent(device, nextState)
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.CONFIRMED,
                    message = "${device.name} telemetry refreshed.",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = nextState,
                )
            },
            onFailure = { err ->
                val offline = (prev ?: SmartDeviceState(deviceId = deviceId)).copy(
                    online = false,
                    confirmationSource = StateConfirmationSource.OFFLINE,
                    lastError = err.message ?: "Read failed",
                )
                smartRepo.saveIotDeviceState(offline)
                UniversalDispatchResult(
                    status = UniversalDispatchStatus.OFFLINE,
                    message = err.message ?: "${device.name} unreachable",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                    confirmedState = offline,
                )
            },
        )
    }

    suspend fun dispatch(command: UniversalCommand): UniversalDispatchResult {
        if (command.requestId.isBlank()) {
            return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Missing requestId.", command.targetUniversalId)
        }
        if (!rememberRequestId(command.requestId)) {
            return UniversalDispatchResult(
                status = UniversalDispatchStatus.DUPLICATE,
                message = "Duplicate command suppressed (${command.requestId}).",
                targetUniversalId = command.targetUniversalId,
            )
        }

        val target = command.targetUniversalId.trim()
        return when {
            target.startsWith("group:") -> dispatchGroup(target, command)
            target.startsWith("ir:") -> dispatchInfrared(target, command)
            target.startsWith("iot:") -> dispatchIot(target, command)
            else -> UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Unknown target format '$target'.", target)
        }
    }

    private suspend fun dispatchGroup(groupTarget: String, command: UniversalCommand): UniversalDispatchResult {
        val groupId = groupTarget.removePrefix("group:").toLongOrNull()
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Invalid group ID.", groupTarget)
        val group = smartRepo.getDeviceGroup(groupId)
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Room group not found.", groupTarget)
        if (group.memberDeviceIds.isEmpty()) {
            return UniversalDispatchResult(
                UniversalDispatchStatus.UNSUPPORTED,
                "Group '${group.name}' has no assigned devices.",
                groupTarget,
                group.name,
            )
        }
        val outcomes = group.memberDeviceIds.mapIndexed { idx, memberId ->
            dispatch(
                command.copy(
                    requestId = "${command.requestId}-g$idx",
                    targetUniversalId = memberId,
                ),
            )
        }
        val okCount = outcomes.count {
            it.status == UniversalDispatchStatus.CONFIRMED ||
                it.status == UniversalDispatchStatus.ACKNOWLEDGED ||
                it.status == UniversalDispatchStatus.SENT_UNVERIFIED
        }
        val overall = when {
            okCount == outcomes.size -> {
                if (outcomes.all { it.status == UniversalDispatchStatus.CONFIRMED }) UniversalDispatchStatus.CONFIRMED
                else UniversalDispatchStatus.ACKNOWLEDGED
            }
            outcomes.any { it.status == UniversalDispatchStatus.LOCKED } && okCount == 0 ->
                UniversalDispatchStatus.LOCKED
            okCount > 0 -> UniversalDispatchStatus.ACKNOWLEDGED
            else -> outcomes.firstOrNull()?.status ?: UniversalDispatchStatus.FAILED
        }
        val msg = "Group '${group.name}': $okCount/${outcomes.size} device(s) succeeded."
        logExecution(command.source, group.name, command.action.name, overall.name, msg)
        return UniversalDispatchResult(
            status = overall,
            message = msg,
            targetUniversalId = groupTarget,
            deviceName = group.name,
            childOutcomes = outcomes,
        )
    }

    private suspend fun dispatchIot(iotTarget: String, command: UniversalCommand): UniversalDispatchResult {
        val id = iotTarget.removePrefix("iot:").toLongOrNull()
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Invalid IoT ID.", iotTarget)
        val device = smartRepo.getIotDevice(id)
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Smart device not found.", iotTarget)

        val requiredCap = requiredCapability(command.action)
        if (requiredCap != null && requiredCap !in device.capabilities) {
            return recordOutcome(
                device = device,
                command = command,
                result = UniversalDispatchResult(
                    status = UniversalDispatchStatus.UNSUPPORTED,
                    message = "${device.name} does not support ${command.action.name}.",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                ),
            )
        }

        val mutating = isStateMutating(command.action)

        // App Child Lock: blocks ALL sources (Manual UI, AI, Automation, Scene) unless explicitly unlocked via Biometric/PIN.
        val sceneExceptionAllowed = command.source == CommandSource.SCENE && device.bypassAllowedInScenes
        if (device.appChildLock && mutating && !command.authenticatedUnlock && !sceneExceptionAllowed) {
            return recordOutcome(
                device = device,
                command = command,
                result = UniversalDispatchResult(
                    status = UniversalDispatchStatus.LOCKED,
                    message = "${device.name} is protected by App Child Lock. Authenticate with PIN or Biometric to unlock.",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                ),
            )
        }

        // Physical Child Lock guard (Tuya DP 41 / firmware capability)
        if (device.physicalChildLock && mutating && command.action != UniversalActionType.SET_PHYSICAL_CHILD_LOCK) {
            return recordOutcome(
                device = device,
                command = command,
                result = UniversalDispatchResult(
                    status = UniversalDispatchStatus.LOCKED,
                    message = "${device.name} has Physical Child Lock enabled on device.",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                ),
            )
        }

        // High-risk appliance interlock (locks, garage doors, breakers, heaters, valves, ovens, EV chargers, pumps)
        val highRiskMutating = command.action in setOf(
            UniversalActionType.POWER_ON,
            UniversalActionType.OPEN_COVER,
            UniversalActionType.UNLOCK_DEVICE,
            UniversalActionType.VACUUM_START,
            UniversalActionType.SET_CUSTOM_DP,
            UniversalActionType.SET_BRIGHTNESS,
        )
        if ((device.isHighRiskLoad || device.requiresHighRiskConfirm || device.category.isHighRisk) &&
            highRiskMutating &&
            !command.confirmHighRisk
        ) {
            return recordOutcome(
                device = device,
                command = command,
                result = UniversalDispatchResult(
                    status = UniversalDispatchStatus.LOCKED,
                    message = "${device.name} (${device.category.labelEn}) is a high-risk appliance; explicit confirmation required.",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                ),
            )
        }

        // Anti Rapid-Tap cooldown per device (relay switching debounce without blocking UI thread)
        val now = clockMs()
        if (mutating && (command.action == UniversalActionType.POWER_ON || command.action == UniversalActionType.POWER_OFF || command.action == UniversalActionType.TOGGLE_POWER)) {
            val prevSend = lastMutateTimestampMs[id] ?: 0L
            if (prevSend > 0L && (now - prevSend) < device.cooldownMs) {
                return UniversalDispatchResult(
                    status = UniversalDispatchStatus.RATE_LIMITED,
                    message = "Anti rapid-tap cooldown active for ${device.name} (${device.cooldownMs} ms).",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                )
            }
        }

        val currentQueued = queuedCounts[id] ?: 0
        if (currentQueued >= MAX_PER_DEVICE_QUEUED) {
            return UniversalDispatchResult(
                status = UniversalDispatchStatus.RATE_LIMITED,
                message = "Command queue busy for ${device.name}.",
                targetUniversalId = iotTarget,
                deviceName = device.name,
            )
        }

        val transport = transportMap[device.transportType]
            ?: return recordOutcome(
                device = device,
                command = command,
                result = UniversalDispatchResult(
                    status = UniversalDispatchStatus.UNSUPPORTED,
                    message = "Adapter ${device.transportType.label} is not available for ${device.name}.",
                    targetUniversalId = iotTarget,
                    deviceName = device.name,
                ),
            )

        queuedCounts[id] = currentQueued + 1
        val mutex = deviceMutexes.getOrPut(id) { Mutex() }
        return try {
            val execResult = withTimeoutOrNull(command.deadlineMs) {
                mutex.withLock {
                    val prevState = smartRepo.getIotDeviceState(id)
                    val resolvedCmd = if (command.action == UniversalActionType.TOGGLE_POWER) {
                        val nextOn = !(prevState?.powerOn ?: false)
                        command.copy(action = if (nextOn) UniversalActionType.POWER_ON else UniversalActionType.POWER_OFF)
                    } else {
                        command
                    }
                    if (mutating) lastMutateTimestampMs[id] = clockMs()
                    transport.execute(device, resolvedCmd, prevState)
                }
            } ?: UniversalDispatchResult(
                status = UniversalDispatchStatus.TIMEOUT,
                message = "Command timed out after ${command.deadlineMs} ms; relay state may be uncertain (not auto-retried).",
                targetUniversalId = iotTarget,
                deviceName = device.name,
            )

            execResult.confirmedState?.let { nextState ->
                smartRepo.saveIotDeviceState(nextState)
                if (nextState.physicalChildLock != device.physicalChildLock) {
                    smartRepo.saveIotDevice(device.copy(physicalChildLock = nextState.physicalChildLock))
                }
                recordTelemetryIfPresent(device, nextState)
            }
            if (command.action == UniversalActionType.SET_PHYSICAL_CHILD_LOCK && execResult.status == UniversalDispatchStatus.CONFIRMED) {
                smartRepo.saveIotDevice(device.copy(physicalChildLock = command.boolParam ?: false))
            }
            recordOutcome(device, command, execResult)
        } finally {
            queuedCounts.compute(id) { _, c -> ((c ?: 1) - 1).coerceAtLeast(0) }
        }
    }

    private suspend fun dispatchInfrared(irTarget: String, command: UniversalCommand): UniversalDispatchResult {
        val id = irTarget.removePrefix("ir:").toLongOrNull()
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Invalid IR device ID.", irTarget)
        val device = deviceRepo.getDevice(id)
            ?: return UniversalDispatchResult(UniversalDispatchStatus.FAILED, "Saved IR device not found.", irTarget)

        val resolvedFrame: IrFrame? = when {
            command.irFrame != null -> command.irFrame
            device.category == DeviceCategory.AC -> {
                val acProto = AcProtocol.resolve(device.profileId, device.brand, device.model, device.protocolLabel)
                val prevAc = deviceRepo.getDesiredAcState(id) ?: DesiredAcState(deviceId = id, protocol = acProto)
                val cmdAcState = command.acState
                val requestedAc = cmdAcState ?: prevAc
                val nextPowerOn = when (command.action) {
                    UniversalActionType.POWER_ON -> true
                    UniversalActionType.POWER_OFF -> false
                    else -> requestedAc.powerOn
                }
                val resolvedTrigger = when {
                    command.action == UniversalActionType.POWER_OFF -> AcCommandTrigger.POWER_OFF
                    cmdAcState != null && cmdAcState.trigger != AcCommandTrigger.FULL_STATE -> cmdAcState.trigger
                    command.action == UniversalActionType.POWER_ON || (!prevAc.powerOn && nextPowerOn) -> AcCommandTrigger.POWER_ON
                    else -> AcCommandTrigger.FULL_STATE
                }
                val targetAc = requestedAc.copy(
                    protocol = acProto,
                    powerOn = nextPowerOn,
                    trigger = resolvedTrigger,
                    updatedAtEpochMs = clockMs(),
                )
                when (val enc = encodeAcState(acProto, targetAc)) {
                    is NativeEncodeResult.Ready -> {
                        deviceRepo.saveDesiredAcState(targetAc)
                        enc.frame
                    }
                    else -> null
                }
            }
            else -> {
                val signalName = when (command.action) {
                    UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF, UniversalActionType.TOGGLE_POWER ->
                        command.strParam?.takeIf { it.isNotBlank() } ?: "Power"
                    else -> command.strParam?.takeIf { it.isNotBlank() } ?: command.action.name
                }
                when (val bundled = irCatalog.loadIrProfile(device.profileId)) {
                    is TvProfileLoadResult.Ready -> {
                        val tvAct = TvAction.fromSignalName(signalName)
                        (tvAct?.let { bundled.profile.findSignal(it) } ?: bundled.profile.findSignalByName(signalName))?.frame
                    }
                    else -> deviceRepo.getCustomProfile(device.profileId)?.signals?.firstOrNull {
                        it.name.equals(signalName, ignoreCase = true) ||
                            (TvAction.fromSignalName(signalName) != null && TvAction.fromSignalName(it.name) == TvAction.fromSignalName(signalName))
                    }?.let { IrFrame(it.carrierHz, it.timingsUs.toIntArray()) }
                }
            }
        }

        if (resolvedFrame == null) {
            return UniversalDispatchResult(
                status = UniversalDispatchStatus.UNSUPPORTED,
                message = "No matching IR frame for '${device.name}'.",
                targetUniversalId = irTarget,
                deviceName = device.name,
            )
        }
        val receipt = irDispatcher.send(
            requestId = command.requestId,
            frame = resolvedFrame,
            signatureKey = "$irTarget:${resolvedFrame.carrierHz}:${resolvedFrame.copyTimingsUs().contentHashCode()}",
        )
        val status = when (receipt) {
            IrSendReceipt.SENT_UNVERIFIED -> UniversalDispatchStatus.SENT_UNVERIFIED
            IrSendReceipt.NO_EMITTER, IrSendReceipt.UNSUPPORTED_CARRIER -> UniversalDispatchStatus.UNSUPPORTED
            IrSendReceipt.DUPLICATE -> UniversalDispatchStatus.DUPLICATE
            IrSendReceipt.BUSY, IrSendReceipt.COOLDOWN_DEBOUNCED -> UniversalDispatchStatus.RATE_LIMITED
            IrSendReceipt.QUEUE_TIMEOUT -> UniversalDispatchStatus.TIMEOUT
            else -> UniversalDispatchStatus.FAILED
        }
        val msg = if (status == UniversalDispatchStatus.SENT_UNVERIFIED) {
            "IR transmitted to '${device.name}'; physical state is unverified."
        } else {
            "IR aborted: ${receipt.name}"
        }
        deviceRepo.recordCommandReceipt(
            CommandReceipt(
                deviceId = device.id,
                deviceName = device.name,
                actionLabel = command.action.name,
                statusLabel = receipt.name,
                detail = msg,
                timestampEpochMs = clockMs(),
            ),
        )
        logExecution(command.source, device.name, command.action.name, status.name, msg)
        return UniversalDispatchResult(status, msg, irTarget, device.name)
    }

    private suspend fun recordTelemetryIfPresent(device: SmartDevice, state: SmartDeviceState) {
        if (state.activePowerW == null && state.cumulativeKwh == null) return
        val ts = state.lastSeenEpochMs.takeIf { it > 0L } ?: clockMs()
        energyEngine.recordSample(
            EnergySample(
                deviceId = device.id,
                sourceKey = "iot:${device.id}:$ts",
                timestampEpochMs = ts,
                powerW = state.activePowerW,
                voltageV = state.voltageV,
                currentMa = state.currentMa,
                cumulativeKwh = state.cumulativeKwh,
                isMeasuredCumulative = state.cumulativeKwh != null,
            ),
        )
    }

    private suspend fun recordOutcome(
        device: SmartDevice,
        command: UniversalCommand,
        result: UniversalDispatchResult,
    ): UniversalDispatchResult {
        val now = clockMs()
        deviceRepo.recordCommandReceipt(
            CommandReceipt(
                deviceId = device.id,
                deviceName = device.name,
                actionLabel = command.action.name,
                statusLabel = result.status.name,
                detail = result.message,
                timestampEpochMs = now,
            ),
        )
        logExecution(command.source, device.name, command.action.name, result.status.name, result.message)
        return result
    }

    private suspend fun logExecution(
        source: CommandSource,
        targetSummary: String,
        actionSummary: String,
        status: String,
        detail: String,
    ) {
        val now = clockMs()
        smartRepo.recordExecutionLog(
            ExecutionLog(
                executionId = "cmd-$source-$now-${targetSummary.hashCode()}",
                source = source.name,
                targetSummary = targetSummary,
                actionSummary = actionSummary,
                status = status,
                detail = detail,
                timestampEpochMs = now,
            ),
        )
    }

    private fun requiredCapability(action: UniversalActionType): DeviceCapability? = when (action) {
        UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF, UniversalActionType.TOGGLE_POWER -> DeviceCapability.POWER
        UniversalActionType.SET_BRIGHTNESS -> DeviceCapability.BRIGHTNESS
        UniversalActionType.SET_COLOR_TEMP -> DeviceCapability.COLOR_TEMP
        UniversalActionType.SET_RGB -> DeviceCapability.RGB_COLOR
        UniversalActionType.SET_PHYSICAL_CHILD_LOCK -> DeviceCapability.PHYSICAL_CHILD_LOCK
        UniversalActionType.SET_RELAY_RESTORE -> DeviceCapability.RELAY_RESTORE
        UniversalActionType.SET_LED_MODE -> DeviceCapability.LED_MODE
        UniversalActionType.SET_COUNTDOWN -> DeviceCapability.NATIVE_COUNTDOWN
        UniversalActionType.SET_INCHING -> DeviceCapability.INCHING
        UniversalActionType.CLEAR_ENERGY_HARDWARE -> DeviceCapability.ENERGY_CLEAR_HARDWARE
        UniversalActionType.SET_CURTAIN_POSITION,
        UniversalActionType.OPEN_COVER,
        UniversalActionType.CLOSE_COVER,
        UniversalActionType.STOP_COVER,
        -> DeviceCapability.CURTAIN_POSITION
        UniversalActionType.AC_CONTROL -> DeviceCapability.AC_FULL_STATE
        UniversalActionType.LOCK_DEVICE,
        UniversalActionType.UNLOCK_DEVICE,
        UniversalActionType.VACUUM_START,
        UniversalActionType.VACUUM_PAUSE,
        UniversalActionType.VACUUM_DOCK,
        UniversalActionType.SET_CUSTOM_DP,
        UniversalActionType.IR_SIGNAL,
        UniversalActionType.DELAY_SECONDS,
        UniversalActionType.TRIGGER_SCENE,
        UniversalActionType.SEND_LOCAL_NOTIFICATION,
        -> null
    }

    private fun isStateMutating(action: UniversalActionType): Boolean = when (action) {
        UniversalActionType.POWER_ON,
        UniversalActionType.POWER_OFF,
        UniversalActionType.TOGGLE_POWER,
        UniversalActionType.SET_BRIGHTNESS,
        UniversalActionType.SET_COLOR_TEMP,
        UniversalActionType.SET_RGB,
        UniversalActionType.SET_PHYSICAL_CHILD_LOCK,
        UniversalActionType.SET_RELAY_RESTORE,
        UniversalActionType.SET_LED_MODE,
        UniversalActionType.SET_COUNTDOWN,
        UniversalActionType.SET_INCHING,
        UniversalActionType.CLEAR_ENERGY_HARDWARE,
        UniversalActionType.SET_CURTAIN_POSITION,
        UniversalActionType.OPEN_COVER,
        UniversalActionType.CLOSE_COVER,
        UniversalActionType.STOP_COVER,
        UniversalActionType.LOCK_DEVICE,
        UniversalActionType.UNLOCK_DEVICE,
        UniversalActionType.VACUUM_START,
        UniversalActionType.VACUUM_PAUSE,
        UniversalActionType.VACUUM_DOCK,
        UniversalActionType.SET_CUSTOM_DP,
        UniversalActionType.AC_CONTROL,
        UniversalActionType.IR_SIGNAL,
        -> true
        UniversalActionType.DELAY_SECONDS,
        UniversalActionType.TRIGGER_SCENE,
        UniversalActionType.SEND_LOCAL_NOTIFICATION,
        -> false
    }

    private fun rememberRequestId(requestId: String): Boolean = synchronized(seenLock) {
        if (!seenRequestIds.add(requestId)) return@synchronized false
        while (seenRequestIds.size > MAX_REMEMBERED_IDS) {
            val oldest = seenRequestIds.first()
            seenRequestIds.remove(oldest)
        }
        true
    }

    private companion object {
        const val MAX_PER_DEVICE_QUEUED = 3
        const val MAX_REMEMBERED_IDS = 256
    }
}
