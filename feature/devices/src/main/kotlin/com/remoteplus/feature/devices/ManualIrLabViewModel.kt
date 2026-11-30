package com.remoteplus.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExternalIrReceiverStatus
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.WaveformEnvelope
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.CarrierRangeFilter
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.SafImportResult
import com.remoteplus.core.remote.SafProfileCodec
import com.remoteplus.core.remote.TvProfileLoadResult
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IrLabTab {
    EASY,
    ADVANCED,
}

data class EasyCandidateItem(
    val id: String,
    val label: String,
    val category: DeviceCategory,
    val protocolLabel: String,
    val frame: IrFrame,
)

data class ManualIrLabUiState(
    val activeTab: IrLabTab = IrLabTab.EASY,
    val hardwareCapabilities: IrCapabilities? = null,
    val externalReceiver: ExternalIrReceiverStatus = ExternalIrReceiverStatus.UnsupportedNotAttached,
    val supportedPresetsHz: List<Int> = emptyList(),
    // Easy discovery
    val selectedEasyCategory: DeviceCategory = DeviceCategory.TV,
    val easyCandidates: List<EasyCandidateItem> = emptyList(),
    val easyCandidateIndex: Int = 0,
    val easyTestsSent: Int = 0,
    val cooldownRemainingMs: Long = 0L,
    val easyLastReceipt: IrSendReceipt? = null,
    val easyAwaitingFeedback: Boolean = false,
    val easyWorkedConfirmed: Boolean = false,
    // Advanced lab
    val carrierHzInput: Int = 38_000,
    val carrierSupportedByHardware: Boolean = false,
    val selectedProtocol: ManualProtocol = ManualProtocol.NEC,
    val addressHexInput: String = "00",
    val commandHexInput: String = "00",
    val rawTimingsInput: String = "9000 4500 560 560 560 1690 560",
    val encodedFrame: IrFrame? = null,
    val encodedWaveform: WaveformEnvelope? = null,
    val encodingError: String? = null,
    val advancedLastReceipt: IrSendReceipt? = null,
    val isSending: Boolean = false,
    // Save / Import-Export
    val saveName: String = "Custom Appliance",
    val saveRoom: String = "Living Room",
    val statusMessage: String? = null,
    val isStatusPositive: Boolean = true,
) {
    val currentEasyCandidate: EasyCandidateItem?
        get() = easyCandidates.getOrNull(easyCandidateIndex)

    val easySessionExhausted: Boolean
        get() = easyTestsSent >= RemoteTimeouts.IR_LAB_MAX_SESSION_TESTS

    val canSendEasyTest: Boolean
        get() = !isSending &&
            !easySessionExhausted &&
            cooldownRemainingMs <= 0L &&
            currentEasyCandidate != null &&
            hardwareCapabilities is IrCapabilities.Ready &&
            CarrierRangeFilter.isCarrierSupported(hardwareCapabilities, currentEasyCandidate!!.frame.carrierHz)

    val canSendAdvancedTest: Boolean
        get() = !isSending &&
            encodedFrame != null &&
            encodingError == null &&
            hardwareCapabilities is IrCapabilities.Ready &&
            carrierSupportedByHardware
}

class ManualIrLabViewModel(
    private val catalog: UniversalDeviceCatalog,
    private val dispatcher: IrDispatcher,
    private val repository: DeviceRepository,
    private val probeCapabilities: () -> IrCapabilities,
    private val probeExternalReceiver: () -> ExternalIrReceiverStatus = { ExternalIrReceiverStatus.UnsupportedNotAttached },
    private val encodeManual: (ManualProtocol, Int, Int, Int, IntArray) -> NativeEncodeResult = NativeBridge::encodeManualSignal,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val tickDelayMs: Long = 200L,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ManualIrLabUiState())
    val uiState = mutableUiState.asStateFlow()
    private var cooldownJob: Job? = null

    init {
        refreshHardware()
        loadEasyCandidatesForCategory(DeviceCategory.TV)
        recomputeEncodedPreview()
    }

    fun selectTab(tab: IrLabTab) {
        mutableUiState.update { it.copy(activeTab = tab, statusMessage = null) }
    }

    fun refreshHardware() {
        val caps = probeCapabilities()
        val ext = probeExternalReceiver()
        val presets = CarrierRangeFilter.supportedPresets(caps)
        mutableUiState.update { state ->
            state.copy(
                hardwareCapabilities = caps,
                externalReceiver = ext,
                supportedPresetsHz = presets,
                carrierSupportedByHardware = CarrierRangeFilter.isCarrierSupported(caps, state.carrierHzInput),
            )
        }
    }

    fun selectEasyCategory(category: DeviceCategory) {
        loadEasyCandidatesForCategory(category)
    }

    private fun loadEasyCandidatesForCategory(category: DeviceCategory) {
        val matchingEntries: List<TvCatalogEntry> = catalog.irEntriesForCategory(category)
        val built = ArrayList<EasyCandidateItem>()
        for (entry in matchingEntries) {
            when (val res = catalog.loadIrProfile(entry.id)) {
                is TvProfileLoadResult.Ready -> {
                    val powerSignal = res.profile.signals.firstOrNull {
                        it.name.contains("power", ignoreCase = true) ||
                            it.name.contains("on_off", ignoreCase = true) ||
                            it.name.contains("shutter", ignoreCase = true)
                    } ?: res.profile.signals.firstOrNull()
                    if (powerSignal != null) {
                        built.add(
                            EasyCandidateItem(
                                id = entry.id,
                                label = "${entry.brand} · ${entry.model} (${powerSignal.name})",
                                category = entry.category,
                                protocolLabel = entry.protocolLabel,
                                frame = powerSignal.frame,
                            ),
                        )
                    }
                }
                else -> Unit
            }
        }
        // For AC, also surface a single verified LG standard power-on test candidate encoded natively.
        if (category == DeviceCategory.AC && built.isEmpty()) {
            val encoded = encodeManual(ManualProtocol.NEC, 38_000, 0x04, 0x08, intArrayOf())
            if (encoded is NativeEncodeResult.Ready) {
                built.add(
                    EasyCandidateItem(
                        id = "ac-lg-standard-28",
                        label = "LG AC · Power Toggle / Test (NEC)",
                        category = DeviceCategory.AC,
                        protocolLabel = "LG AC / NEC",
                        frame = encoded.frame,
                    ),
                )
            }
        }
        mutableUiState.update {
            it.copy(
                selectedEasyCategory = category,
                easyCandidates = built,
                easyCandidateIndex = 0,
                easyLastReceipt = null,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                saveName = "My ${category.labelEn}",
            )
        }
    }

    fun sendEasyCandidateTest() {
        val state = mutableUiState.value
        val candidate = state.currentEasyCandidate ?: return
        if (!state.canSendEasyTest) return

        mutableUiState.update { it.copy(isSending = true, easyAwaitingFeedback = false, easyWorkedConfirmed = false) }
        viewModelScope.launch {
            val receipt = dispatcher.send("irlab-easy-${candidate.id}-${UUID.randomUUID()}", candidate.frame)
            repository.recordCommandReceipt(
                CommandReceipt(
                    deviceId = 0L,
                    deviceName = candidate.label,
                    actionLabel = "Easy Lab Test",
                    statusLabel = receipt.name,
                    detail = "${candidate.frame.carrierHz} Hz ${candidate.protocolLabel}",
                    timestampEpochMs = clockMs(),
                ),
            )
            mutableUiState.update {
                it.copy(
                    isSending = false,
                    easyTestsSent = it.easyTestsSent + 1,
                    easyLastReceipt = receipt,
                    easyAwaitingFeedback = receipt == IrSendReceipt.SENT_UNVERIFIED,
                    cooldownRemainingMs = RemoteTimeouts.IR_LAB_COOLDOWN_MS,
                )
            }
            startCooldownTimer()
        }
    }

    private fun startCooldownTimer() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            var remaining = RemoteTimeouts.IR_LAB_COOLDOWN_MS
            while (remaining > 0L) {
                delay(tickDelayMs)
                remaining = (remaining - tickDelayMs).coerceAtLeast(0L)
                mutableUiState.update { it.copy(cooldownRemainingMs = remaining) }
            }
        }
    }

    fun markEasyWorked() {
        if (!mutableUiState.value.easyAwaitingFeedback) return
        mutableUiState.update {
            it.copy(
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = true,
                statusMessage = "Confirmed! Enter a name and room below to save.",
                isStatusPositive = true,
            )
        }
    }

    fun markEasyNoResponse() {
        mutableUiState.update { state ->
            val nextIdx = if (state.easyCandidates.isEmpty()) 0 else (state.easyCandidateIndex + 1) % state.easyCandidates.size
            state.copy(
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyCandidateIndex = nextIdx,
                easyLastReceipt = null,
            )
        }
    }

    fun resetEasySession() {
        mutableUiState.update {
            it.copy(
                easyTestsSent = 0,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyLastReceipt = null,
            )
        }
    }

    fun onCarrierHzChange(hz: Int) {
        val caps = mutableUiState.value.hardwareCapabilities
        mutableUiState.update {
            it.copy(
                carrierHzInput = hz,
                carrierSupportedByHardware = CarrierRangeFilter.isCarrierSupported(caps, hz),
            )
        }
        recomputeEncodedPreview()
    }

    fun onSelectProtocol(protocol: ManualProtocol) {
        val caps = mutableUiState.value.hardwareCapabilities
        val nextCarrier = protocol.defaultCarrierHz
        mutableUiState.update {
            it.copy(
                selectedProtocol = protocol,
                carrierHzInput = nextCarrier,
                carrierSupportedByHardware = CarrierRangeFilter.isCarrierSupported(caps, nextCarrier),
            )
        }
        recomputeEncodedPreview()
    }

    fun onAddressHexChange(value: String) {
        mutableUiState.update { it.copy(addressHexInput = value) }
        recomputeEncodedPreview()
    }

    fun onCommandHexChange(value: String) {
        mutableUiState.update { it.copy(commandHexInput = value) }
        recomputeEncodedPreview()
    }

    fun onRawTimingsChange(value: String) {
        mutableUiState.update { it.copy(rawTimingsInput = value) }
        recomputeEncodedPreview()
    }

    private fun recomputeEncodedPreview() {
        val state = mutableUiState.value
        val result: Result<IrFrame> = when (state.selectedProtocol) {
            ManualProtocol.RAW -> parseAndEncodeRaw(state.carrierHzInput, state.rawTimingsInput)
            else -> parseAndEncodeParsed(state.selectedProtocol, state.carrierHzInput, state.addressHexInput, state.commandHexInput)
        }
        result.fold(
            onSuccess = { frame ->
                mutableUiState.update {
                    it.copy(
                        encodedFrame = frame,
                        encodedWaveform = WaveformEnvelope.fromTimings(frame.carrierHz, frame.copyTimingsUs().toList()),
                        encodingError = null,
                    )
                }
            },
            onFailure = { ex ->
                mutableUiState.update {
                    it.copy(
                        encodedFrame = null,
                        encodedWaveform = null,
                        encodingError = ex.message ?: "Invalid signal inputs",
                    )
                }
            },
        )
    }

    private fun parseAndEncodeParsed(
        protocol: ManualProtocol,
        carrierHz: Int,
        addrStr: String,
        cmdStr: String,
    ): Result<IrFrame> {
        val addr = addrStr.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
            ?: return Result.failure(IllegalArgumentException("Address must be hexadecimal (e.g. 07 or 7F00)."))
        val cmd = cmdStr.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
            ?: return Result.failure(IllegalArgumentException("Command must be hexadecimal (e.g. 02 or EA15)."))
        return when (val res = encodeManual(protocol, carrierHz, addr, cmd, intArrayOf())) {
            is NativeEncodeResult.Ready -> Result.success(res.frame)
            NativeEncodeResult.BridgeUnavailable ->
                Result.failure(IllegalStateException("Native Rust IR engine unavailable."))
            NativeEncodeResult.Rejected ->
                Result.failure(IllegalArgumentException("Address/command or carrier frequency rejected by ${protocol.label}."))
        }
    }

    private fun parseAndEncodeRaw(carrierHz: Int, rawText: String): Result<IrFrame> {
        val tokens = rawText.trim().split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter positive pulse durations in microseconds."))
        }
        val parsed = IntArray(tokens.size)
        for (i in tokens.indices) {
            val v = tokens[i].toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid integer timing '${tokens[i]}'."))
            if (v <= 0) {
                return Result.failure(IllegalArgumentException("All pulse durations must be > 0 µs."))
            }
            parsed[i] = v
        }
        return when (val res = encodeManual(ManualProtocol.RAW, carrierHz, 0, 0, parsed)) {
            is NativeEncodeResult.Ready -> Result.success(res.frame)
            NativeEncodeResult.BridgeUnavailable -> Result.failure(IllegalStateException("Native Rust IR engine unavailable."))
            NativeEncodeResult.Rejected -> Result.failure(IllegalArgumentException("Raw timings exceed limits (max 1024 pulses, < 2,000,000 µs)."))
        }
    }

    fun sendAdvancedTest() {
        val state = mutableUiState.value
        val frame = state.encodedFrame ?: return
        if (!state.canSendAdvancedTest) return
        mutableUiState.update { it.copy(isSending = true, advancedLastReceipt = null) }
        viewModelScope.launch {
            val receipt = dispatcher.send("irlab-adv-${UUID.randomUUID()}", frame)
            repository.recordCommandReceipt(
                CommandReceipt(
                    deviceId = 0L,
                    deviceName = "Manual IR Lab (${state.selectedProtocol.label})",
                    actionLabel = "Custom Transmit",
                    statusLabel = receipt.name,
                    detail = "${frame.carrierHz} Hz · ${frame.totalDurationUs} µs",
                    timestampEpochMs = clockMs(),
                ),
            )
            mutableUiState.update {
                it.copy(
                    isSending = false,
                    advancedLastReceipt = receipt,
                )
            }
        }
    }

    fun onSaveNameChange(name: String) {
        mutableUiState.update { it.copy(saveName = name, statusMessage = null) }
    }

    fun onSaveRoomChange(room: String) {
        mutableUiState.update { it.copy(saveRoom = room, statusMessage = null) }
    }

    fun saveCurrentSignalAsCustomRemote() {
        val state = mutableUiState.value
        val name = state.saveName.trim()
        val room = state.saveRoom.trim()
        if (name.isEmpty() || room.isEmpty()) {
            mutableUiState.update {
                it.copy(statusMessage = "Enter device name and room to save.", isStatusPositive = false)
            }
            return
        }

        val profileToSave = buildProfileFromCurrentState(state, name, room) ?: run {
            mutableUiState.update {
                it.copy(statusMessage = "No valid signal ready to save.", isStatusPositive = false)
            }
            return
        }

        viewModelScope.launch {
            repository.saveCustomProfile(profileToSave)
            repository.savePairedDevice(
                PairedDevice(
                    pairingId = "custom-${profileToSave.profileId}",
                    profileId = profileToSave.profileId,
                    brand = "Custom IR",
                    model = profileToSave.signals.first().protocol.label,
                    name = name,
                    room = room,
                    createdAtEpochMs = clockMs(),
                    category = profileToSave.category,
                    protocolLabel = profileToSave.signals.first().protocol.label,
                ),
            )
            mutableUiState.update {
                it.copy(
                    statusMessage = "Saved '$name' as custom remote in Room ($room).",
                    isStatusPositive = true,
                )
            }
        }
    }

    fun exportCurrentAsJson(): String? {
        val state = mutableUiState.value
        val profile = buildProfileFromCurrentState(
            state = state,
            name = state.saveName.trim().ifEmpty { "Manual Custom Remote" },
            room = state.saveRoom.trim().ifEmpty { "Lab" },
        ) ?: return null
        return SafProfileCodec.encodeProfile(profile)
    }

    fun importProfileJson(rawJson: String) {
        when (val res = SafProfileCodec.decodeProfile(rawJson)) {
            is SafImportResult.Rejected -> {
                mutableUiState.update {
                    it.copy(statusMessage = "Import rejected: ${res.reason}", isStatusPositive = false)
                }
            }
            is SafImportResult.Valid -> {
                val sig = res.value.signals.first()
                mutableUiState.update {
                    it.copy(
                        activeTab = IrLabTab.ADVANCED,
                        selectedProtocol = sig.protocol,
                        carrierHzInput = sig.carrierHz,
                        addressHexInput = sig.addressHex.ifBlank { "00" },
                        commandHexInput = sig.commandHex.ifBlank { "00" },
                        rawTimingsInput = sig.timingsUs.joinToString(" "),
                        saveName = res.value.name,
                        saveRoom = res.value.room,
                        statusMessage = "Loaded '${res.value.name}' from SAF JSON.",
                        isStatusPositive = true,
                    )
                }
                if (sig.protocol == ManualProtocol.RAW) {
                    mutableUiState.update {
                        it.copy(
                            encodedFrame = IrFrame(sig.carrierHz, sig.timingsUs.toIntArray()),
                            encodedWaveform = WaveformEnvelope.fromTimings(sig.carrierHz, sig.timingsUs),
                            encodingError = null,
                        )
                    }
                } else {
                    recomputeEncodedPreview()
                }
            }
        }
    }

    private fun buildProfileFromCurrentState(
        state: ManualIrLabUiState,
        name: String,
        room: String,
    ): CustomProfile? {
        val profileId = "custom-${UUID.randomUUID().toString().take(8)}"
        return if (state.activeTab == IrLabTab.EASY) {
            val cand = state.currentEasyCandidate ?: return null
            CustomProfile(
                profileId = profileId,
                name = name,
                room = room,
                category = cand.category,
                signals = listOf(
                    CustomRemoteSignal(
                        name = "Power",
                        protocol = ManualProtocol.RAW,
                        carrierHz = cand.frame.carrierHz,
                        addressHex = "",
                        commandHex = "",
                        timingsUs = cand.frame.copyTimingsUs().toList(),
                    ),
                ),
                createdAtEpochMs = clockMs(),
            )
        } else {
            val frame = state.encodedFrame ?: return null
            CustomProfile(
                profileId = profileId,
                name = name,
                room = room,
                category = DeviceCategory.CUSTOM,
                signals = listOf(
                    CustomRemoteSignal(
                        name = "Power",
                        protocol = state.selectedProtocol,
                        carrierHz = frame.carrierHz,
                        addressHex = state.addressHexInput.trim(),
                        commandHex = state.commandHexInput.trim(),
                        timingsUs = frame.copyTimingsUs().toList(),
                    ),
                ),
                createdAtEpochMs = clockMs(),
            )
        }
    }
}
