package com.remoteplus

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.feature.remote.RemoteSessionReceipt
import com.remoteplus.feature.remote.TvRemoteScreen
import com.remoteplus.feature.remote.TvRemoteUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TvPairingAndRemoteAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun packagedRustJniDecodesBothBundledTvProfilesAndRejectsMalformedBytes() {
        val catalog = BundledTvCatalog(compose.activity)
        val ce = catalog.loadProfile("tv-continental-edison-celd55sqldv24b6")
        assertTrue(ce is TvProfileLoadResult.Ready)
        val ceProfile = (ce as TvProfileLoadResult.Ready).profile
        assertEquals(24, ceProfile.signals.size)
        assertEquals(38_000, ceProfile.findSignal(TvAction.POWER)?.frame?.carrierHz)
        assertEquals(67, ceProfile.findSignal(TvAction.POWER)?.frame?.copyTimingsUs()?.size)

        val sanyo = catalog.loadProfile("tv-sanyo-ds32224")
        assertTrue(sanyo is TvProfileLoadResult.Ready)
        val sanyoProfile = (sanyo as TvProfileLoadResult.Ready).profile
        assertEquals(24, sanyoProfile.signals.size)
        assertEquals(38_000, sanyoProfile.findSignal(TvAction.POWER)?.frame?.carrierHz)

        val rejected = NativeBridge.decodeIrProfile("Filetype: Invalid\nVersion: 1\n".toByteArray())
        assertEquals(IrProfileDecodeResult.Rejected, rejected)
    }

    @Test
    fun addAndPairFlowSearchesOfflineAndBlocksSavingWithoutIrConfirmation() {
        val activity = compose.activity
        val addButtonText = activity.getString(com.remoteplus.feature.devices.R.string.devices_add_tv)
        val searchHint = activity.getString(com.remoteplus.feature.devices.R.string.add_search_hint)
        val testPowerLabel = activity.getString(com.remoteplus.feature.devices.R.string.pair_test_power)
        val noEmitterTitle = activity.getString(com.remoteplus.core.remote.R.string.receipt_no_emitter_title)
        val saveLabel = activity.getString(com.remoteplus.feature.devices.R.string.pair_save)

        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
        }
        awaitText(addButtonText)
        compose.onNodeWithText(addButtonText).performScrollTo().performClick()

        awaitText(searchHint)
        compose.onNodeWithText(searchHint).performTextInput("Sanyo")
        compose.onNodeWithText("Sanyo · DS32224").performScrollTo().performClick()

        awaitText(testPowerLabel)
        val testPowerNode = compose.onNodeWithText(testPowerLabel).performScrollTo()
        val bounds = testPowerNode.getUnclippedBoundsInRoot()
        with(compose.density) {
            assertTrue((bounds.bottom - bounds.top).roundToPx() >= 48.dp.roundToPx())
        }
        val hasIr = activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CONSUMER_IR)
        testPowerNode.performClick()

        if (hasIr) {
            val confirmHeading = activity.getString(com.remoteplus.feature.devices.R.string.pair_confirm_heading)
            awaitText(confirmHeading)
            compose.onNodeWithText(confirmHeading).performScrollTo().assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText(saveLabel).fetchSemanticsNodes().isEmpty())
        } else {
            awaitText(noEmitterTitle)
            compose.onNodeWithText(noEmitterTitle).performScrollTo().assertIsDisplayed()
            assertTrue(compose.onAllNodesWithText(saveLabel).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun savedRemoteShowsOnlyProfileSupportedKeysAndSentUnverifiedReceipt() {
        val sample = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        val entry = BundledTvCatalog.STARTER_ENTRIES.last()
        val sentSignals = mutableListOf<String>()
        val sanyoLikeProfile = TvProfile(
            entry = entry,
            signals = listOf(
                TvSignal("Power", TvAction.POWER, sample),
                TvSignal("Input", TvAction.INPUT, sample),
                TvSignal("Mute", TvAction.MUTE, sample),
                TvSignal("Vol_up", TvAction.VOL_UP, sample),
                TvSignal("1", TvAction.DIGIT_1, sample),
            ),
        )

        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = true) {
                    TvRemoteScreen(
                        state = TvRemoteUiState.Ready(
                            device = PairedDevice(
                                id = 1L,
                                pairingId = "p1",
                                profileId = entry.id,
                                brand = entry.brand,
                                model = entry.model,
                                name = "Bedroom TV",
                                room = "Bedroom",
                                createdAtEpochMs = 1L,
                            ),
                            profile = sanyoLikeProfile,
                            lastReceipt = RemoteSessionReceipt("Power", IrSendReceipt.SENT_UNVERIFIED),
                        ),
                        onBack = {},
                        onSendSignal = { sentSignals.add(it.name) },
                    )
                }
            }
        }

        val activity = compose.activity
        val powerLabel = activity.getString(com.remoteplus.feature.remote.R.string.key_power)
        val okLabel = activity.getString(com.remoteplus.feature.remote.R.string.key_ok)
        val receiptDetail = activity.getString(com.remoteplus.core.remote.R.string.receipt_sent_unverified_detail)

        compose.onNodeWithText(receiptDetail).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(powerLabel).performScrollTo().performClick()
        assertTrue(compose.onAllNodesWithText(okLabel).fetchSemanticsNodes().isEmpty())
        compose.runOnIdle { assertEquals(listOf("Power"), sentSignals) }
    }

    private fun awaitText(label: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }
}
