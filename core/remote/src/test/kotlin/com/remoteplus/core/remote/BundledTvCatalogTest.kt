package com.remoteplus.core.remote

import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledTvCatalogTest {
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))

    @Test
    fun `search matches brand model and protocol offline`() {
        val catalog = BundledTvCatalog(readAssetBytes = { null })

        assertEquals(2, catalog.search("").size)
        assertEquals(listOf("tv-sanyo-ds32224"), catalog.search("sanyo").map { it.id })
        assertEquals(listOf("tv-continental-edison-celd55sqldv24b6"), catalog.search("CELD55").map { it.id })
        assertEquals(listOf("tv-continental-edison-celd55sqldv24b6"), catalog.search("necext").map { it.id })
        assertTrue(catalog.search("Philips").isEmpty())
    }

    @Test
    fun `bundled assets match pinned sha256 provenance hashes`() {
        val assetsRoot = findAppAssetsDir()
        val catalog = BundledTvCatalog(
            readAssetBytes = { path -> File(assetsRoot, path).takeIf(File::exists)?.readBytes() },
            decodeProfileBytes = { _ ->
                IrProfileDecodeResult.Ready(
                    listOf(
                        DecodedIrSignal("Power", sampleFrame),
                        DecodedIrSignal("Vol_up", sampleFrame),
                    ),
                )
            },
        )

        for (entry in catalog.allEntries()) {
            val loaded = catalog.loadProfile(entry.id)
            assertTrue("Expected Ready for ${entry.id}, got $loaded", loaded is TvProfileLoadResult.Ready)
            val profile = (loaded as TvProfileLoadResult.Ready).profile
            assertEquals(TvAction.POWER, profile.findSignal(TvAction.POWER)?.action)
        }
    }

    @Test
    fun `corrupted asset bytes fail sha256 check before producing a profile`() {
        var decoderCalled = false
        val catalog = BundledTvCatalog(
            readAssetBytes = { "# tampered".toByteArray() },
            decodeProfileBytes = {
                decoderCalled = true
                IrProfileDecodeResult.Ready(listOf(DecodedIrSignal("Power", sampleFrame)))
            },
        )

        assertEquals(
            TvProfileLoadResult.ValidationFailed,
            catalog.loadProfile("tv-sanyo-ds32224"),
        )
        assertEquals(false, decoderCalled)
    }

    @Test
    fun `missing native runtime propagates unavailable without fallback signal`() {
        val assetsRoot = findAppAssetsDir()
        val catalog = BundledTvCatalog(
            readAssetBytes = { path -> File(assetsRoot, path).readBytes() },
            decodeProfileBytes = { IrProfileDecodeResult.BridgeUnavailable },
        )

        assertEquals(
            TvProfileLoadResult.NativeBridgeUnavailable,
            catalog.loadProfile("tv-sanyo-ds32224"),
        )
    }

    private fun findAppAssetsDir(): File {
        val candidates = listOf(
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
        )
        return candidates.first { it.isDirectory }
    }
}
