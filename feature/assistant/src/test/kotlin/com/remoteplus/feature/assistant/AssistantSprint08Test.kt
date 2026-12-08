package com.remoteplus.feature.assistant

import android.net.Uri
import com.remoteplus.core.ai.AutomationProposalDto
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.LocalInferenceSession
import com.remoteplus.core.ai.LocalModelController
import com.remoteplus.core.ai.RemoteToolExecutor
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.nativebridge.NativeEncodeResult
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
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantSprint08Test {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class ReadyModelController(
        initialStatus: LocalModelStatus = LocalModelStatus.Ready(
            ModelMetadata("gemma4", "gemma.litertlm", "/tmp/gemma.litertlm", 4096L, "sha", 1L),
        ),
    ) : LocalModelController {
        override val status: StateFlow<LocalModelStatus> = MutableStateFlow(initialStatus)
        override suspend fun refreshFromStorage() {}
        override suspend fun importModelFromUri(uri: Uri) = status.value
        override suspend fun removeImportedModel() {}
    }

    private class IdleSpeechController : SpeechSessionController {
        override val state: StateFlow<SpeechState> = MutableStateFlow(SpeechState.Idle)
        override fun isRecognizerAvailable(): Boolean = false
        override fun startListening(language: AppLanguage, preferOffline: Boolean) {}
        override fun stopListening() {}
        override fun cancel() {}
        override fun clearErrorOrTranscript() {}
        override fun release() {}
    }

    private class RecordingIrTransport : IrTransport {
        val frames = mutableListOf<IrFrame>()
        override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))
        override fun transmit(frame: IrFrame) {
            frames += frame
        }
    }

    @Test
    fun `deterministic command controls AC LG without LLM and regenerateLast never re-transmits IR`() = runTest(testDispatcher) {
        val ac = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "AC LG", "Kamar", 1L, category = DeviceCategory.AC)
        val devFlow = MutableStateFlow(listOf(ac))
        val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = devFlow
            override fun observeDevice(id: Long): Flow<PairedDevice?> = devFlow.map { it.firstOrNull { d -> d.id == id } }
            override suspend fun getDevice(id: Long): PairedDevice? = devFlow.value.firstOrNull { it.id == id }
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
            override suspend fun getDesiredAcState(deviceId: Long) = acStates.value[deviceId]
            override suspend fun saveDesiredAcState(state: DesiredAcState) {
                acStates.value = acStates.value + (state.deviceId to state)
            }
        }
        val transport = RecordingIrTransport()
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(transport, workerDispatcher = testDispatcher),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3200, 9800)), 0x880834F) },
            clockMs = { 10_000L },
        )

        var llmCalls = 0
        val allowToolsLog = mutableListOf<Boolean>()
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun prepareTurn(
                        bucket: com.remoteplus.core.ai.AssistantIntentBucket,
                        allowTools: Boolean,
                        resetConversation: Boolean,
                    ) {
                        allowToolsLog += allowTools
                    }
                    override fun sendPrompt(prompt: String): String {
                        llmCalls++
                        return "Perintah AC LG sudah dijalankan sebelumnya."
                    }
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )

        val vm = AssistantViewModel(
            modelManager = ReadyModelController(),
            aiEngine = aiEngine,
            speechController = IdleSpeechController(),
            deviceRepository = devRepo,
            toolExecutor = executor,
        )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.sendPrompt("nyalakan ac lg")
        advanceUntilIdle()

        assertEquals("Deterministic turn must transmit exactly once", 1, transport.frames.size)
        assertEquals("Deterministic turn must not invoke LLM", 0, llmCalls)
        val firstBot = vm.uiState.value.messages.last()
        assertEquals("DISPATCHED", firstBot.toolResults.firstOrNull()?.status)
        assertEquals("SENT_UNVERIFIED", firstBot.toolResults.firstOrNull()?.receiptStatus)
        assertEquals("ir_remote:1", firstBot.toolResults.firstOrNull()?.navigationRoute)

        vm.regenerateLast()
        advanceUntilIdle()

        assertEquals("Regenerate must NEVER re-transmit IR", 1, transport.frames.size)
        assertTrue(allowToolsLog.lastOrNull() == false)
        assertFalse(vm.uiState.value.isGenerating)
        job.cancel()
    }

    @Test
    fun `schedule proposal and AM-PM disambiguation work cleanly without saving until approved`() = runTest(testDispatcher) {
        val lamp = SmartDevice(5L, 1L, "lamp-5", "Lampu Kamar", "Kamar", "Tuya", "Bulb", DeviceCategory.SMART_BULB, TransportType.TUYA_LAN, capabilities = setOf(DeviceCapability.POWER))
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = kotlinx.coroutines.flow.flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val savedRules = MutableStateFlow<List<AutomationRule>>(emptyList())
        val smartRepo = object : SmartHomeRepository {
            override fun observeIotDevices(): Flow<List<SmartDevice>> = MutableStateFlow(listOf(lamp))
            override suspend fun getIotDevice(id: Long) = lamp
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                savedRules.value = savedRules.value + rule.copy(id = savedRules.value.size + 1L)
                return savedRules.value.size.toLong()
            }
            override suspend fun listAutomationRules(): List<AutomationRule> = savedRules.value
        }
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport()),
            smartRepo = smartRepo,
        )
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String = "Fallback"
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )
        val vm = AssistantViewModel(
            modelManager = ReadyModelController(),
            aiEngine = aiEngine,
            speechController = IdleSpeechController(),
            smartRepo = smartRepo,
            deviceRepository = devRepo,
            toolExecutor = executor,
        )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.sendPrompt("nyalakan lampu jam 7")
        advanceUntilIdle()
        val clarifyBot = vm.uiState.value.messages.last()
        assertEquals("CLARIFICATION_REQUIRED", clarifyBot.toolResults.firstOrNull()?.status)
        assertTrue(savedRules.value.isEmpty())

        val eveningChoice = clarifyBot.toolResults.first().disambiguationOptions.last()
        vm.selectDisambiguationOption("nyalakan lampu jam 7", eveningChoice)
        advanceUntilIdle()

        val schedBot = vm.uiState.value.messages.last()
        val proposalJson = schedBot.toolResults.firstOrNull()?.proposalJson!!
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString<AutomationProposalDto>(proposalJson)
        assertEquals(19, dto.hour)
        assertEquals("Lampu Kamar", dto.targetDisplayName)
        assertTrue("Still unapproved until Simpan jadwal", savedRules.value.isEmpty())

        vm.approveProposal("msg-${schedBot.id}-0", proposalJson)
        advanceUntilIdle()
        assertEquals(1, savedRules.value.size)
        assertEquals(19, savedRules.value.single().hour)
        assertTrue(savedRules.value.single().triggerMetric?.startsWith("ONCE:") == true)
        job.cancel()
    }

    @Test
    fun `missing model runs direct IR offline prevents regenerate spam and deduplicates fallback guidance`() = runTest(testDispatcher) {
        val ac = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "LG AC", "bed room", 1L, category = DeviceCategory.AC)
        val devFlow = MutableStateFlow(listOf(ac))
        val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = devFlow
            override fun observeDevice(id: Long): Flow<PairedDevice?> = devFlow.map { it.firstOrNull { d -> d.id == id } }
            override suspend fun getDevice(id: Long): PairedDevice? = devFlow.value.firstOrNull { d -> d.id == id }
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
            override suspend fun getDesiredAcState(deviceId: Long) = acStates.value[deviceId]
            override suspend fun saveDesiredAcState(state: DesiredAcState) {
                acStates.value = acStates.value + (state.deviceId to state)
            }
        }
        val transport = RecordingIrTransport()
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(transport, workerDispatcher = testDispatcher),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3200, 9800)), 0x880834F) },
            clockMs = { 10_000L },
        )
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String = ""
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )
        val vm = AssistantViewModel(
            modelManager = ReadyModelController(LocalModelStatus.NotImported),
            aiEngine = aiEngine,
            speechController = IdleSpeechController(),
            deviceRepository = devRepo,
            toolExecutor = executor,
        )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        // 1. Direct command without local model executes IR and uses natural room-aware copy.
        vm.sendPrompt("matikan ac lg")
        advanceUntilIdle()
        assertEquals(1, transport.frames.size)
        val directReply = vm.uiState.value.messages.last()
        assertFalse(directReply.text.contains("Local AI model is not imported yet"))
        assertEquals("DISPATCHED", directReply.toolResults.firstOrNull()?.status)

        // 2. regenerateLast() without a loaded LLM must NOT emit a missing-model error bubble.
        val countBeforeRegen = vm.uiState.value.messages.size
        vm.regenerateLast()
        advanceUntilIdle()
        assertEquals(countBeforeRegen, vm.uiState.value.messages.size)
        assertEquals(1, transport.frames.size)

        // 3. Consecutive open-ended questions without LLM must not stack duplicate missing-model bubbles.
        vm.sendPrompt("jelaskan cuaca hari ini")
        advanceUntilIdle()
        val botMessagesAfterFirstOpen = vm.uiState.value.messages.count { !it.fromUser }
        vm.sendPrompt("rekomendasi suhu tidur")
        advanceUntilIdle()
        val botMessagesAfterSecondOpen = vm.uiState.value.messages.count { !it.fromUser }
        assertEquals(botMessagesAfterFirstOpen, botMessagesAfterSecondOpen)
        job.cancel()
    }

    @Test
    fun `voice capture uses persisted active language allows repeated phrases and accepts system voice transcript`() = runTest(testDispatcher) {
        val startedLanguages = mutableListOf<AppLanguage>()
        val speechState = MutableStateFlow<SpeechState>(SpeechState.Idle)
        val fakeSpeech = object : SpeechSessionController {
            override val state: StateFlow<SpeechState> = speechState
            override fun isRecognizerAvailable(): Boolean = true
            override fun startListening(language: AppLanguage, preferOffline: Boolean) {
                startedLanguages += language
                speechState.value = SpeechState.Listening(language)
            }
            override fun stopListening() {}
            override fun cancel() {
                speechState.value = SpeechState.Idle
            }
            override fun clearErrorOrTranscript() {
                speechState.value = SpeechState.Idle
            }
            override fun release() {}
        }
        val prefs = com.remoteplus.core.database.AppPreferencesRepository.TestFactory.create()
        prefs.setLanguage(AppLanguage.ENGLISH)
        val devRepo = object : DeviceRepository {
            override fun observeDevices() = kotlinx.coroutines.flow.flowOf(emptyList<PairedDevice>())
            override fun observeDevice(id: Long) = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val executor = RemoteToolExecutor(
            repository = devRepo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport(), workerDispatcher = testDispatcher),
        )
        val aiEngine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String = ""
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )
        val vm = AssistantViewModel(
            modelManager = ReadyModelController(LocalModelStatus.NotImported),
            aiEngine = aiEngine,
            speechController = fakeSpeech,
            deviceRepository = devRepo,
            preferencesRepository = prefs,
            toolExecutor = executor,
        )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        // 1. Persisted ENGLISH language is passed to speechController even before manual toggle.
        assertEquals(AppLanguage.ENGLISH, vm.uiState.value.speechLanguage)
        vm.onStartVoiceCapture()
        assertEquals(listOf(AppLanguage.ENGLISH), startedLanguages)

        // 2. Identical voice phrase spoken across two captures populates draft both times.
        speechState.value = SpeechState.FinalTranscript("matikan ac lg", AppLanguage.ENGLISH)
        advanceUntilIdle()
        assertEquals("matikan ac lg", vm.uiState.value.inputDraft)

        vm.onDraftChange("")
        vm.onStartVoiceCapture()
        speechState.value = SpeechState.FinalTranscript("matikan ac lg", AppLanguage.ENGLISH)
        advanceUntilIdle()
        assertEquals("matikan ac lg", vm.uiState.value.inputDraft)

        // 3. Direct system voice activity result updates draft and clears prior errors cleanly.
        speechState.value = SpeechState.Error(com.remoteplus.core.speech.SpeechErrorReason.NO_MATCH, "No speech detected.")
        advanceUntilIdle()
        vm.onVoiceTranscriptReceived("nyalakan ac lg")
        advanceUntilIdle()
        assertEquals("nyalakan ac lg", vm.uiState.value.inputDraft)
        assertEquals(SpeechState.Idle, vm.uiState.value.speechState)
        job.cancel()
    }
}
