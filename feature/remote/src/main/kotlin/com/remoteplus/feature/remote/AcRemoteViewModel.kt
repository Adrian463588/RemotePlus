package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AcRemoteUiState {
    data object Loading : AcRemoteUiState
    data object MissingDevice : AcRemoteUiState
    data class Ready(
        val device: PairedDevice,
        val desired: DesiredAcState,
        val isSending: Boolean = false,
        val lastReceipt: RemoteSessionReceipt? = null,
        val lastPacketHex: String? = null,
        val errorBanner: String? = null,
    ) : AcRemoteUiState
}

class AcRemoteViewModel(
    private val deviceId: Long,
    private val repository: DeviceRepository,
    private val dispatcher: IrDispatcher,
    private val encodeAcState: (AcProtocol, DesiredAcState) -> NativeEncodeResult = NativeBridge::encodeAcState,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<AcRemoteUiState>(AcRemoteUiState.Loading)
    val uiState = mutableUiState.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val device = repository.getDevice(deviceId)
            if (device == null) {
                mutableUiState.value = AcRemoteUiState.MissingDevice
                return@launch
            }
            val defaultProto = if (device.profileId.contains("coolix", ignoreCase = true)) {
                AcProtocol.COOLIX_24BIT
            } else {
                AcProtocol.LG_28BIT
            }
            val saved = repository.getDesiredAcState(deviceId) ?: DesiredAcState(
                deviceId = deviceId,
                protocol = defaultProto,
                powerOn = false,
                temperatureC = 24.coerceIn(defaultProto.minTempC, defaultProto.maxTempC),
                mode = AcMode.COOL,
                fanSpeed = AcFanSpeed.AUTO,
                updatedAtEpochMs = clockMs(),
            )
            mutableUiState.value = AcRemoteUiState.Ready(device = device, desired = saved)
        }
    }

    fun togglePower(powerOn: Boolean) {
        updateAndDispatch("Power ${if (powerOn) "ON" else "OFF"}") { it.copy(powerOn = powerOn) }
    }

    fun stepTemperature(deltaC: Int) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val min = current.desired.protocol.minTempC
        val max = current.desired.protocol.maxTempC
        val nextTemp = (current.desired.temperatureC + deltaC).coerceIn(min, max)
        if (nextTemp == current.desired.temperatureC && current.desired.powerOn) return
        updateAndDispatch("Temp ${nextTemp}°C") { it.copy(powerOn = true, temperatureC = nextTemp) }
    }

    fun selectMode(mode: AcMode) {
        updateAndDispatch("Mode ${mode.labelEn}") { it.copy(powerOn = true, mode = mode) }
    }

    fun selectFanSpeed(fan: AcFanSpeed) {
        updateAndDispatch("Fan ${fan.labelEn}") { it.copy(powerOn = true, fanSpeed = fan) }
    }

    fun toggleSwing() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val nextSwing = !current.desired.swing
        updateAndDispatch("Swing ${if (nextSwing) "ON" else "OFF"}") { it.copy(powerOn = true, swing = nextSwing) }
    }

    private fun updateAndDispatch(actionLabel: String, transform: (DesiredAcState) -> DesiredAcState) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (current.isSending) return
        val candidate = transform(current.desired).copy(updatedAtEpochMs = clockMs())
        mutableUiState.update { (it as? AcRemoteUiState.Ready)?.copy(isSending = true, errorBanner = null) ?: it }

        viewModelScope.launch {
            val encoded = withContext(ioDispatcher) { encodeAcState(candidate.protocol, candidate) }
            when (encoded) {
                NativeEncodeResult.BridgeUnavailable -> {
                    mutableUiState.update {
                        (it as? AcRemoteUiState.Ready)?.copy(
                            isSending = false,
                            errorBanner = "Rust IR engine unavailable; AC packet was not encoded.",
                        ) ?: it
                    }
                }
                NativeEncodeResult.Rejected -> {
                    mutableUiState.update {
                        (it as? AcRemoteUiState.Ready)?.copy(
                            isSending = false,
                            errorBanner = "Requested AC parameters are outside ${candidate.protocol.label} bounds.",
                        ) ?: it
                    }
                }
                is NativeEncodeResult.Ready -> {
                    val receipt = dispatcher.send("ac-${current.device.id}-${idGenerator()}", encoded.frame)
                    val packetHex = encoded.packetWord?.let { word -> "0x${word.toUInt().toString(16).uppercase()}" }
                    if (receipt == IrSendReceipt.SENT_UNVERIFIED) {
                        repository.saveDesiredAcState(candidate)
                    }
                    repository.recordCommandReceipt(
                        CommandReceipt(
                            deviceId = current.device.id,
                            deviceName = current.device.name,
                            actionLabel = actionLabel,
                            statusLabel = receipt.name,
                            detail = "Checksum ${packetHex ?: "verified"} · Desired ${candidate.temperatureC}°C ${candidate.mode.name}",
                            timestampEpochMs = clockMs(),
                        ),
                    )
                    mutableUiState.update {
                        (it as? AcRemoteUiState.Ready)?.copy(
                            desired = if (receipt == IrSendReceipt.SENT_UNVERIFIED) candidate else current.desired,
                            isSending = false,
                            lastReceipt = RemoteSessionReceipt(actionLabel, receipt),
                            lastPacketHex = packetHex,
                        ) ?: it
                    }
                }
            }
        }
    }
}
