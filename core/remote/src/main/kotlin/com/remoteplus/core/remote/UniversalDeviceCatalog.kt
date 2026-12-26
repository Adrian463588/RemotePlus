package com.remoteplus.core.remote

import android.content.Context
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeBridge
import java.io.IOException

data class NativeAcCatalogEntry(
    val id: String,
    val brand: String,
    val model: String,
    val protocol: AcProtocol,
)

data class BrandProfileSummary(
    val brand: String,
    val profileCount: Int,
)

/**
 * Multi-category offline IR catalog sharing the SHA-256 + Rust JNI validation pipeline of [BundledTvCatalog].
 */
open class UniversalDeviceCatalog(
    readAssetBytes: (String) -> ByteArray?,
    decodeProfileBytes: (ByteArray) -> IrProfileDecodeResult = NativeBridge::decodeIrProfile,
    private val unifiedRepository: UnifiedIrCatalogRepository? = null,
) {
    private val delegate = BundledTvCatalog(
        readAssetBytes = readAssetBytes,
        decodeProfileBytes = decodeProfileBytes,
        entries = ALL_IR_ENTRIES,
    )

    constructor(context: Context) : this(
        readAssetBytes = { assetPath ->
            try {
                context.applicationContext.assets.open(assetPath).use { it.readBytes() }
            } catch (_: IOException) {
                null
            }
        },
        unifiedRepository = UnifiedIrCatalogRepository(UnifiedIrCatalogDatabase(context.applicationContext)),
    )

    fun unifiedCatalogOrNull(): UnifiedIrCatalogRepository? = unifiedRepository?.takeIf { it.isAvailable() }

    fun irEntriesForCategory(category: DeviceCategory? = null): List<TvCatalogEntry> =
        if (category == null) ALL_IR_ENTRIES else ALL_IR_ENTRIES.filter { it.category == category }

    fun acEntries(): List<NativeAcCatalogEntry> = NATIVE_AC_ENTRIES

    fun findIrEntry(profileId: String): TvCatalogEntry? =
        delegate.findEntry(profileId) ?: unifiedRepository?.findEntry(profileId)

    fun findAcEntry(profileId: String): NativeAcCatalogEntry? =
        NATIVE_AC_ENTRIES.firstOrNull { it.id == profileId }

    fun searchAcEntries(query: String): List<NativeAcCatalogEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return NATIVE_AC_ENTRIES
        return NATIVE_AC_ENTRIES.filter { ac ->
            ac.brand.contains(trimmed, ignoreCase = true) ||
                ac.model.contains(trimmed, ignoreCase = true) ||
                ac.protocol.label.contains(trimmed, ignoreCase = true) ||
                "AC".equals(trimmed, ignoreCase = true) ||
                DeviceCategory.AC.labelEn.contains(trimmed, ignoreCase = true) ||
                DeviceCategory.AC.labelId.contains(trimmed, ignoreCase = true)
        }
    }

    fun brandsForCategory(category: DeviceCategory): List<BrandProfileSummary> {
        val dbRepo = unifiedCatalogOrNull()
        val counts = linkedMapOf<String, Int>()
        if (category == DeviceCategory.AC) {
            NATIVE_AC_ENTRIES.forEach { entry ->
                val key = entry.brand.substringBefore('/').trim()
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        if (dbRepo != null) {
            dbRepo.brandsForCategory(category.name).forEach { b ->
                counts[b.brand] = (counts[b.brand] ?: 0) + b.profileCount
            }
        } else {
            irEntriesForCategory(category).forEach { entry ->
                val key = entry.brand.substringBefore('/').trim()
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { BrandProfileSummary(brand = it.key, profileCount = it.value) }
    }

    /** Returns ordered sibling profile IDs strictly sharing the same category and brand (never jumping across brands). */
    fun candidateProfileIdsFor(profileId: String): List<String> {
        val acEntry = findAcEntry(profileId)
        if (acEntry != null) {
            val primaryBrand = acEntry.brand.substringBefore('/').trim()
            val sameBrandAc = NATIVE_AC_ENTRIES.filter {
                it.brand.equals(acEntry.brand, ignoreCase = true) ||
                    it.brand.substringBefore('/').trim().equals(primaryBrand, ignoreCase = true)
            }.map { it.id }
            val dbIds = unifiedCatalogOrNull()
                ?.searchProfilesPage(categoryKey = DeviceCategory.AC.name, brand = primaryBrand, pageSize = 24)
                ?.items
                ?.map { it.profileKey }
                .orEmpty()
            val sameBrandIrAc = ALL_IR_ENTRIES.filter {
                it.category == DeviceCategory.AC &&
                    it.brand.substringBefore('/').trim().equals(primaryBrand, ignoreCase = true)
            }.map { it.id }
            val all = (sameBrandAc + dbIds + sameBrandIrAc).distinct()
            return listOf(acEntry.id) + all.filterNot { it == acEntry.id }
        }
        unifiedCatalogOrNull()?.let { repo ->
            if (repo.findEntry(profileId) != null) {
                return repo.candidateProfileIdsFor(profileId)
            }
        }
        val irEntry = findIrEntry(profileId) ?: return listOf(profileId)
        val primaryBrand = irEntry.brand.substringBefore('/').trim()
        val dbSiblingIds = unifiedCatalogOrNull()
            ?.searchProfilesPage(categoryKey = irEntry.category.name, brand = primaryBrand, pageSize = 24)
            ?.items
            ?.map { it.profileKey }
            .orEmpty()
        val sameBrand = ALL_IR_ENTRIES.filter {
            it.category == irEntry.category &&
                (it.brand.equals(irEntry.brand, ignoreCase = true) ||
                    it.brand.substringBefore('/').trim().equals(primaryBrand, ignoreCase = true))
        }.map { it.id }
        return (listOf(irEntry.id) + (sameBrand + dbSiblingIds)).distinct()
    }

    fun searchIrEntries(query: String, category: DeviceCategory? = null, brand: String? = null): List<TvCatalogEntry> {
        val trimmed = query.trim()
        val brandTrimmed = brand?.trim()?.takeIf { it.isNotEmpty() }
        val bundledMatches = irEntriesForCategory(category).filter { entry ->
            val matchesBrand = brandTrimmed == null ||
                entry.brand.equals(brandTrimmed, ignoreCase = true) ||
                entry.brand.substringBefore('/').trim().equals(brandTrimmed, ignoreCase = true)
            val matchesQuery = trimmed.isEmpty() ||
                entry.brand.contains(trimmed, ignoreCase = true) ||
                entry.model.contains(trimmed, ignoreCase = true) ||
                entry.protocolLabel.contains(trimmed, ignoreCase = true) ||
                entry.category.labelEn.contains(trimmed, ignoreCase = true) ||
                entry.category.labelId.contains(trimmed, ignoreCase = true)
            matchesBrand && matchesQuery
        }
        val dbRepo = unifiedCatalogOrNull()
        if (dbRepo != null && (category != null || trimmed.isNotEmpty() || brandTrimmed != null)) {
            val paged = dbRepo.searchProfilesPage(
                categoryKey = category?.name,
                brand = brand,
                query = query,
                page = 0,
                pageSize = 60,
            )
            if (paged.items.isNotEmpty()) {
                val dbMatches = paged.items.mapNotNull { dbRepo.findEntry(it.profileKey) }
                val seen = bundledMatches.map { "${it.brand.lowercase()}|${it.model.lowercase()}" }.toSet()
                return bundledMatches + dbMatches.filterNot {
                    "${it.brand.lowercase()}|${it.model.lowercase()}" in seen
                }
            }
        }
        return bundledMatches
    }

    open fun loadIrProfile(profileId: String, toggleActive: Boolean = false): TvProfileLoadResult {
        val bundled = delegate.loadProfile(profileId)
        if (bundled !is TvProfileLoadResult.NotFound) return bundled
        return unifiedCatalogOrNull()?.loadProfile(profileId, toggleActive) ?: TvProfileLoadResult.NotFound
    }

    companion object {
        private const val FLIPPER_IRDB_REPO = "https://github.com/Lucaslhm/Flipper-IRDB"
        private const val PINNED_COMMIT_SPRINT03 = "d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d"

        val NATIVE_AC_ENTRIES: List<NativeAcCatalogEntry> = listOf(
            NativeAcCatalogEntry("ac-lg-standard-28", "LG", "Split AC Standard (28-bit Checksum)", AcProtocol.LG_28BIT),
            NativeAcCatalogEntry("ac-lg-inverter-dual", "LG", "Dual Inverter Split AC (3200/9900 us)", AcProtocol.LG2_DUAL_28BIT),
            NativeAcCatalogEntry("ac-lg-esaver-28", "LG", "Split AC e-Saver (0x8810045 Toggle)", AcProtocol.LG_ESAVER_28BIT),
            NativeAcCatalogEntry("ac-daikin-arc433", "Daikin", "ARC433 Series Split AC (35-Byte)", AcProtocol.DAIKIN_ARC),
            NativeAcCatalogEntry("ac-daikin-ftxm", "Daikin", "FTXM / Inverter AC (35-Byte Profile B)", AcProtocol.DAIKIN_ARC),
            NativeAcCatalogEntry("ac-coolix-midea-24", "Midea / Coolix", "Coolix Complementary AC (24-bit)", AcProtocol.COOLIX_24BIT),
            NativeAcCatalogEntry("ac-midea-48", "Midea / Comfee", "Inverter Split AC (48-bit)", AcProtocol.MIDEA_48),
            NativeAcCatalogEntry("ac-toshiba-coolix-24", "Toshiba / Beko", "Split AC (24-bit Coolix)", AcProtocol.COOLIX_24BIT),
            NativeAcCatalogEntry("ac-toshiba-ras", "Toshiba", "RAS / Inverter AC (9/10-Byte)", AcProtocol.TOSHIBA_AC),
            NativeAcCatalogEntry("ac-gree-yaw1f-64", "Gree", "YAW1F Split AC (64-bit Block Checksum)", AcProtocol.GREE_64BIT),
            NativeAcCatalogEntry("ac-gree-universal-64", "Gree / Kelvinator", "Universal 64-bit AC (Profile B)", AcProtocol.GREE_64BIT),
            NativeAcCatalogEntry("ac-kelvinator-64", "Kelvinator", "Kelvinator Split AC (64-bit Dual Block)", AcProtocol.KELVINATOR_64),
            NativeAcCatalogEntry("ac-panasonic-dke", "Panasonic", "NKE / DKE / JKE AC (27-Byte Kaseikyo)", AcProtocol.PANASONIC_AC),
            NativeAcCatalogEntry("ac-mitsubishi-144", "Mitsubishi", "MSZ / Heavy Split AC (144-bit Repeat)", AcProtocol.MITSUBISHI_144),
            NativeAcCatalogEntry("ac-sharp-a907", "Sharp", "Plasmacluster A907 AC (13-Byte XOR)", AcProtocol.SHARP_AC),
            NativeAcCatalogEntry("ac-samsung-ar09", "Samsung", "Digital Inverter / AR-Series (21B Power + 14B State)", AcProtocol.SAMSUNG_AC),
            NativeAcCatalogEntry("ac-samsung-coolix-oem", "Samsung", "Split AC HQ / RG10A OEM (Coolix 24-bit x2)", AcProtocol.COOLIX_24BIT),
            NativeAcCatalogEntry("ac-samsung-kelvinator-oem", "Samsung", "Split AC TSHGAWK OEM (Kelvinator 64-bit Dual)", AcProtocol.KELVINATOR_64),
            NativeAcCatalogEntry("ac-samsung-midea-oem", "Samsung", "Split AC Midea OEM (48-bit Dual)", AcProtocol.MIDEA_48),
            NativeAcCatalogEntry("ac-tcl-tac112", "TCL", "TAC-09 Split AC (112-bit Checksum)", AcProtocol.TCL_112),
            NativeAcCatalogEntry("ac-hisense-tcl112", "Hisense", "Split AC (112-bit Profile)", AcProtocol.TCL_112),
            NativeAcCatalogEntry("ac-haier-hsu", "Haier / Aqua", "HSU / Aqua Split AC (9-Byte)", AcProtocol.HAIER_AC),
            NativeAcCatalogEntry("ac-fujitsu-rah", "Fujitsu / OGeneral", "AR-RAH2E Split AC (16-Byte)", AcProtocol.FUJITSU_AC),
        )

        val ALL_IR_ENTRIES: List<TvCatalogEntry> = BundledTvCatalog.STARTER_ENTRIES + ExpandedIrCatalog.ENTRIES

        private fun cc0(sourcePath: String, sha256: String) = IrProfileProvenance(
            sourceRepo = FLIPPER_IRDB_REPO,
            sourcePath = sourcePath,
            commitSha = PINNED_COMMIT_SPRINT03,
            sha256 = sha256,
            licenseSpdx = "CC0-1.0",
        )
    }
}
