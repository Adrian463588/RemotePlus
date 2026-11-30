package com.remoteplus.core.database

import com.remoteplus.core.model.AiChatSession
import com.remoteplus.core.model.AiStoredMessage
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationConditionType
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergyAggregate
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SolarEvent
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SafJsonEnvelope(
    val schemaVersion: Int = SafWorkspaceCodec.CURRENT_SCHEMA_VERSION,
    val kind: String,
    val exportedAtEpochMs: Long,
    val sha256Hex: String,
    val payloadJson: String,
)

sealed interface SafDecodeResult<out T> {
    data class Valid<T>(val payload: T, val exportedAtEpochMs: Long) : SafDecodeResult<T>
    data class Corrupted(val reason: String) : SafDecodeResult<Nothing>
}

@Serializable
data class SafInfraredDeviceDto(
    val pairingId: String,
    val profileId: String,
    val brand: String,
    val model: String,
    val name: String,
    val room: String,
    val createdAtEpochMs: Long,
    val category: String,
    val isFavorite: Boolean = false,
    val protocolLabel: String = "NEC",
) {
    fun toDomain(): PairedDevice = PairedDevice(
        id = 0L,
        pairingId = pairingId,
        profileId = profileId,
        brand = brand,
        model = model,
        name = name,
        room = room,
        createdAtEpochMs = createdAtEpochMs,
        category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.TV,
        isFavorite = isFavorite,
        protocolLabel = protocolLabel,
    )

    companion object {
        fun fromDomain(d: PairedDevice): SafInfraredDeviceDto = SafInfraredDeviceDto(
            pairingId = d.pairingId,
            profileId = d.profileId,
            brand = d.brand,
            model = d.model,
            name = d.name,
            room = d.room,
            createdAtEpochMs = d.createdAtEpochMs,
            category = d.category.name,
            isFavorite = d.isFavorite,
            protocolLabel = d.protocolLabel,
        )
    }
}

/** Smart device metadata for SAF export. Strictly excludes Keystore secrets and tokens. */
@Serializable
data class SafSmartDeviceDto(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val externalId: String,
    val name: String,
    val room: String,
    val brand: String,
    val model: String,
    val category: String,
    val transportType: String,
    val protocolVersion: String,
    val dpsProfile: String,
    val ipAddress: String = "",
    val port: Int = 6668,
    val credentialRef: String = "",
    val capabilities: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val appChildLock: Boolean = false,
    val physicalChildLock: Boolean = false,
    val bypassAllowedInScenes: Boolean = false,
    val cooldownMs: Long = 500L,
    val overloadThresholdWatts: Double? = null,
    val overchargeCutoffWatts: Double? = 3.0,
    val overchargeCutoffMinutes: Int? = 40,
    val relayRestoreMode: String = RelayRestoreMode.RESTORE_LAST.name,
    val ledMode: String = LedIndicatorMode.INDICATE_ON_OFF.name,
    val isSubmeter: Boolean = false,
    val isHighRiskLoad: Boolean = false,
    val catalogProfileKey: String = "",
    val schemaJson: String = "",
    val protocolFamily: String = "",
    val gatewayRequired: Boolean = false,
    val requiresHighRiskConfirm: Boolean = false,
    val createdAtEpochMs: Long = 0L,
) {
    fun toDomain(): SmartDevice = SmartDevice(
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
        capabilities = capabilities.mapNotNull { c -> DeviceCapability.entries.firstOrNull { it.name == c } }.toSet(),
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

    companion object {
        fun fromDomain(d: SmartDevice): SafSmartDeviceDto = SafSmartDeviceDto(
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
            capabilities = d.capabilities.map { it.name },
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

@Serializable
data class SafCustomSignalDto(
    val name: String,
    val protocol: String,
    val carrierHz: Int,
    val addressHex: String,
    val commandHex: String,
    val timingsUs: List<Int>,
)

@Serializable
data class SafCustomProfileDto(
    val profileId: String,
    val name: String,
    val room: String,
    val category: String,
    val signals: List<SafCustomSignalDto>,
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long = 0L,
) {
    fun toDomain(): CustomProfile = CustomProfile(
        profileId = profileId,
        name = name,
        room = room,
        category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.CUSTOM,
        signals = signals.map { s ->
            CustomRemoteSignal(
                name = s.name,
                protocol = ManualProtocol.entries.firstOrNull { it.name == s.protocol } ?: ManualProtocol.RAW,
                carrierHz = s.carrierHz,
                addressHex = s.addressHex,
                commandHex = s.commandHex,
                timingsUs = s.timingsUs,
            )
        },
        isFavorite = isFavorite,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun fromDomain(p: CustomProfile): SafCustomProfileDto = SafCustomProfileDto(
            profileId = p.profileId,
            name = p.name,
            room = p.room,
            category = p.category.name,
            signals = p.signals.map {
                SafCustomSignalDto(
                    name = it.name,
                    protocol = it.protocol.name,
                    carrierHz = it.carrierHz,
                    addressHex = it.addressHex,
                    commandHex = it.commandHex,
                    timingsUs = it.timingsUs,
                )
            },
            isFavorite = p.isFavorite,
            createdAtEpochMs = p.createdAtEpochMs,
        )
    }
}

@Serializable
data class SafHomeDto(
    val id: Long = 0L,
    val name: String,
    val timezoneId: String = "Asia/Jakarta",
    val isDefault: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

@Serializable
data class SafHomeRoomDto(
    val id: Long = 0L,
    val homeId: Long,
    val name: String,
    val sortOrder: Int = 0,
)

@Serializable
data class SafDeviceGroupDto(
    val id: Long = 0L,
    val homeId: Long,
    val name: String,
    val roomName: String,
    val category: String = DeviceCategory.SMART_BULB.name,
    val memberDeviceIds: List<String> = emptyList(),
)

@Serializable
data class SafActionDto(
    val targetUniversalId: String,
    val targetDisplayName: String,
    val action: String,
    val intParam: Int? = null,
    val strParam: String? = null,
    val allowWhenLocked: Boolean = false,
)

@Serializable
data class SafConditionDto(
    val type: String,
    val deviceUniversalId: String = "",
    val expectedPowerOn: Boolean? = null,
    val thresholdValue: Double? = null,
    val timeStartMinutes: Int = 0,
    val timeEndMinutes: Int = 1439,
)

@Serializable
data class SafAutomationRuleDto(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val name: String,
    val ruleType: String,
    val enabled: Boolean = true,
    val hour: Int = 18,
    val minute: Int = 0,
    val daysOfWeekMask: Int = 127,
    val durationMinutes: Int = 0,
    val thresholdWatts: Double? = null,
    val belowWattsDurationMinutes: Int = 40,
    val timezoneId: String = "Asia/Jakarta",
    val missedRunPolicy: String = MissedRunPolicy.SKIP_STALE_ON.name,
    val executionOwner: String = ExecutionOwner.ANDROID_ALARM.name,
    val cooldownSeconds: Int = 60,
    val actions: List<SafActionDto> = emptyList(),
    val endHour: Int = 23,
    val endMinute: Int = 0,
    val solarEvent: String? = null,
    val solarOffsetMinutes: Int = 0,
    val circulateOnMinutes: Int = 15,
    val circulateOffMinutes: Int = 15,
    val inchingSeconds: Int = 60,
    val conditionLogic: String = ConditionLogic.ALL_AND.name,
    val conditions: List<SafConditionDto> = emptyList(),
    val triggerDeviceId: String? = null,
    val triggerMetric: String? = null,
    val triggerThreshold: Double? = null,
) {
    fun toDomain(): AutomationRule = AutomationRule(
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
        actions = actions.mapNotNull { a ->
            val act = UniversalActionType.entries.firstOrNull { it.name == a.action } ?: return@mapNotNull null
            AutomationAction(a.targetUniversalId, a.targetDisplayName, act, a.intParam, a.strParam, a.allowWhenLocked)
        },
        endHour = endHour,
        endMinute = endMinute,
        solarEvent = SolarEvent.entries.firstOrNull { it.name == solarEvent },
        solarOffsetMinutes = solarOffsetMinutes,
        circulateOnMinutes = circulateOnMinutes,
        circulateOffMinutes = circulateOffMinutes,
        inchingSeconds = inchingSeconds,
        conditionLogic = ConditionLogic.entries.firstOrNull { it.name == conditionLogic } ?: ConditionLogic.ALL_AND,
        conditions = conditions.mapNotNull { c ->
            val t = AutomationConditionType.entries.firstOrNull { it.name == c.type } ?: return@mapNotNull null
            AutomationCondition(t, c.deviceUniversalId, c.expectedPowerOn, c.thresholdValue, c.timeStartMinutes, c.timeEndMinutes)
        },
        triggerDeviceId = triggerDeviceId,
        triggerMetric = triggerMetric,
        triggerThreshold = triggerThreshold,
    )

    companion object {
        fun fromDomain(r: AutomationRule): SafAutomationRuleDto = SafAutomationRuleDto(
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
            actions = r.actions.map {
                SafActionDto(it.targetUniversalId, it.targetDisplayName, it.action.name, it.intParam, it.strParam, it.allowWhenLocked)
            },
            endHour = r.endHour,
            endMinute = r.endMinute,
            solarEvent = r.solarEvent?.name,
            solarOffsetMinutes = r.solarOffsetMinutes,
            circulateOnMinutes = r.circulateOnMinutes,
            circulateOffMinutes = r.circulateOffMinutes,
            inchingSeconds = r.inchingSeconds,
            conditionLogic = r.conditionLogic.name,
            conditions = r.conditions.map {
                SafConditionDto(it.type.name, it.deviceUniversalId, it.expectedPowerOn, it.thresholdValue, it.timeStartMinutes, it.timeEndMinutes)
            },
            triggerDeviceId = r.triggerDeviceId,
            triggerMetric = r.triggerMetric,
            triggerThreshold = r.triggerThreshold,
        )
    }
}

@Serializable
data class SafSceneDto(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val name: String,
    val iconTag: String = "scene",
    val actions: List<SafActionDto> = emptyList(),
    val lastTriggeredEpochMs: Long = 0L,
) {
    fun toDomain(): Scene = Scene(
        id = id,
        homeId = homeId,
        name = name,
        iconTag = iconTag,
        actions = actions.mapNotNull { a ->
            val act = UniversalActionType.entries.firstOrNull { it.name == a.action } ?: return@mapNotNull null
            AutomationAction(a.targetUniversalId, a.targetDisplayName, act, a.intParam, a.strParam, a.allowWhenLocked)
        },
        lastTriggeredEpochMs = lastTriggeredEpochMs,
    )

    companion object {
        fun fromDomain(s: Scene): SafSceneDto = SafSceneDto(
            id = s.id,
            homeId = s.homeId,
            name = s.name,
            iconTag = s.iconTag,
            actions = s.actions.map {
                SafActionDto(it.targetUniversalId, it.targetDisplayName, it.action.name, it.intParam, it.strParam, it.allowWhenLocked)
            },
            lastTriggeredEpochMs = s.lastTriggeredEpochMs,
        )
    }
}

@Serializable
data class SafEnergyAggregateDto(
    val deviceId: Long,
    val periodType: String,
    val periodKey: String,
    val timezoneId: String,
    val totalKwh: Double,
    val peakWatts: Double,
    val activeSeconds: Long,
    val isEstimated: Boolean,
    val incompleteCoverage: Boolean,
    val sampleCount: Int,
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
        fun fromDomain(a: EnergyAggregate): SafEnergyAggregateDto = SafEnergyAggregateDto(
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

@Serializable
data class SafAiSessionDto(
    val id: Long = 0L,
    val title: String = "Assistant Session",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class SafAiMessageDto(
    val id: Long = 0L,
    val sessionId: Long,
    val fromUser: Boolean,
    val text: String,
    val toolResultsJson: String = "[]",
    val originPrompt: String = "",
    val timestampEpochMs: Long = 0L,
)

@Serializable
data class SafNonSecretPreferences(
    val language: String = AppLanguage.ENGLISH.tag,
    val theme: String = AppThemePreference.SYSTEM.name,
    val tariffIdrPerKwh: Double = 1444.70,
    val showEnergyCard: Boolean = true,
    val showIndoorEnvCard: Boolean = true,
    val showQuickScenesCard: Boolean = true,
    val solarLatitude: Double = -6.2088,
    val solarLongitude: Double = 106.8456,
)

@Serializable
data class SafWorkspacePayload(
    val infraredDevices: List<SafInfraredDeviceDto> = emptyList(),
    val smartDevices: List<SafSmartDeviceDto> = emptyList(),
    val homes: List<SafHomeDto> = emptyList(),
    val rooms: List<SafHomeRoomDto> = emptyList(),
    val groups: List<SafDeviceGroupDto> = emptyList(),
    val customProfiles: List<SafCustomProfileDto> = emptyList(),
    val automationRules: List<SafAutomationRuleDto> = emptyList(),
    val scenes: List<SafSceneDto> = emptyList(),
    val energyAggregates: List<SafEnergyAggregateDto> = emptyList(),
    val aiSessions: List<SafAiSessionDto> = emptyList(),
    val aiMessages: List<SafAiMessageDto> = emptyList(),
    val preferences: SafNonSecretPreferences = SafNonSecretPreferences(),
) {
    fun toDomainSnapshot(): SafWorkspaceSnapshot = SafWorkspaceSnapshot(
        infraredDevices = infraredDevices.map { it.toDomain() },
        smartDevices = smartDevices.map { it.toDomain() },
        homes = homes.map { Home(it.id, it.name, it.timezoneId, it.isDefault, it.createdAtEpochMs) },
        rooms = rooms.map { HomeRoom(it.id, it.homeId, it.name, it.sortOrder) },
        groups = groups.map {
            DeviceGroup(
                id = it.id,
                homeId = it.homeId,
                name = it.name,
                roomName = it.roomName,
                category = DeviceCategory.entries.firstOrNull { c -> c.name == it.category } ?: DeviceCategory.SMART_BULB,
                memberDeviceIds = it.memberDeviceIds,
            )
        },
        customProfiles = customProfiles.map { it.toDomain() },
        automationRules = automationRules.map { it.toDomain() },
        scenes = scenes.map { it.toDomain() },
        energyAggregates = energyAggregates.map { it.toDomain() },
        aiSessions = aiSessions.map { AiChatSession(it.id, it.title, it.createdAtEpochMs, it.updatedAtEpochMs) },
        aiMessages = aiMessages.map { AiStoredMessage(it.id, it.sessionId, it.fromUser, it.text, it.toolResultsJson, it.originPrompt, it.timestampEpochMs) },
        preferences = preferences,
    )

    companion object {
        fun fromDomain(s: SafWorkspaceSnapshot): SafWorkspacePayload = SafWorkspacePayload(
            infraredDevices = s.infraredDevices.map(SafInfraredDeviceDto::fromDomain),
            smartDevices = s.smartDevices.map(SafSmartDeviceDto::fromDomain),
            homes = s.homes.map { SafHomeDto(it.id, it.name, it.timezoneId, it.isDefault, it.createdAtEpochMs) },
            rooms = s.rooms.map { SafHomeRoomDto(it.id, it.homeId, it.name, it.sortOrder) },
            groups = s.groups.map { SafDeviceGroupDto(it.id, it.homeId, it.name, it.roomName, it.category.name, it.memberDeviceIds) },
            customProfiles = s.customProfiles.map(SafCustomProfileDto::fromDomain),
            automationRules = s.automationRules.map(SafAutomationRuleDto::fromDomain),
            scenes = s.scenes.map(SafSceneDto::fromDomain),
            energyAggregates = s.energyAggregates.map(SafEnergyAggregateDto::fromDomain),
            aiSessions = s.aiSessions.map { SafAiSessionDto(it.id, it.title, it.createdAtEpochMs, it.updatedAtEpochMs) },
            aiMessages = s.aiMessages.map { SafAiMessageDto(it.id, it.sessionId, it.fromUser, it.text, it.toolResultsJson, it.originPrompt, it.timestampEpochMs) },
            preferences = s.preferences,
        )
    }
}

data class SafWorkspaceSnapshot(
    val infraredDevices: List<PairedDevice> = emptyList(),
    val smartDevices: List<SmartDevice> = emptyList(),
    val homes: List<Home> = emptyList(),
    val rooms: List<HomeRoom> = emptyList(),
    val groups: List<DeviceGroup> = emptyList(),
    val customProfiles: List<CustomProfile> = emptyList(),
    val automationRules: List<AutomationRule> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    val energyAggregates: List<EnergyAggregate> = emptyList(),
    val aiSessions: List<AiChatSession> = emptyList(),
    val aiMessages: List<AiStoredMessage> = emptyList(),
    val preferences: SafNonSecretPreferences = SafNonSecretPreferences(),
)

object SafWorkspaceCodec {
    const val CURRENT_SCHEMA_VERSION = 1

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeEnvelope(
        snapshot: SafWorkspaceSnapshot,
        kind: String = "snapshot-latest",
        exportedAtEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val payloadJson = json.encodeToString(SafWorkspacePayload.fromDomain(snapshot))
        return encodeRawPayload(payloadJson, kind, exportedAtEpochMs)
    }

    inline fun <reified T> encodeSection(
        section: T,
        kind: String,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val payloadJson = json.encodeToString(section)
        return encodeRawPayload(payloadJson, kind, exportedAtEpochMs)
    }

    fun encodeRawPayload(
        payloadJson: String,
        kind: String,
        exportedAtEpochMs: Long,
    ): String {
        val envelope = SafJsonEnvelope(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            kind = kind,
            exportedAtEpochMs = exportedAtEpochMs,
            sha256Hex = sha256Hex(payloadJson.toByteArray(Charsets.UTF_8)),
            payloadJson = payloadJson,
        )
        return json.encodeToString(envelope)
    }

    inline fun <reified T> decodeEnvelope(rawJson: String): SafDecodeResult<T> {
        val envelope = runCatching { json.decodeFromString<SafJsonEnvelope>(rawJson) }
            .getOrElse { return SafDecodeResult.Corrupted("Invalid SAF JSON envelope: ${it.message}") }
        if (envelope.schemaVersion <= 0 || envelope.schemaVersion > CURRENT_SCHEMA_VERSION) {
            return SafDecodeResult.Corrupted("Unsupported SAF schema version: ${envelope.schemaVersion}")
        }
        val expectedSha = sha256Hex(envelope.payloadJson.toByteArray(Charsets.UTF_8))
        if (!expectedSha.equals(envelope.sha256Hex, ignoreCase = true)) {
            return SafDecodeResult.Corrupted("Checksum mismatch for SAF ${envelope.kind}")
        }
        return runCatching {
            val decoded: Any? = if (T::class == SafWorkspaceSnapshot::class) {
                json.decodeFromString<SafWorkspacePayload>(envelope.payloadJson).toDomainSnapshot()
            } else {
                json.decodeFromString<T>(envelope.payloadJson)
            }
            @Suppress("UNCHECKED_CAST")
            SafDecodeResult.Valid(decoded as T, envelope.exportedAtEpochMs)
        }.getOrElse { SafDecodeResult.Corrupted("Corrupt SAF payload: ${it.message}") }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

object SafWorkspaceMerger {
    fun mergeInfraredDevices(
        existing: List<PairedDevice>,
        incoming: List<PairedDevice>,
    ): List<PairedDevice> {
        val seen = existing.mapTo(HashSet()) { it.pairingId }
        val extras = incoming.filter { it.pairingId.isNotBlank() && seen.add(it.pairingId) }
        return existing + extras
    }

    fun mergeSmartDevices(
        existing: List<SmartDevice>,
        incoming: List<SmartDevice>,
    ): List<SmartDevice> {
        val seen = existing.mapTo(HashSet()) { "${it.externalId}|${it.transportType.name}" }
        val extras = incoming.filter { seen.add("${it.externalId}|${it.transportType.name}") }
        return existing + extras
    }
}
