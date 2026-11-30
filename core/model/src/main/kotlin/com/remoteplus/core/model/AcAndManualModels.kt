package com.remoteplus.core.model

enum class AcProtocol(val nativeId: Int, val label: String, val minTempC: Int, val maxTempC: Int) {
    LG_28BIT(nativeId = 0, label = "LG AC (28-bit Checksum)", minTempC = 16, maxTempC = 30),
    COOLIX_24BIT(nativeId = 1, label = "Coolix / Midea / Toshiba AC (24-bit)", minTempC = 17, maxTempC = 30),
}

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

data class DesiredAcState(
    val deviceId: Long,
    val protocol: AcProtocol = AcProtocol.LG_28BIT,
    val powerOn: Boolean = false,
    val temperatureC: Int = 24,
    val mode: AcMode = AcMode.COOL,
    val fanSpeed: AcFanSpeed = AcFanSpeed.AUTO,
    val swing: Boolean = false,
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
    data class Ready(val metadata: ModelMetadata) : LocalModelStatus
    data class Error(val message: String) : LocalModelStatus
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
