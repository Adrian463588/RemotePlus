package com.remoteplus.core.iot

import com.remoteplus.core.iot.catalog.IotCatalogProfile
import com.remoteplus.core.iot.catalog.IotCatalogSourceAttribution
import com.remoteplus.core.iot.catalog.IotCategorySummary
import com.remoteplus.core.iot.catalog.IotEntitySchema
import com.remoteplus.core.iot.catalog.IotManufacturerSummary
import com.remoteplus.core.iot.catalog.IotProtocolEndpointInfo
import com.remoteplus.core.iot.catalog.IotSqlSource
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.iot.catalog.UnifiedIotImporter
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.remote.PagedCatalogResult
import com.remoteplus.core.remote.SafImportResult
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedIotCatalogAndImporterTest {
    @Test
    fun `schema driven catalog loads multi gang non contiguous dps and flags high risk locks`() {
        val stripProfile = IotCatalogProfile(
            profileKey = "tuyalocal_4gang_strip",
            category = DeviceCategory.SMART_STRIP,
            categoryKey = DeviceCategory.SMART_STRIP.name,
            manufacturer = "MOES",
            modelName = "4-Gang Strip + USB Metering",
            protocolFamily = "TUYA_LAN",
            transportType = TransportType.TUYA_LAN,
            localControlSupport = "DIRECT_LOCAL_KEY",
            gatewayRequired = false,
            capabilityFlags = 0,
            dpCount = 6,
            requiresHighRiskConfirm = false,
            schemaJson = "",
            licenseSpdx = "MIT",
            sourceRepoName = "make-all/tuya-local",
            sourcePath = "custom_components/tuya_local/devices/moes_strip.yaml",
        )
        val lockProfile = stripProfile.copy(
            profileKey = "tuyalocal_smart_lock",
            category = DeviceCategory.SMART_DOOR_LOCK,
            categoryKey = DeviceCategory.SMART_DOOR_LOCK.name,
            modelName = "Smart Fingerprint Lock",
            dpCount = 2,
            requiresHighRiskConfirm = true,
        )
        val entitiesMap = mapOf(
            "tuyalocal_4gang_strip" to listOf(
                IotEntitySchema(0, "switch_1", "switch", dpId = 1, dataType = "boolean", accessMode = "rw"),
                IotEntitySchema(1, "switch_4", "switch", dpId = 4, dataType = "boolean", accessMode = "rw"),
                IotEntitySchema(2, "countdown_1", "number", dpId = 9, dataType = "integer", accessMode = "rw", minValue = 0.0, maxValue = 86400.0, unit = "s"),
                IotEntitySchema(3, "cur_current", "sensor", dpId = 18, dataType = "integer", accessMode = "ro", unit = "mA"),
                IotEntitySchema(4, "cur_power", "sensor", dpId = 19, dataType = "integer", accessMode = "ro", scaleFactor = 10.0, unit = "W"),
                IotEntitySchema(5, "cur_voltage", "sensor", dpId = 20, dataType = "integer", accessMode = "ro", scaleFactor = 10.0, unit = "V"),
            ),
            "tuyalocal_smart_lock" to listOf(
                IotEntitySchema(0, "lock_motor_state", "lock", dpId = 47, dataType = "boolean", accessMode = "rw"),
            ),
        )
        val repo = UnifiedIotCatalogRepository(FakeIotSqlSource(listOf(stripProfile, lockProfile), entitiesMap))

        val loadedStrip = checkNotNull(repo.loadProfileWithSchema("tuyalocal_4gang_strip"))
        assertEquals(6, loadedStrip.entities.size)
        assertEquals(listOf(1, 4, 9, 18, 19, 20), loadedStrip.entities.mapNotNull { it.dpId })
        assertEquals(10.0, loadedStrip.entities.first { it.dpId == 19 }.scaleFactor, 0.001)

        val inferredCaps = UnifiedIotCatalogRepository.capabilitiesFromSchema(loadedStrip.category, loadedStrip.entities)
        assertTrue(DeviceCapability.POWER in inferredCaps)
        assertTrue(DeviceCapability.ENERGY_POWER_W in inferredCaps)
        assertTrue(DeviceCapability.ENERGY_VOLTAGE_V in inferredCaps)

        val loadedLock = checkNotNull(repo.loadProfileWithSchema("tuyalocal_smart_lock"))
        assertTrue(loadedLock.requiresHighRiskConfirm)
    }

    @Test
    fun `unified iot importer parses tuya local yaml blocks zip traversal and strips secrets on export`() {
        val importer = UnifiedIotImporter()
        val yamlSample = """
            name: Bardi Smart Metering Plug 16A
            entities:
              - entity: switch
                class: outlet
                dps:
                  - id: 1
                    type: boolean
                    name: switch
              - entity: sensor
                class: power
                dps:
                  - id: 19
                    type: integer
                    readonly: true
                    unit: W
                    mapping:
                      - scale: 10
        """.trimIndent()

        val yamlRes = importer.importTextFile("bardi_plug.yaml", yamlSample)
        assertTrue("Expected Valid YAML result, got $yamlRes", yamlRes is SafImportResult.Valid)
        val prof = (yamlRes as SafImportResult.Valid).value
        assertEquals(DeviceCategory.SMART_PLUG, prof.category)
        assertEquals(2, prof.entities.size)
        assertEquals(10.0, prof.entities[1].scaleFactor, 0.01)

        val exported = importer.exportSanitizedSchemaJson(
            profileKey = prof.profileKey,
            modelName = prof.modelName,
            category = prof.category,
            protocolFamily = "TUYA_LAN",
            entities = prof.entities,
        )
        assertTrue(exported.contains("\"dpId\": 19"))
        assertFalse(exported.contains("localKey"))

        val traversalZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("../secret_escape.yaml"))
                zos.write(yamlSample.toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        assertTrue(importer.importZipBytes(traversalZip) is SafImportResult.Rejected)

        val validZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("templates/bardi_plug.yaml"))
                zos.write(yamlSample.toByteArray())
                zos.closeEntry()
            }
            baos.toByteArray()
        }
        val zipRes = importer.importZipBytes(validZip)
        assertTrue(zipRes is SafImportResult.Valid)
        assertEquals(1, (zipRes as SafImportResult.Valid).value.size)
    }
}

private class FakeIotSqlSource(
    private val profiles: List<IotCatalogProfile>,
    private val entities: Map<String, List<IotEntitySchema>>,
) : IotSqlSource {
    override fun isReady(): Boolean = true
    override fun metaValue(key: String): String = profiles.size.toString()
    override fun categories(): List<IotCategorySummary> = emptyList()
    override fun sources(): List<IotCatalogSourceAttribution> = emptyList()
    override fun protocolEndpoints(): List<IotProtocolEndpointInfo> = emptyList()
    override fun manufacturersForCategory(categoryKey: String, query: String): List<IotManufacturerSummary> = emptyList()
    override fun searchProfilesPage(
        categoryKey: String?,
        manufacturer: String?,
        protocolFamily: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<IotCatalogProfile> = PagedCatalogResult(profiles, page, pageSize, profiles.size, false)
    override fun findProfileSummary(profileKey: String): IotCatalogProfile? = profiles.firstOrNull { it.profileKey == profileKey }
    override fun loadProfileEntities(profileKey: String): List<IotEntitySchema> = entities[profileKey].orEmpty()
}
