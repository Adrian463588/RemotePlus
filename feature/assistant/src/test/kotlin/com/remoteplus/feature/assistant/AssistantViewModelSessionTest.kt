package com.remoteplus.feature.assistant

import android.net.Uri
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.LocalInferenceSession
import com.remoteplus.core.ai.LocalModelController
import com.remoteplus.core.ai.RemoteToolExecutor
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import com.remoteplus.core.speech.SpeechSessionController
import com.remoteplus.core.speech.SpeechState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelSessionTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class FakeModelController : LocalModelController {
        val mutable = MutableStateFlow<LocalModelStatus>(
            LocalModelStatus.Ready(
                ModelMetadata("gemma4", "gemma.litertlm", "/tmp/gemma.litertlm", 4096L, "sha", 1L),
            ),
        )
        override val status: StateFlow<LocalModelStatus> = mutable
        override suspend fun refreshFromStorage() {}
        override suspend fun importModelFromUri(uri: Uri) = mutable.value
        override suspend fun removeImportedModel() { mutable.value = LocalModelStatus.NotImported }
    }

    private class FakeSpeechController : SpeechSessionController {
        override val state: StateFlow<SpeechState> = MutableStateFlow(SpeechState.Idle)
        override fun isRecognizerAvailable(): Boolean = false
        override fun startListening(language: AppLanguage, preferOffline: Boolean) {}
        override fun stopListening() {}
        override fun cancel() {}
        override fun clearErrorOrTranscript() {}
        override fun release() {}
    }

    @Test
    fun `dynamic suggestions reflect saved devices and clearSession preserves room devices and rules`() = runTest(testDispatcher) {
        val ac = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "AC Tidur", "Bedroom", 1L, category = DeviceCategory.AC)
        val devFlow = MutableStateFlow(listOf(ac))
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = devFlow
            override fun observeDevice(id: Long): Flow<PairedDevice?> = devFlow.map { it.firstOrNull { d -> d.id == id } }
            override suspend fun getDevice(id: Long): PairedDevice? = devFlow.value.firstOrNull { it.id == id }
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long): Boolean = true
        }
        val plug = SmartDevice(5L, 1L, "e5", "Pompa Sumur", "Yard", "Tuya", "Plug", DeviceCategory.SMART_PLUG, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W))
        val iotFlow = MutableStateFlow(listOf(plug))
        val savedRules = MutableStateFlow<List<AutomationRule>>(emptyList())
        val smartRepo = object : SmartHomeRepository {
            override fun observeIotDevices(): Flow<List<SmartDevice>> = iotFlow
            override suspend fun getIotDevice(id: Long): SmartDevice? = iotFlow.value.firstOrNull { it.id == id }
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                savedRules.value = savedRules.value + rule.copy(id = 1L)
                return 1L
            }
            override suspend fun listAutomationRules(): List<AutomationRule> = savedRules.value
        }

        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(object : IrTransport {
                override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) {}
            }),
            smartRepo = smartRepo,
        )
        val recordedPrompts = mutableListOf<String>()
        var cancelledCount = 0
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String {
                        recordedPrompts.add(prompt)
                        return "Command processed locally."
                    }
                    override fun cancelActive() { cancelledCount++ }
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )

        val vm = AssistantViewModel(
            modelManager = FakeModelController(),
            aiEngine = aiEngine,
            speechController = FakeSpeechController(),
            smartRepo = smartRepo,
            deviceRepository = devRepo,
        )
        val collectJob = launch { vm.uiState.collect() }
        advanceUntilIdle()

        val initialSuggestions = vm.uiState.value.suggestedPrompts
        assertTrue(initialSuggestions.any { it.contains("AC Tidur") })
        assertTrue(initialSuggestions.any { it.contains("Pompa Sumur") })

        vm.sendPrompt("Turn off Pompa Sumur")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.messages.size)

        vm.selectDisambiguationOption("Turn off Pompa", "Pompa Sumur (Yard)")
        advanceUntilIdle()
        assertTrue(recordedPrompts.last().contains("Pompa Sumur (Yard)"))
        assertEquals(4, vm.uiState.value.messages.size)

        vm.clearSession()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertFalse(vm.uiState.value.isGenerating)
        assertEquals(1, cancelledCount)
        // Persisted devices remain completely intact
        assertEquals(1, devFlow.value.size)
        assertEquals(1, iotFlow.value.size)

        collectJob.cancel()
    }

    @Test
    fun `model download controls and streaming newChat regenerate persist in AiChatRepository`() = runTest(testDispatcher) {
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = kotlinx.coroutines.flow.flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long): Boolean = true
        }
        val fakeModel = FakeModelController()
        val storedSessions = MutableStateFlow(listOf(com.remoteplus.core.model.AiChatSession(1L, "Default")))
        val storedMessages = MutableStateFlow<List<com.remoteplus.core.model.AiStoredMessage>>(emptyList())
        var nextSessionId = 2L
        var nextMsgId = 1L
        val fakeChatRepo = object : com.remoteplus.core.database.AiChatRepository {
            override fun observeSessions() = storedSessions
            override fun observeMessages(sessionId: Long) = storedMessages.map { list -> list.filter { it.sessionId == sessionId } }
            override suspend fun ensureSession(sessionId: Long, defaultTitle: String) =
                storedSessions.value.firstOrNull { it.id == sessionId } ?: com.remoteplus.core.model.AiChatSession(sessionId, defaultTitle)
            override suspend fun createNewSession(title: String): Long {
                val id = nextSessionId++
                storedSessions.value = storedSessions.value + com.remoteplus.core.model.AiChatSession(id, title)
                return id
            }
            override suspend fun appendMessage(message: com.remoteplus.core.model.AiStoredMessage): Long {
                val id = nextMsgId++
                storedMessages.value = storedMessages.value + message.copy(id = id)
                return id
            }
            override suspend fun clearSession(sessionId: Long) {
                storedMessages.value = storedMessages.value.filterNot { it.sessionId == sessionId }
            }
        }
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(object : IrTransport {
                override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) {}
            }),
        )
        var turnCounter = 0
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String = "Turn ${++turnCounter}: $prompt"
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )

        val vm = AssistantViewModel(
            modelManager = fakeModel,
            aiEngine = aiEngine,
            speechController = FakeSpeechController(),
            deviceRepository = devRepo,
            aiChatRepository = fakeChatRepo,
        )
        val collectJob = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.sendPrompt("Hello AC")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.messages.size)
        assertTrue(vm.uiState.value.messages.last().text.contains("Turn 1"))
        assertEquals(2, storedMessages.value.size)

        vm.regenerateLast()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.messages.last().text.contains("Turn 2"))

        vm.newChat()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(2, storedSessions.value.size)

        vm.startDownloadModel()
        vm.pauseDownloadModel()
        vm.resumeDownloadModel()
        vm.cancelDownloadModel()
        advanceUntilIdle()

        collectJob.cancel()
    }
}
