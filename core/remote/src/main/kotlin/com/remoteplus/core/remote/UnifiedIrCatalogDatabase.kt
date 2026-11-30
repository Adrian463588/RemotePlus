package com.remoteplus.core.remote

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.remoteplus.core.model.DeviceCategory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Unpacks and serves `assets/unified_ir_catalog.db.gz` atomically into `noBackupFilesDir/catalog/`,
 * completely isolated from Room user paired devices (`remoteplus.db`).
 */
class UnifiedIrCatalogDatabase(
    private val context: Context,
    private val assetName: String = ASSET_FILE_NAME,
) : CatalogSqlSource {
    private val appContext = context.applicationContext
    private val lock = Any()
    @Volatile
    private var db: SQLiteDatabase? = null

    override fun isReady(): Boolean = getReadableDb() != null

    override fun metaValue(key: String): String? {
        val sqlite = getReadableDb() ?: return null
        return sqlite.rawQuery("SELECT value FROM catalog_meta WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    override fun categories(): List<CatalogCategorySummary> {
        val sqlite = getReadableDb() ?: return emptyList()
        val list = ArrayList<CatalogCategorySummary>(32)
        sqlite.rawQuery(
            "SELECT category_key, label_en, label_id, is_core, sort_order, profile_count FROM categories WHERE profile_count > 0 ORDER BY sort_order ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    CatalogCategorySummary(
                        categoryKey = c.getString(0),
                        labelEn = c.getString(1),
                        labelId = c.getString(2),
                        isCore = c.getInt(3) != 0,
                        sortOrder = c.getInt(4),
                        profileCount = c.getInt(5),
                    ),
                )
            }
        }
        return list
    }

    override fun sources(): List<CatalogSourceAttribution> {
        val sqlite = getReadableDb() ?: return emptyList()
        val sql = """
            SELECT s.repo_key, s.repo_name, s.repo_url, s.commit_sha, s.license_spdx, s.attribution_note, COUNT(p.id)
            FROM sources s LEFT JOIN profiles p ON p.source_id = s.id
            GROUP BY s.id ORDER BY COUNT(p.id) DESC
        """.trimIndent()
        val list = ArrayList<CatalogSourceAttribution>(16)
        sqlite.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    CatalogSourceAttribution(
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
        return list
    }

    override fun brandsForCategory(categoryKey: String, query: String): List<CatalogBrandSummary> {
        val sqlite = getReadableDb() ?: return emptyList()
        val trimmed = query.trim().lowercase()
        val args = ArrayList<String>(2).apply { add(categoryKey) }
        val qClause = if (trimmed.isNotEmpty()) {
            args.add("%$trimmed%")
            args.add("%$trimmed%")
            "AND (b.norm_name LIKE ? OR LOWER(b.aliases_text) LIKE ?)"
        } else {
            ""
        }
        val sql = """
            SELECT b.id, b.canonical_name, b.aliases_text, COUNT(p.id) AS cnt
            FROM profiles p
            INNER JOIN brands b ON b.id = p.brand_id
            WHERE p.category_key = ? $qClause
            GROUP BY b.id
            ORDER BY cnt DESC, b.canonical_name COLLATE NOCASE ASC
        """.trimIndent()
        val list = ArrayList<CatalogBrandSummary>(128)
        sqlite.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                list.add(CatalogBrandSummary(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3)))
            }
        }
        return list
    }

    override fun searchProfilesPage(
        categoryKey: String?,
        brand: String?,
        query: String,
        page: Int,
        pageSize: Int,
    ): PagedCatalogResult<CatalogProfileSummary> {
        val sqlite = getReadableDb() ?: return PagedCatalogResult(emptyList(), page, pageSize, 0, false)
        val safePage = page.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(1, 200)
        val clauses = ArrayList<String>(4)
        val args = ArrayList<String>(4)
        if (!categoryKey.isNullOrBlank()) {
            clauses.add("p.category_key = ?")
            args.add(categoryKey)
        }
        if (!brand.isNullOrBlank()) {
            val bTrim = brand.trim()
            clauses.add("(p.brand_name = ? COLLATE NOCASE OR LOWER(b.aliases_text) LIKE ?)")
            args.add(bTrim)
            args.add("%${bTrim.lowercase()}%")
        }
        if (query.isNotBlank()) {
            val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(4)
            tokens.forEach { tok ->
                clauses.add("p.search_text LIKE ?")
                args.add("%$tok%")
            }
        }
        val where = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        val countSql = "SELECT COUNT(*) FROM profiles p INNER JOIN brands b ON b.id = p.brand_id $where"
        val total = sqlite.rawQuery(countSql, args.toTypedArray()).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val querySql = """
            SELECT p.id, p.profile_key, p.category_key, p.brand_name, p.model_name, p.protocol_summary,
                   p.carrier_hz, p.encoding_type, p.signal_count, p.action_preview,
                   p.license_spdx, s.repo_name, s.repo_url, s.commit_sha, p.source_path, p.source_sha256
            FROM profiles p
            INNER JOIN brands b ON b.id = p.brand_id
            INNER JOIN sources s ON s.id = p.source_id
            $where
            ORDER BY p.signal_count DESC, p.brand_name COLLATE NOCASE ASC, p.model_name COLLATE NOCASE ASC
            LIMIT ? OFFSET ?
        """.trimIndent()
        val pagedArgs = args + listOf(safeSize.toString(), (safePage * safeSize).toString())
        val items = ArrayList<CatalogProfileSummary>(safeSize)
        sqlite.rawQuery(querySql, pagedArgs.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val catKey = c.getString(2)
                items.add(
                    CatalogProfileSummary(
                        id = c.getLong(0),
                        profileKey = c.getString(1),
                        category = DeviceCategory.fromCatalogKey(catKey),
                        categoryKey = catKey,
                        brand = c.getString(3),
                        model = c.getString(4),
                        protocolSummary = c.getString(5),
                        carrierHz = c.getInt(6),
                        encodingType = c.getString(7),
                        signalCount = c.getInt(8),
                        actionPreview = c.getString(9).split(',').filter { it.isNotBlank() },
                        licenseSpdx = c.getString(10),
                        sourceRepoName = c.getString(11),
                        sourceRepoUrl = c.getString(12),
                        sourceCommitSha = c.getString(13),
                        sourcePath = c.getString(14),
                        sourceSha256 = c.getString(15),
                    ),
                )
            }
        }
        val hasMore = (safePage + 1) * safeSize < total
        return PagedCatalogResult(items, safePage, safeSize, total, hasMore)
    }

    override fun findProfileSummary(profileKey: String): CatalogProfileSummary? {
        val sqlite = getReadableDb() ?: return null
        val sql = """
            SELECT p.id, p.profile_key, p.category_key, p.brand_name, p.model_name, p.protocol_summary,
                   p.carrier_hz, p.encoding_type, p.signal_count, p.action_preview,
                   p.license_spdx, s.repo_name, s.repo_url, s.commit_sha, p.source_path, p.source_sha256
            FROM profiles p INNER JOIN sources s ON s.id = p.source_id
            WHERE p.profile_key = ?
        """.trimIndent()
        return sqlite.rawQuery(sql, arrayOf(profileKey)).use { c ->
            if (!c.moveToFirst()) null else {
                val catKey = c.getString(2)
                CatalogProfileSummary(
                    id = c.getLong(0),
                    profileKey = c.getString(1),
                    category = DeviceCategory.fromCatalogKey(catKey),
                    categoryKey = catKey,
                    brand = c.getString(3),
                    model = c.getString(4),
                    protocolSummary = c.getString(5),
                    carrierHz = c.getInt(6),
                    encodingType = c.getString(7),
                    signalCount = c.getInt(8),
                    actionPreview = c.getString(9).split(',').filter { it.isNotBlank() },
                    licenseSpdx = c.getString(10),
                    sourceRepoName = c.getString(11),
                    sourceRepoUrl = c.getString(12),
                    sourceCommitSha = c.getString(13),
                    sourcePath = c.getString(14),
                    sourceSha256 = c.getString(15),
                )
            }
        }
    }

    override fun candidateProfileKeys(profileKey: String, limit: Int): List<String> {
        val sqlite = getReadableDb() ?: return listOf(profileKey)
        val summary = findProfileSummary(profileKey) ?: return listOf(profileKey)
        val sql = """
            SELECT profile_key FROM profiles
            WHERE category_key = ? AND brand_name = ? COLLATE NOCASE AND profile_key != ?
            ORDER BY signal_count DESC, model_name COLLATE NOCASE ASC
            LIMIT ?
        """.trimIndent()
        val list = ArrayList<String>(limit + 1).apply { add(profileKey) }
        sqlite.rawQuery(sql, arrayOf(summary.categoryKey, summary.brand, profileKey, limit.coerceIn(1, 64).toString())).use { c ->
            while (c.moveToNext()) list.add(c.getString(0))
        }
        return list
    }

    override fun loadProfileSignals(profileKey: String): List<CatalogSignalRecord> {
        val sqlite = getReadableDb() ?: return emptyList()
        val sql = """
            SELECT ps.seq_index, ps.button_name, ps.canonical_action, ps.carrier_hz,
                   sf.timings_varint, ps.manual_protocol_id, ps.addr_val, ps.cmd_val
            FROM profile_signals ps
            INNER JOIN profiles p ON p.id = ps.profile_id
            LEFT JOIN signal_frames sf ON sf.frame_id = ps.frame_id
            WHERE p.profile_key = ?
            ORDER BY ps.seq_index ASC
        """.trimIndent()
        val out = ArrayList<CatalogSignalRecord>(32)
        sqlite.rawQuery(sql, arrayOf(profileKey)).use { c ->
            while (c.moveToNext()) {
                val blob = if (c.isNull(4)) null else c.getBlob(4)
                val protoId = if (c.isNull(5)) null else c.getInt(5)
                val addr = if (c.isNull(6)) null else c.getInt(6)
                val cmd = if (c.isNull(7)) null else c.getInt(7)
                val timings = if (blob != null) runCatching { decodeLeb128Varints(blob) }.getOrNull() else null
                out.add(
                    CatalogSignalRecord(
                        seqIndex = c.getInt(0),
                        buttonName = c.getString(1),
                        canonicalAction = c.getString(2),
                        carrierHz = c.getInt(3),
                        rawTimingsUs = timings,
                        manualProtocolId = protoId,
                        addrVal = addr,
                        cmdVal = cmd,
                    ),
                )
            }
        }
        return out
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
        val unpackedOk = runCatching {
            openCatalogAssetStream().use { raw ->
                val bis = java.io.BufferedInputStream(raw, 32_768)
                bis.mark(4)
                val hdr = ByteArray(2)
                val readHdr = bis.read(hdr)
                bis.reset()
                val isGzip = readHdr == 2 && hdr[0] == 0x1F.toByte() && hdr[1] == 0x8B.toByte()
                val stream = if (isGzip) GZIPInputStream(bis, 32_768) else bis
                stream.use { src ->
                    FileOutputStream(tmpFile).use { out ->
                        src.copyTo(out, bufferSize = 32_768)
                    }
                }
            }
            if (dbFile.exists()) dbFile.delete()
            tmpFile.renameTo(dbFile)
        }.getOrDefault(false)
        if (!unpackedOk) {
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
        openCatalogAssetStream().use { input ->
            val buf = ByteArray(32_768)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        const val ASSET_FILE_NAME = "unified_ir_catalog.db.gz"
        private const val UNPACKED_DB_NAME = "unified_ir_catalog.db"
    }
}
