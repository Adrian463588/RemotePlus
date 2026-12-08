package com.remoteplus.core.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
    LANGUAGE_UNAVAILABLE,
    NETWORK,
    AUDIO,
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
    private var lastPartialText: String = ""
    private var fallbackAttempted: Boolean = false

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
        lastPartialText = ""
        fallbackAttempted = false
        _state.value = SpeechState.Listening(language)

        timeoutJob = scope.launch {
            delay(RemoteTimeouts.STT_SESSION_MAX_MS)
            if (activeToken == token && _state.value is SpeechState.Listening) {
                val rescued = lastPartialText.trim()
                cancelInternal()
                _state.value = if (rescued.isNotEmpty()) {
                    SpeechState.FinalTranscript(rescued, language)
                } else {
                    SpeechState.Error(
                        SpeechErrorReason.TIMEOUT,
                        "Voice session reached the ${RemoteTimeouts.STT_SESSION_MAX_MS / 1000}s limit.",
                    )
                }
            }
        }

        val listener = object : SpeechCallbackSink {
            override fun onPartial(text: String) {
                if (activeToken != token || _state.value !is SpeechState.Listening) return
                val clean = text.trim()
                if (clean.isNotEmpty()) {
                    lastPartialText = clean
                }
                _state.value = SpeechState.Listening(language, text)
            }

            override fun onFinal(text: String) {
                if (activeToken != token) return
                val clean = text.trim().ifEmpty { lastPartialText.trim() }
                cancelInternal()
                _state.value = if (clean.isEmpty()) {
                    SpeechState.Error(SpeechErrorReason.NO_MATCH, "No speech detected.")
                } else {
                    SpeechState.FinalTranscript(clean, language)
                }
            }

            override fun onError(reason: SpeechErrorReason, detail: String) {
                if (activeToken != token) return
                val canRetryOnline = preferOffline &&
                    !fallbackAttempted &&
                    lastPartialText.isEmpty() &&
                    (
                        reason == SpeechErrorReason.LANGUAGE_UNAVAILABLE ||
                            reason == SpeechErrorReason.RECOGNIZER_ERROR ||
                            reason == SpeechErrorReason.NETWORK
                        )
                if (canRetryOnline) {
                    fallbackAttempted = true
                    _state.value = SpeechState.Listening(language)
                    driver.start(localeTag(language), preferOffline = false, listener = this)
                    return
                }

                val rescued = lastPartialText.trim()
                cancelInternal()
                _state.value = if (
                    rescued.isNotEmpty() &&
                    (reason == SpeechErrorReason.NO_MATCH || reason == SpeechErrorReason.TIMEOUT)
                ) {
                    SpeechState.FinalTranscript(rescued, language)
                } else {
                    SpeechState.Error(reason, detail)
                }
            }
        }

        driver.start(
            languageTag = localeTag(language),
            preferOffline = preferOffline,
            listener = listener,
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    override fun isAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context))

    override fun start(languageTag: String, preferOffline: Boolean, listener: SpeechCallbackSink) {
        runOnMain {
            destroyInternal()
            val instance = try {
                if (
                    preferOffline &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                ) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            } catch (e: Exception) {
                listener.onError(SpeechErrorReason.UNAVAILABLE, e.message ?: "Speech recognizer init failed")
                return@runOnMain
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
                        ?.firstOrNull { !it.isNullOrBlank() }
                        .orEmpty()
                    if (top.isNotBlank()) listener.onPartial(top)
                }

                override fun onResults(results: Bundle?) {
                    val top = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        .orEmpty()
                    listener.onFinal(top)
                }

                override fun onError(error: Int) {
                    val reason = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechErrorReason.PERMISSION_DENIED
                        SpeechRecognizer.ERROR_NO_MATCH -> SpeechErrorReason.NO_MATCH
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechErrorReason.TIMEOUT
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                        -> SpeechErrorReason.LANGUAGE_UNAVAILABLE
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        -> SpeechErrorReason.NETWORK
                        SpeechRecognizer.ERROR_AUDIO -> SpeechErrorReason.AUDIO
                        else -> SpeechErrorReason.RECOGNIZER_ERROR
                    }
                    listener.onError(reason, "Speech recognizer code $error")
                }
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_000L)
            }
            try {
                instance.startListening(intent)
            } catch (e: Exception) {
                destroyInternal()
                listener.onError(SpeechErrorReason.RECOGNIZER_ERROR, e.message ?: "Failed to start voice capture")
            }
        }
    }

    override fun stop() {
        runOnMain { speechRecognizer?.stopListening() }
    }

    override fun cancel() {
        runOnMain { speechRecognizer?.cancel() }
    }

    override fun release() {
        runOnMain { destroyInternal() }
    }

    private fun destroyInternal() {
        speechRecognizer?.destroy()
        speechRecognizer = null
    }
}
