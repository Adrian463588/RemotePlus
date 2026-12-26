package com.remoteplus.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExternalIrReceiverStatus
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCatalogSearchMatch
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.IrSequenceStep
import com.remoteplus.core.model.IrTestHistoryEntry
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvSignal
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IrLabTab {
    EASY,
    ADVANCED,
    SEQUENCE,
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
    // Easy discovery (4-step)
    val selectedEasyCategory: DeviceCategory = DeviceCategory.TV,
    val easyCandidates: List<EasyCandidateItem> = emptyList(),
    val easyCandidateIndex: Int = 0,
    val easyStep: Int = 1,
    val easyCandidateWaveform: WaveformEnvelope? = null,
    val easySecondarySignals: List<TvSignal> = emptyList(),
    val easySecondaryIndex: Int = 0,
    val easySecondaryReceipt: IrSendReceipt? = null,
    val easyPaused: Boolean = false,
    val easyTestsSent: Int = 0,
    val cooldownRemainingMs: Long = 0L,
    val easyLastReceipt: IrSendReceipt? = null,
    val easyAwaitingFeedback: Boolean = false,
    val easyWorkedConfirmed: Boolean = false,
    val easyHistory: List<IrTestHistoryEntry> = emptyList(),
    // Global IR code search
    val globalSearchQuery: String = "",
    val globalSearchResults: List<IrCatalogSearchMatch> = emptyList(),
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
    // Sequence Builder
    val sequenceSteps: List<IrSequenceStep> = emptyList(),
    val isRunningSequence: Boolean = false,
    val activeSequenceIndex: Int? = null,
    val sequenceNextCursor: Int = 0,
    val sequenceStatus: String? = null,
    val sequenceHistory: List<String> = emptyList(),
    // Save / Import-Export
    val saveName: String = "Custom Appliance",
    val saveRoom: String = "Living Room",
    val statusMessage: String? = null,
    val isStatusPositive: Boolean = true,
) {
    val currentEasyCandidate: EasyCandidateItem?
        get() = easyCandidates.getOrNull(easyCandidateIndex)

    val currentEasySecondarySignal: TvSignal?
        get() = easySecondarySignals.getOrNull(easySecondaryIndex)

    val easySessionExhausted: Boolean
        get() = easyTestsSent >= RemoteTimeouts.IR_LAB_MAX_SESSION_TESTS

    val canSendEasyTest: Boolean
        get() = !isSending &&
            !easyPaused &&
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
    private val encodeAcState: (AcProtocol, DesiredAcState) -> NativeEncodeResult = NativeBridge::encodeAcState,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val tickDelayMs: Long = 200L,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(ManualIrLabUiState())
    val uiState = mutableUiState.asStateFlow()
    private var cooldownJob: Job? = null
    private var sequenceJob: Job? = null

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
                    val signals = if (category == DeviceCategory.AC) {
                        res.profile.signals.filterNot { sig ->
                            val n = sig.name.trim().lowercase()
                            n == "off" || n == "power_off" || n == "power off" || n.endsWith("_off")
                        }.ifEmpty { res.profile.signals }
                    } else {
                        res.profile.signals
                    }
                    val powerSignal = signals.firstOrNull {
                        val n = it.name.lowercase()
                        n.contains("power") || n.contains("on_off") || n.contains("shutter") ||
                            (category == DeviceCategory.AC && (n == "on" || (n.contains("cool") && n.contains("24"))))
                    } ?: signals.firstOrNull()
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
        // For AC, prepend all 4 verified native Samsung AC engines (21B extended + Coolix x2 + Kelvinator + Midea OEM),
        // and fall back to LG NEC test only when no candidates exist.
        if (category == DeviceCategory.AC) {
            val samsungNativeCandidates = listOf(
                Triple("ac-samsung-ar09", AcProtocol.SAMSUNG_AC, "Samsung AC · Power ON (21B Extended)"),
                Triple("ac-samsung-coolix-oem", AcProtocol.COOLIX_24BIT, "Samsung AC · HQ / RG10A OEM Power ON (Coolix x2)"),
                Triple("ac-samsung-kelvinator-oem", AcProtocol.KELVINATOR_64, "Samsung AC · TSHGAWK OEM Power ON (Kelvinator Dual)"),
                Triple("ac-samsung-midea-oem", AcProtocol.MIDEA_48, "Samsung AC · Midea OEM Power ON (48-bit Dual)"),
            ).mapNotNull { (id, proto, label) ->
                val enc = encodeAcState(
                    proto,
                    DesiredAcState(
                        deviceId = 0L,
                        protocol = proto,
                        powerOn = true,
                        temperatureC = 24.coerceIn(proto.minTempC, proto.maxTempC),
                        mode = AcMode.COOL,
                        fanSpeed = AcFanSpeed.AUTO,
                        trigger = AcCommandTrigger.POWER_ON,
                    ),
                )
                (enc as? NativeEncodeResult.Ready)?.let {
                    EasyCandidateItem(
                        id = id,
                        label = label,
                        category = DeviceCategory.AC,
                        protocolLabel = proto.label,
                        frame = it.frame,
                    )
                }
            }
            if (samsungNativeCandidates.isNotEmpty()) {
                built.addAll(0, samsungNativeCandidates)
            }
            if (built.isEmpty()) {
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
        }
        mutableUiState.update {
            val firstFrame = built.firstOrNull()?.frame
            it.copy(
                selectedEasyCategory = category,
                easyCandidates = built,
                easyCandidateIndex = 0,
                easyStep = if (built.isEmpty()) 1 else 2,
                easyCandidateWaveform = firstFrame?.let { f -> WaveformEnvelope.fromTimings(f.carrierHz, f.copyTimingsUs().toList()) },
                easySecondarySignals = emptyList(),
                easySecondaryIndex = 0,
                easySecondaryReceipt = null,
                easyPaused = false,
                easyLastReceipt = null,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                saveName = "My ${category.labelEn}",
            )
        }
    }

    fun selectEasyStep(step: Int) {
        mutableUiState.update { state ->
            val targetStep = step.coerceIn(1, 4)
            state.copy(easyStep = targetStep)
        }
    }

    fun sendEasyCandidateTest() {
        val state = mutableUiState.value
        val candidate = state.currentEasyCandidate ?: return
        if (!state.canSendEasyTest) return

        mutableUiState.update {
            it.copy(
                isSending = true,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyStep = 2,
            )
        }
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
            val entry = IrTestHistoryEntry(
                label = candidate.label,
                carrierHz = candidate.frame.carrierHz,
                protocolLabel = candidate.protocolLabel,
                receiptLabel = receipt.name,
                timestampEpochMs = clockMs(),
            )
            mutableUiState.update {
                it.copy(
                    isSending = false,
                    easyTestsSent = it.easyTestsSent + 1,
                    easyLastReceipt = receipt,
                    easyAwaitingFeedback = receipt == IrSendReceipt.SENT_UNVERIFIED,
                    cooldownRemainingMs = RemoteTimeouts.IR_LAB_COOLDOWN_MS,
                    easyHistory = (listOf(entry) + it.easyHistory).take(20),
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
        val state = mutableUiState.value
        if (!state.easyAwaitingFeedback) return
        val cand = state.currentEasyCandidate
        val secondary = if (cand != null) {
            when (val res = catalog.loadIrProfile(cand.id)) {
                is TvProfileLoadResult.Ready -> res.profile.signals.filterNot {
                    it.name.contains("power", ignoreCase = true)
                }.take(5)
                else -> emptyList()
            }
        } else {
            emptyList()
        }
        mutableUiState.update {
            if (secondary.isNotEmpty()) {
                val firstSec = secondary.first()
                it.copy(
                    easyAwaitingFeedback = false,
                    easySecondarySignals = secondary,
                    easySecondaryIndex = 0,
                    easySecondaryReceipt = null,
                    easyStep = 3,
                    easyCandidateWaveform = WaveformEnvelope.fromTimings(firstSec.frame.carrierHz, firstSec.frame.copyTimingsUs().toList()),
                    statusMessage = "Primary command matched. Optionally verify secondary keys or confirm to save.",
                    isStatusPositive = true,
                )
            } else {
                it.copy(
                    easyAwaitingFeedback = false,
                    easyWorkedConfirmed = true,
                    easyStep = 4,
                    statusMessage = "Confirmed! Enter a name and room below to save.",
                    isStatusPositive = true,
                )
            }
        }
    }

    fun sendEasySecondaryTest() {
        val state = mutableUiState.value
        val sig = state.currentEasySecondarySignal ?: return
        if (state.isSending || state.easyPaused) return
        mutableUiState.update { it.copy(isSending = true) }
        viewModelScope.launch {
            val receipt = dispatcher.send("irlab-sec-${sig.name}-${UUID.randomUUID()}", sig.frame)
            val entry = IrTestHistoryEntry(
                label = "Verify · ${sig.name}",
                carrierHz = sig.frame.carrierHz,
                protocolLabel = state.currentEasyCandidate?.protocolLabel ?: "IR",
                receiptLabel = receipt.name,
                timestampEpochMs = clockMs(),
            )
            mutableUiState.update {
                it.copy(
                    isSending = false,
                    easySecondaryReceipt = receipt,
                    easyHistory = (listOf(entry) + it.easyHistory).take(20),
                )
            }
        }
    }

    fun nextEasySecondarySignal() {
        mutableUiState.update { state ->
            if (state.easySecondarySignals.isEmpty()) return@update state
            val nextIdx = (state.easySecondaryIndex + 1) % state.easySecondarySignals.size
            val nextSig = state.easySecondarySignals[nextIdx]
            state.copy(
                easySecondaryIndex = nextIdx,
                easySecondaryReceipt = null,
                easyCandidateWaveform = WaveformEnvelope.fromTimings(nextSig.frame.carrierHz, nextSig.frame.copyTimingsUs().toList()),
            )
        }
    }

    fun confirmEasySecondaryWorked() {
        mutableUiState.update {
            it.copy(
                easyWorkedConfirmed = true,
                easyStep = 4,
                statusMessage = "Confirmed! Enter a name and room below to save.",
                isStatusPositive = true,
            )
        }
    }

    fun markEasyNoResponse() {
        skipEasyCandidate()
    }

    fun skipEasyCandidate() {
        mutableUiState.update { state ->
            val nextIdx = if (state.easyCandidates.isEmpty()) 0 else (state.easyCandidateIndex + 1) % state.easyCandidates.size
            val nextCand = state.easyCandidates.getOrNull(nextIdx)
            state.copy(
                easyStep = 2,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyCandidateIndex = nextIdx,
                easyLastReceipt = null,
                easyCandidateWaveform = nextCand?.let { c -> WaveformEnvelope.fromTimings(c.frame.carrierHz, c.frame.copyTimingsUs().toList()) },
            )
        }
    }

    fun previousEasyCandidate() {
        mutableUiState.update { state ->
            val size = state.easyCandidates.size
            val prevIdx = if (size == 0) 0 else (state.easyCandidateIndex - 1 + size) % size
            val prevCand = state.easyCandidates.getOrNull(prevIdx)
            state.copy(
                easyStep = 2,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyCandidateIndex = prevIdx,
                easyLastReceipt = null,
                easyCandidateWaveform = prevCand?.let { c -> WaveformEnvelope.fromTimings(c.frame.carrierHz, c.frame.copyTimingsUs().toList()) },
            )
        }
    }

    fun retryEasyTest() {
        cooldownJob?.cancel()
        mutableUiState.update { it.copy(cooldownRemainingMs = 0L, easyPaused = false) }
        sendEasyCandidateTest()
    }

    fun togglePauseEasySession() {
        val pausedNow = !mutableUiState.value.easyPaused
        if (pausedNow) cooldownJob?.cancel()
        mutableUiState.update {
            it.copy(
                easyPaused = pausedNow,
                statusMessage = if (pausedNow) "Discovery session paused." else "Discovery session resumed.",
                isStatusPositive = true,
            )
        }
    }

    fun stopEasySession() {
        cooldownJob?.cancel()
        mutableUiState.update { state ->
            val cand = state.currentEasyCandidate
            state.copy(
                easyStep = 1,
                easyPaused = false,
                cooldownRemainingMs = 0L,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyLastReceipt = null,
                easyCandidateWaveform = cand?.let { c -> WaveformEnvelope.fromTimings(c.frame.carrierHz, c.frame.copyTimingsUs().toList()) },
                statusMessage = "Discovery session stopped.",
                isStatusPositive = true,
            )
        }
    }

    fun resetEasySession() {
        cooldownJob?.cancel()
        mutableUiState.update { state ->
            val cand = state.currentEasyCandidate
            state.copy(
                easyStep = if (state.easyCandidates.isEmpty()) 1 else 2,
                easyTestsSent = 0,
                easyPaused = false,
                cooldownRemainingMs = 0L,
                easyAwaitingFeedback = false,
                easyWorkedConfirmed = false,
                easyLastReceipt = null,
                easySecondarySignals = emptyList(),
                easySecondaryIndex = 0,
                easyCandidateWaveform = cand?.let { c -> WaveformEnvelope.fromTimings(c.frame.carrierHz, c.frame.copyTimingsUs().toList()) },
            )
        }
    }

    fun onGlobalSearchChange(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            mutableUiState.update { it.copy(globalSearchQuery = query, globalSearchResults = emptyList()) }
            return
        }
        val irHits = catalog.searchIrEntries(trimmed).map {
            IrCatalogSearchMatch(it.id, it.category, it.brand, it.model, it.protocolLabel, isNativeAc = false)
        }
        val acHits = catalog.searchAcEntries(trimmed).map {
            IrCatalogSearchMatch(it.id, DeviceCategory.AC, it.brand, it.model, it.protocol.label, isNativeAc = true)
        }
        mutableUiState.update {
            it.copy(
                globalSearchQuery = query,
                globalSearchResults = (acHits + irHits).take(12),
            )
        }
    }

    fun loadGlobalSearchMatch(match: IrCatalogSearchMatch, appendToSequence: Boolean = false) {
        val loadedFrame: Pair<String, IrFrame>? = if (match.isNativeAc) {
            val encoded = encodeManual(ManualProtocol.NEC, 38_000, 0x04, 0x08, intArrayOf())
            (encoded as? NativeEncodeResult.Ready)?.let { "AC Power Test" to it.frame }
        } else {
            when (val res = catalog.loadIrProfile(match.profileId)) {
                is TvProfileLoadResult.Ready -> {
                    val sig = res.profile.signals.firstOrNull { it.name.contains("power", true) } ?: res.profile.signals.firstOrNull()
                    sig?.let { "${match.brand} ${it.name}" to it.frame }
                }
                else -> null
            }
        }
        if (loadedFrame == null) {
            mutableUiState.update {
                it.copy(statusMessage = "Unable to decode profile '${match.brand} ${match.model}'.", isStatusPositive = false)
            }
            return
        }
        val (sigLabel, frame) = loadedFrame
        if (appendToSequence) {
            addSignalToSequence("$sigLabel (${match.model})", match.protocolLabel, frame)
            mutableUiState.update {
                it.copy(activeTab = IrLabTab.SEQUENCE, statusMessage = "Added '$sigLabel' to sequence.", isStatusPositive = true)
            }
            return
        }
        val caps = mutableUiState.value.hardwareCapabilities
        mutableUiState.update {
            it.copy(
                activeTab = IrLabTab.ADVANCED,
                selectedProtocol = ManualProtocol.RAW,
                carrierHzInput = frame.carrierHz,
                carrierSupportedByHardware = CarrierRangeFilter.isCarrierSupported(caps, frame.carrierHz),
                rawTimingsInput = frame.copyTimingsUs().joinToString(" "),
                encodedFrame = frame,
                encodedWaveform = WaveformEnvelope.fromTimings(frame.carrierHz, frame.copyTimingsUs().toList()),
                encodingError = null,
                saveName = "${match.brand} ${match.model}",
                statusMessage = "Loaded '${match.brand} · ${match.model}' (${frame.carrierHz / 1000} kHz) into Advanced Lab.",
                isStatusPositive = true,
            )
        }
    }

    fun addCurrentSignalToSequence(labelOverride: String? = null) {
        val state = mutableUiState.value
        val (label, protoLabel, frame) = when {
            state.activeTab == IrLabTab.EASY && state.currentEasyCandidate != null -> {
                val c = state.currentEasyCandidate!!
                Triple(labelOverride ?: c.label, c.protocolLabel, c.frame)
            }
            state.encodedFrame != null -> {
                val f = state.encodedFrame
                Triple(labelOverride ?: "${state.selectedProtocol.label} (${state.commandHexInput})", state.selectedProtocol.label, f)
            }
            state.currentEasyCandidate != null -> {
                val c = state.currentEasyCandidate!!
                Triple(labelOverride ?: c.label, c.protocolLabel, c.frame)
            }
            else -> {
                mutableUiState.update {
                    it.copy(sequenceStatus = "Prepare a valid Easy or Advanced IR signal first.")
                }
                return
            }
        }
        addSignalToSequence(label, protoLabel, frame)
    }

    fun addSignalToSequence(label: String, protocolLabel: String, frame: IrFrame) {
        val step = IrSequenceStep.EmitSignal(
            id = "seq-${UUID.randomUUID().toString().take(8)}",
            label = label.ifBlank { "IR Signal" },
            protocolLabel = protocolLabel,
            carrierHz = frame.carrierHz,
            timingsUs = frame.copyTimingsUs().toList(),
        )
        mutableUiState.update {
            it.copy(
                sequenceSteps = it.sequenceSteps + step,
                sequenceStatus = "Added IR step '${step.label}'.",
            )
        }
    }

    fun addDelayToSequence(delayMs: Int = 500) {
        val safeDelay = delayMs.coerceIn(50, 10_000)
        val step = IrSequenceStep.DelayMs(
            id = "wait-${UUID.randomUUID().toString().take(8)}",
            label = "Wait $safeDelay ms",
            delayMs = safeDelay,
        )
        mutableUiState.update {
            it.copy(
                sequenceSteps = it.sequenceSteps + step,
                sequenceStatus = "Added ${safeDelay} ms delay step.",
            )
        }
    }

    fun updateSequenceDelay(stepId: String, delayMs: Int) {
        val safeDelay = delayMs.coerceIn(50, 10_000)
        mutableUiState.update { state ->
            state.copy(
                sequenceSteps = state.sequenceSteps.map { step ->
                    if (step.id == stepId && step is IrSequenceStep.DelayMs) {
                        step.copy(label = "Wait $safeDelay ms", delayMs = safeDelay)
                    } else {
                        step
                    }
                },
            )
        }
    }

    fun moveSequenceStep(index: Int, delta: Int) {
        mutableUiState.update { state ->
            val target = index + delta
            if (index !in state.sequenceSteps.indices || target !in state.sequenceSteps.indices) return@update state
            val list = state.sequenceSteps.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(sequenceSteps = list, sequenceNextCursor = 0)
        }
    }

    fun removeSequenceStep(stepId: String) {
        mutableUiState.update { state ->
            val nextList = state.sequenceSteps.filterNot { it.id == stepId }
            state.copy(
                sequenceSteps = nextList,
                sequenceNextCursor = state.sequenceNextCursor.coerceAtMost(nextList.size.coerceAtLeast(1) - 1).coerceAtLeast(0),
            )
        }
    }

    fun clearSequence() {
        stopSequence()
        mutableUiState.update {
            it.copy(sequenceSteps = emptyList(), sequenceNextCursor = 0, sequenceStatus = "Sequence cleared.")
        }
    }

    fun runSequenceFull() {
        val state = mutableUiState.value
        if (state.isRunningSequence || state.sequenceSteps.isEmpty()) return
        if (state.hardwareCapabilities !is IrCapabilities.Ready) {
            mutableUiState.update { it.copy(sequenceStatus = "No built-in IR emitter ready.") }
            return
        }
        sequenceJob?.cancel()
        sequenceJob = viewModelScope.launch {
            mutableUiState.update {
                it.copy(isRunningSequence = true, activeSequenceIndex = 0, sequenceStatus = "Running ${state.sequenceSteps.size} steps…")
            }
            try {
                for ((idx, step) in state.sequenceSteps.withIndex()) {
                    mutableUiState.update { it.copy(activeSequenceIndex = idx) }
                    when (step) {
                        is IrSequenceStep.DelayMs -> delay(step.delayMs.toLong())
                        is IrSequenceStep.EmitSignal -> {
                            val frame = IrFrame(step.carrierHz, step.timingsUs.toIntArray())
                            val receipt = dispatcher.send("irlab-seq-${idx}-${UUID.randomUUID()}", frame)
                            repository.recordCommandReceipt(
                                CommandReceipt(
                                    deviceId = 0L,
                                    deviceName = "IR Sequence",
                                    actionLabel = step.label,
                                    statusLabel = receipt.name,
                                    detail = "${step.carrierHz} Hz · ${step.protocolLabel}",
                                    timestampEpochMs = clockMs(),
                                ),
                            )
                        }
                    }
                }
                mutableUiState.update {
                    it.copy(
                        isRunningSequence = false,
                        activeSequenceIndex = null,
                        sequenceNextCursor = 0,
                        sequenceStatus = "Completed ${state.sequenceSteps.size} step(s).",
                        sequenceHistory = (listOf("Completed ${state.sequenceSteps.size} steps") + it.sequenceHistory).take(15),
                    )
                }
            } catch (cancel: CancellationException) {
                mutableUiState.update {
                    it.copy(isRunningSequence = false, activeSequenceIndex = null, sequenceStatus = "Sequence stopped.")
                }
                throw cancel
            }
        }
    }

    fun runNextSequenceStep() {
        val state = mutableUiState.value
        if (state.isRunningSequence || state.sequenceSteps.isEmpty()) return
        val cursor = state.sequenceNextCursor.coerceIn(0, state.sequenceSteps.lastIndex)
        val step = state.sequenceSteps[cursor]
        sequenceJob?.cancel()
        sequenceJob = viewModelScope.launch {
            mutableUiState.update { it.copy(isRunningSequence = true, activeSequenceIndex = cursor) }
            val outcomeNote = when (step) {
                is IrSequenceStep.DelayMs -> {
                    delay(step.delayMs.toLong())
                    "Step ${cursor + 1}: Waited ${step.delayMs} ms"
                }
                is IrSequenceStep.EmitSignal -> {
                    val receipt = dispatcher.send(
                        "irlab-step-${cursor}-${UUID.randomUUID()}",
                        IrFrame(step.carrierHz, step.timingsUs.toIntArray()),
                    )
                    "Step ${cursor + 1}: ${step.label} -> ${receipt.name}"
                }
            }
            val nextIdx = (cursor + 1) % state.sequenceSteps.size
            mutableUiState.update {
                it.copy(
                    isRunningSequence = false,
                    activeSequenceIndex = null,
                    sequenceNextCursor = nextIdx,
                    sequenceStatus = outcomeNote,
                    sequenceHistory = (listOf(outcomeNote) + it.sequenceHistory).take(15),
                )
            }
        }
    }

    fun stopSequence() {
        sequenceJob?.cancel()
        sequenceJob = null
        mutableUiState.update {
            it.copy(isRunningSequence = false, activeSequenceIndex = null, sequenceStatus = "Sequence stopped.")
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
            val primarySig = CustomRemoteSignal(
                name = "Power",
                protocol = ManualProtocol.RAW,
                carrierHz = cand.frame.carrierHz,
                addressHex = "",
                commandHex = "",
                timingsUs = cand.frame.copyTimingsUs().toList(),
            )
            val secondarySigs = state.easySecondarySignals.map { sec ->
                CustomRemoteSignal(
                    name = sec.name,
                    protocol = ManualProtocol.RAW,
                    carrierHz = sec.frame.carrierHz,
                    addressHex = "",
                    commandHex = "",
                    timingsUs = sec.frame.copyTimingsUs().toList(),
                )
            }
            CustomProfile(
                profileId = profileId,
                name = name,
                room = room,
                category = cand.category,
                signals = (listOf(primarySig) + secondarySigs).distinctBy { it.name.lowercase() },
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
