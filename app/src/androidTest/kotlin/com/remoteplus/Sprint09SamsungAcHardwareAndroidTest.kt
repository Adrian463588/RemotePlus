package com.remoteplus

import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.AndroidIrTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device ARM64 JNI + ConsumerIrManager hardware verification for Sprint 09 Samsung AC recovery.
 * Note: transmit() succeeding only proves hardware IR emission without error, NOT physical AC response.
 */
@RunWith(AndroidJUnit4::class)
class Sprint09SamsungAcHardwareAndroidTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun arm64NativeBridgeEncodesSamsungAc21BytePowerAnd14ByteStateFrames() {
        assertEquals(NativeBridgeStatus.Ready(1), NativeBridge.check())

        val powerOn = NativeBridge.encodeAcState(
            AcProtocol.SAMSUNG_AC,
            DesiredAcState(
                deviceId = 0L,
                protocol = AcProtocol.SAMSUNG_AC,
                powerOn = true,
                temperatureC = 24,
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                trigger = AcCommandTrigger.POWER_ON,
            ),
        )
        assertTrue("Expected Ready for Samsung PowerOn, got $powerOn", powerOn is NativeEncodeResult.Ready)
        val onFrame = (powerOn as NativeEncodeResult.Ready).frame
        val onTimings = onFrame.copyTimingsUs()
        assertEquals(38_000, onFrame.carrierHz)
        assertEquals(349, onTimings.size)
        assertEquals(690, onTimings[0])
        assertEquals(17_844, onTimings[1])
        assertEquals(3_086, onTimings[2])
        assertEquals(8_864, onTimings[3])
        assertTrue(onTimings.all { it > 0 })
        val onDurationUs = onTimings.sumOf { it.toLong() }
        assertTrue("Duration $onDurationUs us exceeds 2s Android limit", onDurationUs < 2_000_000L)

        val powerOff = NativeBridge.encodeAcState(
            AcProtocol.SAMSUNG_AC,
            DesiredAcState(
                deviceId = 0L,
                protocol = AcProtocol.SAMSUNG_AC,
                powerOn = false,
                temperatureC = 24,
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                trigger = AcCommandTrigger.POWER_OFF,
            ),
        )
        assertTrue("Expected Ready for Samsung PowerOff, got $powerOff", powerOff is NativeEncodeResult.Ready)
        val offTimings = (powerOff as NativeEncodeResult.Ready).frame.copyTimingsUs()
        assertEquals(349, offTimings.size)
        assertTrue(offTimings.all { it > 0 })

        val state22 = NativeBridge.encodeAcState(
            AcProtocol.SAMSUNG_AC,
            DesiredAcState(
                deviceId = 0L,
                protocol = AcProtocol.SAMSUNG_AC,
                powerOn = true,
                temperatureC = 22,
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                trigger = AcCommandTrigger.FULL_STATE,
            ),
        )
        assertTrue("Expected Ready for Samsung FullState, got $state22", state22 is NativeEncodeResult.Ready)
        val stateTimings = (state22 as NativeEncodeResult.Ready).frame.copyTimingsUs()
        assertEquals(233, stateTimings.size)
        assertTrue(stateTimings.all { it > 0 })

        // Verify Samsung Indonesia OEM variants (Coolix x2, Kelvinator Dual, Midea 48-bit) on ARM64 JNI
        val coolix = NativeBridge.encodeAcState(
            AcProtocol.COOLIX_24BIT,
            DesiredAcState(0L, AcProtocol.COOLIX_24BIT, true, 24, AcMode.COOL, AcFanSpeed.AUTO, trigger = AcCommandTrigger.POWER_ON),
        ) as NativeEncodeResult.Ready
        val coolixTimings = coolix.frame.copyTimingsUs()
        assertEquals(199, coolixTimings.size)
        assertEquals(0xB2BF40, coolix.packetWord)
        assertTrue(coolixTimings.all { it > 0 })
        assertTrue(coolixTimings.sumOf { it.toLong() } < 2_000_000L)

        val kelvinator = NativeBridge.encodeAcState(
            AcProtocol.KELVINATOR_64,
            DesiredAcState(0L, AcProtocol.KELVINATOR_64, true, 24, AcMode.COOL, AcFanSpeed.AUTO, trigger = AcCommandTrigger.POWER_ON),
        ) as NativeEncodeResult.Ready
        val kelvTimings = kelvinator.frame.copyTimingsUs()
        assertEquals(279, kelvTimings.size)
        assertTrue(kelvTimings.all { it > 0 })

        val midea = NativeBridge.encodeAcState(
            AcProtocol.MIDEA_48,
            DesiredAcState(0L, AcProtocol.MIDEA_48, true, 24, AcMode.COOL, AcFanSpeed.AUTO, trigger = AcCommandTrigger.POWER_ON),
        ) as NativeEncodeResult.Ready
        val mideaTimings = midea.frame.copyTimingsUs()
        assertEquals(199, mideaTimings.size)
        assertTrue(mideaTimings.all { it > 0 })

        Log.i(
            TAG,
            "ARM64 JNI Samsung AC OK: on=${onTimings.size}p/${onDurationUs}us, off=${offTimings.size}p, state=${stateTimings.size}p, word=0x${powerOn.packetWord?.toString(16)}; OEM: coolix=${coolixTimings.size}p/0x${coolix.packetWord?.toString(16)}, kelv=${kelvTimings.size}p, midea=${mideaTimings.size}p",
        )
    }

    @Test
    fun consumerIrManagerTransmitsSamsungAc21BytePowerOnFrameOnHardware() {
        assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR))
        val irManager = checkNotNull(context.getSystemService(ConsumerIrManager::class.java))
        assertTrue("hasIrEmitter must be true on POCO X7 Pro", irManager.hasIrEmitter())
        val supports38k = irManager.carrierFrequencies?.any { 38_000 in it.minFrequency..it.maxFrequency } == true
        assertTrue("Device IR emitter must support 38 kHz", supports38k)

        val powerOn = NativeBridge.encodeAcState(
            AcProtocol.SAMSUNG_AC,
            DesiredAcState(
                deviceId = 0L,
                protocol = AcProtocol.SAMSUNG_AC,
                powerOn = true,
                temperatureC = 24,
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                trigger = AcCommandTrigger.POWER_ON,
            ),
        ) as NativeEncodeResult.Ready

        val transport = AndroidIrTransport(context)
        transport.transmit(powerOn.frame)
        Log.i(TAG, "Hardware IR transmit completed: 38000 Hz, ${powerOn.frame.copyTimingsUs().size} pulses (physical AC response requires human observation)")
    }

    companion object {
        private const val TAG = "Sprint09IrVerify"
    }
}
