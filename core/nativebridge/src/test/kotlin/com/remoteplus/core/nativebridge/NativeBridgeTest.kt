package com.remoteplus.core.nativebridge

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeBridgeTest {
    @Test
    fun `compatible ABI is ready`() {
        assertEquals(NativeBridgeStatus.Ready(1), checkNativeBridge({}, { 1 }))
    }

    @Test
    fun `mismatched ABI reports the version returned by native code`() {
        assertEquals(NativeBridgeStatus.IncompatibleAbi(2), checkNativeBridge({}, { 2 }))
    }

    @Test
    fun `missing library skips the native method`() {
        val result = checkNativeBridge({ throw UnsatisfiedLinkError() }) {
            error("Unexpected native call")
        }

        assertEquals(NativeBridgeStatus.LibraryUnavailable, result)
    }

    @Test
    fun `missing native method reports a missing symbol`() {
        assertEquals(
            NativeBridgeStatus.SymbolUnavailable,
            checkNativeBridge({}, { throw UnsatisfiedLinkError() }),
        )
    }

    @Test
    fun `security rejection when loading the library is recoverable`() {
        val result = checkNativeBridge({ throw SecurityException() }) {
            error("Unexpected native call")
        }

        assertEquals(NativeBridgeStatus.AccessDenied, result)
    }

    @Test
    fun `tuya crc32 and frame validation return null gracefully when native library unavailable`() {
        assertEquals(null, tuyaCrc32With(byteArrayOf(1, 2), { throw UnsatisfiedLinkError() }, { 1 }, { 0 }))
        assertEquals(
            Tuya55aaHeader(7, 10, 0, 20, 12),
            validateTuya55aaFrameWith(byteArrayOf(1), {}, { 1 }, { intArrayOf(7, 10, 0, 20, 12) }),
        )
    }
}
