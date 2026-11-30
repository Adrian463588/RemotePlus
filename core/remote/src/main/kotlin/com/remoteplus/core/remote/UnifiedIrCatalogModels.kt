package com.remoteplus.core.remote

import com.remoteplus.core.model.DeviceCategory

data class CatalogSourceAttribution(
    val repoKey: String,
    val repoName: String,
    val repoUrl: String,
    val commitSha: String,
    val licenseSpdx: String,
    val attributionNote: String,
    val acceptedProfileCount: Int,
)

data class CatalogCategorySummary(
    val categoryKey: String,
    val labelEn: String,
    val labelId: String,
    val isCore: Boolean,
    val sortOrder: Int,
    val profileCount: Int,
)

data class CatalogBrandSummary(
    val id: Long,
    val brand: String,
    val aliasesText: String,
    val profileCount: Int,
)

data class CatalogProfileSummary(
    val id: Long,
    val profileKey: String,
    val category: DeviceCategory,
    val categoryKey: String,
    val brand: String,
    val model: String,
    val protocolSummary: String,
    val carrierHz: Int,
    val encodingType: String,
    val signalCount: Int,
    val actionPreview: List<String>,
    val licenseSpdx: String,
    val sourceRepoName: String,
    val sourceRepoUrl: String,
    val sourceCommitSha: String,
    val sourcePath: String,
    val sourceSha256: String,
)

data class CatalogSignalRecord(
    val seqIndex: Int,
    val buttonName: String,
    val canonicalAction: String,
    val carrierHz: Int,
    val rawTimingsUs: IntArray?,
    val manualProtocolId: Int?,
    val addrVal: Int?,
    val cmdVal: Int?,
)

data class PagedCatalogResult<T>(
    val items: List<T>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Int,
    val hasMore: Boolean,
)

interface CatalogSqlSource {
    fun isReady(): Boolean
    fun metaValue(key: String): String?
    fun categories(): List<CatalogCategorySummary>
    fun sources(): List<CatalogSourceAttribution>
    fun brandsForCategory(categoryKey: String, query: String = ""): List<CatalogBrandSummary>
    fun searchProfilesPage(
        categoryKey: String?,
        brand: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<CatalogProfileSummary>
    fun findProfileSummary(profileKey: String): CatalogProfileSummary?
    fun candidateProfileKeys(profileKey: String, limit: Int = 24): List<String>
    fun loadProfileSignals(profileKey: String): List<CatalogSignalRecord>
}

fun decodeLeb128Varints(bytes: ByteArray): IntArray {
    if (bytes.isEmpty()) return intArrayOf()
    val values = ArrayList<Int>(bytes.size / 2 + 1)
    var value = 0
    var shift = 0
    for (b in bytes) {
        val byteInt = b.toInt() and 0xFF
        value = value or ((byteInt and 0x7F) shl shift)
        if ((byteInt and 0x80) == 0) {
            values.add(value)
            value = 0
            shift = 0
        } else {
            shift += 7
            if (shift > 28) throw IllegalArgumentException("Varint timing overflow")
        }
    }
    return values.toIntArray()
}
