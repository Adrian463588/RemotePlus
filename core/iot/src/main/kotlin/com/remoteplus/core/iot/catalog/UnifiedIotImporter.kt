package com.remoteplus.core.iot.catalog

import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.remote.SafImportResult
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Imports and validates custom IoT device profiles from `tuya-local` YAML, JSON templates, or ZIP bundles,
 * and exports sanitized schema JSON strictly excluding credentials, localKeys, or passwords.
 */
class UnifiedIotImporter {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun importTextFile(
        fileName: String,
        content: String,
    ): SafImportResult<IotCatalogProfile> {
        if (content.length > MAX_FILE_BYTES) {
            return SafImportResult.Rejected("IoT profile '$fileName' exceeds maximum safe size")
        }
        val clean = fileName.trim().lowercase()
        val trimmed = content.trim()
        return when {
            clean.endsWith(".yaml") || clean.endsWith(".yml") || (!trimmed.startsWith("{") && trimmed.contains("entities:")) ->
                importTuyaLocalYaml(fileName, content)
            clean.endsWith(".json") || trimmed.startsWith("{") ->
                importJsonProfile(fileName, trimmed)
            else -> SafImportResult.Rejected("Unsupported IoT profile format: '$fileName'")
        }
    }

    fun importZipBytes(zipBytes: ByteArray): SafImportResult<List<IotCatalogProfile>> {
        if (zipBytes.size > MAX_ZIP_BYTES) {
            return SafImportResult.Rejected("ZIP archive exceeds maximum size")
        }
        val profiles = ArrayList<IotCatalogProfile>()
        var count = 0
        var totalUncompressed = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                if (count > MAX_ZIP_ENTRIES) {
                    return SafImportResult.Rejected("ZIP archive exceeds entry limit ($MAX_ZIP_ENTRIES)")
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
                    if (totalUncompressed > MAX_UNCOMPRESSED_ZIP_BYTES) {
                        return SafImportResult.Rejected("ZIP uncompressed size exceeds limit")
                    }
                    for (i in 0 until read) out.add(buf[i])
                }
                zis.closeEntry()
                if (!entryName.endsWith(".yaml", true) && !entryName.endsWith(".yml", true) && !entryName.endsWith(".json", true)) {
                    continue
                }
                when (val imported = importTextFile(entryName.substringAfterLast('/'), out.toByteArray().toString(Charsets.UTF_8))) {
                    is SafImportResult.Valid -> profiles.add(imported.value)
                    is SafImportResult.Rejected -> Unit
                }
            }
        }
        return if (profiles.isEmpty()) {
            SafImportResult.Rejected("No valid IoT profiles found in ZIP archive")
        } else {
            SafImportResult.Valid(profiles)
        }
    }

    fun exportSanitizedSchemaJson(
        profileKey: String,
        modelName: String,
        category: DeviceCategory,
        protocolFamily: String,
        entities: List<IotEntitySchema>,
    ): String {
        val obj = buildJsonObject {
            put("schemaVersion", 1)
            put("profileKey", profileKey)
            put("model", modelName)
            put("category", category.name)
            put("protocolFamily", protocolFamily)
            put("highRisk", category.isHighRisk)
            put("note", "Schema metadata only. Credentials remain strictly in AndroidKeyStore.")
            put(
                "entities",
                buildJsonArray {
                    for (e in entities) {
                        add(
                            buildJsonObject {
                                put("key", e.entityKey)
                                put("type", e.entityType)
                                e.dpId?.let { put("dpId", it) }
                                put("dataType", e.dataType)
                                put("access", e.accessMode)
                                put("scale", e.scaleFactor)
                                e.minValue?.let { put("min", it) }
                                e.maxValue?.let { put("max", it) }
                                if (e.unit.isNotBlank()) put("unit", e.unit)
                                if (e.enumValues.isNotEmpty()) {
                                    put("enums", buildJsonArray { e.enumValues.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                                }
                            },
                        )
                    }
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    private fun importTuyaLocalYaml(fileName: String, content: String): SafImportResult<IotCatalogProfile> {
        var deviceName = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        var currentEntityType = "sensor"
        var currentKey = ""
        val entities = ArrayList<IotEntitySchema>()

        var dpId: Int? = null
        var dpName = ""
        var dpType = "string"
        var dpUnit = ""
        var dpRo = false
        var dpScale = 1.0
        var dpMin: Double? = null
        var dpMax: Double? = null
        val dpEnums = ArrayList<String>()

        fun flushDp() {
            val id = dpId ?: return
            entities.add(
                IotEntitySchema(
                    seqIndex = entities.size,
                    entityKey = "${currentEntityType}_${currentKey.ifBlank { dpName.ifBlank { "dp" } }}_$id",
                    entityType = currentEntityType,
                    dpId = id,
                    dataType = dpType,
                    accessMode = if (dpRo) "ro" else "rw",
                    scaleFactor = dpScale,
                    minValue = dpMin,
                    maxValue = dpMax,
                    unit = dpUnit,
                    enumValues = dpEnums.toList(),
                ),
            )
            dpId = null
            dpName = ""
            dpType = "string"
            dpUnit = ""
            dpRo = false
            dpScale = 1.0
            dpMin = null
            dpMax = null
            dpEnums.clear()
        }

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val propLine = if (line.startsWith("- ") && !line.startsWith("- entity:") && !line.startsWith("- id:")) {
                line.removePrefix("- ").trim()
            } else {
                line
            }
            when {
                rawLine.startsWith("name:") -> deviceName = rawLine.substringAfter("name:").trim().trim('"', '\'')
                line.startsWith("- entity:") -> {
                    flushDp()
                    currentEntityType = line.substringAfter("- entity:").trim().trim('"', '\'')
                    currentKey = currentEntityType
                }
                propLine.startsWith("class:") && dpId == null -> currentKey = propLine.substringAfter("class:").trim().trim('"', '\'')
                propLine.startsWith("translation_key:") -> currentKey = propLine.substringAfter("translation_key:").trim().trim('"', '\'')
                line.startsWith("- id:") -> {
                    flushDp()
                    dpId = line.substringAfter("- id:").trim().trim('"', '\'').toIntOrNull()
                }
                dpId != null && propLine.startsWith("name:") -> dpName = propLine.substringAfter("name:").trim().trim('"', '\'')
                dpId != null && propLine.startsWith("type:") -> dpType = propLine.substringAfter("type:").trim().trim('"', '\'')
                dpId != null && propLine.startsWith("unit:") -> dpUnit = propLine.substringAfter("unit:").trim().trim('"', '\'')
                dpId != null && propLine.startsWith("readonly:") -> dpRo = propLine.substringAfter("readonly:").trim().equals("true", true)
                dpId != null && propLine.startsWith("scale:") -> dpScale = propLine.substringAfter("scale:").trim().toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
                dpId != null && propLine.startsWith("min:") -> dpMin = propLine.substringAfter("min:").trim().toDoubleOrNull()
                dpId != null && propLine.startsWith("max:") -> dpMax = propLine.substringAfter("max:").trim().toDoubleOrNull()
                dpId != null && propLine.startsWith("value:") -> {
                    val v = propLine.substringAfter("value:").trim().trim('"', '\'')
                    if (v.isNotEmpty() && v !in dpEnums) dpEnums.add(v)
                }
            }
        }
        flushDp()

        if (entities.isEmpty()) {
            return SafImportResult.Rejected("No valid DP entity mappings found in YAML '$fileName'")
        }
        val cat = DeviceCategory.fromCatalogKey(
            entities.firstOrNull()?.entityType?.let {
                when (it) {
                    "cover" -> "SMART_CURTAIN"
                    "light" -> "SMART_BULB"
                    "climate" -> "SMART_THERMOSTAT"
                    "lock" -> "SMART_DOOR_LOCK"
                    "vacuum" -> "ROBOT_VACUUM"
                    else -> if ("plug" in deviceName.lowercase() || "socket" in deviceName.lowercase()) "SMART_PLUG" else "SMART_SWITCH"
                }
            } ?: "CUSTOM",
        )
        val slug = deviceName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val schemaJson = exportSanitizedSchemaJson("custom_yaml_$slug", deviceName, cat, "TUYA_LAN", entities)
        return SafImportResult.Valid(
            IotCatalogProfile(
                profileKey = "custom_yaml_$slug",
                category = cat,
                categoryKey = cat.name,
                manufacturer = "Custom Import",
                modelName = deviceName,
                protocolFamily = "TUYA_LAN",
                transportType = TransportType.TUYA_LAN,
                localControlSupport = "DIRECT_LOCAL_KEY",
                gatewayRequired = false,
                capabilityFlags = 0,
                dpCount = entities.size,
                requiresHighRiskConfirm = cat.isHighRisk,
                schemaJson = schemaJson,
                licenseSpdx = "User-Imported",
                sourceRepoName = "User SAF / YAML Import",
                sourcePath = fileName,
                entities = entities,
            ),
        )
    }

    private fun importJsonProfile(fileName: String, rawJson: String): SafImportResult<IotCatalogProfile> {
        val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return SafImportResult.Rejected("Invalid IoT JSON in '$fileName'")
        val entitiesArr = obj["entities"] as? JsonArray
            ?: return SafImportResult.Rejected("JSON '$fileName' missing 'entities' array")
        val modelName = (obj["model"] ?: obj["name"])?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: fileName.substringBeforeLast('.')
        val catStr = obj["category"]?.jsonPrimitive?.contentOrNull ?: "CUSTOM"
        val cat = DeviceCategory.fromCatalogKey(catStr)
        val pf = obj["protocolFamily"]?.jsonPrimitive?.contentOrNull ?: "TUYA_LAN"

        val entities = entitiesArr.mapIndexedNotNull { idx, elem ->
            val e = elem as? JsonObject ?: return@mapIndexedNotNull null
            val key = e["key"]?.jsonPrimitive?.contentOrNull ?: e["name"]?.jsonPrimitive?.contentOrNull ?: "dp_$idx"
            val type = e["type"]?.jsonPrimitive?.contentOrNull ?: e["platform"]?.jsonPrimitive?.contentOrNull ?: "sensor"
            val dpId = e["dpId"]?.jsonPrimitive?.intOrNull ?: e["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            IotEntitySchema(
                seqIndex = idx,
                entityKey = key,
                entityType = type,
                dpId = dpId,
                dataType = e["dataType"]?.jsonPrimitive?.contentOrNull ?: "string",
                accessMode = e["access"]?.jsonPrimitive?.contentOrNull ?: "rw",
                scaleFactor = e["scale"]?.jsonPrimitive?.doubleOrNull ?: 1.0,
                minValue = e["min"]?.jsonPrimitive?.doubleOrNull,
                maxValue = e["max"]?.jsonPrimitive?.doubleOrNull,
                unit = e["unit"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                enumValues = (e["enums"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            )
        }
        if (entities.isEmpty()) {
            return SafImportResult.Rejected("No valid entities inside JSON '$fileName'")
        }
        val slug = modelName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val sanitized = exportSanitizedSchemaJson("custom_json_$slug", modelName, cat, pf, entities)
        return SafImportResult.Valid(
            IotCatalogProfile(
                profileKey = "custom_json_$slug",
                category = cat,
                categoryKey = cat.name,
                manufacturer = obj["manufacturer"]?.jsonPrimitive?.contentOrNull ?: "Custom Import",
                modelName = modelName,
                protocolFamily = pf,
                transportType = transportTypeFromFamily(pf, ""),
                localControlSupport = "DIRECT_LOCAL",
                gatewayRequired = false,
                capabilityFlags = 0,
                dpCount = entities.size,
                requiresHighRiskConfirm = cat.isHighRisk,
                schemaJson = sanitized,
                licenseSpdx = "User-Imported",
                sourceRepoName = "User SAF / JSON Import",
                sourcePath = fileName,
                entities = entities,
            ),
        )
    }

    companion object {
        private const val MAX_FILE_BYTES = 524_288
        private const val MAX_ZIP_BYTES = 2 * 1024 * 1024
        private const val MAX_UNCOMPRESSED_ZIP_BYTES = 4 * 1024 * 1024L
        private const val MAX_ZIP_ENTRIES = 64
    }
}
