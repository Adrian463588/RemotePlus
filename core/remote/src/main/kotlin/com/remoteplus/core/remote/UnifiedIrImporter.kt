package com.remoteplus.core.remote

import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Element

/**
 * Multi-format IR profile importer & Flipper `.ir` exporter with strict XXE, ZIP-bomb, and path-traversal guards.
 */
class UnifiedIrImporter(
    private val decodeProfileBytes: (ByteArray) -> IrProfileDecodeResult = NativeBridge::decodeIrProfile,
    private val encodePronto: (String) -> NativeEncodeResult = NativeBridge::encodeProntoHex,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val relaxedJson = Json { ignoreUnknownKeys = true }

    fun importTextFile(
        fileName: String,
        content: String,
        fallbackCategory: DeviceCategory = DeviceCategory.CUSTOM,
    ): SafImportResult<CustomProfile> {
        if (content.length > MAX_SINGLE_FILE_BYTES) {
            return SafImportResult.Rejected("File '$fileName' exceeds maximum safe size")
        }
        val cleanName = fileName.trim().lowercase()
        val trimmed = content.trim()
        return when {
            cleanName.endsWith(".ir") || trimmed.contains("Filetype: IR") ->
                importFlipperIr(fileName, content, fallbackCategory)
            cleanName.endsWith(".girr") || cleanName.endsWith(".xml") || trimmed.startsWith("<") ->
                importGirrXml(fileName, trimmed, fallbackCategory)
            cleanName.endsWith(".json") || trimmed.startsWith("{") ->
                importJsonAuto(fileName, trimmed, fallbackCategory)
            trimmed.startsWith("0000 ") ->
                importProntoSingle(fileName, trimmed, fallbackCategory)
            else -> SafImportResult.Rejected("Unsupported IR file format: '$fileName'")
        }
    }

    fun importZipBytes(zipBytes: ByteArray): SafImportResult<List<CustomProfile>> {
        if (zipBytes.size > MAX_ZIP_ARCHIVE_BYTES) {
            return SafImportResult.Rejected("ZIP archive exceeds maximum size")
        }
        val profiles = ArrayList<CustomProfile>()
        var entryCount = 0
        var totalUncompressed = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    return SafImportResult.Rejected("ZIP archive exceeds maximum entry count ($MAX_ZIP_ENTRIES)")
                }
                val entryName = entry.name.replace('\\', '/')
                if (entryName.startsWith("/") || entryName.contains("..") || entryName.contains(':')) {
                    return SafImportResult.Rejected("Unsafe ZIP path rejected: '$entryName'")
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val buf = ByteArray(8192)
                val out = ArrayList<Byte>()
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    totalUncompressed += read
                    if (totalUncompressed > MAX_ZIP_UNCOMPRESSED_BYTES) {
                        return SafImportResult.Rejected("ZIP archive uncompressed size exceeds limit")
                    }
                    for (i in 0 until read) out.add(buf[i])
                }
                zis.closeEntry()
                val text = out.toByteArray().toString(Charsets.UTF_8)
                val extOk = entryName.endsWith(".ir", true) ||
                    entryName.endsWith(".json", true) ||
                    entryName.endsWith(".girr", true) ||
                    entryName.endsWith(".xml", true)
                if (!extOk) continue
                when (val imported = importTextFile(entryName.substringAfterLast('/'), text)) {
                    is SafImportResult.Valid -> profiles.add(imported.value)
                    is SafImportResult.Rejected -> Unit
                }
            }
        }
        return if (profiles.isEmpty()) {
            SafImportResult.Rejected("No valid IR profiles found inside ZIP archive")
        } else {
            SafImportResult.Valid(profiles)
        }
    }

    fun exportToFlipperIr(profile: CustomProfile): String {
        val sb = StringBuilder(512)
        sb.append("Filetype: IR signals file\n")
        sb.append("Version: 1\n")
        sb.append("# Exported by RemotePlus (${profile.name} / ${profile.category.labelEn})\n")
        for (sig in profile.signals) {
            sb.append("#\n")
            sb.append("name: ").append(sig.name.take(64)).append('\n')
            sb.append("type: raw\n")
            sb.append("frequency: ").append(sig.carrierHz).append('\n')
            sb.append("duty_cycle: 0.330000\n")
            sb.append("data: ").append(sig.timingsUs.joinToString(" ")).append('\n')
        }
        return sb.toString()
    }

    private fun importFlipperIr(
        fileName: String,
        content: String,
        fallbackCategory: DeviceCategory,
    ): SafImportResult<CustomProfile> {
        return when (val decoded = decodeProfileBytes(content.encodeToByteArray())) {
            IrProfileDecodeResult.BridgeUnavailable -> SafImportResult.Rejected("Native Rust IR engine unavailable")
            IrProfileDecodeResult.Rejected -> SafImportResult.Rejected("Invalid or out-of-bounds Flipper .ir payload")
            is IrProfileDecodeResult.Ready -> {
                val baseName = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Imported IR" }
                val signals = decoded.signals.map { sig ->
                    CustomRemoteSignal(
                        name = sig.name,
                        protocol = ManualProtocol.RAW,
                        carrierHz = sig.frame.carrierHz,
                        addressHex = "",
                        commandHex = "",
                        timingsUs = sig.frame.copyTimingsUs().toList(),
                    )
                }
                SafImportResult.Valid(
                    CustomProfile(
                        profileId = "imp-${baseName.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-${clockMs()}",
                        name = baseName,
                        room = "Living Room",
                        category = fallbackCategory,
                        signals = signals,
                        createdAtEpochMs = clockMs(),
                    ),
                )
            }
        }
    }

    private fun importJsonAuto(
        fileName: String,
        rawJson: String,
        fallbackCategory: DeviceCategory,
    ): SafImportResult<CustomProfile> {
        when (val native = SafProfileCodec.decodeProfile(rawJson)) {
            is SafImportResult.Valid -> return native
            is SafImportResult.Rejected -> Unit
        }
        val root = runCatching { relaxedJson.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return SafImportResult.Rejected("Malformed JSON file '$fileName'")
        val commandsObj = root["commands"] as? JsonObject
            ?: return SafImportResult.Rejected("Unsupported JSON schema in '$fileName'")
        val encoding = root["commandsEncoding"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val manufacturer = root["manufacturer"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val models = (root["supportedModels"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val title = listOf(manufacturer, models).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { fileName.substringBeforeLast('.') }

        val signals = ArrayList<CustomRemoteSignal>()
        val seenNames = HashSet<String>()
        fun collectCommands(prefix: String, obj: JsonObject) {
            for ((k, v) in obj) {
                val cmdName = if (prefix.isEmpty()) k else "${prefix}_$k"
                when (v) {
                    is JsonObject -> collectCommands(cmdName, v)
                    is JsonPrimitive -> {
                        if (signals.size >= 256 || !seenNames.add(cmdName.lowercase())) continue
                        val rawVal = v.contentOrNull?.trim().orEmpty()
                        val frame = when {
                            encoding == "pronto" || rawVal.startsWith("0000 ") ->
                                (encodePronto(rawVal) as? NativeEncodeResult.Ready)?.frame
                            encoding == "base64" || encoding == "broadlink" || rawVal.isNotEmpty() ->
                                decodeBroadlink0x26Frame(rawVal)
                            else -> null
                        }
                        if (frame != null) {
                            signals.add(
                                CustomRemoteSignal(
                                    name = cmdName.take(64),
                                    protocol = ManualProtocol.RAW,
                                    carrierHz = frame.carrierHz,
                                    addressHex = "",
                                    commandHex = "",
                                    timingsUs = frame.copyTimingsUs().toList(),
                                ),
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
        collectCommands("", commandsObj)
        if (signals.isEmpty()) {
            return SafImportResult.Rejected("No decodable IR frames found in SmartIR JSON '$fileName'")
        }
        return SafImportResult.Valid(
            CustomProfile(
                profileId = "imp-json-${clockMs()}",
                name = title,
                room = "Living Room",
                category = fallbackCategory,
                signals = signals,
                createdAtEpochMs = clockMs(),
            ),
        )
    }

    private fun importGirrXml(
        fileName: String,
        xmlText: String,
        fallbackCategory: DeviceCategory,
    ): SafImportResult<CustomProfile> {
        val doc = runCatching {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                isExpandEntityReferences = false
            }
            dbf.newDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)))
        }.getOrNull() ?: return SafImportResult.Rejected("Invalid Girr XML '$fileName'")

        val remoteElem = doc.getElementsByTagName("remote").item(0) as? Element
        val title = remoteElem?.getAttribute("name")?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')
        val commands = doc.getElementsByTagName("command")
        val signals = ArrayList<CustomRemoteSignal>()
        val seen = HashSet<String>()
        for (i in 0 until commands.length) {
            if (signals.size >= 256) break
            val cmdEl = commands.item(i) as? Element ?: continue
            val name = cmdEl.getAttribute("name").trim()
            if (name.isEmpty() || !seen.add(name.lowercase())) continue
            val rawEl = cmdEl.getElementsByTagName("raw").item(0) as? Element ?: continue
            val freq = rawEl.getAttribute("frequency").toIntOrNull()?.coerceIn(10_000, 1_000_000) ?: 38_000
            val sbText = StringBuilder()
            for (tag in listOf("intro", "repeat", "ending")) {
                val child = rawEl.getElementsByTagName(tag).item(0)
                if (child != null) sbText.append(' ').append(child.textContent)
            }
            val timings = sbText.toString().trim().split(Regex("\\s+"))
                .mapNotNull { it.trimStart('+', '-').toIntOrNull() }
                .filter { it in 10..500_000 }
            val frame = runCatching { IrFrame(freq, timings.toIntArray()) }.getOrNull() ?: continue
            signals.add(
                CustomRemoteSignal(
                    name = name.take(64),
                    protocol = ManualProtocol.RAW,
                    carrierHz = frame.carrierHz,
                    addressHex = "",
                    commandHex = "",
                    timingsUs = frame.copyTimingsUs().toList(),
                ),
            )
        }
        if (signals.isEmpty()) {
            return SafImportResult.Rejected("No valid <raw> IR commands inside Girr file '$fileName'")
        }
        return SafImportResult.Valid(
            CustomProfile(
                profileId = "imp-girr-${clockMs()}",
                name = title,
                room = "Living Room",
                category = fallbackCategory,
                signals = signals,
                createdAtEpochMs = clockMs(),
            ),
        )
    }

    private fun importProntoSingle(
        fileName: String,
        pronto: String,
        fallbackCategory: DeviceCategory,
    ): SafImportResult<CustomProfile> {
        val ready = encodePronto(pronto) as? NativeEncodeResult.Ready
            ?: return SafImportResult.Rejected("Invalid Pronto Hex sequence")
        val title = fileName.substringBeforeLast('.').ifBlank { "Pronto IR" }
        return SafImportResult.Valid(
            CustomProfile(
                profileId = "imp-pronto-${clockMs()}",
                name = title,
                room = "Living Room",
                category = fallbackCategory,
                signals = listOf(
                    CustomRemoteSignal(
                        name = "Power",
                        protocol = ManualProtocol.RAW,
                        carrierHz = ready.frame.carrierHz,
                        addressHex = "",
                        commandHex = "",
                        timingsUs = ready.frame.copyTimingsUs().toList(),
                    ),
                ),
                createdAtEpochMs = clockMs(),
            ),
        )
    }

    private fun decodeBroadlink0x26Frame(b64: String): IrFrame? {
        val pkt = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: return null
        if (pkt.size < 6 || (pkt[0].toInt() and 0xFF) != 0x26) return null
        val payloadLen = (pkt[2].toInt() and 0xFF) or ((pkt[3].toInt() and 0xFF) shl 8)
        if (payloadLen <= 0 || 4 + payloadLen > pkt.size) return null
        val timings = ArrayList<Int>(payloadLen)
        var i = 4
        val end = 4 + payloadLen
        while (i < end && timings.size < IrFrame.MAX_TIMINGS) {
            val v = pkt[i].toInt() and 0xFF
            val rawTicks = if (v == 0) {
                if (i + 2 >= end) break
                val hi = pkt[i + 1].toInt() and 0xFF
                val lo = pkt[i + 2].toInt() and 0xFF
                i += 3
                (hi shl 8) or lo
            } else {
                i += 1
                v
            }
            val us = (rawTicks * 32.84).toInt().coerceIn(20, 500_000)
            timings.add(us)
        }
        return runCatching { IrFrame(38_000, timings.toIntArray()) }.getOrNull()
    }

    companion object {
        private const val MAX_SINGLE_FILE_BYTES = 524_288
        private const val MAX_ZIP_ARCHIVE_BYTES = 2 * 1024 * 1024
        private const val MAX_ZIP_UNCOMPRESSED_BYTES = 4 * 1024 * 1024L
        private const val MAX_ZIP_ENTRIES = 64
    }
}
