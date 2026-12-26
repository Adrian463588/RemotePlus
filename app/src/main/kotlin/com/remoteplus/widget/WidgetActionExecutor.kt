package com.remoteplus.widget

import com.remoteplus.core.ai.AssistantIntentRouter
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import java.util.UUID
import kotlinx.coroutines.flow.first

enum class WidgetDeviceKind {
    AC,
    TV,
    SMART_PLUG,
    SMART_BULB,
    UNAVAILABLE,
}

enum class WidgetRemoteAction {
    AC_POWER_TOGGLE,
    AC_TEMP_DOWN,
    AC_TEMP_UP,
    AC_MODE_NEXT,
    TV_POWER,
    TV_MUTE,
    TV_VOL_DOWN,
    TV_VOL_UP,
    TV_CH_DOWN,
    TV_CH_UP,
    IOT_POWER_TOGGLE,
    IOT_REFRESH,
    BULB_BRIGHTNESS_25,
    BULB_BRIGHTNESS_60,
    BULB_BRIGHTNESS_100,
}

data class WidgetConfigurableDevice(
    val targetUniversalId: String,
    val name: String,
    val room: String,
    val brand: String,
    val category: DeviceCategory,
    val transportBadge: String,
)

data class WidgetRemoteSnapshot(
    val targetUniversalId: String,
    val kind: WidgetDeviceKind,
    val title: String,
    val subtitle: String,
    val stateSummary: String,
    val isPoweredOn: Boolean,
    val isPositiveState: Boolean = true,
)

data class WidgetActionOutcome(
    val snapshot: WidgetRemoteSnapshot,
    val feedbackText: String,
    val isSuccess: Boolean,
)

data class WidgetAiResult(
    val prompt: String,
    val statusText: String,
    val isSuccess: Boolean,
    val affectedUniversalId: String? = null,
    val needsClarificationOrApp: Boolean = false,
)

/**
 * Shared application-layer coordinator for Home Screen widgets.
 * Delegates all hardware commands to [UniversalDeviceDispatcher] and natural-language prompts
 * to [AssistantIntentRouter] so no protocol or AI logic is duplicated outside existing core modules.
 */
class WidgetActionExecutor(
    private val deviceRepo: DeviceRepository,
    private val smartRepo: SmartHomeRepository,
    private val dispatcher: UniversalDeviceDispatcher,
    private val intentRouter: AssistantIntentRouter,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val requestIdProvider: () -> String = { "wgt-${UUID.randomUUID()}" },
) {
    suspend fun listConfigurableDevices(): List<WidgetConfigurableDevice> {
        val irDevices = runCatching { deviceRepo.observeDevices().first() }.getOrDefault(emptyList())
        val iotDevices = runCatching { smartRepo.observeIotDevices().first() }.getOrDefault(emptyList())
        val irItems = irDevices.map { d ->
            WidgetConfigurableDevice(
                targetUniversalId = "ir:${d.id}",
                name = d.name,
                room = d.room,
                brand = d.brand,
                category = d.category,
                transportBadge = "IR",
            )
        }
        val iotItems = iotDevices.map { d ->
            WidgetConfigurableDevice(
                targetUniversalId = d.universalId,
                name = d.name,
                room = d.room,
                brand = d.brand,
                category = d.category,
                transportBadge = if (d.transportType == TransportType.IR) "IR" else "LAN",
            )
        }
        return irItems + iotItems
    }

    suspend fun loadDeviceSnapshot(targetUniversalId: String?): WidgetRemoteSnapshot {
        val target = targetUniversalId?.trim().orEmpty()
        if (target.isEmpty()) {
            return WidgetRemoteSnapshot(
                targetUniversalId = "",
                kind = WidgetDeviceKind.UNAVAILABLE,
                title = "RemotePlus",
                subtitle = "No device linked",
                stateSummary = "Tap to choose device",
                isPoweredOn = false,
                isPositiveState = false,
            )
        }

        if (target.startsWith("ir:")) {
            val id = target.removePrefix("ir:").toLongOrNull()
            val dev = id?.let { deviceRepo.getDevice(it) }
            if (dev == null) {
                return unavailableSnapshot(target)
            }
            return buildIrSnapshot(target, dev)
        }

        if (target.startsWith("iot:")) {
            val id = target.removePrefix("iot:").toLongOrNull()
            val dev = id?.let { smartRepo.getIotDevice(it) }
            if (dev == null) {
                return unavailableSnapshot(target)
            }
            val state = smartRepo.getIotDeviceState(dev.id)
            return buildIotSnapshot(target, dev, state)
        }

        return unavailableSnapshot(target)
    }

    suspend fun executeRemoteAction(
        targetUniversalId: String,
        action: WidgetRemoteAction,
    ): WidgetActionOutcome {
        val target = targetUniversalId.trim()
        if (target.startsWith("ir:")) {
            val id = target.removePrefix("ir:").toLongOrNull()
            val dev = id?.let { deviceRepo.getDevice(it) }
            if (dev == null) {
                val missing = unavailableSnapshot(target)
                return WidgetActionOutcome(missing, "Device unavailable", isSuccess = false)
            }
            return executeIrAction(target, dev, action)
        }

        if (target.startsWith("iot:")) {
            val id = target.removePrefix("iot:").toLongOrNull()
            val dev = id?.let { smartRepo.getIotDevice(it) }
            if (dev == null) {
                val missing = unavailableSnapshot(target)
                return WidgetActionOutcome(missing, "Device unavailable", isSuccess = false)
            }
            return executeIotAction(target, dev, action)
        }

        val missing = unavailableSnapshot(target)
        return WidgetActionOutcome(missing, "Invalid device binding", isSuccess = false)
    }

    suspend fun executeAiPrompt(
        prompt: String,
        isIdPreferred: Boolean = false,
    ): WidgetAiResult {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            val emptyMsg = if (isIdPreferred) "Ketik perintah perangkat terlebih dahulu." else "Enter a device command first."
            return WidgetAiResult(prompt = clean, statusText = emptyMsg, isSuccess = false)
        }

        val irDevices = runCatching { deviceRepo.observeDevices().first() }.getOrDefault(emptyList())
        val iotDevices = runCatching { smartRepo.observeIotDevices().first() }.getOrDefault(emptyList())
        val groups = runCatching { smartRepo.observeDeviceGroups(1L).first() }.getOrDefault(emptyList())

        val outcome = intentRouter.tryHandle(
            prompt = clean,
            irDevices = irDevices,
            iotDevices = iotDevices,
            groups = groups,
            isIdPreferred = isIdPreferred,
        )

        if (outcome == null) {
            val noMatch = if (isIdPreferred) {
                "Perintah belum dikenali. Sebutkan nama perangkat & aksi (mis. \"Nyalakan AC LG\")."
            } else {
                "Command not matched. Name a saved device and action (e.g., \"Turn on LG AC\")."
            }
            return WidgetAiResult(prompt = clean, statusText = noMatch, isSuccess = false, needsClarificationOrApp = true)
        }

        val tool = outcome.toolResult
        val affectedId = routeToUniversalId(tool.navigationRoute)
        val ok = tool.status == "DISPATCHED" || tool.status == "OK" || tool.status == "LOCAL_DISPATCHED"
        val isIr = tool.receiptStatus == "SENT_UNVERIFIED" || affectedId?.startsWith("ir:") == true
        val concise = when {
            tool.status == "CLARIFICATION_REQUIRED" || tool.status == "CONFIRMATION_REQUIRED" ->
                outcome.replyText
            tool.status == "LOCKED" ->
                tool.message
            tool.status == "DEVICE_NOT_FOUND" || tool.status == "INVALID_PARAMETERS" ->
                outcome.replyText
            ok && affectedId != null -> formatConciseAiStatus(
                affectedId = affectedId,
                fallbackName = tool.deviceName ?: "Device",
                isIr = isIr,
                fallbackReply = outcome.replyText,
            )
            ok -> outcome.replyText
            else -> tool.message.ifBlank { outcome.replyText }
        }

        return WidgetAiResult(
            prompt = clean,
            statusText = concise,
            isSuccess = ok,
            affectedUniversalId = affectedId,
            needsClarificationOrApp = tool.status == "CLARIFICATION_REQUIRED" || tool.status == "CONFIRMATION_REQUIRED",
        )
    }

    suspend fun buildQuickPrompts(isIdPreferred: Boolean = false): List<String> {
        val irDevices = runCatching { deviceRepo.observeDevices().first() }.getOrDefault(emptyList())
        val iotDevices = runCatching { smartRepo.observeIotDevices().first() }.getOrDefault(emptyList())
        val prompts = mutableListOf<String>()
        irDevices.firstOrNull { it.category == DeviceCategory.AC }?.let { ac ->
            prompts += if (isIdPreferred) "Nyalakan ${ac.name}" else "Turn on ${ac.name}"
            prompts += if (isIdPreferred) "Matikan ${ac.name}" else "Turn off ${ac.name}"
        }
        if (prompts.size < 2) {
            iotDevices.firstOrNull()?.let { iot ->
                prompts += if (isIdPreferred) "Nyalakan ${iot.name}" else "Turn on ${iot.name}"
            } ?: irDevices.firstOrNull()?.let { ir ->
                prompts += if (isIdPreferred) "Nyalakan ${ir.name}" else "Turn on ${ir.name}"
            }
        }
        if (prompts.size < 2) {
            iotDevices.firstOrNull()?.let { iot ->
                prompts += if (isIdPreferred) "Matikan ${iot.name}" else "Turn off ${iot.name}"
            }
        }
        return prompts.distinct().take(2)
    }

    private suspend fun executeIrAction(
        target: String,
        dev: PairedDevice,
        action: WidgetRemoteAction,
    ): WidgetActionOutcome {
        val reqId = requestIdProvider()
        val command = if (dev.category == DeviceCategory.AC) {
            val proto = AcProtocol.resolve(dev.profileId, dev.brand, dev.model, dev.protocolLabel)
            val prev = deviceRepo.getDesiredAcState(dev.id) ?: DesiredAcState(deviceId = dev.id, protocol = proto)
            val targetAc = when (action) {
                WidgetRemoteAction.AC_POWER_TOGGLE -> {
                    val nextOn = !prev.powerOn
                    prev.copy(
                        protocol = proto,
                        powerOn = nextOn,
                        trigger = if (nextOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.POWER_OFF,
                        updatedAtEpochMs = clockMs(),
                    )
                }
                WidgetRemoteAction.AC_TEMP_UP -> prev.copy(
                    protocol = proto,
                    powerOn = true,
                    temperatureC = (prev.temperatureC + 1).coerceIn(proto.minTempC, proto.maxTempC),
                    trigger = if (!prev.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
                    updatedAtEpochMs = clockMs(),
                )
                WidgetRemoteAction.AC_TEMP_DOWN -> prev.copy(
                    protocol = proto,
                    powerOn = true,
                    temperatureC = (prev.temperatureC - 1).coerceIn(proto.minTempC, proto.maxTempC),
                    trigger = if (!prev.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
                    updatedAtEpochMs = clockMs(),
                )
                WidgetRemoteAction.AC_MODE_NEXT -> {
                    val modes = AcMode.entries.filter { it in proto.capabilities.supportedModes }
                        .ifEmpty { listOf(AcMode.COOL) }
                    val nextMode = modes[(modes.indexOf(prev.mode) + 1) % modes.size]
                    prev.copy(
                        protocol = proto,
                        powerOn = true,
                        mode = nextMode,
                        trigger = if (!prev.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
                        updatedAtEpochMs = clockMs(),
                    )
                }
                else -> return WidgetActionOutcome(
                    loadDeviceSnapshot(target),
                    "Unsupported action for AC",
                    isSuccess = false,
                )
            }
            UniversalCommand(
                requestId = reqId,
                targetUniversalId = target,
                action = if (targetAc.powerOn) UniversalActionType.POWER_ON else UniversalActionType.POWER_OFF,
                source = CommandSource.WIDGET,
                acState = targetAc,
            )
        } else {
            val (signalName, uniAction) = when (action) {
                WidgetRemoteAction.TV_POWER -> "Power" to UniversalActionType.TOGGLE_POWER
                WidgetRemoteAction.TV_MUTE -> "Mute" to UniversalActionType.IR_SIGNAL
                WidgetRemoteAction.TV_VOL_DOWN -> "Vol_down" to UniversalActionType.IR_SIGNAL
                WidgetRemoteAction.TV_VOL_UP -> "Vol_up" to UniversalActionType.IR_SIGNAL
                WidgetRemoteAction.TV_CH_DOWN -> "Ch_down" to UniversalActionType.IR_SIGNAL
                WidgetRemoteAction.TV_CH_UP -> "Ch_up" to UniversalActionType.IR_SIGNAL
                else -> return WidgetActionOutcome(
                    loadDeviceSnapshot(target),
                    "Unsupported action for ${dev.category.labelEn}",
                    isSuccess = false,
                )
            }
            UniversalCommand(
                requestId = reqId,
                targetUniversalId = target,
                action = uniAction,
                source = CommandSource.WIDGET,
                strParam = signalName,
            )
        }

        val res = dispatcher.dispatch(command)
        val ok = isDispatchSuccess(res.status)
        val snapshot = buildIrSnapshot(target, dev)
        val feedback = if (ok) {
            if (dev.category == DeviceCategory.AC) {
                "${dev.name}: ${snapshot.stateSummary} (IR)"
            } else {
                "${dev.name}: ${command.strParam ?: "Signal"} sent (IR)"
            }
        } else {
            res.message
        }
        return WidgetActionOutcome(snapshot = snapshot, feedbackText = feedback, isSuccess = ok)
    }

    private suspend fun executeIotAction(
        target: String,
        dev: SmartDevice,
        action: WidgetRemoteAction,
    ): WidgetActionOutcome {
        if (action == WidgetRemoteAction.IOT_REFRESH) {
            val res = dispatcher.refreshIotDeviceState(dev.id)
            val ok = isDispatchSuccess(res.status)
            val state = smartRepo.getIotDeviceState(dev.id)
            val snapshot = buildIotSnapshot(target, dev, state)
            val feedback = if (ok) "${dev.name}: ${snapshot.stateSummary} (LAN)" else res.message
            return WidgetActionOutcome(snapshot = snapshot, feedbackText = feedback, isSuccess = ok)
        }

        val command = when (action) {
            WidgetRemoteAction.IOT_POWER_TOGGLE -> UniversalCommand(
                requestId = requestIdProvider(),
                targetUniversalId = target,
                action = UniversalActionType.TOGGLE_POWER,
                source = CommandSource.WIDGET,
                authenticatedUnlock = false,
                confirmHighRisk = false,
            )
            WidgetRemoteAction.BULB_BRIGHTNESS_25 -> brightnessCmd(target, 25)
            WidgetRemoteAction.BULB_BRIGHTNESS_60 -> brightnessCmd(target, 60)
            WidgetRemoteAction.BULB_BRIGHTNESS_100 -> brightnessCmd(target, 100)
            else -> return WidgetActionOutcome(
                loadDeviceSnapshot(target),
                "Unsupported action for ${dev.name}",
                isSuccess = false,
            )
        }

        val res = dispatcher.dispatch(command)
        val ok = isDispatchSuccess(res.status)
        val latestState = smartRepo.getIotDeviceState(dev.id) ?: res.confirmedState
        val snapshot = buildIotSnapshot(target, dev, latestState)
        val feedback = if (ok) {
            "${dev.name}: ${snapshot.stateSummary} (LAN)"
        } else {
            res.message
        }
        return WidgetActionOutcome(snapshot = snapshot, feedbackText = feedback, isSuccess = ok)
    }

    private fun brightnessCmd(target: String, pct: Int) = UniversalCommand(
        requestId = requestIdProvider(),
        targetUniversalId = target,
        action = UniversalActionType.SET_BRIGHTNESS,
        source = CommandSource.WIDGET,
        intParam = pct,
        authenticatedUnlock = false,
        confirmHighRisk = false,
    )

    private suspend fun buildIrSnapshot(target: String, dev: PairedDevice): WidgetRemoteSnapshot {
        val subtitle = listOfNotNull(
            dev.room.takeIf { it.isNotBlank() },
            dev.brand.takeIf { it.isNotBlank() },
            "IR",
        ).joinToString(" · ")

        if (dev.category == DeviceCategory.AC) {
            val proto = AcProtocol.resolve(dev.profileId, dev.brand, dev.model, dev.protocolLabel)
            val st = deviceRepo.getDesiredAcState(dev.id) ?: DesiredAcState(deviceId = dev.id, protocol = proto)
            val summary = if (st.powerOn) {
                "${st.temperatureC}°C · ${st.mode.labelEn}"
            } else {
                "Off (${st.temperatureC}°C)"
            }
            return WidgetRemoteSnapshot(
                targetUniversalId = target,
                kind = WidgetDeviceKind.AC,
                title = dev.name,
                subtitle = subtitle,
                stateSummary = summary,
                isPoweredOn = st.powerOn,
            )
        }

        return WidgetRemoteSnapshot(
            targetUniversalId = target,
            kind = WidgetDeviceKind.TV,
            title = dev.name,
            subtitle = subtitle,
            stateSummary = dev.category.labelEn,
            isPoweredOn = false,
        )
    }

    private fun buildIotSnapshot(
        target: String,
        dev: SmartDevice,
        state: SmartDeviceState?,
    ): WidgetRemoteSnapshot {
        val isBulb = dev.category == DeviceCategory.SMART_BULB ||
            dev.category == DeviceCategory.LIGHTING ||
            DeviceCapability.BRIGHTNESS in dev.capabilities
        val kind = if (isBulb) WidgetDeviceKind.SMART_BULB else WidgetDeviceKind.SMART_PLUG
        val subtitle = listOfNotNull(
            dev.room.takeIf { it.isNotBlank() },
            dev.transportType.label,
        ).joinToString(" · ")

        val powered = state?.powerOn == true
        val summary = when {
            state == null -> "Tap to control"
            !state.online -> "Offline"
            isBulb -> buildString {
                append(if (powered) "ON" else "OFF")
                state.brightnessPct?.let { append(" · $it%") }
            }
            else -> buildString {
                append(if (powered) "ON" else "OFF")
                state.activePowerW?.let { append(" · ${"%.1f".format(it)} W") }
            }
        }
        return WidgetRemoteSnapshot(
            targetUniversalId = target,
            kind = kind,
            title = dev.name,
            subtitle = subtitle,
            stateSummary = summary,
            isPoweredOn = powered,
            isPositiveState = state?.online != false,
        )
    }

    private suspend fun formatConciseAiStatus(
        affectedId: String,
        fallbackName: String,
        isIr: Boolean,
        fallbackReply: String,
    ): String {
        val transportTag = if (isIr) "IR" else "LAN"
        return when {
            affectedId.startsWith("ir:") -> {
                val id = affectedId.removePrefix("ir:").toLongOrNull()
                val dev = id?.let { deviceRepo.getDevice(it) }
                if (dev != null && dev.category == DeviceCategory.AC) {
                    val ac = deviceRepo.getDesiredAcState(dev.id)
                    val stateLabel = when {
                        ac == null -> "Sent"
                        ac.powerOn -> "ON ${ac.temperatureC}°C"
                        else -> "OFF"
                    }
                    "${dev.name}: $stateLabel ($transportTag)"
                } else {
                    "${dev?.name ?: fallbackName}: Sent ($transportTag)"
                }
            }
            affectedId.startsWith("iot:") -> {
                val id = affectedId.removePrefix("iot:").toLongOrNull()
                val dev = id?.let { smartRepo.getIotDevice(it) }
                val st = id?.let { smartRepo.getIotDeviceState(it) }
                val stateLabel = when {
                    st?.powerOn == true -> st.brightnessPct?.let { "ON · $it%" } ?: "ON"
                    st?.powerOn == false -> "OFF"
                    else -> "Updated"
                }
                "${dev?.name ?: fallbackName}: $stateLabel ($transportTag)"
            }
            else -> fallbackReply
        }
    }

    private fun routeToUniversalId(route: String?): String? {
        val raw = route?.trim().orEmpty()
        return when {
            raw.startsWith("ir_remote:") -> "ir:${raw.removePrefix("ir_remote:")}"
            raw.startsWith("iot_plug:") -> "iot:${raw.removePrefix("iot_plug:")}"
            raw.startsWith("iot_bulb:") -> "iot:${raw.removePrefix("iot_bulb:")}"
            raw.startsWith("iot_universal:") -> "iot:${raw.removePrefix("iot_universal:")}"
            raw.startsWith("group:") -> raw
            else -> null
        }
    }

    private fun isDispatchSuccess(status: UniversalDispatchStatus): Boolean =
        status == UniversalDispatchStatus.CONFIRMED ||
            status == UniversalDispatchStatus.ACKNOWLEDGED ||
            status == UniversalDispatchStatus.SENT_UNVERIFIED

    private fun unavailableSnapshot(target: String) = WidgetRemoteSnapshot(
        targetUniversalId = target,
        kind = WidgetDeviceKind.UNAVAILABLE,
        title = "Device unavailable",
        subtitle = "Tap to re-link",
        stateSummary = "Removed or missing",
        isPoweredOn = false,
        isPositiveState = false,
    )
}
