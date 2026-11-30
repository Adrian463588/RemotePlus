package com.remoteplus.feature.assistant

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.ai.AiStreamEvent
import com.remoteplus.core.ai.AiTurnOutcome
import com.remoteplus.core.ai.AutomationProposalDto
import com.remoteplus.core.ai.EdgeGalleryIntegration
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.LocalModelController
import com.remoteplus.core.ai.LocalOpenAiServerAiClient
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.database.AiChatRepository
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.database.UserPreferences
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AiStoredMessage
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.speech.SpeechSessionController
import com.remoteplus.core.speech.SpeechState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AssistantChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val toolResults: List<ToolExecutionResult> = emptyList(),
    val originPrompt: String = "",
    val isStreaming: Boolean = false,
)

data class AssistantUiState(
    val modelStatus: LocalModelStatus = LocalModelStatus.NotImported,
    val discoveredModels: List<ModelMetadata> = emptyList(),
    val speechState: SpeechState = SpeechState.Idle,
    val speechLanguage: AppLanguage = AppLanguage.INDONESIAN,
    val inputDraft: String = "",
    val isGenerating: Boolean = false,
    val messages: List<AssistantChatMessage> = emptyList(),
    val approvedProposalKeys: Set<String> = emptySet(),
    val suggestedPrompts: List<String> = emptyList(),
    val showMicRationale: Boolean = false,
    val micPermanentlyDenied: Boolean = false,
    val bannerError: String? = null,
    val activeSessionId: Long = 1L,
    val edgeAiServerEnabled: Boolean = false,
    val edgeAiServerUrl: String = "http://127.0.0.1:8080/v1",
    val edgeAiServerModelName: String = "gemma-4-e2b-it",
    val edgeGalleryInstalled: Boolean = false,
)

class AssistantViewModel(
    private val modelManager: LocalModelController,
    private val aiEngine: LiteRtAiEngine,
    private val speechController: SpeechSessionController,
    private val smartRepo: SmartHomeRepository? = null,
    private val scheduler: AutomationScheduler? = null,
    private val deviceRepository: DeviceRepository? = null,
    private val aiChatRepository: AiChatRepository? = null,
    private val preferencesRepository: AppPreferencesRepository? = null,
    private val localOpenAiClient: LocalOpenAiServerAiClient? = null,
    private val appContext: Context? = null,
) : ViewModel() {
    private val draftAndChat = MutableStateFlow(LocalChatState())
    private val json = Json { ignoreUnknownKeys = true }
    private var activeTurnJob: Job? = null
    private var messageIdSeq = 0L
    private val edgeGalleryInstalledNow = appContext?.let {
        runCatching { EdgeGalleryIntegration.inspect(it).isInstalled }.getOrDefault(false)
    } ?: false

    private val aiConfigFlow = combine(
        modelManager.status,
        modelManager.discoveredModels,
        preferencesRepository?.preferences ?: flowOf(UserPreferences()),
    ) { status, models, prefs ->
        Triple(status, models, prefs)
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        aiConfigFlow,
        speechController.state,
        draftAndChat,
        deviceRepository?.observeDevices() ?: flowOf(emptyList()),
        smartRepo?.observeIotDevices() ?: flowOf(emptyList()),
    ) { (model, discovered, prefs), speech, local, irDevices, iotDevices ->
        val updatedDraft = if (speech is SpeechState.FinalTranscript && local.lastAppliedTranscript != speech.text) {
            speech.text
        } else {
            local.inputDraft
        }
        AssistantUiState(
            modelStatus = model,
            discoveredModels = discovered,
            speechState = speech,
            speechLanguage = local.speechLanguage,
            inputDraft = updatedDraft,
            isGenerating = local.isGenerating,
            messages = local.messages,
            approvedProposalKeys = local.approvedProposals,
            suggestedPrompts = buildSuggestedPrompts(irDevices, iotDevices),
            showMicRationale = local.showMicRationale,
            micPermanentlyDenied = local.micPermanentlyDenied,
            bannerError = local.bannerError,
            activeSessionId = local.activeSessionId,
            edgeAiServerEnabled = prefs.edgeAiServerEnabled,
            edgeAiServerUrl = prefs.edgeAiServerUrl,
            edgeAiServerModelName = prefs.edgeAiServerModelName,
            edgeGalleryInstalled = edgeGalleryInstalledNow,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantUiState(),
    )

    init {
        viewModelScope.launch { modelManager.refreshFromStorage() }
        viewModelScope.launch { hydratePersistedSession() }
        viewModelScope.launch {
            speechController.state.collect { speech ->
                if (speech is SpeechState.FinalTranscript) {
                    draftAndChat.update {
                        if (it.lastAppliedTranscript == speech.text) it
                        else it.copy(inputDraft = speech.text, lastAppliedTranscript = speech.text)
                    }
                    speechController.clearErrorOrTranscript()
                }
            }
        }
    }

    private suspend fun hydratePersistedSession() {
        val chatRepo = aiChatRepository ?: return
        val sessionId = preferencesRepository?.preferences?.first()?.selectedAiSessionId ?: 1L
        val session = chatRepo.ensureSession(sessionId, "Assistant Session")
        val stored = chatRepo.observeMessages(session.id).first()
        val hydrated = stored.map { row ->
            val tools = runCatching {
                json.decodeFromString<List<ToolExecutionResult>>(row.toolResultsJson)
            }.getOrDefault(emptyList())
            AssistantChatMessage(
                id = row.id.takeIf { it > 0L } ?: ++messageIdSeq,
                fromUser = row.fromUser,
                text = row.text,
                toolResults = tools,
                originPrompt = row.originPrompt,
                isStreaming = false,
            )
        }
        val maxExistingId = hydrated.maxOfOrNull { it.id } ?: 0L
        if (maxExistingId >= messageIdSeq) {
            messageIdSeq = maxExistingId
        }
        draftAndChat.update {
            if (it.messages.isNotEmpty()) it.copy(activeSessionId = session.id)
            else it.copy(activeSessionId = session.id, messages = hydrated)
        }
    }

    fun onDraftChange(value: String) {
        draftAndChat.update { it.copy(inputDraft = value, bannerError = null) }
    }

    fun onSelectSpeechLanguage(language: AppLanguage) {
        draftAndChat.update { it.copy(speechLanguage = language) }
    }

    fun onImportModelUri(uri: Uri) {
        viewModelScope.launch {
            aiEngine.unloadModel()
            modelManager.importModelFromUri(uri)
        }
    }

    fun startDownloadModel() {
        viewModelScope.launch { modelManager.startModelDownload() }
    }

    fun pauseDownloadModel() {
        viewModelScope.launch { modelManager.pauseModelDownload() }
    }

    fun resumeDownloadModel() {
        viewModelScope.launch { modelManager.resumeModelDownload() }
    }

    fun cancelDownloadModel() {
        viewModelScope.launch { modelManager.cancelModelDownload() }
    }

    fun retryDownloadModel() {
        viewModelScope.launch { modelManager.retryModelDownload() }
    }

    fun onRemoveModel() {
        viewModelScope.launch {
            aiEngine.unloadModel()
            modelManager.removeImportedModel()
        }
    }

    fun selectLocalModel(fileName: String) {
        viewModelScope.launch {
            aiEngine.unloadModel()
            val next = modelManager.selectModel(fileName)
            if (next is LocalModelStatus.Error) {
                draftAndChat.update { it.copy(bannerError = next.message) }
            } else {
                draftAndChat.update { it.copy(bannerError = null) }
            }
        }
    }

    fun attachExternalModelsFolder(treeUri: String) {
        viewModelScope.launch {
            preferencesRepository?.setExternalSafModelsUri(treeUri)
            modelManager.refreshFromStorage()
        }
    }

    fun onStartVoiceCapture() {
        draftAndChat.update { it.copy(showMicRationale = false, micPermanentlyDenied = false, bannerError = null) }
        speechController.startListening(draftAndChat.value.speechLanguage, preferOffline = true)
    }

    fun onStopVoiceCapture() {
        speechController.stopListening()
    }

    fun onMicPermissionDenied(permanentlyBlocked: Boolean) {
        draftAndChat.update {
            it.copy(
                showMicRationale = true,
                micPermanentlyDenied = permanentlyBlocked,
            )
        }
    }

    fun approveProposal(proposalKey: String, proposalJson: String) {
        val repo = smartRepo ?: return
        viewModelScope.launch {
            val dto = runCatching { json.decodeFromString<AutomationProposalDto>(proposalJson) }.getOrNull() ?: return@launch
            val rule = dto.toRule()
            repo.saveAutomationRule(rule)
            if (rule.ruleType == AutomationRuleType.OVERCHARGE_CUTOFF && dto.targetUniversalId.startsWith("iot:")) {
                val iotId = dto.targetUniversalId.removePrefix("iot:").toLongOrNull()
                val existing = iotId?.let { repo.getIotDevice(it) }
                if (existing != null) {
                    repo.saveIotDevice(
                        existing.copy(
                            overchargeCutoffWatts = if (rule.enabled) rule.thresholdWatts else null,
                            overchargeCutoffMinutes = if (rule.enabled) rule.belowWattsDurationMinutes else null,
                        ),
                    )
                }
            }
            scheduler?.syncSchedules(repo.listAutomationRules())
            draftAndChat.update { it.copy(approvedProposals = it.approvedProposals + proposalKey) }
        }
    }

    fun cancelGeneration() {
        activeTurnJob?.cancel()
        activeTurnJob = null
        aiEngine.cancelActive()
        draftAndChat.update { state ->
            val finalized = state.messages.mapNotNull { msg ->
                if (!msg.isStreaming) msg
                else if (msg.text.isBlank()) null
                else msg.copy(isStreaming = false)
            }
            if (!state.isGenerating && state.messages == finalized) state
            else state.copy(isGenerating = false, messages = finalized)
        }
    }

    fun newChat() {
        activeTurnJob?.cancel()
        activeTurnJob = null
        aiEngine.cancelActive()
        viewModelScope.launch {
            val newId = aiChatRepository?.createNewSession("New Chat") ?: (draftAndChat.value.activeSessionId + 1L)
            preferencesRepository?.setSelectedAiSessionId(newId)
            draftAndChat.update {
                it.copy(
                    inputDraft = "",
                    isGenerating = false,
                    messages = emptyList(),
                    approvedProposals = emptySet(),
                    bannerError = null,
                    activeSessionId = newId,
                )
            }
        }
    }

    fun clearSession() {
        activeTurnJob?.cancel()
        activeTurnJob = null
        aiEngine.cancelActive()
        val sessionId = draftAndChat.value.activeSessionId
        viewModelScope.launch { aiChatRepository?.clearSession(sessionId) }
        draftAndChat.update {
            it.copy(
                inputDraft = "",
                isGenerating = false,
                messages = emptyList(),
                approvedProposals = emptySet(),
                bannerError = null,
            )
        }
    }

    fun regenerateLast() {
        if (activeTurnJob?.isActive == true) return
        val lastUserPrompt = draftAndChat.value.messages.lastOrNull { it.fromUser }?.text ?: return
        sendPrompt(lastUserPrompt)
    }

    fun selectDisambiguationOption(originPrompt: String, chosenLabel: String) {
        val clarified = if (originPrompt.isBlank()) {
            "Control $chosenLabel"
        } else {
            "$originPrompt ($chosenLabel)"
        }
        sendPrompt(clarified)
    }

    fun sendPrompt(overridePrompt: String? = null) {
        val text = (overridePrompt ?: draftAndChat.value.inputDraft).trim()
        if (text.isEmpty() || activeTurnJob?.isActive == true) return
        val curUi = uiState.value
        val useLocalServer = curUi.edgeAiServerEnabled && localOpenAiClient != null
        val ready = modelManager.status.value as? LocalModelStatus.Ready
        if (!useLocalServer && ready == null) {
            draftAndChat.update {
                it.copy(bannerError = "Download/import a .litertlm model, attach external SAF folder, or enable Local AI Server first.")
            }
            return
        }

        val sessionId = draftAndChat.value.activeSessionId
        val userMsg = AssistantChatMessage(++messageIdSeq, fromUser = true, text = text, originPrompt = text)
        val botId = ++messageIdSeq
        val placeholderBot = AssistantChatMessage(
            id = botId,
            fromUser = false,
            text = "",
            originPrompt = text,
            isStreaming = true,
        )
        draftAndChat.update {
            it.copy(
                inputDraft = if (overridePrompt == null) "" else it.inputDraft,
                isGenerating = true,
                bannerError = null,
                messages = it.messages + userMsg + placeholderBot,
            )
        }

        activeTurnJob = viewModelScope.launch {
            aiChatRepository?.appendMessage(
                AiStoredMessage(
                    sessionId = sessionId,
                    fromUser = true,
                    text = text,
                    originPrompt = text,
                    timestampEpochMs = System.currentTimeMillis(),
                ),
            )

            try {
                if (useLocalServer) {
                    val outcome = localOpenAiClient.ask(
                        baseUrl = curUi.edgeAiServerUrl,
                        modelName = curUi.edgeAiServerModelName,
                        prompt = text,
                    )
                    val (finalText, finalTools) = when (outcome) {
                        is AiTurnOutcome.Reply -> outcome.text to outcome.toolResults
                        is AiTurnOutcome.TimedOut -> "Local AI Server timed out: ${outcome.stage}" to emptyList()
                        is AiTurnOutcome.ModelUnavailable -> outcome.reason to emptyList()
                        is AiTurnOutcome.Failed -> "Local AI Server error: ${outcome.message}" to emptyList()
                    }
                    finalizeStreamingBotMessage(botId, sessionId, finalText, finalTools, text)
                    return@launch
                }

                val readyModel = ready ?: return@launch
                if (!aiEngine.isModelLoaded()) {
                    val initResult = aiEngine.loadModel(readyModel.metadata)
                    if (initResult !is AiTurnOutcome.Reply) {
                        val errMsg = when (initResult) {
                            is AiTurnOutcome.Failed -> initResult.message
                            is AiTurnOutcome.TimedOut -> initResult.stage
                            is AiTurnOutcome.ModelUnavailable -> initResult.reason
                            is AiTurnOutcome.Reply -> ""
                        }
                        finalizeStreamingBotMessage(botId, sessionId, errMsg, emptyList(), text)
                        return@launch
                    }
                }

                aiEngine.askStreaming(text).collect { event ->
                    when (event) {
                        is AiStreamEvent.Delta -> {
                            draftAndChat.update { state ->
                                state.copy(
                                    messages = state.messages.map { msg ->
                                        if (msg.id == botId) msg.copy(text = event.accumulatedText) else msg
                                    },
                                )
                            }
                        }
                        is AiStreamEvent.Completed -> {
                            val (finalText, finalTools) = when (val turn = event.outcome) {
                                is AiTurnOutcome.Reply -> turn.text to turn.toolResults
                                is AiTurnOutcome.TimedOut -> "Response timed out: ${turn.stage}" to emptyList()
                                is AiTurnOutcome.ModelUnavailable -> turn.reason to emptyList()
                                is AiTurnOutcome.Failed -> "Inference failed: ${turn.message}" to emptyList()
                            }
                            finalizeStreamingBotMessage(botId, sessionId, finalText, finalTools, text)
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                draftAndChat.update { state ->
                    state.copy(
                        isGenerating = false,
                        messages = state.messages.mapNotNull { m ->
                            if (m.id != botId) m else if (m.text.isBlank()) null else m.copy(isStreaming = false)
                        },
                    )
                }
                throw cancel
            }
        }
    }

    private suspend fun finalizeStreamingBotMessage(
        botId: Long,
        sessionId: Long,
        text: String,
        tools: List<ToolExecutionResult>,
        originPrompt: String,
    ) {
        draftAndChat.update { state ->
            state.copy(
                isGenerating = false,
                messages = state.messages.map { msg ->
                    if (msg.id == botId) {
                        msg.copy(
                            text = text,
                            toolResults = tools,
                            originPrompt = originPrompt,
                            isStreaming = false,
                        )
                    } else {
                        msg
                    }
                },
            )
        }
        aiChatRepository?.appendMessage(
            AiStoredMessage(
                sessionId = sessionId,
                fromUser = false,
                text = text,
                toolResultsJson = json.encodeToString(tools),
                originPrompt = originPrompt,
                timestampEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun buildSuggestedPrompts(
        irDevices: List<PairedDevice>,
        iotDevices: List<SmartDevice>,
    ): List<String> {
        if (irDevices.isEmpty() && iotDevices.isEmpty()) return emptyList()
        val suggestions = mutableListOf<String>()
        irDevices.firstOrNull { it.category == DeviceCategory.AC }?.let { ac ->
            suggestions += "Set ${ac.name} to 24°C Cool"
        }
        iotDevices.firstOrNull { DeviceCapability.ENERGY_POWER_W in it.capabilities }?.let { meter ->
            suggestions += "Check power usage of ${meter.name}"
        }
        iotDevices.firstOrNull()?.let { iot ->
            suggestions += "Turn off ${iot.name}"
        } ?: irDevices.firstOrNull { it.category != DeviceCategory.AC }?.let { tv ->
            suggestions += "Mute ${tv.name}"
        }
        suggestions += "List all saved devices"
        return suggestions.distinct().take(3)
    }

    override fun onCleared() {
        speechController.release()
        super.onCleared()
    }

    private data class LocalChatState(
        val inputDraft: String = "",
        val speechLanguage: AppLanguage = AppLanguage.INDONESIAN,
        val isGenerating: Boolean = false,
        val messages: List<AssistantChatMessage> = emptyList(),
        val approvedProposals: Set<String> = emptySet(),
        val showMicRationale: Boolean = false,
        val micPermanentlyDenied: Boolean = false,
        val bannerError: String? = null,
        val lastAppliedTranscript: String? = null,
        val activeSessionId: Long = 1L,
    )
}
