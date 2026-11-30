package com.remoteplus

import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint03EndToEndAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun noStartupMicrophonePermissionAndFiveTabSmartHomeNavigationEndToEnd() {
        // UX-01 / PRIV-01: RECORD_AUDIO & CAMERA must never be granted or prompted automatically on cold startup.
        val initialMic = ContextCompat.checkSelfPermission(
            compose.activity,
            android.Manifest.permission.RECORD_AUDIO,
        )
        assertTrue(initialMic == PackageManager.PERMISSION_DENIED)
        val initialCam = ContextCompat.checkSelfPermission(
            compose.activity,
            android.Manifest.permission.CAMERA,
        )
        assertTrue(initialCam == PackageManager.PERMISSION_DENIED)

        // Skip first-launch Storage Onboarding cleanly to test the 5 main tabs
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Energy").fetchSemanticsNodes().isNotEmpty() }
        }

        // 1. Navigate to Energy tab & verify local Energy Monitor dashboard
        compose.onNodeWithText("Energy").performClick()
        compose.onNodeWithText("Energy Monitor").assertIsDisplayed()
        compose.onNodeWithText("Refresh Meters").performScrollTo().assertIsDisplayed()

        // 2. Navigate to Smart tab & verify Automation + Tap-to-Run hub
        compose.onNodeWithText("Smart").performClick()
        compose.onNodeWithText("Smart Automation").assertIsDisplayed()
        compose.onNodeWithText("+ Automation").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("+ Tap-to-Run").performScrollTo().assertIsDisplayed()

        // 3. Navigate to AI tab & verify one-click download onboarding without bundled weights
        compose.onNodeWithText("AI").performClick()
        compose.onNodeWithText("Local Assistant").assertIsDisplayed()
        compose.onNodeWithText("AI model not ready").assertIsDisplayed()
        compose.onNodeWithText("Download AI Model").assertIsDisplayed()

        // 4. Navigate to Settings tab & verify Storage, Local AI SAF, Child Lock PIN, GPL notices & Manual IR Lab launch
        compose.onNodeWithText("Settings").performClick()
        compose.onAllNodesWithText("Settings").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Workspace folder").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Child Lock Security").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open-source licenses & notices").performScrollTo().performClick()
        compose.onNodeWithText("Close").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()

        // 5. Launch Manual IR Lab from Settings -> inspect honest wavelength + USB gate + Samsung32
        compose.onNodeWithText("Open Manual IR Lab").performScrollTo().performClick()
        compose.onNodeWithText("Manual IR Lab").assertIsDisplayed()
        compose.onNodeWithText("Optical wavelength: Not measured or configurable via Android APIs.")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Advanced").performScrollTo().performClick()
        compose.onNodeWithText("Encoded Waveform Preview").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Samsung32").performScrollTo().performClick()
        compose.onNodeWithText("Unsupported on current hardware — no verified USB IR capture adapter attached.")
            .performScrollTo()
            .assertIsDisplayed()
        val irLabBack = compose.activity.getString(com.remoteplus.feature.devices.R.string.ir_lab_back)
        compose.onNodeWithContentDescription(irLabBack).performClick()

        // 6. Navigate back to Home -> + Add -> Add Device -> verify Wi-Fi / LAN & IR + Manual IR Lab CTA
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Home").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("+ Add").performClick()
        compose.onNodeWithText("Add Device").performClick()
        compose.onNodeWithText("Wi-Fi / LAN").performClick()
        compose.onNodeWithText("Scan Local Network").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Infrared").performClick()
        compose.onNodeWithText("Open Manual IR Lab").performScrollTo().assertIsDisplayed()
        val addBack = compose.activity.getString(com.remoteplus.feature.devices.R.string.add_back)
        compose.onNodeWithContentDescription(addBack).performClick()

        // 7. Open Smart Automation -> New Automation Editor & verify multi-device / group rule screen
        compose.onNodeWithText("Smart").performClick()
        compose.onNodeWithText("+ Automation").performScrollTo().performClick()
        compose.onNodeWithText("New Automation").assertIsDisplayed()
        compose.onNodeWithText("Save Automation Rule").performScrollTo().assertIsDisplayed()
    }
}
