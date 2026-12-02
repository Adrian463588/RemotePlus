package com.remoteplus

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.feature.assistant.AssistantScreen
import com.remoteplus.feature.assistant.AssistantUiState
import com.remoteplus.feature.energy.PlugDetailTab
import com.remoteplus.feature.energy.SmartPlugDetailScreen
import com.remoteplus.feature.energy.SmartPlugDetailUiState
import com.remoteplus.feature.remote.AcRemoteScreen
import com.remoteplus.feature.remote.AcRemoteUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint04UiRedesignAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeEliminatesDoubleInsetVoidAndUsesAddDeviceCta() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("My Smart Home ▾").fetchSemanticsNodes().isNotEmpty() }
        }
        val homeHeading = compose.onNodeWithText("My Smart Home ▾").assertIsDisplayed()
        val bounds = homeHeading.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Home title near top bar without double inset void, got top=${bounds.top}",
            bounds.top <= 140.dp,
        )
        assertTrue(
            "Misleading 'Add TV device' copy must be replaced with 'Add device'",
            compose.onAllNodesWithText("Add TV device").fetchSemanticsNodes().isEmpty(),
        )
        compose.onNodeWithText("Add device").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun acRemotePrimaryControlsFitWithinPortraitViewportWithoutScrolling() {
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
                        state = AcRemoteUiState.Ready(device = device, desired = desired),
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
        val rootBounds = compose.onRoot().getUnclippedBoundsInRoot()
        val backTarget = compose.onNodeWithContentDescription("Back to devices").assertIsDisplayed()
        val backBounds = backTarget.getUnclippedBoundsInRoot()
        assertTrue(
            "Back target must meet 48dp touch size",
            (backBounds.right - backBounds.left) >= 48.dp && (backBounds.bottom - backBounds.top) >= 48.dp,
        )

        listOf(
            "Decrease temperature",
            "Toggle AC power",
            "Increase temperature",
        ).forEach { desc ->
            val node = compose.onNodeWithContentDescription(desc).assertIsDisplayed()
            val b = node.getUnclippedBoundsInRoot()
            assertTrue(
                "Primary control '$desc' must meet 48dp touch target",
                (b.right - b.left) >= 48.dp && (b.bottom - b.top) >= 48.dp,
            )
            assertTrue(
                "Primary control '$desc' exceeded portrait viewport height ${rootBounds.bottom}",
                b.bottom <= rootBounds.bottom,
            )
        }

        listOf(
            "18°C",
            "Mode",
            "Fan",
            "Swing",
            "Eco",
            "More",
            "Ask Assistant",
        ).forEach { label ->
            val node = compose.onAllNodesWithText(label).onLast().assertIsDisplayed()
            val nodeBounds = node.getUnclippedBoundsInRoot()
            assertTrue(
                "Control '$label' bottom ${nodeBounds.bottom} exceeded portrait viewport height ${rootBounds.bottom}",
                nodeBounds.bottom <= rootBounds.bottom,
            )
        }
        assertTrue(
            "Protocol technical jargon must stay out of AC Remote screen",
            compose.onAllNodesWithText("28-bit", substring = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun smartPlugTabsFitWidthAndAssistantComposerStaysPinnedUnclipped() {
        val plug = SmartDevice(
            id = 99L,
            homeId = 1L,
            externalId = "plug-99",
            name = "PompaAir",
            room = "Living Room",
            brand = "Tuya",
            model = "Smart Plug",
            category = DeviceCategory.SMART_PUMP,
            transportType = TransportType.TUYA_LAN,
            protocolVersion = TuyaProtocolVersion.V3_3.wireTag,
            dpsProfile = TuyaDpsProfile.TUYA_PUMP_PLUG,
            ipAddress = "192.168.1.55",
            port = 6668,
            isHighRiskLoad = true,
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = true) {
                    SmartPlugDetailScreen(
                        state = SmartPlugDetailUiState(
                            isLoading = false,
                            device = plug,
                            selectedTab = PlugDetailTab.POWER,
                        ),
                        onBack = {},
                        onTogglePower = {},
                        onRefreshState = {},
                        onSelectPeriod = {},
                        onToggleAppChildLock = {},
                        onTogglePhysicalChildLock = {},
                        onSetCooldownSec = {},
                        onSelectRelayRestore = {},
                        onSelectLedMode = {},
                        onStartCountdown = {},
                        onSaveOvercharge = { _, _, _ -> },
                        onSaveOverload = {},
                        onExportCsv = {},
                        onOpenSchedule = {},
                    )
                }
            }
        }
        val rootBounds = compose.onRoot().getUnclippedBoundsInRoot()
        listOf("Power", "Timer", "Electricity", "Settings").forEach { tab ->
            val tabBounds = compose.onAllNodesWithText(tab).onFirst().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(
                "Tab '$tab' right ${tabBounds.right} clipped past root right ${rootBounds.right}",
                tabBounds.right <= rootBounds.right,
            )
        }

        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = true) {
                    AssistantScreen(
                        state = AssistantUiState(modelStatus = LocalModelStatus.NotImported),
                        onDraftChange = {},
                        onSendPrompt = {},
                        onQuickChipClick = {},
                        onSelectLanguage = {},
                        onPickModel = {},
                        onOpenHuggingFace = {},
                        onVoiceTap = {},
                        onOpenAppSettings = {},
                    )
                }
            }
        }
        val aiRoot = compose.onRoot().getUnclippedBoundsInRoot()
        listOf("ID", "EN").forEach { chip ->
            val b = compose.onNodeWithText(chip).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("Composer chip '$chip' clipped bottom=${b.bottom} vs root=${aiRoot.bottom}", b.bottom <= aiRoot.bottom)
        }
        val sendB = compose.onNodeWithContentDescription("Send").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Send button clipped bottom=${sendB.bottom} vs root=${aiRoot.bottom}", sendB.bottom <= aiRoot.bottom)
    }
}
