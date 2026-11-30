package com.remoteplus.core.remote

import android.content.Context
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeBridge
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

sealed interface TvProfileLoadResult {
    data class Ready(val profile: TvProfile) : TvProfileLoadResult
    data object NotFound : TvProfileLoadResult
    data object ValidationFailed : TvProfileLoadResult
    data object NativeBridgeUnavailable : TvProfileLoadResult
}

/**
 * Immutable offline catalog of pinned community TV profiles verified via SHA-256 and Rust JNI.
 */
class BundledTvCatalog(
    private val readAssetBytes: (String) -> ByteArray?,
    private val decodeProfileBytes: (ByteArray) -> IrProfileDecodeResult = NativeBridge::decodeIrProfile,
    private val entries: List<TvCatalogEntry> = STARTER_ENTRIES,
) {
    private val cache = ConcurrentHashMap<String, TvProfile>()

    constructor(context: Context) : this(
        readAssetBytes = { assetPath ->
            try {
                context.applicationContext.assets.open(assetPath).use { it.readBytes() }
            } catch (_: IOException) {
                null
            }
        },
    )

    fun allEntries(): List<TvCatalogEntry> = entries

    fun findEntry(profileId: String): TvCatalogEntry? =
        entries.firstOrNull { it.id == profileId }

    fun search(query: String): List<TvCatalogEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return entries
        return entries.filter { entry ->
            entry.brand.contains(trimmed, ignoreCase = true) ||
                entry.model.contains(trimmed, ignoreCase = true) ||
                entry.protocolLabel.contains(trimmed, ignoreCase = true)
        }
    }

    fun loadProfile(profileId: String): TvProfileLoadResult {
        val entry = findEntry(profileId) ?: return TvProfileLoadResult.NotFound
        cache[profileId]?.let { return TvProfileLoadResult.Ready(it) }

        val bytes = readAssetBytes(entry.assetPath) ?: return TvProfileLoadResult.ValidationFailed
        if (!sha256Hex(bytes).equals(entry.provenance.sha256, ignoreCase = true)) {
            return TvProfileLoadResult.ValidationFailed
        }

        return when (val decoded = decodeProfileBytes(bytes)) {
            IrProfileDecodeResult.BridgeUnavailable -> TvProfileLoadResult.NativeBridgeUnavailable
            IrProfileDecodeResult.Rejected -> TvProfileLoadResult.ValidationFailed
            is IrProfileDecodeResult.Ready -> {
                val signals = decoded.signals.map { signal ->
                    TvSignal(
                        name = signal.name,
                        action = TvAction.fromSignalName(signal.name),
                        frame = signal.frame,
                    )
                }
                val profile = TvProfile(entry = entry, signals = signals)
                cache[profileId] = profile
                TvProfileLoadResult.Ready(profile)
            }
        }
    }

    companion object {
        val STARTER_ENTRIES: List<TvCatalogEntry> = listOf(
            TvCatalogEntry(
                id = "tv-continental-edison-celd55sqldv24b6",
                brand = "Continental Edison",
                model = "CELD55SQLDV24B6",
                assetPath = "ir/tv/continental-edison-celd55sqldv24b6.ir",
                protocolLabel = "NECext",
                provenance = IrProfileProvenance(
                    sourceRepo = "https://github.com/Lucaslhm/Flipper-IRDB",
                    sourcePath = "TVs/ContinentalEdison/ContinentalEdison_CELD55SQLDV24B6.ir",
                    commitSha = "ad169afae8e3b5d5524a983efa073f2a351931a2",
                    sha256 = "9b6d9d2261dac03538c4af87a05bc6242e9f6039c47cc3a05b7d98258475a4e1",
                    licenseSpdx = "CC0-1.0",
                ),
            ),
            TvCatalogEntry(
                id = "tv-sanyo-ds32224",
                brand = "Sanyo",
                model = "DS32224",
                assetPath = "ir/tv/sanyo-ds32224.ir",
                protocolLabel = "NEC",
                provenance = IrProfileProvenance(
                    sourceRepo = "https://github.com/Lucaslhm/Flipper-IRDB",
                    sourcePath = "TVs/Sanyo/Sanyo_ds32224.ir",
                    commitSha = "a5aabbbd3c6344a18137760be100954dbe3fb6ea",
                    sha256 = "41c3d46324c457b7b27a13512e1dcabba95ea01a1b87fd53cc6335b40423c362",
                    licenseSpdx = "CC0-1.0",
                ),
            ),
        )

        private fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
