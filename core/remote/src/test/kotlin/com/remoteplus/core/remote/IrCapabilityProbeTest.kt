package com.remoteplus.core.remote

import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import org.junit.Assert.assertEquals
import org.junit.Test

class IrCapabilityProbeTest {
    @Test
    fun `feature absent skips the Android service`() {
        val result = probeIrCapabilities({ false }, { error("Unexpected service lookup") }) {
            error("Unexpected range lookup")
        }

        assertEquals(IrCapabilities.NoEmitter, result)
    }

    @Test
    fun `missing service for declared feature is unavailable`() {
        val result = probeIrCapabilities({ true }, { null }) {
            error("Unexpected range lookup")
        }

        assertEquals(IrCapabilities.Unavailable(IrCapabilityFailure.SERVICE_UNAVAILABLE), result)
    }

    @Test
    fun `declared feature with a missing emitter is inconsistent`() {
        val result = probeIrCapabilities({ true }, { false }) {
            throw AssertionError("Unexpected range lookup")
        }

        assertEquals(IrCapabilities.Unavailable(IrCapabilityFailure.PLATFORM_ERROR), result)
    }

    @Test
    fun `emitter with valid carrier ranges preserves their endpoints`() {
        val result = probeIrCapabilities({ true }, { true }) {
            listOf(30_000..42_000, 56_000..56_000)
        }

        assertEquals(
            IrCapabilities.Ready(listOf(CarrierRange(30_000, 42_000), CarrierRange(56_000, 56_000))),
            result,
        )
    }

    @Test
    fun `missing or malformed ranges cannot report hardware ready`() {
        val invalidRanges = listOf(null, emptyList(), listOf(0..42_000), listOf(42_000..30_000))
        for (ranges in invalidRanges) {
            assertEquals(
                IrCapabilities.Unavailable(IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE),
                probeIrCapabilities({ true }, { true }) { ranges },
            )
        }
    }

    @Test
    fun `permission denial is recoverable`() {
        val result = probeIrCapabilities({ true }, { true }) { throw SecurityException() }

        assertEquals(IrCapabilities.Unavailable(IrCapabilityFailure.ACCESS_DENIED), result)
    }

    @Test
    fun `platform failure is recoverable`() {
        val result = probeIrCapabilities({ true }, { error("System service failed") }) { null }

        assertEquals(IrCapabilities.Unavailable(IrCapabilityFailure.PLATFORM_ERROR), result)
    }
}
