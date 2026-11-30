package com.remoteplus.feature.assistant

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.ai.AiTurnOutcome
import com.remoteplus.core.ai.AutomationProposalDto
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.SafModelManager
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.speech.SpeechSessionController
import com.remoteplus.core.speech.SpeechState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

data class AssistantChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val toolResults: List<ToolExecutionResult> = emptyList(),
)

data class AssistantUiState(
    val modelStatus: LocalModelStatus = LocalModelStatus.NotImported,
    val speechState: SpeechState = SpeechState.Idle,
    val speechLanguage: AppLanguage = AppLanguage.INDONESIAN,
    val inputDraft: String = "",
    val isGenerating: Boolean = false,
    val messages: List<AssistantChatMessage> = emptyList(),
    val approvedProposalKeys: Set<String> = emptySet(),
    val showMicRationale: Boolean = false,
    val micPermanentlyDenied: Boolean = false,
    val bannerError: String? = null,
)

class AssistantViewModel(
    private val modelManager: SafModelManager,
    private val aiEngine: LiteRtAiEngine,
    private val speechController: SpeechSessionController,
    private val smartRepo: SmartHomeRepository? = null,
    private val scheduler: AutomationScheduler? = null,
) : ViewModel() {
    private val draftAndChat = MutableStateFlow(LocalChatState())
    private val json = Json { ignoreUnknownKeys = true }
    private var activeTurnJob: Job? = null
    private var messageIdSeq = 0L

    val uiState: StateFlow<AssistantUiState> = combine(
        modelManager.status,
        speechController.state,
        draftAndChat,
    ) { model, speech, local ->
        val updatedDraft = if (speech is SpeechState.FinalTranscript && local.lastAppliedTranscript != speech.text) {
            speech.text
        } else {
            local.inputDraft
        }
        AssistantUiState(
            modelStatus = model,
            speechState = speech,
            speechLanguage = local.speechLanguage,
            inputDraft = updatedDraft,
            isGenerating = local.isGenerating,
            messages = local.messages,
            approvedProposalKeys = local.approvedProposals,
            showMicRationale = local.showMicRationale,
            micPermanentlyDenied = local.micPermanentlyDenied,
            bannerError = local.bannerError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantUiState(),
    )

    init {
        viewModelScope.launch { modelManager.refreshFromStorage() }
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

    fun onDraftChange(value: String) {
        draftAndChat.update { it.copy(inputDraft = value, bannerError = null) }
    }

    fun onSelectSpeechLanguage(language: AppLanguage) {
        draftAndChat.update { it.copy(speechLanguage = language) }
    }

    fun onImportModelUri(uri: Uri) {
        viewModelScope.launch {
            draftAndChat.update { it.copy(bannerError = null) }
            modelManager.importModelFromUri(uri)
        }
    }

    fun onRemoveModel() {
        viewModelScope.launch {
            aiEngine.unloadModel()
            modelManager.removeImportedModel()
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
            repo.saveAutomationRule(dto.toRule())
            scheduler?.syncSchedules(repo.listAutomationRules())
            draftAndChat.update { it.copy(approvedProposals = it.approvedProposals + proposalKey) }
            appendAssistantMessage("Schedule '${dto.name}' activated cleanly.", emptyList())
        }
    }

    fun sendPrompt(overridePrompt: String? = null) {
        val text = (overridePrompt ?: draftAndChat.value.inputDraft).trim()
        if (text.isEmpty() || activeTurnJob?.isActive == true) return
        val ready = modelManager.status.value as? LocalModelStatus.Ready
        if (ready == null) {
            draftAndChat.update {
                it.copy(bannerError = "Import a Gemma 4 E2B IT (.litertlm) file first to run offline inference.")
            }
            return
        }

        val userMsg = AssistantChatMessage(++messageIdSeq, fromUser = true, text = text)
        draftAndChat.update {
            it.copy(
                inputDraft = if (overridePrompt == null) "" else it.inputDraft,
                isGenerating = true,
                bannerError = null,
                messages = it.messages + userMsg,
            )
        }

        activeTurnJob = viewModelScope.launch {
            if (!aiEngine.isModelLoaded()) {
                val initResult = aiEngine.loadModel(ready.metadata)
                if (initResult !is AiTurnOutcome.Reply) {
                    val err = when (initResult) {
                        is AiTurnOutcome.TimedOut -> initResult.stage
                        is AiTurnOutcome.Failed -> initResult.message
                        is AiTurnOutcome.ModelUnavailable -> initResult.reason
                        is AiTurnOutcome.Reply -> ""
                    }
                    appendAssistantMessage("Unable to initialize local model: $err", emptyList())
                    return@launch
                }
            }

            when (val turn = aiEngine.ask(text)) {
                is AiTurnOutcome.Reply -> appendAssistantMessage(turn.text, turn.toolResults)
                is AiTurnOutcome.TimedOut -> appendAssistantMessage("Response timed out: ${turn.stage}", emptyList())
                is AiTurnOutcome.ModelUnavailable -> appendAssistantMessage(turn.reason, emptyList())
                is AiTurnOutcome.Failed -> appendAssistantMessage("Inference failed: ${turn.message}", emptyList())
            }
        }
    }

    private fun appendAssistantMessage(text: String, tools: List<ToolExecutionResult>) {
        val botMsg = AssistantChatMessage(++messageIdSeq, fromUser = false, text = text, toolResults = tools)
        draftAndChat.update {
            it.copy(
                isGenerating = false,
                messages = it.messages + botMsg,
            )
        }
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
    )
}
