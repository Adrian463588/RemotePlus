package com.remoteplus.core.iot.catalog

import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.remote.PagedCatalogResult
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class UnifiedIotCatalogRepository(
    private val sqlSource: IotSqlSource,
) {
    private val entityCache = ConcurrentHashMap<String, List<IotEntitySchema>>()

    fun isAvailable(): Boolean = sqlSource.isReady()

    fun categories(): List<IotCategorySummary> = sqlSource.categories()

    fun sourcesAttribution(): List<IotCatalogSourceAttribution> = sqlSource.sources()

    fun protocolEndpoints(): List<IotProtocolEndpointInfo> = sqlSource.protocolEndpoints()

    fun manufacturersForCategory(categoryKey: String, query: String = ""): List<IotManufacturerSummary> =
        sqlSource.manufacturersForCategory(categoryKey, query)

    fun searchProfilesPage(
        categoryKey: String? = null,
        manufacturer: String? = null,
        protocolFamily: String? = null,
        query: String = "",
        page: Int = 0,
        pageSize: Int = 40,
    ): PagedCatalogResult<IotCatalogProfile> =
        sqlSource.searchProfilesPage(categoryKey, manufacturer, protocolFamily, query, page, pageSize)

    fun loadProfileWithSchema(profileKey: String): IotCatalogProfile? {
        val summary = sqlSource.findProfileSummary(profileKey) ?: return null
        val entities = entityCache.getOrPut(profileKey) { sqlSource.loadProfileEntities(profileKey) }
        return summary.copy(entities = entities)
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseEntitiesFromSchemaJson(schemaJson: String): List<IotEntitySchema> {
            if (schemaJson.isBlank()) return emptyList()
            val obj = runCatching { json.parseToJsonElement(schemaJson) as? JsonObject }.getOrNull() ?: return emptyList()
            val arr = obj["entities"] as? JsonArray ?: return emptyList()
            return arr.mapIndexedNotNull { idx, elem ->
                val e = elem as? JsonObject ?: return@mapIndexedNotNull null
                IotEntitySchema(
                    seqIndex = idx,
                    entityKey = e["key"]?.jsonPrimitive?.contentOrNull ?: "dp_$idx",
                    entityType = e["type"]?.jsonPrimitive?.contentOrNull ?: "sensor",
                    dpId = e["dpId"]?.jsonPrimitive?.intOrNull,
                    dataType = e["dataType"]?.jsonPrimitive?.contentOrNull ?: "string",
                    accessMode = e["access"]?.jsonPrimitive?.contentOrNull ?: "rw",
                    scaleFactor = e["scale"]?.jsonPrimitive?.doubleOrNull ?: 1.0,
                    minValue = e["min"]?.jsonPrimitive?.doubleOrNull,
                    maxValue = e["max"]?.jsonPrimitive?.doubleOrNull,
                    stepValue = e["step"]?.jsonPrimitive?.doubleOrNull,
                    unit = e["unit"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    enumValues = (e["enums"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
                )
            }
        }

        fun capabilitiesFromSchema(category: DeviceCategory, entities: List<IotEntitySchema>): Set<DeviceCapability> {
            val out = LinkedHashSet<DeviceCapability>()
            for (e in entities) {
                val k = "${e.entityKey} ${e.entityType} ${e.unit}".lowercase()
                if (e.entityType in setOf("switch", "outlet", "light", "climate", "fan", "humidifier") || "switch" in k || "power" == k) {
                    out.add(DeviceCapability.POWER)
                }
                if ("bright" in k) out.add(DeviceCapability.BRIGHTNESS)
                if ("color_temp" in k || "kelvin" in k || e.unit.equals("K", true)) out.add(DeviceCapability.COLOR_TEMP)
                if ("rgb" in k || "colour" in k) out.add(DeviceCapability.RGB_COLOR)
                if (e.unit == "W" || "cur_power" in k) out.add(DeviceCapability.ENERGY_POWER_W)
                if (e.unit == "V" || "voltage" in k) out.add(DeviceCapability.ENERGY_VOLTAGE_V)
                if (e.unit in setOf("mA", "A") || "current" in k) out.add(DeviceCapability.ENERGY_CURRENT_MA)
                if (e.unit in setOf("kWh", "Wh") || "energy" in k) out.add(DeviceCapability.ENERGY_CUMULATIVE_KWH)
                if (e.entityType == "cover" || "position" in k || "curtain" in k) out.add(DeviceCapability.CURTAIN_POSITION)
                if ("child_lock" in k) out.add(DeviceCapability.PHYSICAL_CHILD_LOCK)
                if ("timer" in k || "countdown" in k) out.add(DeviceCapability.NATIVE_COUNTDOWN)
                if ("temp" in k && e.accessMode == "ro") out.add(DeviceCapability.TEMP_HUMIDITY_SENSOR)
                if ("humidity" in k) out.add(DeviceCapability.TEMP_HUMIDITY_SENSOR)
                if ("motion" in k || "occupancy" in k) out.add(DeviceCapability.MOTION_SENSOR)
                if ("contact" in k || "door" in k) out.add(DeviceCapability.CONTACT_SENSOR)
                if ("fan" in k || "speed" in k) out.add(DeviceCapability.FAN_SPEED)
            }
            if (category == DeviceCategory.SMART_CURTAIN) out.add(DeviceCapability.CURTAIN_POSITION)
            if (category in setOf(DeviceCategory.SMART_PLUG, DeviceCategory.SMART_SWITCH, DeviceCategory.SMART_STRIP, DeviceCategory.SMART_PUMP)) {
                out.add(DeviceCapability.POWER)
            }
            return out
        }

        fun isHighRiskSchema(category: DeviceCategory, schemaJson: String): Boolean {
            if (category.isHighRisk) return true
            val obj = runCatching { json.parseToJsonElement(schemaJson).jsonObject }.getOrNull() ?: return false
            return obj["highRisk"]?.jsonPrimitive?.booleanOrNull == true
        }
    }
}
