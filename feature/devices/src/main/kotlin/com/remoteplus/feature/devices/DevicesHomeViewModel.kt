package com.remoteplus.feature.devices

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val infraredChecks = Dispatchers.IO.limitedParallelism(1)
private val nativeChecks = Dispatchers.IO.limitedParallelism(1)

enum class HomeTab(val labelEn: String) {
    FAVORITES("Favorites"),
    ALL("All"),
    UNASSIGNED("Unassigned"),
}

sealed interface HardwareStatusState {
    data object Checking : HardwareStatusState

    data class Result(
        val infrared: IrCapabilities,
        val nativeBridge: NativeBridgeStatus,
        val previousWorkPending: Boolean = false,
    ) : HardwareStatusState
}

data class DevicesHomeUiState(
    val hardwareStatus: HardwareStatusState = HardwareStatusState.Checking,
    val allDevices: List<PairedDevice> = emptyList(),
    val filteredDevices: List<PairedDevice> = emptyList(),
    val rooms: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedRoom: String? = null,
    val pendingDelete: PairedDevice? = null,
    val isDeleting: Boolean = false,
    val deleteFailed: Boolean = false,
    val pendingRename: PairedDevice? = null,
    val renameNameDraft: String = "",
    val renameRoomDraft: String = "",
    // Sprint 03 Smart Home state (backward-compatible defaults)
    val homes: List<Home> = emptyList(),
    val activeHome: Home = Home(1L, "My Smart Home", isDefault = true),
    val allIotDevices: List<SmartDevice> = emptyList(),
    val filteredIotDevices: List<SmartDevice> = emptyList(),
    val iotStates: Map<Long, SmartDeviceState> = emptyMap(),
    val deviceGroups: List<DeviceGroup> = emptyList(),
    val quickScenes: List<Scene> = emptyList(),
    val todayEnergyKwh: Double = 0.0,
    val currentLoadWatts: Double = 0.0,
    val smartBanner: String? = null,
    val pendingDeleteIot: SmartDevice? = null,
    val selectedHomeTab: HomeTab = HomeTab.ALL,
    val showEnergyCard: Boolean = true,
    val showIndoorEnvCard: Boolean = true,
    val showQuickScenesCard: Boolean = true,
    val indoorTempC: Double? = null,
    val indoorHumidityPct: Double? = null,
    val indoorSensorName: String? = null,
)

private data class HomeFilterState(
    val searchQuery: String = "",
    val selectedRoom: String? = null,
    val selectedTab: HomeTab = HomeTab.ALL,
    val pendingDelete: PairedDevice? = null,
    val isDeleting: Boolean = false,
    val deleteFailed: Boolean = false,
    val pendingRename: PairedDevice? = null,
    val renameNameDraft: String = "",
    val renameRoomDraft: String = "",
    val smartBanner: String? = null,
    val pendingDeleteIot: SmartDevice? = null,
)

class DevicesHomeViewModel(
    private val detectInfrared: () -> IrCapabilities,
    private val checkNativeBridge: () -> NativeBridgeStatus,
    private val repository: DeviceRepository,
    private val infraredWorker: CoroutineDispatcher = infraredChecks,
    private val nativeWorker: CoroutineDispatcher = nativeChecks,
    private val smartRepo: SmartHomeRepository? = null,
    private val preferencesRepo: AppPreferencesRepository? = null,
    private val universalDispatcher: UniversalDeviceDispatcher? = null,
    private val energyEngine: EnergyEngine? = null,
    private val automationEngine: AutomationEngine? = null,
) : ViewModel() {
    private val hardwareFlow = MutableStateFlow<HardwareStatusState>(HardwareStatusState.Checking)
    private val filterFlow = MutableStateFlow(HomeFilterState())
    private var checkJob: Job? = null

    private val smartHomeFlow = combine(
        smartRepo?.observeHomes() ?: flowOf(listOf(Home(1L, "My Smart Home", isDefault = true))),
        smartRepo?.observeIotDevices() ?: flowOf(emptyList()),
        smartRepo?.observeIotDeviceStates() ?: flowOf(emptyList()),
        smartRepo?.observeDeviceGroups(1L) ?: flowOf(emptyList()),
        smartRepo?.observeScenes() ?: flowOf(emptyList()),
    ) { homes, iotDevices, states, groups, scenes ->
        SmartSnapshot(homes, iotDevices, states, groups, scenes)
    }

    private data class SmartSnapshot(
        val homes: List<Home>,
        val iotDevices: List<SmartDevice>,
        val iotStates: List<SmartDeviceState>,
        val groups: List<DeviceGroup>,
        val scenes: List<Scene>,
    )

    val uiState: StateFlow<DevicesHomeUiState> = combine(
        hardwareFlow,
        repository.observeDevices(),
        filterFlow,
        smartHomeFlow,
        preferencesRepo?.preferences ?: flowOf(com.remoteplus.core.database.UserPreferences()),
    ) { hardware, devices, filter, smart, prefs ->
        val activeHome = smart.homes.firstOrNull { it.id == prefs.activeHomeId }
            ?: smart.homes.firstOrNull()
            ?: Home(1L, "My Smart Home", isDefault = true)
        val homeIot = smart.iotDevices.filter { it.homeId == activeHome.id }
        val rooms = (devices.map { it.room } + homeIot.map { it.room } + smart.groups.map { it.roomName })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        val effectiveRoom = filter.selectedRoom?.takeIf { it in rooms }
        val query = filter.searchQuery.trim()
        val filtered = devices.filter { device ->
            val matchesTab = when (filter.selectedTab) {
                HomeTab.ALL -> true
                HomeTab.FAVORITES -> device.isFavorite
                HomeTab.UNASSIGNED -> device.room.isBlank() || device.room.equals("Unassigned", ignoreCase = true)
            }
            val matchesRoom = effectiveRoom == null || device.room == effectiveRoom
            val matchesQuery = query.isEmpty() ||
                device.name.contains(query, ignoreCase = true) ||
                device.brand.contains(query, ignoreCase = true) ||
                device.model.contains(query, ignoreCase = true) ||
                device.room.contains(query, ignoreCase = true)
            matchesTab && matchesRoom && matchesQuery
        }
        val filteredIot = homeIot.filter { dev ->
            val matchesTab = when (filter.selectedTab) {
                HomeTab.ALL -> true
                HomeTab.FAVORITES -> dev.isFavorite
                HomeTab.UNASSIGNED -> dev.room.isBlank() || dev.room.equals("Unassigned", ignoreCase = true)
            }
            val matchesRoom = effectiveRoom == null || dev.room == effectiveRoom
            val matchesQuery = query.isEmpty() ||
                dev.name.contains(query, ignoreCase = true) ||
                dev.brand.contains(query, ignoreCase = true) ||
                dev.room.contains(query, ignoreCase = true)
            matchesTab && matchesRoom && matchesQuery
        }

        val stateById = smart.iotStates.associateBy { it.deviceId }
        val sensorCandidate = homeIot
            .mapNotNull { dev ->
                stateById[dev.id]?.let { st ->
                    if (st.temperatureC != null || st.humidityPct != null) dev to st else null
                }
            }
            .sortedWith(
                compareByDescending<Pair<SmartDevice, SmartDeviceState>> { it.second.online }
                    .thenByDescending { it.second.lastSeenEpochMs },
            )
            .firstOrNull()

        val summary = if (energyEngine != null && homeIot.isNotEmpty()) {
            energyEngine.computeHomeSummary(homeIot, EnergyPeriod.DAY, prefs.tariffIdrPerKwh, ZoneId.systemDefault())
        } else {
            null
        }

        DevicesHomeUiState(
            hardwareStatus = hardware,
            allDevices = devices,
            filteredDevices = filtered,
            rooms = rooms,
            searchQuery = filter.searchQuery,
            selectedRoom = effectiveRoom,
            pendingDelete = filter.pendingDelete,
            isDeleting = filter.isDeleting,
            deleteFailed = filter.deleteFailed,
            pendingRename = filter.pendingRename,
            renameNameDraft = filter.renameNameDraft,
            renameRoomDraft = filter.renameRoomDraft,
            homes = smart.homes,
            activeHome = activeHome,
            allIotDevices = homeIot,
            filteredIotDevices = filteredIot,
            iotStates = stateById,
            deviceGroups = smart.groups.filter { it.homeId == activeHome.id },
            quickScenes = smart.scenes.filter { it.homeId == activeHome.id },
            todayEnergyKwh = summary?.totalKwh ?: 0.0,
            currentLoadWatts = summary?.currentLoadWatts ?: 0.0,
            smartBanner = filter.smartBanner,
            pendingDeleteIot = filter.pendingDeleteIot,
            selectedHomeTab = filter.selectedTab,
            showEnergyCard = prefs.showEnergyCard,
            showIndoorEnvCard = prefs.showIndoorEnvCard,
            showQuickScenesCard = prefs.showQuickScenesCard,
            indoorTempC = sensorCandidate?.second?.temperatureC,
            indoorHumidityPct = sensorCandidate?.second?.humidityPct,
            indoorSensorName = sensorCandidate?.first?.name,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DevicesHomeUiState(),
    )

    init {
        refreshHardware()
    }

    @MainThread
    fun refreshHardware() {
        if (checkJob?.isActive == true) {
            val current = hardwareFlow.value
            if (current is HardwareStatusState.Result) {
                hardwareFlow.value = current.copy(previousWorkPending = true)
            }
            return
        }
        checkJob = viewModelScope.launch {
            val infrared = async(infraredWorker) { detectInfrared() }
            val native = async(nativeWorker) { checkNativeBridge() }
            val result = withTimeoutOrNull(RemoteTimeouts.CAPABILITY_CHECK_MS) {
                HardwareStatusState.Result(infrared.await(), native.await())
            }
            if (result != null) {
                hardwareFlow.value = result
            } else {
                val timedOut = HardwareStatusState.Result(
                    infrared = if (infrared.isCompleted) infrared.await()
                    else IrCapabilities.Unavailable(IrCapabilityFailure.TIMED_OUT),
                    nativeBridge = if (native.isCompleted) native.await() else NativeBridgeStatus.CheckTimedOut,
                    previousWorkPending = true,
                )
                hardwareFlow.value = timedOut
                infrared.join()
                native.join()
                hardwareFlow.value = timedOut.copy(previousWorkPending = false)
            }
        }
    }

    fun selectHome(homeId: Long) {
        viewModelScope.launch { preferencesRepo?.setActiveHomeId(homeId) }
    }

    fun createHome(name: String) {
        val repo = smartRepo ?: return
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val newId = repo.saveHome(Home(name = clean, createdAtEpochMs = System.currentTimeMillis()))
            if (newId > 0L) preferencesRepo?.setActiveHomeId(newId)
        }
    }

    fun createRoomGroup(name: String, roomName: String, memberIds: List<String>) {
        val repo = smartRepo ?: return
        val cleanName = name.trim()
        val cleanRoom = roomName.trim().ifEmpty { "Living Room" }
        if (cleanName.isEmpty() || memberIds.isEmpty()) {
            filterFlow.update { it.copy(smartBanner = "Enter group name and select at least one device.") }
            return
        }
        viewModelScope.launch {
            val homeId = uiState.value.activeHome.id
            repo.saveRoom(HomeRoom(homeId = homeId, name = cleanRoom))
            repo.saveDeviceGroup(
                DeviceGroup(
                    homeId = homeId,
                    name = cleanName,
                    roomName = cleanRoom,
                    category = DeviceCategory.SMART_BULB,
                    memberDeviceIds = memberIds,
                ),
            )
            filterFlow.update { it.copy(smartBanner = "Created room group '$cleanName' (${memberIds.size} devices).") }
        }
    }

    fun quickToggleIot(device: SmartDevice, authenticatedUnlock: Boolean = false) {
        val disp = universalDispatcher ?: return
        val currentOn = uiState.value.iotStates[device.id]?.powerOn == true
        val action = if (currentOn) UniversalActionType.POWER_OFF else UniversalActionType.POWER_ON
        viewModelScope.launch {
            val res = disp.dispatch(
                UniversalCommand(
                    requestId = "home-${UUID.randomUUID()}",
                    targetUniversalId = device.universalId,
                    action = action,
                    source = CommandSource.MANUAL_UI,
                    authenticatedUnlock = authenticatedUnlock,
                ),
            )
            if (res.status == UniversalDispatchStatus.LOCKED || res.status == UniversalDispatchStatus.FAILED || res.status == UniversalDispatchStatus.OFFLINE) {
                filterFlow.update { it.copy(smartBanner = "${device.name}: ${res.message}") }
            }
        }
    }

    fun runQuickScene(sceneId: Long) {
        val eng = automationEngine ?: return
        viewModelScope.launch {
            val outcomes = eng.runScene(sceneId)
            filterFlow.update { it.copy(smartBanner = "Scene: ${outcomes.joinToString("; ")}") }
        }
    }

    fun requestDeleteIot(device: SmartDevice) {
        filterFlow.update { it.copy(pendingDeleteIot = device) }
    }

    fun cancelDeleteIot() {
        filterFlow.update { it.copy(pendingDeleteIot = null) }
    }

    fun confirmDeleteIot() {
        val target = filterFlow.value.pendingDeleteIot ?: return
        val repo = smartRepo ?: return
        viewModelScope.launch {
            repo.deleteIotDevice(target.id)
            filterFlow.update { it.copy(pendingDeleteIot = null, smartBanner = "Removed smart device '${target.name}'.") }
        }
    }

    fun dismissSmartBanner() {
        filterFlow.update { it.copy(smartBanner = null) }
    }

    fun selectHomeTab(tab: HomeTab) {
        filterFlow.update {
            it.copy(
                selectedTab = tab,
                selectedRoom = if (tab != HomeTab.ALL) null else it.selectedRoom,
                deleteFailed = false,
            )
        }
    }

    fun updateDashboardCards(
        showEnergyCard: Boolean,
        showIndoorEnvCard: Boolean,
        showQuickScenesCard: Boolean,
    ) {
        viewModelScope.launch {
            preferencesRepo?.setDashboardCards(
                showEnergyCard = showEnergyCard,
                showIndoorEnvCard = showIndoorEnvCard,
                showQuickScenesCard = showQuickScenesCard,
            )
        }
    }

    fun toggleIotFavorite(device: SmartDevice) {
        val repo = smartRepo ?: return
        viewModelScope.launch {
            repo.saveIotDevice(device.copy(isFavorite = !device.isFavorite))
        }
    }

    fun onSearchQueryChange(query: String) {
        filterFlow.update { it.copy(searchQuery = query, deleteFailed = false) }
    }

    fun onSelectRoom(room: String?) {
        filterFlow.update { it.copy(selectedRoom = room, deleteFailed = false) }
    }

    fun clearFilters() {
        filterFlow.update { it.copy(searchQuery = "", selectedRoom = null) }
    }

    /** Resets all stale tabs/rooms/search queries after saving a new device so it shows immediately on Home. */
    fun onDeviceSaved() {
        filterFlow.update {
            it.copy(
                searchQuery = "",
                selectedRoom = null,
                selectedTab = HomeTab.ALL,
                deleteFailed = false,
            )
        }
    }

    fun requestDelete(device: PairedDevice) {
        filterFlow.update { it.copy(pendingDelete = device, deleteFailed = false) }
    }

    fun cancelDelete() {
        if (filterFlow.value.isDeleting) return
        filterFlow.update { it.copy(pendingDelete = null) }
    }

    fun confirmDelete() {
        val target = filterFlow.value.pendingDelete ?: return
        if (filterFlow.value.isDeleting) return
        filterFlow.update { it.copy(isDeleting = true, deleteFailed = false) }
        viewModelScope.launch {
            val ok = repository.deleteDevice(target.id)
            filterFlow.update {
                if (ok) {
                    it.copy(pendingDelete = null, isDeleting = false, deleteFailed = false)
                } else {
                    it.copy(pendingDelete = null, isDeleting = false, deleteFailed = true)
                }
            }
        }
    }

    fun toggleFavorite(device: PairedDevice) {
        viewModelScope.launch {
            repository.setDeviceFavorite(device.id, !device.isFavorite)
        }
    }

    fun requestRename(device: PairedDevice) {
        filterFlow.update {
            it.copy(
                pendingRename = device,
                renameNameDraft = device.name,
                renameRoomDraft = device.room,
            )
        }
    }

    fun onRenameNameChange(value: String) {
        filterFlow.update { it.copy(renameNameDraft = value) }
    }

    fun onRenameRoomChange(value: String) {
        filterFlow.update { it.copy(renameRoomDraft = value) }
    }

    fun cancelRename() {
        filterFlow.update { it.copy(pendingRename = null) }
    }

    fun confirmRename() {
        val target = filterFlow.value.pendingRename ?: return
        val name = filterFlow.value.renameNameDraft.trim()
        val room = filterFlow.value.renameRoomDraft.trim()
        if (name.isEmpty() || room.isEmpty()) return
        viewModelScope.launch {
            repository.updateDeviceMetadata(target.id, name, room)
            filterFlow.update { it.copy(pendingRename = null) }
        }
    }

    fun duplicateDevice(device: PairedDevice) {
        viewModelScope.launch {
            repository.duplicateDevice(device.id, UUID.randomUUID().toString(), "Copy")
        }
    }
}
