package com.remoteplus.core.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.RemoteTimeouts
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SpeechErrorReason {
    UNAVAILABLE,
    PERMISSION_DENIED,
    TIMEOUT,
    NO_MATCH,
    RECOGNIZER_ERROR,
}

sealed interface SpeechState {
    data object Idle : SpeechState
    data class Listening(val language: AppLanguage, val partialTranscript: String = "") : SpeechState
    data class FinalTranscript(val text: String, val language: AppLanguage) : SpeechState
    data class Error(val reason: SpeechErrorReason, val detail: String) : SpeechState
}

interface SpeechSessionController {
    val state: StateFlow<SpeechState>
    fun isRecognizerAvailable(): Boolean
    fun startListening(language: AppLanguage, preferOffline: Boolean = true)
    fun stopListening()
    fun cancel()
    fun clearErrorOrTranscript()
    fun release()
}

/**
 * Push-to-talk speech recognizer supporting Indonesian (`id-ID`) and English (`en-US`)
 * with monotonic session tokens so late/duplicate callbacks after cancel or timeout are dropped.
 */
class AndroidSpeechRecognizerAdapter(
    private val scope: CoroutineScope,
    private val driver: SpeechPlatformDriver,
) : SpeechSessionController {
    constructor(context: Context, scope: CoroutineScope) : this(
        scope = scope,
        driver = DefaultAndroidSpeechDriver(context.applicationContext),
    )

    private val sessionCounter = AtomicLong(0L)
    private var activeToken: Long = 0L
    private var timeoutJob: Job? = null

    private val _state = MutableStateFlow<SpeechState>(SpeechState.Idle)
    override val state: StateFlow<SpeechState> = _state.asStateFlow()

    override fun isRecognizerAvailable(): Boolean = driver.isAvailable()

    override fun startListening(language: AppLanguage, preferOffline: Boolean) {
        if (!driver.isAvailable()) {
            _state.value = SpeechState.Error(
                SpeechErrorReason.UNAVAILABLE,
                "Speech recognition service is unavailable on this device.",
            )
            return
        }

        cancelInternal()
        val token = sessionCounter.incrementAndGet()
        activeToken = token
        _state.value = SpeechState.Listening(language)

        timeoutJob = scope.launch {
            delay(RemoteTimeouts.STT_SESSION_MAX_MS)
            if (activeToken == token && _state.value is SpeechState.Listening) {
                cancelInternal()
                _state.value = SpeechState.Error(
                    SpeechErrorReason.TIMEOUT,
                    "Voice session reached the ${RemoteTimeouts.STT_SESSION_MAX_MS / 1000}s limit.",
                )
            }
        }

        driver.start(
            languageTag = localeTag(language),
            preferOffline = preferOffline,
            listener = object : SpeechCallbackSink {
                override fun onPartial(text: String) {
                    if (activeToken != token || _state.value !is SpeechState.Listening) return
                    _state.value = SpeechState.Listening(language, text)
                }

                override fun onFinal(text: String) {
                    if (activeToken != token) return
                    val clean = text.trim()
                    cancelInternal()
                    _state.value = if (clean.isEmpty()) {
                        SpeechState.Error(SpeechErrorReason.NO_MATCH, "No speech detected.")
                    } else {
                        SpeechState.FinalTranscript(clean, language)
                    }
                }

                override fun onError(reason: SpeechErrorReason, detail: String) {
                    if (activeToken != token) return
                    cancelInternal()
                    _state.value = SpeechState.Error(reason, detail)
                }
            },
        )
    }

    override fun stopListening() {
        driver.stop()
    }

    override fun cancel() {
        cancelInternal()
        _state.value = SpeechState.Idle
    }

    override fun clearErrorOrTranscript() {
        if (_state.value !is SpeechState.Listening) {
            _state.value = SpeechState.Idle
        }
    }

    override fun release() {
        cancelInternal()
        driver.release()
    }

    private fun cancelInternal() {
        activeToken = 0L
        timeoutJob?.cancel()
        timeoutJob = null
        driver.cancel()
    }

    companion object {
        fun localeTag(language: AppLanguage): String = when (language) {
            AppLanguage.ENGLISH -> "en-US"
            AppLanguage.INDONESIAN -> "id-ID"
        }
    }
}

interface SpeechCallbackSink {
    fun onPartial(text: String)
    fun onFinal(text: String)
    fun onError(reason: SpeechErrorReason, detail: String)
}

interface SpeechPlatformDriver {
    fun isAvailable(): Boolean
    fun start(languageTag: String, preferOffline: Boolean, listener: SpeechCallbackSink)
    fun stop()
    fun cancel()
    fun release()
}

private class DefaultAndroidSpeechDriver(private val context: Context) : SpeechPlatformDriver {
    private var speechRecognizer: SpeechRecognizer? = null

    override fun isAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context))

    override fun start(languageTag: String, preferOffline: Boolean, listener: SpeechCallbackSink) {
        release()
        val instance = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            preferOffline &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        speechRecognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                val top = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (top.isNotBlank()) listener.onPartial(top)
            }

            override fun onResults(results: Bundle?) {
                val top = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                listener.onFinal(top)
            }

            override fun onError(error: Int) {
                val reason = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechErrorReason.PERMISSION_DENIED
                    SpeechRecognizer.ERROR_NO_MATCH -> SpeechErrorReason.NO_MATCH
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechErrorReason.TIMEOUT
                    else -> SpeechErrorReason.RECOGNIZER_ERROR
                }
                listener.onError(reason, "Speech recognizer code $error")
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                RemoteTimeouts.STT_FIRST_SPEECH_MS,
            )
        }
        instance.startListening(intent)
    }

    override fun stop() {
        speechRecognizer?.stopListening()
    }

    override fun cancel() {
        speechRecognizer?.cancel()
    }

    override fun release() {
        speechRecognizer?.destroy()
        speechRecognizer = null
    }
}
