package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class RemoteSessionReceipt(
    val signalName: String,
    val receipt: IrSendReceipt,
)

sealed interface TvRemoteUiState {
    data object Loading : TvRemoteUiState
    data object MissingDevice : TvRemoteUiState
    data class ProfileError(val bridgeUnavailable: Boolean) : TvRemoteUiState
    data class Ready(
        val device: PairedDevice,
        val profile: TvProfile,
        val activeSignalName: String? = null,
        val lastReceipt: RemoteSessionReceipt? = null,
    ) : TvRemoteUiState
}

class TvRemoteViewModel(
    private val deviceId: Long,
    private val repository: DeviceRepository,
    private val catalog: BundledTvCatalog,
    private val dispatcher: IrDispatcher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val universalCatalog: UniversalDeviceCatalog? = null,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<TvRemoteUiState>(TvRemoteUiState.Loading)
    val uiState = mutableUiState.asStateFlow()

    init {
        loadDeviceAndProfile()
    }

    private fun loadDeviceAndProfile() {
        viewModelScope.launch {
            val device = repository.getDevice(deviceId)
            if (device == null) {
                mutableUiState.value = TvRemoteUiState.MissingDevice
                return@launch
            }
            val customProfile = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
                repository.getCustomProfile(device.profileId)
            }
            if (customProfile != null) {
                val mapped = TvProfile(
                    entry = TvCatalogEntry(
                        id = customProfile.profileId,
                        brand = device.brand,
                        model = device.model,
                        assetPath = "",
                        protocolLabel = device.protocolLabel,
                        provenance = IrProfileProvenance("Local Custom", "Room/SAF", "user-saved", "validated", "GPL-3.0-or-later"),
                        category = customProfile.category,
                    ),
                    signals = customProfile.signals.map { sig ->
                        TvSignal(
                            name = sig.name,
                            action = TvAction.fromSignalName(sig.name),
                            frame = IrFrame(sig.carrierHz, sig.timingsUs.toIntArray()),
                        )
                    },
                )
                mutableUiState.value = TvRemoteUiState.Ready(device = device, profile = mapped)
                return@launch
            }

            val profileResult = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
                withContext(ioDispatcher) {
                    universalCatalog?.loadIrProfile(device.profileId) ?: catalog.loadProfile(device.profileId)
                }
            }
            mutableUiState.value = when (profileResult) {
                is TvProfileLoadResult.Ready -> TvRemoteUiState.Ready(
                    device = device,
                    profile = profileResult.profile,
                )
                TvProfileLoadResult.NativeBridgeUnavailable ->
                    TvRemoteUiState.ProfileError(bridgeUnavailable = true)
                else ->
                    TvRemoteUiState.ProfileError(bridgeUnavailable = false)
            }
        }
    }

    fun sendSignal(signal: TvSignal) {
        val current = mutableUiState.value as? TvRemoteUiState.Ready ?: return
        if (current.activeSignalName != null) return
        val requestId = "tv-${current.device.id}-${signal.name}-${idGenerator()}"
        mutableUiState.update { state ->
            (state as? TvRemoteUiState.Ready)?.copy(activeSignalName = signal.name) ?: state
        }
        viewModelScope.launch {
            val receipt = dispatcher.send(requestId, signal.frame)
            repository.recordCommandReceipt(
                CommandReceipt(
                    deviceId = current.device.id,
                    deviceName = current.device.name,
                    actionLabel = signal.name,
                    statusLabel = receipt.name,
                    detail = "${signal.frame.carrierHz} Hz · ${current.device.protocolLabel}",
                    timestampEpochMs = System.currentTimeMillis(),
                ),
            )
            mutableUiState.update { state ->
                (state as? TvRemoteUiState.Ready)?.copy(
                    activeSignalName = null,
                    lastReceipt = RemoteSessionReceipt(signal.name, receipt),
                ) ?: state
            }
        }
    }
}
