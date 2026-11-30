package com.remoteplus

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogDatabase
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import com.remoteplus.feature.remote.SmartBulbRemoteScreen
import com.remoteplus.feature.remote.SmartBulbUiState
import com.remoteplus.feature.remote.UniversalIotControlScreen
import com.remoteplus.feature.remote.UniversalIotControlUiState
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint06And07EndToEndAndroidTest {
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
    fun unifiedIrAndIotDatabasesUnpackAndEncodeCleanlyOnDevice() {
        val ctx = compose.activity.applicationContext
        val irCatalog = UniversalDeviceCatalog(ctx)
        val irDb = irCatalog.unifiedCatalogOrNull()
        assertNotNull("Expected packaged unified_ir_catalog.db.gz to unpack cleanly", irDb)
        val irTotal = irDb!!.categories().sumOf { it.profileCount }
        assertTrue("Expected >= 12000 IR profiles, got $irTotal", irTotal >= 12_000)
        assertTrue(irDb.brandsForCategory("AC", "LG").isNotEmpty())

        val acRes = NativeBridge.encodeAcState(
            AcProtocol.LG2_DUAL_28BIT,
            DesiredAcState(1L, AcProtocol.LG2_DUAL_28BIT, powerOn = true, temperatureC = 24, mode = AcMode.COOL, fanSpeed = AcFanSpeed.AUTO),
        )
        assertTrue("Expected LG2_DUAL_28BIT Rust encode Ready, got $acRes", acRes is NativeEncodeResult.Ready)

        val iotRepo = UnifiedIotCatalogRepository(UnifiedIotCatalogDatabase(ctx))
        assertTrue("Expected packaged unified_iot_catalog.db.gz ready", iotRepo.isAvailable())
        val iotTotal = iotRepo.categories().sumOf { it.profileCount }
        assertTrue("Expected >= 9000 IoT profiles, got $iotTotal", iotTotal >= 9_000)
        val lockPage = iotRepo.searchProfilesPage(categoryKey = "SMART_DOOR_LOCK", pageSize = 1)
        assertTrue("Expected SMART_DOOR_LOCK profiles in catalog", lockPage.items.isNotEmpty())
        val lockProf = iotRepo.loadProfileWithSchema(lockPage.items.first().profileKey)
        assertNotNull(lockProf)
        assertTrue(lockProf!!.requiresHighRiskConfirm)
    }

    @Test
    fun crayonCurtainLockAndColorWheelControlsRenderCleanly() {
        val curtain = SmartDevice(
            id = 51L,
            externalId = "curtain-51",
            name = "Bedroom Curtain",
            room = "Bedroom",
            brand = "MOES",
            model = "MS-108",
            category = DeviceCategory.SMART_CURTAIN,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.CURTAIN_POSITION),
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme {
                    UniversalIotControlScreen(
                        state = UniversalIotControlUiState(
                            isLoading = false,
                            device = curtain,
                            state = SmartDeviceState(51L, online = true, coverPositionPct = 60, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
                        ),
                        onBack = {},
                        onRefresh = {},
                    )
                }
            }
        }
        compose.onNodeWithText("60% Open").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Stop").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Close").performScrollTo().assertIsDisplayed()

        val bulb = curtain.copy(
            id = 52L,
            name = "Desk Bulb",
            category = DeviceCategory.SMART_BULB,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS, DeviceCapability.COLOR_TEMP, DeviceCapability.RGB_COLOR),
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                RemotePlusTheme(darkTheme = true) {
                    SmartBulbRemoteScreen(
                        state = SmartBulbUiState(
                            isLoading = false,
                            device = bulb,
                            state = SmartDeviceState(52L, online = true, powerOn = true, brightnessPct = 75, colorTempKelvin = 3500, rgbHex = "FFAA33"),
                        ),
                        onBack = {},
                        onTogglePower = {},
                        onSetBrightness = {},
                        onSetColorTemp = {},
                        onSetRgb = {},
                        onRefresh = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Color Wheel").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Temperature").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Warm Amber").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsDiagnosticsAttributionsAndEdgeServerUiRenderCleanly() {
        dismissOnboardingIfShown()
        compose.onNodeWithText("Settings").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Hardware & Native Engine Diagnostics").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Hardware & Native Engine Diagnostics").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Rust Native IR Engine Ready · JNI ABI v1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Local Edge AI Server (OpenAI HTTP)").performScrollTo().assertIsDisplayed()

        val noticesBtn = compose.activity.getString(com.remoteplus.feature.settings.R.string.settings_notices_btn)
        compose.onNodeWithText(noticesBtn).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Open-Source Dataset Attributions & Notices").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Unified IR Catalog", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
    }
}
