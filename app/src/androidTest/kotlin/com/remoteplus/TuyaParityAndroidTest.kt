package com.remoteplus

import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TuyaParityAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tuyaDashboardMenuQrProvisioningFourTabPlugAndAutomationTemplatesEndToEnd() {
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(compose.activity, android.Manifest.permission.CAMERA),
        )
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(compose.activity, android.Manifest.permission.RECORD_AUDIO),
        )
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Favorites").fetchSemanticsNodes().isNotEmpty() }
        }

        // 1. Home dashboard tabs, honest Indoor Environment empty state, Local AI bar, and 5-item + Add menu
        compose.onNodeWithText("Favorites").assertIsDisplayed()
        compose.onNodeWithText("All").assertIsDisplayed()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()
        compose.onNodeWithText("No local sensor paired").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ask Local AI").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("+ Add").performScrollTo().performClick()
        compose.onNodeWithText("Add Device").assertIsDisplayed()
        compose.onNodeWithText("Create Automation").assertIsDisplayed()
        compose.onNodeWithText("Create Tap-to-Run").assertIsDisplayed()
        compose.onNodeWithText("Add Card").assertIsDisplayed()
        compose.onNodeWithText("Scan QR Code").assertIsDisplayed()

        // 2. Customize Dashboard Cards dialog
        compose.onNodeWithText("Add Card").performClick()
        compose.onNodeWithText("Customize Dashboard Cards").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()

        // 3. Open Scan QR Code via + Add without requesting CAMERA at screen arrival
        compose.onNodeWithText("+ Add").performScrollTo().performClick()
        compose.onNodeWithText("Scan QR Code").performClick()
        compose.onNodeWithText("Offline QR Device Provisioning").assertIsDisplayed()
        compose.onNodeWithText("Enable Camera Scanner").performScrollTo().assertIsDisplayed()
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(compose.activity, android.Manifest.permission.CAMERA),
        )

        // 4. Verify Matter MT: rejection, public IP rejection, and valid local Pump provisioning
        val qrInput = compose.onNodeWithText("Paste / Enter QR Payload (remoteplus://pair?... or JSON)")
        fun parsePayloadAndDismiss(payload: String, dismissAfter: Boolean = true) {
            qrInput.performScrollTo()
            qrInput.performTextReplacement(payload)
            qrInput.performImeAction()
            compose.waitUntil(3_000) {
                ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) != true
            }
            compose.onNodeWithText("Parse QR Payload").performScrollTo().performClick()
            if (dismissAfter) {
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("Dismiss").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("Dismiss").performScrollTo().performClick()
            }
        }
        parsePayloadAndDismiss("MT:Y.K9042C00KA0648G00")
        parsePayloadAndDismiss("remoteplus://pair?ip=8.8.8.8&deviceId=pub1&localKey=0123456789abcdef&name=PublicPlug")
        parsePayloadAndDismiss(
            "remoteplus://pair?ip=192.168.1.55&deviceId=pump01&localKey=0123456789abcdef&name=Pompa%20Sumur&category=SMART_PUMP",
            dismissAfter = false,
        )
        compose.onNodeWithText("Manual Smart Device Setup").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save Locally").performScrollTo().performClick()
        compose.waitForIdle()

        // 5. Inspect saved Smart Pump on Home -> open 4-tab SmartPlugDetailScreen -> clean up
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pompa Sumur").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Pompa Sumur").onFirst().performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Pompa Sumur").onFirst().performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Turn ON").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Power").onFirst().performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Timer").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Electricity").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Settings").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Timer").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Astronomical").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Astronomical").performScrollTo().performClick()
        compose.onNodeWithText("Save Astronomical").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Electricity").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("< Prev").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("< Prev").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Next >").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Operation Monitoring").performScrollTo().performClick()
        compose.onNodeWithText("24h Operation Monitoring").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Clear Power Data").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Clear Power Data").performScrollTo().performClick()
        compose.onNodeWithText("Clear Power Data?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Pompa Sumur").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Remove").fetchSemanticsNodes().also {
            assertEquals("Home IoT cards must not show inline Remove clutter", 0, it.size)
        }
        compose.onAllNodesWithText("More actions").let { _ -> }
        compose.onNodeWithContentDescription("More actions").performScrollTo().performClick()
        compose.onAllNodesWithText("Remove").onFirst().performClick()
        compose.onNodeWithText("Remove Pompa Sumur?").assertIsDisplayed()
        compose.onAllNodesWithText("Remove").onLast().performClick()
        compose.waitForIdle()

        // 6. Energy Dashboard historical navigation
        compose.onNodeWithText("Energy").performClick()
        compose.onNodeWithText("< Prev").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Next >").performScrollTo().assertIsDisplayed()

        // 7. Smart Hub Recommended Local Templates -> Automation Editor IF/Conditions/THEN
        compose.onNodeWithText("Smart").performClick()
        compose.onNodeWithText("Recommended Local Templates").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Use").onFirst().performScrollTo().performClick()
        compose.onNodeWithText("New Automation").assertIsDisplayed()
        compose.onNodeWithText("1. IF Trigger").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2. Conditions (Optional)").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("3. THEN Actions", substring = true).onFirst().performScrollTo().assertIsDisplayed()
    }
}
