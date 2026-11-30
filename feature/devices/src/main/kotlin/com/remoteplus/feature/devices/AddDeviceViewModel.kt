package com.remoteplus.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.iot.discovery.LanDiscoveryManager
import com.remoteplus.core.iot.discovery.QrParseResult
import com.remoteplus.core.iot.discovery.QrProvisioningParser
import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.security.SafCredentialImportCodec
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DiscoveredLanDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.remote.BrandProfileSummary
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.NativeAcCatalogEntry
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class CatalogLoadError {
    VALIDATION_FAILED,
    BRIDGE_UNAVAILABLE,
    NOT_FOUND,
    TIMED_OUT,
}

enum class AddDeviceMode(val labelEn: String) {
    INFRARED("Infrared"),
    LAN_DISCOVERY("Wi-Fi / LAN"),
    SCAN_QR("Scan QR"),
    MANUAL_IOT("Manual IP & Key"),
    IMPORT_KEYS("Import Keys (SAF)"),
}

data class ManualIoTDraft(
    val name: String = "",
    val room: String = "Living Room",
    val category: DeviceCategory = DeviceCategory.SMART_PLUG,
    val transportType: TransportType = TransportType.TUYA_LAN,
    val ipAddress: String = "",
    val port: String = "6668",
    val externalId: String = "",
    val protocolVersion: TuyaProtocolVersion = TuyaProtocolVersion.V3_4,
    val dpsProfile: TuyaDpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V1,
    val secretKey: String = "",
    val isHighRiskLoad: Boolean = false,
)

data class AddDeviceUiState(
    val mode: AddDeviceMode = AddDeviceMode.INFRARED,
    val searchQuery: String = "",
    val selectedCategory: DeviceCategory? = null,
    val selectedBrand: String? = null,
    val brands: List<BrandProfileSummary> = emptyList(),
    val showCategoryFilters: Boolean = false,
    val entries: List<TvCatalogEntry> = emptyList(),
    val acEntries: List<NativeAcCatalogEntry> = emptyList(),
    val loadingProfileId: String? = null,
    val error: CatalogLoadError? = null,
    val isScanningLan: Boolean = false,
    val discoveredDevices: List<DiscoveredLanDevice> = emptyList(),
    val manualDraft: ManualIoTDraft = ManualIoTDraft(),
    val smartStatusBanner: String? = null,
    val isSmartStatusPositive: Boolean = true,
)

class AddDeviceViewModel(
    private val catalog: BundledTvCatalog,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val universalCatalog: UniversalDeviceCatalog? = null,
    private val smartRepo: SmartHomeRepository? = null,
    private val credentialStore: CredentialStore? = null,
    private val lanDiscovery: LanDiscoveryManager? = null,
    private val universalDispatcher: UniversalDeviceDispatcher? = null,
    initialMode: AddDeviceMode = AddDeviceMode.INFRARED,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        computeEntriesState(query = "", category = null).copy(mode = initialMode),
    )
    val uiState = mutableUiState.asStateFlow()

    private val mutableReadyProfile = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val readyProfile = mutableReadyProfile.asSharedFlow()

    private val mutableSmartSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val smartDeviceSaved = mutableSmartSaved.asSharedFlow()

    private var loadJob: Job? = null
    private var scanJob: Job? = null

    fun setMode(mode: AddDeviceMode) {
        mutableUiState.update { it.copy(mode = mode, smartStatusBanner = null) }
    }

    fun onSearchQueryChange(query: String) {
        val prev = mutableUiState.value
        val updated = computeEntriesState(query = query, category = prev.selectedCategory, brand = prev.selectedBrand)
        mutableUiState.value = prev.copy(
            searchQuery = updated.searchQuery,
            selectedCategory = updated.selectedCategory,
            selectedBrand = updated.selectedBrand,
            brands = updated.brands,
            showCategoryFilters = updated.showCategoryFilters,
            entries = updated.entries,
            acEntries = updated.acEntries,
        )
    }

    fun onSelectCategory(category: DeviceCategory?) {
        val prev = mutableUiState.value
        val updated = computeEntriesState(query = prev.searchQuery, category = category, brand = null)
        mutableUiState.value = prev.copy(
            selectedCategory = updated.selectedCategory,
            selectedBrand = null,
            brands = updated.brands,
            showCategoryFilters = updated.showCategoryFilters,
            entries = updated.entries,
            acEntries = updated.acEntries,
        )
    }

    fun onSelectBrand(brand: String?) {
        val prev = mutableUiState.value
        val updated = computeEntriesState(query = prev.searchQuery, category = prev.selectedCategory, brand = brand)
        mutableUiState.value = prev.copy(
            selectedBrand = updated.selectedBrand,
            brands = updated.brands,
            showCategoryFilters = updated.showCategoryFilters,
            entries = updated.entries,
            acEntries = updated.acEntries,
        )
    }

    private fun computeEntriesState(
        query: String,
        category: DeviceCategory?,
        brand: String? = null,
    ): AddDeviceUiState {
        if (universalCatalog == null) {
            return AddDeviceUiState(
                searchQuery = query,
                selectedCategory = null,
                selectedBrand = null,
                brands = emptyList(),
                showCategoryFilters = false,
                entries = catalog.search(query),
                acEntries = emptyList(),
            )
        }
        val brandSummaries = if (category != null) universalCatalog.brandsForCategory(category) else emptyList()
        val irList = universalCatalog.searchIrEntries(query, category, brand)
        val acList = if (category == null || category == DeviceCategory.AC) {
            universalCatalog.searchAcEntries(query).filter { ac ->
                brand == null ||
                    ac.brand.equals(brand, ignoreCase = true) ||
                    ac.brand.substringBefore('/').trim().equals(brand, ignoreCase = true)
            }
        } else {
            emptyList()
        }
        return AddDeviceUiState(
            searchQuery = query,
            selectedCategory = category,
            selectedBrand = brand,
            brands = brandSummaries,
            showCategoryFilters = true,
            entries = irList,
            acEntries = acList,
        )
    }

    fun selectAcProfile(profileId: String) {
        if (loadJob?.isActive == true) return
        if (universalCatalog?.findAcEntry(profileId) != null) {
            mutableReadyProfile.tryEmit(profileId)
        } else {
            mutableUiState.update { it.copy(error = CatalogLoadError.NOT_FOUND) }
        }
    }

    fun selectProfile(profileId: String) {
        if (loadJob?.isActive == true) return
        mutableUiState.update { it.copy(loadingProfileId = profileId, error = null) }
        loadJob = viewModelScope.launch {
            val result = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
                withContext(ioDispatcher) {
                    universalCatalog?.loadIrProfile(profileId) ?: catalog.loadProfile(profileId)
                }
            }
            when (result) {
                null -> mutableUiState.update {
                    it.copy(loadingProfileId = null, error = CatalogLoadError.TIMED_OUT)
                }
                is TvProfileLoadResult.Ready -> {
                    mutableUiState.update { it.copy(loadingProfileId = null, error = null) }
                    mutableReadyProfile.tryEmit(profileId)
                }
                TvProfileLoadResult.ValidationFailed -> mutableUiState.update {
                    it.copy(loadingProfileId = null, error = CatalogLoadError.VALIDATION_FAILED)
                }
                TvProfileLoadResult.NativeBridgeUnavailable -> mutableUiState.update {
                    it.copy(loadingProfileId = null, error = CatalogLoadError.BRIDGE_UNAVAILABLE)
                }
                TvProfileLoadResult.NotFound -> mutableUiState.update {
                    it.copy(loadingProfileId = null, error = CatalogLoadError.NOT_FOUND)
                }
            }
        }
    }

    fun startLanDiscovery() {
        val manager = lanDiscovery
        if (manager == null) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "LAN discovery manager unavailable in preview/standalone mode.", isSmartStatusPositive = false)
            }
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            mutableUiState.update { it.copy(isScanningLan = true, smartStatusBanner = null) }
            manager.scan().collect { found ->
                mutableUiState.update { it.copy(discoveredDevices = found) }
            }
            mutableUiState.update {
                it.copy(
                    isScanningLan = false,
                    smartStatusBanner = "LAN scan finished: ${it.discoveredDevices.size} local endpoint(s) detected.",
                    isSmartStatusPositive = true,
                )
            }
        }
    }

    fun configureDiscoveredDevice(discovered: DiscoveredLanDevice) {
        val ver = TuyaProtocolVersion.entries.firstOrNull { it.wireTag == discovered.protocolVersion }
            ?: TuyaProtocolVersion.V3_3
        val defaultProfile = when {
            discovered.name.contains("bulb", ignoreCase = true) || discovered.name.contains("lamp", ignoreCase = true) ->
                TuyaDpsProfile.TUYA_BULB_RGBCW
            else -> TuyaDpsProfile.TUYA_PLUG_METERING_V1
        }
        val defaultCategory = if (defaultProfile == TuyaDpsProfile.TUYA_BULB_RGBCW) {
            DeviceCategory.SMART_BULB
        } else {
            DeviceCategory.SMART_PLUG
        }
        mutableUiState.update {
            it.copy(
                mode = AddDeviceMode.MANUAL_IOT,
                manualDraft = ManualIoTDraft(
                    name = discovered.name,
                    room = "Living Room",
                    category = defaultCategory,
                    transportType = discovered.transportType,
                    ipAddress = discovered.ipAddress,
                    port = discovered.port.toString(),
                    externalId = discovered.externalId,
                    protocolVersion = ver,
                    dpsProfile = defaultProfile,
                ),
                smartStatusBanner = "Pre-filled from LAN beacon (${discovered.ipAddress}). Enter authorized localKey/token to pair.",
                isSmartStatusPositive = true,
            )
        }
    }

    fun applyQrPayload(raw: String) {
        when (val result = QrProvisioningParser.parse(raw)) {
            is QrParseResult.ValidLanDevice -> {
                val p = result.payload
                val ver = TuyaProtocolVersion.entries.firstOrNull { it.wireTag == p.protocolVersion }
                    ?: TuyaProtocolVersion.V3_4
                val highRisk = p.category == DeviceCategory.SMART_PUMP
                mutableUiState.update {
                    it.copy(
                        mode = AddDeviceMode.MANUAL_IOT,
                        manualDraft = ManualIoTDraft(
                            name = p.name,
                            room = "Living Room",
                            category = p.category,
                            transportType = p.transportType,
                            ipAddress = p.ipAddress,
                            port = p.port.toString(),
                            externalId = p.deviceId,
                            protocolVersion = ver,
                            dpsProfile = p.dpsProfile,
                            secretKey = p.localSecret,
                            isHighRiskLoad = highRisk,
                        ),
                        smartStatusBanner = "QR decoded for '${p.name}' (${p.ipAddress}). Review fields and save locally.",
                        isSmartStatusPositive = true,
                    )
                }
            }
            is QrParseResult.UnsupportedMatter -> {
                mutableUiState.update {
                    it.copy(
                        smartStatusBanner = result.reason,
                        isSmartStatusPositive = false,
                    )
                }
            }
            is QrParseResult.Invalid -> {
                mutableUiState.update {
                    it.copy(
                        smartStatusBanner = result.error,
                        isSmartStatusPositive = false,
                    )
                }
            }
        }
    }

    fun updateManualDraft(transform: (ManualIoTDraft) -> ManualIoTDraft) {
        mutableUiState.update { it.copy(manualDraft = transform(it.manualDraft)) }
    }

    fun saveManualSmartDevice(testFirst: Boolean) {
        val repo = smartRepo ?: return
        val draft = uiState.value.manualDraft
        val cleanName = draft.name.trim()
        val cleanIp = draft.ipAddress.trim()
        val cleanExt = draft.externalId.trim().ifEmpty { cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "-") }
        if (cleanName.isEmpty()) {
            mutableUiState.update { it.copy(smartStatusBanner = "Enter a device name.", isSmartStatusPositive = false) }
            return
        }
        if (draft.transportType != TransportType.IR && !LanAddressValidator.isAllowedLocalHost(cleanIp)) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "Only private LAN IP addresses (192.168.x.x / 10.x.x.x / 172.16-31.x.x) are permitted.", isSmartStatusPositive = false)
            }
            return
        }
        if (draft.transportType == TransportType.TUYA_LAN && draft.secretKey.trim().length < 8) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "Tuya LAN requires your 16-char authorized localKey (stored encrypted in Android Keystore).", isSmartStatusPositive = false)
            }
            return
        }

        val portNum = draft.port.toIntOrNull()?.coerceIn(1, 65_535) ?: when (draft.transportType) {
            TransportType.MQTT -> 1883
            TransportType.LAN_HTTP -> 8123
            else -> 6668
        }
        val ref = "iot_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val storedSecret = if (draft.secretKey.isNotBlank()) {
            credentialStore?.putSecret(ref, draft.secretKey.trim()) ?: false
        } else {
            true
        }
        if (!storedSecret) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "Android Keystore rejected secret encryption. Cannot store unencrypted keys.", isSmartStatusPositive = false)
            }
            return
        }

        val caps = when (draft.transportType) {
            TransportType.TUYA_LAN -> draft.dpsProfile.capabilities
            else -> when (draft.category) {
                DeviceCategory.SMART_BULB, DeviceCategory.LIGHTING -> setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS)
                else -> setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W)
            }
        }

        viewModelScope.launch {
            val savedId = repo.saveIotDevice(
                SmartDevice(
                    homeId = 1L,
                    externalId = cleanExt,
                    name = cleanName,
                    room = draft.room.trim().ifEmpty { "Living Room" },
                    brand = draft.transportType.label,
                    model = draft.dpsProfile.label,
                    category = draft.category,
                    transportType = draft.transportType,
                    protocolVersion = draft.protocolVersion.wireTag,
                    dpsProfile = draft.dpsProfile,
                    ipAddress = cleanIp,
                    port = portNum,
                    credentialRef = if (draft.secretKey.isNotBlank()) ref else "",
                    capabilities = caps,
                    isHighRiskLoad = draft.isHighRiskLoad || draft.category == DeviceCategory.SMART_PUMP,
                    createdAtEpochMs = System.currentTimeMillis(),
                ),
            )
            if (testFirst && savedId > 0L && universalDispatcher != null) {
                val res = universalDispatcher.refreshIotDeviceState(savedId)
                mutableUiState.update {
                    it.copy(
                        smartStatusBanner = "Saved '$cleanName'. Live LAN probe: ${res.status.name} — ${res.message}",
                        isSmartStatusPositive = res.confirmedState?.online == true,
                    )
                }
            } else {
                mutableUiState.update {
                    it.copy(smartStatusBanner = "Saved '$cleanName' locally (keys in Keystore).", isSmartStatusPositive = true)
                }
            }
            mutableSmartSaved.tryEmit(Unit)
        }
    }

    fun importCredentialsJson(rawJson: String) {
        val repo = smartRepo ?: return
        val creds = credentialStore ?: return
        val parsed = SafCredentialImportCodec.parseAuthorizedJson(rawJson)
        parsed.fold(
            onSuccess = { entries ->
                viewModelScope.launch {
                    var count = 0
                    for (entry in entries) {
                        if (entry.ip.isNotBlank() && !LanAddressValidator.isAllowedLocalHost(entry.ip)) continue
                        val ref = "iot_${entry.deviceId.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(40)}"
                        if (!creds.putSecret(ref, entry.localKey)) continue
                        val cat = DeviceCategory.entries.firstOrNull { it.name == entry.category } ?: DeviceCategory.SMART_PLUG
                        val prof = TuyaDpsProfile.entries.firstOrNull { it.name == entry.dpsProfile }
                            ?: if (cat == DeviceCategory.SMART_BULB) TuyaDpsProfile.TUYA_BULB_RGBCW else TuyaDpsProfile.TUYA_PLUG_METERING_V1
                        val tp = TransportType.entries.firstOrNull { it.name == entry.transport } ?: TransportType.TUYA_LAN
                        repo.saveIotDevice(
                            SmartDevice(
                                homeId = 1L,
                                externalId = entry.deviceId,
                                name = entry.name.ifBlank { entry.deviceId },
                                room = entry.room.ifBlank { "Living Room" },
                                brand = tp.label,
                                model = prof.label,
                                category = cat,
                                transportType = tp,
                                protocolVersion = entry.version,
                                dpsProfile = prof,
                                ipAddress = entry.ip,
                                port = 6668,
                                credentialRef = ref,
                                capabilities = prof.capabilities,
                                isHighRiskLoad = cat == DeviceCategory.SMART_PUMP,
                                createdAtEpochMs = System.currentTimeMillis(),
                            ),
                        )
                        count++
                    }
                    mutableUiState.update {
                        it.copy(
                            smartStatusBanner = "Imported $count smart device(s) into local Keystore vault.",
                            isSmartStatusPositive = count > 0,
                        )
                    }
                    if (count > 0) mutableSmartSaved.tryEmit(Unit)
                }
            },
            onFailure = { err ->
                mutableUiState.update {
                    it.copy(smartStatusBanner = err.message ?: "Credential JSON rejected.", isSmartStatusPositive = false)
                }
            },
        )
    }

    fun dismissBanner() {
        mutableUiState.update { it.copy(smartStatusBanner = null) }
    }

    fun dismissError() {
        mutableUiState.update { it.copy(error = null) }
    }
}
