package com.remoteplus.core.model

data class Home(
    val id: Long = 0L,
    val name: String,
    val timezoneId: String = "Asia/Jakarta",
    val isDefault: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

data class HomeRoom(
    val id: Long = 0L,
    val homeId: Long,
    val name: String,
    val sortOrder: Int = 0,
)

data class DeviceGroup(
    val id: Long = 0L,
    val homeId: Long,
    val name: String,
    val roomName: String,
    val category: DeviceCategory = DeviceCategory.SMART_BULB,
    /** Stable universal device IDs: "ir:<longId>" or "iot:<longId>" */
    val memberDeviceIds: List<String> = emptyList(),
)

enum class TransportType(val label: String) {
    IR("Infrared"),
    TUYA_LAN("Tuya LAN"),
    SHELLY_HTTP_RPC("Shelly HTTP / RPC"),
    TASMOTA_HTTP("Tasmota / OpenBeken HTTP"),
    ESPHOME_REST("ESPHome REST / SSE"),
    KASA_TCP("TP-Link Kasa TCP"),
    SONOFF_DIY("Sonoff DIY LAN"),
    XIAOMI_MIIO("Xiaomi MiIO LAN"),
    LAN_HTTP("Local LAN HTTP"),
    MQTT("Local MQTT / Zigbee2MQTT"),
    HOME_ASSISTANT("Home Assistant Local"),
    SMART_TV_LAN("Smart TV LAN"),
    MATTER("Matter Local"),
    GOOGLE_HOME("Google Home Bridge"),
    TUYA_CLOUD("Tuya OpenAPI"),
    BLE("Bluetooth LE"),
    RF_GATEWAY("RF Gateway"),
}

enum class DeviceCapability {
    POWER,
    BRIGHTNESS,
    COLOR_TEMP,
    RGB_COLOR,
    ENERGY_POWER_W,
    ENERGY_VOLTAGE_V,
    ENERGY_CURRENT_MA,
    ENERGY_CUMULATIVE_KWH,
    ENERGY_POWER_FACTOR,
    PHYSICAL_CHILD_LOCK,
    RELAY_RESTORE,
    LED_MODE,
    OVERCHARGE_PROTECTION,
    OVERLOAD_PROTECTION,
    NATIVE_COUNTDOWN,
    NATIVE_SCHEDULE,
    AC_FULL_STATE,
    TEMP_HUMIDITY_SENSOR,
    MOTION_SENSOR,
    CONTACT_SENSOR,
    TV_CONTROL,
    FAN_SPEED,
    INCHING,
    RANDOM_TIMER,
    ASTRONOMICAL_TIMER,
    FAULT_DIAGNOSTICS,
    ENERGY_CLEAR_HARDWARE,
    CURTAIN_POSITION,
    MULTI_GANG,
}

enum class TuyaProtocolVersion(val wireTag: String, val label: String) {
    V3_1("3.1", "Tuya LAN 3.1 (AES-ECB + MD5)"),
    V3_3("3.3", "Tuya LAN 3.3 (AES-ECB + CRC32)"),
    V3_4("3.4", "Tuya LAN 3.4 (Session HMAC-SHA256)"),
    V3_5("3.5", "Tuya LAN 3.5 (AES-GCM 6699)"),
}

enum class TuyaDpsProfile(val label: String, val capabilities: Set<DeviceCapability>) {
    TUYA_PLUG_METERING_V1(
        label = "Tuya Smart Plug (Metering + Lock)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.ENERGY_POWER_W,
            DeviceCapability.ENERGY_VOLTAGE_V,
            DeviceCapability.ENERGY_CURRENT_MA,
            DeviceCapability.ENERGY_CUMULATIVE_KWH,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
            DeviceCapability.LED_MODE,
            DeviceCapability.OVERCHARGE_PROTECTION,
            DeviceCapability.OVERLOAD_PROTECTION,
            DeviceCapability.NATIVE_COUNTDOWN,
            DeviceCapability.INCHING,
            DeviceCapability.RANDOM_TIMER,
            DeviceCapability.ASTRONOMICAL_TIMER,
            DeviceCapability.FAULT_DIAGNOSTICS,
        ),
    ),
    TUYA_PLUG_METERING_V2(
        label = "Tuya Smart Plug v2 (PF + Inching + Fault)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.ENERGY_POWER_W,
            DeviceCapability.ENERGY_VOLTAGE_V,
            DeviceCapability.ENERGY_CURRENT_MA,
            DeviceCapability.ENERGY_CUMULATIVE_KWH,
            DeviceCapability.ENERGY_POWER_FACTOR,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
            DeviceCapability.LED_MODE,
            DeviceCapability.OVERCHARGE_PROTECTION,
            DeviceCapability.OVERLOAD_PROTECTION,
            DeviceCapability.NATIVE_COUNTDOWN,
            DeviceCapability.NATIVE_SCHEDULE,
            DeviceCapability.INCHING,
            DeviceCapability.RANDOM_TIMER,
            DeviceCapability.ASTRONOMICAL_TIMER,
            DeviceCapability.FAULT_DIAGNOSTICS,
        ),
    ),
    TUYA_PUMP_PLUG(
        label = "Tuya Smart Pump Controller (High-Risk Load)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.ENERGY_POWER_W,
            DeviceCapability.ENERGY_VOLTAGE_V,
            DeviceCapability.ENERGY_CURRENT_MA,
            DeviceCapability.ENERGY_CUMULATIVE_KWH,
            DeviceCapability.ENERGY_POWER_FACTOR,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
            DeviceCapability.LED_MODE,
            DeviceCapability.OVERLOAD_PROTECTION,
            DeviceCapability.NATIVE_COUNTDOWN,
            DeviceCapability.INCHING,
            DeviceCapability.FAULT_DIAGNOSTICS,
        ),
    ),
    TUYA_POWER_STRIP(
        label = "Tuya Multi-Gang Smart Power Strip",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.MULTI_GANG,
            DeviceCapability.ENERGY_POWER_W,
            DeviceCapability.ENERGY_VOLTAGE_V,
            DeviceCapability.ENERGY_CURRENT_MA,
            DeviceCapability.ENERGY_CUMULATIVE_KWH,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
            DeviceCapability.LED_MODE,
            DeviceCapability.OVERLOAD_PROTECTION,
            DeviceCapability.NATIVE_COUNTDOWN,
        ),
    ),
    TUYA_CURTAIN(
        label = "Tuya Smart Curtain Motor",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.CURTAIN_POSITION,
            DeviceCapability.NATIVE_SCHEDULE,
        ),
    ),
    TUYA_SENSOR_ENV(
        label = "Tuya Temp & Humidity Sensor",
        capabilities = setOf(
            DeviceCapability.TEMP_HUMIDITY_SENSOR,
        ),
    ),
    TUYA_SENSOR_BINARY(
        label = "Tuya Motion / Door Sensor",
        capabilities = setOf(
            DeviceCapability.MOTION_SENSOR,
            DeviceCapability.CONTACT_SENSOR,
        ),
    ),
    TUYA_PLUG_BASIC(
        label = "Tuya Smart Plug (Relay Only)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
            DeviceCapability.NATIVE_COUNTDOWN,
        ),
    ),
    TUYA_BULB_RGBCW(
        label = "Tuya Smart Bulb (RGBCW)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.BRIGHTNESS,
            DeviceCapability.COLOR_TEMP,
            DeviceCapability.RGB_COLOR,
        ),
    ),
    TUYA_SWITCH_MULTIGANG(
        label = "Tuya Smart Switch",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.PHYSICAL_CHILD_LOCK,
            DeviceCapability.RELAY_RESTORE,
        ),
    ),
    TUYA_AC_WIFI(
        label = "Tuya Smart AC (Wi-Fi)",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.AC_FULL_STATE,
            DeviceCapability.FAN_SPEED,
        ),
    ),
    MQTT_SWITCH_OR_PLUG(
        label = "Local MQTT / ESPHome / Tasmota",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.ENERGY_POWER_W,
            DeviceCapability.ENERGY_VOLTAGE_V,
            DeviceCapability.ENERGY_CURRENT_MA,
            DeviceCapability.ENERGY_CUMULATIVE_KWH,
        ),
    ),
    HOME_ASSISTANT_ENTITY(
        label = "Home Assistant Local Entity",
        capabilities = setOf(
            DeviceCapability.POWER,
            DeviceCapability.BRIGHTNESS,
            DeviceCapability.COLOR_TEMP,
        ),
    ),
    GENERIC_P1_UNVERIFIED(
        label = "Ecosystem Adapter (Unverified / Optional)",
        capabilities = setOf(DeviceCapability.POWER),
    ),
}

enum class RelayRestoreMode(val wireValue: String, val labelEn: String, val labelId: String) {
    OFF("0", "Power Off after outage", "Mati setelah listrik padam"),
    ON("1", "Power On after outage", "Nyala setelah listrik padam"),
    RESTORE_LAST("2", "Remember last status", "Ingat status terakhir"),
}

enum class LedIndicatorMode(val wireValue: String, val labelEn: String, val labelId: String) {
    INDICATE_ON_OFF("relay", "Indicate switch on/off", "Tandai status nyala/mati"),
    INDICATE_LOCATION("pos", "Indicate location when OFF", "Lampu lokasi saat mati"),
    ALWAYS_OFF("none", "Always OFF", "Selalu mati"),
}

enum class StateConfirmationSource {
    READBACK_CONFIRMED,
    ACKNOWLEDGED,
    SENT_UNVERIFIED,
    STALE,
    OFFLINE,
}

data class SmartDevice(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val externalId: String,
    val name: String,
    val room: String,
    val brand: String,
    val model: String,
    val category: DeviceCategory,
    val transportType: TransportType,
    val protocolVersion: String = TuyaProtocolVersion.V3_3.wireTag,
    val dpsProfile: TuyaDpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V1,
    val ipAddress: String = "",
    val port: Int = 6668,
    /** Keystore alias reference only — never store plaintext secrets in Room! */
    val credentialRef: String = "",
    val capabilities: Set<DeviceCapability> = emptySet(),
    val isFavorite: Boolean = false,
    val appChildLock: Boolean = false,
    val physicalChildLock: Boolean = false,
    val bypassAllowedInScenes: Boolean = false,
    val cooldownMs: Long = RemoteTimeouts.RELAY_COOLDOWN_DEFAULT_MS,
    val overloadThresholdWatts: Double? = null,
    val overchargeCutoffWatts: Double? = 3.0,
    val overchargeCutoffMinutes: Int? = 40,
    val relayRestoreMode: RelayRestoreMode = RelayRestoreMode.RESTORE_LAST,
    val ledMode: LedIndicatorMode = LedIndicatorMode.INDICATE_ON_OFF,
    val isSubmeter: Boolean = false,
    val isHighRiskLoad: Boolean = false,
    val catalogProfileKey: String = "",
    val schemaJson: String = "",
    val protocolFamily: String = "",
    val gatewayRequired: Boolean = false,
    val requiresHighRiskConfirm: Boolean = category.isHighRisk || isHighRiskLoad,
    val createdAtEpochMs: Long = 0L,
) {
    val universalId: String get() = "iot:$id"
}

data class SmartDeviceState(
    val deviceId: Long,
    val online: Boolean = false,
    val powerOn: Boolean? = null,
    val brightnessPct: Int? = null,
    val colorTempKelvin: Int? = null,
    val rgbHex: String? = null,
    val activePowerW: Double? = null,
    val voltageV: Double? = null,
    val currentMa: Double? = null,
    val cumulativeKwh: Double? = null,
    val powerFactor: Double? = null,
    val temperatureC: Double? = null,
    val humidityPct: Double? = null,
    val motionDetected: Boolean? = null,
    val contactOpen: Boolean? = null,
    val coverPositionPct: Int? = null,
    val physicalChildLock: Boolean = false,
    val activeCountdownSec: Int = 0,
    val confirmationSource: StateConfirmationSource = StateConfirmationSource.OFFLINE,
    val lastSeenEpochMs: Long = 0L,
    val lastError: String? = null,
    val faultCode: Int = 0,
    val dynamicDpValuesJson: String = "{}",
    val connecting: Boolean = false,
) {
    fun isStale(nowMs: Long, staleThresholdMs: Long = RemoteTimeouts.TELEMETRY_STALE_MS): Boolean =
        lastSeenEpochMs <= 0L || (nowMs - lastSeenEpochMs) > staleThresholdMs
}

data class EnergySample(
    val id: Long = 0L,
    val deviceId: Long,
    val sourceKey: String,
    val timestampEpochMs: Long,
    val powerW: Double?,
    val voltageV: Double?,
    val currentMa: Double?,
    val cumulativeKwh: Double?,
    val isMeasuredCumulative: Boolean,
)

enum class EnergyPeriod(val labelEn: String, val labelId: String) {
    DAY("Day", "Hari"),
    WEEK("Week", "Minggu"),
    MONTH("Month", "Bulan"),
    YEAR("Year", "Tahun"),
}

data class EnergyBucket(
    val periodKey: String,
    val label: String,
    val energyKwh: Double,
    val peakPowerW: Double,
    val activeSeconds: Long,
    val isEstimated: Boolean,
    val incompleteCoverage: Boolean,
)

data class EnergyAggregate(
    val deviceId: Long,
    val periodType: EnergyPeriod,
    val periodKey: String,
    val timezoneId: String,
    val totalKwh: Double,
    val peakWatts: Double,
    val activeSeconds: Long,
    val isEstimated: Boolean,
    val incompleteCoverage: Boolean,
    val sampleCount: Int,
)

data class EnergyDashboardSummary(
    val totalKwh: Double,
    val estimatedCostIdr: Double,
    val currentLoadWatts: Double,
    val peakWatts: Double,
    val activeHours: Double,
    val isEstimated: Boolean,
    val incompleteCoverage: Boolean,
    val buckets: List<EnergyBucket>,
)

data class OperationStats(
    val minWatts: Double = 0.0,
    val maxWatts: Double = 0.0,
    val avgWatts: Double = 0.0,
    val activeDurationMinutes: Long = 0L,
    val sampleCount: Int = 0,
    val faultCode: Int = 0,
    val powerFactor: Double? = null,
    val trendPoints: List<Pair<Long, Double>> = emptyList(),
)

enum class SolarEvent(val labelEn: String, val labelId: String) {
    SUNRISE("Sunrise", "Matahari Terbit"),
    SUNSET("Sunset", "Matahari Terbenam"),
}

enum class ConditionLogic(val labelEn: String, val labelId: String) {
    ALL_AND("All conditions met (AND)", "Semua kondisi terpenuhi (AND)"),
    ANY_OR("Any condition met (OR)", "Salah satu kondisi terpenuhi (OR)"),
}

enum class AutomationConditionType(val labelEn: String, val labelId: String) {
    TIME_WINDOW("Effective Time Window", "Rentang Waktu Aktif"),
    DEVICE_STATE("Device Power State", "Status Daya Perangkat"),
    POWER_BELOW("Power Below (W)", "Daya Di Bawah (W)"),
    POWER_ABOVE("Power Above (W)", "Daya Di Atas (W)"),
    TEMP_ABOVE("Temperature Above (°C)", "Suhu Di Atas (°C)"),
    TEMP_BELOW("Temperature Below (°C)", "Suhu Di Bawah (°C)"),
}

data class AutomationCondition(
    val type: AutomationConditionType,
    val deviceUniversalId: String = "",
    val expectedPowerOn: Boolean? = null,
    val thresholdValue: Double? = null,
    val timeStartMinutes: Int = 0,
    val timeEndMinutes: Int = 1439,
)

enum class AutomationRuleType(val labelEn: String, val labelId: String) {
    SCHEDULE("Schedule", "Jadwal"),
    COUNTDOWN("Countdown", "Hitung Mundur"),
    AUTO_OFF("Inching / Auto-Off", "Inching / Mati Otomatis"),
    CIRCULATE("Circulate", "Sirkulasi"),
    RANDOM("Random", "Acak"),
    ASTRONOMICAL("Astronomical", "Astronomi"),
    POWER_THRESHOLD("Power Overload Alert", "Batas Daya"),
    OVERCHARGE_CUTOFF("Overcharge Cutoff", "Proteksi Overcharge"),
    ENERGY_LIMIT("Energy Target", "Batas Energi"),
    SENSOR_TRIGGER("Sensor Trigger", "Pemicu Sensor"),
    AWAY_MODE("Away Mode", "Mode Pergi"),
}

enum class MissedRunPolicy {
    SKIP_STALE_ON,
    RUN_IF_WITHIN_15M,
}

enum class ExecutionOwner(val labelEn: String, val labelId: String) {
    DEVICE_NATIVE("Device-Native", "Bawaan Perangkat"),
    LOCAL_GATEWAY("Local Gateway", "Gateway Lokal"),
    ANDROID_ALARM("Android AlarmManager", "Alarm Android"),
    ANDROID_WORKMANAGER("Android WorkManager (Best Effort)", "WorkManager Android"),
}

enum class UniversalActionType {
    POWER_ON,
    POWER_OFF,
    TOGGLE_POWER,
    SET_BRIGHTNESS,
    SET_COLOR_TEMP,
    SET_RGB,
    SET_PHYSICAL_CHILD_LOCK,
    SET_RELAY_RESTORE,
    SET_LED_MODE,
    SET_COUNTDOWN,
    SET_INCHING,
    CLEAR_ENERGY_HARDWARE,
    DELAY_SECONDS,
    TRIGGER_SCENE,
    SEND_LOCAL_NOTIFICATION,
    SET_CURTAIN_POSITION,
    OPEN_COVER,
    CLOSE_COVER,
    STOP_COVER,
    LOCK_DEVICE,
    UNLOCK_DEVICE,
    VACUUM_START,
    VACUUM_PAUSE,
    VACUUM_DOCK,
    SET_CUSTOM_DP,
    AC_CONTROL,
    IR_SIGNAL,
}

data class AutomationAction(
    /** "iot:<id>", "ir:<id>", "group:<id>", or "scene:<id>" */
    val targetUniversalId: String,
    val targetDisplayName: String,
    val action: UniversalActionType,
    val intParam: Int? = null,
    val strParam: String? = null,
    val allowWhenLocked: Boolean = false,
)

data class AutomationRule(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val name: String,
    val ruleType: AutomationRuleType,
    val enabled: Boolean = true,
    val hour: Int = 18,
    val minute: Int = 0,
    /** Bitmask Mon=1..Sun=64 (127 = every day) */
    val daysOfWeekMask: Int = 127,
    val durationMinutes: Int = 0,
    val thresholdWatts: Double? = null,
    val belowWattsDurationMinutes: Int = 40,
    val timezoneId: String = "Asia/Jakarta",
    val missedRunPolicy: MissedRunPolicy = MissedRunPolicy.SKIP_STALE_ON,
    val executionOwner: ExecutionOwner = ExecutionOwner.ANDROID_ALARM,
    val cooldownSeconds: Int = 60,
    val actions: List<AutomationAction> = emptyList(),
    val lastRunEpochMs: Long = 0L,
    val lastOutcome: String = "Never run",
    val endHour: Int = 23,
    val endMinute: Int = 0,
    val solarEvent: SolarEvent? = null,
    val solarOffsetMinutes: Int = 0,
    val circulateOnMinutes: Int = 15,
    val circulateOffMinutes: Int = 15,
    val inchingSeconds: Int = 60,
    val conditionLogic: ConditionLogic = ConditionLogic.ALL_AND,
    val conditions: List<AutomationCondition> = emptyList(),
    val triggerDeviceId: String? = null,
    val triggerMetric: String? = null,
    val triggerThreshold: Double? = null,
)

data class Scene(
    val id: Long = 0L,
    val homeId: Long = 1L,
    val name: String,
    val iconTag: String = "scene",
    val actions: List<AutomationAction> = emptyList(),
    val lastTriggeredEpochMs: Long = 0L,
)

data class ExecutionLog(
    val id: Long = 0L,
    val executionId: String,
    val source: String,
    val targetSummary: String,
    val actionSummary: String,
    val status: String,
    val detail: String,
    val timestampEpochMs: Long,
)

enum class CommandSource {
    MANUAL_UI,
    AI_ASSISTANT,
    AUTOMATION_SCHEDULE,
    SCENE,
    WIDGET,
}

data class UniversalCommand(
    val requestId: String,
    /** "iot:<id>", "ir:<id>", or "group:<id>" */
    val targetUniversalId: String,
    val action: UniversalActionType,
    val source: CommandSource,
    val intParam: Int? = null,
    val boolParam: Boolean? = null,
    val strParam: String? = null,
    val acState: DesiredAcState? = null,
    val irFrame: IrFrame? = null,
    val confirmHighRisk: Boolean = false,
    val authenticatedUnlock: Boolean = false,
    val deadlineMs: Long = RemoteTimeouts.IOT_COMMAND_MS,
)

enum class UniversalDispatchStatus {
    CONFIRMED,
    ACKNOWLEDGED,
    SENT_UNVERIFIED,
    UNSUPPORTED,
    LOCKED,
    RATE_LIMITED,
    DUPLICATE,
    OFFLINE,
    TIMEOUT,
    UNKNOWN_OUTCOME,
    FAILED,
}

data class UniversalDispatchResult(
    val status: UniversalDispatchStatus,
    val message: String,
    val targetUniversalId: String,
    val deviceName: String = "",
    val confirmedState: SmartDeviceState? = null,
    val childOutcomes: List<UniversalDispatchResult> = emptyList(),
)

data class DiscoveredLanDevice(
    val discoveryKey: String,
    val externalId: String,
    val name: String,
    val ipAddress: String,
    val port: Int,
    val transportType: TransportType,
    val protocolVersion: String = TuyaProtocolVersion.V3_3.wireTag,
    val productKey: String = "",
    val discoveredAtEpochMs: Long = 0L,
)
