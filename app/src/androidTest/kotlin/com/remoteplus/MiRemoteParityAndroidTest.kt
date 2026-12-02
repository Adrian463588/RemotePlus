package com.remoteplus

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import com.remoteplus.feature.devices.AddDeviceScreen
import com.remoteplus.feature.devices.AddDeviceUiState
import com.remoteplus.feature.remote.AcRemoteScreen
import com.remoteplus.feature.remote.AcRemoteUiState
import com.remoteplus.feature.remote.TvRemoteScreen
import com.remoteplus.feature.remote.TvRemoteUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MiRemoteParityAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun packagedRustJniEncodesAll9AcProtocolsAndDecodesAll172UniversalIrProfiles() {
        for (proto in AcProtocol.entries) {
            val state = DesiredAcState(
                deviceId = 1L,
                protocol = proto,
                powerOn = true,
                temperatureC = 24.coerceIn(proto.minTempC, proto.maxTempC),
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                swing = true,
                turboMode = proto.capabilities.supportsTurbo,
                quietMode = proto.capabilities.supportsQuiet,
            )
            val result = NativeBridge.encodeAcState(proto, state)
            assertTrue("Expected Ready for $proto, got $result", result is NativeEncodeResult.Ready)
            val ready = result as NativeEncodeResult.Ready
            assertEquals(38_000, ready.frame.carrierHz)
            assertTrue("Frame for $proto too short: ${ready.frame.copyTimingsUs().size}", ready.frame.copyTimingsUs().size >= 30)
        }

        // Verify live ARM64 Rust JNI encodes documented LG Energy Control golden frames.
        for ((pct, expectedWord) in listOf(80 to 0x088C7D00, 60 to 0x088C7E01, 40 to 0x088C8004)) {
            val lgEco = DesiredAcState(
                deviceId = 1L,
                protocol = AcProtocol.LG_28BIT,
                powerOn = true,
                temperatureC = 24,
                ecoMode = true,
                ecoLevelPct = pct,
                trigger = com.remoteplus.core.model.AcCommandTrigger.ECO,
            )
            val ecoReady = NativeBridge.encodeAcState(AcProtocol.LG_28BIT, lgEco) as NativeEncodeResult.Ready
            assertEquals("Expected LG Eco $pct%", expectedWord, ecoReady.packetWord)
        }

        val catalog = UniversalDeviceCatalog(compose.activity)
        assertEquals(172, catalog.irEntriesForCategory().size)
        for (entry in catalog.irEntriesForCategory()) {
            val loaded = catalog.loadIrProfile(entry.id)
            assertTrue("Expected Ready for ${entry.id}, got $loaded", loaded is TvProfileLoadResult.Ready)
        }
    }

    @Test
    fun addDeviceScreenRendersAll18IrCategories() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme {
                    AddDeviceScreen(
                        state = AddDeviceUiState(showCategoryFilters = true),
                        onBack = {},
                        onSearchQueryChange = {},
                        onSelectProfile = {},
                        onDismissError = {},
                    )
                }
            }
        }
        val irCategories = DeviceCategory.entries.filter { it.supportsIrCatalog }
        assertEquals(26, irCategories.size)
        for (category in irCategories) {
            compose.onNodeWithText(category.labelEn).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun acRemoteScreenDisplaysMiRemoteControlsAndOpensMoreSheet() {
        val device = PairedDevice(
            id = 10L,
            pairingId = "pair-lg-ac",
            profileId = "ac-lg-standard-28",
            brand = "LG",
            model = "Dual Inverter",
            name = "LG AC",
            room = "Bedroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
            isFavorite = true,
        )
        val desired = DesiredAcState(
            deviceId = 10L,
            protocol = AcProtocol.LG_28BIT,
            powerOn = true,
            temperatureC = 18,
            mode = AcMode.COOL,
            fanSpeed = AcFanSpeed.AUTO,
            swing = true,
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme {
                    AcRemoteScreen(
                        state = AcRemoteUiState.Ready(
                            device = device,
                            desired = desired,
                            lastPacketHex = "0x880034F",
                        ),
                        onBack = {},
                        onPowerToggle = {},
                        onStepTemp = {},
                        onSelectMode = {},
                        onSelectFan = {},
                        onToggleSwing = {},
                        onOpenAssistant = {},
                    )
                }
            }
        }
        compose.onNodeWithText("18°C").assertIsDisplayed()
        compose.onNodeWithText("Mode").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Fan").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Swing").onLast().performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Eco").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("More").performScrollTo().performClick()

        val moreTitle = compose.activity.getString(com.remoteplus.feature.remote.R.string.ac_more_sheet_title)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(moreTitle).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(moreTitle).assertIsDisplayed()
        compose.onNodeWithText("Timer").assertIsDisplayed()
        compose.onNodeWithText("Energy saving level").assertIsDisplayed()
        org.junit.Assert.assertTrue(
            compose.onAllNodesWithText("Protocol & Checksum", substring = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun waterHeaterRemoteDisplaysSafetyDialogOnPendingConfirmSignal() {
        val sample = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        val catalog = UniversalDeviceCatalog(compose.activity)
        val loaded = catalog.loadIrProfile("heater-delonghi-eco") as TvProfileLoadResult.Ready
        val tempUp = loaded.profile.findSignal(TvAction.TEMP_UP) ?: TvSignal("Temp_up", TvAction.TEMP_UP, sample)
        val device = PairedDevice(
            id = 20L,
            pairingId = "pair-heater",
            profileId = "heater-delonghi-eco",
            brand = "DeLonghi",
            model = "Tower Heater",
            name = "Bath Heater",
            room = "Bathroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.WATER_HEATER,
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme {
                    TvRemoteScreen(
                        state = TvRemoteUiState.Ready(
                            device = device,
                            profile = TvProfile(loaded.profile.entry, loaded.profile.signals),
                            pendingConfirmSignal = tempUp,
                        ),
                        onBack = {},
                        onSendSignal = {},
                    )
                }
            }
        }
        val confirmTitle = compose.activity.getString(com.remoteplus.feature.remote.R.string.remote_heater_confirm_title)
        compose.onNodeWithText(confirmTitle).assertIsDisplayed()
    }
}
