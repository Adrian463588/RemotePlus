package com.remoteplus.core.speech

import com.remoteplus.core.model.AppLanguage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(JUnit4::class)
class SpeechRecognizerAdapterTest {
    private class FakeDriver(var available: Boolean = true) : SpeechPlatformDriver {
        var lastListener: SpeechCallbackSink? = null
        var lastLocale: String? = null
        val preferOfflineHistory = mutableListOf<Boolean>()
        var canceledCount = 0

        override fun isAvailable(): Boolean = available

        override fun start(languageTag: String, preferOffline: Boolean, listener: SpeechCallbackSink) {
            lastLocale = languageTag
            preferOfflineHistory += preferOffline
            lastListener = listener
        }

        override fun stop() {}
        override fun cancel() {
            canceledCount++
        }
        override fun release() {}
    }

    @Test
    fun `maps bilingual locale and ignores stale partial or final callbacks after cancel`() {
        val scope = TestScope(StandardTestDispatcher())
        val driver = FakeDriver()
        val adapter = AndroidSpeechRecognizerAdapter(
            scope = scope,
            driver = driver,
        )

        adapter.startListening(AppLanguage.INDONESIAN)
        assertEquals("id-ID", driver.lastLocale)
        val firstListener = driver.lastListener!!
        firstListener.onPartial("Nyalakan")
        assertEquals(SpeechState.Listening(AppLanguage.INDONESIAN, "Nyalakan"), adapter.state.value)

        adapter.cancel()
        assertEquals(SpeechState.Idle, adapter.state.value)

        // Late partial and final results from cancelled session must be discarded cleanly.
        firstListener.onPartial("late text")
        firstListener.onFinal("late final text")
        assertEquals(SpeechState.Idle, adapter.state.value)
    }

    @Test
    fun `emits final transcript once and enforces session timeout`() {
        val scope = TestScope(StandardTestDispatcher())
        val driver = FakeDriver()
        val adapter = AndroidSpeechRecognizerAdapter(
            scope = scope,
            driver = driver,
        )

        adapter.startListening(AppLanguage.ENGLISH)
        assertEquals("en-US", driver.lastLocale)
        driver.lastListener!!.onFinal("Turn on bedroom AC")
        driver.lastListener!!.onFinal("Duplicate result")
        assertEquals(SpeechState.FinalTranscript("Turn on bedroom AC", AppLanguage.ENGLISH), adapter.state.value)

        adapter.startListening(AppLanguage.ENGLISH)
        scope.advanceTimeBy(31_000L)
        assertTrue(adapter.state.value is SpeechState.Error)
        assertEquals(SpeechErrorReason.TIMEOUT, (adapter.state.value as SpeechState.Error).reason)
    }

    @Test
    fun `falls back from offline language pack error to default recognizer seamlessly`() {
        val scope = TestScope(StandardTestDispatcher())
        val driver = FakeDriver()
        val adapter = AndroidSpeechRecognizerAdapter(scope = scope, driver = driver)

        adapter.startListening(AppLanguage.INDONESIAN, preferOffline = true)
        assertEquals(listOf(true), driver.preferOfflineHistory)

        // First on-device attempt fails with ERROR_LANGUAGE_UNAVAILABLE (code 13) -> auto-retry online/default service.
        driver.lastListener!!.onError(SpeechErrorReason.LANGUAGE_UNAVAILABLE, "Speech recognizer code 13")
        assertEquals(listOf(true, false), driver.preferOfflineHistory)
        assertTrue("Session must remain Listening during seamless fallback", adapter.state.value is SpeechState.Listening)

        driver.lastListener!!.onFinal("matikan ac lg")
        assertEquals(SpeechState.FinalTranscript("matikan ac lg", AppLanguage.INDONESIAN), adapter.state.value)
    }

    @Test
    fun `preserves partial transcript when recognizer reports NO_MATCH or TIMEOUT or empty final`() {
        val scope = TestScope(StandardTestDispatcher())
        val driver = FakeDriver()
        val adapter = AndroidSpeechRecognizerAdapter(scope = scope, driver = driver)

        adapter.startListening(AppLanguage.INDONESIAN, preferOffline = false)
        driver.lastListener!!.onPartial("matikan ac lg")
        driver.lastListener!!.onError(SpeechErrorReason.NO_MATCH, "Speech recognizer code 7")
        assertEquals(SpeechState.FinalTranscript("matikan ac lg", AppLanguage.INDONESIAN), adapter.state.value)

        adapter.startListening(AppLanguage.ENGLISH, preferOffline = false)
        driver.lastListener!!.onPartial("turn on bedroom ac")
        driver.lastListener!!.onFinal("")
        assertEquals(SpeechState.FinalTranscript("turn on bedroom ac", AppLanguage.ENGLISH), adapter.state.value)
    }
}
