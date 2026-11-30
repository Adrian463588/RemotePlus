package com.remoteplus.core.remote

import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities

/** Validates carrier frequencies strictly against disjoint hardware intervals. */
object CarrierRangeFilter {
    val STANDARD_PRESETS_HZ: List<Int> = listOf(30_000, 33_000, 36_000, 38_000, 40_000, 56_000)

    fun isCarrierSupported(capabilities: IrCapabilities?, frequencyHz: Int): Boolean {
        if (capabilities !is IrCapabilities.Ready) return false
        return isWithinRanges(capabilities.carrierRanges, frequencyHz)
    }

    fun isWithinRanges(ranges: List<CarrierRange>, frequencyHz: Int): Boolean =
        ranges.any { frequencyHz in it.minHz..it.maxHz }

    fun supportedPresets(
        capabilities: IrCapabilities,
        candidatesHz: List<Int> = STANDARD_PRESETS_HZ,
    ): List<Int> {
        if (capabilities !is IrCapabilities.Ready) return emptyList()
        return candidatesHz.filter { isWithinRanges(capabilities.carrierRanges, it) }
    }

    fun minSupportedHz(ranges: List<CarrierRange>): Int? = ranges.minOfOrNull { it.minHz }

    fun maxSupportedHz(ranges: List<CarrierRange>): Int? = ranges.maxOfOrNull { it.maxHz }
}
