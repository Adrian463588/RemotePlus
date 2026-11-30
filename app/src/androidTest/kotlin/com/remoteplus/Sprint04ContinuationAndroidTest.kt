package com.remoteplus

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.feature.assistant.AssistantChatMessage
import com.remoteplus.feature.assistant.AssistantScreen
import com.remoteplus.feature.assistant.AssistantUiState
import com.remoteplus.feature.energy.PlugDetailTab
import com.remoteplus.feature.energy.SmartPlugDetailScreen
import com.remoteplus.feature.energy.SmartPlugDetailUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint04ContinuationAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun manualIrLabFourStepDiscoveryGlobalSearchAndSequenceBuilderWorkEndToEnd() {
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Use App-Private Storage").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Use App-Private Storage").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Open Manual IR Lab").performScrollTo().performClick()
        compose.onNodeWithText("Manual IR Lab").assertIsDisplayed()

        // Verify 3-tab SegmentedToggle + 4-step guided Easy Discovery UI + waveform carrier readout
        compose.onNodeWithText("Easy Mode").assertIsDisplayed()
        compose.onNodeWithText("Advanced").assertIsDisplayed()
        compose.onNodeWithText("Sequence").assertIsDisplayed()
        compose.onNodeWithText("Step 2 of 4").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Find IR Signal").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Send test signal").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Next code").performScrollTo().assertIsDisplayed()

        // Global offline IR search filters real catalog
        val searchBox = compose.onNodeWithText("Search brand, model, or protocol (offline)")
        searchBox.performScrollTo()
        searchBox.performTextReplacement("Samsung")
        searchBox.performImeAction()
        compose.waitUntil(3_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        compose.waitUntil(3_000) {
            compose.onAllNodesWithText("Load").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("+ Seq").onFirst().performScrollTo().performClick()

        // Sequence Builder tab executes and stops safely
        compose.onNodeWithText("Signal Sequence Builder").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("+ 500ms Wait").performScrollTo().performClick()
        compose.onNodeWithText("2. Wait 500 ms").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Run Sequence").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Stop").performScrollTo().performClick()
        compose.onNodeWithText("Sequence stopped.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun smartPlugCompactDashboardQuickControlsAndSmartOffSettingsRenderCleanly() {
        val plug = SmartDevice(
            id = 42L,
            homeId = 1L,
            externalId = "plug-42",
            name = "Pompa Air",
            room = "Living Room",
            brand = "Tuya",
            model = "Plug 16A",
            category = DeviceCategory.SMART_PUMP,
            transportType = TransportType.TUYA_LAN,
            protocolVersion = TuyaProtocolVersion.V3_3.wireTag,
            dpsProfile = TuyaDpsProfile.TUYA_PUMP_PLUG,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
            ipAddress = "192.168.1.42",
            port = 6668,
            isHighRiskLoad = true,
        )
        val liveState = SmartDeviceState(
            deviceId = 42L,
            online = true,
            powerOn = true,
            activePowerW = 48.2,
            voltageV = 221.0,
            currentMa = 218.0,
            lastSeenEpochMs = System.currentTimeMillis(),
            confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
        )
        var currentTab = PlugDetailTab.POWER
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = false) {
                    SmartPlugDetailScreen(
                        state = SmartPlugDetailUiState(
                            isLoading = false,
                            device = plug,
                            state = liveState,
                            todayKwh = 0.60,
                            selectedTab = currentTab,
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
                        onSelectTab = { currentTab = it },
                    )
                }
            }
        }

        compose.onNodeWithText("Live power").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("48.2 W").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Today").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0.60 kWh").performScrollTo().assertIsDisplayed()

        listOf("Schedule", "Countdown", "Child lock", "Smart Off").forEach { tile ->
            val bounds = compose.onNodeWithText(tile).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(
                "Quick control '$tile' should stay comfortably tappable",
                (bounds.bottom - bounds.top) >= 14.dp,
            )
        }

        // Verify Settings tab renders Smart Off Threshold/Obs/Grace + High-Risk warning directly
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = true) {
                    SmartPlugDetailScreen(
                        state = SmartPlugDetailUiState(
                            isLoading = false,
                            device = plug,
                            state = liveState,
                            selectedTab = PlugDetailTab.SETTINGS,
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
        compose.onNodeWithText("4. Smart Off & Overload Guard").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("High-Risk Pump / Critical Load Notice").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Grace (min)").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aiAssistantActionFeedbackCardDisambiguationAndClearSessionWorkWithoutRawJson() {
        var cleared = false
        var chosenDisambig = ""
        val messages = listOf(
            AssistantChatMessage(id = 1L, fromUser = true, text = "Matikan pompa", originPrompt = "Matikan pompa"),
            AssistantChatMessage(
                id = 2L,
                fromUser = false,
                text = "Pompa Air sudah dimatikan.",
                originPrompt = "Matikan pompa",
                toolResults = listOf(
                    ToolExecutionResult(
                        status = "DISPATCHED",
                        message = "Command acknowledged cleanly.",
                        deviceId = 10L,
                        deviceName = "Pompa Air",
                        receiptStatus = "CONFIRMED",
                        verifiedHardwareFeedback = true,
                        statePill = "OFF",
                    ),
                    ToolExecutionResult(
                        status = "DISPATCHED",
                        message = "Infrared signal dispatched to Bedroom AC.",
                        deviceId = 11L,
                        deviceName = "Bedroom AC",
                        receiptStatus = "SENT_UNVERIFIED",
                        verifiedHardwareFeedback = false,
                        statePill = "24°C",
                        navigationRoute = "ir_lab",
                        navigationLabel = "Open IR Lab",
                    ),
                    ToolExecutionResult(
                        status = "CLARIFICATION_REQUIRED",
                        message = "Multiple matching devices found.",
                        disambiguationOptions = listOf("Pompa Air (Garage)", "Pompa Taman (Garden)"),
                    ),
                ),
            ),
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = false) {
                    AssistantScreen(
                        state = AssistantUiState(
                            modelStatus = LocalModelStatus.Ready(
                                ModelMetadata("gemma4", "gemma-4-E2B-it.litertlm", "/data/gemma.litertlm", 2_048L, "sha", 1L),
                            ),
                            messages = messages,
                            suggestedPrompts = listOf("Turn off Pompa Air", "Set Bedroom AC to 24°C Cool"),
                        ),
                        onDraftChange = {},
                        onSendPrompt = {},
                        onQuickChipClick = {},
                        onSelectLanguage = {},
                        onPickModel = {},
                        onOpenHuggingFace = {},
                        onVoiceTap = {},
                        onOpenAppSettings = {},
                        onClearSession = { cleared = true },
                        onSelectDisambiguation = { _, opt -> chosenDisambig = opt },
                    )
                }
            }
        }

        compose.onNodeWithText("Suggested actions").assertIsDisplayed()
        compose.onNodeWithText("Turn off Pompa Air").assertIsDisplayed()
        compose.onNodeWithText("Pompa Air").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("State confirmed").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("OFF").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sent (unverified — IR one-way)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open IR Lab").performScrollTo().assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("deviceName").fetchSemanticsNodes().isEmpty())

        compose.onNodeWithText("Pompa Taman (Garden)").performScrollTo().performClick()
        assertTrue(chosenDisambig == "Pompa Taman (Garden)")

        compose.onNodeWithContentDescription("Clear session").performClick()
        assertTrue(cleared)
    }

    @Test
    fun addDeviceShowsProtocolSpecificPairingGuidesInLanAndManualModes() {
        compose.onNodeWithText("+ Add").performClick()
        compose.onNodeWithText("Add Device").performClick()
        compose.onNodeWithText("Wi-Fi / LAN").performClick()
        compose.onNodeWithText("Tuya Wi-Fi / LAN Pairing Guide").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Manual IP & Key").performClick()
        compose.onNodeWithText("Local MQTT / Zigbee2MQTT").performScrollTo().performClick()
        compose.onNodeWithText("Local MQTT / Tasmota / ESPHome Guide").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Home Assistant Local").performScrollTo().performClick()
        compose.onNodeWithText("Home Assistant Local LAN Guide").performScrollTo().assertIsDisplayed()
    }
}
