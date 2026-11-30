package com.remoteplus.core.remote

import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeEncodeResult
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedIrCatalogAndImporterTest {
    @Test
    fun `leb128 varint decoder reconstructs exact microsecond timing arrays`() {
        val expected = intArrayOf(9_000, 4_500, 560, 1_690, 560, 560, 96_000)
        val encoded = encodeLeb128ForTest(expected)
        val decoded = decodeLeb128Varints(encoded)
        assertArrayEquals(expected, decoded)
    }

    @Test
    fun `unified ir repository alternates rc5 rc6 toggle bits and enforces strict brand matching`() {
        val profiles = listOf(
            CatalogProfileSummary(
                id = 1L,
                profileKey = "u-tv-lg-webos",
                category = DeviceCategory.TV,
                categoryKey = "TV",
                brand = "LG",
                model = "WebOS C3",
                protocolSummary = "NEC",
                carrierHz = 38_000,
                encodingType = "Parsed",
                signalCount = 2,
                actionPreview = listOf("POWER", "MUTE"),
                licenseSpdx = "CC0-1.0",
                sourceRepoName = "Lucaslhm/Flipper-IRDB",
                sourceRepoUrl = "https://github.com/Lucaslhm/Flipper-IRDB",
                sourceCommitSha = "d126fb1b6f",
                sourcePath = "TVs/LG/LG_WebOS_C3.ir",
                sourceSha256 = "abc123",
            ),
            CatalogProfileSummary(
                id = 2L,
                profileKey = "u-tv-lg-nano",
                category = DeviceCategory.TV,
                categoryKey = "TV",
                brand = "LG",
                model = "NanoCell",
                protocolSummary = "RC5",
                carrierHz = 36_000,
                encodingType = "Parsed",
                signalCount = 1,
                actionPreview = listOf("POWER"),
                licenseSpdx = "MIT",
                sourceRepoName = "flipperdevices/IRDB",
                sourceRepoUrl = "https://github.com/flipperdevices/IRDB",
                sourceCommitSha = "f7b1536652",
                sourcePath = "TVs/LG/NanoCell.ir",
                sourceSha256 = "def456",
            ),
            CatalogProfileSummary(
                id = 3L,
                profileKey = "u-tv-samsung-qled",
                category = DeviceCategory.TV,
                categoryKey = "TV",
                brand = "Samsung",
                model = "QLED Q70",
                protocolSummary = "Samsung32",
                carrierHz = 38_000,
                encodingType = "Parsed",
                signalCount = 1,
                actionPreview = listOf("POWER"),
                licenseSpdx = "MIT",
                sourceRepoName = "flipperdevices/IRDB",
                sourceRepoUrl = "https://github.com/flipperdevices/IRDB",
                sourceCommitSha = "f7b1536652",
                sourcePath = "TVs/Samsung/Q70.ir",
                sourceSha256 = "ghi789",
            ),
        )
        val encodedManualIds = mutableListOf<Int>()
        val source = FakeCatalogSqlSource(
            profiles = profiles,
            signalsByKey = mapOf(
                "u-tv-lg-nano" to listOf(
                    CatalogSignalRecord(
                        seqIndex = 0,
                        buttonName = "Power",
                        canonicalAction = "POWER",
                        carrierHz = 36_000,
                        rawTimingsUs = null,
                        manualProtocolId = ManualProtocol.RC5.nativeId,
                        addrVal = 0x00,
                        cmdVal = 0x0C,
                    ),
                ),
            ),
        )
        val repo = UnifiedIrCatalogRepository(
            sqlSource = source,
            encodeManual = { protocol, carrier, addr, cmd, _ ->
                encodedManualIds.add(protocol.nativeId)
                NativeEncodeResult.Ready(IrFrame(carrier, intArrayOf(889, 889, addr + 100, cmd + 100)))
            },
        )

        val candidates = repo.candidateProfileIdsFor("u-tv-lg-webos")
        assertEquals(listOf("u-tv-lg-webos", "u-tv-lg-nano"), candidates)
        assertFalse("u-tv-samsung-qled" in candidates)

        // Two sequential loads / toggle dispatches alternate RC5 <-> RC5_TOGGLE
        val first = repo.loadProfile("u-tv-lg-nano")
        val second = repo.loadProfile("u-tv-lg-nano", toggleActive = true)
        assertTrue(first is TvProfileLoadResult.Ready)
        assertTrue(second is TvProfileLoadResult.Ready)
        assertEquals(
            listOf(ManualProtocol.RC5.nativeId, ManualProtocol.RC5_TOGGLE.nativeId),
            encodedManualIds,
        )
    }

    @Test
    fun `multi format importer handles flipper ir smartir json girr xml and safe zip export`() {
        val importer = UnifiedIrImporter(
            decodeProfileBytes = { _ ->
                IrProfileDecodeResult.Ready(
                    listOf(DecodedIrSignal("Power", IrFrame(38_000, intArrayOf(9_000, 4_500, 560)))),
                )
            },
            encodePronto = { pronto ->
                if (pronto.startsWith("0000")) {
                    NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(9_000, 4_500, 560)))
                } else {
                    NativeEncodeResult.Rejected
                }
            },
        )

        val irFile = """
            Filetype: IR signals file
            Version: 1
            name: Power
            type: parsed
            protocol: NEC
            address: 04 00 00 00
            command: 08 00 00 00
        """.trimIndent()
        val irResult = importer.importTextFile("lg_test.ir", irFile, DeviceCategory.TV)
        assertTrue(irResult is SafImportResult.Valid)
        val importedProfile = (irResult as SafImportResult.Valid).value

        // Export back to Flipper .ir format
        val exportedIr = importer.exportToFlipperIr(importedProfile)
        assertTrue(exportedIr.contains("Filetype: IR signals file"))
        assertTrue(exportedIr.contains("name: Power"))
        assertTrue(exportedIr.contains("type: raw"))

        // Girr XML import
        val girrXml = """
            <remotes title="Test">
              <remote name="Denon Amp" manufacturer="Denon">
                <commandSet name="main">
                  <command name="Mute">
                    <raw frequency="38000" dutyCycle="0.33"><intro>+9000 -4500 +560 -560</intro></raw>
                  </command>
                </commandSet>
              </remote>
            </remotes>
        """.trimIndent()
        val girrRes = importer.importTextFile("denon.girr", girrXml, DeviceCategory.AV_RECEIVER)
        assertTrue(girrRes is SafImportResult.Valid)
        assertEquals("Denon Amp", (girrRes as SafImportResult.Valid).value.name)

        // SmartIR JSON with Broadlink 0x26 packet
        val broadlinkPacket = byteArrayOf(0x26, 0x00, 0x04, 0x00, 0x10, 0x10, 0x10, 0x20, 0x0D, 0x05)
        val b64 = java.util.Base64.getEncoder().encodeToString(broadlinkPacket)
        val smartIrJson = """
            {
              "manufacturer": "Samsung",
              "supportedModels": ["Q80B"],
              "commandsEncoding": "Base64",
              "commands": { "power": "$b64" }
            }
        """.trimIndent()
        val smartRes = importer.importTextFile("samsung.json", smartIrJson, DeviceCategory.TV)
        assertTrue(smartRes is SafImportResult.Valid)

        // Unsafe ZIP path traversal must fail cleanly
        val evilZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("../../etc/passwd.ir"))
                zos.write(irFile.toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val evilRes = importer.importZipBytes(evilZip)
        assertTrue(evilRes is SafImportResult.Rejected)

        // Safe ZIP archive imports multi-file remotes
        val safeZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("remotes/denon.girr"))
                zos.write(girrXml.toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val safeRes = importer.importZipBytes(safeZip)
        assertTrue(safeRes is SafImportResult.Valid)
        assertEquals(1, (safeRes as SafImportResult.Valid).value.size)
    }

    private fun encodeLeb128ForTest(values: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (v in values) {
            var cur = v
            while (cur >= 0x80) {
                out.write((cur and 0x7F) or 0x80)
                cur = cur ushr 7
            }
            out.write(cur)
        }
        return out.toByteArray()
    }
}

private class FakeCatalogSqlSource(
    private val profiles: List<CatalogProfileSummary>,
    private val signalsByKey: Map<String, List<CatalogSignalRecord>>,
) : CatalogSqlSource {
    override fun isReady(): Boolean = true
    override fun metaValue(key: String): String? = profiles.size.toString()
    override fun categories(): List<CatalogCategorySummary> =
        listOf(CatalogCategorySummary("TV", "Television", "Televisi", true, 2, profiles.size))

    override fun sources(): List<CatalogSourceAttribution> = emptyList()

    override fun brandsForCategory(categoryKey: String, query: String): List<CatalogBrandSummary> =
        profiles.filter { it.categoryKey == categoryKey }
            .groupBy { it.brand }
            .entries
            .mapIndexed { idx, (brand, items) -> CatalogBrandSummary(idx.toLong() + 1L, brand, "", items.size) }

    override fun searchProfilesPage(
        categoryKey: String?,
        brand: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<CatalogProfileSummary> {
        val filtered = profiles.filter {
            (categoryKey == null || it.categoryKey == categoryKey) &&
                (brand == null || it.brand.equals(brand, ignoreCase = true)) &&
                (query.isBlank() || it.model.contains(query, ignoreCase = true) || it.brand.contains(query, ignoreCase = true))
        }
        val start = (page * pageSize).coerceAtMost(filtered.size)
        val end = (start + pageSize).coerceAtMost(filtered.size)
        return PagedCatalogResult(filtered.subList(start, end), page, pageSize, filtered.size, end < filtered.size)
    }

    override fun findProfileSummary(profileKey: String): CatalogProfileSummary? =
        profiles.firstOrNull { it.profileKey == profileKey }

    override fun candidateProfileKeys(profileKey: String, limit: Int): List<String> {
        val target = findProfileSummary(profileKey) ?: return listOf(profileKey)
        return listOf(target.profileKey) + profiles.filter {
            it.profileKey != target.profileKey &&
                it.categoryKey == target.categoryKey &&
                it.brand.equals(target.brand, ignoreCase = true)
        }.take(limit).map { it.profileKey }
    }

    override fun loadProfileSignals(profileKey: String): List<CatalogSignalRecord> =
        signalsByKey[profileKey].orEmpty()
}
