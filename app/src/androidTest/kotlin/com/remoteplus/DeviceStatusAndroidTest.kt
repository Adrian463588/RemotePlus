package com.remoteplus

import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceStatusAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun packagedRustLibraryProvidesExpectedAbi() {
        assertEquals(NativeBridgeStatus.Ready(1), NativeBridge.check())
    }

    @Test
    fun actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain() {
        assumeFalse(compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR))
        dismissStorageOnboardingIfShown()
        awaitText("IR Emitter unavailable", substring = true)
        compose.onNodeWithText("Settings").performClick()
        awaitText("Hardware & Native Engine Diagnostics")
        compose.onNodeWithText("No internal IR emitter detected", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Rust Native IR Engine Ready · JNI ABI v1").performScrollTo().assertIsDisplayed()
        val refresh = compose.onNodeWithText("Refresh Hardware Diagnostics").performScrollTo()
        val bounds = refresh.getUnclippedBoundsInRoot()
        with(compose.density) {
            val minimum = 48.dp.roundToPx()
            val height = (bounds.bottom - bounds.top).roundToPx()
            val width = (bounds.right - bounds.left).roundToPx()
            assertTrue(
                "Refresh target ${width}x${height}px, expected at least ${minimum}px in each direction",
                width >= minimum && height >= minimum,
            )
        }
        refresh.performClick()
    }

    @Test
    fun actualIrDeviceShowsPlatformCarrierRanges() {
        val activity = compose.activity
        assumeTrue(activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR))
        dismissStorageOnboardingIfShown()
        val manager = checkNotNull(activity.getSystemService(ConsumerIrManager::class.java))
        assertTrue("Android advertises IR but reports no emitter", manager.hasIrEmitter())
        val ranges = checkNotNull(manager.carrierFrequencies)
        assertTrue("Android did not report a carrier range", ranges.isNotEmpty())

        awaitText("IR Blaster Ready · Native Engine v1")
        compose.onNodeWithText("Settings").performClick()
        awaitText("Hardware & Native Engine Diagnostics")
        for (range in ranges) {
            val label = "${range.minFrequency}-${range.maxFrequency} Hz"
            compose.onNodeWithText(label, substring = true).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("Rust Native IR Engine Ready · JNI ABI v1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun timeoutRemainsVisibleWhileRetryWaitsForThePreviousCheck() {
        val timedOut = DeviceStatusUiState.Result(
            IrCapabilities.Unavailable(IrCapabilityFailure.TIMED_OUT),
            NativeBridgeStatus.Ready(1),
            previousWorkPending = true,
        )
        val status = mutableStateOf<DeviceStatusUiState>(timedOut)
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent { RemotePlusTheme { DeviceStatusScreen(status.value) {} } }
        }
        val activity = compose.activity
        compose.onNodeWithText(activity.getString(R.string.ir_timeout)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.refresh_wait)).performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { status.value = timedOut.copy(previousWorkPending = false) }
        compose.onNodeWithText(activity.getString(R.string.refresh)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.ir_timeout)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun statusScreenShowsCheckingPositiveRangesAndErrorWithRecovery() {
        val status = mutableStateOf<DeviceStatusUiState>(DeviceStatusUiState.Checking)
        var buttonClicks = 0
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme { DeviceStatusScreen(status.value) { buttonClicks++ } }
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.refreshing))
            .performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            status.value = DeviceStatusUiState.Result(
                IrCapabilities.Ready(listOf(CarrierRange(30000, 56000), CarrierRange(57000, 57000))),
                NativeBridgeStatus.Ready(1),
            )
        }
        compose.onNodeWithText(compose.activity.getString(R.string.ir_range, 30000, 56000))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.ir_single_frequency, 57000))
            .performScrollTo().assertIsDisplayed()

        compose.runOnIdle {
            status.value = DeviceStatusUiState.Result(
                IrCapabilities.Unavailable(IrCapabilityFailure.ACCESS_DENIED),
                NativeBridgeStatus.LibraryUnavailable,
            )
        }
        compose.onNodeWithText(compose.activity.getString(R.string.ir_error_access))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.engine_library_error))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.refresh)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, buttonClicks) }
    }

    private fun dismissStorageOnboardingIfShown() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isEmpty()
            }
        }
    }

    private fun awaitText(label: String, substring: Boolean = false) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }
}
