package com.remoteplus.feature.devices

import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrYuvDecoderTest {
    @Test
    fun unpacksPaddedRowStrideIncludingTruncatedLastRowPadding() {
        val width = 4
        val height = 3
        val rowStride = 6
        // 2 full padded rows (12 bytes) + 1 unpadded last row (4 bytes) = 16 bytes (< 6 * 3 = 18).
        val raw = byteArrayOf(
            10, 11, 12, 13, 99, 99,
            20, 21, 22, 23, 88, 88,
            30, 31, 32, 33,
        )
        val unpacked = unpackYPlaneToPackedLuminance(
            buffer = ByteBuffer.wrap(raw),
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = 1,
        )
        assertArrayEquals(
            byteArrayOf(
                10, 11, 12, 13,
                20, 21, 22, 23,
                30, 31, 32, 33,
            ),
            unpacked,
        )
    }

    @Test
    fun returnsNullGracefullyWhenBufferSmallerThanImage() {
        val tiny = ByteBuffer.wrap(byteArrayOf(1, 2, 3))
        assertNull(unpackYPlaneToPackedLuminance(tiny, width = 4, height = 2, rowStride = 4, pixelStride = 1))
    }
}
