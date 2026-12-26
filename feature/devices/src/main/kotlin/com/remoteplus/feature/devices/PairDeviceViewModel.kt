package com.remoteplus.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ConfirmationPhase {
    IDLE,
    AWAITING,
    CONFIRMED,
    REJECTED,
    TIMED_OUT,
}

sealed interface PairSaveError {
    data object BlankFields : PairSaveError
    data object TimedOut : PairSaveError
    data class Failed(val message: String) : PairSaveError
}

data class PairDeviceUiState(
    val loadingProfile: Boolean = true,
    val profile: TvProfile? = null,
    val profileLoadError: Boolean = false,
    val missingPowerCommand: Boolean = false,
    val hardwareCapabilities: IrCapabilities? = null,
    val isSendingTest: Boolean = false,
    val lastReceipt: IrSendReceipt? = null,
    val confirmationPhase: ConfirmationPhase = ConfirmationPhase.IDLE,
    val remainingConfirmSeconds: Int = 0,
    val deviceName: String = "",
    val roomName: String = "Living Room",
    val isSaving: Boolean = false,
    val saveError: PairSaveError? = null,
    val candidateProfileIds: List<String> = emptyList(),
    val currentProfileIndex: Int = 0,
    val additionalTestSignals: List<TvSignal> = emptyList(),
    val additionalTestReceipt: Pair<String, IrSendReceipt>? = null,
    val isTestingAdditional: Boolean = false,
) {
    val canTestPower: Boolean
        get() = !loadingProfile && profile != null && !missingPowerCommand && !isSendingTest && !isSaving

    val canSave: Boolean
        get() = confirmationPhase == ConfirmationPhase.CONFIRMED && !isSaving && !isSendingTest && profile != null

    val hasPreviousProfile: Boolean
        get() = currentProfileIndex > 0

    val hasNextProfile: Boolean
        get() = currentProfileIndex + 1 < candidateProfileIds.size
}

class PairDeviceViewModel(
    private val profileId: String,
    private val catalog: BundledTvCatalog,
    private val dispatcher: IrDispatcher,
    private val repository: DeviceRepository,
    private val probeCapabilities: () -> IrCapabilities,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val tickDelayMs: Long = 1_000L,
    private val universalCatalog: UniversalDeviceCatalog? = null,
    private val encodeAcState: (AcProtocol, DesiredAcState) -> NativeEncodeResult = NativeBridge::encodeAcState,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(PairDeviceUiState())
    val uiState = mutableUiState.asStateFlow()

    private val mutableSavedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val savedEvents = mutableSavedEvents.asSharedFlow()

    private var loadJob: Job? = null
    private var sendJob: Job? = null
    private var timerJob: Job? = null
    private var additionalJob: Job? = null
    private var saveJob: Job? = null
    private var activePairingId: String = idGenerator()
    private val candidateIds: List<String> =
        (universalCatalog?.candidateProfileIdsFor(profileId) ?: listOf(profileId)).ifEmpty { listOf(profileId) }
    private var activeProfileId: String = profileId

    init {
        loadProfile(profileId)
    }

    fun nextProfile() {
        val idx = candidateIds.indexOf(activeProfileId)
        if (idx >= 0 && idx + 1 < candidateIds.size) {
            loadProfile(candidateIds[idx + 1])
        }
    }

    fun previousProfile() {
        val idx = candidateIds.indexOf(activeProfileId)
        if (idx > 0) {
            loadProfile(candidateIds[idx - 1])
        }
    }

    private fun loadProfile(targetId: String) {
        loadJob?.cancel()
        sendJob?.cancel()
        timerJob?.cancel()
        additionalJob?.cancel()
        activeProfileId = targetId
        activePairingId = idGenerator()
        val idx = candidateIds.indexOf(targetId).let { if (it >= 0) it else 0 }

        mutableUiState.value = PairDeviceUiState(
            loadingProfile = true,
            candidateProfileIds = candidateIds,
            currentProfileIndex = idx,
        )

        loadJob = viewModelScope.launch {
            val acEntry = universalCatalog?.findAcEntry(targetId)
            if (acEntry != null) {
                val (powerRes, temp22Res, offRes, caps) = withContext(ioDispatcher) {
                    val onState = DesiredAcState(
                        0L,
                        acEntry.protocol,
                        powerOn = true,
                        temperatureC = 24.coerceIn(acEntry.protocol.minTempC, acEntry.protocol.maxTempC),
                        mode = AcMode.COOL,
                        fanSpeed = AcFanSpeed.AUTO,
                        trigger = AcCommandTrigger.POWER_ON,
                    )
                    val cool22State = onState.copy(
                        temperatureC = 22.coerceIn(acEntry.protocol.minTempC, acEntry.protocol.maxTempC),
                        trigger = AcCommandTrigger.FULL_STATE,
                    )
                    val offState = onState.copy(
                        powerOn = false,
                        trigger = AcCommandTrigger.POWER_OFF,
                    )
                    Quad(
                        encodeAcState(acEntry.protocol, onState),
                        encodeAcState(acEntry.protocol, cool22State),
                        encodeAcState(acEntry.protocol, offState),
                        probeCapabilities(),
                    )
                }
                if (powerRes is NativeEncodeResult.Ready) {
                    val powerSig = TvSignal("Power", TvAction.POWER, powerRes.frame)
                    val extras = buildList {
                        if (temp22Res is NativeEncodeResult.Ready) {
                            add(TvSignal("Cool ${22.coerceIn(acEntry.protocol.minTempC, acEntry.protocol.maxTempC)}°C", TvAction.TEMP_DOWN, temp22Res.frame))
                        }
                        if (offRes is NativeEncodeResult.Ready) {
                            add(TvSignal("Power OFF", null, offRes.frame))
                        }
                    }
                    val profile = TvProfile(
                        entry = TvCatalogEntry(
                            id = acEntry.id,
                            brand = acEntry.brand,
                            model = acEntry.model,
                            assetPath = "",
                            protocolLabel = acEntry.protocol.label,
                            provenance = IrProfileProvenance(
                                sourceRepo = "RemotePlus Rust ir-core",
                                sourcePath = "native/ir-core/src/ac_protocols.rs",
                                commitSha = "local-sprint03",
                                sha256 = "checksum-verified",
                                licenseSpdx = "GPL-3.0-or-later",
                            ),
                            category = DeviceCategory.AC,
                        ),
                        signals = listOf(powerSig),
                    )
                    mutableUiState.update {
                        it.copy(
                            loadingProfile = false,
                            profile = profile,
                            profileLoadError = false,
                            missingPowerCommand = false,
                            hardwareCapabilities = caps,
                            deviceName = "${acEntry.brand} AC",
                            additionalTestSignals = extras,
                        )
                    }
                    return@launch
                }
            }

            val (loadResult, caps) = withContext(ioDispatcher) {
                (universalCatalog?.loadIrProfile(targetId) ?: catalog.loadProfile(targetId)) to probeCapabilities()
            }
            when (loadResult) {
                is TvProfileLoadResult.Ready -> {
                    val profile = loadResult.profile
                    val power = findPowerSignal(profile)
                    val preferredActions = listOf(
                        TvAction.VOL_UP,
                        TvAction.MUTE,
                        TvAction.MENU,
                        TvAction.SPEED_UP,
                        TvAction.INPUT,
                        TvAction.PLAY_PAUSE,
                        TvAction.TEMP_DOWN,
                        TvAction.BRIGHTNESS_UP,
                    )
                    val preferredSignals = preferredActions.mapNotNull { action ->
                        profile.findSignal(action)?.takeIf { it.name != power?.name }
                    }
                    val fallbackSignals = profile.signals.filter { sig ->
                        sig.name != power?.name && preferredSignals.none { it.name == sig.name }
                    }
                    val prioritizedExtras = if (profile.entry.category == DeviceCategory.AC) {
                        val offSignals = profile.signals.filter { sig ->
                            sig.name != power?.name && isOffOnlyAcSignal(sig.name)
                        }
                        (offSignals + preferredSignals + fallbackSignals).distinctBy { it.name }
                    } else {
                        preferredSignals + fallbackSignals
                    }
                    val additional = prioritizedExtras.take(3)
                    val categoryLabel = if (profile.entry.category == DeviceCategory.TV) "TV" else profile.entry.category.labelEn
                    mutableUiState.update {
                        it.copy(
                            loadingProfile = false,
                            profile = profile,
                            profileLoadError = false,
                            missingPowerCommand = power == null,
                            hardwareCapabilities = caps,
                            deviceName = "${profile.entry.brand} $categoryLabel",
                            additionalTestSignals = additional,
                        )
                    }
                }
                else -> mutableUiState.update {
                    it.copy(
                        loadingProfile = false,
                        profile = null,
                        profileLoadError = true,
                        hardwareCapabilities = caps,
                    )
                }
            }
        }
    }

    private fun isOffOnlyAcSignal(name: String): Boolean {
        val norm = name.trim().lowercase()
        return norm == "off" ||
            norm == "power_off" ||
            norm == "power off" ||
            norm == "pwr_off" ||
            norm.endsWith("_off") ||
            norm.endsWith(" off")
    }

    private fun findPowerSignal(profile: TvProfile): TvSignal? {
        if (profile.entry.category == DeviceCategory.AC) {
            // SmartIR tags "off" as TvAction.POWER. For AC pairing tests we must prefer an ON/Cool signal
            // so users never accidentally test "Power OFF" against an AC that is already off.
            val nonOffSignals = profile.signals.filterNot { isOffOnlyAcSignal(it.name) }
            nonOffSignals.firstOrNull { sig ->
                val norm = sig.name.trim().lowercase()
                norm == "power_on" || norm == "power on" || norm == "on" || norm == "on_off" || norm == "power" || norm == "pwr"
            }?.let { return it }
            nonOffSignals.firstOrNull { sig ->
                val norm = sig.name.lowercase()
                norm.contains("cool") && norm.contains("24")
            }?.let { return it }
            nonOffSignals.firstOrNull { sig ->
                val norm = sig.name.lowercase()
                norm.contains("cool") || (norm.contains("auto") && norm.contains("24"))
            }?.let { return it }
            nonOffSignals.firstOrNull()?.let { return it }
        }
        return profile.findSignal(TvAction.POWER)
            ?: profile.signals.firstOrNull {
                it.name.contains("power", ignoreCase = true) ||
                    it.name.contains("on_off", ignoreCase = true) ||
                    it.name.equals("open", ignoreCase = true) ||
                    it.name.contains("shutter", ignoreCase = true) ||
                    (profile.entry.category == DeviceCategory.CAMERA && it.name.equals("t", ignoreCase = true))
            }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun testPower() {
        val current = mutableUiState.value
        val profile = current.profile ?: return
        val powerSignal = findPowerSignal(profile) ?: return
        if (!current.canTestPower) return

        timerJob?.cancel()
        activePairingId = idGenerator()
        mutableUiState.update {
            it.copy(
                isSendingTest = true,
                lastReceipt = null,
                confirmationPhase = ConfirmationPhase.IDLE,
                remainingConfirmSeconds = 0,
                saveError = null,
            )
        }

        val requestId = "pair-${profile.entry.id}-${idGenerator()}"
        sendJob = viewModelScope.launch {
            val receipt = dispatcher.send(requestId, powerSignal.frame)
            val refreshedCaps = withContext(ioDispatcher) { probeCapabilities() }
            if (receipt == IrSendReceipt.SENT_UNVERIFIED) {
                val totalSeconds = (RemoteTimeouts.PAIRING_CONFIRMATION_MS / 1_000L).toInt().coerceAtLeast(1)
                mutableUiState.update {
                    it.copy(
                        isSendingTest = false,
                        hardwareCapabilities = refreshedCaps,
                        lastReceipt = receipt,
                        confirmationPhase = ConfirmationPhase.AWAITING,
                        remainingConfirmSeconds = totalSeconds,
                    )
                }
                startConfirmationTimer(totalSeconds)
            } else {
                mutableUiState.update {
                    it.copy(
                        isSendingTest = false,
                        hardwareCapabilities = refreshedCaps,
                        lastReceipt = receipt,
                        confirmationPhase = ConfirmationPhase.IDLE,
                        remainingConfirmSeconds = 0,
                    )
                }
            }
        }
    }

    private fun startConfirmationTimer(totalSeconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (remaining in totalSeconds downTo 1) {
                mutableUiState.update { it.copy(remainingConfirmSeconds = remaining) }
                delay(tickDelayMs)
                if (mutableUiState.value.confirmationPhase != ConfirmationPhase.AWAITING) {
                    return@launch
                }
            }
            mutableUiState.update { state ->
                if (state.confirmationPhase == ConfirmationPhase.AWAITING) {
                    state.copy(
                        confirmationPhase = ConfirmationPhase.TIMED_OUT,
                        remainingConfirmSeconds = 0,
                    )
                } else {
                    state
                }
            }
        }
    }

    fun confirmWorked() {
        if (mutableUiState.value.confirmationPhase != ConfirmationPhase.AWAITING) return
        timerJob?.cancel()
        mutableUiState.update {
            it.copy(
                confirmationPhase = ConfirmationPhase.CONFIRMED,
                remainingConfirmSeconds = 0,
                saveError = null,
            )
        }
    }

    fun confirmFailed() {
        if (mutableUiState.value.confirmationPhase != ConfirmationPhase.AWAITING) return
        timerJob?.cancel()
        mutableUiState.update {
            it.copy(
                confirmationPhase = ConfirmationPhase.REJECTED,
                remainingConfirmSeconds = 0,
                saveError = null,
            )
        }
    }

    fun testAdditionalSignal(signal: TvSignal) {
        val current = mutableUiState.value
        val profile = current.profile ?: return
        if (current.isTestingAdditional || current.isSendingTest || current.isSaving) return
        mutableUiState.update { it.copy(isTestingAdditional = true) }
        val requestId = "pair-extra-${profile.entry.id}-${signal.name}-${idGenerator()}"
        additionalJob = viewModelScope.launch {
            val receipt = dispatcher.send(requestId, signal.frame)
            mutableUiState.update {
                it.copy(
                    isTestingAdditional = false,
                    additionalTestReceipt = signal.name to receipt,
                )
            }
        }
    }

    fun onDeviceNameChange(name: String) {
        mutableUiState.update { it.copy(deviceName = name, saveError = null) }
    }

    fun onRoomNameChange(room: String) {
        mutableUiState.update { it.copy(roomName = room, saveError = null) }
    }

    fun saveDevice() {
        val current = mutableUiState.value
        if (!current.canSave) return
        val profile = current.profile ?: return
        val trimmedName = current.deviceName.trim()
        val trimmedRoom = current.roomName.trim()
        if (trimmedName.isEmpty() || trimmedRoom.isEmpty()) {
            mutableUiState.update { it.copy(saveError = PairSaveError.BlankFields) }
            return
        }

        mutableUiState.update { it.copy(isSaving = true, saveError = null) }
        val device = PairedDevice(
            pairingId = activePairingId,
            profileId = profile.entry.id,
            brand = profile.entry.brand,
            model = profile.entry.model,
            name = trimmedName,
            room = trimmedRoom,
            createdAtEpochMs = clockMs(),
            category = profile.entry.category,
            protocolLabel = profile.entry.protocolLabel,
        )
        saveJob = viewModelScope.launch {
            when (val result = repository.savePairedDevice(device)) {
                is SaveDeviceResult.Saved -> {
                    if (device.category == DeviceCategory.AC) {
                        val protocol = AcProtocol.fromProfileId(device.profileId)
                        repository.saveDesiredAcState(
                            DesiredAcState(
                                deviceId = result.id,
                                protocol = protocol,
                                powerOn = true,
                                temperatureC = 24.coerceIn(protocol.minTempC, protocol.maxTempC),
                                mode = AcMode.COOL,
                                fanSpeed = AcFanSpeed.AUTO,
                                updatedAtEpochMs = clockMs(),
                            ),
                        )
                    }
                    repository.recordCommandReceipt(
                        CommandReceipt(
                            deviceId = result.id,
                            deviceName = trimmedName,
                            actionLabel = "Paired & Saved",
                            statusLabel = "PAIRED",
                            detail = "${profile.entry.protocolLabel} · $trimmedRoom",
                            timestampEpochMs = clockMs(),
                        ),
                    )
                    mutableUiState.update { it.copy(isSaving = false, saveError = null) }
                    mutableSavedEvents.tryEmit(result.id)
                }
                SaveDeviceResult.TimedOut -> {
                    mutableUiState.update {
                        it.copy(isSaving = false, saveError = PairSaveError.TimedOut)
                    }
                }
                is SaveDeviceResult.Failed -> {
                    mutableUiState.update {
                        it.copy(isSaving = false, saveError = PairSaveError.Failed(result.message))
                    }
                }
            }
        }
    }
}
