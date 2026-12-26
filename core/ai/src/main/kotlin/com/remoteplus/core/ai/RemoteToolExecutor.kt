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
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class AutomationProposalDto(
    val name: String,
    val ruleType: String,
    val targetUniversalId: String,
    val targetDisplayName: String,
    val action: String,
    val enabled: Boolean = true,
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
    val isOneTime: Boolean = false,
    val targetDateIso: String? = null,
    val timezoneId: String = java.time.ZoneId.systemDefault().id,
) {
    fun toRule(homeId: Long = 1L): AutomationRule {
        val parsedType = AutomationRuleType.entries.firstOrNull { it.name == ruleType } ?: AutomationRuleType.SCHEDULE
        val parsedAction = UniversalActionType.entries.firstOrNull { it.name == action } ?: UniversalActionType.POWER_OFF
        val oneShotMarker = if (isOneTime && !targetDateIso.isNullOrBlank()) "ONCE:$targetDateIso" else null
        return AutomationRule(
            homeId = homeId,
            name = name,
            ruleType = parsedType,
            enabled = enabled,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            daysOfWeekMask = daysOfWeekMask.coerceIn(1, 127),
            durationMinutes = durationMinutes.coerceAtLeast(0),
            thresholdWatts = thresholdWatts,
            belowWattsDurationMinutes = belowWattsDurationMinutes.coerceAtLeast(1),
            timezoneId = timezoneId.ifBlank { ZoneId.systemDefault().id },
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
            triggerMetric = oneShotMarker,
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
    val statePill: String? = null,
    val disambiguationOptions: List<String> = emptyList(),
    val navigationRoute: String? = null,
    val navigationLabel: String? = null,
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
    private val recentMutations = ConcurrentHashMap<String, Long>()

    private fun checkDuplicateMutation(key: String, recordNow: Boolean = true): ToolExecutionResult? {
        val now = clockMs()
        val prev = recentMutations[key]
        if (prev != null && (now - prev) in 0 until DUPLICATE_GUARD_WINDOW_MS) {
            return ToolExecutionResult(
                status = "DUPLICATE_SUPPRESSED",
                message = "Identical command was already executed within 1.5 s; suppressed duplicate dispatch.",
                receiptStatus = "DUPLICATE_SUPPRESSED",
                statePill = "DUP",
            )
        }
        if (recordNow) {
            recentMutations[key] = now
        }
        return null
    }

    private fun recordMutation(key: String) {
        recentMutations[key] = clockMs()
    }

    fun registeredToolSchemas(): List<String> = toolBindings().map { it.schema }

    suspend fun executeNamedTool(toolName: String, paramsJson: String): ToolExecutionResult {
        val binding = toolBindings().firstOrNull { binding ->
            val parsedName = runCatching {
                json.parseToJsonElement(binding.schema).jsonObject["name"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            parsedName == toolName
        } ?: return ToolExecutionResult("UNKNOWN_TOOL", "Unregistered tool '$toolName'.")
        return binding.handler(paramsJson)
    }

    private fun toolBindings(): List<ToolBinding> = listOf(
        ToolBinding(LIST_DEVICES_SCHEMA, notifyUi = false, ::executeListDevices),
        ToolBinding(GET_ROOM_DEVICES_SCHEMA, notifyUi = false, ::executeGetRoomDevices),
        ToolBinding(GET_CAPABILITIES_SCHEMA, notifyUi = false, ::executeGetCapabilities),
        ToolBinding(GET_DEVICE_STATUS_SCHEMA, notifyUi = false, ::executeGetDeviceStatus),
        ToolBinding(CONTROL_DEVICE_SCHEMA, notifyUi = true, ::executeControlDevice),
        ToolBinding(GET_CURRENT_POWER_SCHEMA, notifyUi = true, ::executeGetCurrentPower),
        ToolBinding(GET_ENERGY_USAGE_SCHEMA, notifyUi = true, ::executeGetEnergyUsage),
        ToolBinding(RUN_SCENE_SCHEMA, notifyUi = true, ::executeRunScene),
        ToolBinding(CREATE_SCHEDULE_SCHEMA, notifyUi = true) { executeProposeAutomation(it, isSchedule = true) },
        ToolBinding(CREATE_AUTOMATION_SCHEMA, notifyUi = true) { executeProposeAutomation(it, isSchedule = false) },
        ToolBinding(SET_CHILD_LOCK_SCHEMA, notifyUi = true, ::executeSetChildLock),
        ToolBinding(GET_SCHEDULES_SCHEMA, notifyUi = true, ::executeGetSchedules),
        ToolBinding(SET_RELAY_STATUS_SCHEMA, notifyUi = true, ::executeSetRelayStatus),
        ToolBinding(SET_LIGHT_MODE_SCHEMA, notifyUi = true, ::executeSetLightMode),
        ToolBinding(CLEAR_ENERGY_DATA_SCHEMA, notifyUi = true, ::executeClearEnergyData),
        ToolBinding(FIND_DEVICE_SCHEMA, notifyUi = true, ::executeFindDevice),
        ToolBinding(GET_DEVICE_STATE_SCHEMA, notifyUi = true, ::executeGetDeviceState),
        ToolBinding(SET_DEVICE_POWER_SCHEMA, notifyUi = true, ::executeSetDevicePower),
        ToolBinding(SET_AC_TEMPERATURE_SCHEMA, notifyUi = true, ::executeSetAcTemperature),
        ToolBinding(SET_AC_MODE_SCHEMA, notifyUi = true, ::executeSetAcMode),
        ToolBinding(SET_AC_FAN_SPEED_SCHEMA, notifyUi = true, ::executeSetAcFanSpeed),
        ToolBinding(SET_AC_FAN_SCHEMA, notifyUi = true, ::executeSetAcFanSpeed),
        ToolBinding(SET_AC_SWING_SCHEMA, notifyUi = true, ::executeSetAcSwing),
        ToolBinding(SET_TV_VOLUME_SCHEMA, notifyUi = true, ::executeSetTvVolume),
        ToolBinding(SET_TV_CHANNEL_SCHEMA, notifyUi = true, ::executeSetTvChannel),
        ToolBinding(SEND_IR_COMMAND_SCHEMA, notifyUi = true, ::executeSendIrCommand),
        ToolBinding(SEARCH_IR_PROFILES_SCHEMA, notifyUi = true, ::executeSearchIrProfiles),
        ToolBinding(FIND_REMOTE_PROFILES_SCHEMA, notifyUi = true, ::executeSearchIrProfiles),
        ToolBinding(GET_ENERGY_CONSUMPTION_SCHEMA, notifyUi = true, ::executeGetEnergyUsage),
        ToolBinding(SET_SMART_OFF_SCHEMA, notifyUi = true, ::executeSetSmartOff),
        ToolBinding(START_PAIRING_SCHEMA, notifyUi = true, ::executeStartPairing),
    )

    fun toolSchemasForBucket(bucket: AssistantIntentBucket?): List<String> = when (bucket) {
        null -> toolBindings().map { it.schema }
        AssistantIntentBucket.GENERAL_CHAT -> emptyList()
        AssistantIntentBucket.DEVICE_QUERY -> listOf(
            LIST_DEVICES_SCHEMA,
            FIND_DEVICE_SCHEMA,
            GET_DEVICE_STATE_SCHEMA,
            GET_ROOM_DEVICES_SCHEMA,
        )
        AssistantIntentBucket.AC_CONTROL -> listOf(
            FIND_DEVICE_SCHEMA,
            SET_AC_TEMPERATURE_SCHEMA,
            CONTROL_DEVICE_SCHEMA,
        )
        AssistantIntentBucket.DEVICE_CONTROL -> listOf(
            FIND_DEVICE_SCHEMA,
            SEND_IR_COMMAND_SCHEMA,
            CONTROL_DEVICE_SCHEMA,
        )
        AssistantIntentBucket.SCHEDULE_AUTOMATION -> listOf(
            FIND_DEVICE_SCHEMA,
            CREATE_SCHEDULE_SCHEMA,
            GET_SCHEDULES_SCHEMA,
            RUN_SCENE_SCHEMA,
        )
        AssistantIntentBucket.ENERGY_MONITOR -> listOf(
            FIND_DEVICE_SCHEMA,
            GET_CURRENT_POWER_SCHEMA,
            GET_ENERGY_CONSUMPTION_SCHEMA,
            SET_SMART_OFF_SCHEMA,
        )
        AssistantIntentBucket.SAFETY_SETTINGS -> listOf(
            FIND_DEVICE_SCHEMA,
            SET_CHILD_LOCK_SCHEMA,
            SET_RELAY_STATUS_SCHEMA,
            SET_LIGHT_MODE_SCHEMA,
            CLEAR_ENERGY_DATA_SCHEMA,
        )
        AssistantIntentBucket.PAIRING_CATALOG -> listOf(
            FIND_REMOTE_PROFILES_SCHEMA,
            SEARCH_IR_PROFILES_SCHEMA,
            START_PAIRING_SCHEMA,
            LIST_DEVICES_SCHEMA,
        )
    }

    fun openApiToolProviders(
        onToolExecuted: (ToolExecutionResult) -> Unit = {},
        bucket: AssistantIntentBucket? = null,
    ): List<ToolProvider> {
        val allowedSchemas = toolSchemasForBucket(bucket).toSet()
        return toolBindings()
            .filter { bucket == null || it.schema in allowedSchemas }
            .map { binding ->
                tool(object : OpenApiTool {
                    override fun getToolDescriptionJsonString(): String = binding.schema
                    override fun execute(paramsJsonString: String): String =
                        runBlocking {
                            binding.handler(paramsJsonString)
                                .also { if (binding.notifyUi) onToolExecuted(it) }
                                .let { json.encodeToString(it) }
                        }
                })
            }
    }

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
                message = "Multiple matching devices found. Choose one device.",
                candidateNames = unified.labels,
                disambiguationOptions = unified.labels,
            )
            is UnifiedResolve.IrTarget -> {
                val target = unified.device
                val detail = if (target.category == DeviceCategory.AC) {
                    val proto = AcProtocol.resolve(target.profileId, target.brand, target.model, target.protocolLabel)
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
            is UnifiedResolve.Ambiguous -> ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = "Multiple devices match.",
                candidateNames = unified.labels,
                disambiguationOptions = unified.labels,
            )
            is UnifiedResolve.IrTarget -> ToolExecutionResult(
                status = "OK",
                message = "${unified.device.name} uses one-way Infrared (${unified.device.protocolLabel}); live device state is unverified.",
                deviceId = unified.device.id,
                deviceName = unified.device.name,
                receiptStatus = "UNVERIFIED",
                verifiedHardwareFeedback = false,
                statePill = "UNVERIFIED",
            )
            is UnifiedResolve.IotTarget -> {
                val st = smartRepo?.getIotDeviceState(unified.device.id)
                if (st == null || !st.online) {
                    ToolExecutionResult(
                        status = "OK",
                        message = "${unified.device.name} is offline or awaiting first readback.",
                        deviceId = unified.device.id,
                        deviceName = unified.device.name,
                        receiptStatus = "OFFLINE",
                        verifiedHardwareFeedback = false,
                        statePill = "OFFLINE",
                    )
                } else {
                    val staleNote = if (st.isStale(clockMs())) " (telemetry stale)" else ""
                    val powerPart = st.powerOn?.let { if (it) "ON" else "OFF" } ?: "Unknown"
                    val watPart = st.activePowerW?.let { " · ${"%.1f".format(it)} W" }.orEmpty()
                    ToolExecutionResult(
                        status = "OK",
                        message = "${unified.device.name}: $powerPart$watPart (${st.confirmationSource.name}$staleNote).",
                        deviceId = unified.device.id,
                        deviceName = unified.device.name,
                        receiptStatus = st.confirmationSource.name,
                        verifiedHardwareFeedback = true,
                        statePill = powerPart.uppercase(),
                    )
                }
            }
            is UnifiedResolve.GroupTarget -> ToolExecutionResult(
                status = "OK",
                message = "Group '${unified.group.name}' contains ${unified.group.memberDeviceIds.size} members.",
                deviceId = unified.group.id,
                deviceName = unified.group.name,
                statePill = "GROUP",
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
                    disambiguationOptions = unified.labels,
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
            (device.category.isHighRisk || device.isHighRiskLoad || device.requiresHighRiskConfirm) &&
            mappedAction in setOf(
                UniversalActionType.POWER_ON,
                UniversalActionType.OPEN_COVER,
                UniversalActionType.UNLOCK_DEVICE,
                UniversalActionType.SET_CUSTOM_DP,
            ) &&
            !confirmRisk
        ) {
            return ToolExecutionResult(
                status = "CONFIRMATION_REQUIRED",
                message = "'${device.name}' (${device.category.labelEn}) requires explicit safety confirmation. Confirm confirm_risk=true before actuating.",
                deviceId = device.id,
                deviceName = device.name,
            )
        }
        val dedupKey = "iot:${device.id}:${mappedAction.name}:${brightness ?: ""}"
        checkDuplicateMutation(dedupKey, recordNow = false)?.let { return it }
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
        if (res.status == UniversalDispatchStatus.CONFIRMED ||
            res.status == UniversalDispatchStatus.ACKNOWLEDGED ||
            res.status == UniversalDispatchStatus.SENT_UNVERIFIED
        ) {
            recordMutation(dedupKey)
        }
        val iotRoute = when (device.category) {
            DeviceCategory.SMART_PLUG -> "iot_plug:${device.id}"
            DeviceCategory.SMART_BULB -> "iot_bulb:${device.id}"
            else -> "iot_universal:${device.id}"
        }
        return mapUniversalResult(device.id, device.name, res, iotRoute)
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
        return mapUniversalResult(group.id, group.name, res, "group:${group.id}")
    }

    private fun mapUniversalResult(
        id: Long,
        name: String,
        res: com.remoteplus.core.model.UniversalDispatchResult,
        navigationRoute: String? = null,
    ): ToolExecutionResult {
        val isSuccess = res.status == UniversalDispatchStatus.CONFIRMED ||
            res.status == UniversalDispatchStatus.ACKNOWLEDGED ||
            res.status == UniversalDispatchStatus.SENT_UNVERIFIED
        val pill = when (res.status) {
            UniversalDispatchStatus.LOCKED -> "LOCKED"
            UniversalDispatchStatus.OFFLINE -> "OFFLINE"
            UniversalDispatchStatus.RATE_LIMITED -> "COOLDOWN"
            UniversalDispatchStatus.CONFIRMED, UniversalDispatchStatus.ACKNOWLEDGED -> when (res.confirmedState?.powerOn) {
                true -> "ON"
                false -> "OFF"
                null -> "OK"
            }
            UniversalDispatchStatus.SENT_UNVERIFIED -> "SENT"
            else -> "ERROR"
        }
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
            statePill = pill,
            navigationRoute = navigationRoute,
            navigationLabel = if (navigationRoute != null) "Open remote" else null,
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
            is UnifiedResolve.Ambiguous -> return ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = "Multiple targets match.",
                candidateNames = unified.labels,
                disambiguationOptions = unified.labels,
            )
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
            daysOfWeekMask = (args["days_of_week_mask"]?.jsonPrimitive?.intOrNull ?: 127).coerceIn(1, 127),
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
            isOneTime = args["is_one_time"]?.jsonPrimitive?.booleanOrNull ?: false,
            targetDateIso = args["target_date_iso"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            timezoneId = args["timezone_id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: ZoneId.systemDefault().id,
        )
        return ToolExecutionResult(
            status = "CONFIRMATION_REQUIRED",
            message = "Proposed schedule '$name' for $targetName at ${"%02d:%02d".format(hour, minute)}. Approve in Assistant to activate.",
            deviceName = targetName,
            proposalTitle = name,
            proposalJson = json.encodeToString(dto),
            statePill = "PENDING",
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
                statePill = "LOCKED",
            )
        }
        smartRepo?.saveIotDevice(dev.copy(appChildLock = true))
        return ToolExecutionResult(
            status = "DISPATCHED",
            message = "App Child Lock enabled on '${dev.name}'.",
            deviceId = dev.id,
            deviceName = dev.name,
            receiptStatus = "LOCKED_ENABLED",
            statePill = "LOCKED",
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
            return ToolExecutionResult(
                "EMPTY",
                "No saved timers or automation rules match.",
                navigationRoute = "smart",
                navigationLabel = "Open Smart",
            )
        }
        val list = rules.map { r ->
            "${r.name} [${r.ruleType.labelEn}, ${if (r.enabled) "ON" else "PAUSED"}, ${"%02d:%02d".format(r.hour, r.minute)}]"
        }
        return ToolExecutionResult(
            "OK",
            list.joinToString("; "),
            candidateNames = list,
            navigationRoute = "smart",
            navigationLabel = "Open Smart",
        )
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
        val protocol = AcProtocol.resolve(device.profileId, device.brand, device.model, device.protocolLabel)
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
        val baseTemp = existing.temperatureC.coerceIn(protocol.minTempC, protocol.maxTempC)
        val tempDelta = args["temp_delta"]?.jsonPrimitive?.intOrNull ?: 0
        val requestedTemp = args["temp_c"]?.jsonPrimitive?.intOrNull ?: (baseTemp + tempDelta)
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
        val ecoLevelArg = args["eco_level_pct"]?.jsonPrimitive?.intOrNull
        if ((ecoArg != null || ecoLevelArg != null) && !caps.supportsEco) {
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
            sleepArg != null || turboArg != null || ecoArg != null || ecoLevelArg != null || quietArg != null || ledArg != null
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
            ecoArg != null || ecoLevelArg != null -> AcCommandTrigger.ECO
            quietArg != null -> AcCommandTrigger.QUIET
            ledArg != null -> AcCommandTrigger.DISPLAY_LED
            powerArg == true || actionRaw.equals("power_on", true) || actionRaw.equals("on", true) ||
                (!existing.powerOn && requestedPower && protocol == AcProtocol.SAMSUNG_AC) ->
                AcCommandTrigger.POWER_ON
            else -> AcCommandTrigger.FULL_STATE
        }

        val resolvedEcoLevel = when {
            ecoLevelArg == 0 || ecoArg == false -> 0
            ecoLevelArg != null -> when (ecoLevelArg) {
                80, 60, 40 -> ecoLevelArg
                else -> return ToolExecutionResult("INVALID_PARAMETERS", "Eco level must be 80, 60, 40, or 0.", device.id, device.name)
            }
            ecoArg == true -> existing.ecoLevelPct.takeIf { it in listOf(80, 60, 40) } ?: 80
            else -> existing.ecoLevelPct
        }
        val nextEcoOn = ecoArg ?: if (ecoLevelArg != null) resolvedEcoLevel > 0 else existing.ecoMode
        val isLgEnergyProtocol = protocol == AcProtocol.LG_28BIT ||
            protocol == AcProtocol.LG2_DUAL_28BIT ||
            protocol == AcProtocol.LG_ESAVER_28BIT
        val coherentMode = if (nextEcoOn && isLgEnergyProtocol && modeArg == null) AcMode.COOL else requestedMode
        val coherentTurbo = if (nextEcoOn && isLgEnergyProtocol) false else (turboArg ?: existing.turboMode)

        val desired = existing.copy(
            protocol = protocol,
            powerOn = requestedPower,
            temperatureC = requestedTemp,
            mode = coherentMode,
            fanSpeed = requestedFan,
            swing = swingVArg ?: existing.swing,
            horizontalSwing = swingHArg ?: existing.horizontalSwing,
            airflowDirection = requestedDir,
            timerMinutes = timerArg ?: existing.timerMinutes,
            sleepMode = sleepArg ?: existing.sleepMode,
            turboMode = coherentTurbo,
            ecoMode = nextEcoOn,
            ecoLevelPct = if (nextEcoOn) resolvedEcoLevel.takeIf { it > 0 } ?: 80 else resolvedEcoLevel,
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
        val featureTag = listOfNotNull(
            if (desired.ecoMode) "Eco${desired.ecoLevelPct}" else null,
            if (desired.quietMode) "Quiet" else null,
            if (desired.turboMode) "Turbo" else null,
            if (desired.swing) "Swing" else null,
        ).joinToString("+")
        val actionLabel = if (desired.powerOn) {
            listOfNotNull(
                "ON ${desired.temperatureC}°C ${desired.mode.name}",
                featureTag.takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
        } else {
            "OFF"
        }
        return dispatchAndRecordIr(
            device = device,
            actionLabel = actionLabel,
            frame = frame,
            statePill = if (desired.powerOn) "${desired.temperatureC}°C" else "OFF",
            onSent = { repository.saveDesiredAcState(desired) },
        )
    }

    private suspend fun handleKeyedDeviceControl(
        device: PairedDevice,
        args: JsonObject,
        actionRaw: String,
        bypassDuplicateGuard: Boolean = false,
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
        return dispatchAndRecordIr(
            device = device,
            actionLabel = mappedName,
            frame = frame,
            bypassDuplicateGuard = bypassDuplicateGuard,
        )
    }

    private suspend fun dispatchAndRecordIr(
        device: PairedDevice,
        actionLabel: String,
        frame: IrFrame,
        statePill: String = "SENT",
        bypassDuplicateGuard: Boolean = false,
        onSent: suspend () -> Unit = {},
    ): ToolExecutionResult {
        val dedupKey = "ir:${device.id}:$actionLabel"
        if (!bypassDuplicateGuard) {
            checkDuplicateMutation(dedupKey, recordNow = false)?.let { return it }
        }
        val receipt = dispatcher.send("ai-${UUID.randomUUID()}", frame)
        val now = clockMs()
        if (receipt == IrSendReceipt.SENT_UNVERIFIED) {
            recordMutation(dedupKey)
            onSent()
        }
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
            statePill = if (receipt == IrSendReceipt.SENT_UNVERIFIED) statePill else "ERROR",
            navigationRoute = "ir_remote:${device.id}",
            navigationLabel = "Open remote",
        )
    }

    suspend fun executeFindDevice(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val query = (args["query"] ?: args["device_name"] ?: args["target"])?.jsonPrimitive?.content?.trim().orEmpty()
        val room = args["room"]?.jsonPrimitive?.content?.trim().orEmpty()
        val category = args["category"]?.jsonPrimitive?.content?.trim().orEmpty()
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = query.takeIf { it.isNotEmpty() },
            room = room.takeIf { it.isNotEmpty() },
            categoryHint = category.takeIf { it.isNotEmpty() },
        )
        return when (unified) {
            is UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "No saved device matches '${query.ifBlank { category.ifBlank { room } }}'.")
            is UnifiedResolve.Ambiguous -> ToolExecutionResult(
                status = "CLARIFICATION_REQUIRED",
                message = "Multiple matching devices found. Choose one.",
                candidateNames = unified.labels,
                disambiguationOptions = unified.labels,
            )
            is UnifiedResolve.IotTarget -> ToolExecutionResult(
                status = "OK",
                message = "Found Smart ${unified.device.category.labelEn} '${unified.device.name}' in ${unified.device.room}.",
                deviceId = unified.device.id,
                deviceName = unified.device.name,
                candidateNames = listOf("${unified.device.name} (${unified.device.room})"),
            )
            is UnifiedResolve.IrTarget -> ToolExecutionResult(
                status = "OK",
                message = "Found IR ${unified.device.category.labelEn} '${unified.device.name}' in ${unified.device.room} (${unified.device.protocolLabel}).",
                deviceId = unified.device.id,
                deviceName = unified.device.name,
                candidateNames = listOf("${unified.device.name} (${unified.device.room})"),
            )
            is UnifiedResolve.GroupTarget -> ToolExecutionResult(
                status = "OK",
                message = "Found Group '${unified.group.name}' in ${unified.group.roomName} (${unified.group.memberDeviceIds.size} members).",
                deviceId = unified.group.id,
                deviceName = unified.group.name,
                candidateNames = listOf(unified.group.name),
            )
        }
    }

    suspend fun executeGetDeviceState(paramsJson: String): ToolExecutionResult =
        executeGetDeviceStatus(remapTargetAlias(paramsJson))

    suspend fun executeSetDevicePower(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val rawPower = args["power_on"]?.jsonPrimitive
        val powerOn = rawPower?.booleanOrNull ?: when (rawPower?.content?.trim()?.lowercase()) {
            "true", "on", "nyala", "enable" -> true
            "false", "off", "mati", "disable" -> false
            else -> return ToolExecutionResult("INVALID_PARAMETERS", "Specify power_on=true or power_on=false.")
        }
        val forward = buildJsonObject {
            args.forEach { (k, v) -> put(k, v) }
            put("power_on", powerOn)
            put("action", if (powerOn) "power_on" else "power_off")
        }
        return executeControlDevice(forward.toString())
    }

    suspend fun executeSetAcTemperature(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val temp = (args["temperature_c"] ?: args["temp_c"] ?: args["temperature"])?.jsonPrimitive?.intOrNull
            ?: return ToolExecutionResult("INVALID_PARAMETERS", "Specify integer temperature_c (e.g. 24).")
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content ?: "AC",
        )
        val ac = when (unified) {
            is UnifiedResolve.IrTarget -> if (unified.device.category == DeviceCategory.AC) unified.device else {
                return ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' is not an AC device.", unified.device.id, unified.device.name)
            }
            is UnifiedResolve.Ambiguous -> return ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple ACs match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            is UnifiedResolve.IotTarget -> return ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' does not support IR AC temperature.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> return ToolExecutionResult("UNSUPPORTED_COMMAND", "Groups do not support direct AC temperature control.", unified.group.id, unified.group.name)
            UnifiedResolve.NotFound -> return ToolExecutionResult("DEVICE_NOT_FOUND", "No saved AC matches this request.")
        }
        val forward = buildJsonObject {
            put("device_id", "ir:${ac.id}")
            put("temp_c", temp)
            put("power_on", args["power_on"]?.jsonPrimitive?.booleanOrNull ?: true)
        }
        return executeControlDevice(forward.toString())
    }

    suspend fun executeSetAcMode(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val mode = args["mode"]?.jsonPrimitive?.content?.trim()?.uppercase().orEmpty()
        if (mode.isEmpty()) return ToolExecutionResult("INVALID_PARAMETERS", "Specify AC mode (COOL, HEAT, DRY, AUTO, FAN).")
        val forward = buildJsonObject {
            args.forEach { (k, v) -> put(k, v) }
            if (!args.containsKey("device_id") && !args.containsKey("category")) put("category", "AC")
            put("mode", mode)
        }
        return executeAcOnlyForward(forward)
    }

    suspend fun executeSetAcFanSpeed(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val fan = (args["fan_speed"] ?: args["speed"])?.jsonPrimitive?.content?.trim()?.uppercase().orEmpty()
        if (fan.isEmpty()) return ToolExecutionResult("INVALID_PARAMETERS", "Specify fan_speed (AUTO, LOW, MEDIUM, HIGH).")
        val forward = buildJsonObject {
            args.forEach { (k, v) -> put(k, v) }
            if (!args.containsKey("device_id") && !args.containsKey("category")) put("category", "AC")
            put("fan_speed", fan)
        }
        return executeAcOnlyForward(forward)
    }

    suspend fun executeSetAcSwing(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val swingV = (args["swing_v"] ?: args["vertical"] ?: args["swing"])?.jsonPrimitive?.booleanOrNull
        val swingH = (args["swing_h"] ?: args["horizontal"])?.jsonPrimitive?.booleanOrNull
        if (swingV == null && swingH == null) {
            return ToolExecutionResult("INVALID_PARAMETERS", "Specify vertical (swing_v) or horizontal (swing_h) boolean swing state.")
        }
        val forward = buildJsonObject {
            args.forEach { (k, v) -> put(k, v) }
            if (!args.containsKey("device_id") && !args.containsKey("category")) put("category", "AC")
            swingV?.let { put("swing_v", it) }
            swingH?.let { put("swing_h", it) }
        }
        return executeAcOnlyForward(forward)
    }

    private suspend fun executeAcOnlyForward(args: JsonObject): ToolExecutionResult {
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.IrTarget -> if (unified.device.category == DeviceCategory.AC) {
                executeControlDevice(args.toString())
            } else {
                ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' is not an AC remote.", unified.device.id, unified.device.name)
            }
            is UnifiedResolve.Ambiguous -> ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple devices match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "No saved AC matches this request.")
            is UnifiedResolve.IotTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' is not an AC remote.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "Room groups do not support AC commands.", unified.group.id, unified.group.name)
        }
    }

    suspend fun executeSendIrCommand(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val signalName = (args["signal_name"] ?: args["command"] ?: args["action"])?.jsonPrimitive?.content?.trim().orEmpty()
        if (signalName.isEmpty()) {
            return ToolExecutionResult("INVALID_PARAMETERS", "Specify signal_name (e.g. Power, Mute, Vol_up).")
        }
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        return when (unified) {
            is UnifiedResolve.IrTarget -> if (unified.device.category == DeviceCategory.AC) {
                handleAcControl(unified.device, args, signalName)
            } else {
                handleKeyedDeviceControl(unified.device, args, signalName)
            }
            is UnifiedResolve.Ambiguous -> ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple IR remotes match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            is UnifiedResolve.IotTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' is a Smart IoT device, not an IR remote.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "Use control_device for Smart Groups.", unified.group.id, unified.group.name)
            UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "No saved IR device matches this request.")
        }
    }

    suspend fun executeSetTvVolume(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val direction = (args["direction"] ?: args["action"])?.jsonPrimitive?.content?.trim()?.lowercase().orEmpty()
        val muteFlag = args["mute"]?.jsonPrimitive?.booleanOrNull == true
        val steps = (args["steps"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 5)
        val signalName = when {
            muteFlag || direction == "mute" -> "Mute"
            direction == "up" || direction == "increase" || direction == "vol_up" -> "Vol_up"
            direction == "down" || direction == "decrease" || direction == "vol_down" || direction == "vol_dn" -> "Vol_dn"
            else -> return ToolExecutionResult("INVALID_PARAMETERS", "Specify direction (up, down, or mute).")
        }
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content ?: DeviceCategory.TV.name,
        )
        return when (unified) {
            is UnifiedResolve.IrTarget -> {
                val repeatCount = if (signalName == "Mute") 1 else steps
                var last = ToolExecutionResult("INVALID_PARAMETERS", "No steps executed.")
                repeat(repeatCount) { idx ->
                    if (idx > 0) kotlinx.coroutines.delay(90L)
                    last = handleKeyedDeviceControl(
                        device = unified.device,
                        args = args,
                        actionRaw = signalName,
                        bypassDuplicateGuard = idx > 0,
                    )
                    if (last.status != "DISPATCHED") return last
                }
                if (repeatCount > 1) {
                    last.copy(message = "Sent '$signalName' x$repeatCount to '${unified.device.name}' (unverified one-way IR).")
                } else {
                    last
                }
            }
            is UnifiedResolve.Ambiguous -> ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple IR remotes match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            is UnifiedResolve.IotTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' is not a TV IR remote.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> ToolExecutionResult("UNSUPPORTED_COMMAND", "Select a specific TV remote for volume control.", unified.group.id, unified.group.name)
            UnifiedResolve.NotFound -> ToolExecutionResult("DEVICE_NOT_FOUND", "No saved TV matches this volume command.")
        }
    }

    suspend fun executeSetTvChannel(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val rawChannel = (args["channel"] ?: args["direction"])?.jsonPrimitive?.content?.trim().orEmpty()
        if (rawChannel.isEmpty()) {
            return ToolExecutionResult("INVALID_PARAMETERS", "Specify channel number (e.g. 7, 14) or next/prev.")
        }
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content ?: DeviceCategory.TV.name,
        )
        val device = when (unified) {
            is UnifiedResolve.IrTarget -> unified.device
            is UnifiedResolve.Ambiguous -> return ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple IR TVs match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            is UnifiedResolve.IotTarget -> return ToolExecutionResult("UNSUPPORTED_COMMAND", "'${unified.device.name}' does not support IR TV channel tuning.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> return ToolExecutionResult("UNSUPPORTED_COMMAND", "Select a specific TV remote for channel control.", unified.group.id, unified.group.name)
            UnifiedResolve.NotFound -> return ToolExecutionResult("DEVICE_NOT_FOUND", "No saved TV matches this channel command.")
        }
        return when (rawChannel.lowercase()) {
            "next", "up", "ch_up", "ch+" -> handleKeyedDeviceControl(device, args, "Ch_next")
            "prev", "previous", "down", "ch_down", "ch-" -> handleKeyedDeviceControl(device, args, "Ch_prev")
            else -> {
                val digits = rawChannel.filter { it.isDigit() }
                if (digits.isEmpty() || digits.length != rawChannel.length || digits.length > 4) {
                    return ToolExecutionResult("INVALID_PARAMETERS", "Channel must be 1–4 digits or next/prev.")
                }
                var last = ToolExecutionResult("INVALID_PARAMETERS", "No channel digit sent.")
                digits.forEachIndexed { idx, ch ->
                    if (idx > 0) kotlinx.coroutines.delay(110L)
                    last = handleKeyedDeviceControl(
                        device = device,
                        args = args,
                        actionRaw = ch.toString(),
                        bypassDuplicateGuard = idx > 0,
                    )
                    if (last.status != "DISPATCHED") return last
                }
                last.copy(
                    message = "Sent channel '$digits' digits via IR to '${device.name}' (one-way IR; physical channel change unverified).",
                    statePill = "CH $digits",
                )
            }
        }
    }

    fun executeSearchIrProfiles(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val query = (args["query"] ?: args["brand"] ?: args["model"])?.jsonPrimitive?.content?.trim().orEmpty()
        val catStr = args["category"]?.jsonPrimitive?.content?.trim()
        val cat = catStr?.let { c ->
            DeviceCategory.entries.firstOrNull {
                it.name.equals(c, true) || it.labelEn.equals(c, true) || it.labelId.equals(c, true)
            }
        }
        val irHits = catalog.searchIrEntries(query, category = cat).map {
            "${it.brand} · ${it.model} [${it.category.labelEn}, ${it.protocolLabel}]"
        }
        val acHits = if (cat == null || cat == DeviceCategory.AC) {
            catalog.searchAcEntries(query).map {
                "${it.brand} · ${it.model} [AC Full-State, ${it.protocol.label}]"
            }
        } else {
            emptyList()
        }
        val combined = (acHits + irHits).take(5)
        return if (combined.isEmpty()) {
            ToolExecutionResult(
                status = "EMPTY",
                message = "No bundled IR profile matches '${query.ifBlank { catStr ?: "" }}'. Open Manual IR Lab to test unknown signals.",
                navigationRoute = "ir_lab",
                navigationLabel = "Open IR Lab",
            )
        } else {
            ToolExecutionResult(
                status = "OK",
                message = "Found ${acHits.size + irHits.size} offline IR profile(s): ${combined.joinToString("; ")}.",
                candidateNames = combined,
                navigationRoute = "ir_lab",
                navigationLabel = "Open IR Lab",
            )
        }
    }

    suspend fun executeSetSmartOff(paramsJson: String): ToolExecutionResult {
        val args = parseObject(remapTargetAlias(paramsJson))
        val unified = resolveUnifiedTarget(
            rawDeviceId = args["device_id"]?.jsonPrimitive?.content,
            deviceName = args["device_name"]?.jsonPrimitive?.content,
            room = args["room"]?.jsonPrimitive?.content,
            categoryHint = args["category"]?.jsonPrimitive?.content,
        )
        val dev = when (unified) {
            is UnifiedResolve.IotTarget -> unified.device
            is UnifiedResolve.Ambiguous -> return ToolExecutionResult("CLARIFICATION_REQUIRED", "Multiple plugs match. Choose one.", candidateNames = unified.labels, disambiguationOptions = unified.labels)
            is UnifiedResolve.IrTarget -> return ToolExecutionResult("UNSUPPORTED", "'${unified.device.name}' is one-way IR and cannot report watt draw for Smart Off.", unified.device.id, unified.device.name)
            is UnifiedResolve.GroupTarget -> return ToolExecutionResult("UNSUPPORTED", "Select an individual smart plug for Smart Off protection.", unified.group.id, unified.group.name)
            UnifiedResolve.NotFound -> return ToolExecutionResult("DEVICE_NOT_FOUND", "Target smart plug not found.")
        }
        if (DeviceCapability.ENERGY_POWER_W !in dev.capabilities) {
            return ToolExecutionResult("UNSUPPORTED", "'${dev.name}' lacks watt metering telemetry required for Smart Off.", dev.id, dev.name)
        }
        val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
        val thresholdW = (args["threshold_watts"]?.jsonPrimitive?.doubleOrNull ?: dev.overchargeCutoffWatts ?: 3.0).coerceIn(0.5, 50.0)
        val durationMin = (args["duration_minutes"]?.jsonPrimitive?.intOrNull ?: args["below_minutes"]?.jsonPrimitive?.intOrNull ?: dev.overchargeCutoffMinutes ?: 40).coerceIn(5, 240)
        val graceMin = (args["grace_period_minutes"]?.jsonPrimitive?.intOrNull ?: 2).coerceIn(0, 60)
        val title = "${dev.name} Smart Off"
        val dto = AutomationProposalDto(
            name = title,
            ruleType = AutomationRuleType.OVERCHARGE_CUTOFF.name,
            targetUniversalId = dev.universalId,
            targetDisplayName = dev.name,
            action = UniversalActionType.POWER_OFF.name,
            enabled = enabled,
            durationMinutes = graceMin,
            thresholdWatts = thresholdW,
            belowWattsDurationMinutes = durationMin,
        )
        val pumpNote = if (dev.isHighRiskLoad || dev.category == DeviceCategory.SMART_PUMP) {
            " Warning: high-risk pump/load — verify connected load safety before activating."
        } else {
            ""
        }
        return ToolExecutionResult(
            status = "CONFIRMATION_REQUIRED",
            message = if (enabled) {
                "Proposed Smart Off on '${dev.name}': cut power when < ${"%.1f".format(thresholdW)} W for $durationMin min (grace $graceMin min).$pumpNote"
            } else {
                "Proposed disabling Smart Off on '${dev.name}'."
            },
            deviceId = dev.id,
            deviceName = dev.name,
            proposalTitle = title,
            proposalJson = json.encodeToString(dto),
            statePill = "PENDING",
        )
    }

    fun executeStartPairing(paramsJson: String): ToolExecutionResult {
        val args = parseObject(paramsJson)
        val mode = args["mode"]?.jsonPrimitive?.content?.trim()?.lowercase().orEmpty()
        val category = args["category"]?.jsonPrimitive?.content?.trim().orEmpty()
        val goToLab = mode.contains("manual") || mode.contains("unknown") || mode.contains("lab")
        return ToolExecutionResult(
            status = "OK",
            message = if (goToLab) {
                "Ready to launch Guided 4-Step IR Discovery and Custom Signal Lab for unknown ${category.ifBlank { "IR" }} devices."
            } else {
                "Ready to open local offline pairing for ${category.ifBlank { "IR or Smart Home" }} devices (zero cloud account required)."
            },
            navigationRoute = if (goToLab) "ir_lab" else "add_device",
            navigationLabel = if (goToLab) "Open IR Lab" else "Open Add Device",
            statePill = "READY",
        )
    }

    private fun remapTargetAlias(paramsJson: String): String {
        val args = parseObject(paramsJson)
        val target = args["target"]?.jsonPrimitive?.content?.trim() ?: return paramsJson
        if (args.containsKey("device_id") || args.containsKey("device_name")) return paramsJson
        val remapped = buildJsonObject {
            args.forEach { (k, v) -> if (k != "target") put(k, v) }
            if (target.startsWith("iot:") || target.startsWith("ir:") || target.startsWith("group:")) {
                put("device_id", JsonPrimitive(target))
            } else {
                put("device_name", JsonPrimitive(target))
            }
        }
        return remapped.toString()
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

        val rawNameQ = deviceName?.trim()?.lowercase().orEmpty()
        var nameQ = rawNameQ
        var roomQ = room?.trim()?.lowercase().orEmpty()
        if (roomQ.isEmpty() && rawNameQ.endsWith(")") && rawNameQ.contains("(")) {
            val openIdx = rawNameQ.lastIndexOf('(')
            val parsedName = rawNameQ.substring(0, openIdx).trim()
            val parsedRoom = rawNameQ.substring(openIdx + 1, rawNameQ.length - 1).trim()
            if (parsedName.isNotEmpty() && parsedRoom.isNotEmpty()) {
                nameQ = parsedName
                roomQ = parsedRoom
            }
        }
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
            val nOk = nameQ.isEmpty() || d.name.lowercase().contains(nameQ) || d.brand.lowercase().contains(nameQ) ||
                ((nameQ == "lampu" || nameQ == "lamp") && d.category == DeviceCategory.SMART_BULB)
            val rOk = roomQ.isEmpty() || d.room.lowercase().contains(roomQ)
            val cOk = catQ.isEmpty() || d.category.name.lowercase() == catQ || d.category.labelEn.lowercase().contains(catQ) ||
                d.category.labelId.lowercase().contains(catQ) ||
                ((catQ == "lampu" || catQ == "lamp" || catQ == "bulb") && d.category == DeviceCategory.SMART_BULB) ||
                ((catQ == "plug" || catQ == "colokan") && d.category == DeviceCategory.SMART_PLUG)
            nOk && rOk && cOk
        }
        val matchedIr = irAll.filter { d ->
            val nOk = nameQ.isEmpty() || d.name.lowercase().contains(nameQ) || d.brand.lowercase().contains(nameQ) ||
                ((nameQ == "lampu" || nameQ == "lamp") && d.category == DeviceCategory.LIGHTING) ||
                ((nameQ == "kipas" || nameQ == "fan") && d.category == DeviceCategory.FAN)
            val rOk = roomQ.isEmpty() || d.room.lowercase().contains(roomQ)
            val cOk = catQ.isEmpty() || d.category.name.lowercase() == catQ || d.category.labelEn.lowercase().contains(catQ) ||
                d.category.labelId.lowercase().contains(catQ) ||
                (catQ == "ac" && d.category == DeviceCategory.AC) ||
                ((catQ == "lampu" || catQ == "lamp") && d.category == DeviceCategory.LIGHTING) ||
                ((catQ == "kipas" || catQ == "fan") && d.category == DeviceCategory.FAN)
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

    private data class ToolBinding(
        val schema: String,
        val notifyUi: Boolean,
        val handler: suspend (String) -> ToolExecutionResult,
    )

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
            """{"name":"control_device","description":"Control an IR device, Smart Plug/Bulb, or Room Group.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"category":{"type":"string"},"action":{"type":"string"},"power_on":{"type":"boolean"},"brightness_pct":{"type":"integer"},"confirm_toggle_power":{"type":"boolean"},"temp_c":{"type":"integer"},"temp_delta":{"type":"integer"},"mode":{"type":"string"},"fan_speed":{"type":"string"},"swing":{"type":"boolean"},"swing_v":{"type":"boolean"},"swing_h":{"type":"boolean"},"sleep":{"type":"boolean"},"turbo":{"type":"boolean"},"eco":{"type":"boolean"},"eco_level_pct":{"type":"integer"},"quiet":{"type":"boolean"},"display_led":{"type":"boolean"},"scope":{"type":"string"},"confirm_risk":{"type":"boolean"}}}}"""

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

        const val DUPLICATE_GUARD_WINDOW_MS = 1_500L

        const val FIND_DEVICE_SCHEMA =
            """{"name":"find_device","description":"Find a saved IR, Smart IoT device, or room group by name, room, or category.","parameters":{"type":"object","properties":{"query":{"type":"string"},"room":{"type":"string"},"category":{"type":"string"}}}}"""

        const val GET_DEVICE_STATE_SCHEMA =
            """{"name":"get_device_state","description":"Read current confirmed state of an IoT device or honest IR unverified state.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"}}}}"""

        const val SET_DEVICE_POWER_SCHEMA =
            """{"name":"set_device_power","description":"Turn a Smart Plug, Smart Bulb, Room Group, or AC power ON or OFF.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"power_on":{"type":"boolean"},"confirm_risk":{"type":"boolean"}},"required":["power_on"]}}"""

        const val SET_AC_TEMPERATURE_SCHEMA =
            """{"name":"set_ac_temperature","description":"Set target temperature in Celsius for an IR Air Conditioner.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"temperature_c":{"type":"integer"},"power_on":{"type":"boolean"}},"required":["temperature_c"]}}"""

        const val SET_AC_MODE_SCHEMA =
            """{"name":"set_ac_mode","description":"Set operating mode (COOL, HEAT, DRY, AUTO, FAN) for an IR Air Conditioner.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"mode":{"type":"string"}},"required":["mode"]}}"""

        const val SET_AC_FAN_SPEED_SCHEMA =
            """{"name":"set_ac_fan_speed","description":"Set fan speed (AUTO, LOW, MEDIUM, HIGH) for an IR Air Conditioner.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"fan_speed":{"type":"string"}},"required":["fan_speed"]}}"""

        const val SET_AC_FAN_SCHEMA =
            """{"name":"set_ac_fan","description":"Alias for set_ac_fan_speed: set fan speed (AUTO, LOW, MEDIUM, HIGH) on an IR AC.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"fan_speed":{"type":"string"}},"required":["fan_speed"]}}"""

        const val SET_TV_VOLUME_SCHEMA =
            """{"name":"set_tv_volume","description":"Adjust TV volume up/down or mute via paired IR remote.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"direction":{"type":"string"},"mute":{"type":"boolean"},"steps":{"type":"integer"}},"required":["direction"]}}"""

        const val SET_TV_CHANNEL_SCHEMA =
            """{"name":"set_tv_channel","description":"Change TV channel by digits (e.g. '7', '12') or 'next'/'prev' via IR remote.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"channel":{"type":"string"}},"required":["channel"]}}"""

        const val SET_AC_SWING_SCHEMA =
            """{"name":"set_ac_swing","description":"Enable or disable vertical or horizontal louver swing for an IR Air Conditioner.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"vertical":{"type":"boolean"},"horizontal":{"type":"boolean"}}}}"""

        const val SEND_IR_COMMAND_SCHEMA =
            """{"name":"send_ir_command","description":"Send a named IR button signal (Power, Mute, Vol_up, Input, Menu) to a paired IR device.","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"signal_name":{"type":"string"},"confirm_toggle_power":{"type":"boolean"},"confirm_risk":{"type":"boolean"}},"required":["signal_name"]}}"""

        const val SEARCH_IR_PROFILES_SCHEMA =
            """{"name":"search_ir_profiles","description":"Search offline bundled Flipper-IRDB and native AC profiles by query or category.","parameters":{"type":"object","properties":{"query":{"type":"string"},"category":{"type":"string"}}}}"""

        const val FIND_REMOTE_PROFILES_SCHEMA =
            """{"name":"find_remote_profiles","description":"Search bundled offline IR profiles by brand, model, or category.","parameters":{"type":"object","properties":{"query":{"type":"string"},"category":{"type":"string"}}}}"""

        const val GET_ENERGY_CONSUMPTION_SCHEMA =
            """{"name":"get_energy_consumption","description":"Compute DAY, WEEK, MONTH, or YEAR kWh consumption and IDR cost for metered smart plugs.","parameters":{"type":"object","properties":{"device_id":{"type":"string"},"device_name":{"type":"string"},"period":{"type":"string"}}}}"""

        const val SET_SMART_OFF_SCHEMA =
            """{"name":"set_smart_off","description":"Propose Smart Off (Overcharge Cutoff) threshold, observation minutes, and startup grace period (requires confirmation).","parameters":{"type":"object","properties":{"target":{"type":"string"},"device_id":{"type":"string"},"device_name":{"type":"string"},"room":{"type":"string"},"enabled":{"type":"boolean"},"threshold_watts":{"type":"number"},"duration_minutes":{"type":"integer"},"grace_period_minutes":{"type":"integer"}}}}"""

        const val START_PAIRING_SCHEMA =
            """{"name":"start_pairing","description":"Provide local offline pairing guidance and open Add Device or Manual IR Lab.","parameters":{"type":"object","properties":{"category":{"type":"string"},"mode":{"type":"string"}}}}"""
    }
}
