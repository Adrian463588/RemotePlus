package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.AcAirflowDirection
import com.remoteplus.core.model.AcCommandTrigger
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    private val mutableDeletedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val deletedEvents = mutableDeletedEvents.asSharedFlow()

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
            val defaultProto = AcProtocol.resolve(device.profileId, device.brand, device.model, device.protocolLabel)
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
        updateAndDispatch("Power ${if (powerOn) "ON" else "OFF"}") {
            if (!powerOn) {
                it.copy(
                    powerOn = false,
                    turboMode = false,
                    ecoMode = false,
                    quietMode = false,
                    sleepMode = false,
                    trigger = AcCommandTrigger.POWER_OFF,
                )
            } else {
                it.copy(
                    powerOn = true,
                    trigger = AcCommandTrigger.POWER_ON,
                )
            }
        }
    }

    fun stepTemperature(deltaC: Int) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val min = current.desired.protocol.minTempC
        val max = current.desired.protocol.maxTempC
        val nextTemp = (current.desired.temperatureC + deltaC).coerceIn(min, max)
        if (nextTemp == current.desired.temperatureC && current.desired.powerOn) return
        updateAndDispatch("Temp ${nextTemp}°C") {
            it.copy(
                powerOn = true,
                temperatureC = nextTemp,
                trigger = if (!it.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
            )
        }
    }

    fun selectMode(mode: AcMode) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (mode !in current.desired.protocol.capabilities.supportedModes) {
            setUnsupportedError("${mode.labelEn} mode", current.desired.protocol.label)
            return
        }
        updateAndDispatch("Mode ${mode.labelEn}") {
            val clearEco = mode != AcMode.COOL && it.ecoMode
            it.copy(
                powerOn = true,
                mode = mode,
                ecoMode = if (clearEco) false else it.ecoMode,
                trigger = if (!it.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
            )
        }
    }

    fun cycleMode() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val modes = AcMode.entries.filter { it in current.desired.protocol.capabilities.supportedModes }
        if (modes.isEmpty()) return
        val nextIdx = (modes.indexOf(current.desired.mode) + 1) % modes.size
        selectMode(modes[nextIdx])
    }

    fun selectFanSpeed(fan: AcFanSpeed) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (fan !in current.desired.protocol.capabilities.supportedFans) {
            setUnsupportedError("${fan.labelEn} fan speed", current.desired.protocol.label)
            return
        }
        updateAndDispatch("Fan ${fan.labelEn}") {
            it.copy(
                powerOn = true,
                fanSpeed = fan,
                trigger = if (!it.powerOn) AcCommandTrigger.POWER_ON else AcCommandTrigger.FULL_STATE,
            )
        }
    }

    fun cycleFanSpeed() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val fans = AcFanSpeed.entries.filter { it in current.desired.protocol.capabilities.supportedFans }
        if (fans.isEmpty()) return
        val nextIdx = (fans.indexOf(current.desired.fanSpeed) + 1) % fans.size
        selectFanSpeed(fans[nextIdx])
    }

    fun toggleSwing() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsVerticalSwing) {
            setUnsupportedError("Vertical Swing", current.desired.protocol.label)
            return
        }
        val nextSwing = !current.desired.swing
        updateAndDispatch("Swing ${if (nextSwing) "ON" else "OFF"}") {
            it.copy(powerOn = true, swing = nextSwing, trigger = AcCommandTrigger.SWING_V)
        }
    }

    fun toggleVerticalSwing() = toggleSwing()

    fun toggleHorizontalSwing() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsHorizontalSwing) {
            setUnsupportedError("Horizontal Swing", current.desired.protocol.label)
            return
        }
        val next = !current.desired.horizontalSwing
        updateAndDispatch("H-Swing ${if (next) "ON" else "OFF"}") {
            it.copy(powerOn = true, horizontalSwing = next, trigger = AcCommandTrigger.SWING_H)
        }
    }

    fun cycleAirflowDirection() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsAirflowDirection) {
            setUnsupportedError("Airflow Direction", current.desired.protocol.label)
            return
        }
        val dirs = AcAirflowDirection.entries
        val next = dirs[(dirs.indexOf(current.desired.airflowDirection) + 1) % dirs.size]
        updateAndDispatch("Direction ${next.labelEn}") {
            it.copy(powerOn = true, airflowDirection = next, trigger = AcCommandTrigger.AIRFLOW_DIR)
        }
    }

    fun setTimerMinutes(minutes: Int) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsTimer) {
            setUnsupportedError("Timer", current.desired.protocol.label)
            return
        }
        val cleanMinutes = minutes.coerceIn(0, 1_440)
        val label = if (cleanMinutes == 0) "Timer OFF" else "Timer ${cleanMinutes}m"
        updateAndDispatch(label) {
            it.copy(powerOn = true, timerMinutes = cleanMinutes, trigger = AcCommandTrigger.TIMER)
        }
    }

    fun toggleSleep() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsSleep) {
            setUnsupportedError("Sleep Mode", current.desired.protocol.label)
            return
        }
        val next = !current.desired.sleepMode
        updateAndDispatch("Sleep ${if (next) "ON" else "OFF"}") {
            it.copy(powerOn = true, sleepMode = next, trigger = AcCommandTrigger.SLEEP)
        }
    }

    fun toggleTurbo() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsTurbo) {
            setUnsupportedError("Turbo Mode", current.desired.protocol.label)
            return
        }
        val next = !current.desired.turboMode
        updateAndDispatch("Turbo ${if (next) "ON" else "OFF"}") {
            it.copy(
                powerOn = true,
                turboMode = next,
                ecoMode = if (next) false else it.ecoMode,
                trigger = AcCommandTrigger.TURBO,
            )
        }
    }

    fun toggleEco() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsEco) {
            setUnsupportedError("Eco Mode", current.desired.protocol.label)
            return
        }
        val next = !current.desired.ecoMode
        val activeLevel = current.desired.ecoLevelPct.takeIf { it in listOf(80, 60, 40) } ?: 80
        setEcoLevel(if (next) activeLevel else 0)
    }

    fun setEcoLevel(levelPct: Int) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsEco) {
            setUnsupportedError("Eco Mode", current.desired.protocol.label)
            return
        }
        val enable = levelPct > 0
        val cleanLevel = if (levelPct in listOf(80, 60, 40)) levelPct else current.desired.ecoLevelPct
        val label = if (enable) {
            if (current.desired.protocol == AcProtocol.LG_ESAVER_28BIT) "Eco ON" else "Eco ${cleanLevel}%"
        } else {
            "Eco OFF"
        }
        updateAndDispatch(label) {
            val lgEnergyMode = current.desired.protocol == AcProtocol.LG_28BIT ||
                current.desired.protocol == AcProtocol.LG2_DUAL_28BIT ||
                current.desired.protocol == AcProtocol.LG_ESAVER_28BIT
            it.copy(
                powerOn = true,
                mode = if (enable && lgEnergyMode) AcMode.COOL else it.mode,
                ecoMode = enable,
                ecoLevelPct = cleanLevel,
                turboMode = if (enable) false else it.turboMode,
                trigger = AcCommandTrigger.ECO,
            )
        }
    }

    fun toggleQuiet() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsQuiet) {
            setUnsupportedError("Quiet Mode", current.desired.protocol.label)
            return
        }
        val next = !current.desired.quietMode
        updateAndDispatch("Quiet ${if (next) "ON" else "OFF"}") {
            it.copy(powerOn = true, quietMode = next, trigger = AcCommandTrigger.QUIET)
        }
    }

    fun toggleDisplayLed() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (!current.desired.protocol.capabilities.supportsDisplayLed) {
            setUnsupportedError("Display LED", current.desired.protocol.label)
            return
        }
        val next = !current.desired.displayLedOn
        updateAndDispatch("Display LED ${if (next) "ON" else "OFF"}") {
            it.copy(powerOn = true, displayLedOn = next, trigger = AcCommandTrigger.DISPLAY_LED)
        }
    }

    fun toggleFavorite() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val nextFav = !current.device.isFavorite
        viewModelScope.launch {
            if (repository.setDeviceFavorite(current.device.id, nextFav)) {
                mutableUiState.update {
                    (it as? AcRemoteUiState.Ready)?.copy(device = it.device.copy(isFavorite = nextFav)) ?: it
                }
            }
        }
    }

    fun renameDevice(name: String, room: String) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val cleanName = name.trim()
        val cleanRoom = room.trim()
        if (cleanName.isEmpty() || cleanRoom.isEmpty()) return
        viewModelScope.launch {
            if (repository.updateDeviceMetadata(current.device.id, cleanName, cleanRoom)) {
                mutableUiState.update {
                    (it as? AcRemoteUiState.Ready)?.copy(
                        device = it.device.copy(name = cleanName, room = cleanRoom),
                    ) ?: it
                }
            }
        }
    }

    fun duplicateDevice() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        viewModelScope.launch {
            val res = repository.duplicateDevice(current.device.id, idGenerator(), "Copy")
            if (res is SaveDeviceResult.Saved) {
                mutableUiState.update {
                    (it as? AcRemoteUiState.Ready)?.copy(
                        errorBanner = null,
                        lastReceipt = RemoteSessionReceipt("Duplicated as copy #${res.id}", IrSendReceipt.SENT_UNVERIFIED),
                    ) ?: it
                }
            }
        }
    }

    fun deleteDevice() {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        viewModelScope.launch {
            if (repository.deleteDevice(current.device.id)) {
                mutableDeletedEvents.tryEmit(Unit)
            }
        }
    }

    fun switchProfileVariant(
        profileId: String,
        model: String,
        protocolLabel: String,
    ) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        val nextProtocol = AcProtocol.resolve(profileId, current.device.brand, model, protocolLabel)
        viewModelScope.launch {
            if (repository.updateDeviceProfile(current.device.id, profileId, model, protocolLabel)) {
                val updatedDevice = current.device.copy(
                    profileId = profileId,
                    model = model,
                    protocolLabel = protocolLabel,
                )
                val updatedDesired = current.desired.copy(
                    protocol = nextProtocol,
                    temperatureC = current.desired.temperatureC.coerceIn(nextProtocol.minTempC, nextProtocol.maxTempC),
                )
                repository.saveDesiredAcState(updatedDesired)
                mutableUiState.update {
                    (it as? AcRemoteUiState.Ready)?.copy(
                        device = updatedDevice,
                        desired = updatedDesired,
                        errorBanner = null,
                    ) ?: it
                }
            }
        }
    }

    private fun setUnsupportedError(feature: String, protocolLabel: String) {
        mutableUiState.update {
            (it as? AcRemoteUiState.Ready)?.copy(
                errorBanner = "$feature is not supported by $protocolLabel.",
            ) ?: it
        }
    }

    private fun updateAndDispatch(actionLabel: String, transform: (DesiredAcState) -> DesiredAcState) {
        val current = mutableUiState.value as? AcRemoteUiState.Ready ?: return
        if (current.isSending) return
        val candidate = transform(current.desired).copy(
            lastCommandedSummary = actionLabel,
            updatedAtEpochMs = clockMs(),
        )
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
                            detail = "${candidate.protocol.label} · ${encoded.frame.carrierHz} Hz · ${packetHex ?: "encoded"} · Desired ${candidate.temperatureC}°C ${candidate.mode.name}",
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
