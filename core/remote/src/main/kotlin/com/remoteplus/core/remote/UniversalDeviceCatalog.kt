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
        if (category == DeviceCategory.AC) {
            return NATIVE_AC_ENTRIES
                .groupBy { it.brand.substringBefore('/').trim() }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { BrandProfileSummary(brand = it.key, profileCount = it.value.size) }
        }
        return irEntriesForCategory(category)
            .groupBy { it.brand }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { BrandProfileSummary(brand = it.key, profileCount = it.value.size) }
    }

    /** Returns ordered sibling profile IDs sharing the same category and brand (then category fallback) for multi-code pairing. */
    fun candidateProfileIdsFor(profileId: String): List<String> {
        val acEntry = findAcEntry(profileId)
        if (acEntry != null) {
            val primaryBrand = acEntry.brand.substringBefore('/').trim()
            val sameBrand = NATIVE_AC_ENTRIES.filter {
                it.brand.substringBefore('/').trim().equals(primaryBrand, ignoreCase = true)
            }
            val others = NATIVE_AC_ENTRIES.filterNot { it in sameBrand }
            return (sameBrand + others).map { it.id }.distinct()
        }
        val irEntry = findIrEntry(profileId) ?: return listOf(profileId)
        val sameBrand = ALL_IR_ENTRIES.filter {
            it.category == irEntry.category && it.brand.equals(irEntry.brand, ignoreCase = true)
        }
        val sameCategory = ALL_IR_ENTRIES.filter {
            it.category == irEntry.category && !it.brand.equals(irEntry.brand, ignoreCase = true)
        }
        return (sameBrand + sameCategory).map { it.id }.distinct()
    }

    fun searchIrEntries(query: String, category: DeviceCategory? = null, brand: String? = null): List<TvCatalogEntry> {
        val trimmed = query.trim()
        val brandTrimmed = brand?.trim()?.takeIf { it.isNotEmpty() }
        return irEntriesForCategory(category).filter { entry ->
            val matchesBrand = brandTrimmed == null || entry.brand.equals(brandTrimmed, ignoreCase = true)
            val matchesQuery = trimmed.isEmpty() ||
                entry.brand.contains(trimmed, ignoreCase = true) ||
                entry.model.contains(trimmed, ignoreCase = true) ||
                entry.protocolLabel.contains(trimmed, ignoreCase = true) ||
                entry.category.labelEn.contains(trimmed, ignoreCase = true) ||
                entry.category.labelId.contains(trimmed, ignoreCase = true)
            matchesBrand && matchesQuery
        }
    }

    fun loadIrProfile(profileId: String): TvProfileLoadResult = delegate.loadProfile(profileId)

    companion object {
        private const val FLIPPER_IRDB_REPO = "https://github.com/Lucaslhm/Flipper-IRDB"
        private const val PINNED_COMMIT_SPRINT03 = "d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d"

        val NATIVE_AC_ENTRIES: List<NativeAcCatalogEntry> = listOf(
            NativeAcCatalogEntry("ac-lg-standard-28", "LG", "Split AC Standard (28-bit Checksum)", AcProtocol.LG_28BIT),
            NativeAcCatalogEntry("ac-lg-inverter-dual", "LG", "Dual Inverter Split AC (28-bit Profile B)", AcProtocol.LG_28BIT),
            NativeAcCatalogEntry("ac-daikin-arc433", "Daikin", "ARC433 Series Split AC (35-Byte)", AcProtocol.DAIKIN_ARC),
            NativeAcCatalogEntry("ac-daikin-ftxm", "Daikin", "FTXM / Inverter AC (35-Byte Profile B)", AcProtocol.DAIKIN_ARC),
            NativeAcCatalogEntry("ac-coolix-midea-24", "Midea / Coolix", "Standard AC (24-bit Complementary)", AcProtocol.COOLIX_24BIT),
            NativeAcCatalogEntry("ac-toshiba-coolix-24", "Toshiba / Beko", "Split AC (24-bit Coolix)", AcProtocol.COOLIX_24BIT),
            NativeAcCatalogEntry("ac-gree-yaw1f-64", "Gree", "YAW1F Split AC (64-bit Block Checksum)", AcProtocol.GREE_64BIT),
            NativeAcCatalogEntry("ac-gree-universal-64", "Gree / Kelvinator", "Universal 64-bit AC (Profile B)", AcProtocol.GREE_64BIT),
            NativeAcCatalogEntry("ac-panasonic-dke", "Panasonic", "NKE / DKE / JKE AC (27-Byte Kaseikyo)", AcProtocol.PANASONIC_AC),
            NativeAcCatalogEntry("ac-mitsubishi-144", "Mitsubishi", "MSZ / Heavy Split AC (144-bit Repeat)", AcProtocol.MITSUBISHI_144),
            NativeAcCatalogEntry("ac-sharp-a907", "Sharp", "Plasmacluster A907 AC (13-Byte XOR)", AcProtocol.SHARP_AC),
            NativeAcCatalogEntry("ac-samsung-ar09", "Samsung", "Digital Inverter AR-Series (14-Byte)", AcProtocol.SAMSUNG_AC),
            NativeAcCatalogEntry("ac-tcl-tac112", "TCL", "TAC-09 Split AC (112-bit Checksum)", AcProtocol.TCL_112),
            NativeAcCatalogEntry("ac-hisense-tcl112", "Hisense", "Split AC (112-bit Profile)", AcProtocol.TCL_112),
        )

        val ALL_IR_ENTRIES: List<TvCatalogEntry> = BundledTvCatalog.STARTER_ENTRIES + listOf(
            // Mi TV / Mi Box
            TvCatalogEntry("mitv-xiaomi-tv", "Xiaomi", "Mi TV Series", "ir/mitv/xiaomi-tv.ir", "Raw (38 kHz)", cc0("TVs/Xiaomi/Xiaomi_TV.ir", "32d0042b9ee0dadf0bece7226cb2df9bc8688cf2bdc8c49ddb88f1928e38cfa6"), DeviceCategory.MI_TV_BOX),
            TvCatalogEntry("mitv-xiaomi-mibox1", "Xiaomi", "Mi Box 1 / S", "ir/mitv/xiaomi-mibox1.ir", "Raw (38 kHz)", cc0("Streaming_Devices/Xiaomi/Xiaomi_MiBox1.ir", "ed5a265eb2a9a3ece618534826ec57a70b93e3a14c5d0b0c09b19c60c4944261"), DeviceCategory.MI_TV_BOX),

            // TVs (priority brands + multiple profiles)
            TvCatalogEntry("tv-lg-standard", "LG", "WebOS / LED TV (Profile 1)", "ir/tv/lg-tv.ir", "NEC", cc0("TVs/LG/LG.ir", "fae9a764552970c87bfb9a7c8fefd4050e046493581f18e76f1cd2b7a1cce381"), DeviceCategory.TV),
            TvCatalogEntry("tv-lg-32lf650v", "LG", "32LF650V Smart TV (Profile 2)", "ir/tv/lg-32lf650v.ir", "NEC", cc0("TVs/LG/LG_32LF650V.ir", "6df498d299cae87cf1cab24e967984a5278fcf1fd4c7eba03279668da05be3a3"), DeviceCategory.TV),
            TvCatalogEntry("tv-samsung-standard", "Samsung", "Universal Samsung32 TV (Profile 1)", "ir/tv/samsung-tv.ir", "Samsung32", cc0("TVs/Samsung/Samsung.ir", "bc72a3df358a4fa86cb3110420b22ecf134097ead6099ef0089c181357cc1e0b"), DeviceCategory.TV),
            TvCatalogEntry("tv-samsung-aa59", "Samsung", "AA59-00484A Full Remote (Profile 2)", "ir/tv/samsung-aa59-00484a.ir", "Samsung32", cc0("TVs/Samsung/Samsung_AA59-00484A.ir", "a414adbde0fbd15803ceb96ae1dddb41e769ab52fd20d4e35953414d923186d2"), DeviceCategory.TV),
            TvCatalogEntry("tv-sony-sirc", "Sony", "Bravia / SIRC TV (Profile 1)", "ir/tv/sony-tv.ir", "SIRC / SIRC15", cc0("TVs/Sony/SonyTV.ir", "0a8e066ddb710f52ca99b7917f460321f2453965578b54f217551b1bf234cf71"), DeviceCategory.TV),
            TvCatalogEntry("tv-sony-bravia", "Sony", "Bravia Full SIRC (Profile 2)", "ir/tv/sony-bravia.ir", "SIRC / Raw", cc0("TVs/Sony/Sony_Bravia.ir", "9a26d10ccb731721bbc0dfc5802aadb3abd9524bc9acba9c270ef5e4ec7c60dd"), DeviceCategory.TV),
            TvCatalogEntry("tv-panasonic-n2qayb", "Panasonic", "Viera N2QAYB001109", "ir/tv/panasonic-n2qayb001109.ir", "Kaseikyo", cc0("TVs/Panasonic/N2QAYB001109_full.ir", "41d52ce56039e1e384191adf9b2dce4c8bcdce79515a5cccfbcb8f0ab100849a"), DeviceCategory.TV),
            TvCatalogEntry("tv-sharp-aquos", "Sharp", "Aquos TV", "ir/tv/sharp-aquos.ir", "NECext", cc0("TVs/Sharp/Aquos.ir", "3601ee2bb01cb7e3e7ff4f10941275443c294820a25e1d54c829ddaf9b8e509a"), DeviceCategory.TV),
            TvCatalogEntry("tv-philips-rc6", "Philips", "Philips LED / Ambilight TV", "ir/tv/philips-tv.ir", "RC6", cc0("TVs/Philips/PhilipsTV.ir", "10cf6603fbef6307fcac0ea298461fa39496f2a1f004720738bc5d6301f43a74"), DeviceCategory.TV),
            TvCatalogEntry("tv-toshiba-50c350lc", "Toshiba", "50C350LC Smart TV", "ir/tv/toshiba-50c350lc.ir", "NECext", cc0("TVs/Toshiba/Toshiba_50C350LC.ir", "c4d3a5be5518351a067057252bd8ff81c12919acc64c6d2c2e6ec8bdf7ad0852"), DeviceCategory.TV),
            TvCatalogEntry("tv-hisense-32a4hau", "Hisense", "32A4HAU VIDAA TV", "ir/tv/hisense-32a4hau.ir", "NECext", cc0("TVs/Hisense/Hisense_32A4HAU.ir", "2c5c16517655c7e221b2770e123445b2dc8d59f042778e0d4c1a11b27e90eb98"), DeviceCategory.TV),
            TvCatalogEntry("tv-tcl-50s423", "TCL", "50S423 Smart TV", "ir/tv/tcl-50s423.ir", "NECext", cc0("TVs/TCL/TCL_50S423.ir", "18240f79ba87fd7eac30f0f4665418d82d327afb737e0cdc3acb2c5cd10fb406"), DeviceCategory.TV),

            // Set-top Box & Chinese Satellite TV
            TvCatalogEntry("stb-arris-vip2952", "ARRIS", "VIP 2952 V2", "ir/stb/arris-vip-2952-v2.ir", "Raw", cc0("Cable_Boxes/ARRIS/ARRIS_VIP_2952_V2.ir", "a3e9951c328933d6a763683093459669625bd481c57383a664662aeae671fd01"), DeviceCategory.SET_TOP_BOX),
            TvCatalogEntry("stb-huawei-dn300", "Huawei", "DN300 IPTV Set-top Box", "ir/stb/huawei-dn300.ir", "NECext", cc0("Cable_Boxes/Huawei/Huawei_dn300_mgts(mts).ir", "2284b414aea698cd9e1600f4dafa2ae2a34ca70a693e74d784aec8dc763c9f1d"), DeviceCategory.SET_TOP_BOX),
            TvCatalogEntry("sat-fransat-newsat", "Fransat", "NewSat Maestro DVB / Satellite", "ir/satellite/fransat-newsat-maestro.ir", "NECext", cc0("DVB-T/FranSat/Fransat_NewSat_Maestro.ir", "7d239def4e0870c4dbddec46aa8259b5941361d1ade0acfff08f3fd73b908a6c"), DeviceCategory.CHINESE_SATELLITE_TV),
            TvCatalogEntry("sat-humax-receiver", "Humax", "Generic Satellite / Cable Receiver", "ir/satellite/humax-receiver.ir", "NECext", cc0("Cable_Boxes/Humax/Humax_generic_cable_box.ir", "ddce5414843c950b942003ee38ca1be872e2ebdff8de08b2211f74108664049c"), DeviceCategory.CHINESE_SATELLITE_TV),

            // Fan
            TvCatalogEntry("fan-acoolir-ac018", "Acoolir", "Tower Fan AC-018", "ir/fan/acoolir-ac-018.ir", "NEC", cc0("Fans/Acoolir/Acoolir_AC-018.ir", "380d4d47e84d494822cbcf7437164c31b278a70ea749e7e06117001629383357"), DeviceCategory.FAN),
            TvCatalogEntry("fan-honeywell-cl18pe", "Honeywell", "CL18PE Evaporative Fan", "ir/fan/honeywell-cl18pe.ir", "Raw", cc0("Fans/Honeywell/Honeywell_Fan_CL18PE.ir", "ecaeadfb0ba77f5bfb45c4a5ab1be444f4dd914d2fcb545be5e1cf7133555e99"), DeviceCategory.FAN),

            // Smart Box
            TvCatalogEntry("smartbox-bqeel-r1plus", "Bqeel", "R1 Plus Android Box", "ir/smartbox/bqeel-r1-plus.ir", "NEC", cc0("Streaming_Devices/Bqeel/Bqeel_R1-Plus.ir", "63d4d14c129ef0da5ef7ef542a43071a536241b0a05e820a19d52d33784a2afa"), DeviceCategory.SMART_BOX),
            TvCatalogEntry("smartbox-roku", "Roku", "Streaming Box / Stick IR", "ir/smartbox/roku.ir", "NECext", cc0("Streaming_Devices/Roku/Roku.ir", "784962184395d56923c56fb690143d7fc81d1137860c0927f6af5ba09d4934ce"), DeviceCategory.SMART_BOX),

            // A/V Receiver
            TvCatalogEntry("avr-asr-emitter1hd", "ASR", "Emitter 1 HD", "ir/avr/asr-emitter1hd.ir", "RC5", cc0("Audio_and_Video_Receivers/ASR/ASR_EMITTER1HD.ir", "32691e49534286c0185f99a7b05f56b04a0fbd8418a79f2272501b76f749b92b"), DeviceCategory.AV_RECEIVER),
            TvCatalogEntry("avr-denon-receiver", "Denon", "AV Receiver Main", "ir/avr/denon-avr.ir", "Raw", cc0("Audio_and_Video_Receivers/Denon/Denon_AVR_Receiver.ir", "43160a9bfce54d8f1ec0bce758bae77d6ec942de87b08a721662ea37c07291d2"), DeviceCategory.AV_RECEIVER),
            TvCatalogEntry("avr-onkyo-receiver", "Onkyo", "TX AV Receiver", "ir/avr/onkyo-avr.ir", "NECext", cc0("Audio_and_Video_Receivers/Onkyo/Onkyo.ir", "95be12087861f0909627fcb1d5f7af38c490edde4460ea2756659551f8471aa3"), DeviceCategory.AV_RECEIVER),

            // DVD / Blu-ray
            TvCatalogEntry("dvd-lg-dks6100q", "LG", "DKS-6100Q DVD Player", "ir/dvd/lg-dks-6100q.ir", "Samsung32", cc0("DVD_Players/LG/LG_DKS-6100Q.ir", "4f91a5041ce43d1ad738414a54f978c5f302b0127de475c703ad01d83c53f585"), DeviceCategory.DVD_BLURAY),
            TvCatalogEntry("dvd-philips-dvdr3475", "Philips", "DVDR3475 Recorder / Player", "ir/dvd/philips-dvdr3475.ir", "RC6", cc0("DVD_Players/Philips/Philips_DVDR3475.ir", "034e72020ef989ca59f8ecef527d90d8161a8e4dfae37aaf17f7132069a06cfd"), DeviceCategory.DVD_BLURAY),
            TvCatalogEntry("dvd-brandt-dvdp7r", "Brandt", "DVDP-7R", "ir/dvd/brandt-dvdp-7r.ir", "NEC", cc0("DVD_Players/Brandt/Brandt_DVDP-7R.ir", "60cecf1631c7fab0927b6f614bb6d7eea756e7d316956871b3de8fd2146ce200"), DeviceCategory.DVD_BLURAY),

            // Projector
            TvCatalogEntry("projector-benq-th671st", "BenQ", "TH671ST Projector", "ir/projector/benq-th671st.ir", "NECext", cc0("Projectors/BenQ/BenQ_TH671ST.ir", "33acfd0f36ba1ec61c26c8ed34b43922b5d838266a441729039cb18a6afbe2a6"), DeviceCategory.PROJECTOR),
            TvCatalogEntry("projector-epson-series", "Epson", "3LCD Projector", "ir/projector/epson.ir", "NECext", cc0("Projectors/Epson/Epson.ir", "51e60016ea4617f04e1320b71e065487d3aabdb1727409165d492ddf07030fa0"), DeviceCategory.PROJECTOR),
            TvCatalogEntry("projector-anker-nebula-mars", "Anker", "Nebula Mars Lite", "ir/projector/anker-nebula-mars-lite.ir", "NECext", cc0("Projectors/Anker/NebulaMarsLite.ir", "5049b4ec4b149de30b534dadeeb8be05c5f35f88136d0308f69cd59bd29c545b"), DeviceCategory.PROJECTOR),

            // Camera
            TvCatalogEntry("camera-canon-jjc", "Canon", "JJC RM-E6A Shutter", "ir/camera/canon-jjc-rm-e6a.ir", "Raw", cc0("Cameras/Canon/Canon_Camera_JJC RM-E6A.ir", "85228d0a50da4fd5740fb320b1307e7e5cfc4846ae6afc8a1e83208888c06831"), DeviceCategory.CAMERA),
            TvCatalogEntry("camera-nikon-mll3", "Nikon", "ML-L3 IR Shutter", "ir/camera/nikon.ir", "Raw", cc0("Cameras/Nikon/Nikon.ir", "1ffce9c8600f7ab63e3a7bd22c1a251553aa399e954b6117e82b52eea6c29838"), DeviceCategory.CAMERA),

            // Soundbar
            TvCatalogEntry("soundbar-lg-sl10yg", "LG", "SL10YG Soundbar", "ir/soundbar/lg-sl10yg.ir", "NEC", cc0("SoundBars/LG/LG_SL10YG.ir", "a27488af364c5ef7e7c3bd92ed8af746fd7122cd73896b59d887f5511b43c3c1"), DeviceCategory.SOUNDBAR),
            TvCatalogEntry("soundbar-xiaomi-mitvs26", "Xiaomi", "Mi TV Soundbar S26", "ir/soundbar/xiaomi-mitvs26.ir", "Raw", cc0("SoundBars/Xiaomi/Xiaomi_MITVS26.ir", "fda4077ed2705023c53dd2282ed5d01732e4b1f4bff5631e8ba10610f243f964"), DeviceCategory.SOUNDBAR),
            TvCatalogEntry("soundbar-amazon-firetv", "Amazon", "FireTV Soundbar EVG487", "ir/soundbar/amazon-firetv-evg487.ir", "NEC", cc0("SoundBars/Amazon/Firetv_EVG487.ir", "b64173fa4f95965dcd8d0ea4c9f1c4ae98f7dc6500a28c4fecea0ef6a18f08b9"), DeviceCategory.SOUNDBAR),

            // Home Theater
            TvCatalogEntry("ht-sony-htxt3", "Sony", "HT-XT3 Soundbase / Home Theater", "ir/hometheater/sony-ht-xt3.ir", "SIRC15 / SIRC20", cc0("SoundBars/Sony/Sony_Soundbar_HT-XT3.ir", "08d433b0640afbc1f39d430b63e90a6dd2486da41824aa32900e3a75d379a9c7"), DeviceCategory.HOME_THEATER),
            TvCatalogEntry("ht-philips-btd2180", "Philips", "BTD2180 Micro Home Theater", "ir/hometheater/philips-btd2180.ir", "RC5 / RC6", cc0("Audio_and_Video_Receivers/Philips/Philips_BTD2180.ir", "5d56e2169f4d135ce4e154493433be495a96a171028d3a8718cf83d3cbd67444"), DeviceCategory.HOME_THEATER),

            // HDMI Switch
            TvCatalogEntry("hdmi-monoprice-switch", "Monoprice", "HDMI Switch", "ir/hdmi/monoprice-hdmi-switch.ir", "NEC", cc0("Miscellaneous/MonoPrice/MonoPrice-HDMI-Switch.ir", "88125dce20b5dd900026eca64dac3d41a67bc9dc0ed822fce585bd3aee13cc71"), DeviceCategory.HDMI_SWITCH),
            TvCatalogEntry("hdmi-ossc-converter", "OSSC", "Open Source Scan Converter", "ir/hdmi/ossc-converter.ir", "NEC / Raw", cc0("Converters/OSSC/OSSC.ir", "a257e7557c4130244d8508074281b9b2398d989011463123bfd5b1669a07aacc"), DeviceCategory.HDMI_SWITCH),

            // Lighting
            TvCatalogEntry("lighting-amazon-led", "Generic / Amazon", "RGB LED Strip Controller", "ir/lighting/amazon-led-lights.ir", "Raw (38 kHz)", cc0("LED_Lighting/Amazon/Amazon_LED_Lights.ir", "47be5fe3ae404453ae689a6410df3caa299f2f37ba8ac86475725f4d4f11c1f9"), DeviceCategory.LIGHTING),
            TvCatalogEntry("lighting-adj-ucir", "ADJ", "UC-IR LED Controller", "ir/lighting/adj-uc-ir.ir", "NEC", cc0("LED_Lighting/ADJ/ADJ_UC-IR.ir", "9134bf4d813fffb894ac754c7489b5836294836ff6103d54b7662a6edd5642f7"), DeviceCategory.LIGHTING),

            // Air Purifier
            TvCatalogEntry("purifier-dyson-tp00", "Dyson", "Pure Cool TP00 Air Purifier", "ir/purifier/dyson-tp00.ir", "Raw (38 kHz)", cc0("Air_Purifiers/Dyson/Dyson_PureCool_TP00.ir", "3ae16ef9a0e2455b55ce8d43e6ed55c9ddff0812dfd8893bd055c89079f72312"), DeviceCategory.AIR_PURIFIER),
            TvCatalogEntry("purifier-blueair-t10i", "Blueair", "T10i / T20i", "ir/purifier/blueair-t10i-t20i.ir", "NECext", cc0("Air_Purifiers/Blueair/Blueair_T10i_T20i.ir", "6ff106ce0d3f063313a006d5be295b2bdc28ec16f0cbb494cd2b9a7c2af1cbe7"), DeviceCategory.AIR_PURIFIER),

            // Water Heater / Heater
            TvCatalogEntry("heater-delonghi-eco", "DeLonghi", "Tower Heater", "ir/heater/delonghi-heater.ir", "Raw (38 kHz)", cc0("Heaters/DeLonghi/Delonghi_heater.ir", "6f45c19c2f0627e07a7d3541fdcefdbb5b6187e977a2d1179568c129f4ec7cd8"), DeviceCategory.WATER_HEATER),
            TvCatalogEntry("heater-blyss-ze82", "Blyss", "ZE-82 Heater", "ir/heater/blyss-ze-82.ir", "NEC", cc0("Heaters/Blyss/BLYSS_ZE-82.ir", "7f0a4bfe342dfb98c7e756fdc908eab004ec2d4299355c1cdac525785babe552"), DeviceCategory.WATER_HEATER),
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
