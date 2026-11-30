package com.remoteplus.core.model

/** Inclusive carrier frequency endpoints reported by the Android device. */
data class CarrierRange(val minHz: Int, val maxHz: Int) {
    init {
        require(minHz > 0 && maxHz >= minHz) { "Invalid carrier range" }
    }
}

sealed interface IrCapabilities {
    data object NoEmitter : IrCapabilities
    data class Ready(val carrierRanges: List<CarrierRange>) : IrCapabilities {
        init {
            require(carrierRanges.isNotEmpty()) { "Ready requires at least one carrier range" }
        }
    }
    data class Unavailable(val reason: IrCapabilityFailure) : IrCapabilities
}

enum class IrCapabilityFailure {
    SERVICE_UNAVAILABLE,
    CARRIER_RANGES_UNAVAILABLE,
    ACCESS_DENIED,
    PLATFORM_ERROR,
    TIMED_OUT,
}
