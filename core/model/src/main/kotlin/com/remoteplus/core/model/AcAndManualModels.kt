package com.remoteplus.core.model

data class AcProtocolCapabilities(
    val supportedModes: Set<AcMode>,
    val supportedFans: Set<AcFanSpeed>,
    val supportsVerticalSwing: Boolean,
    val supportsHorizontalSwing: Boolean,
    val supportsAirflowDirection: Boolean,
    val supportsTimer: Boolean,
    val supportsSleep: Boolean,
    val supportsTurbo: Boolean,
    val supportsEco: Boolean,
    val supportsQuiet: Boolean,
    val supportsDisplayLed: Boolean,
)

enum class AcMode(val nativeId: Int, val labelEn: String, val labelId: String) {
    COOL(0, "Cool", "Dingin"),
    HEAT(1, "Heat", "Panas"),
    DRY(2, "Dry", "Kering"),
    AUTO(3, "Auto", "Otomatis"),
    FAN(4, "Fan", "Kipas"),
}

enum class AcFanSpeed(val nativeId: Int, val labelEn: String, val labelId: String) {
    AUTO(0, "Auto", "Otomatis"),
    LOW(1, "Low", "Rendah"),
    MEDIUM(2, "Medium", "Sedang"),
    HIGH(3, "High", "Tinggi"),
}

enum class AcAirflowDirection(val nativeId: Int, val labelEn: String, val labelId: String) {
    AUTO(0, "Auto", "Otomatis"),
    HIGH(1, "High", "Atas"),
    MID(2, "Mid", "Tengah"),
    LOW(3, "Low", "Bawah"),
    FIXED(4, "Fixed", "Tetap"),
}

enum class AcCommandTrigger(val nativeId: Int) {
    FULL_STATE(0),
    POWER_ON(1),
    POWER_OFF(2),
    SWING_V(3),
    SWING_H(4),
    AIRFLOW_DIR(5),
    TIMER(6),
    SLEEP(7),
    TURBO(8),
    ECO(9),
    QUIET(10),
    DISPLAY_LED(11),
}

enum class AcProtocol(
    val nativeId: Int,
    val label: String,
    val minTempC: Int,
    val maxTempC: Int,
    val capabilities: AcProtocolCapabilities,
) {
    LG_28BIT(
        nativeId = 0,
        label = "LG AC (28-bit Checksum)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = true,
            supportsTimer = false,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = false,
            supportsQuiet = false,
            supportsDisplayLed = true,
        ),
    ),
    COOLIX_24BIT(
        nativeId = 1,
        label = "Coolix / Midea / Toshiba AC (24-bit)",
        minTempC = 17,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = false,
            supportsQuiet = false,
            supportsDisplayLed = true,
        ),
    ),
    GREE_64BIT(
        nativeId = 2,
        label = "Gree AC (64-bit Block Checksum)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = true,
            supportsTimer = true,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = false,
            supportsDisplayLed = true,
        ),
    ),
    DAIKIN_ARC(
        nativeId = 3,
        label = "Daikin AC (ARC433 35-Byte)",
        minTempC = 18,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = false,
            supportsTimer = true,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = false,
        ),
    ),
    PANASONIC_AC(
        nativeId = 4,
        label = "Panasonic AC (27-Byte Kaseikyo)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = true,
            supportsTimer = true,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = false,
            supportsQuiet = true,
            supportsDisplayLed = false,
        ),
    ),
    MITSUBISHI_144(
        nativeId = 5,
        label = "Mitsubishi AC (144-bit Double Frame)",
        minTempC = 16,
        maxTempC = 31,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = true,
            supportsTimer = true,
            supportsSleep = false,
            supportsTurbo = false,
            supportsEco = true,
            supportsQuiet = false,
            supportsDisplayLed = false,
        ),
    ),
    SHARP_AC(
        nativeId = 6,
        label = "Sharp AC (13-Byte XOR Checksum)",
        minTempC = 15,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = false,
            supportsTimer = true,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = false,
            supportsQuiet = false,
            supportsDisplayLed = false,
        ),
    ),
    SAMSUNG_AC(
        nativeId = 7,
        label = "Samsung AC (14-Byte Parity Checksum)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = true,
        ),
    ),
    TCL_112(
        nativeId = 8,
        label = "TCL / Hisense AC (112-bit Checksum)",
        minTempC = 16,
        maxTempC = 31,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = true,
            supportsTimer = true,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = true,
        ),
    ),
    ;

    companion object {
        fun fromProfileId(profileId: String): AcProtocol {
            val id = profileId.lowercase()
            return when {
                id.contains("coolix") || id.contains("midea") || id.contains("toshiba") || id.contains("beko") -> COOLIX_24BIT
                id.contains("gree") -> GREE_64BIT
                id.contains("daikin") -> DAIKIN_ARC
                id.contains("panasonic") -> PANASONIC_AC
                id.contains("mitsubishi") -> MITSUBISHI_144
                id.contains("sharp") -> SHARP_AC
                id.contains("samsung") -> SAMSUNG_AC
                id.contains("tcl") || id.contains("hisense") -> TCL_112
                else -> LG_28BIT
            }
        }
    }
}

data class DesiredAcState(
    val deviceId: Long,
    val protocol: AcProtocol = AcProtocol.LG_28BIT,
    val powerOn: Boolean = false,
    val temperatureC: Int = 24,
    val mode: AcMode = AcMode.COOL,
    val fanSpeed: AcFanSpeed = AcFanSpeed.AUTO,
    val swing: Boolean = false,
    val horizontalSwing: Boolean = false,
    val airflowDirection: AcAirflowDirection = AcAirflowDirection.AUTO,
    val timerMinutes: Int = 0,
    val sleepMode: Boolean = false,
    val turboMode: Boolean = false,
    val ecoMode: Boolean = false,
    val quietMode: Boolean = false,
    val displayLedOn: Boolean = true,
    val lastCommandedSummary: String = "",
    val trigger: AcCommandTrigger = AcCommandTrigger.FULL_STATE,
    val updatedAtEpochMs: Long = 0L,
)

enum class ManualProtocol(val nativeId: Int, val label: String, val defaultCarrierHz: Int) {
    NEC(0, "NEC", 38_000),
    NEC_EXT(1, "NECext", 38_000),
    SAMSUNG32(2, "Samsung32", 38_000),
    SIRC12(3, "Sony SIRC 12-bit", 40_000),
    SIRC15(4, "Sony SIRC 15-bit", 40_000),
    SIRC20(5, "Sony SIRC 20-bit", 40_000),
    RC5(6, "Philips RC5", 36_000),
    RC6(7, "Philips RC6", 36_000),
    JVC(8, "JVC", 38_000),
    RAW(9, "Raw Pulse (us)", 38_000),
}

data class WaveformPulse(
    val isMark: Boolean,
    val durationUs: Int,
    val startUs: Long,
)

data class WaveformEnvelope(
    val carrierHz: Int,
    val pulses: List<WaveformPulse>,
    val totalDurationUs: Long,
) {
    companion object {
        fun fromTimings(carrierHz: Int, timingsUs: List<Int>): WaveformEnvelope {
            var cursor = 0L
            val pulses = timingsUs.mapIndexed { index, duration ->
                val pulse = WaveformPulse(
                    isMark = index % 2 == 0,
                    durationUs = duration,
                    startUs = cursor,
                )
                cursor += duration
                pulse
            }
            return WaveformEnvelope(
                carrierHz = carrierHz,
                pulses = pulses,
                totalDurationUs = cursor,
            )
        }
    }
}

data class CustomRemoteSignal(
    val name: String,
    val protocol: ManualProtocol,
    val carrierHz: Int,
    val addressHex: String,
    val commandHex: String,
    val timingsUs: List<Int>,
)

data class CustomProfile(
    val profileId: String,
    val name: String,
    val room: String,
    val category: DeviceCategory,
    val signals: List<CustomRemoteSignal>,
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

data class CommandReceipt(
    val id: Long = 0L,
    val deviceId: Long,
    val deviceName: String,
    val actionLabel: String,
    val statusLabel: String,
    val detail: String,
    val timestampEpochMs: Long,
)

sealed interface LocalModelStatus {
    data object NotImported : LocalModelStatus
    data class Importing(val bytesCopied: Long, val totalBytes: Long?) : LocalModelStatus
    data class Downloading(val progress: ModelDownloadProgress) : LocalModelStatus
    data class Paused(val progress: ModelDownloadProgress) : LocalModelStatus
    data class Verifying(val progress: ModelDownloadProgress) : LocalModelStatus
    data class Ready(val metadata: ModelMetadata) : LocalModelStatus
    data class Error(val message: String, val canRetry: Boolean = false) : LocalModelStatus
}

data class ModelMetadata(
    val modelId: String,
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val verifiedAtEpochMs: Long,
)

enum class AppLanguage(val tag: String, val displayLabel: String) {
    ENGLISH("en", "English"),
    INDONESIAN("in", "Bahasa Indonesia"),
}

enum class AppThemePreference {
    SYSTEM,
    PAPER_LIGHT,
    SLATE_DARK,
}

sealed interface ExternalIrReceiverStatus {
    data object UnsupportedNotAttached : ExternalIrReceiverStatus
    data class UnsupportedUnverifiedUsb(
        val vendorId: Int,
        val productId: Int,
        val deviceName: String,
    ) : ExternalIrReceiverStatus
}

sealed interface IrSequenceStep {
    val id: String
    val label: String

    data class EmitSignal(
        override val id: String,
        override val label: String,
        val protocolLabel: String,
        val carrierHz: Int,
        val timingsUs: List<Int>,
    ) : IrSequenceStep

    data class DelayMs(
        override val id: String,
        override val label: String,
        val delayMs: Int,
    ) : IrSequenceStep
}

data class IrTestHistoryEntry(
    val label: String,
    val carrierHz: Int,
    val protocolLabel: String,
    val receiptLabel: String,
    val timestampEpochMs: Long,
)

data class IrCatalogSearchMatch(
    val profileId: String,
    val category: DeviceCategory,
    val brand: String,
    val model: String,
    val protocolLabel: String,
    val isNativeAc: Boolean,
)
