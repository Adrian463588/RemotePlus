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

/**
 * Multi-category offline IR catalog sharing the SHA-256 + Rust JNI validation pipeline of [BundledTvCatalog].
 */
class UniversalDeviceCatalog(
    readAssetBytes: (String) -> ByteArray?,
    decodeProfileBytes: (ByteArray) -> IrProfileDecodeResult = NativeBridge::decodeIrProfile,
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
    )

    fun irEntriesForCategory(category: DeviceCategory? = null): List<TvCatalogEntry> =
        if (category == null) ALL_IR_ENTRIES else ALL_IR_ENTRIES.filter { it.category == category }

    fun acEntries(): List<NativeAcCatalogEntry> = NATIVE_AC_ENTRIES

    fun findIrEntry(profileId: String): TvCatalogEntry? = delegate.findEntry(profileId)

    fun findAcEntry(profileId: String): NativeAcCatalogEntry? =
        NATIVE_AC_ENTRIES.firstOrNull { it.id == profileId }

    fun searchIrEntries(query: String, category: DeviceCategory? = null): List<TvCatalogEntry> {
        val trimmed = query.trim()
        return irEntriesForCategory(category).filter { entry ->
            trimmed.isEmpty() ||
                entry.brand.contains(trimmed, ignoreCase = true) ||
                entry.model.contains(trimmed, ignoreCase = true) ||
                entry.protocolLabel.contains(trimmed, ignoreCase = true) ||
                entry.category.labelEn.contains(trimmed, ignoreCase = true) ||
                entry.category.labelId.contains(trimmed, ignoreCase = true)
        }
    }

    fun loadIrProfile(profileId: String): TvProfileLoadResult = delegate.loadProfile(profileId)

    companion object {
        private const val FLIPPER_IRDB_REPO = "https://github.com/Lucaslhm/Flipper-IRDB"
        private const val PINNED_COMMIT_SPRINT03 = "d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d"

        val NATIVE_AC_ENTRIES: List<NativeAcCatalogEntry> = listOf(
            NativeAcCatalogEntry(
                id = "ac-lg-standard-28",
                brand = "LG",
                model = "Standard Split AC (28-bit Checksum)",
                protocol = AcProtocol.LG_28BIT,
            ),
            NativeAcCatalogEntry(
                id = "ac-coolix-midea-24",
                brand = "Coolix / Midea / Beko / Toshiba",
                model = "Standard AC (24-bit Complementary)",
                protocol = AcProtocol.COOLIX_24BIT,
            ),
        )

        val ALL_IR_ENTRIES: List<TvCatalogEntry> = BundledTvCatalog.STARTER_ENTRIES + listOf(
            TvCatalogEntry(
                id = "tv-samsung-standard",
                brand = "Samsung",
                model = "Universal Samsung32 TV",
                assetPath = "ir/tv/samsung-tv.ir",
                protocolLabel = "Samsung32",
                category = DeviceCategory.TV,
                provenance = cc0("TVs/Samsung/Samsung.ir", "bc72a3df358a4fa86cb3110420b22ecf134097ead6099ef0089c181357cc1e0b"),
            ),
            TvCatalogEntry(
                id = "tv-sony-sirc",
                brand = "Sony",
                model = "Bravia / SIRC TV",
                assetPath = "ir/tv/sony-tv.ir",
                protocolLabel = "SIRC / SIRC15",
                category = DeviceCategory.TV,
                provenance = cc0("TVs/Sony/SonyTV.ir", "0a8e066ddb710f52ca99b7917f460321f2453965578b54f217551b1bf234cf71"),
            ),
            TvCatalogEntry(
                id = "fan-acoolir-ac018",
                brand = "Acoolir",
                model = "Tower Fan AC-018",
                assetPath = "ir/fan/acoolir-ac-018.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.FAN,
                provenance = cc0("Fans/Acoolir/Acoolir_AC-018.ir", "380d4d47e84d494822cbcf7437164c31b278a70ea749e7e06117001629383357"),
            ),
            TvCatalogEntry(
                id = "projector-anker-nebula-mars",
                brand = "Anker",
                model = "Nebula Mars Lite",
                assetPath = "ir/projector/anker-nebula-mars-lite.ir",
                protocolLabel = "NECext",
                category = DeviceCategory.PROJECTOR,
                provenance = cc0("Projectors/Anker/NebulaMarsLite.ir", "5049b4ec4b149de30b534dadeeb8be05c5f35f88136d0308f69cd59bd29c545b"),
            ),
            TvCatalogEntry(
                id = "stb-arris-vip2952",
                brand = "ARRIS",
                model = "VIP 2952 V2",
                assetPath = "ir/stb/arris-vip-2952-v2.ir",
                protocolLabel = "Raw",
                category = DeviceCategory.SET_TOP_BOX,
                provenance = cc0("Cable_Boxes/ARRIS/ARRIS_VIP_2952_V2.ir", "a3e9951c328933d6a763683093459669625bd481c57383a664662aeae671fd01"),
            ),
            TvCatalogEntry(
                id = "dvd-brandt-dvdp7r",
                brand = "Brandt",
                model = "DVDP-7R",
                assetPath = "ir/dvd/brandt-dvdp-7r.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.DVD_BLURAY,
                provenance = cc0("DVD_Players/Brandt/Brandt_DVDP-7R.ir", "60cecf1631c7fab0927b6f614bb6d7eea756e7d316956871b3de8fd2146ce200"),
            ),
            TvCatalogEntry(
                id = "avr-asr-emitter1hd",
                brand = "ASR",
                model = "Emitter 1 HD",
                assetPath = "ir/avr/asr-emitter1hd.ir",
                protocolLabel = "RC5",
                category = DeviceCategory.AV_RECEIVER,
                provenance = cc0("Audio_and_Video_Receivers/ASR/ASR_EMITTER1HD.ir", "32691e49534286c0185f99a7b05f56b04a0fbd8418a79f2272501b76f749b92b"),
            ),
            TvCatalogEntry(
                id = "soundbar-amazon-firetv",
                brand = "Amazon",
                model = "FireTV Soundbar EVG487",
                assetPath = "ir/soundbar/amazon-firetv-evg487.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.SOUNDBAR,
                provenance = cc0("SoundBars/Amazon/Firetv_EVG487.ir", "b64173fa4f95965dcd8d0ea4c9f1c4ae98f7dc6500a28c4fecea0ef6a18f08b9"),
            ),
            TvCatalogEntry(
                id = "hdmi-ossc-converter",
                brand = "OSSC",
                model = "Open Source Scan Converter",
                assetPath = "ir/hdmi/ossc-converter.ir",
                protocolLabel = "NEC / Raw",
                category = DeviceCategory.HDMI_SWITCH,
                provenance = cc0("Converters/OSSC/OSSC.ir", "a257e7557c4130244d8508074281b9b2398d989011463123bfd5b1669a07aacc"),
            ),
            TvCatalogEntry(
                id = "camera-canon-jjc",
                brand = "Canon",
                model = "JJC RM-E6A Shutter",
                assetPath = "ir/camera/canon-jjc-rm-e6a.ir",
                protocolLabel = "Raw",
                category = DeviceCategory.CAMERA,
                provenance = cc0("Cameras/Canon/Canon_Camera_JJC RM-E6A.ir", "85228d0a50da4fd5740fb320b1307e7e5cfc4846ae6afc8a1e83208888c06831"),
            ),
            TvCatalogEntry(
                id = "smartbox-bqeel-r1plus",
                brand = "Bqeel",
                model = "R1 Plus Android Box",
                assetPath = "ir/smartbox/bqeel-r1-plus.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.SMART_BOX,
                provenance = cc0("Streaming_Devices/Bqeel/Bqeel_R1-Plus.ir", "63d4d14c129ef0da5ef7ef542a43071a536241b0a05e820a19d52d33784a2afa"),
            ),
            TvCatalogEntry(
                id = "lighting-adj-ucir",
                brand = "ADJ",
                model = "UC-IR LED Controller",
                assetPath = "ir/lighting/adj-uc-ir.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.LIGHTING,
                provenance = cc0("LED_Lighting/ADJ/ADJ_UC-IR.ir", "9134bf4d813fffb894ac754c7489b5836294836ff6103d54b7662a6edd5642f7"),
            ),
            TvCatalogEntry(
                id = "purifier-blueair-t10i",
                brand = "Blueair",
                model = "T10i / T20i",
                assetPath = "ir/purifier/blueair-t10i-t20i.ir",
                protocolLabel = "NECext",
                category = DeviceCategory.AIR_PURIFIER,
                provenance = cc0("Air_Purifiers/Blueair/Blueair_T10i_T20i.ir", "6ff106ce0d3f063313a006d5be295b2bdc28ec16f0cbb494cd2b9a7c2af1cbe7"),
            ),
            TvCatalogEntry(
                id = "heater-blyss-ze82",
                brand = "Blyss",
                model = "ZE-82 Heater",
                assetPath = "ir/heater/blyss-ze-82.ir",
                protocolLabel = "NEC",
                category = DeviceCategory.WATER_HEATER,
                provenance = cc0("Heaters/Blyss/BLYSS_ZE-82.ir", "7f0a4bfe342dfb98c7e756fdc908eab004ec2d4299355c1cdac525785babe552"),
            ),
        )

        private fun cc0(sourcePath: String, sha256: String) = IrProfileProvenance(
            sourceRepo = FLIPPER_IRDB_REPO,
            sourcePath = sourcePath,
            commitSha = PINNED_COMMIT_SPRINT03,
            sha256 = sha256,
            licenseSpdx = "CC0-1.0",
        )
    }
}
