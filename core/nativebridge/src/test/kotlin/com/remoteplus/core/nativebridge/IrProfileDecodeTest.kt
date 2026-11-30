package com.remoteplus.core.nativebridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IrProfileDecodeTest {
    @Test
    fun `decoded records preserve each signal name carrier and timings`() {
        val output = intArrayOf(2) + record("Power") + record("Vol_up", carrier = 40_000)
        val signals = checkNotNull(decodeIrProfileOutput(output))

        assertEquals(listOf("Power", "Vol_up"), signals.map { it.name })
        assertEquals(listOf(38_000, 40_000), signals.map { it.frame.carrierHz })
        assertArrayEquals(intArrayOf(9_000, 4_500, 560), signals.first().frame.copyTimingsUs())
    }

    @Test
    fun `malformed JNI output is rejected without a partial profile`() {
        val valid = intArrayOf(1) + record("Power")
        val malformed = listOf(
            intArrayOf(),
            intArrayOf(0),
            intArrayOf(257),
            valid.copyOf(valid.size - 1),
            valid + 0,
            intArrayOf(1, 38_000, Int.MAX_VALUE),
            intArrayOf(2) + record("Power") + record("power"),
            intArrayOf(1) + record(" Power"),
            intArrayOf(1) + record("Pöwer"),
            intArrayOf(1) + record("Power", carrier = 1_000_001),
            intArrayOf(1) + record("Power", pulses = intArrayOf(2_000_000)),
        )

        malformed.forEach { assertNull(decodeIrProfileOutput(it)) }
    }

    @Test
    fun `invalid input size is rejected before accessing JNI`() {
        assertEquals(IrProfileDecodeResult.Rejected, NativeBridge.decodeIrProfile(byteArrayOf()))
        assertEquals(IrProfileDecodeResult.Rejected, NativeBridge.decodeIrProfile(ByteArray(524_289)))
    }

    private fun record(
        name: String,
        carrier: Int = 38_000,
        pulses: IntArray = intArrayOf(9_000, 4_500, 560),
    ): IntArray = intArrayOf(carrier, name.length) + name.map(Char::code).toIntArray() + pulses.size + pulses
}
