package com.remoteplus.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.ai.EdgeGalleryIntegration
import com.remoteplus.core.ai.EdgeGalleryStatus
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.LocalAiServerProbeResult
import com.remoteplus.core.ai.LocalOpenAiServerAiClient
import com.remoteplus.core.ai.SafModelManager
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.database.UserPreferences
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.iot.catalog.IotCatalogSourceAttribution
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.WorkspaceStorageStatus
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import com.remoteplus.core.remote.CatalogSourceAttribution
import com.remoteplus.core.remote.SafImportResult
import com.remoteplus.core.remote.SafProfileCodec
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ToolsSettingsUiState(
    val modelStatus: LocalModelStatus = LocalModelStatus.NotImported,
    val discoveredModels: List<ModelMetadata> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val workspaceStatus: WorkspaceStorageStatus = WorkspaceStorageStatus(),
    val recentReceipts: List<CommandReceipt> = emptyList(),
    val customProfiles: List<CustomProfile> = emptyList(),
    val statusBanner: String? = null,
    val isStatusPositive: Boolean = true,
    val activeHomeName: String = "My Smart Home",
    val roomCount: Int = 0,
    val canScheduleExactAlarms: Boolean = true,
    val irCapabilities: IrCapabilities? = null,
    val nativeBridgeStatus: NativeBridgeStatus? = null,
    val edgeGalleryStatus: EdgeGalleryStatus? = null,
    val irAttributions: List<CatalogSourceAttribution> = emptyList(),
    val iotAttributions: List<IotCatalogSourceAttribution> = emptyList(),
    val serverProbeModels: List<String> = emptyList(),
)

class ToolsSettingsViewModel(
    private val repository: DeviceRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val modelManager: SafModelManager,
    private val aiEngine: LiteRtAiEngine,
    private val smartRepo: SmartHomeRepository? = null,
    private val scheduler: AutomationScheduler? = null,
    private val workspaceManager: SafWorkspaceManager? = null,
    private val universalCatalog: UniversalDeviceCatalog? = null,
    private val unifiedIotCatalog: UnifiedIotCatalogRepository? = null,
    private val detectInfrared: () -> IrCapabilities = { IrCapabilities.NoEmitter },
    private val checkNativeBridge: () -> NativeBridgeStatus = { NativeBridgeStatus.LibraryUnavailable },
    private val appContext: Context? = null,
    private val localOpenAiClient: LocalOpenAiServerAiClient? = null,
) : ViewModel() {
    private val localMessage = MutableStateFlow<Pair<String?, Boolean>>(null to true)
    private val diagnosticsState = MutableStateFlow<Triple<IrCapabilities?, NativeBridgeStatus?, EdgeGalleryStatus?>>(Triple(null, null, null))
    private val attributionsState = MutableStateFlow<Pair<List<CatalogSourceAttribution>, List<IotCatalogSourceAttribution>>>(emptyList<CatalogSourceAttribution>() to emptyList())
    private val serverModelsState = MutableStateFlow<List<String>>(emptyList())

    private val smartSummary = combine(
        smartRepo?.observeHomes() ?: flowOf(emptyList()),
        smartRepo?.observeRooms(1L) ?: flowOf(emptyList()),
        workspaceManager?.status ?: flowOf(WorkspaceStorageStatus()),
    ) { homes, rooms, workspace ->
        Triple(homes, rooms, workspace)
    }

    private val modelAndPrefs = combine(
        modelManager.status,
        modelManager.discoveredModels,
        preferencesRepository.preferences,
        diagnosticsState,
        combine(attributionsState, serverModelsState) { a, s -> a to s },
    ) { model, discovered, prefs, diag, (attr, srvModels) ->
        ModelAndDiagnostics(model, discovered, prefs, diag, attr, srvModels)
    }

    private data class ModelAndDiagnostics(
        val model: LocalModelStatus,
        val discovered: List<ModelMetadata>,
        val prefs: UserPreferences,
        val diag: Triple<IrCapabilities?, NativeBridgeStatus?, EdgeGalleryStatus?>,
        val attr: Pair<List<CatalogSourceAttribution>, List<IotCatalogSourceAttribution>>,
        val serverModels: List<String>,
    )

    val uiState: StateFlow<ToolsSettingsUiState> = combine(
        modelAndPrefs,
        repository.observeRecentReceipts(50),
        repository.observeCustomProfiles(),
        combine(localMessage, smartSummary) { msg, smart -> msg to smart },
    ) { md, receipts, profiles, pair ->
        val (msgPair, smart) = pair
        val (banner, positive) = msgPair
        val (homes, rooms, workspace) = smart
        val activeHome = homes.firstOrNull { it.id == md.prefs.activeHomeId } ?: homes.firstOrNull()
        ToolsSettingsUiState(
            modelStatus = md.model,
            discoveredModels = md.discovered,
            preferences = md.prefs,
            workspaceStatus = workspace,
            recentReceipts = receipts,
            customProfiles = profiles,
            statusBanner = banner,
            isStatusPositive = positive,
            activeHomeName = activeHome?.name ?: "My Smart Home",
            roomCount = rooms.size,
            canScheduleExactAlarms = scheduler?.canScheduleExactAlarms() ?: true,
            irCapabilities = md.diag.first,
            nativeBridgeStatus = md.diag.second,
            edgeGalleryStatus = md.diag.third,
            irAttributions = md.attr.first,
            iotAttributions = md.attr.second,
            serverProbeModels = md.serverModels,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ToolsSettingsUiState(),
    )

    init {
        viewModelScope.launch { modelManager.refreshFromStorage() }
        refreshDiagnostics()
        loadAttributions()
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            val (ir, bridge, eg) = withContext(Dispatchers.IO) {
                Triple(
                    runCatching { detectInfrared() }.getOrElse { IrCapabilities.NoEmitter },
                    runCatching { checkNativeBridge() }.getOrElse { NativeBridgeStatus.LibraryUnavailable },
                    appContext?.let { runCatching { EdgeGalleryIntegration.inspect(it) }.getOrNull() },
                )
            }
            diagnosticsState.value = Triple(ir, bridge, eg)
        }
    }

    private fun loadAttributions() {
        viewModelScope.launch {
            val (irAttr, iotAttr) = withContext(Dispatchers.IO) {
                val ir = runCatching { universalCatalog?.unifiedCatalogOrNull()?.sourcesAttribution().orEmpty() }.getOrDefault(emptyList())
                val iot = runCatching { unifiedIotCatalog?.takeIf { it.isAvailable() }?.sourcesAttribution().orEmpty() }.getOrDefault(emptyList())
                ir to iot
            }
            attributionsState.value = irAttr to iotAttr
        }
    }

    fun selectLocalModel(fileName: String) {
        viewModelScope.launch {
            aiEngine.unloadModel()
            val status = modelManager.selectModel(fileName)
            localMessage.value = when (status) {
                is LocalModelStatus.Ready -> "Switched active local AI model to ${status.metadata.fileName}." to true
                is LocalModelStatus.Error -> status.message to false
                else -> "Updated model selection." to true
            }
        }
    }

    fun attachExternalModelsFolder(treeUri: String?) {
        viewModelScope.launch {
            preferencesRepository.setExternalSafModelsUri(treeUri)
            modelManager.refreshFromStorage()
            localMessage.value = if (treeUri != null) {
                "Attached external SAF AI models folder. Scanning for .litertlm bundles." to true
            } else {
                "Cleared external SAF AI models folder." to true
            }
        }
    }

    fun saveAndProbeEdgeAiServer(enabled: Boolean, url: String, modelName: String) {
        val cleanUrl = url.trim()
        val cleanModel = modelName.trim().ifEmpty { "gemma-4-e2b-it" }
        val client = localOpenAiClient
        if (enabled && client != null) {
            client.validateLocalEndpoint(cleanUrl)?.let { err ->
                localMessage.value = err to false
                return
            }
        }
        viewModelScope.launch {
            preferencesRepository.setEdgeAiServerConfig(enabled, cleanUrl, cleanModel)
            if (enabled && client != null) {
                when (val probe = client.probeServerModels(cleanUrl)) {
                    is LocalAiServerProbeResult.Ready -> {
                        serverModelsState.value = probe.models
                        val firstModel = probe.models.firstOrNull()
                        if (firstModel != null && cleanModel == "gemma-4-e2b-it") {
                            preferencesRepository.setEdgeAiServerConfig(true, cleanUrl, firstModel)
                        }
                        localMessage.value = "Local AI Server ready (${probe.models.size} model(s): ${probe.models.joinToString().ifBlank { "default" }})." to true
                    }
                    is LocalAiServerProbeResult.RejectedHost -> {
                        localMessage.value = probe.reason to false
                    }
                    is LocalAiServerProbeResult.Unreachable -> {
                        localMessage.value = "Saved server config, but endpoint is unreachable (${probe.reason}). Ensure Edge Gallery / local server is running." to false
                    }
                }
            } else {
                localMessage.value = "Saved local Edge AI Server settings." to true
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setTheme(theme: AppThemePreference) {
        viewModelScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun saveTariffIdr(tariffIdr: Double) {
        if (!tariffIdr.isFinite() || tariffIdr < 1.0) {
            localMessage.value = "Enter a valid IDR/kWh tariff (e.g. 1445)." to false
            return
        }
        viewModelScope.launch {
            preferencesRepository.setTariffIdrPerKwh(tariffIdr)
            localMessage.value = "Saved electricity tariff: Rp${"%.2f".format(tariffIdr)}/kWh." to true
        }
    }

    fun setAppLockPin(rawPin: String) {
        viewModelScope.launch {
            val ok = preferencesRepository.setAppLockPin(rawPin)
            localMessage.value = if (ok) {
                "Child Lock PIN saved locally (salted SHA-256)." to true
            } else {
                "PIN must be 4–12 digits." to false
            }
        }
    }

    fun clearAppLockPin() {
        viewModelScope.launch {
            preferencesRepository.clearAppLockPin()
            localMessage.value = "Child Lock PIN removed." to true
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricLockEnabled(enabled)
            localMessage.value = if (enabled) {
                "Biometric unlock enabled for Child Lock." to true
            } else {
                "Biometric unlock disabled; PIN will be used if configured." to true
            }
        }
    }

    fun importModelUri(uri: Uri) {
        viewModelScope.launch { modelManager.importModelFromUri(uri) }
    }

    fun startModelDownload() {
        viewModelScope.launch { modelManager.startModelDownload() }
    }

    fun pauseModelDownload() {
        viewModelScope.launch { modelManager.pauseModelDownload() }
    }

    fun resumeModelDownload() {
        viewModelScope.launch { modelManager.resumeModelDownload() }
    }

    fun cancelModelDownload() {
        viewModelScope.launch { modelManager.cancelModelDownload() }
    }

    fun retryModelDownload() {
        viewModelScope.launch { modelManager.retryModelDownload() }
    }

    fun attachWorkspaceFolder(uri: Uri) {
        val manager = workspaceManager ?: return
        viewModelScope.launch {
            val res = manager.attachWorkspaceFolder(uri)
            preferencesRepository.markStorageOnboardingCompleted()
            modelManager.refreshFromStorage()
            localMessage.value = res.summary to res.success
        }
    }

    fun useAppPrivateStorage() {
        val manager = workspaceManager ?: return
        viewModelScope.launch {
            manager.useAppPrivateOnly()
            localMessage.value = "Switched to app-private storage." to true
        }
    }

    fun syncWorkspaceNow() {
        val manager = workspaceManager ?: return
        viewModelScope.launch {
            val res = manager.syncNow()
            localMessage.value = res.summary to res.success
        }
    }

    fun restoreWorkspaceNow() {
        val manager = workspaceManager ?: return
        viewModelScope.launch {
            val res = manager.restoreNow()
            modelManager.refreshFromStorage()
            localMessage.value = res.summary to res.success
        }
    }

    fun setSafAutoSync(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSafAutoSyncEnabled(enabled) }
    }

    fun reportError(message: String) {
        localMessage.value = message to false
    }

    fun deleteModel() {
        viewModelScope.launch {
            aiEngine.unloadModel()
            modelManager.removeImportedModel()
            localMessage.value = "Removed imported local model." to true
        }
    }

    fun clearReceipts() {
        viewModelScope.launch {
            repository.clearCommandReceipts()
            localMessage.value = "Command history cleared." to true
        }
    }

    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val profiles = repository.observeCustomProfiles().first()
            if (profiles.isEmpty()) {
                localMessage.value = "No custom profiles to export yet. Save one from Manual IR Lab first." to false
                return@launch
            }
            val jsonText = SafProfileCodec.encodeBackupBundle(profiles, System.currentTimeMillis())
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonText.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Output stream unavailable")
            }.isSuccess
            localMessage.value = if (ok) {
                "Exported ${profiles.size} custom profile(s) via SAF." to true
            } else {
                "Failed to write JSON backup to selected URI." to false
            }
        }
    }

    fun importBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Stream unavailable")
            }.getOrNull()
            if (raw == null) {
                localMessage.value = "Unable to read selected JSON file." to false
                return@launch
            }
            when (val decoded = SafProfileCodec.decodeBackupBundle(raw)) {
                is SafImportResult.Rejected -> {
                    localMessage.value = "Import rejected: ${decoded.reason}" to false
                }
                is SafImportResult.Valid -> {
                    decoded.value.forEach { profile ->
                        repository.saveCustomProfile(profile)
                        repository.savePairedDevice(
                            PairedDevice(
                                pairingId = "custom-${profile.profileId}",
                                profileId = profile.profileId,
                                brand = "Custom IR",
                                model = profile.signals.first().protocol.label,
                                name = profile.name,
                                room = profile.room,
                                createdAtEpochMs = profile.createdAtEpochMs.takeIf { it > 0L }
                                    ?: System.currentTimeMillis(),
                                category = profile.category,
                                isFavorite = profile.isFavorite,
                                protocolLabel = profile.signals.first().protocol.label,
                            ),
                        )
                    }
                    localMessage.value = "Imported ${decoded.value.size} validated custom profile(s)." to true
                }
            }
        }
    }

    fun dismissBanner() {
        localMessage.update { null to true }
    }
}
