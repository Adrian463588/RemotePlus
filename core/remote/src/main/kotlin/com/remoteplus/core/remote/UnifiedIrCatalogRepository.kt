package com.remoteplus.core.remote

import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import java.util.concurrent.ConcurrentHashMap

class UnifiedIrCatalogRepository(
    private val sqlSource: CatalogSqlSource,
    private val encodeManual: (ManualProtocol, Int, Int, Int, IntArray) -> NativeEncodeResult = NativeBridge::encodeManualSignal,
) {
    private val rawSignalCache = ConcurrentHashMap<String, List<CatalogSignalRecord>>()

    fun isAvailable(): Boolean = sqlSource.isReady()

    fun categories(): List<CatalogCategorySummary> = sqlSource.categories()

    fun sourcesAttribution(): List<CatalogSourceAttribution> = sqlSource.sources()

    fun brandsForCategory(categoryKey: String, query: String = ""): List<CatalogBrandSummary> =
        sqlSource.brandsForCategory(categoryKey, query)

    fun searchProfilesPage(
        categoryKey: String? = null,
        brand: String? = null,
        query: String = "",
        page: Int = 0,
        pageSize: Int = 40,
    ): PagedCatalogResult<CatalogProfileSummary> =
        sqlSource.searchProfilesPage(categoryKey, brand, query, page, pageSize)

    fun findEntry(profileKey: String): TvCatalogEntry? =
        sqlSource.findProfileSummary(profileKey)?.toTvCatalogEntry()

    fun findSummary(profileKey: String): CatalogProfileSummary? =
        sqlSource.findProfileSummary(profileKey)

    fun candidateProfileIdsFor(profileKey: String): List<String> =
        sqlSource.candidateProfileKeys(profileKey)

    fun loadProfile(profileKey: String, toggleActive: Boolean = false): TvProfileLoadResult {
        val summary = sqlSource.findProfileSummary(profileKey) ?: return TvProfileLoadResult.NotFound
        val records = rawSignalCache.getOrPut(profileKey) { sqlSource.loadProfileSignals(profileKey) }
        if (records.isEmpty()) return TvProfileLoadResult.NotFound

        val resolved = ArrayList<TvSignal>(records.size)
        for (rec in records) {
            val frame = resolveSignalFrame(rec, toggleActive) ?: continue
            val action = TvAction.entries.firstOrNull { it.name == rec.canonicalAction }
                ?: TvAction.fromSignalName(rec.buttonName)
            resolved.add(TvSignal(name = rec.buttonName, action = action, frame = frame))
        }
        if (resolved.isEmpty()) return TvProfileLoadResult.ValidationFailed
        return TvProfileLoadResult.Ready(TvProfile(entry = summary.toTvCatalogEntry(), signals = resolved))
    }

    private fun resolveSignalFrame(rec: CatalogSignalRecord, toggleActive: Boolean): IrFrame? {
        rec.rawTimingsUs?.takeIf { it.isNotEmpty() }?.let { timings ->
            return runCatching { IrFrame(rec.carrierHz, timings) }.getOrNull()
        }
        val protoId = rec.manualProtocolId ?: return null
        val baseProtocol = ManualProtocol.entries.firstOrNull { it.nativeId == protoId } ?: return null
        val protocol = when {
            toggleActive && baseProtocol == ManualProtocol.RC5 -> ManualProtocol.RC5_TOGGLE
            toggleActive && baseProtocol == ManualProtocol.RC6 -> ManualProtocol.RC6_TOGGLE
            else -> baseProtocol
        }
        return when (val enc = encodeManual(protocol, rec.carrierHz, rec.addrVal ?: 0, rec.cmdVal ?: 0, intArrayOf())) {
            is NativeEncodeResult.Ready -> enc.frame
            else -> null
        }
    }

    private fun CatalogProfileSummary.toTvCatalogEntry() = TvCatalogEntry(
        id = profileKey,
        brand = brand,
        model = model,
        assetPath = "sqlite://$profileKey",
        protocolLabel = protocolSummary,
        provenance = IrProfileProvenance(
            sourceRepo = sourceRepoUrl,
            sourcePath = sourcePath,
            commitSha = sourceCommitSha,
            sha256 = sourceSha256,
            licenseSpdx = licenseSpdx,
        ),
        category = category,
        carrierFrequencyHz = carrierHz,
        supportedCommands = actionPreview,
        encodingType = encodingType,
    )
}
