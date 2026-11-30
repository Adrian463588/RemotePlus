package com.remoteplus.core.ai

import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.ToolProvider
import com.google.ai.edge.litertlm.tool
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcAirflowDirection
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SolarEvent
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class AutomationProposalDto(
    val name: String,
    val ruleType: String,
    val targetUniversalId: String,
    val targetDisplayName: String,
    val action: String,
    val hour: Int = 23,
    val minute: Int = 0,
    val daysOfWeekMask: Int = 127,
    val durationMinutes: Int = 0,
    val thresholdWatts: Double? = null,
    val belowWattsDurationMinutes: Int = 40,
    val endHour: Int = 23,
    val endMinute: Int = 0,
    val solarEvent: String? = null,
    val solarOffsetMinutes: Int = 0,
    val circulateOnMinutes: Int = 15,
    val circulateOffMinutes: Int = 15,
    val inchingSeconds: Int = 60,
) {
    fun toRule(homeId: Long = 1L): AutomationRule {
        val parsedType = AutomationRuleType.entries.firstOrNull { it.name == ruleType } ?: AutomationRuleType.SCHEDULE
        val parsedAction = UniversalActionType.entries.firstOrNull { it.name == action } ?: UniversalActionType.POWER_OFF
        return AutomationRule(
            homeId = homeId,
            name = name,
            ruleType = parsedType,
            enabled = true,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            daysOfWeekMask = daysOfWeekMask.coerceIn(1, 127),
            durationMinutes = durationMinutes.coerceAtLeast(0),
            thresholdWatts = thresholdWatts,
            belowWattsDurationMinutes = belowWattsDurationMinutes.coerceAtLeast(1),
            timezoneId = ZoneId.systemDefault().id,
            executionOwner = ExecutionOwner.ANDROID_ALARM,
            actions = listOf(
                AutomationAction(
                    targetUniversalId = targetUniversalId,
                    targetDisplayName = targetDisplayName,
                    action = parsedAction,
                ),
            ),
            endHour = endHour.coerceIn(0, 23),
            endMinute = endMinute.coerceIn(0, 59),
            solarEvent = SolarEvent.entries.firstOrNull { it.name == solarEvent },
            solarOffsetMinutes = solarOffsetMinutes.coerceIn(-180, 180),
            circulateOnMinutes = circulateOnMinutes.coerceIn(1, 1440),
            circulateOffMinutes = circulateOffMinutes.coerceIn(1, 1440),
            inchingSeconds = inchingSeconds.coerceIn(2, 3600),
        )
    }
}

@Serializable
data class ToolExecutionResult(
    val status: String,
    val message: String,
    val deviceId: Long? = null,
    val deviceName: String? = null,
    val receiptStatus: String? = null,
    val candidateNames: List<String> = emptyList(),
    val verifiedHardwareFeedback: Boolean = false,
    val proposalTitle: String? = null,
    val proposalJson: String? = null,
)

/**
 * Deterministic security & domain validator sitting between local LLM tool calls and shared [IrDispatcher]/[UniversalDeviceDispatcher].
 * Never grants cloud access, never bypasses App/Physical Child Lock, and never persists permanent schedules without explicit UI approval.
 */
class RemoteToolExecutor(
    private val repository: DeviceRepository,
    private val catalog: UniversalDeviceCatalog,
    private val dispatcher: IrDispatcher,
    private val smartRepo: SmartHomeRepository? = null,
    private val universalDispatcher: UniversalDeviceDispatcher? = null,
    private val energyEngine: EnergyEngine? = null,
    private val automationEngine: AutomationEngine? = null,
    private val preferencesRepo: AppPreferencesRepository? = null,
    private val encodeAcState: (AcProtocol, DesiredAcState) -> NativeEncodeResult = NativeBridge::encodeAcState,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun openApiToolProviders(onToolExecuted: (ToolExecutionResult) -> Unit = {}): List<ToolProvider> = listOf(
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = LIST_DEVICES_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking { json.encodeToString(executeListDevices(paramsJsonString)) }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_ROOM_DEVICES_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking { json.encodeToString(executeGetRoomDevices(paramsJsonString)) }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_CAPABILITIES_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking { json.encodeToString(executeGetCapabilities(paramsJsonString)) }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_DEVICE_STATUS_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking { json.encodeToString(executeGetDeviceStatus(paramsJsonString)) }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = CONTROL_DEVICE_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeControlDevice(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_CURRENT_POWER_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking { json.encodeToString(executeGetCurrentPower(paramsJsonString)).also { onToolExecuted(json.decodeFromString(it)) } }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_ENERGY_USAGE_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeGetEnergyUsage(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = RUN_SCENE_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeRunScene(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = CREATE_SCHEDULE_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeProposeAutomation(paramsJsonString, isSchedule = true).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = CREATE_AUTOMATION_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeProposeAutomation(paramsJsonString, isSchedule = false).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = SET_CHILD_LOCK_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeSetChildLock(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = GET_SCHEDULES_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeGetSchedules(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = SET_RELAY_STATUS_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeSetRelayStatus(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = SET_LIGHT_MODE_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeSetLightMode(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
        tool(object : OpenApiTool {
            override fun getToolDescriptionJsonString(): String = CLEAR_ENERGY_DATA_SCHEMA
            override fun execute(paramsJsonString: String): String =
                runBlocking {
                    executeClearEnergyData(paramsJsonString).also(onToolExecuted).let { json.encodeToString(it) }
                }
        }),
    )

    suspend fun executeListDevices(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val roomFilter = args["room"]?.jsonPrimitive?.content?.trim().orEmpty()
        val categoryFilter = args["category"]?.jsonPrimitive?.content?.trim().orEmpty()

        val irDevs = repository.observeDevices().first().filter { d ->
            (roomFilter.isEmpty() || d.room.contains(roomFilter, ignoreCase = true)) &&
                (categoryFilter.isEmpty() || d.category.name.equals(categoryFilter, true) || d.category.labelEn.contains(categoryFilter, true))
        }
        val iotDevs = smartRepo?.observeIotDevices()?.first()?.filter { d ->
            (roomFilter.isEmpty() || d.room.contains(roomFilter, ignoreCase = true)) &&
                (categoryFilter.isEmpty() || d.category.name.equals(categoryFilter, true) || d.category.labelEn.contains(categoryFilter, true))
        }.orEmpty()
        val groups = smartRepo?.observeDeviceGroups(1L)?.first()?.filter { g ->
            roomFilter.isEmpty() || g.roomName.contains(roomFilter, ignoreCase = true)
        }.orEmpty()

        val summaries = buildList {
            iotDevs.forEach { add("${it.name} [${it.transportType.label}, ${it.room}, id=iot:${it.id}, appLock=${it.appChildLock}]") }
            groups.forEach { add("${it.name} [Group ${it.memberDeviceIds.size} dev, ${it.roomName}, id=group:${it.id}]") }
            irDevs.forEach { add("${it.name} [IR ${it.category.name}, ${it.room}, id=ir:${it.id}]") }
        }
        return if (summaries.isEmpty()) {
            ToolExecutionResult("EMPTY", "No matching saved IR or Smart IoT devices found.")
        } else {
            ToolExecutionResult("OK", summaries.joinToString("; "), candidateNames = summaries)
        }
    }

    suspend fun executeGetRoomDevices(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val room = args["room"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (room.isEmpty()) return ToolExecutionResult("INVALID_PARAMETERS", "Room name is required.")
        return executeListDevices(json.encodeToString(buildJsonRoomFilter(room)))
    }

    suspend fun executeGetCapabilities(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "Saved device or group not found.")
            is UnifiedResolve.Ambiguous -> ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = "Multiple matching devices found. Specify device name or room.",
                candidateNames = unified.labels,
            )
            is UnifiedResolve.IrTarget -> {
                val target = unified.device
                val detail = if (target.category == DeviceCategory.AC) {
                    val proto = AcProtocol.fromProfileId(target.profileId)
                    val caps = proto.capabilities
                    "AC (${proto.label}) supports power_on(true/false), temp_c(${proto.minTempC}..${proto.maxTempC}), " +
                        "mode(${caps.supportedModes.joinToString("/") { it.name }}), " +
                        "fan_speed(${caps.supportedFans.joinToString("/") { it.name }}), " +
                        "swing_v=${caps.supportsVerticalSwing}, swing_h=${caps.supportsHorizontalSwing}, " +
                        "airflow_direction=${caps.supportsAirflowDirection}, timer=${caps.supportsTimer}, " +
                        "sleep=${caps.supportsSleep}, turbo=${caps.supportsTurbo}, eco=${caps.supportsEco}, " +
                        "quiet=${caps.supportsQuiet}, display_led=${caps.supportsDisplayLed}. No live room sensor feedback."
                } else {
                    "IR ${target.category.labelEn} supports discrete profile signals only; physical power state cannot be verified."
                }
                ToolExecutionResult("OK", detail, target.id, target.name)
            }
            is UnifiedResolve.IotTarget -> {
                val d = unified.device
                val detail = "Smart ${d.category.labelEn} via ${d.transportType.label}; capabilities=${d.capabilities.joinToString()}; appChildLock=${d.appChildLock}; physicalChildLock=${d.physicalChildLock}."
                ToolExecutionResult("OK", detail, d.id, d.name)
            }
            is UnifiedResolve.GroupTarget -> {
                val g = unified.group
                ToolExecutionResult("OK", "Group '${g.name}' in '${g.roomName}' controls ${g.memberDeviceIds.size} device(s).", g.id, g.name)
            }
        }
    }

    suspend fun executeGetDeviceStatus(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "Saved device not found.")
            is UnifiedResolve.Ambiguous -> ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple devices match.", candidateNames = unified.labels)
            is UnifiedResolve.IrTarget -> ToolExecutionResult(
                status = "OK",
                message = "${unified.device.name} uses one-way Infrared (${unified.device.protocolLabel}); live device state is unverified.",
                deviceId = unified.device.id,
                deviceName = unified.device.name,
                verifiedHardwareFeedback = false,
            )
            is UnifiedResolve.IotTarget -> {
                val st = smartRepo?.getIotDeviceState(unified.device.id)
                if (st == null || !st.online) {
                    ToolExecutionResult("OK", "${unified.device.name} is offline or awaiting first readback.", unified.device.id, unified.device.name, verifiedHardwareFeedback = false)
                } else {
                    val staleNote = if (st.isStale(clockMs())) " (telemetry stale)" else ""
                    val powerPart = st.powerOn?.let { if (it) "ON" else "OFF" } ?: "Unknown"
                    val watPart = st.activePowerW?.let { " · ${"%.1f".format(it)} W" }.orEmpty()
                    ToolExecutionResult(
                        status = "OK",
                        message = "${unified.device.name}: $powerPart$watPart (${st.confirmationSource.name}$staleNote).",
                        deviceId = unified.device.id,
                        deviceName = unified.device.name,
                        verifiedHardwareFeedback = true,
                    )
                }
            }
            is UnifiedResolve.GroupTarget -> ToolExecutionResult(
                status = "OK",
                message = "Group '${unified.group.name}' contains ${unified.group.memberDeviceIds.size} members.",
                deviceId = unified.group.id,
                deviceName = unified.group.name,
            )
        }
    }

    suspend fun executeControlDevice(paramsJson: String): ToolExecutionResult {
        val args = try {
            json.decodeFromString<JsonObject>(paramsJson)
        } catch (_: Exception) {
            return ToolExecutionResult("INVALID_PARAMETERS", "Malformed tool arguments JSON.")
        }

        val actionRaw = args["action"]?.jsonPrimitive?.content?.trim().orEmpty()
        val roomAll = args["scope"]?.jsonPrimitive?.content?.equals("all_in_room", ignoreCase = true) == true
        val confirmRisk = args["confirm_risk"]?.jsonPrimitive?.booleanOrNull == true
        if (roomAll && !confirmRisk) {
            return ToolExecutionResult(
                status = "CONFIRMATION_REQUIRED",
                message = "Controlling all devices in a room requires explicit user confirmation.",
            )
        }

        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.NotFound ->
                ToolExecutionResult("DEVICE_NOT_FOUND", "No saved device or room group matches this request.")
            is UnifiedResolve.Ambiguous ->
                ToolExecutionResult(
                    status = "CLARIFICATION_REQUIRED",
                    message = "Multiple saved devices match. Please choose one device.",
                    candidateNames = unified.labels,
                )
            is UnifiedResolve.IrTarget -> {
                if (unified.device.category == DeviceCategory.AC) {
                    handleAcControl(unified.device, args, actionRaw)
                } else {
                    handleKeyedDeviceControl(unified.device, args, actionRaw)
                }
            }
            is UnifiedResolve.IotTarget -> handleIotControl(unified.device, args, actionRaw)
            is UnifiedResolve.GroupTarget -> handleGroupControl(unified.group, args, actionRaw)
        }
    }

    private suspend fun handleIotControl(
        device: SmartDevice,
        args: JsonObject,
        actionRaw: String,
    ): ToolExecutionResult {
        val uniDisp = universalDispatcher
            ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Smart Home dispatcher unavailable.", device.id, device.name)

        val powerArg = args["power_on"]?.jsonPrimitive?.booleanOrNull
        val brightness = args["brightness_pct"]?.jsonPrimitive?.intOrNull
        val mappedAction = when {
            powerArg == true || actionRaw.equals("power_on", true) || actionRaw.equals("on", true) -> UniversalActionType.POWER_ON
            powerArg == false || actionRaw.equals("power_off", true) || actionRaw.equals("off", true) -> UniversalActionType.POWER_OFF
            actionRaw.equals("toggle_power", true) -> UniversalActionType.TOGGLE_POWER
            brightness != null -> UniversalActionType.SET_BRIGHTNESS
            else -> return ToolExecutionResult("INVALID_PARAMETERS", "Specify power_on/power_off or brightness_pct.", device.id, device.name)
        }
        val confirmRisk = args["confirm_risk"]?.jsonPrimitive?.booleanOrNull == true
        if (!device.appChildLock && !device.physicalChildLock &&
            (device.category == DeviceCategory.SMART_PUMP || device.isHighRiskLoad) &&
            mappedAction == UniversalActionType.POWER_ON &&
            !confirmRisk
        ) {
            return ToolExecutionResult(
                status = "CONFIRMATION_REQUIRED",
                message = "'${device.name}' is a high-risk pump/load. Confirm confirm_risk=true before turning it ON.",
                deviceId = device.id,
                deviceName = device.name,
            )
        }
        val res = uniDisp.dispatch(
            UniversalCommand(
                requestId = "ai-${UUID.randomUUID()}",
                targetUniversalId = device.universalId,
                action = mappedAction,
                source = CommandSource.AI_ASSISTANT,
                intParam = brightness,
                authenticatedUnlock = false, // AI NEVER auto-unlocks App Child Lock!
                confirmHighRisk = confirmRisk,
            ),
        )
        return mapUniversalResult(device.id, device.name, res)
    }

    private suspend fun handleGroupControl(
        group: DeviceGroup,
        args: JsonObject,
        actionRaw: String,
    ): ToolExecutionResult {
        val uniDisp = universalDispatcher
            ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Group dispatcher unavailable.", group.id, group.name)
        val powerArg = args["power_on"]?.jsonPrimitive?.booleanOrNull
        val brightness = args["brightness_pct"]?.jsonPrimitive?.intOrNull
        val mappedAction = when {
            powerArg == true || actionRaw.equals("power_on", true) || actionRaw.equals("on", true) -> UniversalActionType.POWER_ON
            powerArg == false || actionRaw.equals("power_off", true) || actionRaw.equals("off", true) -> UniversalActionType.POWER_OFF
            brightness != null -> UniversalActionType.SET_BRIGHTNESS
            else -> return ToolExecutionResult("INVALID_PARAMETERS", "Specify ON/OFF or brightness_pct for group '${group.name}'.", group.id, group.name)
        }
        val res = uniDisp.dispatch(
            UniversalCommand(
                requestId = "ai-grp-${UUID.randomUUID()}",
                targetUniversalId = "group:${group.id}",
                action = mappedAction,
                source = CommandSource.AI_ASSISTANT,
                intParam = brightness,
                authenticatedUnlock = false,
            ),
        )
        return mapUniversalResult(group.id, group.name, res)
    }

    private fun mapUniversalResult(id: Long, name: String, res: com.remoteplus.core.model.UniversalDispatchResult): ToolExecutionResult {
        val isSuccess = res.status == UniversalDispatchStatus.CONFIRMED ||
            res.status == UniversalDispatchStatus.ACKNOWLEDGED ||
            res.status == UniversalDispatchStatus.SENT_UNVERIFIED
        return ToolExecutionResult(
            status = when {
                res.status == UniversalDispatchStatus.LOCKED -> "LOCKED"
                isSuccess -> "DISPATCHED"
                else -> "HARDWARE_ERROR"
            },
            message = res.message,
            deviceId = id,
            deviceName = name,
            receiptStatus = res.status.name,
            verifiedHardwareFeedback = res.status == UniversalDispatchStatus.CONFIRMED,
        )
    }

    suspend fun executeGetCurrentPower(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = (unified as? UnifiedResolve.IotTarget)?.device
            ?: return ToolExecutionResult("UNSUPPORTED", "No smart metering plug matched.")
        if (DeviceCapability.ENERGY_POWER_W !in dev.capabilities) {
            return ToolExecutionResult("UNSUPPORTED", "${dev.name} does not include power metering hardware.", dev.id, dev.name)
        }
        val st = smartRepo?.getIotDeviceState(dev.id)
            ?: return ToolExecutionResult("UNAVAILABLE", "${dev.name} has no telemetry readings yet.", dev.id, dev.name)
        val staleTag = if (st.isStale(clockMs())) " (stale)" else ""
        val watt = st.activePowerW?.let { "${"%.1f".format(it)} W" } ?: "—"
        val volt = st.voltageV?.let { "${"%.1f".format(it)} V" } ?: "—"
        val amp = st.currentMa?.let { "${"%.0f".format(it)} mA" } ?: "—"
        return ToolExecutionResult(
            status = "OK",
            message = "${dev.name}: Power $watt · Voltage $volt · Current $amp$staleTag.",
            deviceId = dev.id,
            deviceName = dev.name,
            receiptStatus = st.confirmationSource.name,
            verifiedHardwareFeedback = true,
        )
    }

    suspend fun executeGetEnergyUsage(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val periodStr = args["period"]?.jsonPrimitive?.content?.uppercase() ?: "DAY"
        val period = EnergyPeriod.entries.firstOrNull { it.name == periodStr } ?: EnergyPeriod.DAY
        val engine = energyEngine ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Energy engine unavailable.")
        val tariff = preferencesRepo?.preferences?.first()?.tariffIdrPerKwh ?: 1444.70

        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.IotTarget -> {
                val summary = engine.computeDeviceSummary(unified.device.id, period, tariff)
                val estNote = if (summary.isEstimated) " (estimated via watt integration)" else " (measured)"
                ToolExecutionResult(
                    status = "OK",
                    message = "${unified.device.name} (${period.labelEn}): ${"%.3f".format(summary.totalKwh)} kWh · Est Rp${"%.0f".format(summary.estimatedCostIdr)}$estNote.",
                    deviceId = unified.device.id,
                    deviceName = unified.device.name,
                    verifiedHardwareFeedback = !summary.isEstimated,
                )
            }
            else -> {
                val devices = smartRepo?.observeIotDevices()?.first().orEmpty()
                val homeSummary = engine.computeHomeSummary(devices, period, tariff)
                ToolExecutionResult(
                    status = "OK",
                    message = "Home (${period.labelEn}): ${"%.3f".format(homeSummary.totalKwh)} kWh · Est Rp${"%.0f".format(homeSummary.estimatedCostIdr)} · Current load ${"%.1f".format(homeSummary.currentLoadWatts)} W.",
                    deviceName = "My Smart Home",
                )
            }
        }
    }

    suspend fun executeRunScene(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val sceneName = args["scene_name"]?.jsonPrimitive?.content?.trim().orEmpty()
        val scenes = smartRepo?.observeScenes()?.first().orEmpty()
        val target = scenes.firstOrNull { it.name.contains(sceneName, ignoreCase = true) }
            ?: return ToolExecutionResult("NOT_FOUND", "Saved scene '$sceneName' not found.")
        val engine = automationEngine ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Automation engine unavailable.")
        val outcomes = engine.runScene(target.id)
        return ToolExecutionResult(
            status = "DISPATCHED",
            message = "Scene '${target.name}': ${outcomes.joinToString("; ")}",
            deviceId = target.id,
            deviceName = target.name,
            receiptStatus = "SCENE_RUN",
        )
    }

    suspend fun executeProposeAutomation(paramsJson: String, isSchedule: Boolean): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val (targetId, targetName) = when (unified) {
            is UnifiedResolve.IotTarget -> unified.device.universalId to unified.device.name
            is UnifiedResolve.IrTarget -> "ir:${unified.device.id}" to unified.device.name
            is UnifiedResolve.GroupTarget -> "group:${unified.group.id}" to unified.group.name
            is UnifiedResolve.Ambiguous -> return ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple targets match.", candidateNames = unified.labels)
            is UnifiedResolve.NotFound -> return ToolExecutionResult("DEVICE_NOT_FOUND", "Target device or group not found for schedule.")
        }
        val hour = (args["hour"]?.jsonPrimitive?.intOrNull ?: 23).coerceIn(0, 23)
        val minute = (args["minute"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 59)
        val actionStr = args["action"]?.jsonPrimitive?.content?.trim()?.uppercase()
            ?.let { raw ->
                when (raw) {
                    "ON", "POWER_ON" -> UniversalActionType.POWER_ON.name
                    else -> UniversalActionType.POWER_OFF.name
                }
            } ?: UniversalActionType.POWER_OFF.name
        val name = args["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: "${targetName} ${if (actionStr == "POWER_ON") "ON" else "OFF"} ${"%02d:%02d".format(hour, minute)}"
        val scheduleTypeArg = args["schedule_type"]?.jsonPrimitive?.content?.trim()?.uppercase()
        val durationMin = args["duration_minutes"]?.jsonPrimitive?.intOrNull ?: 0
        val ruleType = if (isSchedule) {
            when {
                scheduleTypeArg != null && AutomationRuleType.entries.any { it.name == scheduleTypeArg } -> scheduleTypeArg
                args["solar_event"] != null -> AutomationRuleType.ASTRONOMICAL.name
                durationMin > 0 -> AutomationRuleType.COUNTDOWN.name
                else -> AutomationRuleType.SCHEDULE.name
            }
        } else {
            AutomationRuleType.OVERCHARGE_CUTOFF.name
        }
        val dto = AutomationProposalDto(
            name = name,
            ruleType = ruleType,
            targetUniversalId = targetId,
            targetDisplayName = targetName,
            action = actionStr,
            hour = hour,
            minute = minute,
            durationMinutes = durationMin,
            thresholdWatts = args["threshold_watts"]?.jsonPrimitive?.doubleOrNull,
            belowWattsDurationMinutes = args["below_minutes"]?.jsonPrimitive?.intOrNull ?: 40,
            endHour = (args["end_hour"]?.jsonPrimitive?.intOrNull ?: 23).coerceIn(0, 23),
            endMinute = (args["end_minute"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 59),
            solarEvent = args["solar_event"]?.jsonPrimitive?.content?.trim()?.uppercase(),
            solarOffsetMinutes = (args["solar_offset_minutes"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(-180, 180),
            circulateOnMinutes = (args["circulate_on_minutes"]?.jsonPrimitive?.intOrNull ?: 15).coerceIn(1, 1440),
            circulateOffMinutes = (args["circulate_off_minutes"]?.jsonPrimitive?.intOrNull ?: 15).coerceIn(1, 1440),
            inchingSeconds = (args["inching_seconds"]?.jsonPrimitive?.intOrNull ?: 60).coerceIn(2, 3600),
        )
        return ToolExecutionResult(
            status = "CONFIRMATION_REQUIRED",
            message = "Proposed schedule '$name' for $targetName at ${"%02d:%02d".format(hour, minute)}. Approve in Assistant to activate.",
            deviceName = targetName,
            proposalTitle = name,
            proposalJson = json.encodeToString(dto),
        )
    }

    /** Security boundary: AI CANNOT disable App Child Lock or unlock protected plugs without Biometric/PIN UI prompt. */
    suspend fun executeSetChildLock(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val lock = args["locked"]?.jsonPrimitive?.booleanOrNull ?: true
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = (unified as? UnifiedResolve.IotTarget)?.device
            ?: return ToolExecutionResult("DEVICE_NOT_FOUND", "Target smart device not found.")
        if (!lock) {
            return ToolExecutionResult(
                status = "AUTHORIZATION_REQUIRED",
                message = "Unlocking Child Lock on '${dev.name}' is blocked in AI chat and requires Biometric or PIN verification in Smart Plug settings.",
                deviceId = dev.id,
                deviceName = dev.name,
            )
        }
        smartRepo?.saveIotDevice(dev.copy(appChildLock = true))
        return ToolExecutionResult(
            status = "DISPATCHED",
            message = "App Child Lock enabled on '${dev.name}'.",
            deviceId = dev.id,
            deviceName = dev.name,
            receiptStatus = "LOCKED_ENABLED",
        )
    }

    suspend fun executeGetSchedules(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val filterName = args["device_name"]?.jsonPrimitive?.content?.trim()?.lowercase().orEmpty()
        val rules = smartRepo?.listAutomationRules().orEmpty().filter { r ->
            filterName.isEmpty() ||
                r.name.lowercase().contains(filterName) ||
                r.actions.any { it.targetDisplayName.lowercase().contains(filterName) }
        }
        if (rules.isEmpty()) {
            return ToolExecutionResult("EMPTY", "No saved timers or automation rules match.")
        }
        val list = rules.map { r ->
            "${r.name} [${r.ruleType.labelEn}, ${if (r.enabled) "ON" else "PAUSED"}, ${"%02d:%02d".format(r.hour, r.minute)}]"
        }
        return ToolExecutionResult("OK", list.joinToString("; "), candidateNames = list)
    }

    suspend fun executeSetRelayStatus(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = (unified as? UnifiedResolve.IotTarget)?.device
            ?: return ToolExecutionResult("DEVICE_NOT_FOUND", "Target smart device not found.")
        val rawMode = args["relay_mode"]?.jsonPrimitive?.content?.trim()?.uppercase() ?: "RESTORE_LAST"
        val mode = RelayRestoreMode.entries.firstOrNull { it.name == rawMode }
            ?: return ToolExecutionResult("INVALID_PARAMETERS", "Specify relay_mode: OFF, ON, or RESTORE_LAST.")
        val uniDisp = universalDispatcher
            ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Smart Home dispatcher unavailable.")
        val res = uniDisp.dispatch(
            UniversalCommand(
                requestId = "ai-relay-${UUID.randomUUID()}",
                targetUniversalId = dev.universalId,
                action = UniversalActionType.SET_RELAY_RESTORE,
                source = CommandSource.AI_ASSISTANT,
                strParam = mode.name,
                authenticatedUnlock = false,
            ),
        )
        if (res.status == UniversalDispatchStatus.CONFIRMED || res.status == UniversalDispatchStatus.ACKNOWLEDGED) {
            smartRepo?.saveIotDevice(dev.copy(relayRestoreMode = mode))
        }
        return mapUniversalResult(dev.id, dev.name, res)
    }

    suspend fun executeSetLightMode(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = (unified as? UnifiedResolve.IotTarget)?.device
            ?: return ToolExecutionResult("DEVICE_NOT_FOUND", "Target smart device not found.")
        val rawMode = args["light_mode"]?.jsonPrimitive?.content?.trim()?.uppercase() ?: "INDICATE_ON_OFF"
        val mode = LedIndicatorMode.entries.firstOrNull { it.name == rawMode }
            ?: return ToolExecutionResult("INVALID_PARAMETERS", "Specify light_mode: INDICATE_ON_OFF, INDICATE_LOCATION, or ALWAYS_OFF.")
        val uniDisp = universalDispatcher
            ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Smart Home dispatcher unavailable.")
        val res = uniDisp.dispatch(
            UniversalCommand(
                requestId = "ai-led-${UUID.randomUUID()}",
                targetUniversalId = dev.universalId,
                action = UniversalActionType.SET_LED_MODE,
                source = CommandSource.AI_ASSISTANT,
                strParam = mode.name,
                authenticatedUnlock = false,
            ),
        )
        if (res.status == UniversalDispatchStatus.CONFIRMED || res.status == UniversalDispatchStatus.ACKNOWLEDGED) {
            smartRepo?.saveIotDevice(dev.copy(ledMode = mode))
        }
        return mapUniversalResult(dev.id, dev.name, res)
    }

    suspend fun executeClearEnergyData(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val confirm = args["confirm_clear"]?.jsonPrimitive?.booleanOrNull == true
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = (unified as? UnifiedResolve.IotTarget)?.device
            ?: return ToolExecutionResult("DEVICE_NOT_FOUND", "Target smart device not found.")
        if (!confirm) {
            return ToolExecutionResult(
                status = "CONFIRMATION_REQUIRED",
                message = "Confirm confirm_clear=true to delete local Room energy history for '${dev.name}'. Hardware flash counters cannot be reset unless supported by plug firmware.",
                deviceId = dev.id,
                deviceName = dev.name,
            )
        }
        val engine = energyEngine ?: return ToolExecutionResult("ENGINE_UNAVAILABLE", "Energy engine unavailable.")
        val remaining = engine.clearLocalEnergyAndVerify(dev.id)
        val hwNote = if (DeviceCapability.ENERGY_CLEAR_HARDWARE in dev.capabilities) {
            "Hardware clear supported."
        } else {
            "Onboard plug flash counter stays untouched (not exposed via local DP)."
        }
        return ToolExecutionResult(
            status = "DISPATCHED",
            message = "Deleted local energy samples for '${dev.name}' (verified remaining rows: $remaining). $hwNote",
            deviceId = dev.id,
            deviceName = dev.name,
            receiptStatus = "CLEARED_LOCAL",
        )
    }

    private suspend fun handleAcControl(
        device: PairedDevice,
        args: JsonObject,
        actionRaw: String,
    ): ToolExecutionResult {
        val protocol = AcProtocol.fromProfileId(device.profileId)
        val caps = protocol.capabilities

        val existing = repository.getDesiredAcState(device.id) ?: DesiredAcState(deviceId = device.id, protocol = protocol)
        val powerArg = args["power_on"]?.jsonPrimitive?.booleanOrNull
        if (actionRaw.equals("toggle_power", ignoreCase = true) && powerArg == null) {
            return ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = "IR cannot verify whether '${device.name}' is currently ON or OFF. Specify power_on=true or power_on=false.",
                deviceId = device.id,
                deviceName = device.name,
            )
        }
        val requestedTemp = args["temp_c"]?.jsonPrimitive?.intOrNull ?: existing.temperatureC.coerceIn(protocol.minTempC, protocol.maxTempC)
        if (requestedTemp !in protocol.minTempC..protocol.maxTempC) {
            return ToolExecutionResult(
                status = "INVALID_PARAMETERS",
                message = "Requested temperature $requestedTemp°C is outside supported range ${protocol.minTempC}..${protocol.maxTempC}°C.",
                deviceId = device.id,
                deviceName = device.name,
            )
        }
        val modeArg = args["mode"]?.jsonPrimitive?.content?.trim()?.uppercase()
        val requestedMode = if (modeArg != null) {
            val m = AcMode.entries.firstOrNull { it.name == modeArg }
                ?: return ToolExecutionResult("INVALID_PARAMETERS", "Unsupported AC mode '$modeArg'.", device.id, device.name)
            if (m !in caps.supportedModes) {
                return ToolExecutionResult("UNSUPPORTED_COMMAND", "AC mode '$modeArg' is not supported by ${protocol.label}.", device.id, device.name)
            }
            m
        } else {
            existing.mode
        }
        val fanArg = args["fan_speed"]?.jsonPrimitive?.content?.trim()?.uppercase()
        val requestedFan = if (fanArg != null) {
            val f = AcFanSpeed.entries.firstOrNull { it.name == fanArg }
                ?: return ToolExecutionResult("INVALID_PARAMETERS", "Unsupported fan speed '$fanArg'.", device.id, device.name)
            if (f !in caps.supportedFans) {
                return ToolExecutionResult("UNSUPPORTED_COMMAND", "Fan speed '$fanArg' is not supported by ${protocol.label}.", device.id, device.name)
            }
            f
        } else {
            existing.fanSpeed
        }

        val swingVArg = args["swing_v"]?.jsonPrimitive?.booleanOrNull ?: args["swing"]?.jsonPrimitive?.booleanOrNull
        if (swingVArg != null && !caps.supportsVerticalSwing) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Vertical swing is not supported by ${protocol.label}.", device.id, device.name)
        }
        val swingHArg = args["swing_h"]?.jsonPrimitive?.booleanOrNull
        if (swingHArg != null && !caps.supportsHorizontalSwing) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Horizontal swing is not supported by ${protocol.label}.", device.id, device.name)
        }
        val dirArg = args["airflow_direction"]?.jsonPrimitive?.content?.trim()?.uppercase()
        val requestedDir = if (dirArg != null) {
            if (!caps.supportsAirflowDirection) {
                return ToolExecutionResult("UNSUPPORTED_COMMAND", "Airflow direction is not supported by ${protocol.label}.", device.id, device.name)
            }
            AcAirflowDirection.entries.firstOrNull { it.name == dirArg }
                ?: return ToolExecutionResult("INVALID_PARAMETERS", "Unsupported airflow direction '$dirArg'.", device.id, device.name)
        } else {
            existing.airflowDirection
        }
        val timerArg = args["timer_minutes"]?.jsonPrimitive?.intOrNull
        if (timerArg != null) {
            if (!caps.supportsTimer) {
                return ToolExecutionResult("UNSUPPORTED_COMMAND", "Timer is not supported by ${protocol.label}.", device.id, device.name)
            }
            if (timerArg !in 0..1_440) {
                return ToolExecutionResult("INVALID_PARAMETERS", "Timer minutes ($timerArg) must be between 0 and 1440.", device.id, device.name)
            }
        }
        val sleepArg = args["sleep"]?.jsonPrimitive?.booleanOrNull
        if (sleepArg != null && !caps.supportsSleep) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Sleep mode is not supported by ${protocol.label}.", device.id, device.name)
        }
        val turboArg = args["turbo"]?.jsonPrimitive?.booleanOrNull
        if (turboArg != null && !caps.supportsTurbo) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Turbo mode is not supported by ${protocol.label}.", device.id, device.name)
        }
        val ecoArg = args["eco"]?.jsonPrimitive?.booleanOrNull
        if (ecoArg != null && !caps.supportsEco) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Eco mode is not supported by ${protocol.label}.", device.id, device.name)
        }
        val quietArg = args["quiet"]?.jsonPrimitive?.booleanOrNull
        if (quietArg != null && !caps.supportsQuiet) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Quiet mode is not supported by ${protocol.label}.", device.id, device.name)
        }
        val ledArg = args["display_led"]?.jsonPrimitive?.booleanOrNull
        if (ledArg != null && !caps.supportsDisplayLed) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Display LED is not supported by ${protocol.label}.", device.id, device.name)
        }

        val hasFeatureMutation = args["temp_c"] != null || modeArg != null || fanArg != null ||
            swingVArg != null || swingHArg != null || dirArg != null || timerArg != null ||
            sleepArg != null || turboArg != null || ecoArg != null || quietArg != null || ledArg != null
        val requestedPower = powerArg ?: when {
            actionRaw.equals("power_off", true) || actionRaw.equals("off", true) -> false
            actionRaw.equals("power_on", true) || actionRaw.equals("on", true) -> true
            hasFeatureMutation -> true
            else -> existing.powerOn
        }
        val trigger = when {
            !requestedPower && (powerArg == false || actionRaw.equals("power_off", true) || actionRaw.equals("off", true)) ->
                AcCommandTrigger.POWER_OFF
            swingHArg != null -> AcCommandTrigger.SWING_H
            swingVArg != null -> AcCommandTrigger.SWING_V
            dirArg != null -> AcCommandTrigger.AIRFLOW_DIR
            timerArg != null -> AcCommandTrigger.TIMER
            sleepArg != null -> AcCommandTrigger.SLEEP
            turboArg != null -> AcCommandTrigger.TURBO
            ecoArg != null -> AcCommandTrigger.ECO
            quietArg != null -> AcCommandTrigger.QUIET
            ledArg != null -> AcCommandTrigger.DISPLAY_LED
            powerArg == true || actionRaw.equals("power_on", true) || actionRaw.equals("on", true) ->
                AcCommandTrigger.POWER_ON
            else -> AcCommandTrigger.FULL_STATE
        }

        val desired = existing.copy(
            protocol = protocol,
            powerOn = requestedPower,
            temperatureC = requestedTemp,
            mode = requestedMode,
            fanSpeed = requestedFan,
            swing = swingVArg ?: existing.swing,
            horizontalSwing = swingHArg ?: existing.horizontalSwing,
            airflowDirection = requestedDir,
            timerMinutes = timerArg ?: existing.timerMinutes,
            sleepMode = sleepArg ?: existing.sleepMode,
            turboMode = turboArg ?: existing.turboMode,
            ecoMode = ecoArg ?: existing.ecoMode,
            quietMode = quietArg ?: existing.quietMode,
            displayLedOn = ledArg ?: existing.displayLedOn,
            trigger = trigger,
            updatedAtEpochMs = clockMs(),
        )
        val encoded = encodeAcState(protocol, desired)
        val frame = when (encoded) {
            is NativeEncodeResult.Ready -> encoded.frame
            NativeEncodeResult.BridgeUnavailable ->
                return ToolExecutionResult("ENGINE_UNAVAILABLE", "Rust IR encoder unavailable.", device.id, device.name)
            NativeEncodeResult.Rejected ->
                return ToolExecutionResult("INVALID_PARAMETERS", "AC state failed protocol validation.", device.id, device.name)
        }
        return dispatchAndRecordIr(
            device = device,
            actionLabel = if (desired.powerOn) "ON ${desired.temperatureC}°C ${desired.mode.name}" else "OFF",
            frame = frame,
            onSent = { repository.saveDesiredAcState(desired) },
        )
    }

    private suspend fun handleKeyedDeviceControl(
        device: PairedDevice,
        args: JsonObject,
        actionRaw: String,
    ): ToolExecutionResult {
        val normalizedAction = actionRaw.lowercase()
        val preMappedName = when (normalizedAction) {
            "power_on", "power_off", "power", "toggle_power" -> "Power"
            "mute" -> "Mute"
            "vol_up", "volume_up" -> "Vol_up"
            "vol_down", "volume_down" -> "Vol_dn"
            "ch_up", "channel_up" -> "Ch_up"
            "ch_down", "channel_down" -> "Ch_down"
            else -> actionRaw
        }
        val resolvedTvAction = TvAction.fromSignalName(preMappedName)
        if (device.category == DeviceCategory.WATER_HEATER &&
            (resolvedTvAction == TvAction.POWER || resolvedTvAction == TvAction.TEMP_UP) &&
            args["confirm_risk"]?.jsonPrimitive?.booleanOrNull != true
        ) {
            return ToolExecutionResult(
                status = "CONFIRMATION_REQUIRED",
                message = "Infrared cannot verify actual heater temperature on '${device.name}'. Confirm risk before sending '$preMappedName'.",
                deviceId = device.id,
                deviceName = device.name,
            )
        }

        val mappedName = when (normalizedAction) {
            "power_on", "power_off" -> {
                if (args["confirm_toggle_power"]?.jsonPrimitive?.booleanOrNull != true) {
                    return ToolExecutionResult(
                        status = "CLARIFICATION_REQUIRED",
                        message = "Infrared remotes use a single power toggle signal without state feedback. Confirm sending Power toggle to '${device.name}'?",
                        deviceId = device.id,
                        deviceName = device.name,
                    )
                }
                "Power"
            }
            else -> preMappedName
        }
        if (mappedName.isBlank()) return ToolExecutionResult("INVALID_PARAMETERS", "Action name is required.", device.id, device.name)

        val frame: IrFrame? = when (val bundled = catalog.loadIrProfile(device.profileId)) {
            is TvProfileLoadResult.Ready -> {
                val tvAction = TvAction.fromSignalName(mappedName)
                (tvAction?.let { bundled.profile.findSignal(it) }
                    ?: bundled.profile.findSignalByName(mappedName))
                    ?.frame
            }
            else -> {
                val custom = repository.getCustomProfile(device.profileId)
                val matched = custom?.signals?.firstOrNull {
                    it.name.equals(mappedName, ignoreCase = true) ||
                        (mappedName == "Power" && it.name.contains("power", ignoreCase = true))
                }
                matched?.let { IrFrame(it.carrierHz, it.timingsUs.toIntArray()) }
            }
        }
        if (frame == null) {
            return ToolExecutionResult("UNSUPPORTED_COMMAND", "Command '$mappedName' is not supported by '${device.name}'.", device.id, device.name)
        }
        return dispatchAndRecordIr(device, mappedName, frame)
    }

    private suspend fun dispatchAndRecordIr(
        device: PairedDevice,
        actionLabel: String,
        frame: IrFrame,
        onSent: suspend () -> Unit = {},
    ): ToolExecutionResult {
        val receipt = dispatcher.send("ai-${UUID.randomUUID()}", frame)
        val now = clockMs()
        if (receipt == IrSendReceipt.SENT_UNVERIFIED) onSent()
        repository.recordCommandReceipt(
            CommandReceipt(
                deviceId = device.id,
                deviceName = device.name,
                actionLabel = actionLabel,
                statusLabel = receipt.name,
                detail = if (receipt == IrSendReceipt.SENT_UNVERIFIED) {
                    "Dispatched ${frame.carrierHz} Hz frame via local AI tool (state unverified)"
                } else {
                    "Dispatch aborted: ${receipt.name}"
                },
                timestampEpochMs = now,
            ),
        )
        return ToolExecutionResult(
            status = if (receipt == IrSendReceipt.SENT_UNVERIFIED) "DISPATCHED" else "HARDWARE_ERROR",
            message = if (receipt == IrSendReceipt.SENT_UNVERIFIED) {
                "Signal dispatched to '${device.name}' ($actionLabel). Actual appliance state is not verified."
            } else {
                "Unable to transmit infrared signal (${receipt.name})."
            },
            deviceId = device.id,
            deviceName = device.name,
            receiptStatus = receipt.name,
            verifiedHardwareFeedback = false,
        )
    }

    private suspend fun resolveUnifiedTarget(
        rawDeviceId: String?,
        deviceName: String?,
        room: String?,
        categoryHint: String?,
    ): UnifiedResolve {
        val irAll = repository.observeDevices().first()
        val iotAll = smartRepo?.observeIotDevices()?.first().orEmpty()
        val groupsAll = smartRepo?.observeDeviceGroups(1L)?.first().orEmpty()

        val idClean = rawDeviceId?.trim().orEmpty()
        if (idClean.isNotEmpty()) {
            when {
                idClean.startsWith("iot:") -> {
                    val lid = idClean.removePrefix("iot:").toLongOrNull()
                    iotAll.firstOrNull { it.id == lid }?.let { return UnifiedResolve.IotTarget(it) }
                }
                idClean.startsWith("ir:") -> {
                    val lid = idClean.removePrefix("ir:").toLongOrNull()
                    irAll.firstOrNull { it.id == lid }?.let { return UnifiedResolve.IrTarget(it) }
                }
                idClean.startsWith("group:") -> {
                    val lid = idClean.removePrefix("group:").toLongOrNull()
                    groupsAll.firstOrNull { it.id == lid }?.let { return UnifiedResolve.GroupTarget(it) }
                }
                else -> {
                    val num = idClean.toLongOrNull()
                    if (num != null) {
                        iotAll.firstOrNull { it.id == num }?.let { return UnifiedResolve.IotTarget(it) }
                        irAll.firstOrNull { it.id == num }?.let { return UnifiedResolve.IrTarget(it) }
                    }
                }
            }
            return UnifiedResolve.NotFound
        }

        val nameQ = deviceName?.trim()?.lowercase().orEmpty()
        val roomQ = room?.trim()?.lowercase().orEmpty()
        val catQ = categoryHint?.trim()?.lowercase().orEmpty()

        val matchedGroups = groupsAll.filter { g ->
            val nOk = nameQ.isEmpty() || g.name.lowercase().contains(nameQ)
            val rOk = roomQ.isEmpty() || g.roomName.lowercase().contains(roomQ)
            (nameQ.isNotEmpty() || roomQ.isNotEmpty()) && nOk && rOk
        }
        if (matchedGroups.size == 1 && (catQ.isEmpty() || catQ.contains("group") || catQ.contains("bulb") || catQ.contains("lampu"))) {
            return UnifiedResolve.GroupTarget(matchedGroups.single())
        }

        val matchedIot = iotAll.filter { d ->
            val nOk = nameQ.isEmpty() || d.name.lowercase().contains(nameQ) || d.brand.lowercase().contains(nameQ)
            val rOk = roomQ.isEmpty() || d.room.lowercase().contains(roomQ)
            val cOk = catQ.isEmpty() || d.category.name.lowercase() == catQ || d.category.labelEn.lowercase().contains(catQ) || d.category.labelId.lowercase().contains(catQ)
            nOk && rOk && cOk
        }
        val matchedIr = irAll.filter { d ->
            val nOk = nameQ.isEmpty() || d.name.lowercase().contains(nameQ) || d.brand.lowercase().contains(nameQ)
            val rOk = roomQ.isEmpty() || d.room.lowercase().contains(roomQ)
            val cOk = catQ.isEmpty() || d.category.name.lowercase() == catQ || d.category.labelEn.lowercase().contains(catQ) || d.category.labelId.lowercase().contains(catQ) || (catQ == "ac" && d.category == DeviceCategory.AC)
            nOk && rOk && cOk
        }

        val total = matchedIot.size + matchedIr.size
        return when {
            total == 0 && matchedGroups.isEmpty() -> UnifiedResolve.NotFound
            total == 0 && matchedGroups.size == 1 -> UnifiedResolve.GroupTarget(matchedGroups.single())
            total == 1 && matchedIot.size == 1 -> UnifiedResolve.IotTarget(matchedIot.single())
            total == 1 && matchedIr.size == 1 -> UnifiedResolve.IrTarget(matchedIr.single())
            else -> UnifiedResolve.Ambiguous(
                matchedIot.map { "${it.name} (${it.room})" } + matchedIr.map { "${it.name} (${it.room})" },
            )
        }
    }

    private fun buildJsonRoomFilter(room: String): Map<String, String> = mapOf("room" to room)

    private fun parseObject(raw: String): JsonObject = try {
        json.decodeFromString<JsonObject>(raw)
    } catch (_: Exception) {
        JsonObject(emptyMap())
    }

    private sealed interface UnifiedResolve {
        data object NotFound : UnifiedResolve
        data class Ambiguous(val labels: List<String>) : UnifiedResolve
        data class IrTarget(val device: PairedDevice) : UnifiedResolve
        data class IotTarget(val device: SmartDevice) : UnifiedResolve
        data class GroupTarget(val group: DeviceGroup) : UnifiedResolve
    }

    private companion object {
        const val LIST_DEVICES_SCHEMA =
            """{"name":"list_devices","description":"List all saved IR, Smart IoT devices, and room groups.","parameters":{"type":"object","properties":{"room":{"type":"string"},"category":{"type":"string"}}}}"""

        const val GET_ROOM_DEVICES_SCHEMA =
            """{"name":"get_room_devices","description":"List devices and groups inside a specific room.","parameters":{"type":"object","properties":{"room":{"type":"string"}},"required":["room"]}}"""

        const val GET_CAPABILITIES_SCHEMA =
            """{"name":"get_device_capabilities","description":"Inspect supported IR/IoT capabilities and child lock status.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"}}}}"""

        const val GET_DEVICE_STATUS_SCHEMA =
            """{"name":"get_device_status","description":"Get latest online/power/watt readback for IoT devices or IR unverified notice.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"}}}}"""

        const val CONTROL_DEVICE_SCHEMA =
            """{"name":"control_device","description":"Dispatch validated command to an IR device, Smart Plug/Bulb, or Room Group.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"category":{"type":"string"},"action":{"type":"string"},"power_on":{"type":"boolean"},"brightness_pct":{"type":"integer"},"confirm_toggle_power":{"type":"boolean"},"temp_c":{"type":"integer"},"mode":{"type":"string"},"fan_speed":{"type":"string"},"swing":{"type":"boolean"},"swing_v":{"type":"boolean"},"swing_h":{"type":"boolean"},"airflow_direction":{"type":"string"},"timer_minutes":{"type":"integer"},"sleep":{"type":"boolean"},"turbo":{"type":"boolean"},"eco":{"type":"boolean"},"quiet":{"type":"boolean"},"display_led":{"type":"boolean"},"scope":{"type":"string"},"confirm_risk":{"type":"boolean"}}}}"""

        const val GET_CURRENT_POWER_SCHEMA =
            """{"name":"get_current_power","description":"Read real-time W, V, and mA from a smart plug or meter.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"}}}}"""

        const val GET_ENERGY_USAGE_SCHEMA =
            """{"name":"get_energy_usage","description":"Compute DAY, WEEK, MONTH, or YEAR kWh consumption and IDR cost.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"period":{"type":"string"}}}}"""

        const val RUN_SCENE_SCHEMA =
            """{"name":"run_scene","description":"Execute a saved Tap-to-Run scene by name.","parameters":{"type":"object","properties":{"scene_name":{"type":"string"}},"required":["scene_name"]}}"""

        const val CREATE_SCHEDULE_SCHEMA =
            """{"name":"create_schedule","description":"Propose a Schedule, Countdown, Circulate, Random, Auto-Off/Inching, or Astronomical timer (requires user confirmation in UI before activating).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"room":{"type":"string"},"action":{"type":"string"},"schedule_type":{"type":"string"},"hour":{"type":"integer"},"minute":{"type":"integer"},"end_hour":{"type":"integer"},"end_minute":{"type":"integer"},"solar_event":{"type":"string"},"solar_offset_minutes":{"type":"integer"},"circulate_on_minutes":{"type":"integer"},"circulate_off_minutes":{"type":"integer"},"inching_seconds":{"type":"integer"},"duration_minutes":{"type":"integer"},"name":{"type":"string"}}}}"""

        const val CREATE_AUTOMATION_SCHEMA =
            """{"name":"create_automation","description":"Propose an energy/overcharge automation rule (requires user confirmation in UI).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"threshold_watts":{"type":"number"},"below_minutes":{"type":"integer"},"name":{"type":"string"}}}}"""

        const val SET_CHILD_LOCK_SCHEMA =
            """{"name":"set_child_lock","description":"Enable App Child Lock on a smart device (unlocking always requires PIN/Biometric in UI).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"locked":{"type":"boolean"}}}}"""

        const val GET_SCHEDULES_SCHEMA =
            """{"name":"get_schedules","description":"List saved timers, schedules, and automation rules.","parameters":{"type":"object","properties":{"device_name":{"type":"string"}}}}"""

        const val SET_RELAY_STATUS_SCHEMA =
            """{"name":"set_relay_status","description":"Configure plug Relay Restore on power outage (OFF, ON, RESTORE_LAST).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"relay_mode":{"type":"string"}}}}"""

        const val SET_LIGHT_MODE_SCHEMA =
            """{"name":"set_light_mode","description":"Configure plug LED indicator mode (INDICATE_ON_OFF, INDICATE_LOCATION, ALWAYS_OFF).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"light_mode":{"type":"string"}}}}"""

        const val CLEAR_ENERGY_DATA_SCHEMA =
            """{"name":"clear_energy_data","description":"Delete local energy history in Room for a smart plug (requires confirm_clear=true).","parameters":{"type":"object","properties":{"device_name":{"type":"string"},"confirm_clear":{"type":"boolean"}}}}"""
    }
}
