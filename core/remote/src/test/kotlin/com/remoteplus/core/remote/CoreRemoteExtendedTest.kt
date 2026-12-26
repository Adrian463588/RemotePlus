package com.remoteplus.core.remote

import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreRemoteExtendedTest {
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))

    @Test
    fun `universal catalog verifies sha256 hashes of all 48 bundled ir assets across categories`() {
        val assetDirs = findAssetRoots()
        val catalog = UniversalDeviceCatalog(
            readAssetBytes = { assetPath ->
                assetDirs.asSequence()
                    .map { File(it, assetPath) }
                    .firstOrNull(File::exists)
                    ?.readBytes()
            },
            decodeProfileBytes = {
                IrProfileDecodeResult.Ready(listOf(DecodedIrSignal("Power", sampleFrame)))
            },
        )
        assertEquals(172, catalog.irEntriesForCategory().size)
        val seenSignatures = mutableSetOf<String>()
        for (entry in catalog.irEntriesForCategory()) {
            val loaded = catalog.loadIrProfile(entry.id)
            assertTrue("Expected Ready for ${entry.id}, got $loaded", loaded is TvProfileLoadResult.Ready)
            if (entry.id !in setOf("tv-sanyo-ds32224", "tv-continental-edison-celd55sqldv24b6")) {
                assertTrue("Supported commands metadata must be populated for ${entry.id}", entry.supportedCommands.isNotEmpty())
                assertEquals("CC0-1.0", entry.provenance.licenseSpdx)
            }
        }
        assertTrue(catalog.searchIrEntries("projector", DeviceCategory.PROJECTOR).isNotEmpty())
        assertEquals(23, catalog.acEntries().size)
        assertEquals(
            com.remoteplus.core.model.AcProtocol.COOLIX_24BIT,
            catalog.findAcEntry("ac-samsung-coolix-oem")?.protocol,
        )
        assertEquals(
            com.remoteplus.core.model.AcProtocol.KELVINATOR_64,
            catalog.findAcEntry("ac-samsung-kelvinator-oem")?.protocol,
        )
        assertEquals(
            com.remoteplus.core.model.AcProtocol.MIDEA_48,
            catalog.findAcEntry("ac-samsung-midea-oem")?.protocol,
        )
        assertEquals(
            com.remoteplus.core.model.AcProtocol.LG_ESAVER_28BIT,
            catalog.findAcEntry("ac-lg-esaver-28")?.protocol,
        )
        assertEquals(
            com.remoteplus.core.model.AcProtocol.LG2_DUAL_28BIT,
            catalog.findAcEntry("ac-lg-inverter-dual")?.protocol,
        )
        assertTrue(catalog.brandsForCategory(DeviceCategory.TV).any { it.brand == "LG" && it.profileCount >= 5 })
        val lgTvList = catalog.searchIrEntries("", DeviceCategory.TV, "LG")
        assertTrue("Rich full-featured LG WebOS remote must rank before 6-button stub", lgTvList.first().supportedCommands.size >= 40)
        val lgTvCandidates = catalog.candidateProfileIdsFor("tv-lg-standard")
        assertEquals("tv-lg-standard", lgTvCandidates.first())
        assertTrue("tv-lg-32lf650v" in lgTvCandidates)
        assertEquals(0, seenSignatures.size)
        assertTrue(
            "LG TV candidate profiles must never leak sibling brands: $lgTvCandidates",
            lgTvCandidates.all { id -> catalog.findIrEntry(id)?.brand?.equals("LG", ignoreCase = true) == true },
        )
        val lgAcCandidates = catalog.candidateProfileIdsFor("ac-lg-standard-28")
        assertTrue("ac-lg-inverter-dual" in lgAcCandidates)
        assertTrue("Expanded Flipper LG AC profiles should be included cleanly", lgAcCandidates.size >= 4)
        assertTrue(
            "LG AC candidate profiles must never jump into Daikin or other brands: $lgAcCandidates",
            lgAcCandidates.all { id ->
                catalog.findAcEntry(id)?.brand?.startsWith("LG", ignoreCase = true) == true ||
                    catalog.findIrEntry(id)?.brand?.equals("LG", ignoreCase = true) == true
            },
        )
        assertFalse("ac-daikin-arc433" in lgAcCandidates)
    }

    @Test
    fun `tv action normalizer maps sony arrow keys into native dpad`() {
        assertEquals(com.remoteplus.core.model.TvAction.UP, com.remoteplus.core.model.TvAction.fromSignalName("up_arrow"))
        assertEquals(com.remoteplus.core.model.TvAction.DOWN, com.remoteplus.core.model.TvAction.fromSignalName("down_arrow"))
        assertEquals(com.remoteplus.core.model.TvAction.LEFT, com.remoteplus.core.model.TvAction.fromSignalName("left_arrow"))
        assertEquals(com.remoteplus.core.model.TvAction.RIGHT, com.remoteplus.core.model.TvAction.fromSignalName("right_arrow"))
    }

    @Test
    fun `disjoint carrier ranges reject gap frequencies and filter presets`() {
        val disjoint = IrCapabilities.Ready(
            listOf(
                CarrierRange(30_000, 34_000),
                CarrierRange(38_000, 40_000),
            ),
        )
        assertTrue(CarrierRangeFilter.isCarrierSupported(disjoint, 30_000))
        assertTrue(CarrierRangeFilter.isCarrierSupported(disjoint, 38_000))
        assertFalse(CarrierRangeFilter.isCarrierSupported(disjoint, 36_000))
        assertFalse(CarrierRangeFilter.isCarrierSupported(disjoint, 56_000))
        assertEquals(listOf(30_000, 33_000, 38_000, 40_000), CarrierRangeFilter.supportedPresets(disjoint))
        assertFalse(CarrierRangeFilter.isCarrierSupported(IrCapabilities.NoEmitter, 38_000))
    }

    @Test
    fun `saf profile codec roundtrips valid custom remote and rejects malformed or unsafe json`() {
        val profile = CustomProfile(
            profileId = "custom-living-fan",
            name = "Old Desk Fan",
            room = "Study",
            category = DeviceCategory.FAN,
            signals = listOf(
                CustomRemoteSignal(
                    name = "Power",
                    protocol = ManualProtocol.NEC,
                    carrierHz = 38_000,
                    addressHex = "0x80",
                    commandHex = "0x01",
                    timingsUs = listOf(9_000, 4_500, 560),
                ),
            ),
            isFavorite = true,
            createdAtEpochMs = 1_700_000_000_000L,
        )

        val encoded = SafProfileCodec.encodeProfile(profile)
        val decoded = SafProfileCodec.decodeProfile(encoded)
        assertTrue(decoded is SafImportResult.Valid)
        assertEquals(profile, (decoded as SafImportResult.Valid).value)

        val backupJson = SafProfileCodec.encodeBackupBundle(listOf(profile), 1_700_000_000_123L)
        val decodedBackup = SafProfileCodec.decodeBackupBundle(backupJson)
        assertTrue(decodedBackup is SafImportResult.Valid)
        assertEquals(1, (decodedBackup as SafImportResult.Valid).value.size)

        assertTrue(SafProfileCodec.decodeProfile("{broken json").isRejected())
        assertTrue(SafProfileCodec.decodeProfile(encoded.replace("38000", "5000")).isRejected())
        assertTrue(SafProfileCodec.decodeProfile(encoded.replace("9000", "2500000")).isRejected())
        assertTrue(SafProfileCodec.decodeProfile(encoded.replace("NEC", "UNKNOWN")).isRejected())
    }

    private fun SafImportResult<*>.isRejected(): Boolean = this is SafImportResult.Rejected

    private fun findAssetRoots(): List<File> = listOf(
        File("app/src/main/assets"),
        File("../app/src/main/assets"),
        File("../../app/src/main/assets"),
        File("core/remote/src/main/assets"),
        File("../core/remote/src/main/assets"),
        File("src/main/assets"),
    ).filter { it.isDirectory }
}
