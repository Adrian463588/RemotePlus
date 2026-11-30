package com.remoteplus.core.iot.catalog

import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.remote.PagedCatalogResult
import kotlinx.serialization.Serializable

@Serializable
data class IotEntitySchema(
    val seqIndex: Int = 0,
    val entityKey: String,
    val entityType: String,
    val dpId: Int? = null,
    val dataType: String = "string",
    val accessMode: String = "rw",
    val scaleFactor: Double = 1.0,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val stepValue: Double? = null,
    val unit: String = "",
    val enumValues: List<String> = emptyList(),
    val mapping: Map<String, String> = emptyMap(),
)

data class IotCatalogSourceAttribution(
    val repoKey: String,
    val repoName: String,
    val repoUrl: String,
    val commitSha: String,
    val licenseSpdx: String,
    val attributionNote: String,
    val acceptedProfileCount: Int,
)

data class IotCategorySummary(
    val categoryKey: String,
    val labelEn: String,
    val labelId: String,
    val sortOrder: Int,
    val profileCount: Int,
)

data class IotManufacturerSummary(
    val id: Long,
    val manufacturer: String,
    val profileCount: Int,
)

data class IotCatalogProfile(
    val id: Long = 0L,
    val profileKey: String,
    val category: DeviceCategory,
    val categoryKey: String,
    val manufacturer: String,
    val modelName: String,
    val protocolFamily: String,
    val transportType: TransportType,
    val localControlSupport: String,
    val gatewayRequired: Boolean,
    val capabilityFlags: Int,
    val dpCount: Int,
    val requiresHighRiskConfirm: Boolean,
    val schemaJson: String,
    val licenseSpdx: String,
    val sourceRepoName: String,
    val sourcePath: String,
    val entities: List<IotEntitySchema> = emptyList(),
)

data class IotProtocolEndpointInfo(
    val protocolFamily: String,
    val defaultPort: Int,
    val discoveryMethod: String,
    val authRequirement: String,
    val transportSupport: String,
)

interface IotSqlSource {
    fun isReady(): Boolean
    fun metaValue(key: String): String?
    fun categories(): List<IotCategorySummary>
    fun sources(): List<IotCatalogSourceAttribution>
    fun protocolEndpoints(): List<IotProtocolEndpointInfo>
    fun manufacturersForCategory(categoryKey: String, query: String = ""): List<IotManufacturerSummary>
    fun searchProfilesPage(
        categoryKey: String?,
        manufacturer: String?,
        protocolFamily: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<IotCatalogProfile>
    fun findProfileSummary(profileKey: String): IotCatalogProfile?
    fun loadProfileEntities(profileKey: String): List<IotEntitySchema>
}

fun transportTypeFromFamily(protocolFamily: String, rawTransport: String): TransportType {
    return TransportType.entries.firstOrNull { it.name == rawTransport }
        ?: when (protocolFamily.uppercase()) {
            "TUYA_LAN" -> TransportType.TUYA_LAN
            "MQTT_LOCAL", "ZIGBEE2MQTT_BRIDGE" -> TransportType.MQTT
            "MATTER_COMMISSIONING" -> TransportType.MATTER
            else -> TransportType.LAN_HTTP
        }
}
