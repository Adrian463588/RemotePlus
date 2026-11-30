package com.remoteplus.core.database

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.remoteplus.core.model.AiChatSession
import com.remoteplus.core.model.AiStoredMessage
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.WorkspaceStorageMode
import com.remoteplus.core.model.WorkspaceStorageStatus
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SafModelDocument(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val sourceLabel: String = "SAF Workspace",
)

data class WorkspaceOperationResult(
    val success: Boolean,
    val summary: String,
    val warnings: List<String> = emptyList(),
)

/**
 * Folder-based SAF workspace manager (`RemotePlus/{models,devices,profiles,automation,energy,ai,settings,backups}`).
 * Keeps Room + Keystore credentials strictly separate and never opens SQLite directly on SAF URIs.
 */
class SafWorkspaceManager(
    private val context: Context,
    private val deviceRepository: DeviceRepository,
    private val smartHomeRepository: SmartHomeRepository,
    private val aiChatRepository: AiChatRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var autoSyncObserverStarted = false
    private var debounceSyncJob: Job? = null

    private val mutableStatus = MutableStateFlow(WorkspaceStorageStatus())
    val status: StateFlow<WorkspaceStorageStatus> = mutableStatus.asStateFlow()

    suspend fun refreshStatus(): WorkspaceStorageStatus = withContext(ioDispatcher) {
        val prefs = preferencesRepository.preferences.first()
        val rawUri = prefs.safWorkspaceUri
        if (rawUri.isNullOrBlank()) {
            val status = WorkspaceStorageStatus(
                mode = WorkspaceStorageMode.APP_PRIVATE_ONLY,
                treeUri = null,
                displayPath = "App-private storage",
                subfolderReady = false,
                lastSyncedAtEpochMs = prefs.lastWorkspaceSyncEpochMs,
            )
            mutableStatus.value = status
            return@withContext status
        }
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull()
        val hasPerm = uri != null && hasPersistedRwPermission(uri)
        val rootDoc = if (hasPerm) resolveRemotePlusRoot(uri, createIfMissing = false) else null
        val ready = rootDoc != null && rootDoc.canWrite() && verifySubfoldersExist(rootDoc)
        val computed = if (!hasPerm || rootDoc == null || !rootDoc.canWrite()) {
            WorkspaceStorageStatus(
                mode = WorkspaceStorageMode.SAF_PERMISSION_MISSING,
                treeUri = rawUri,
                displayPath = prefs.safWorkspaceDisplayPath.ifBlank { rawUri },
                subfolderReady = false,
                lastSyncedAtEpochMs = prefs.lastWorkspaceSyncEpochMs,
                warningMessage = "SAF permission missing or folder unavailable. Reconnect workspace folder in Settings.",
            )
        } else {
            WorkspaceStorageStatus(
                mode = WorkspaceStorageMode.SAF_CONNECTED,
                treeUri = rawUri,
                displayPath = prefs.safWorkspaceDisplayPath.ifBlank { rootDoc.name ?: "RemotePlus" },
                subfolderReady = ready,
                lastSyncedAtEpochMs = prefs.lastWorkspaceSyncEpochMs,
                lastRestoreSummary = mutableStatus.value.lastRestoreSummary,
            )
        }
        mutableStatus.value = computed
        computed
    }

    suspend fun attachWorkspaceFolder(treeUri: Uri): WorkspaceOperationResult = withContext(ioDispatcher) {
        syncMutex.withLock {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }

            val root = resolveRemotePlusRoot(treeUri, createIfMissing = true)
                ?: return@withLock WorkspaceOperationResult(
                    success = false,
                    summary = "Selected folder could not be opened or written via SAF.",
                ).also {
                    mutableStatus.value = WorkspaceStorageStatus(
                        mode = WorkspaceStorageMode.SAF_PERMISSION_MISSING,
                        treeUri = treeUri.toString(),
                        warningMessage = it.summary,
                    )
                }

            val createdOk = ensureAllSubfolders(root)
            val displayPath = buildDisplayPath(root, treeUri)
            preferencesRepository.setSafWorkspace(treeUri.toString(), displayPath)

            val restoreResult = restoreLocked(root)
            val syncResult = writeSnapshotLocked(root)

            val warnings = restoreResult.warnings + syncResult.warnings
            val summary = buildString {
                append("Workspace ready: ").append(displayPath)
                if (restoreResult.summary.isNotBlank()) append(" · ").append(restoreResult.summary)
                if (!createdOk) append(" · Some subfolders failed to create")
            }
            mutableStatus.value = WorkspaceStorageStatus(
                mode = WorkspaceStorageMode.SAF_CONNECTED,
                treeUri = treeUri.toString(),
                displayPath = displayPath,
                subfolderReady = createdOk,
                lastSyncedAtEpochMs = preferencesRepository.preferences.first().lastWorkspaceSyncEpochMs,
                lastRestoreSummary = restoreResult.summary,
                warningMessage = warnings.firstOrNull(),
            )
            WorkspaceOperationResult(
                success = createdOk && syncResult.success,
                summary = summary,
                warnings = warnings,
            )
        }
    }

    suspend fun useAppPrivateOnly() {
        preferencesRepository.setSafWorkspace(null, "")
        refreshStatus()
    }

    fun scheduleSync() {
        debounceSyncJob?.cancel()
        debounceSyncJob = scope.launch {
            delay(1_800L)
            val prefs = preferencesRepository.preferences.first()
            if (prefs.safAutoSyncEnabled && !prefs.safWorkspaceUri.isNullOrBlank()) {
                syncNow()
            }
        }
    }

    fun startAutoSyncObserver() {
        if (autoSyncObserverStarted) return
        autoSyncObserverStarted = true
        scope.launch { refreshStatus() }
        scope.launch {
            merge(
                deviceRepository.observeDevices().drop(1),
                smartHomeRepository.observeIotDevices().drop(1),
                smartHomeRepository.observeAutomationRules().drop(1),
                smartHomeRepository.observeScenes().drop(1),
                aiChatRepository.observeSessions().drop(1),
            ).collect {
                scheduleSync()
            }
        }
    }

    suspend fun syncNow(): WorkspaceOperationResult = withContext(ioDispatcher) {
        syncMutex.withLock {
            val prefs = preferencesRepository.preferences.first()
            val rawUri = prefs.safWorkspaceUri
            if (rawUri.isNullOrBlank()) {
                refreshStatus()
                return@withLock WorkspaceOperationResult(false, "App-private storage active; no SAF workspace selected.")
            }
            val uri = runCatching { Uri.parse(rawUri) }.getOrNull()
                ?: return@withLock WorkspaceOperationResult(false, "Invalid SAF URI.")
            if (!hasPersistedRwPermission(uri)) {
                val msg = "SAF write permission revoked. Reconnect workspace folder in Settings."
                mutableStatus.value = mutableStatus.value.copy(
                    mode = WorkspaceStorageMode.SAF_PERMISSION_MISSING,
                    warningMessage = msg,
                )
                return@withLock WorkspaceOperationResult(false, msg)
            }
            val root = resolveRemotePlusRoot(uri, createIfMissing = true)
                ?: return@withLock WorkspaceOperationResult(false, "Unable to access RemotePlus folder.")
            ensureAllSubfolders(root)
            val result = writeSnapshotLocked(root)
            val now = System.currentTimeMillis()
            if (result.success) {
                preferencesRepository.setLastWorkspaceSync(now)
            }
            mutableStatus.value = WorkspaceStorageStatus(
                mode = WorkspaceStorageMode.SAF_CONNECTED,
                treeUri = rawUri,
                displayPath = prefs.safWorkspaceDisplayPath.ifBlank { root.name ?: "RemotePlus" },
                subfolderReady = true,
                lastSyncedAtEpochMs = if (result.success) now else prefs.lastWorkspaceSyncEpochMs,
                lastRestoreSummary = mutableStatus.value.lastRestoreSummary,
                warningMessage = result.warnings.firstOrNull(),
            )
            result
        }
    }

    suspend fun restoreNow(): WorkspaceOperationResult = withContext(ioDispatcher) {
        syncMutex.withLock {
            val prefs = preferencesRepository.preferences.first()
            val rawUri = prefs.safWorkspaceUri
                ?: return@withLock WorkspaceOperationResult(false, "No SAF workspace folder attached.")
            val uri = runCatching { Uri.parse(rawUri) }.getOrNull()
                ?: return@withLock WorkspaceOperationResult(false, "Invalid SAF workspace URI.")
            if (!hasPersistedRwPermission(uri)) {
                mutableStatus.value = mutableStatus.value.copy(
                    mode = WorkspaceStorageMode.SAF_PERMISSION_MISSING,
                    warningMessage = "SAF permission revoked.",
                )
                return@withLock WorkspaceOperationResult(false, "SAF permission missing.")
            }
            val root = resolveRemotePlusRoot(uri, createIfMissing = false)
                ?: return@withLock WorkspaceOperationResult(false, "RemotePlus folder not found.")
            val result = restoreLocked(root)
            mutableStatus.value = mutableStatus.value.copy(
                lastRestoreSummary = result.summary,
                warningMessage = result.warnings.firstOrNull(),
            )
            result
        }
    }

    suspend fun findModelInSaf(preferredFileName: String = DEFAULT_MODEL_FILE_NAME): SafModelDocument? {
        val all = listModelsInSaf()
        return all.firstOrNull { it.fileName.equals(preferredFileName, ignoreCase = true) } ?: all.firstOrNull()
    }

    suspend fun listModelsInSaf(): List<SafModelDocument> = withContext(ioDispatcher) {
        val prefs = preferencesRepository.preferences.first()
        val found = ArrayList<SafModelDocument>()
        val seenNames = HashSet<String>()

        fun scanDir(dir: DocumentFile, label: String, depth: Int) {
            dir.listFiles().forEach { child ->
                if (child.isFile) {
                    val name = child.name.orEmpty()
                    if (name.endsWith(".litertlm", ignoreCase = true) && child.length() > 0L) {
                        if (seenNames.add(name.lowercase())) {
                            found.add(SafModelDocument(child.uri, name, child.length(), label))
                        }
                    }
                } else if (child.isDirectory && depth < 1) {
                    scanDir(child, label, depth + 1)
                }
            }
        }

        prefs.safWorkspaceUri?.let { rawUri ->
            runCatching { Uri.parse(rawUri) }.getOrNull()?.let { treeUri ->
                resolveRemotePlusRoot(treeUri, createIfMissing = false)
                    ?.findFile("models")
                    ?.takeIf { it.isDirectory }
                    ?.let { scanDir(it, "SAF Workspace", depth = 0) }
            }
        }
        prefs.externalSafModelsUri?.let { rawExt ->
            runCatching { Uri.parse(rawExt) }.getOrNull()?.let { extUri ->
                DocumentFile.fromTreeUri(context, extUri)
                    ?.takeIf { it.isDirectory }
                    ?.let { scanDir(it, "External SAF / Edge Gallery", depth = 0) }
            }
        }
        found.sortedBy { it.fileName.lowercase() }
    }

    fun openModelInputStream(uri: Uri): InputStream? =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    suspend fun copyModelFileToSaf(
        sourceFile: File,
        fileName: String,
        sha256Hex: String,
    ): Boolean = withContext(ioDispatcher) {
        if (!sourceFile.exists() || !sourceFile.isFile) return@withContext false
        syncMutex.withLock {
            val prefs = preferencesRepository.preferences.first()
            val rawUri = prefs.safWorkspaceUri ?: return@withLock false
            val treeUri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return@withLock false
            if (!hasPersistedRwPermission(treeUri)) return@withLock false
            val root = resolveRemotePlusRoot(treeUri, createIfMissing = true) ?: return@withLock false
            val modelsDir = getOrCreateDir(root, "models") ?: return@withLock false

            val existing = modelsDir.findFile(fileName)
            if (existing != null && existing.length() == sourceFile.length()) {
                writeTextDocument(modelsDir, "$fileName.sha256", sha256Hex, "text/plain")
                return@withLock true
            }
            existing?.delete()
            val doc = modelsDir.createFile("application/octet-stream", fileName) ?: return@withLock false
            val copied = runCatching {
                context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                    out.flush()
                } ?: return@runCatching false
                true
            }.getOrDefault(false)
            if (copied) {
                writeTextDocument(modelsDir, "$fileName.sha256", sha256Hex, "text/plain")
            }
            copied
        }
    }

    private suspend fun writeSnapshotLocked(root: DocumentFile): WorkspaceOperationResult {
        val now = System.currentTimeMillis()
        val irDevices = deviceRepository.observeDevices().first()
        val customProfiles = deviceRepository.observeCustomProfiles().first()
        val homes = smartHomeRepository.observeHomes().first()
        val activeHomeId = preferencesRepository.preferences.first().activeHomeId
        val rooms = homes.flatMap { smartHomeRepository.observeRooms(it.id).first() }
            .ifEmpty { smartHomeRepository.observeRooms(activeHomeId).first() }
        val groups = homes.flatMap { smartHomeRepository.observeDeviceGroups(it.id).first() }
        val smartDevices = smartHomeRepository.observeIotDevices().first()
        val rules = smartHomeRepository.listAutomationRules()
        val scenes = smartHomeRepository.observeScenes().first()
        val aggregates = smartDevices.flatMap { smartHomeRepository.observeEnergyAggregates(it.id, EnergyPeriod.DAY).first() }
        val aiSessions = aiChatRepository.listSessions()
        val aiMessages = aiChatRepository.listAllMessages()
        val prefs = preferencesRepository.preferences.first()
        val nonSecretPrefs = SafNonSecretPreferences(
            language = prefs.language.tag,
            theme = prefs.theme.name,
            tariffIdrPerKwh = prefs.tariffIdrPerKwh,
            showEnergyCard = prefs.showEnergyCard,
            showIndoorEnvCard = prefs.showIndoorEnvCard,
            showQuickScenesCard = prefs.showQuickScenesCard,
            solarLatitude = prefs.solarLatitude,
            solarLongitude = prefs.solarLongitude,
        )

        val snapshot = SafWorkspaceSnapshot(
            infraredDevices = irDevices,
            smartDevices = smartDevices,
            homes = homes,
            rooms = rooms,
            groups = groups,
            customProfiles = customProfiles,
            automationRules = rules,
            scenes = scenes,
            energyAggregates = aggregates,
            aiSessions = aiSessions,
            aiMessages = aiMessages,
            preferences = nonSecretPrefs,
        )

        val warnings = mutableListOf<String>()
        val writes = listOf(
            "devices/infrared" to ("devices.json" to SafWorkspaceCodec.encodeSection(irDevices.map(SafInfraredDeviceDto::fromDomain), "infrared-devices", now)),
            "devices/smart_home" to ("devices.json" to SafWorkspaceCodec.encodeSection(smartDevices.map(SafSmartDeviceDto::fromDomain), "smart-devices", now)),
            "profiles/ac" to ("custom_profiles.json" to SafWorkspaceCodec.encodeSection(customProfiles.filter { it.category == DeviceCategory.AC }.map(SafCustomProfileDto::fromDomain), "profiles-ac", now)),
            "profiles/tv" to ("custom_profiles.json" to SafWorkspaceCodec.encodeSection(customProfiles.filter { it.category == DeviceCategory.TV }.map(SafCustomProfileDto::fromDomain), "profiles-tv", now)),
            "profiles/others" to ("custom_profiles.json" to SafWorkspaceCodec.encodeSection(customProfiles.filter { it.category != DeviceCategory.AC && it.category != DeviceCategory.TV }.map(SafCustomProfileDto::fromDomain), "profiles-others", now)),
            "automation" to ("rules.json" to SafWorkspaceCodec.encodeSection(rules.map(SafAutomationRuleDto::fromDomain), "automation-rules", now)),
            "automation" to ("scenes.json" to SafWorkspaceCodec.encodeSection(scenes.map(SafSceneDto::fromDomain), "automation-scenes", now)),
            "energy" to ("aggregates.json" to SafWorkspaceCodec.encodeSection(aggregates.map(SafEnergyAggregateDto::fromDomain), "energy-aggregates", now)),
            "ai/sessions" to ("sessions.json" to SafWorkspaceCodec.encodeSection(aiMessages.map { SafAiMessageDto(it.id, it.sessionId, it.fromUser, it.text, it.toolResultsJson, it.originPrompt, it.timestampEpochMs) }, "ai-messages", now)),
            "settings" to ("preferences.json" to SafWorkspaceCodec.encodeSection(nonSecretPrefs, "settings-preferences", now)),
            "backups" to ("snapshot-latest.json" to SafWorkspaceCodec.encodeEnvelope(snapshot, "snapshot-latest", now)),
        )

        writes.forEach { (relDir, fileAndJson) ->
            val dir = resolveNestedDir(root, relDir, create = true)
            if (dir == null || !writeTextDocument(dir, fileAndJson.first, fileAndJson.second, "application/json")) {
                warnings += "Failed writing $relDir/${fileAndJson.first}"
            }
        }

        return WorkspaceOperationResult(
            success = warnings.isEmpty(),
            summary = if (warnings.isEmpty()) "Synced ${irDevices.size} IR + ${smartDevices.size} IoT to SAF" else warnings.first(),
            warnings = warnings,
        )
    }

    private suspend fun restoreLocked(root: DocumentFile): WorkspaceOperationResult {
        val warnings = mutableListOf<String>()
        val snapshotDoc = resolveNestedDir(root, "backups", create = false)?.findFile("snapshot-latest.json")
        var snapshot: SafWorkspaceSnapshot? = null
        if (snapshotDoc != null && snapshotDoc.isFile && snapshotDoc.length() > 0L) {
            val raw = readTextDocument(snapshotDoc)
            if (raw != null) {
                when (val decoded = SafWorkspaceCodec.decodeEnvelope<SafWorkspaceSnapshot>(raw)) {
                    is SafDecodeResult.Valid -> snapshot = decoded.payload
                    is SafDecodeResult.Corrupted -> warnings += "Skipped corrupt snapshot-latest.json: ${decoded.reason}"
                }
            }
        }

        if (snapshot == null) {
            // Fall back cleanly to split domain files if snapshot-latest.json was missing or corrupt.
            val irDto = readSection<List<SafInfraredDeviceDto>>(root, "devices/infrared", "devices.json", warnings).orEmpty()
            val iotDto = readSection<List<SafSmartDeviceDto>>(root, "devices/smart_home", "devices.json", warnings).orEmpty()
            val rulesDto = readSection<List<SafAutomationRuleDto>>(root, "automation", "rules.json", warnings).orEmpty()
            val scenesDto = readSection<List<SafSceneDto>>(root, "automation", "scenes.json", warnings).orEmpty()
            val acProfiles = readSection<List<SafCustomProfileDto>>(root, "profiles/ac", "custom_profiles.json", warnings).orEmpty()
            val tvProfiles = readSection<List<SafCustomProfileDto>>(root, "profiles/tv", "custom_profiles.json", warnings).orEmpty()
            val otherProfiles = readSection<List<SafCustomProfileDto>>(root, "profiles/others", "custom_profiles.json", warnings).orEmpty()
            val prefsDto = readSection<SafNonSecretPreferences>(root, "settings", "preferences.json", warnings)
            val messagesDto = readSection<List<SafAiMessageDto>>(root, "ai/sessions", "sessions.json", warnings).orEmpty()
            if (irDto.isEmpty() && iotDto.isEmpty() && rulesDto.isEmpty() && scenesDto.isEmpty() && prefsDto == null && messagesDto.isEmpty()) {
                return WorkspaceOperationResult(
                    success = true,
                    summary = "New workspace initialized",
                    warnings = warnings,
                )
            }
            snapshot = SafWorkspaceSnapshot(
                infraredDevices = irDto.map { it.toDomain() },
                smartDevices = iotDto.map { it.toDomain() },
                customProfiles = (acProfiles + tvProfiles + otherProfiles).map { it.toDomain() },
                automationRules = rulesDto.map { it.toDomain() },
                scenes = scenesDto.map { it.toDomain() },
                aiMessages = messagesDto.map { AiStoredMessage(it.id, it.sessionId, it.fromUser, it.text, it.toolResultsJson, it.originPrompt, it.timestampEpochMs) },
                preferences = prefsDto ?: SafNonSecretPreferences(),
            )
        }

        var restoredCount = 0
        val existingIr = deviceRepository.observeDevices().first()
        val irSeen = existingIr.mapTo(HashSet()) { it.pairingId }
        snapshot.infraredDevices.forEach { d ->
            if (d.pairingId.isNotBlank() && irSeen.add(d.pairingId)) {
                deviceRepository.savePairedDevice(d.copy(id = 0L))
                restoredCount++
            }
        }

        val existingCustom = deviceRepository.observeCustomProfiles().first().mapTo(HashSet()) { it.profileId }
        snapshot.customProfiles.forEach { cp ->
            if (existingCustom.add(cp.profileId)) {
                deviceRepository.saveCustomProfile(cp)
                restoredCount++
            }
        }

        val existingHomes = smartHomeRepository.observeHomes().first().associateBy { it.name.lowercase() }
        snapshot.homes.forEach { h ->
            if (!h.isDefault && h.name.lowercase() !in existingHomes) {
                smartHomeRepository.saveHome(Home(name = h.name, timezoneId = h.timezoneId, createdAtEpochMs = h.createdAtEpochMs))
            }
        }

        val existingRooms = smartHomeRepository.observeRooms(1L).first().mapTo(HashSet()) { it.name.lowercase() }
        snapshot.rooms.forEach { r ->
            if (r.name.lowercase() !in existingRooms) {
                smartHomeRepository.saveRoom(HomeRoom(homeId = 1L, name = r.name, sortOrder = r.sortOrder))
                existingRooms.add(r.name.lowercase())
            }
        }

        val existingIot = smartHomeRepository.observeIotDevices().first()
        val iotSeen = existingIot.mapTo(HashSet()) { "${it.externalId}|${it.transportType.name}" }
        snapshot.smartDevices.forEach { d ->
            if (iotSeen.add("${d.externalId}|${d.transportType.name}")) {
                smartHomeRepository.saveIotDevice(d.copy(id = 0L, homeId = 1L))
                restoredCount++
            }
        }

        val existingRules = smartHomeRepository.listAutomationRules().mapTo(HashSet()) { it.name.lowercase() }
        snapshot.automationRules.forEach { r ->
            if (r.name.lowercase() !in existingRules) {
                smartHomeRepository.saveAutomationRule(r.copy(id = 0L, homeId = 1L))
                existingRules.add(r.name.lowercase())
                restoredCount++
            }
        }

        val existingScenes = smartHomeRepository.observeScenes().first().mapTo(HashSet()) { it.name.lowercase() }
        snapshot.scenes.forEach { s ->
            if (s.name.lowercase() !in existingScenes) {
                smartHomeRepository.saveScene(s.copy(id = 0L, homeId = 1L))
                existingScenes.add(s.name.lowercase())
                restoredCount++
            }
        }

        if (snapshot.aiSessions.isNotEmpty() || snapshot.aiMessages.isNotEmpty()) {
            val sessionsToRestore = snapshot.aiSessions.ifEmpty {
                listOf(AiChatSession(id = 1L, title = "Restored Session"))
            }
            aiChatRepository.importRestored(sessionsToRestore, snapshot.aiMessages)
        }

        val p = snapshot.preferences
        AppLanguage.entries.firstOrNull { it.tag.equals(p.language, ignoreCase = true) || it.name == p.language }
            ?.let { preferencesRepository.setLanguage(it) }
        AppThemePreference.entries.firstOrNull { it.name == p.theme }
            ?.let { preferencesRepository.setTheme(it) }
        preferencesRepository.setTariffIdrPerKwh(p.tariffIdrPerKwh)
        preferencesRepository.setDashboardCards(p.showEnergyCard, p.showIndoorEnvCard, p.showQuickScenesCard)
        preferencesRepository.setSolarCoordinates(p.solarLatitude, p.solarLongitude)

        return WorkspaceOperationResult(
            success = true,
            summary = if (restoredCount > 0) "Restored $restoredCount items" else "Workspace synchronized",
            warnings = warnings,
        )
    }

    private inline fun <reified T> readSection(
        root: DocumentFile,
        relDir: String,
        fileName: String,
        warnings: MutableList<String>,
    ): T? {
        val doc = resolveNestedDir(root, relDir, create = false)?.findFile(fileName) ?: return null
        if (!doc.isFile || doc.length() <= 0L) return null
        val raw = readTextDocument(doc) ?: return null
        return when (val res = SafWorkspaceCodec.decodeEnvelope<T>(raw)) {
            is SafDecodeResult.Valid -> res.payload
            is SafDecodeResult.Corrupted -> {
                warnings += "Skipped corrupt $relDir/$fileName"
                null
            }
        }
    }

    private fun hasPersistedRwPermission(uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }

    private fun resolveRemotePlusRoot(treeUri: Uri, createIfMissing: Boolean): DocumentFile? {
        val picked = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!picked.exists() || !picked.isDirectory) return null
        if (picked.name.equals("RemotePlus", ignoreCase = true)) return picked
        val child = picked.findFile("RemotePlus")?.takeIf { it.isDirectory }
        if (child != null) return child
        return if (createIfMissing && picked.canWrite()) picked.createDirectory("RemotePlus") else null
    }

    private fun ensureAllSubfolders(root: DocumentFile): Boolean {
        return REQUIRED_SUBFOLDERS.all { rel -> resolveNestedDir(root, rel, create = true) != null }
    }

    private fun verifySubfoldersExist(root: DocumentFile): Boolean {
        return REQUIRED_SUBFOLDERS.all { rel -> resolveNestedDir(root, rel, create = false) != null }
    }

    private fun resolveNestedDir(root: DocumentFile, relPath: String, create: Boolean): DocumentFile? {
        var current = root
        for (segment in relPath.split('/')) {
            if (segment.isBlank()) continue
            current = if (create) {
                getOrCreateDir(current, segment) ?: return null
            } else {
                current.findFile(segment)?.takeIf { it.isDirectory } ?: return null
            }
        }
        return current
    }

    private fun getOrCreateDir(parent: DocumentFile, name: String): DocumentFile? {
        val existing = parent.findFile(name)
        if (existing != null && existing.isDirectory) return existing
        return if (parent.canWrite()) parent.createDirectory(name) else null
    }

    private fun writeTextDocument(dir: DocumentFile, fileName: String, content: String, mimeType: String): Boolean {
        val doc = dir.findFile(fileName)?.takeIf { it.isFile }
            ?: dir.createFile(mimeType, fileName)
            ?: return false
        return runCatching {
            context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    private fun readTextDocument(doc: DocumentFile): String? =
        runCatching {
            context.contentResolver.openInputStream(doc.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()

    private fun buildDisplayPath(root: DocumentFile, treeUri: Uri): String {
        val docName = root.name ?: "RemotePlus"
        val seg = treeUri.lastPathSegment?.substringAfter(':', "")?.trim('/')
        return if (!seg.isNullOrBlank()) {
            if (seg.endsWith("RemotePlus", ignoreCase = true)) seg else "$seg/RemotePlus"
        } else {
            docName
        }
    }

    companion object {
        const val DEFAULT_MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"
        val REQUIRED_SUBFOLDERS = listOf(
            "models",
            "devices/infrared",
            "devices/smart_home",
            "profiles/ac",
            "profiles/tv",
            "profiles/others",
            "automation",
            "energy",
            "ai/sessions",
            "settings",
            "backups",
        )
    }
}
