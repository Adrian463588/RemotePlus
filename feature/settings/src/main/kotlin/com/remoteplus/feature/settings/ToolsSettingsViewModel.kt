package com.remoteplus.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.SafModelManager
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.database.UserPreferences
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.WorkspaceStorageStatus
import com.remoteplus.core.remote.SafImportResult
import com.remoteplus.core.remote.SafProfileCodec
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ToolsSettingsUiState(
    val modelStatus: LocalModelStatus = LocalModelStatus.NotImported,
    val preferences: UserPreferences = UserPreferences(),
    val workspaceStatus: WorkspaceStorageStatus = WorkspaceStorageStatus(),
    val recentReceipts: List<CommandReceipt> = emptyList(),
    val customProfiles: List<CustomProfile> = emptyList(),
    val statusBanner: String? = null,
    val isStatusPositive: Boolean = true,
    val activeHomeName: String = "My Smart Home",
    val roomCount: Int = 0,
    val canScheduleExactAlarms: Boolean = true,
)

class ToolsSettingsViewModel(
    private val repository: DeviceRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val modelManager: SafModelManager,
    private val aiEngine: LiteRtAiEngine,
    private val smartRepo: SmartHomeRepository? = null,
    private val scheduler: AutomationScheduler? = null,
    private val workspaceManager: SafWorkspaceManager? = null,
) : ViewModel() {
    private val localMessage = MutableStateFlow<Pair<String?, Boolean>>(null to true)

    private val smartSummary = combine(
        smartRepo?.observeHomes() ?: flowOf(emptyList()),
        smartRepo?.observeRooms(1L) ?: flowOf(emptyList()),
        workspaceManager?.status ?: flowOf(WorkspaceStorageStatus()),
    ) { homes, rooms, workspace ->
        Triple(homes, rooms, workspace)
    }

    val uiState: StateFlow<ToolsSettingsUiState> = combine(
        modelManager.status,
        preferencesRepository.preferences,
        repository.observeRecentReceipts(50),
        repository.observeCustomProfiles(),
        combine(localMessage, smartSummary) { msg, smart -> msg to smart },
    ) { model, prefs, receipts, profiles, pair ->
        val (msgPair, smart) = pair
        val (banner, positive) = msgPair
        val (homes, rooms, workspace) = smart
        val activeHome = homes.firstOrNull { it.id == prefs.activeHomeId } ?: homes.firstOrNull()
        ToolsSettingsUiState(
            modelStatus = model,
            preferences = prefs,
            workspaceStatus = workspace,
            recentReceipts = receipts,
            customProfiles = profiles,
            statusBanner = banner,
            isStatusPositive = positive,
            activeHomeName = activeHome?.name ?: "My Smart Home",
            roomCount = rooms.size,
            canScheduleExactAlarms = scheduler?.canScheduleExactAlarms() ?: true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ToolsSettingsUiState(),
    )

    init {
        viewModelScope.launch {
            modelManager.refreshFromStorage()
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
