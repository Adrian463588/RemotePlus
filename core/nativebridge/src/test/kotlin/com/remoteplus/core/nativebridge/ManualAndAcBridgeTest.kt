package com.remoteplus.core.nativebridge

import com.remoteplus.core.model.AcAirflowDirection
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.ManualProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualAndAcBridgeTest {
    @Test
    fun `unpacks space-containing Flipper signal names and rejects surrounding whitespace`() {
        val label = "Play / Pause"
        val validPacked = IntArray(4 + label.length + 3).apply {
            this[0] = 1
            this[1] = 38_000
            this[2] = label.length
            label.forEachIndexed { idx, ch -> this[3 + idx] = ch.code }
            this[3 + label.length] = 3
            this[4 + label.length] = 9_000
            this[5 + label.length] = 4_500
            this[6 + label.length] = 560
        }
        val decoded = decodeIrProfileOutput(validPacked)
        assertEquals(1, decoded?.size)
        assertEquals("Play / Pause", decoded?.first()?.name)

        val leadingSpace = " Power"
        val badPacked = IntArray(4 + leadingSpace.length + 1).apply {
            this[0] = 1
            this[1] = 38_000
            this[2] = leadingSpace.length
            leadingSpace.forEachIndexed { idx, ch -> this[3 + idx] = ch.code }
            this[3 + leadingSpace.length] = 1
            this[4 + leadingSpace.length] = 560
        }
        assertEquals(null, decodeIrProfileOutput(badPacked))
    }

    @Test
    fun `encodeManualSignalWith validates bridge state and packed timings`() {
        val result = encodeManualSignalWith(
            protocol = ManualProtocol.SAMSUNG32,
            carrierHz = 38_000,
            address = 0x07,
            command = 0x02,
            rawTimingsUs = intArrayOf(),
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { proto, carrier, _, _, _ ->
                assertEquals(ManualProtocol.SAMSUNG32.nativeId, proto)
                intArrayOf(carrier, 3, 4_480, 4_480, 560)
            },
        )
        assertTrue(result is NativeEncodeResult.Ready)
        val ready = result as NativeEncodeResult.Ready
        assertEquals(38_000, ready.frame.carrierHz)
        assertEquals(listOf(4_480, 4_480, 560), ready.frame.copyTimingsUs().toList())
    }

    @Test
    fun `encodeAcStateWith unpacks packet word and timings or rejects invalid outputs`() {
        val valid = encodeAcStateWith(
            protocol = AcProtocol.LG_28BIT,
            state = DesiredAcState(deviceId = 1L, powerOn = true, temperatureC = 24, mode = AcMode.COOL, fanSpeed = AcFanSpeed.MEDIUM),
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { _, _, _, _, _, _ ->
                intArrayOf(38_000, 0x880_092B, 3, 8_500, 4_250, 550)
            },
        )
        assertTrue(valid is NativeEncodeResult.Ready)
        assertEquals(0x880_092B, (valid as NativeEncodeResult.Ready).packetWord)

        val corrupted = encodeAcStateWith(
            protocol = AcProtocol.LG_28BIT,
            state = DesiredAcState(deviceId = 1L),
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { _, _, _, _, _, _ -> intArrayOf(38_000, 0) },
        )
        assertEquals(NativeEncodeResult.Rejected, corrupted)

        var capturedFlags = -1
        var capturedTrigger = -1
        val v2 = encodeAcStateV2With(
            protocol = AcProtocol.DAIKIN_ARC,
            state = DesiredAcState(
                deviceId = 2L,
                protocol = AcProtocol.DAIKIN_ARC,
                powerOn = true,
                temperatureC = 22,
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.HIGH,
                swing = true,
                horizontalSwing = true,
                airflowDirection = AcAirflowDirection.MID,
                timerMinutes = 90,
                sleepMode = false,
                turboMode = true,
                ecoMode = false,
                quietMode = false,
                displayLedOn = false,
                trigger = AcCommandTrigger.TURBO,
            ),
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { proto, _, _, _, _, flags, airflow, timer, trigger ->
                assertEquals(AcProtocol.DAIKIN_ARC.nativeId, proto)
                assertEquals(AcAirflowDirection.MID.nativeId, airflow)
                assertEquals(90, timer)
                capturedFlags = flags
                capturedTrigger = trigger
                intArrayOf(38_000, 0x11DA2700, 3, 3_650, 1_623, 428)
            },
        )
        assertTrue(v2 is NativeEncodeResult.Ready)
        assertEquals((1 shl 0) or (1 shl 1) or (1 shl 3), capturedFlags)
        assertEquals(AcCommandTrigger.TURBO.nativeId, capturedTrigger)
    }

    @Test
    fun `encodeProntoHexWith unpacks Pronto carrier and timings cleanly`() {
        val rejected = encodeProntoHexWith(
            pronto = "   ",
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { error("Should reject blank input") },
        )
        assertEquals(NativeEncodeResult.Rejected, rejected)

        val encoded = encodeProntoHexWith(
            pronto = "0000 006D 0002 0000 0010 0010 0010 0020",
            loadLibrary = {},
            readAbiVersion = { 1 },
            encodeNative = { utf8 ->
                assertTrue(utf8.decodeToString().startsWith("0000"))
                intArrayOf(38_000, 4, 418, 418, 418, 836)
            },
        )
        assertTrue(encoded is NativeEncodeResult.Ready)
        val frame = (encoded as NativeEncodeResult.Ready).frame
        assertEquals(38_000, frame.carrierHz)
        assertEquals(listOf(418, 418, 418, 836), frame.copyTimingsUs().toList())
    }
}
