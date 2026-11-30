package com.remoteplus.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.adapters.LanAddressValidator
import com.remoteplus.core.iot.catalog.IotCatalogProfile
import com.remoteplus.core.iot.catalog.IotCategorySummary
import com.remoteplus.core.iot.catalog.IotManufacturerSummary
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.iot.catalog.UnifiedIotImporter
import com.remoteplus.core.iot.discovery.LanDiscoveryManager
import com.remoteplus.core.iot.discovery.QrParseResult
import com.remoteplus.core.iot.discovery.QrProvisioningParser
import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.security.SafCredentialImportCodec
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DiscoveredLanDevice
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.remote.BrandProfileSummary
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.NativeAcCatalogEntry
import com.remoteplus.core.remote.SafImportResult
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UnifiedIrImporter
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
    val catalogProfileKey: String = "",
    val vendorSlug: String = "",
    val protocolFamily: String = "",
    val schemaJson: String = "",
    val requiresHighRiskConfirm: Boolean = false,
)

data class AddDeviceUiState(
    val mode: AddDeviceMode = AddDeviceMode.INFRARED,
    val searchQuery: String = "",
    val irBrandQuery: String = "",
    val selectedCategory: DeviceCategory? = null,
    val selectedBrand: String? = null,
    val brands: List<BrandProfileSummary> = emptyList(),
    val showCategoryFilters: Boolean = false,
    val entries: List<TvCatalogEntry> = emptyList(),
    val acEntries: List<NativeAcCatalogEntry> = emptyList(),
    val irPage: Int = 0,
    val irTotalCount: Int = 0,
    val irHasMore: Boolean = false,
    val iotCategories: List<IotCategorySummary> = emptyList(),
    val selectedIotCategory: String? = null,
    val iotManufacturers: List<IotManufacturerSummary> = emptyList(),
    val selectedIotManufacturer: String? = null,
    val iotBrandQuery: String = "",
    val iotSearchQuery: String = "",
    val iotProfiles: List<IotCatalogProfile> = emptyList(),
    val iotPage: Int = 0,
    val iotTotalCount: Int = 0,
    val iotHasMore: Boolean = false,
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
    private val unifiedIotCatalog: UnifiedIotCatalogRepository? = null,
    private val deviceRepository: DeviceRepository? = null,
    private val irImporter: UnifiedIrImporter = UnifiedIrImporter(),
    private val iotImporter: UnifiedIotImporter = UnifiedIotImporter(),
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
    private var irCatalogJob: Job? = null
    private var iotCatalogJob: Job? = null

    init {
        refreshIotCatalogCategories()
    }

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
            irPage = 0,
            irTotalCount = updated.entries.size,
            irHasMore = false,
        )
        refreshIrCatalogFromSqlite(append = false)
    }

    fun onIrBrandQueryChange(query: String) {
        mutableUiState.update { it.copy(irBrandQuery = query) }
        val dbRepo = universalCatalog?.unifiedCatalogOrNull() ?: return
        val cat = mutableUiState.value.selectedCategory ?: return
        viewModelScope.launch {
            val filteredBrands = withContext(ioDispatcher) {
                dbRepo.brandsForCategory(cat.name, query).map { BrandProfileSummary(it.brand, it.profileCount) }
            }
            mutableUiState.update { it.copy(brands = filteredBrands) }
        }
    }

    fun onSelectCategory(category: DeviceCategory?) {
        val prev = mutableUiState.value
        val updated = computeEntriesState(query = prev.searchQuery, category = category, brand = null)
        mutableUiState.value = prev.copy(
            selectedCategory = updated.selectedCategory,
            selectedBrand = null,
            irBrandQuery = "",
            brands = updated.brands,
            showCategoryFilters = updated.showCategoryFilters,
            entries = updated.entries,
            acEntries = updated.acEntries,
            irPage = 0,
            irTotalCount = updated.entries.size,
            irHasMore = false,
        )
        refreshIrCatalogFromSqlite(append = false)
    }

    fun loadMoreIrProfiles() {
        if (!uiState.value.irHasMore) return
        refreshIrCatalogFromSqlite(append = true)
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
            irPage = 0,
            irTotalCount = updated.entries.size,
            irHasMore = false,
        )
        refreshIrCatalogFromSqlite(append = false)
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
        val secretTrimmed = draft.secretKey.trim()
        when (draft.transportType) {
            TransportType.TUYA_LAN -> if (secretTrimmed.length < 8) {
                mutableUiState.update {
                    it.copy(smartStatusBanner = "Tuya LAN requires your 16-char authorized localKey (stored encrypted in Android Keystore).", isSmartStatusPositive = false)
                }
                return
            }
            TransportType.XIAOMI_MIIO -> if (secretTrimmed.length < 16) {
                mutableUiState.update {
                    it.copy(smartStatusBanner = "Xiaomi MIoT LAN requires the 32-char device token (stored encrypted in Keystore).", isSmartStatusPositive = false)
                }
                return
            }
            TransportType.HOME_ASSISTANT -> if (secretTrimmed.isEmpty()) {
                mutableUiState.update {
                    it.copy(smartStatusBanner = "Home Assistant requires a local Long-Lived Access Token.", isSmartStatusPositive = false)
                }
                return
            }
            else -> Unit
        }

        val portNum = draft.port.toIntOrNull()?.coerceIn(1, 65_535) ?: defaultPortForTransport(draft.transportType)
        val ref = "iot_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val storedSecret = if (secretTrimmed.isNotEmpty()) {
            credentialStore?.putSecret(ref, secretTrimmed) ?: false
        } else {
            true
        }
        if (!storedSecret) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "Android Keystore rejected secret encryption. Cannot store unencrypted keys.", isSmartStatusPositive = false)
            }
            return
        }

        val parsedSchemaEntities = if (draft.schemaJson.isNotBlank()) {
            UnifiedIotCatalogRepository.parseEntitiesFromSchemaJson(draft.schemaJson)
        } else {
            emptyList()
        }
        val caps = if (parsedSchemaEntities.isNotEmpty()) {
            UnifiedIotCatalogRepository.capabilitiesFromSchema(draft.category, parsedSchemaEntities)
        } else {
            when (draft.transportType) {
                TransportType.TUYA_LAN -> draft.dpsProfile.capabilities
                else -> when (draft.category) {
                    DeviceCategory.SMART_BULB, DeviceCategory.LIGHTING -> setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS, DeviceCapability.COLOR_TEMP, DeviceCapability.RGB_COLOR)
                    DeviceCategory.SMART_CURTAIN -> setOf(DeviceCapability.POWER, DeviceCapability.CURTAIN_POSITION)
                    DeviceCategory.SENSOR_TEMP, DeviceCategory.SENSOR_MULTI -> setOf(DeviceCapability.TEMP_HUMIDITY_SENSOR)
                    else -> setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W)
                }
            }
        }
        val highRisk = draft.isHighRiskLoad || draft.requiresHighRiskConfirm || draft.category.isHighRisk

        viewModelScope.launch {
            val savedId = repo.saveIotDevice(
                SmartDevice(
                    homeId = 1L,
                    externalId = cleanExt,
                    name = cleanName,
                    room = draft.room.trim().ifEmpty { "Living Room" },
                    brand = draft.vendorSlug.ifBlank { draft.transportType.label },
                    model = draft.catalogProfileKey.ifBlank { draft.dpsProfile.label },
                    category = draft.category,
                    transportType = draft.transportType,
                    protocolVersion = draft.protocolVersion.wireTag,
                    dpsProfile = draft.dpsProfile,
                    ipAddress = cleanIp,
                    port = portNum,
                    credentialRef = if (secretTrimmed.isNotEmpty()) ref else "",
                    capabilities = caps,
                    isHighRiskLoad = highRisk,
                    createdAtEpochMs = System.currentTimeMillis(),
                    catalogProfileKey = draft.catalogProfileKey,
                    protocolFamily = draft.protocolFamily.ifBlank { draft.transportType.name },
                    schemaJson = draft.schemaJson,
                    requiresHighRiskConfirm = highRisk,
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

    fun importCustomIrBytes(fileName: String, bytes: ByteArray) {
        val repo = deviceRepository
        if (repo == null) {
            mutableUiState.update {
                it.copy(smartStatusBanner = "Device storage unavailable for IR import.", isSmartStatusPositive = false)
            }
            return
        }
        viewModelScope.launch {
            val isZip = fileName.lowercase().endsWith(".zip")
            val result = withContext(ioDispatcher) {
                if (isZip) {
                    irImporter.importZipBytes(bytes)
                } else {
                    when (val single = irImporter.importTextFile(fileName, bytes.toString(Charsets.UTF_8))) {
                        is SafImportResult.Valid -> SafImportResult.Valid(listOf(single.value))
                        is SafImportResult.Rejected -> SafImportResult.Rejected(single.reason)
                    }
                }
            }
            when (result) {
                is SafImportResult.Rejected -> {
                    mutableUiState.update { it.copy(smartStatusBanner = result.reason, isSmartStatusPositive = false) }
                }
                is SafImportResult.Valid -> {
                    var importedCount = 0
                    for (prof in result.value) {
                        repo.saveCustomProfile(prof)
                        repo.savePairedDevice(
                            PairedDevice(
                                pairingId = "import-${prof.profileId}",
                                profileId = prof.profileId,
                                brand = "Custom Import",
                                model = prof.signals.firstOrNull()?.protocol?.label ?: "RAW",
                                name = prof.name,
                                room = prof.room,
                                createdAtEpochMs = prof.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                category = prof.category,
                                isFavorite = false,
                                protocolLabel = prof.signals.firstOrNull()?.protocol?.label ?: "RAW",
                            ),
                        )
                        importedCount++
                    }
                    mutableUiState.update {
                        it.copy(
                            smartStatusBanner = "Imported $importedCount IR remote profile(s) from '$fileName'.",
                            isSmartStatusPositive = importedCount > 0,
                        )
                    }
                    if (importedCount > 0) mutableSmartSaved.tryEmit(Unit)
                }
            }
        }
    }

    fun selectIotCategory(categoryKey: String?) {
        mutableUiState.update {
            it.copy(
                selectedIotCategory = categoryKey,
                selectedIotManufacturer = null,
                iotBrandQuery = "",
                iotPage = 0,
            )
        }
        refreshIotManufacturersAndProfiles(append = false)
    }

    fun onIotBrandQueryChange(query: String) {
        mutableUiState.update { it.copy(iotBrandQuery = query) }
        val repo = unifiedIotCatalog ?: return
        val cat = uiState.value.selectedIotCategory ?: return
        viewModelScope.launch {
            val mfrs = withContext(ioDispatcher) { repo.manufacturersForCategory(cat, query) }
            mutableUiState.update { it.copy(iotManufacturers = mfrs) }
        }
    }

    fun selectIotManufacturer(brand: String?) {
        mutableUiState.update { it.copy(selectedIotManufacturer = brand, iotPage = 0) }
        refreshIotCatalogFromSqlite(append = false)
    }

    fun onIotSearchQueryChange(query: String) {
        mutableUiState.update { it.copy(iotSearchQuery = query, iotPage = 0) }
        refreshIotCatalogFromSqlite(append = false)
    }

    fun loadMoreIotProfiles() {
        if (!uiState.value.iotHasMore) return
        refreshIotCatalogFromSqlite(append = true)
    }

    fun selectIotCatalogProfile(profileKey: String) {
        val repo = unifiedIotCatalog ?: return
        viewModelScope.launch {
            val prof = withContext(ioDispatcher) { repo.loadProfileWithSchema(profileKey) }
            if (prof == null) {
                mutableUiState.update {
                    it.copy(smartStatusBanner = "Profile '$profileKey' not found in IoT catalog.", isSmartStatusPositive = false)
                }
                return@launch
            }
            val defPort = defaultPortForTransport(prof.transportType)
            val highRisk = prof.requiresHighRiskConfirm || prof.category.isHighRisk
            val dpsProf = when {
                prof.category == DeviceCategory.SMART_BULB -> TuyaDpsProfile.TUYA_BULB_RGBCW
                prof.category == DeviceCategory.SMART_CURTAIN -> TuyaDpsProfile.TUYA_CURTAIN
                prof.category == DeviceCategory.SMART_PUMP -> TuyaDpsProfile.TUYA_PUMP_PLUG
                prof.category == DeviceCategory.SMART_STRIP -> TuyaDpsProfile.TUYA_POWER_STRIP
                prof.category == DeviceCategory.SENSOR_TEMP -> TuyaDpsProfile.TUYA_SENSOR_ENV
                prof.category == DeviceCategory.SENSOR_MOTION || prof.category == DeviceCategory.SENSOR_CONTACT -> TuyaDpsProfile.TUYA_SENSOR_BINARY
                prof.transportType == TransportType.TUYA_LAN -> TuyaDpsProfile.TUYA_PLUG_METERING_V1
                else -> TuyaDpsProfile.MQTT_SWITCH_OR_PLUG
            }
            mutableUiState.update {
                it.copy(
                    mode = AddDeviceMode.MANUAL_IOT,
                    manualDraft = ManualIoTDraft(
                        name = "${prof.manufacturer} ${prof.modelName}".take(42).trim(),
                        room = "Living Room",
                        category = prof.category,
                        transportType = prof.transportType,
                        ipAddress = "",
                        port = defPort.toString(),
                        externalId = "",
                        protocolVersion = TuyaProtocolVersion.V3_4,
                        dpsProfile = dpsProf,
                        secretKey = "",
                        isHighRiskLoad = highRisk,
                        catalogProfileKey = prof.profileKey,
                        vendorSlug = prof.manufacturer,
                        protocolFamily = prof.protocolFamily,
                        schemaJson = prof.schemaJson,
                        requiresHighRiskConfirm = highRisk,
                    ),
                    smartStatusBanner = "Loaded '${prof.manufacturer} ${prof.modelName}' (${prof.dpCount} entities, ${prof.licenseSpdx}). Enter local LAN IP & key/token if required.",
                    isSmartStatusPositive = true,
                )
            }
        }
    }

    fun importCustomIotBytes(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                if (fileName.lowercase().endsWith(".zip")) {
                    when (val z = iotImporter.importZipBytes(bytes)) {
                        is SafImportResult.Valid -> SafImportResult.Valid(z.value.first())
                        is SafImportResult.Rejected -> SafImportResult.Rejected(z.reason)
                    }
                } else {
                    iotImporter.importTextFile(fileName, bytes.toString(Charsets.UTF_8))
                }
            }
            when (result) {
                is SafImportResult.Rejected -> {
                    mutableUiState.update { it.copy(smartStatusBanner = result.reason, isSmartStatusPositive = false) }
                }
                is SafImportResult.Valid -> {
                    val prof = result.value
                    mutableUiState.update {
                        it.copy(
                            mode = AddDeviceMode.MANUAL_IOT,
                            manualDraft = ManualIoTDraft(
                                name = prof.modelName.take(42),
                                room = "Living Room",
                                category = prof.category,
                                transportType = prof.transportType,
                                port = defaultPortForTransport(prof.transportType).toString(),
                                isHighRiskLoad = prof.requiresHighRiskConfirm || prof.category.isHighRisk,
                                catalogProfileKey = prof.profileKey,
                                vendorSlug = prof.manufacturer,
                                protocolFamily = prof.protocolFamily,
                                schemaJson = prof.schemaJson,
                                requiresHighRiskConfirm = prof.requiresHighRiskConfirm || prof.category.isHighRisk,
                            ),
                            smartStatusBanner = "Imported custom IoT schema '${prof.modelName}' (${prof.dpCount} entities).",
                            isSmartStatusPositive = true,
                        )
                    }
                }
            }
        }
    }

    private fun refreshIotCatalogCategories() {
        val repo = unifiedIotCatalog ?: return
        viewModelScope.launch {
            val cats = withContext(ioDispatcher) {
                if (repo.isAvailable()) repo.categories() else emptyList()
            }
            mutableUiState.update { it.copy(iotCategories = cats) }
        }
    }

    private fun refreshIotManufacturersAndProfiles(append: Boolean) {
        val repo = unifiedIotCatalog ?: return
        val cat = uiState.value.selectedIotCategory
        viewModelScope.launch {
            val mfrs = if (cat != null) withContext(ioDispatcher) { repo.manufacturersForCategory(cat, "") } else emptyList()
            mutableUiState.update { it.copy(iotManufacturers = mfrs) }
            refreshIotCatalogFromSqlite(append = append)
        }
    }

    private fun refreshIotCatalogFromSqlite(append: Boolean) {
        val repo = unifiedIotCatalog ?: return
        iotCatalogJob?.cancel()
        val snap = uiState.value
        val nextPage = if (append) snap.iotPage + 1 else 0
        if (!append && snap.selectedIotCategory == null && snap.iotSearchQuery.isBlank()) {
            mutableUiState.update { it.copy(iotProfiles = emptyList(), iotPage = 0, iotTotalCount = 0, iotHasMore = false) }
            return
        }
        iotCatalogJob = viewModelScope.launch {
            val pageRes = withContext(ioDispatcher) {
                if (!repo.isAvailable()) null
                else repo.searchProfilesPage(
                    categoryKey = snap.selectedIotCategory,
                    manufacturer = snap.selectedIotManufacturer,
                    query = snap.iotSearchQuery,
                    page = nextPage,
                    pageSize = 30,
                )
            } ?: return@launch
            mutableUiState.update { cur ->
                val merged = if (append) (cur.iotProfiles + pageRes.items).distinctBy { it.profileKey } else pageRes.items
                cur.copy(
                    iotProfiles = merged,
                    iotPage = pageRes.page,
                    iotTotalCount = pageRes.totalCount,
                    iotHasMore = pageRes.hasMore,
                )
            }
        }
    }

    private fun refreshIrCatalogFromSqlite(append: Boolean) {
        val dbRepo = universalCatalog?.unifiedCatalogOrNull() ?: return
        val snap = uiState.value
        val cat = snap.selectedCategory
        if (!append && cat == null && snap.searchQuery.isBlank()) return
        val targetPage = if (append) snap.irPage + 1 else 0
        irCatalogJob?.cancel()
        irCatalogJob = viewModelScope.launch {
            val (dbBrands, pageRes) = withContext(ioDispatcher) {
                val b = if (!append && cat != null) {
                    dbRepo.brandsForCategory(cat.name, snap.irBrandQuery).map { BrandProfileSummary(it.brand, it.profileCount) }
                } else null
                val p = dbRepo.searchProfilesPage(
                    categoryKey = cat?.name,
                    brand = snap.selectedBrand,
                    query = snap.searchQuery,
                    page = targetPage,
                    pageSize = 40,
                )
                b to p
            }
            val mappedEntries = pageRes.items.map { s ->
                TvCatalogEntry(
                    id = s.profileKey,
                    brand = s.brand,
                    model = s.model,
                    assetPath = "sqlite://${s.profileKey}",
                    protocolLabel = s.protocolSummary,
                    provenance = IrProfileProvenance(
                        sourceRepo = s.sourceRepoUrl,
                        sourcePath = s.sourcePath,
                        commitSha = s.sourceCommitSha,
                        sha256 = s.sourceSha256,
                        licenseSpdx = s.licenseSpdx,
                    ),
                    category = s.category,
                    carrierFrequencyHz = s.carrierHz,
                    supportedCommands = s.actionPreview,
                )
            }
            mutableUiState.update { cur ->
                val mergedEntries = if (append) {
                    (cur.entries + mappedEntries).distinctBy { it.id }
                } else if (cur.entries.isNotEmpty()) {
                    val seenBrandModel = cur.entries.map { "${it.brand.lowercase()}|${it.model.lowercase()}" }.toSet()
                    cur.entries + mappedEntries.filterNot { "${it.brand.lowercase()}|${it.model.lowercase()}" in seenBrandModel }
                } else {
                    mappedEntries
                }
                cur.copy(
                    brands = dbBrands ?: cur.brands,
                    entries = mergedEntries,
                    irPage = pageRes.page,
                    irTotalCount = maxOf(pageRes.totalCount, mergedEntries.size),
                    irHasMore = pageRes.hasMore,
                )
            }
        }
    }

    companion object {
        fun defaultPortForTransport(tp: TransportType): Int = when (tp) {
            TransportType.TUYA_LAN -> 6668
            TransportType.MQTT -> 1883
            TransportType.LAN_HTTP, TransportType.HOME_ASSISTANT -> 8123
            TransportType.KASA_TCP -> 9999
            TransportType.SONOFF_DIY -> 8081
            TransportType.XIAOMI_MIIO -> 54321
            TransportType.MATTER -> 5540
            TransportType.SHELLY_HTTP_RPC, TransportType.TASMOTA_HTTP, TransportType.ESPHOME_REST -> 80
            else -> 80
        }
    }
}
