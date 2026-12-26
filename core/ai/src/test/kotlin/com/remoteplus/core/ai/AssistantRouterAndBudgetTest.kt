package com.remoteplus.core.ai

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantRouterAndBudgetTest {

    private class RecordingIrTransport : IrTransport {
        val frames = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities =
            IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))

        override fun transmit(frame: IrFrame) {
            frames += frame
        }
    }

    private class FakeDeviceRepo(initial: List<PairedDevice>) : DeviceRepository {
        private val devices = MutableStateFlow(initial)
        private val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val receipts = mutableListOf<CommandReceipt>()

        override fun observeDevices(): Flow<List<PairedDevice>> = devices
        override fun observeDevice(id: Long): Flow<PairedDevice?> = devices.map { list -> list.firstOrNull { it.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = devices.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult {
            devices.value = devices.value.filterNot { it.id == device.id } + device
            return SaveDeviceResult.Saved(device.id)
        }
        override suspend fun deleteDevice(id: Long): Boolean {
            devices.value = devices.value.filterNot { it.id == id }
            return true
        }
        override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = acStates.value[deviceId]
        override suspend fun saveDesiredAcState(state: DesiredAcState) {
            acStates.value = acStates.value + (state.deviceId to state)
        }
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
            receipts += receipt
        }
    }

    private class FakeSmartRepo(initialIot: List<SmartDevice>) : SmartHomeRepository {
        private val iotFlow = MutableStateFlow(initialIot)
        private val rulesFlow = MutableStateFlow<List<AutomationRule>>(emptyList())
        override fun observeIotDevices(): Flow<List<SmartDevice>> = iotFlow
        override suspend fun getIotDevice(id: Long): SmartDevice? = iotFlow.value.firstOrNull { it.id == id }
        override suspend fun saveAutomationRule(rule: AutomationRule): Long {
            val saved = if (rule.id == 0L) rule.copy(id = rulesFlow.value.size + 1L) else rule
            rulesFlow.value = rulesFlow.value + saved
            return saved.id
        }
        override suspend fun listAutomationRules(): List<AutomationRule> = rulesFlow.value
    }

    private fun testEncoder(protocol: AcProtocol, desired: DesiredAcState): NativeEncodeResult {
        val word = if (desired.ecoMode && desired.powerOn) {
            when (desired.ecoLevelPct) {
                60 -> 0x088C7E01L
                40 -> 0x088C8004L
                else -> 0x088C7D00L
            }
        } else {
            0x0880880EL
        }
        return NativeEncodeResult.Ready(
            frame = IrFrame(38_000, intArrayOf(3200, 9800, 500, 500)),
            packetWord = word.toInt(),
        )
    }

    @Test
    fun `scoped tool schemas enforce budget well below 2048 tokens across all buckets`() {
        val repo = FakeDeviceRepo(emptyList())
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport()),
        )
        val fullSchemaChars = executor.toolSchemasForBucket(null).sumOf { it.length }

        for (bucket in AssistantIntentBucket.entries) {
            val scoped = executor.toolSchemasForBucket(bucket)
            assertTrue("Bucket $bucket should have <= 7 tools", scoped.size <= 7)
            val estTokens = AssistantContextBudget.estimatePromptOverheadTokens(scoped)
            assertTrue(
                "Bucket $bucket overhead ($estTokens tokens) must stay below 650 tokens",
                estTokens < 650,
            )
            if (bucket == AssistantIntentBucket.GENERAL_CHAT) {
                assertTrue("GENERAL_CHAT uses zero tool schemas", scoped.isEmpty())
            } else {
                assertTrue(
                    "Bucket $bucket (${scoped.sumOf { it.length }} chars) must reduce size vs all ($fullSchemaChars chars)",
                    scoped.sumOf { it.length } < fullSchemaChars / 2,
                )
            }
        }
    }

    @Test
    fun `pre-flight history trimmer keeps input tokens within safe ceiling`() {
        val longTurns = (1..24).map { idx ->
            ChatContextTurn(
                fromUser = idx % 2 == 1,
                text = "Turn $idx checking status of Living Room AC and Smart Plug energy usage for today in detail.",
            )
        }
        val bounded = AssistantContextBudget.buildBoundedPrompt(
            userPrompt = "Kenapa konsumsi daya naik?",
            historyTurns = longTurns,
            systemAndToolsTokens = 380,
            maxInputTokens = 1024,
        )
        assertTrue(
            "Bounded prompt tokens (${bounded.estimatedTotalTokens}) must stay <= 1024",
            bounded.estimatedTotalTokens <= 1024,
        )
        assertTrue(bounded.formattedPrompt.contains("Kenapa konsumsi daya naik?"))
        assertTrue("Oldest turns trimmed", bounded.includedHistoryCount < longTurns.size)
    }

    @Test
    fun `LiteRtAiEngine retries with compressed context on Status Code 3 token overflow and records diagnostic`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeDeviceRepo(emptyList())
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport()),
        )
        var attempts = 0
        val recordedBuckets = mutableListOf<AssistantIntentBucket?>()
        val engine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(
                        modelPath: String,
                        cacheDir: String,
                        toolExecutor: RemoteToolExecutor,
                        onTool: (ToolExecutionResult) -> Unit,
                    ) {}

                    override fun prepareTurn(
                        bucket: AssistantIntentBucket,
                        allowTools: Boolean,
                        resetConversation: Boolean,
                    ) {
                        recordedBuckets += bucket
                    }

                    override fun sendPrompt(prompt: String): String {
                        attempts++
                        if (attempts == 1) {
                            throw IllegalStateException("FAILED_PRECONDITION: RET_CHECK failure input_tokens (2951) >= max_num_tokens (2048); Status Code: 3")
                        }
                        return "Daya hari ini normal."
                    }

                    override fun lastTokenCount(): Int = 412
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )
        engine.loadModel(ModelMetadata("gemma4", "gemma.litertlm", "/tmp/gemma.litertlm", 4096L, "sha", 1L))
        val outcome = engine.ask("Cek kenapa listrik naik?")
        assertTrue(outcome is AiTurnOutcome.Reply)
        assertEquals("Daya hari ini normal.", (outcome as AiTurnOutcome.Reply).text)
        assertEquals(2, attempts)
        val diag = engine.latestDiagnostic()
        assertNotNull(diag)
        assertTrue(diag!!.compressedRetryUsed)
        assertEquals(412, diag.actualTokenCount)
    }

    @Test
    fun `LiteRtAiEngine returns clean user error and stores technical overflow details when retry still overflows`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeDeviceRepo(emptyList())
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport()),
        )
        val engine = LiteRtAiEngine(
            cacheDir = "cache",
            toolExecutor = executor,
            sessionFactory = {
                object : LocalInferenceSession {
                    override fun initialize(modelPath: String, cacheDir: String, toolExecutor: RemoteToolExecutor, onTool: (ToolExecutionResult) -> Unit) {}
                    override fun sendPrompt(prompt: String): String {
                        throw IllegalStateException("FAILED_PRECONDITION: 2951 >= 2048")
                    }
                    override fun cancelActive() {}
                    override fun close() {}
                }
            },
            ioDispatcher = testDispatcher,
        )
        engine.loadModel(ModelMetadata("gemma4", "gemma.litertlm", "/tmp/gemma.litertlm", 4096L, "sha", 1L))
        val outcome = engine.ask("Halo")
        assertTrue(outcome is AiTurnOutcome.Failed)
        val failed = outcome as AiTurnOutcome.Failed
        assertFalse("Chat bubble must not leak raw stack numbers", failed.message.contains("2951 >= 2048"))
        val diag = engine.latestDiagnostic()
        assertTrue(diag?.lastErrorDetail?.contains("2951 >= 2048") == true)
    }

    @Test
    fun `bilingual router handles LG AC power temp and eco levels deterministically`() = runTest {
        val lgAc = PairedDevice(
            id = 1L,
            pairingId = "p1",
            profileId = "ac-lg-standard-28",
            brand = "LG",
            model = "Dual Inverter",
            name = "AC LG",
            room = "Kamar",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        val irTransport = RecordingIrTransport()
        val repo = FakeDeviceRepo(listOf(lgAc))
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport),
            encodeAcState = ::testEncoder,
        )
        val router = AssistantIntentRouter(executor = executor)

        val powerResult = router.tryHandle(
            prompt = "nyalakan ac lg",
            irDevices = listOf(lgAc),
            iotDevices = emptyList(),
            groups = emptyList(),
        )
        assertNotNull(powerResult)
        assertEquals("DISPATCHED", powerResult!!.toolResult.status)
        assertEquals("SENT_UNVERIFIED", powerResult.toolResult.receiptStatus)
        assertEquals("ir_remote:1", powerResult.toolResult.navigationRoute)
        assertEquals(true, repo.getDesiredAcState(1L)?.powerOn)

        val tempResult = router.tryHandle(
            prompt = "atur ac lg 22 derajat",
            irDevices = listOf(lgAc),
            iotDevices = emptyList(),
            groups = emptyList(),
        )
        assertNotNull(tempResult)
        assertEquals("SENT_UNVERIFIED", tempResult!!.toolResult.receiptStatus)
        assertEquals(22, repo.getDesiredAcState(1L)?.temperatureC)

        val ecoResult = router.tryHandle(
            prompt = "aktifkan hemat energi 60% ac lg",
            irDevices = listOf(lgAc),
            iotDevices = emptyList(),
            groups = emptyList(),
        )
        assertNotNull(ecoResult)
        assertEquals("SENT_UNVERIFIED", ecoResult!!.toolResult.receiptStatus)
        val saved = repo.getDesiredAcState(1L)
        assertTrue(saved?.ecoMode == true)
        assertEquals(60, saved?.ecoLevelPct)
        assertEquals(3, irTransport.frames.size)
    }

    @Test
    fun `bilingual schedule parser handles evening hour ambiguity and local date preview`() = runTest {
        val lamp = SmartDevice(
            id = 7L,
            homeId = 1L,
            externalId = "lamp-7",
            name = "Lampu Kamar",
            room = "Kamar",
            brand = "Tuya",
            model = "Bulb",
            category = DeviceCategory.SMART_BULB,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER),
        )
        val repo = FakeDeviceRepo(emptyList())
        val smartRepo = FakeSmartRepo(listOf(lamp))
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(RecordingIrTransport()),
            smartRepo = smartRepo,
        )
        val afternoon = ZonedDateTime.of(2026, 12, 1, 14, 0, 0, 0, ZoneId.of("Asia/Jakarta"))
        val router = AssistantIntentRouter(executor = executor, nowProvider = { afternoon })

        // Ambiguous time ("jam 7" without pagi/malam) asks clarification and saves nothing.
        val ambiguous = router.tryHandle(
            prompt = "nyalakan lampu jam 7",
            irDevices = emptyList(),
            iotDevices = listOf(lamp),
            groups = emptyList(),
        )
        assertNotNull(ambiguous)
        assertEquals("CLARIFICATION_REQUIRED", ambiguous!!.toolResult.status)
        assertEquals(2, ambiguous.toolResult.disambiguationOptions.size)
        assertTrue(smartRepo.listAutomationRules().isEmpty())

        // Explicit "jam 7 malam" creates schedule proposal preview for today 19:00 without saving yet.
        val proposal = router.tryHandle(
            prompt = "nyalakan lampu jam 7 malam",
            irDevices = emptyList(),
            iotDevices = listOf(lamp),
            groups = emptyList(),
        )
        assertNotNull(proposal)
        assertEquals("CONFIRMATION_REQUIRED", proposal!!.toolResult.status)
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString<AutomationProposalDto>(proposal.toolResult.proposalJson!!)
        assertEquals(19, dto.hour)
        assertEquals(0, dto.minute)
        assertEquals("POWER_ON", dto.action)
        assertTrue(dto.isOneTime)
        assertEquals("2026-12-01", dto.targetDateIso)
        assertTrue("Schedule must wait for explicit Simpan jadwal tap", smartRepo.listAutomationRules().isEmpty())
    }

    @Test
    fun `bilingual router enforces ambiguity child lock and out of range temperature guards`() = runTest {
        val ac1 = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "AC LG", "Kamar", 1L, category = DeviceCategory.AC)
        val ac2 = PairedDevice(2L, "p2", "ac-daikin-arc433", "Daikin", "ARC", "AC Daikin", "Tamu", 1L, category = DeviceCategory.AC)
        val lockedPlug = SmartDevice(
            id = 9L,
            homeId = 1L,
            externalId = "plug-9",
            name = "Pompa Air",
            room = "Halaman",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER),
            appChildLock = true,
        )
        var iotDispatched = 0
        val irTransport = RecordingIrTransport()
        val repo = FakeDeviceRepo(listOf(ac1, ac2))
        val smartRepo = FakeSmartRepo(listOf(lockedPlug))
        val uniDisp = UniversalDeviceDispatcher(
            smartRepo = smartRepo,
            deviceRepo = repo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = IrDispatcher(irTransport),
            energyEngine = EnergyEngine(smartRepo),
            transports = listOf(object : DeviceTransport {
                override val transportType = TransportType.TUYA_LAN
                override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> =
                    Result.success(SmartDeviceState(device.id, online = true, powerOn = false, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))

                override suspend fun execute(
                    device: SmartDevice,
                    command: UniversalCommand,
                    previousState: SmartDeviceState?,
                ): UniversalDispatchResult {
                    iotDispatched++
                    return UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "OK", device.universalId, device.name)
                }
            }),
        )
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport),
            smartRepo = smartRepo,
            universalDispatcher = uniDisp,
            encodeAcState = ::testEncoder,
        )
        val router = AssistantIntentRouter(executor = executor)

        val ambigAc = router.tryHandle("nyalakan ac", listOf(ac1, ac2), listOf(lockedPlug), emptyList())
        assertEquals("CLARIFICATION_REQUIRED", ambigAc?.toolResult?.status)
        assertEquals(0, irTransport.frames.size)

        val lockedResult = router.tryHandle("nyalakan pompa air", listOf(ac1, ac2), listOf(lockedPlug), emptyList())
        assertEquals("LOCKED", lockedResult?.toolResult?.statePill)
        assertEquals(0, iotDispatched)

        val invalidTemp = router.tryHandle("atur ac lg 5 derajat", listOf(ac1, ac2), listOf(lockedPlug), emptyList())
        assertEquals("INVALID_PARAMETERS", invalidTemp?.toolResult?.status)
        assertEquals(0, irTransport.frames.size)
    }

    @Test
    fun `router handles schedule list inspection and relative AC temperature stepping deterministically`() = runTest {
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "AC LG", "Kamar", 1L, category = DeviceCategory.AC)
        val repo = FakeDeviceRepo(listOf(lgAc))
        val smartRepo = FakeSmartRepo(emptyList())
        smartRepo.saveAutomationRule(
            AutomationRule(
                id = 9L,
                homeId = 1L,
                name = "Lampu Kamar · Nyalakan",
                ruleType = AutomationRuleType.SCHEDULE,
                hour = 19,
                minute = 0,
            ),
        )
        val irTransport = RecordingIrTransport()
        var clock = 1_000_000L
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport, clockMs = { clock }),
            smartRepo = smartRepo,
            encodeAcState = ::testEncoder,
            clockMs = { clock },
        )
        val router = AssistantIntentRouter(executor = executor)

        val schedList = router.tryHandle("daftar jadwal", listOf(lgAc), emptyList(), emptyList())
        assertEquals("OK", schedList?.toolResult?.status)
        assertEquals("smart", schedList?.toolResult?.navigationRoute)
        assertTrue(schedList?.replyText?.contains("Lampu Kamar") == true)

        val lower = router.tryHandle("turunkan suhu ac lg", listOf(lgAc), emptyList(), emptyList())
        assertEquals("DISPATCHED", lower?.toolResult?.status)
        assertEquals(23, repo.getDesiredAcState(1L)?.temperatureC)

        clock += 2_000L
        val raise = router.tryHandle("raise ac lg temperature", listOf(lgAc), emptyList(), emptyList())
        assertEquals("DISPATCHED", raise?.toolResult?.status)
        assertEquals(24, repo.getDesiredAcState(1L)?.temperatureC)
    }

    @Test
    fun `router handles reversed device name order colloquial verbs bare temp space-normalized room and action-aware replies`() = runTest {
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "LG AC", "bed room", 1L, category = DeviceCategory.AC)
        val irTransport = RecordingIrTransport()
        val repo = FakeDeviceRepo(listOf(lgAc))
        var clock = 10_000L
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport, clockMs = { clock }),
            encodeAcState = ::testEncoder,
            clockMs = { clock },
        )
        val router = AssistantIntentRouter(executor = executor)

        // Exact screenshot case: user device named "LG AC" in "bed room", typed "matikan ac lg" with EN header toggle (isIdPreferred = false).
        val offReversedEn = router.tryHandle(
            prompt = "matikan ac lg",
            irDevices = listOf(lgAc),
            iotDevices = emptyList(),
            groups = emptyList(),
            isIdPreferred = false,
        )
        assertNotNull(offReversedEn)
        assertEquals("DISPATCHED", offReversedEn!!.toolResult.status)
        assertEquals(false, repo.getDesiredAcState(1L)?.powerOn)
        assertTrue(offReversedEn.replyText.contains("Turning off LG AC"))
        assertTrue(offReversedEn.replyText.contains("bed room"))

        // Same command in Indonesian mode.
        clock += 2_000L
        val offId = router.tryHandle(
            prompt = "matiin ac",
            irDevices = listOf(lgAc),
            iotDevices = emptyList(),
            groups = emptyList(),
            isIdPreferred = true,
        )
        assertNotNull(offId)
        assertEquals(false, repo.getDesiredAcState(1L)?.powerOn)
        assertTrue(offId!!.replyText.contains("Mematikan LG AC"))
        assertTrue(offId.replyText.contains("bed room"))

        // Casual "nyalain ac lg" / "idupin ac" / "lg ac on" / "ac lg off".
        clock += 2_000L
        val casualOn = router.tryHandle("nyalain ac lg", listOf(lgAc), emptyList(), emptyList(), isIdPreferred = true)
        assertEquals(true, repo.getDesiredAcState(1L)?.powerOn)
        assertTrue(casualOn!!.replyText.contains("Menyalakan LG AC"))

        clock += 2_000L
        val shorthandOff = router.tryHandle("ac lg off", listOf(lgAc), emptyList(), emptyList(), isIdPreferred = false)
        assertEquals(false, repo.getDesiredAcState(1L)?.powerOn)
        assertTrue(shorthandOff!!.replyText.contains("Turning off LG AC"))

        clock += 2_000L
        val bareTemp = router.tryHandle("ac lg 22", listOf(lgAc), emptyList(), emptyList(), isIdPreferred = false)
        assertNotNull(bareTemp)
        assertEquals(22, repo.getDesiredAcState(1L)?.temperatureC)
        assertTrue(bareTemp!!.replyText.contains("22°C"))

        // Space-normalized room ("bedroom" matching "bed room").
        val otherRoomAc = PairedDevice(2L, "p2", "ac-daikin-arc433", "Daikin", "ARC", "AC Guest", "living room", 1L, category = DeviceCategory.AC)
        clock += 2_000L
        val roomMatched = router.tryHandle("turn off bedroom ac", listOf(lgAc, otherRoomAc), emptyList(), emptyList(), isIdPreferred = false)
        assertNotNull(roomMatched)
        assertEquals("ir_remote:1", roomMatched!!.toolResult.navigationRoute)
        assertTrue(roomMatched.replyText.contains("LG AC"))
    }

    @Test
    fun `router dispatches samsung ac bilingual power and off-to-on temp commands with extended power triggers`() = runTest {
        val samsungAc = PairedDevice(7L, "p7", "ac-samsung-ar09", "Samsung", "AR-Series", "AC Samsung", "Bedroom", 1L, category = DeviceCategory.AC)
        val irTransport = RecordingIrTransport()
        val repo = FakeDeviceRepo(listOf(samsungAc))
        var clock = 10_000L
        val recorded = mutableListOf<Pair<Boolean, AcCommandTrigger>>()
        val executor = RemoteToolExecutor(
            repository = repo,
            catalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            dispatcher = IrDispatcher(irTransport, clockMs = { clock }),
            encodeAcState = { proto, desired ->
                assertEquals(AcProtocol.SAMSUNG_AC, proto)
                recorded.add(desired.powerOn to desired.trigger)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(690, 17_844, 3_086, 8_864)), recorded.size)
            },
            clockMs = { clock },
        )
        val router = AssistantIntentRouter(executor = executor)

        val idOn = router.tryHandle("nyalakan ac samsung", listOf(samsungAc), emptyList(), emptyList(), isIdPreferred = true)
        assertEquals("DISPATCHED", idOn?.toolResult?.status)

        clock += 2_000L
        val idOff = router.tryHandle("matikan ac samsung", listOf(samsungAc), emptyList(), emptyList(), isIdPreferred = true)
        assertEquals("DISPATCHED", idOff?.toolResult?.status)

        clock += 2_000L
        val enOn = router.tryHandle("turn on Samsung AC", listOf(samsungAc), emptyList(), emptyList(), isIdPreferred = false)
        assertEquals("DISPATCHED", enOn?.toolResult?.status)

        // OFF -> set temperature must emit POWER_ON for Samsung AC so it actually turns on
        clock += 2_000L
        router.tryHandle("matikan ac samsung", listOf(samsungAc), emptyList(), emptyList(), isIdPreferred = true)
        clock += 2_000L
        val offToTemp = router.tryHandle("set Samsung AC to 22", listOf(samsungAc), emptyList(), emptyList(), isIdPreferred = false)
        assertEquals("DISPATCHED", offToTemp?.toolResult?.status)

        assertEquals(
            listOf(
                true to AcCommandTrigger.POWER_ON,
                false to AcCommandTrigger.POWER_OFF,
                true to AcCommandTrigger.POWER_ON,
                false to AcCommandTrigger.POWER_OFF,
                true to AcCommandTrigger.POWER_ON,
            ),
            recorded,
        )
        assertEquals(5, irTransport.frames.size)
    }
}
