package com.remoteplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint05FixesAndPermissionsAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun dismissOnboardingIfShown() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Home").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun storageOnboardingAndStrictBrandPairingAndDiscoveryControlsRenderWithoutCrash() {
        dismissOnboardingIfShown()

        // 1. Add Device -> Infrared -> Air Conditioner -> LG strict brand pairing
        compose.onNodeWithText("+ Add").performClick()
        compose.onNodeWithText("Add Device").performClick()
        compose.onNodeWithText("Air Conditioner").performScrollTo().performClick()
        compose.onAllNodesWithText("LG", substring = true).onFirst().performScrollTo().performClick()
        compose.onAllNodesWithText("Dual Inverter Split AC", substring = true).onFirst().performScrollTo().performClick()

        // Pair screen must enforce single stepper without duplicate Previous profile / Try next profile row
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Profile 1 of", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "Duplicate 'Previous profile' button must be removed",
            compose.onAllNodesWithText("Previous profile").fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            "Duplicate 'Try next profile' button must be removed",
            compose.onAllNodesWithText("Try next profile").fetchSemanticsNodes().isEmpty(),
        )

        // 2. Back to Add Device -> Wi-Fi / LAN -> Verify Bluetooth & Wi-Fi scan controls + Scan QR
        compose.onNodeWithText("Cancel pairing").performScrollTo().performClick()
        compose.onNodeWithText("Wi-Fi / LAN").performClick()
        compose.onNodeWithText("Scan Local Network").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Bluetooth Discovery").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Scan QR").performClick()
        compose.onNodeWithText("Enable Camera Scanner").performScrollTo().assertIsDisplayed()
    }
}
