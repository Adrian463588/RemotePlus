package com.remoteplus.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationConditionType
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergyAggregate
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.SolarEvent
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val smartJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
internal data class AutomationActionDto(
    val targetUniversalId: String,
    val targetDisplayName: String,
    val action: String,
    val intParam: Int? = null,
    val strParam: String? = null,
    val allowWhenLocked: Boolean = false,
) {
    fun toDomain(): AutomationAction? {
        val parsed = UniversalActionType.entries.firstOrNull { it.name == action } ?: return null
        return AutomationAction(
            targetUniversalId = targetUniversalId,
            targetDisplayName = targetDisplayName,
            action = parsed,
            intParam = intParam,
            strParam = strParam,
            allowWhenLocked = allowWhenLocked,
        )
    }

    companion object {
        fun fromDomain(a: AutomationAction): AutomationActionDto = AutomationActionDto(
            targetUniversalId = a.targetUniversalId,
            targetDisplayName = a.targetDisplayName,
            action = a.action.name,
            intParam = a.intParam,
            strParam = a.strParam,
            allowWhenLocked = a.allowWhenLocked,
        )
    }
}

@Serializable
internal data class AutomationConditionDto(
    val type: String,
    val deviceUniversalId: String = "",
    val expectedPowerOn: Boolean? = null,
    val thresholdValue: Double? = null,
    val timeStartMinutes: Int = 0,
    val timeEndMinutes: Int = 1439,
) {
    fun toDomain(): AutomationCondition? {
        val parsed = AutomationConditionType.entries.firstOrNull { it.name == type } ?: return null
        return AutomationCondition(
            type = parsed,
            deviceUniversalId = deviceUniversalId,
            expectedPowerOn = expectedPowerOn,
            thresholdValue = thresholdValue,
            timeStartMinutes = timeStartMinutes,
            timeEndMinutes = timeEndMinutes,
        )
    }

    companion object {
        fun fromDomain(c: AutomationCondition): AutomationConditionDto = AutomationConditionDto(
            type = c.type.name,
            deviceUniversalId = c.deviceUniversalId,
            expectedPowerOn = c.expectedPowerOn,
            thresholdValue = c.thresholdValue,
            timeStartMinutes = c.timeStartMinutes,
            timeEndMinutes = c.timeEndMinutes,
        )
    }
}

@Entity(tableName = "homes")
data class HomeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "timezone_id") val timezoneId: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
) {
    fun toDomain(): Home = Home(
        id = id,
        name = name,
        timezoneId = timezoneId,
        isDefault = isDefault,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun fromDomain(home: Home): HomeEntity = HomeEntity(
            id = home.id,
            name = home.name,
            timezoneId = home.timezoneId,
            isDefault = home.isDefault,
            createdAtEpochMs = home.createdAtEpochMs,
        )
    }
}

@Entity(tableName = "home_rooms")
data class HomeRoomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "home_id") val homeId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
) {
    fun toDomain(): HomeRoom = HomeRoom(
        id = id,
        homeId = homeId,
        name = name,
        sortOrder = sortOrder,
    )

    companion object {
        fun fromDomain(room: HomeRoom): HomeRoomEntity = HomeRoomEntity(
            id = room.id,
            homeId = room.homeId,
            name = room.name,
            sortOrder = room.sortOrder,
        )
    }
}

@Entity(tableName = "device_groups")
data class DeviceGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "home_id") val homeId: Long,
    val name: String,
    @ColumnInfo(name = "room_name") val roomName: String,
    val category: String,
    @ColumnInfo(name = "member_device_ids_json") val memberDeviceIdsJson: String,
) {
    fun toDomain(): DeviceGroup {
        val ids = runCatching {
            smartJson.decodeFromString<List<String>>(memberDeviceIdsJson)
        }.getOrDefault(emptyList())
        return DeviceGroup(
            id = id,
            homeId = homeId,
            name = name,
            roomName = roomName,
            category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.SMART_BULB,
            memberDeviceIds = ids,
        )
    }

    companion object {
        fun fromDomain(group: DeviceGroup): DeviceGroupEntity = DeviceGroupEntity(
            id = group.id,
            homeId = group.homeId,
            name = group.name,
            roomName = group.roomName,
            category = group.category.name,
            memberDeviceIdsJson = smartJson.encodeToString(group.memberDeviceIds),
        )
    }
}

@Entity(
    tableName = "iot_devices",
    indices = [Index(value = ["external_id", "transport_type"], unique = true)],
)
data class IotDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "home_id") val homeId: Long,
    @ColumnInfo(name = "external_id") val externalId: String,
    val name: String,
    val room: String,
    val brand: String,
    val model: String,
    val category: String,
    @ColumnInfo(name = "transport_type") val transportType: String,
    @ColumnInfo(name = "protocol_version") val protocolVersion: String,
    @ColumnInfo(name = "dps_profile") val dpsProfile: String,
    @ColumnInfo(name = "ip_address") val ipAddress: String,
    val port: Int,
    @ColumnInfo(name = "credential_ref") val credentialRef: String,
    @ColumnInfo(name = "capabilities_json") val capabilitiesJson: String,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "app_child_lock") val appChildLock: Boolean,
    @ColumnInfo(name = "physical_child_lock") val physicalChildLock: Boolean,
    @ColumnInfo(name = "bypass_allowed_in_scenes") val bypassAllowedInScenes: Boolean,
    @ColumnInfo(name = "cooldown_ms") val cooldownMs: Long,
    @ColumnInfo(name = "overload_threshold_watts") val overloadThresholdWatts: Double?,
    @ColumnInfo(name = "overcharge_cutoff_watts") val overchargeCutoffWatts: Double?,
    @ColumnInfo(name = "overcharge_cutoff_minutes") val overchargeCutoffMinutes: Int?,
    @ColumnInfo(name = "relay_restore_mode") val relayRestoreMode: String,
    @ColumnInfo(name = "led_mode") val ledMode: String,
    @ColumnInfo(name = "is_submeter") val isSubmeter: Boolean,
    @ColumnInfo(name = "is_high_risk_load") val isHighRiskLoad: Boolean,
    @ColumnInfo(name = "catalog_profile_key", defaultValue = "") val catalogProfileKey: String = "",
    @ColumnInfo(name = "schema_json", defaultValue = "") val schemaJson: String = "",
    @ColumnInfo(name = "protocol_family", defaultValue = "") val protocolFamily: String = "",
    @ColumnInfo(name = "gateway_required", defaultValue = "0") val gatewayRequired: Boolean = false,
    @ColumnInfo(name = "requires_high_risk_confirm", defaultValue = "0") val requiresHighRiskConfirm: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
) {
    fun toDomain(): SmartDevice {
        val caps = runCatching {
            smartJson.decodeFromString<List<String>>(capabilitiesJson).mapNotNull { name ->
                DeviceCapability.entries.firstOrNull { it.name == name }
            }.toSet()
        }.getOrDefault(emptySet())
        return SmartDevice(
            id = id,
            homeId = homeId,
            externalId = externalId,
            name = name,
            room = room,
            brand = brand,
            model = model,
            category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.SMART_PLUG,
            transportType = TransportType.entries.firstOrNull { it.name == transportType } ?: TransportType.TUYA_LAN,
            protocolVersion = protocolVersion,
            dpsProfile = TuyaDpsProfile.entries.firstOrNull { it.name == dpsProfile } ?: TuyaDpsProfile.TUYA_PLUG_METERING_V1,
            ipAddress = ipAddress,
            port = port,
            credentialRef = credentialRef,
            capabilities = caps,
            isFavorite = isFavorite,
            appChildLock = appChildLock,
            physicalChildLock = physicalChildLock,
            bypassAllowedInScenes = bypassAllowedInScenes,
            cooldownMs = cooldownMs,
            overloadThresholdWatts = overloadThresholdWatts,
            overchargeCutoffWatts = overchargeCutoffWatts,
            overchargeCutoffMinutes = overchargeCutoffMinutes,
            relayRestoreMode = RelayRestoreMode.entries.firstOrNull { it.name == relayRestoreMode } ?: RelayRestoreMode.RESTORE_LAST,
            ledMode = LedIndicatorMode.entries.firstOrNull { it.name == ledMode } ?: LedIndicatorMode.INDICATE_ON_OFF,
            isSubmeter = isSubmeter,
            isHighRiskLoad = isHighRiskLoad,
            catalogProfileKey = catalogProfileKey,
            schemaJson = schemaJson,
            protocolFamily = protocolFamily,
            gatewayRequired = gatewayRequired,
            requiresHighRiskConfirm = requiresHighRiskConfirm,
            createdAtEpochMs = createdAtEpochMs,
        )
    }

    companion object {
        fun fromDomain(d: SmartDevice): IotDeviceEntity = IotDeviceEntity(
            id = d.id,
            homeId = d.homeId,
            externalId = d.externalId,
            name = d.name,
            room = d.room,
            brand = d.brand,
            model = d.model,
            category = d.category.name,
            transportType = d.transportType.name,
            protocolVersion = d.protocolVersion,
            dpsProfile = d.dpsProfile.name,
            ipAddress = d.ipAddress,
            port = d.port,
            credentialRef = d.credentialRef,
            capabilitiesJson = smartJson.encodeToString(d.capabilities.map { it.name }.sorted()),
            isFavorite = d.isFavorite,
            appChildLock = d.appChildLock,
            physicalChildLock = d.physicalChildLock,
            bypassAllowedInScenes = d.bypassAllowedInScenes,
            cooldownMs = d.cooldownMs,
            overloadThresholdWatts = d.overloadThresholdWatts,
            overchargeCutoffWatts = d.overchargeCutoffWatts,
            overchargeCutoffMinutes = d.overchargeCutoffMinutes,
            relayRestoreMode = d.relayRestoreMode.name,
            ledMode = d.ledMode.name,
            isSubmeter = d.isSubmeter,
            isHighRiskLoad = d.isHighRiskLoad,
            catalogProfileKey = d.catalogProfileKey,
            schemaJson = d.schemaJson,
            protocolFamily = d.protocolFamily,
            gatewayRequired = d.gatewayRequired,
            requiresHighRiskConfirm = d.requiresHighRiskConfirm,
            createdAtEpochMs = d.createdAtEpochMs,
        )
    }
}

@Entity(tableName = "iot_device_states")
data class IotDeviceStateEntity(
    @PrimaryKey @ColumnInfo(name = "device_id") val deviceId: Long,
    val online: Boolean,
    @ColumnInfo(name = "power_on") val powerOn: Boolean?,
    @ColumnInfo(name = "brightness_pct") val brightnessPct: Int?,
    @ColumnInfo(name = "color_temp_kelvin") val colorTempKelvin: Int?,
    @ColumnInfo(name = "rgb_hex") val rgbHex: String?,
    @ColumnInfo(name = "active_power_w") val activePowerW: Double?,
    @ColumnInfo(name = "voltage_v") val voltageV: Double?,
    @ColumnInfo(name = "current_ma") val currentMa: Double?,
    @ColumnInfo(name = "cumulative_kwh") val cumulativeKwh: Double?,
    @ColumnInfo(name = "power_factor") val powerFactor: Double?,
    @ColumnInfo(name = "temperature_c") val temperatureC: Double?,
    @ColumnInfo(name = "humidity_pct") val humidityPct: Double?,
    @ColumnInfo(name = "motion_detected") val motionDetected: Boolean?,
    @ColumnInfo(name = "contact_open") val contactOpen: Boolean?,
    @ColumnInfo(name = "cover_position_pct") val coverPositionPct: Int? = null,
    @ColumnInfo(name = "physical_child_lock") val physicalChildLock: Boolean,
    @ColumnInfo(name = "active_countdown_sec") val activeCountdownSec: Int,
    @ColumnInfo(name = "confirmation_source") val confirmationSource: String,
    @ColumnInfo(name = "last_seen_epoch_ms") val lastSeenEpochMs: Long,
    @ColumnInfo(name = "last_error") val lastError: String?,
    @ColumnInfo(name = "fault_code", defaultValue = "0") val faultCode: Int = 0,
    @ColumnInfo(name = "dynamic_dp_values_json", defaultValue = "{}") val dynamicDpValuesJson: String = "{}",
) {
    fun toDomain(): SmartDeviceState = SmartDeviceState(
        deviceId = deviceId,
        online = online,
        powerOn = powerOn,
        brightnessPct = brightnessPct,
        colorTempKelvin = colorTempKelvin,
        rgbHex = rgbHex,
        activePowerW = activePowerW,
        voltageV = voltageV,
        currentMa = currentMa,
        cumulativeKwh = cumulativeKwh,
        powerFactor = powerFactor,
        temperatureC = temperatureC,
        humidityPct = humidityPct,
        motionDetected = motionDetected,
        contactOpen = contactOpen,
        coverPositionPct = coverPositionPct,
        physicalChildLock = physicalChildLock,
        activeCountdownSec = activeCountdownSec,
        confirmationSource = StateConfirmationSource.entries.firstOrNull { it.name == confirmationSource }
            ?: StateConfirmationSource.OFFLINE,
        lastSeenEpochMs = lastSeenEpochMs,
        lastError = lastError,
        faultCode = faultCode,
        dynamicDpValuesJson = dynamicDpValuesJson,
    )

    companion object {
        fun fromDomain(s: SmartDeviceState): IotDeviceStateEntity = IotDeviceStateEntity(
            deviceId = s.deviceId,
            online = s.online,
            powerOn = s.powerOn,
            brightnessPct = s.brightnessPct,
            colorTempKelvin = s.colorTempKelvin,
            rgbHex = s.rgbHex,
            activePowerW = s.activePowerW,
            voltageV = s.voltageV,
            currentMa = s.currentMa,
            cumulativeKwh = s.cumulativeKwh,
            powerFactor = s.powerFactor,
            temperatureC = s.temperatureC,
            humidityPct = s.humidityPct,
            motionDetected = s.motionDetected,
            contactOpen = s.contactOpen,
            coverPositionPct = s.coverPositionPct,
            physicalChildLock = s.physicalChildLock,
            activeCountdownSec = s.activeCountdownSec,
            confirmationSource = s.confirmationSource.name,
            lastSeenEpochMs = s.lastSeenEpochMs,
            lastError = s.lastError,
            faultCode = s.faultCode,
            dynamicDpValuesJson = s.dynamicDpValuesJson,
        )
    }
}

@Entity(
    tableName = "energy_samples",
    indices = [
        Index(value = ["source_key"], unique = true),
        Index(value = ["device_id", "timestamp_epoch_ms"]),
    ],
)
data class EnergySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "device_id") val deviceId: Long,
    @ColumnInfo(name = "source_key") val sourceKey: String,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    @ColumnInfo(name = "power_w") val powerW: Double?,
    @ColumnInfo(name = "voltage_v") val voltageV: Double?,
    @ColumnInfo(name = "current_ma") val currentMa: Double?,
    @ColumnInfo(name = "cumulative_kwh") val cumulativeKwh: Double?,
    @ColumnInfo(name = "is_measured_cumulative") val isMeasuredCumulative: Boolean,
) {
    fun toDomain(): EnergySample = EnergySample(
        id = id,
        deviceId = deviceId,
        sourceKey = sourceKey,
        timestampEpochMs = timestampEpochMs,
        powerW = powerW,
        voltageV = voltageV,
        currentMa = currentMa,
        cumulativeKwh = cumulativeKwh,
        isMeasuredCumulative = isMeasuredCumulative,
    )

    companion object {
        fun fromDomain(e: EnergySample): EnergySampleEntity = EnergySampleEntity(
            id = e.id,
            deviceId = e.deviceId,
            sourceKey = e.sourceKey,
            timestampEpochMs = e.timestampEpochMs,
            powerW = e.powerW,
            voltageV = e.voltageV,
            currentMa = e.currentMa,
            cumulativeKwh = e.cumulativeKwh,
            isMeasuredCumulative = e.isMeasuredCumulative,
        )
    }
}

@Entity(
    tableName = "energy_aggregates",
    indices = [
        Index(value = ["device_id", "period_type", "period_key", "timezone_id"], unique = true),
    ],
)
data class EnergyAggregateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "device_id") val deviceId: Long,
    @ColumnInfo(name = "period_type") val periodType: String,
    @ColumnInfo(name = "period_key") val periodKey: String,
    @ColumnInfo(name = "timezone_id") val timezoneId: String,
    @ColumnInfo(name = "total_kwh") val totalKwh: Double,
    @ColumnInfo(name = "peak_watts") val peakWatts: Double,
    @ColumnInfo(name = "active_seconds") val activeSeconds: Long,
    @ColumnInfo(name = "is_estimated") val isEstimated: Boolean,
    @ColumnInfo(name = "incomplete_coverage") val incompleteCoverage: Boolean,
    @ColumnInfo(name = "sample_count") val sampleCount: Int,
) {
    fun toDomain(): EnergyAggregate = EnergyAggregate(
        deviceId = deviceId,
        periodType = EnergyPeriod.entries.firstOrNull { it.name == periodType } ?: EnergyPeriod.DAY,
        periodKey = periodKey,
        timezoneId = timezoneId,
        totalKwh = totalKwh,
        peakWatts = peakWatts,
        activeSeconds = activeSeconds,
        isEstimated = isEstimated,
        incompleteCoverage = incompleteCoverage,
        sampleCount = sampleCount,
    )

    companion object {
        fun fromDomain(a: EnergyAggregate): EnergyAggregateEntity = EnergyAggregateEntity(
            deviceId = a.deviceId,
            periodType = a.periodType.name,
            periodKey = a.periodKey,
            timezoneId = a.timezoneId,
            totalKwh = a.totalKwh,
            peakWatts = a.peakWatts,
            activeSeconds = a.activeSeconds,
            isEstimated = a.isEstimated,
            incompleteCoverage = a.incompleteCoverage,
            sampleCount = a.sampleCount,
        )
    }
}

@Entity(tableName = "automation_rules")
data class AutomationRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "home_id") val homeId: Long,
    val name: String,
    @ColumnInfo(name = "rule_type") val ruleType: String,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
    @ColumnInfo(name = "days_of_week_mask") val daysOfWeekMask: Int,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int,
    @ColumnInfo(name = "threshold_watts") val thresholdWatts: Double?,
    @ColumnInfo(name = "below_watts_duration_minutes") val belowWattsDurationMinutes: Int,
    @ColumnInfo(name = "timezone_id") val timezoneId: String,
    @ColumnInfo(name = "missed_run_policy") val missedRunPolicy: String,
    @ColumnInfo(name = "execution_owner") val executionOwner: String,
    @ColumnInfo(name = "cooldown_seconds") val cooldownSeconds: Int,
    @ColumnInfo(name = "actions_json") val actionsJson: String,
    @ColumnInfo(name = "last_run_epoch_ms") val lastRunEpochMs: Long,
    @ColumnInfo(name = "last_outcome") val lastOutcome: String,
    @ColumnInfo(name = "end_hour", defaultValue = "23") val endHour: Int = 23,
    @ColumnInfo(name = "end_minute", defaultValue = "0") val endMinute: Int = 0,
    @ColumnInfo(name = "solar_event") val solarEvent: String? = null,
    @ColumnInfo(name = "solar_offset_minutes", defaultValue = "0") val solarOffsetMinutes: Int = 0,
    @ColumnInfo(name = "circulate_on_minutes", defaultValue = "15") val circulateOnMinutes: Int = 15,
    @ColumnInfo(name = "circulate_off_minutes", defaultValue = "15") val circulateOffMinutes: Int = 15,
    @ColumnInfo(name = "inching_seconds", defaultValue = "60") val inchingSeconds: Int = 60,
    @ColumnInfo(name = "condition_logic", defaultValue = "ALL_AND") val conditionLogic: String = ConditionLogic.ALL_AND.name,
    @ColumnInfo(name = "conditions_json", defaultValue = "[]") val conditionsJson: String = "[]",
    @ColumnInfo(name = "trigger_device_id") val triggerDeviceId: String? = null,
    @ColumnInfo(name = "trigger_metric") val triggerMetric: String? = null,
    @ColumnInfo(name = "trigger_threshold") val triggerThreshold: Double? = null,
) {
    fun toDomain(): AutomationRule {
        val actions = runCatching {
            smartJson.decodeFromString<List<AutomationActionDto>>(actionsJson).mapNotNull { it.toDomain() }
        }.getOrDefault(emptyList())
        val conditions = runCatching {
            smartJson.decodeFromString<List<AutomationConditionDto>>(conditionsJson).mapNotNull { it.toDomain() }
        }.getOrDefault(emptyList())
        return AutomationRule(
            id = id,
            homeId = homeId,
            name = name,
            ruleType = AutomationRuleType.entries.firstOrNull { it.name == ruleType } ?: AutomationRuleType.SCHEDULE,
            enabled = enabled,
            hour = hour,
            minute = minute,
            daysOfWeekMask = daysOfWeekMask,
            durationMinutes = durationMinutes,
            thresholdWatts = thresholdWatts,
            belowWattsDurationMinutes = belowWattsDurationMinutes,
            timezoneId = timezoneId,
            missedRunPolicy = MissedRunPolicy.entries.firstOrNull { it.name == missedRunPolicy } ?: MissedRunPolicy.SKIP_STALE_ON,
            executionOwner = ExecutionOwner.entries.firstOrNull { it.name == executionOwner } ?: ExecutionOwner.ANDROID_ALARM,
            cooldownSeconds = cooldownSeconds,
            actions = actions,
            lastRunEpochMs = lastRunEpochMs,
            lastOutcome = lastOutcome,
            endHour = endHour,
            endMinute = endMinute,
            solarEvent = SolarEvent.entries.firstOrNull { it.name == solarEvent },
            solarOffsetMinutes = solarOffsetMinutes,
            circulateOnMinutes = circulateOnMinutes,
            circulateOffMinutes = circulateOffMinutes,
            inchingSeconds = inchingSeconds,
            conditionLogic = ConditionLogic.entries.firstOrNull { it.name == conditionLogic } ?: ConditionLogic.ALL_AND,
            conditions = conditions,
            triggerDeviceId = triggerDeviceId,
            triggerMetric = triggerMetric,
            triggerThreshold = triggerThreshold,
        )
    }

    companion object {
        fun fromDomain(r: AutomationRule): AutomationRuleEntity = AutomationRuleEntity(
            id = r.id,
            homeId = r.homeId,
            name = r.name,
            ruleType = r.ruleType.name,
            enabled = r.enabled,
            hour = r.hour,
            minute = r.minute,
            daysOfWeekMask = r.daysOfWeekMask,
            durationMinutes = r.durationMinutes,
            thresholdWatts = r.thresholdWatts,
            belowWattsDurationMinutes = r.belowWattsDurationMinutes,
            timezoneId = r.timezoneId,
            missedRunPolicy = r.missedRunPolicy.name,
            executionOwner = r.executionOwner.name,
            cooldownSeconds = r.cooldownSeconds,
            actionsJson = smartJson.encodeToString(r.actions.map(AutomationActionDto::fromDomain)),
            lastRunEpochMs = r.lastRunEpochMs,
            lastOutcome = r.lastOutcome,
            endHour = r.endHour,
            endMinute = r.endMinute,
            solarEvent = r.solarEvent?.name,
            solarOffsetMinutes = r.solarOffsetMinutes,
            circulateOnMinutes = r.circulateOnMinutes,
            circulateOffMinutes = r.circulateOffMinutes,
            inchingSeconds = r.inchingSeconds,
            conditionLogic = r.conditionLogic.name,
            conditionsJson = smartJson.encodeToString(r.conditions.map(AutomationConditionDto::fromDomain)),
            triggerDeviceId = r.triggerDeviceId,
            triggerMetric = r.triggerMetric,
            triggerThreshold = r.triggerThreshold,
        )
    }
}

@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "home_id") val homeId: Long,
    val name: String,
    @ColumnInfo(name = "icon_tag") val iconTag: String,
    @ColumnInfo(name = "actions_json") val actionsJson: String,
    @ColumnInfo(name = "last_triggered_epoch_ms") val lastTriggeredEpochMs: Long,
) {
    fun toDomain(): Scene {
        val actions = runCatching {
            smartJson.decodeFromString<List<AutomationActionDto>>(actionsJson).mapNotNull { it.toDomain() }
        }.getOrDefault(emptyList())
        return Scene(
            id = id,
            homeId = homeId,
            name = name,
            iconTag = iconTag,
            actions = actions,
            lastTriggeredEpochMs = lastTriggeredEpochMs,
        )
    }

    companion object {
        fun fromDomain(s: Scene): SceneEntity = SceneEntity(
            id = s.id,
            homeId = s.homeId,
            name = s.name,
            iconTag = s.iconTag,
            actionsJson = smartJson.encodeToString(s.actions.map(AutomationActionDto::fromDomain)),
            lastTriggeredEpochMs = s.lastTriggeredEpochMs,
        )
    }
}

@Entity(
    tableName = "execution_logs",
    indices = [
        Index(value = ["execution_id"], unique = true),
        Index(value = ["timestamp_epoch_ms"]),
    ],
)
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "execution_id") val executionId: String,
    val source: String,
    @ColumnInfo(name = "target_summary") val targetSummary: String,
    @ColumnInfo(name = "action_summary") val actionSummary: String,
    val status: String,
    val detail: String,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
) {
    fun toDomain(): ExecutionLog = ExecutionLog(
        id = id,
        executionId = executionId,
        source = source,
        targetSummary = targetSummary,
        actionSummary = actionSummary,
        status = status,
        detail = detail,
        timestampEpochMs = timestampEpochMs,
    )

    companion object {
        fun fromDomain(log: ExecutionLog): ExecutionLogEntity = ExecutionLogEntity(
            id = log.id,
            executionId = log.executionId,
            source = log.source,
            targetSummary = log.targetSummary,
            actionSummary = log.actionSummary,
            status = log.status,
            detail = log.detail,
            timestampEpochMs = log.timestampEpochMs,
        )
    }
}

@Dao
interface HomeDao {
    @Query("SELECT * FROM homes ORDER BY is_default DESC, id ASC")
    fun observeAll(): Flow<List<HomeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HomeEntity): Long

    @Query("DELETE FROM homes WHERE id = :id AND is_default = 0")
    suspend fun deleteNonDefault(id: Long): Int
}

@Dao
interface HomeRoomDao {
    @Query("SELECT * FROM home_rooms WHERE home_id = :homeId ORDER BY sort_order ASC, name ASC")
    fun observeForHome(homeId: Long): Flow<List<HomeRoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HomeRoomEntity): Long

    @Query("DELETE FROM home_rooms WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface DeviceGroupDao {
    @Query("SELECT * FROM device_groups WHERE home_id = :homeId ORDER BY name ASC")
    fun observeForHome(homeId: Long): Flow<List<DeviceGroupEntity>>

    @Query("SELECT * FROM device_groups WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): DeviceGroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DeviceGroupEntity): Long

    @Query("DELETE FROM device_groups WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface IotDeviceDao {
    @Query("SELECT * FROM iot_devices ORDER BY is_favorite DESC, room ASC, name ASC")
    fun observeAll(): Flow<List<IotDeviceEntity>>

    @Query("SELECT * FROM iot_devices WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<IotDeviceEntity?>

    @Query("SELECT * FROM iot_devices WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): IotDeviceEntity?

    @Query("SELECT * FROM iot_devices WHERE external_id = :externalId AND transport_type = :transportType LIMIT 1")
    suspend fun findByIdentity(externalId: String, transportType: String): IotDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: IotDeviceEntity): Long

    @androidx.room.Update
    suspend fun update(entity: IotDeviceEntity)

    @androidx.room.Transaction
    suspend fun saveIdempotent(entity: IotDeviceEntity): Long {
        if (entity.id > 0L) {
            update(entity)
            return entity.id
        }
        val inserted = insertIgnore(entity)
        if (inserted > 0L) return inserted
        val existing = findByIdentity(entity.externalId, entity.transportType) ?: return -1L
        update(entity.copy(id = existing.id))
        return existing.id
    }

    @Query("DELETE FROM iot_devices WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface IotDeviceStateDao {
    @Query("SELECT * FROM iot_device_states")
    fun observeAll(): Flow<List<IotDeviceStateEntity>>

    @Query("SELECT * FROM iot_device_states WHERE device_id = :deviceId LIMIT 1")
    fun observeByDevice(deviceId: Long): Flow<IotDeviceStateEntity?>

    @Query("SELECT * FROM iot_device_states WHERE device_id = :deviceId LIMIT 1")
    suspend fun findByDevice(deviceId: Long): IotDeviceStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IotDeviceStateEntity)
}

@Dao
interface EnergySampleDao {
    @Query("SELECT * FROM energy_samples WHERE device_id = :deviceId AND timestamp_epoch_ms >= :fromMs AND timestamp_epoch_ms <= :toMs ORDER BY timestamp_epoch_ms ASC")
    fun observeRange(deviceId: Long, fromMs: Long, toMs: Long): Flow<List<EnergySampleEntity>>

    @Query("SELECT * FROM energy_samples WHERE device_id = :deviceId ORDER BY timestamp_epoch_ms ASC")
    suspend fun listForDevice(deviceId: Long): List<EnergySampleEntity>

    @Query("SELECT * FROM energy_samples WHERE timestamp_epoch_ms >= :fromMs ORDER BY timestamp_epoch_ms ASC")
    suspend fun listSince(fromMs: Long): List<EnergySampleEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: EnergySampleEntity): Long

    @Query("DELETE FROM energy_samples WHERE device_id = :deviceId")
    suspend fun clearForDevice(deviceId: Long)

    @Query("SELECT COUNT(*) FROM energy_samples WHERE device_id = :deviceId")
    suspend fun countForDevice(deviceId: Long): Int
}

@Dao
interface EnergyAggregateDao {
    @Query("SELECT * FROM energy_aggregates WHERE device_id = :deviceId AND period_type = :periodType ORDER BY period_key ASC")
    fun observeForDevice(deviceId: Long, periodType: String): Flow<List<EnergyAggregateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<EnergyAggregateEntity>)

    @Query("DELETE FROM energy_aggregates WHERE device_id = :deviceId")
    suspend fun clearForDevice(deviceId: Long)
}

@Dao
interface AutomationRuleDao {
    @Query("SELECT * FROM automation_rules ORDER BY enabled DESC, hour ASC, minute ASC, name ASC")
    fun observeAll(): Flow<List<AutomationRuleEntity>>

    @Query("SELECT * FROM automation_rules ORDER BY hour ASC, minute ASC")
    suspend fun listAll(): List<AutomationRuleEntity>

    @Query("SELECT * FROM automation_rules WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): AutomationRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AutomationRuleEntity): Long

    @Query("DELETE FROM automation_rules WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface SceneDao {
    @Query("SELECT * FROM scenes ORDER BY id ASC")
    fun observeAll(): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): SceneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SceneEntity): Long

    @Query("DELETE FROM scenes WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface ExecutionLogDao {
    @Query("SELECT * FROM execution_logs ORDER BY timestamp_epoch_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ExecutionLogEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM execution_logs WHERE execution_id = :executionId)")
    suspend fun existsExecution(executionId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ExecutionLogEntity): Long

    @Query("DELETE FROM execution_logs")
    suspend fun clearAll()
}
