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
            supportsEco = true,
            supportsQuiet = true,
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
        label = "Samsung AC (21B Extended Power / 14B State)",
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
    LG2_DUAL_28BIT(
        nativeId = 9,
        label = "LG Dual Inverter AC (3200/9900 us 28-bit)",
        minTempC = 18,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = true,
            supportsTimer = true,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = true,
        ),
    ),
    MIDEA_48(
        nativeId = 10,
        label = "Midea / Comfee AC (48-bit)",
        minTempC = 17,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = false,
            supportsTimer = true,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = false,
            supportsDisplayLed = false,
        ),
    ),
    HAIER_AC(
        nativeId = 11,
        label = "Haier / Aqua AC (9-Byte)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = true,
            supportsTurbo = true,
            supportsEco = false,
            supportsQuiet = false,
            supportsDisplayLed = false,
        ),
    ),
    TOSHIBA_AC(
        nativeId = 12,
        label = "Toshiba AC (RAS 9/10-Byte)",
        minTempC = 17,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = false,
        ),
    ),
    FUJITSU_AC(
        nativeId = 13,
        label = "Fujitsu / OGeneral AC (AR-RAH2E)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = true,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = false,
        ),
    ),
    KELVINATOR_64(
        nativeId = 14,
        label = "Kelvinator AC (64-bit Dual Block)",
        minTempC = 16,
        maxTempC = 30,
        capabilities = AcProtocolCapabilities(
            supportedModes = setOf(AcMode.COOL, AcMode.HEAT, AcMode.DRY, AcMode.AUTO, AcMode.FAN),
            supportedFans = setOf(AcFanSpeed.AUTO, AcFanSpeed.LOW, AcFanSpeed.MEDIUM, AcFanSpeed.HIGH),
            supportsVerticalSwing = true,
            supportsHorizontalSwing = false,
            supportsAirflowDirection = false,
            supportsTimer = false,
            supportsSleep = false,
            supportsTurbo = true,
            supportsEco = true,
            supportsQuiet = true,
            supportsDisplayLed = true,
        ),
    ),
    LG_ESAVER_28BIT(
        nativeId = 15,
        label = "LG AC e-Saver (28-bit)",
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
                id.contains("esaver") || id.contains("e-saver") -> LG_ESAVER_28BIT
                id.contains("lg2") || id.contains("dual") -> LG2_DUAL_28BIT
                id.contains("coolix") || id.contains("beko") -> COOLIX_24BIT
                id.contains("midea") || id.contains("comfee") || id.contains("kaysun") -> MIDEA_48
                id.contains("haier") || id.contains("aqua") -> HAIER_AC
                id.contains("toshiba") -> TOSHIBA_AC
                id.contains("fujitsu") || id.contains("ogeneral") -> FUJITSU_AC
                id.contains("kelvinator") -> KELVINATOR_64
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

        /**
         * Resolves the stateful AC protocol using profileId plus brand/model/protocol metadata
         * so opaque catalog keys (e.g. SmartIR/Flipper hashes) and Samsung OEM units do not
         * silently fall back to [LG_28BIT].
         */
        fun resolve(
            profileId: String,
            brand: String = "",
            model: String = "",
            protocolLabel: String = "",
        ): AcProtocol {
            val combined = "$profileId $brand $model $protocolLabel".lowercase()
            if (combined.contains("samsung")) {
                return when {
                    combined.contains("tshqburn") ||
                        combined.contains("rg10a") ||
                        combined.contains("bghq") ||
                        combined.contains("tghq") ||
                        combined.contains("coolix") -> COOLIX_24BIT
                    combined.contains("tshgawk") || combined.contains("kelvinator") -> KELVINATOR_64
                    combined.contains("midea") -> MIDEA_48
                    else -> SAMSUNG_AC
                }
            }
            val byId = fromProfileId(profileId)
            if (byId != LG_28BIT || profileId.lowercase().contains("lg")) {
                return byId
            }
            return fromProfileId(combined)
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
    val ecoLevelPct: Int = 80,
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
    NEC42(10, "NEC42", 38_000),
    NEC42_EXT(11, "NEC42ext", 38_000),
    RC5X(12, "Philips RC5X", 36_000),
    RCA(13, "RCA", 38_000),
    PIONEER(14, "Pioneer", 40_000),
    RC5_TOGGLE(15, "Philips RC5 (Toggle=1)", 36_000),
    RC6_TOGGLE(16, "Philips RC6 (Toggle=1)", 36_000),
    ;

    companion object {
        fun fromName(rawName: String): ManualProtocol? {
            val norm = rawName.trim().lowercase().replace("-", "").replace("_", "")
            return when (norm) {
                "nec" -> NEC
                "necext" -> NEC_EXT
                "nec42" -> NEC42
                "nec42ext" -> NEC42_EXT
                "samsung32" -> SAMSUNG32
                "sirc", "sirc12" -> SIRC12
                "sirc15" -> SIRC15
                "sirc20" -> SIRC20
                "rc5" -> RC5
                "rc5toggle" -> RC5_TOGGLE
                "rc5x" -> RC5X
                "rc6" -> RC6
                "rc6toggle" -> RC6_TOGGLE
                "jvc" -> JVC
                "rca" -> RCA
                "pioneer" -> PIONEER
                "raw" -> RAW
                else -> entries.firstOrNull { it.name.replace("_", "").lowercase() == norm }
            }
        }
    }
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
