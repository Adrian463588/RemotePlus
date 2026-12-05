package com.remoteplus

import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.feature.assistant.AssistantChatMessage
import com.remoteplus.feature.assistant.AssistantScreen
import com.remoteplus.feature.assistant.AssistantUiState
import com.remoteplus.feature.remote.AcRemoteScreen
import com.remoteplus.feature.remote.AcRemoteUiState
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint08UiAndAssistantAndroidTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun acRemoteSupportsLgEcoLevels200PctFontAndDarkModeWithoutTechnicalJargon() {
        val lgAc = PairedDevice(
            id = 1L,
            pairingId = "p-lg",
            profileId = "ac-lg-standard-28",
            brand = "LG",
            model = "Dual Inverter",
            name = "AC LG",
            room = "Kamar",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        val desired = DesiredAcState(
            deviceId = 1L,
            protocol = AcProtocol.LG_28BIT,
            powerOn = true,
            temperatureC = 19,
            mode = AcMode.COOL,
            fanSpeed = AcFanSpeed.AUTO,
            ecoMode = true,
            ecoLevelPct = 80,
        )
        val clickedLevels = mutableListOf<Int>()

        compose.activityRule.scenario.onActivity { activity ->
            val idConfig = Configuration(activity.resources.configuration).apply {
                setLocale(Locale.forLanguageTag("id-ID"))
            }
            val localizedResources = activity.createConfigurationContext(idConfig).resources
            activity.setContent {
                val baseContext = LocalContext.current
                val localizedContext = remember(baseContext) {
                    object : ContextWrapper(baseContext) {
                        override fun getResources(): Resources = localizedResources
                    }
                }
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalContext provides localizedContext,
                    LocalConfiguration provides idConfig,
                    LocalDensity provides Density(baseDensity.density, fontScale = 2.0f),
                ) {
                    RemotePlusTheme(darkTheme = true) {
                        AcRemoteScreen(
                            state = AcRemoteUiState.Ready(device = lgAc, desired = desired),
                            onBack = {},
                            onPowerToggle = {},
                            onStepTemp = {},
                            onSelectMode = {},
                            onSelectFan = {},
                            onToggleSwing = {},
                            onSetEcoLevel = { clickedLevels += it },
                            onOpenAssistant = {},
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("19°C").assertIsDisplayed()
        compose.onNodeWithText("Kontrol lainnya").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Level hemat energi").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("60%").performClick()
        compose.waitForIdle()
        assertTrue(60 in clickedLevels)
        assertTrue(
            compose.onAllNodesWithText("Protocol & Checksum", substring = true).fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(
            compose.onAllNodesWithText("N/A", substring = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun assistantRendersCleanHeaderGroundedScheduleCardAndIdEnToggle() {
        val proposalTitle = "Lampu Kamar · Nyalakan"
        val proposalJson = JSONObject()
            .put("name", proposalTitle)
            .put("ruleType", "SCHEDULE")
            .put("targetUniversalId", "iot:7")
            .put("targetDisplayName", "Lampu Kamar")
            .put("action", "POWER_ON")
            .put("hour", 19)
            .put("minute", 0)
            .put("daysOfWeekMask", 2)
            .put("isOneTime", true)
            .put("targetDateIso", "2026-12-01")
            .put("timezoneId", "Asia/Jakarta")
            .toString()
        val tool = ToolExecutionResult(
            status = "CONFIRMATION_REQUIRED",
            message = "Pratinjau jadwal siap",
            deviceName = "Lampu Kamar",
            proposalTitle = proposalTitle,
            proposalJson = proposalJson,
        )
        var approved = false
        var navigatedRoute = ""

        compose.activityRule.scenario.onActivity { activity ->
            val idConfig = Configuration(activity.resources.configuration).apply {
                setLocale(Locale.forLanguageTag("id-ID"))
            }
            val localizedResources = activity.createConfigurationContext(idConfig).resources
            activity.setContent {
                val baseContext = LocalContext.current
                val localizedContext = remember(baseContext) {
                    object : ContextWrapper(baseContext) {
                        override fun getResources(): Resources = localizedResources
                    }
                }
                val isApprovedState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                CompositionLocalProvider(
                    LocalContext provides localizedContext,
                    LocalConfiguration provides idConfig,
                ) {
                    RemotePlusTheme(darkTheme = true) {
                        AssistantScreen(
                            state = AssistantUiState(
                                modelStatus = LocalModelStatus.Ready(
                                    ModelMetadata("gemma4", "gemma-4-E2B-it.litertlm", "/tmp/g.litertlm", 4096L, "sha", 1L),
                                ),
                                speechLanguage = AppLanguage.INDONESIAN,
                                hasDeterministicRouter = true,
                                messages = listOf(
                                    AssistantChatMessage(1L, fromUser = true, text = "Nyalakan lampu jam 7 malam"),
                                    AssistantChatMessage(2L, fromUser = false, text = "Pratinjau jadwal", toolResults = listOf(tool)),
                                ),
                                approvedProposalKeys = if (isApprovedState.value) setOf("2-0") else emptySet(),
                            ),
                            onDraftChange = {},
                            onSendPrompt = {},
                            onApproveProposal = { _, _ ->
                                approved = true
                                isApprovedState.value = true
                            },
                            onNavigateRoute = { navigatedRoute = it },
                            onQuickChipClick = {},
                            onSelectLanguage = {},
                            onVoiceTap = {},
                            onOpenAppSettings = {},
                        )
                    }
                }
            }
        }

        // Model filename must stay hidden from calm Assistant header
        assertTrue(
            compose.onAllNodesWithText("gemma-4-E2B-it.litertlm", substring = true).fetchSemanticsNodes().isEmpty(),
        )
        compose.onNodeWithText("ID").assertIsDisplayed()
        compose.onNodeWithText("EN").assertIsDisplayed()
        compose.onNodeWithText("Buat jadwal").assertIsDisplayed()
        compose.onNodeWithText("19.00 WIB", substring = true).assertIsDisplayed()
        val saveBtn = compose.onNodeWithText("Simpan jadwal").assertIsDisplayed()
        val saveBounds = saveBtn.getUnclippedBoundsInRoot()
        assertTrue((saveBounds.bottom - saveBounds.top) >= 48.dp)
        saveBtn.performClick()
        assertTrue(approved)
        compose.waitForIdle()
        compose.onNodeWithText("Buka Smart").assertIsDisplayed().performClick()
        assertTrue(navigatedRoute == "smart")
        compose.onNodeWithContentDescription("Kirim").assertIsDisplayed()
    }
}
