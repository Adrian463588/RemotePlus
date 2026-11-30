package com.remoteplus.core.database

import com.remoteplus.core.model.AiChatSession
import com.remoteplus.core.model.AiStoredMessage
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafWorkspaceCodecTest {

    @Test
    fun `encode and decode snapshot roundtrips and strips secrets`() {
        val irDevice = PairedDevice(
            id = 10L,
            pairingId = "pair-lg-ac",
            profileId = "ac-lg-standard-28",
            category = DeviceCategory.AC,
            brand = "LG",
            model = "Split AC",
            name = "LG Bedroom",
            room = "Bedroom",
            isFavorite = true,
            protocolLabel = "LG28",
            createdAtEpochMs = 1700000000000L,
        )
        val smartPlug = SmartDevice(
            id = 20L,
            homeId = 1L,
            externalId = "plug-001",
            name = "Desk Plug",
            room = "Bedroom",
            brand = "Tuya",
            model = "SP-1",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            protocolVersion = "3.4",
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V1,
            ipAddress = "192.168.1.44",
            port = 6668,
            credentialRef = "keystore:plug-001",
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
            isFavorite = true,
            createdAtEpochMs = 1700000000010L,
        )
        val rule = AutomationRule(
            id = 3L,
            homeId = 1L,
            name = "Evening Lamp",
            ruleType = AutomationRuleType.SCHEDULE,
            enabled = true,
            hour = 18,
            minute = 30,
            actions = listOf(
                AutomationAction(
                    targetUniversalId = "iot:20",
                    targetDisplayName = "Desk Plug",
                    action = UniversalActionType.POWER_ON,
                ),
            ),
        )
        val snapshot = SafWorkspaceSnapshot(
            homes = listOf(Home(id = 1L, name = "My Smart Home", isDefault = true)),
            rooms = listOf(HomeRoom(id = 1L, homeId = 1L, name = "Bedroom")),
            infraredDevices = listOf(irDevice),
            smartDevices = listOf(smartPlug),
            automationRules = listOf(rule),
            scenes = listOf(Scene(id = 2L, homeId = 1L, name = "Good Night", iconTag = "night")),
            aiSessions = listOf(AiChatSession(id = 1L, title = "Default", createdAtEpochMs = 100L, updatedAtEpochMs = 200L)),
            aiMessages = listOf(
                AiStoredMessage(id = 1L, sessionId = 1L, fromUser = true, text = "Turn on plug", timestampEpochMs = 150L),
            ),
            preferences = SafNonSecretPreferences(
                language = AppLanguage.INDONESIAN.tag,
                theme = AppThemePreference.SLATE_DARK.name,
                tariffIdrPerKwh = 1699.53,
                showEnergyCard = true,
                showIndoorEnvCard = false,
                showQuickScenesCard = true,
            ),
        )

        val json = SafWorkspaceCodec.encodeEnvelope(snapshot, kind = "snapshot-latest", exportedAtEpochMs = 1700001111000L)
        assertTrue(json.contains("LG Bedroom"))
        assertFalse("Never leak key/token terms or hashes", json.contains("localKey"))
        assertFalse("Never export pin hash", json.contains("appLockPinHash"))

        val decoded = SafWorkspaceCodec.decodeEnvelope<SafWorkspaceSnapshot>(json)
        assertTrue(decoded is SafDecodeResult.Valid)
        val restored = (decoded as SafDecodeResult.Valid).payload
        assertEquals("LG Bedroom", restored.infraredDevices.single().name)
        assertEquals("keystore:plug-001", restored.smartDevices.single().credentialRef)
        assertEquals("Evening Lamp", restored.automationRules.single().name)
        assertEquals("Turn on plug", restored.aiMessages.single().text)
        assertEquals(AppThemePreference.SLATE_DARK.name, restored.preferences.theme)
    }

    @Test
    fun `tampered checksum or malformed json returns Corrupted instead of crashing`() {
        val base = SafWorkspaceCodec.encodeEnvelope(
            SafWorkspaceSnapshot(
                infraredDevices = listOf(
                    PairedDevice(
                        pairingId = "pair-1",
                        profileId = "tv-sony-bravia",
                        brand = "Sony",
                        model = "Bravia",
                        name = "Living TV",
                        room = "Living Room",
                        createdAtEpochMs = 100L,
                    ),
                ),
            ),
            kind = "infrared",
            exportedAtEpochMs = 200L,
        )
        val tampered = base.replace("Living TV", "Tampered TV")
        assertTrue(SafWorkspaceCodec.decodeEnvelope<SafWorkspaceSnapshot>(tampered) is SafDecodeResult.Corrupted)
        assertTrue(SafWorkspaceCodec.decodeEnvelope<SafWorkspaceSnapshot>("{not-json") is SafDecodeResult.Corrupted)
    }

    @Test
    fun `non-destructive merge keeps existing local IR devices and appends missing ones`() {
        val existing = listOf(
            PairedDevice(
                id = 1L,
                pairingId = "pair-1",
                profileId = "ac-lg-standard-28",
                category = DeviceCategory.AC,
                brand = "LG",
                model = "AC",
                name = "LG Bedroom",
                room = "Bedroom",
                createdAtEpochMs = 100L,
            ),
        )
        val incoming = listOf(
            PairedDevice(
                id = 99L,
                pairingId = "pair-1",
                profileId = "ac-lg-standard-28",
                category = DeviceCategory.AC,
                brand = "LG",
                model = "AC",
                name = "LG Restored",
                room = "Bedroom",
                createdAtEpochMs = 100L,
            ),
            PairedDevice(
                id = 100L,
                pairingId = "pair-2",
                profileId = "tv-sony-bravia",
                category = DeviceCategory.TV,
                brand = "Sony",
                model = "Bravia",
                name = "Sony Living TV",
                room = "Living Room",
                createdAtEpochMs = 120L,
            ),
        )

        val merged = SafWorkspaceMerger.mergeInfraredDevices(existing, incoming)
        assertEquals(2, merged.size)
        assertEquals("LG Bedroom", merged.first { it.pairingId == "pair-1" }.name)
        assertEquals("Sony Living TV", merged.first { it.pairingId == "pair-2" }.name)
    }
}
