package com.remoteplus.core.model

/**
 * Validated alternating mark/space IR frame in microseconds at a positive carrier frequency.
 * Enforces Android's sub-2-second transmission limit and makes defensive copies at boundaries.
 */
class IrFrame(
    val carrierHz: Int,
    timingsUs: IntArray,
) {
    private val timings: IntArray = timingsUs.copyOf()

    init {
        require(carrierHz in 1..MAX_CARRIER_HZ) { "Carrier frequency out of range: $carrierHz" }
        require(timings.isNotEmpty() && timings.size <= MAX_TIMINGS) {
            "Timings count out of range: ${timings.size}"
        }
        var totalUs = 0L
        for (duration in timings) {
            require(duration > 0) { "Timing duration must be positive: $duration" }
            totalUs += duration.toLong()
            require(totalUs <= RemoteTimeouts.MAX_FRAME_DURATION_US) {
                "Frame duration exceeds 2s hardware limit: $totalUs"
            }
        }
    }

    val totalDurationUs: Long
        get() {
            var sum = 0L
            for (duration in timings) {
                sum += duration.toLong()
            }
            return sum
        }

    fun copyTimingsUs(): IntArray = timings.copyOf()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrFrame) return false
        return carrierHz == other.carrierHz && timings.contentEquals(other.timings)
    }

    override fun hashCode(): Int = 31 * carrierHz + timings.contentHashCode()

    companion object {
        const val MAX_CARRIER_HZ = 1_000_000
        const val MAX_TIMINGS = 1_024
    }
}
