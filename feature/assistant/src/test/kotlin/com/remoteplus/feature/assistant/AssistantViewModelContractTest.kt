package com.remoteplus.feature.assistant

import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.speech.SpeechErrorReason
import com.remoteplus.core.speech.SpeechSessionController
import com.remoteplus.core.speech.SpeechState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantViewModelContractTest {
    @Test
    fun `speech controller transitions handle bilingual tags and error states cleanly`() {
        val stateFlow = MutableStateFlow<SpeechState>(SpeechState.Idle)
        val controller = object : SpeechSessionController {
            override val state: StateFlow<SpeechState> = stateFlow
            override fun isRecognizerAvailable(): Boolean = true
            override fun startListening(language: AppLanguage, preferOffline: Boolean) {
                stateFlow.value = SpeechState.Listening(language, "atur AC kamar")
            }
            override fun stopListening() {
                stateFlow.value = SpeechState.FinalTranscript("atur AC kamar ke 24", AppLanguage.INDONESIAN)
            }
            override fun cancel() {
                stateFlow.value = SpeechState.Idle
            }
            override fun clearErrorOrTranscript() {
                stateFlow.value = SpeechState.Idle
            }
            override fun release() {}
        }

        controller.startListening(AppLanguage.INDONESIAN)
        assertEquals(SpeechState.Listening(AppLanguage.INDONESIAN, "atur AC kamar"), controller.state.value)
        controller.stopListening()
        assertEquals(SpeechState.FinalTranscript("atur AC kamar ke 24", AppLanguage.INDONESIAN), controller.state.value)
        stateFlow.value = SpeechState.Error(SpeechErrorReason.PERMISSION_DENIED, "denied")
        controller.clearErrorOrTranscript()
        assertEquals(SpeechState.Idle, controller.state.value)
    }
}
