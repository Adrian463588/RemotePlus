package com.remoteplus.feature.energy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyCsvExporter
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.EnergyDashboardSummary
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EnergyDeviceRow(
    val device: SmartDevice,
    val state: SmartDeviceState?,
    val summary: EnergyDashboardSummary,
)

data class EnergyDashboardUiState(
    val isLoading: Boolean = true,
    val selectedPeriod: EnergyPeriod = EnergyPeriod.DAY,
    val periodOffset: Int = 0,
    val periodLabel: String = "Today",
    val tariffIdrPerKwh: Double = 1444.70,
    val activeHomeName: String = "My Smart Home",
    val summary: EnergyDashboardSummary = EnergyDashboardSummary(
        totalKwh = 0.0,
        estimatedCostIdr = 0.0,
        currentLoadWatts = 0.0,
        peakWatts = 0.0,
        activeHours = 0.0,
        isEstimated = false,
        incompleteCoverage = false,
        buckets = emptyList(),
    ),
    val meteredDevices: List<EnergyDeviceRow> = emptyList(),
    val isRefreshing: Boolean = false,
    val statusBanner: String? = null,
)

class EnergyDashboardViewModel(
    private val smartRepo: SmartHomeRepository,
    private val preferencesRepo: AppPreferencesRepository,
    private val energyEngine: EnergyEngine,
    private val dispatcher: UniversalDeviceDispatcher,
) : ViewModel() {
    private val selectedPeriod = MutableStateFlow(EnergyPeriod.DAY)
    private val periodOffset = MutableStateFlow(0)
    private val refreshTick = MutableStateFlow(0L)
    private val isRefreshing = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)

    private val repoInputs = combine(
        smartRepo.observeHomes(),
        smartRepo.observeIotDevices(),
        smartRepo.observeIotDeviceStates(),
        preferencesRepo.preferences,
    ) { homes, devices, states, prefs ->
        val activeHome = homes.firstOrNull { it.id == prefs.activeHomeId } ?: homes.firstOrNull()
        val homeDevices = if (activeHome != null) {
            devices.filter { it.homeId == activeHome.id }
        } else {
            devices
        }
        Triple(activeHome?.name ?: "My Smart Home", homeDevices to states, prefs.tariffIdrPerKwh)
    }

    private val controlInputs = combine(
        selectedPeriod,
        periodOffset,
        refreshTick,
        isRefreshing,
        statusBanner,
    ) { period, offset, _, refreshing, banner ->
        EnergyControlSnapshot(period, offset, refreshing, banner)
    }

    private data class EnergyControlSnapshot(
        val period: EnergyPeriod,
        val offset: Int,
        val refreshing: Boolean,
        val banner: String?,
    )

    val uiState: StateFlow<EnergyDashboardUiState> = combine(
        repoInputs,
        controlInputs,
    ) { (homeName, devStatePair, tariff), ctrl ->
        val (devices, states) = devStatePair
        val stateMap = states.associateBy { it.deviceId }
        val metered = devices.filter { dev ->
            DeviceCapability.ENERGY_POWER_W in dev.capabilities ||
                DeviceCapability.ENERGY_CUMULATIVE_KWH in dev.capabilities ||
                stateMap[dev.id]?.activePowerW != null
        }
        val zone = ZoneId.systemDefault()
        val period = ctrl.period
        val offset = ctrl.offset
        val homeSummary = energyEngine.computeHomeSummary(metered, period, tariff, zone, periodOffset = offset)
        val periodTitle = energyEngine.formatPeriodLabel(period, periodOffset = offset, zoneId = zone)
        val rows = metered.map { dev ->
            EnergyDeviceRow(
                device = dev,
                state = stateMap[dev.id],
                summary = energyEngine.computeDeviceSummary(dev.id, period, tariff, zone, periodOffset = offset),
            )
        }.sortedByDescending { it.summary.totalKwh }

        EnergyDashboardUiState(
            isLoading = false,
            selectedPeriod = period,
            periodOffset = offset,
            periodLabel = periodTitle,
            tariffIdrPerKwh = tariff,
            activeHomeName = homeName,
            summary = homeSummary,
            meteredDevices = rows,
            isRefreshing = ctrl.refreshing,
            statusBanner = ctrl.banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EnergyDashboardUiState(),
    )

    fun selectPeriod(period: EnergyPeriod) {
        selectedPeriod.value = period
        periodOffset.value = 0
    }

    fun previousPeriod() {
        periodOffset.value = periodOffset.value - 1
    }

    fun nextPeriod() {
        if (periodOffset.value < 0) {
            periodOffset.value = periodOffset.value + 1
        }
    }

    fun refreshAllMeters() {
        val currentDevices = uiState.value.meteredDevices
        if (currentDevices.isEmpty()) {
            statusBanner.value = "No metering smart plugs or monitors paired yet."
            return
        }
        viewModelScope.launch {
            isRefreshing.value = true
            var confirmed = 0
            for (row in currentDevices) {
                val res = dispatcher.refreshIotDeviceState(row.device.id)
                if (res.confirmedState?.online == true) confirmed++
            }
            isRefreshing.value = false
            refreshTick.value = System.currentTimeMillis()
            statusBanner.value = "Refreshed $confirmed / ${currentDevices.size} local device meters."
        }
    }

    suspend fun buildExportCsv(): String {
        val devices = uiState.value.meteredDevices
        if (devices.isEmpty()) {
            return EnergyCsvExporter.toCsv("No Metered Devices", emptyList())
        }
        val sb = StringBuilder()
        val zone = ZoneId.systemDefault()
        for ((idx, row) in devices.withIndex()) {
            val samples = smartRepo.listEnergySamples(row.device.id)
            val csv = EnergyCsvExporter.toCsv(row.device.name, samples, zone)
            val lines = csv.lines()
            if (idx == 0) {
                lines.filter { it.isNotEmpty() }.forEach { sb.appendLine(it) }
            } else {
                lines.drop(1).filter { it.isNotEmpty() }.forEach { sb.appendLine(it) }
            }
        }
        return sb.toString()
    }

    fun reportExportStatus(message: String) {
        statusBanner.value = message
    }

    fun dismissBanner() {
        statusBanner.value = null
    }
}
