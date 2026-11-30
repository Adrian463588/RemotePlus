package com.remoteplus.core.iot.catalog

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.remote.PagedCatalogResult
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Atomically unpacks and queries `assets/unified_iot_catalog.db.gz` into `noBackupFilesDir/catalog/`,
 * completely isolated from Room user devices and Keystore secrets.
 */
class UnifiedIotCatalogDatabase(
    private val context: Context,
    private val assetName: String = ASSET_FILE_NAME,
) : IotSqlSource {
    private val appContext = context.applicationContext
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var db: SQLiteDatabase? = null

    override fun isReady(): Boolean = getReadableDb() != null

    override fun metaValue(key: String): String? {
        val sqlite = getReadableDb() ?: return null
        return sqlite.rawQuery("SELECT value FROM catalog_meta WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    override fun categories(): List<IotCategorySummary> {
        val sqlite = getReadableDb() ?: return emptyList()
        val out = ArrayList<IotCategorySummary>(32)
        sqlite.rawQuery(
            "SELECT category_key, label_en, label_id, sort_order, profile_count FROM categories WHERE profile_count > 0 ORDER BY sort_order ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(IotCategorySummary(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4)))
            }
        }
        return out
    }

    override fun sources(): List<IotCatalogSourceAttribution> {
        val sqlite = getReadableDb() ?: return emptyList()
        val sql = """
            SELECT s.repo_key, s.repo_name, s.repo_url, s.commit_sha, s.license_spdx, s.attribution_note, COUNT(p.id)
            FROM sources s LEFT JOIN iot_profiles p ON p.source_id = s.id
            GROUP BY s.id ORDER BY COUNT(p.id) DESC
        """.trimIndent()
        val out = ArrayList<IotCatalogSourceAttribution>(16)
        sqlite.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(
                    IotCatalogSourceAttribution(
                        repoKey = c.getString(0),
                        repoName = c.getString(1),
                        repoUrl = c.getString(2),
                        commitSha = c.getString(3),
                        licenseSpdx = c.getString(4),
                        attributionNote = c.getString(5),
                        acceptedProfileCount = c.getInt(6),
                    ),
                )
            }
        }
        return out
    }

    override fun protocolEndpoints(): List<IotProtocolEndpointInfo> {
        val sqlite = getReadableDb() ?: return emptyList()
        val out = ArrayList<IotProtocolEndpointInfo>(16)
        sqlite.rawQuery(
            "SELECT protocol_family, default_port, discovery_method, auth_requirement, transport_support FROM protocol_endpoints",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(IotProtocolEndpointInfo(c.getString(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4)))
            }
        }
        return out
    }

    override fun manufacturersForCategory(categoryKey: String, query: String): List<IotManufacturerSummary> {
        val sqlite = getReadableDb() ?: return emptyList()
        val args = ArrayList<String>(2).apply { add(categoryKey) }
        val qClause = if (query.isNotBlank()) {
            args.add("%${query.trim().lowercase()}%")
            "AND m.norm_name LIKE ?"
        } else {
            ""
        }
        val sql = """
            SELECT m.id, m.canonical_name, COUNT(p.id) AS cnt
            FROM iot_profiles p
            INNER JOIN manufacturers m ON m.id = p.manufacturer_id
            WHERE p.category_key = ? $qClause
            GROUP BY m.id
            ORDER BY cnt DESC, m.canonical_name COLLATE NOCASE ASC
        """.trimIndent()
        val out = ArrayList<IotManufacturerSummary>(64)
        sqlite.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(IotManufacturerSummary(c.getLong(0), c.getString(1), c.getInt(2)))
            }
        }
        return out
    }

    override fun searchProfilesPage(
        categoryKey: String?,
        manufacturer: String?,
        protocolFamily: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<IotCatalogProfile> {
        val sqlite = getReadableDb() ?: return PagedCatalogResult(emptyList(), page, pageSize, 0, false)
        val safePage = page.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(1, 200)
        val clauses = ArrayList<String>(4)
        val args = ArrayList<String>(6)
        if (!categoryKey.isNullOrBlank()) {
            clauses.add("p.category_key = ?")
            args.add(categoryKey)
        }
        if (!manufacturer.isNullOrBlank()) {
            clauses.add("p.manufacturer_name = ? COLLATE NOCASE")
            args.add(manufacturer.trim())
        }
        if (!protocolFamily.isNullOrBlank()) {
            clauses.add("p.protocol_family = ?")
            args.add(protocolFamily.trim())
        }
        if (query.isNotBlank()) {
            query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(4).forEach { tok ->
                clauses.add("p.search_text LIKE ?")
                args.add("%$tok%")
            }
        }
        val where = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        val total = sqlite.rawQuery("SELECT COUNT(*) FROM iot_profiles p $where", args.toTypedArray()).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val querySql = """
            SELECT p.id, p.profile_key, p.category_key, p.manufacturer_name, p.model_name,
                   p.protocol_family, p.transport_type, p.local_control_support, p.gateway_required,
                   p.capability_flags, p.dp_count, p.requires_high_risk_confirm, p.schema_json,
                   p.license_spdx, s.repo_name, p.source_path
            FROM iot_profiles p INNER JOIN sources s ON s.id = p.source_id
            $where
            ORDER BY p.dp_count DESC, p.manufacturer_name COLLATE NOCASE ASC, p.model_name COLLATE NOCASE ASC
            LIMIT ? OFFSET ?
        """.trimIndent()
        val pagedArgs = args + listOf(safeSize.toString(), (safePage * safeSize).toString())
        val items = ArrayList<IotCatalogProfile>(safeSize)
        sqlite.rawQuery(querySql, pagedArgs.toTypedArray()).use { c ->
            while (c.moveToNext()) items.add(readProfileRow(c))
        }
        return PagedCatalogResult(items, safePage, safeSize, total, (safePage + 1) * safeSize < total)
    }

    override fun findProfileSummary(profileKey: String): IotCatalogProfile? {
        val sqlite = getReadableDb() ?: return null
        val sql = """
            SELECT p.id, p.profile_key, p.category_key, p.manufacturer_name, p.model_name,
                   p.protocol_family, p.transport_type, p.local_control_support, p.gateway_required,
                   p.capability_flags, p.dp_count, p.requires_high_risk_confirm, p.schema_json,
                   p.license_spdx, s.repo_name, p.source_path
            FROM iot_profiles p INNER JOIN sources s ON s.id = p.source_id
            WHERE p.profile_key = ?
        """.trimIndent()
        return sqlite.rawQuery(sql, arrayOf(profileKey)).use { c ->
            if (c.moveToFirst()) readProfileRow(c) else null
        }
    }

    override fun loadProfileEntities(profileKey: String): List<IotEntitySchema> {
        val sqlite = getReadableDb() ?: return emptyList()
        val sql = """
            SELECT e.seq_index, e.entity_key, e.entity_type, e.dp_id, e.data_type, e.access_mode,
                   e.scale_factor, e.min_value, e.max_value, e.step_value, e.unit,
                   e.enum_values_json, e.mapping_json
            FROM iot_entities e INNER JOIN iot_profiles p ON p.id = e.profile_id
            WHERE p.profile_key = ?
            ORDER BY e.seq_index ASC
        """.trimIndent()
        val out = ArrayList<IotEntitySchema>(16)
        sqlite.rawQuery(sql, arrayOf(profileKey)).use { c ->
            while (c.moveToNext()) {
                val enums = runCatching {
                    (json.parseToJsonElement(c.getString(11)) as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        .orEmpty()
                }.getOrDefault(emptyList())
                val mapping = runCatching {
                    (json.parseToJsonElement(c.getString(12)) as? JsonObject)
                        ?.entries
                        ?.associate { (k, v) -> k to (v.jsonPrimitive.contentOrNull ?: v.toString()) }
                        .orEmpty()
                }.getOrDefault(emptyMap())
                out.add(
                    IotEntitySchema(
                        seqIndex = c.getInt(0),
                        entityKey = c.getString(1),
                        entityType = c.getString(2),
                        dpId = if (c.isNull(3)) null else c.getInt(3),
                        dataType = c.getString(4),
                        accessMode = c.getString(5),
                        scaleFactor = c.getDouble(6),
                        minValue = if (c.isNull(7)) null else c.getDouble(7),
                        maxValue = if (c.isNull(8)) null else c.getDouble(8),
                        stepValue = if (c.isNull(9)) null else c.getDouble(9),
                        unit = c.getString(10),
                        enumValues = enums,
                        mapping = mapping,
                    ),
                )
            }
        }
        return out
    }

    private fun readProfileRow(c: android.database.Cursor): IotCatalogProfile {
        val catKey = c.getString(2)
        val pf = c.getString(5)
        val rawTr = c.getString(6)
        return IotCatalogProfile(
            id = c.getLong(0),
            profileKey = c.getString(1),
            category = DeviceCategory.fromCatalogKey(catKey),
            categoryKey = catKey,
            manufacturer = c.getString(3),
            modelName = c.getString(4),
            protocolFamily = pf,
            transportType = transportTypeFromFamily(pf, rawTr),
            localControlSupport = c.getString(7),
            gatewayRequired = c.getInt(8) != 0,
            capabilityFlags = c.getInt(9),
            dpCount = c.getInt(10),
            requiresHighRiskConfirm = c.getInt(11) != 0,
            schemaJson = c.getString(12),
            licenseSpdx = c.getString(13),
            sourceRepoName = c.getString(14),
            sourcePath = c.getString(15),
        )
    }

    private fun getReadableDb(): SQLiteDatabase? {
        db?.takeIf { it.isOpen }?.let { return it }
        synchronized(lock) {
            db?.takeIf { it.isOpen }?.let { return it }
            val unpacked = ensureUnpackedLocked() ?: return null
            val opened = runCatching {
                SQLiteDatabase.openDatabase(unpacked.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            }.getOrNull()
            db = opened
            return opened
        }
    }

    private fun ensureUnpackedLocked(): File? {
        val catalogDir = File(appContext.noBackupFilesDir, "catalog").apply { mkdirs() }
        val dbFile = File(catalogDir, UNPACKED_DB_NAME)
        val markerFile = File(catalogDir, "$UNPACKED_DB_NAME.sha256")
        val assetSha = computeAssetSha256() ?: return dbFile.takeIf { it.exists() }
        val existingSha = runCatching { markerFile.readText(Charsets.UTF_8).trim() }.getOrNull()
        if (dbFile.exists() && existingSha == assetSha) {
            return dbFile
        }
        val tmpFile = File(catalogDir, "$UNPACKED_DB_NAME.tmp")
        val ok = runCatching {
            openCatalogAssetStream().use { raw ->
                val bis = java.io.BufferedInputStream(raw, 32_768)
                bis.mark(4)
                val hdr = ByteArray(2)
                val readHdr = bis.read(hdr)
                bis.reset()
                val isGzip = readHdr == 2 && hdr[0] == 0x1F.toByte() && hdr[1] == 0x8B.toByte()
                val stream = if (isGzip) GZIPInputStream(bis, 32_768) else bis
                stream.use { src ->
                    FileOutputStream(tmpFile).use { out -> src.copyTo(out, bufferSize = 32_768) }
                }
            }
            if (dbFile.exists()) dbFile.delete()
            tmpFile.renameTo(dbFile)
        }.getOrDefault(false)
        if (!ok) {
            tmpFile.delete()
            return null
        }
        markerFile.writeText(assetSha, Charsets.UTF_8)
        return dbFile
    }

    private fun openCatalogAssetStream() = runCatching {
        appContext.assets.open(assetName)
    }.getOrElse {
        appContext.assets.open(assetName.removeSuffix(".gz"))
    }

    private fun computeAssetSha256(): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        openCatalogAssetStream().use { inp ->
            val buf = ByteArray(32_768)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        const val ASSET_FILE_NAME = "unified_iot_catalog.db.gz"
        private const val UNPACKED_DB_NAME = "unified_iot_catalog.db"
    }
}
