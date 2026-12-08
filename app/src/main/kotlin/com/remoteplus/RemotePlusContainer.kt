package com.remoteplus

import android.content.Context
import com.remoteplus.core.ai.AssistantIntentRouter
import com.remoteplus.core.ai.LiteRtAiEngine
import com.remoteplus.core.ai.LocalOpenAiServerAiClient
import com.remoteplus.core.ai.RemoteToolExecutor
import com.remoteplus.core.ai.SafModelManager
import com.remoteplus.core.database.AiChatRepository
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SafWorkspaceManager
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.database.createAiChatRepository
import com.remoteplus.core.database.createDeviceRepository
import com.remoteplus.core.database.createSmartHomeRepository
import com.remoteplus.core.iot.adapters.EspHomeLanTransport
import com.remoteplus.core.iot.adapters.GoogleHomeBridgeTransport
import com.remoteplus.core.iot.adapters.HomeAssistantLocalTransport
import com.remoteplus.core.iot.adapters.KasaTapoLanTransport
import com.remoteplus.core.iot.adapters.MatterLocalTransport
import com.remoteplus.core.iot.adapters.MqttLocalTransport
import com.remoteplus.core.iot.adapters.ShellyLanTransport
import com.remoteplus.core.iot.adapters.SonoffDiyLanTransport
import com.remoteplus.core.iot.adapters.TasmotaOpenBekenTransport
import com.remoteplus.core.iot.adapters.TuyaCloudBridgeTransport
import com.remoteplus.core.iot.adapters.XiaomiMiotLanTransport
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogDatabase
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.iot.discovery.LanDiscoveryManager
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.security.AndroidKeystoreCredentialStore
import com.remoteplus.core.iot.security.CredentialStore
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.iot.tuya.TuyaLanTransport
import com.remoteplus.core.model.ExternalIrReceiverStatus
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.nativebridge.NativeBridge
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import com.remoteplus.core.remote.AndroidIrCapabilityProbe
import com.remoteplus.core.remote.AndroidIrTransport
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.ExternalIrReceiverProbe
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.UniversalDeviceCatalog
import com.remoteplus.core.speech.AndroidSpeechRecognizerAdapter
import kotlinx.coroutines.CoroutineScope

/** Single composition root wiring database, IR + IoT dispatchers, discovery, energy, automation, Keystore, local AI, and speech. */
class RemotePlusContainer(context: Context) {
    private val appContext = context.applicationContext
    private val capabilityProbe = AndroidIrCapabilityProbe(appContext)
    private val externalReceiverProbe = ExternalIrReceiverProbe(appContext)

    val repository: DeviceRepository by lazy {
        createDeviceRepository(appContext)
    }

    val smartHomeRepository: SmartHomeRepository by lazy {
        createSmartHomeRepository(appContext)
    }

    val preferencesRepository: AppPreferencesRepository by lazy {
        AppPreferencesRepository(appContext)
    }

    val aiChatRepository: AiChatRepository by lazy {
        createAiChatRepository(appContext)
    }

    val safWorkspaceManager: SafWorkspaceManager by lazy {
        SafWorkspaceManager(
            context = appContext,
            deviceRepository = repository,
            smartHomeRepository = smartHomeRepository,
            aiChatRepository = aiChatRepository,
            preferencesRepository = preferencesRepository,
        )
    }

    val credentialStore: CredentialStore by lazy {
        AndroidKeystoreCredentialStore(appContext)
    }

    val catalog: BundledTvCatalog by lazy {
        BundledTvCatalog(appContext)
    }

    val universalCatalog: UniversalDeviceCatalog by lazy {
        UniversalDeviceCatalog(appContext)
    }

    val unifiedIotCatalog: UnifiedIotCatalogRepository by lazy {
        UnifiedIotCatalogRepository(UnifiedIotCatalogDatabase(appContext))
    }

    val irDispatcher: IrDispatcher by lazy {
        IrDispatcher(
            transport = AndroidIrTransport(appContext),
            minInterFrameCooldownMs = RemoteTimeouts.IR_MIN_INTER_FRAME_COOLDOWN_MS,
            debounceWindowMs = RemoteTimeouts.IR_RAPID_TAP_DEBOUNCE_MS,
        )
    }

    val energyEngine: EnergyEngine by lazy {
        EnergyEngine(smartHomeRepository)
    }

    val tuyaLanTransport: TuyaLanTransport by lazy {
        TuyaLanTransport(credentialStore)
    }

    val mqttTransport: MqttLocalTransport by lazy {
        MqttLocalTransport(credentialStore)
    }

    val homeAssistantTransport: HomeAssistantLocalTransport by lazy {
        HomeAssistantLocalTransport(credentialStore)
    }

    val shellyTransport: ShellyLanTransport by lazy { ShellyLanTransport(credentialStore) }
    val tasmotaTransport: TasmotaOpenBekenTransport by lazy { TasmotaOpenBekenTransport(credentialStore) }
    val espHomeTransport: EspHomeLanTransport by lazy { EspHomeLanTransport() }
    val kasaTransport: KasaTapoLanTransport by lazy { KasaTapoLanTransport() }
    val sonoffDiyTransport: SonoffDiyLanTransport by lazy { SonoffDiyLanTransport() }
    val xiaomiMiotTransport: XiaomiMiotLanTransport by lazy { XiaomiMiotLanTransport(credentialStore) }
    val matterTransport: MatterLocalTransport by lazy { MatterLocalTransport(appContext) }
    val googleHomeTransport: GoogleHomeBridgeTransport by lazy { GoogleHomeBridgeTransport() }
    val tuyaCloudTransport: TuyaCloudBridgeTransport by lazy { TuyaCloudBridgeTransport(credentialStore) }

    val universalDispatcher: UniversalDeviceDispatcher by lazy {
        UniversalDeviceDispatcher(
            smartRepo = smartHomeRepository,
            deviceRepo = repository,
            irCatalog = universalCatalog,
            irDispatcher = irDispatcher,
            energyEngine = energyEngine,
            transports = listOf(
                tuyaLanTransport,
                mqttTransport,
                homeAssistantTransport,
                HomeAssistantLocalTransport(credentialStore, transportType = com.remoteplus.core.model.TransportType.HOME_ASSISTANT),
                shellyTransport,
                tasmotaTransport,
                espHomeTransport,
                kasaTransport,
                sonoffDiyTransport,
                xiaomiMiotTransport,
                matterTransport,
                googleHomeTransport,
                tuyaCloudTransport,
            ),
        )
    }

    val automationEngine: AutomationEngine by lazy {
        AutomationEngine(smartHomeRepository, universalDispatcher)
    }

    val automationScheduler: AutomationScheduler by lazy {
        AutomationScheduler(appContext)
    }

    val lanDiscoveryManager: LanDiscoveryManager by lazy {
        LanDiscoveryManager(appContext)
    }

    val modelManager: SafModelManager by lazy {
        SafModelManager(appContext, repository, safWorkspaceManager)
    }

    val toolExecutor: RemoteToolExecutor by lazy {
        RemoteToolExecutor(
            repository = repository,
            catalog = universalCatalog,
            dispatcher = irDispatcher,
            smartRepo = smartHomeRepository,
            universalDispatcher = universalDispatcher,
            energyEngine = energyEngine,
            automationEngine = automationEngine,
            preferencesRepo = preferencesRepository,
        )
    }

    val aiEngine: LiteRtAiEngine by lazy {
        LiteRtAiEngine(
            cacheDir = appContext.cacheDir.absolutePath,
            toolExecutor = toolExecutor,
        )
    }

    val localOpenAiClient: LocalOpenAiServerAiClient by lazy {
        LocalOpenAiServerAiClient(toolExecutor)
    }

    val intentRouter: AssistantIntentRouter by lazy {
        AssistantIntentRouter(toolExecutor)
    }

    fun applicationContext(): Context = appContext

    fun createSpeechController(scope: CoroutineScope): AndroidSpeechRecognizerAdapter =
        AndroidSpeechRecognizerAdapter(appContext, scope)

    fun detectInfrared(): IrCapabilities = capabilityProbe.detect()

    fun detectExternalIrReceiver(): ExternalIrReceiverStatus = externalReceiverProbe.probe()

    fun checkNativeBridge(): NativeBridgeStatus = NativeBridge.check()

    companion object {
        @Volatile
        private var instance: RemotePlusContainer? = null

        fun getInstance(context: Context): RemotePlusContainer {
            return instance ?: synchronized(this) {
                instance ?: RemotePlusContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
