package com.remoteplus.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.remotePlusPrefs: DataStore<Preferences> by preferencesDataStore(name = "remoteplus_settings")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val theme: AppThemePreference = AppThemePreference.SYSTEM,
    val tariffIdrPerKwh: Double = 1444.70,
    val appLockPinConfigured: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val activeHomeId: Long = 1L,
    val showEnergyCard: Boolean = true,
    val showIndoorEnvCard: Boolean = true,
    val showQuickScenesCard: Boolean = true,
    val solarLatitude: Double = -6.2088,
    val solarLongitude: Double = 106.8456,
    val safWorkspaceUri: String? = null,
    val safWorkspaceDisplayPath: String = "",
    val storageOnboardingCompleted: Boolean = false,
    val safAutoSyncEnabled: Boolean = true,
    val lastWorkspaceSyncEpochMs: Long = 0L,
    val selectedAiSessionId: Long = 1L,
    val externalSafModelsUri: String? = null,
    val edgeAiServerEnabled: Boolean = false,
    val edgeAiServerUrl: String = "http://127.0.0.1:8080/v1",
    val edgeAiServerModelName: String = "gemma-4-e2b-it",
    val lastAssistantDiagnosticJson: String? = null,
)

class AppPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.remotePlusPrefs)

    val preferences: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            language = AppLanguage.entries.firstOrNull { it.name == prefs[KEY_LANGUAGE] }
                ?: AppLanguage.ENGLISH,
            theme = AppThemePreference.entries.firstOrNull { it.name == prefs[KEY_THEME] }
                ?: AppThemePreference.SYSTEM,
            tariffIdrPerKwh = (prefs[KEY_TARIFF_IDR] ?: 1444.70).coerceAtLeast(1.0),
            appLockPinConfigured = !prefs[KEY_PIN_HASH].isNullOrEmpty() && !prefs[KEY_PIN_SALT].isNullOrEmpty(),
            biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            activeHomeId = prefs[KEY_ACTIVE_HOME_ID] ?: 1L,
            showEnergyCard = prefs[KEY_SHOW_ENERGY_CARD] ?: true,
            showIndoorEnvCard = prefs[KEY_SHOW_INDOOR_ENV_CARD] ?: true,
            showQuickScenesCard = prefs[KEY_SHOW_QUICK_SCENES_CARD] ?: true,
            solarLatitude = (prefs[KEY_SOLAR_LATITUDE] ?: -6.2088).coerceIn(-89.9, 89.9),
            solarLongitude = (prefs[KEY_SOLAR_LONGITUDE] ?: 106.8456).coerceIn(-180.0, 180.0),
            safWorkspaceUri = prefs[KEY_SAF_WORKSPACE_URI]?.takeIf { it.isNotBlank() },
            safWorkspaceDisplayPath = prefs[KEY_SAF_DISPLAY_PATH].orEmpty(),
            storageOnboardingCompleted = prefs[KEY_STORAGE_ONBOARDING_COMPLETED] ?: false,
            safAutoSyncEnabled = prefs[KEY_SAF_AUTO_SYNC] ?: true,
            lastWorkspaceSyncEpochMs = prefs[KEY_LAST_WORKSPACE_SYNC] ?: 0L,
            selectedAiSessionId = prefs[KEY_SELECTED_AI_SESSION_ID] ?: 1L,
            externalSafModelsUri = prefs[KEY_EXTERNAL_SAF_MODELS_URI]?.takeIf { it.isNotBlank() },
            edgeAiServerEnabled = prefs[KEY_EDGE_AI_SERVER_ENABLED] ?: false,
            edgeAiServerUrl = prefs[KEY_EDGE_AI_SERVER_URL]?.takeIf { it.isNotBlank() } ?: "http://127.0.0.1:8080/v1",
            edgeAiServerModelName = prefs[KEY_EDGE_AI_SERVER_MODEL]?.takeIf { it.isNotBlank() } ?: "gemma-4-e2b-it",
            lastAssistantDiagnosticJson = prefs[KEY_LAST_ASSISTANT_DIAGNOSTIC]?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun setLastAssistantDiagnostic(jsonSnapshot: String?) {
        dataStore.edit {
            if (jsonSnapshot.isNullOrBlank()) {
                it.remove(KEY_LAST_ASSISTANT_DIAGNOSTIC)
            } else {
                it[KEY_LAST_ASSISTANT_DIAGNOSTIC] = jsonSnapshot
            }
        }
    }

    suspend fun setSafWorkspace(treeUri: String?, displayPath: String) {
        dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(KEY_SAF_WORKSPACE_URI)
                prefs[KEY_SAF_DISPLAY_PATH] = ""
            } else {
                prefs[KEY_SAF_WORKSPACE_URI] = treeUri
                prefs[KEY_SAF_DISPLAY_PATH] = displayPath
            }
            prefs[KEY_STORAGE_ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun markStorageOnboardingCompleted() {
        dataStore.edit { it[KEY_STORAGE_ONBOARDING_COMPLETED] = true }
    }

    suspend fun setSafAutoSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SAF_AUTO_SYNC] = enabled }
    }

    suspend fun setLastWorkspaceSync(epochMs: Long) {
        dataStore.edit { it[KEY_LAST_WORKSPACE_SYNC] = epochMs }
    }

    suspend fun setSelectedAiSessionId(sessionId: Long) {
        dataStore.edit { it[KEY_SELECTED_AI_SESSION_ID] = sessionId.coerceAtLeast(1L) }
    }

    suspend fun setExternalSafModelsUri(treeUri: String?) {
        dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) prefs.remove(KEY_EXTERNAL_SAF_MODELS_URI)
            else prefs[KEY_EXTERNAL_SAF_MODELS_URI] = treeUri.trim()
        }
    }

    suspend fun setEdgeAiServerConfig(enabled: Boolean, url: String, modelName: String) {
        val cleanUrl = url.trim().ifEmpty { "http://127.0.0.1:8080/v1" }
        val cleanModel = modelName.trim().ifEmpty { "gemma-4-e2b-it" }
        dataStore.edit { prefs ->
            prefs[KEY_EDGE_AI_SERVER_ENABLED] = enabled
            prefs[KEY_EDGE_AI_SERVER_URL] = cleanUrl
            prefs[KEY_EDGE_AI_SERVER_MODEL] = cleanModel
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setTheme(theme: AppThemePreference) {
        dataStore.edit { it[KEY_THEME] = theme.name }
    }

    suspend fun setTariffIdrPerKwh(tariffIdr: Double) {
        if (!tariffIdr.isFinite() || tariffIdr < 1.0) return
        dataStore.edit { it[KEY_TARIFF_IDR] = tariffIdr }
    }

    suspend fun setActiveHomeId(homeId: Long) {
        if (homeId <= 0L) return
        dataStore.edit { it[KEY_ACTIVE_HOME_ID] = homeId }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setDashboardCards(
        showEnergyCard: Boolean,
        showIndoorEnvCard: Boolean,
        showQuickScenesCard: Boolean,
    ) {
        dataStore.edit {
            it[KEY_SHOW_ENERGY_CARD] = showEnergyCard
            it[KEY_SHOW_INDOOR_ENV_CARD] = showIndoorEnvCard
            it[KEY_SHOW_QUICK_SCENES_CARD] = showQuickScenesCard
        }
    }

    suspend fun setSolarCoordinates(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        dataStore.edit {
            it[KEY_SOLAR_LATITUDE] = latitude.coerceIn(-89.9, 89.9)
            it[KEY_SOLAR_LONGITUDE] = longitude.coerceIn(-180.0, 180.0)
        }
    }

    suspend fun setAppLockPin(rawPin: String): Boolean {
        val trimmed = rawPin.trim()
        if (trimmed.length !in 4..12 || trimmed.any { !it.isDigit() }) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val hash = hashPin(trimmed, salt)
        dataStore.edit {
            it[KEY_PIN_SALT] = salt
            it[KEY_PIN_HASH] = hash
        }
        return true
    }

    suspend fun clearAppLockPin() {
        dataStore.edit {
            it.remove(KEY_PIN_SALT)
            it.remove(KEY_PIN_HASH)
        }
    }

    suspend fun verifyAppLockPin(candidatePin: String): Boolean {
        val prefs = dataStore.data.first()
        val salt = prefs[KEY_PIN_SALT] ?: return false
        val storedHash = prefs[KEY_PIN_HASH] ?: return false
        val actualHash = hashPin(candidatePin.trim(), salt)
        return MessageDigest.isEqual(storedHash.toByteArray(Charsets.UTF_8), actualHash.toByteArray(Charsets.UTF_8))
    }

    private fun hashPin(pin: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$saltHex:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        val KEY_LANGUAGE = stringPreferencesKey("language")
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_TARIFF_IDR = doublePreferencesKey("tariff_idr_per_kwh")
        val KEY_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val KEY_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val KEY_ACTIVE_HOME_ID = longPreferencesKey("active_home_id")
        val KEY_SHOW_ENERGY_CARD = booleanPreferencesKey("show_energy_card")
        val KEY_SHOW_INDOOR_ENV_CARD = booleanPreferencesKey("show_indoor_env_card")
        val KEY_SHOW_QUICK_SCENES_CARD = booleanPreferencesKey("show_quick_scenes_card")
        val KEY_SOLAR_LATITUDE = doublePreferencesKey("solar_latitude")
        val KEY_SOLAR_LONGITUDE = doublePreferencesKey("solar_longitude")
        val KEY_SAF_WORKSPACE_URI = stringPreferencesKey("saf_workspace_uri")
        val KEY_SAF_DISPLAY_PATH = stringPreferencesKey("saf_workspace_display_path")
        val KEY_STORAGE_ONBOARDING_COMPLETED = booleanPreferencesKey("storage_onboarding_completed")
        val KEY_SAF_AUTO_SYNC = booleanPreferencesKey("saf_auto_sync_enabled")
        val KEY_LAST_WORKSPACE_SYNC = longPreferencesKey("last_workspace_sync_epoch_ms")
        val KEY_SELECTED_AI_SESSION_ID = longPreferencesKey("selected_ai_session_id")
        val KEY_EXTERNAL_SAF_MODELS_URI = stringPreferencesKey("external_saf_models_uri")
        val KEY_EDGE_AI_SERVER_ENABLED = booleanPreferencesKey("edge_ai_server_enabled")
        val KEY_EDGE_AI_SERVER_URL = stringPreferencesKey("edge_ai_server_url")
        val KEY_EDGE_AI_SERVER_MODEL = stringPreferencesKey("edge_ai_server_model")
        val KEY_LAST_ASSISTANT_DIAGNOSTIC = stringPreferencesKey("last_assistant_diagnostic_json")
    }

    object TestFactory {
        fun create(dir: java.io.File? = null): AppPreferencesRepository {
            val state = kotlinx.coroutines.flow.MutableStateFlow(androidx.datastore.preferences.core.emptyPreferences())
            val memStore = object : DataStore<Preferences> {
                override val data: Flow<Preferences> = state
                override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                    val updated = transform(state.value)
                    state.value = updated
                    return updated
                }
            }
            return AppPreferencesRepository(memStore)
        }
    }
}
