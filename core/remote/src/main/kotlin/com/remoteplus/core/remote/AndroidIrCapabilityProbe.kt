package com.remoteplus.core.remote

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure

class AndroidIrCapabilityProbe(context: Context) {
    private val context = context.applicationContext

    /** Reads platform capabilities synchronously. Call from a background thread. */
    fun detect(): IrCapabilities {
        val manager by lazy(LazyThreadSafetyMode.NONE) {
            context.getSystemService(ConsumerIrManager::class.java)
        }
        return probeIrCapabilities(
            featureDeclared = {
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR)
            },
            readEmitterPresence = { manager?.hasIrEmitter() },
            readCarrierRanges = { manager?.carrierFrequencies?.map { it.minFrequency..it.maxFrequency } },
        )
    }
}

internal fun probeIrCapabilities(
    featureDeclared: () -> Boolean,
    readEmitterPresence: () -> Boolean?,
    readCarrierRanges: () -> List<IntRange>?,
): IrCapabilities {
    return try {
        if (!featureDeclared()) return IrCapabilities.NoEmitter

        when (readEmitterPresence()) {
            null -> IrCapabilities.Unavailable(IrCapabilityFailure.SERVICE_UNAVAILABLE)
            false -> IrCapabilities.Unavailable(IrCapabilityFailure.PLATFORM_ERROR)
            true -> resolveCarrierRanges(readCarrierRanges())
        }
    } catch (_: SecurityException) {
        IrCapabilities.Unavailable(IrCapabilityFailure.ACCESS_DENIED)
    } catch (_: RuntimeException) {
        IrCapabilities.Unavailable(IrCapabilityFailure.PLATFORM_ERROR)
    }
}

private fun resolveCarrierRanges(ranges: List<IntRange>?): IrCapabilities {
    if (ranges.isNullOrEmpty()) {
        return IrCapabilities.Unavailable(IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE)
    }

    return try {
        IrCapabilities.Ready(ranges.map { CarrierRange(it.first, it.last) })
    } catch (_: IllegalArgumentException) {
        IrCapabilities.Unavailable(IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE)
    }
}
