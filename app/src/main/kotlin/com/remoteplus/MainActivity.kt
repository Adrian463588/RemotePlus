package com.remoteplus

import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.remoteplus.core.database.UserPreferences
import com.remoteplus.core.designsystem.RemotePlusMotion
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.feature.assistant.AssistantRoute
import com.remoteplus.feature.assistant.AssistantViewModel
import com.remoteplus.feature.automation.AutomationEditorRoute
import com.remoteplus.feature.automation.AutomationEditorViewModel
import com.remoteplus.feature.automation.SceneEditorRoute
import com.remoteplus.feature.automation.SmartHubRoute
import com.remoteplus.feature.automation.SmartHubViewModel
import com.remoteplus.feature.devices.AddDeviceMode
import com.remoteplus.feature.devices.AddDeviceRoute
import com.remoteplus.feature.devices.AddDeviceViewModel
import com.remoteplus.feature.devices.DevicesHomeRoute
import com.remoteplus.feature.devices.DevicesHomeViewModel
import com.remoteplus.feature.devices.ManualIrLabRoute
import com.remoteplus.feature.devices.ManualIrLabViewModel
import com.remoteplus.feature.devices.PairDeviceRoute
import com.remoteplus.feature.devices.PairDeviceViewModel
import com.remoteplus.feature.energy.EnergyDashboardRoute
import com.remoteplus.feature.energy.EnergyDashboardViewModel
import com.remoteplus.feature.energy.SmartPlugDetailRoute
import com.remoteplus.feature.energy.SmartPlugDetailViewModel
import com.remoteplus.feature.remote.AcRemoteRoute
import com.remoteplus.feature.remote.AcRemoteViewModel
import com.remoteplus.feature.remote.DeviceGroupDetailRoute
import com.remoteplus.feature.remote.DeviceGroupDetailViewModel
import com.remoteplus.feature.remote.SmartBulbRemoteRoute
import com.remoteplus.feature.remote.SmartBulbRemoteViewModel
import com.remoteplus.feature.remote.TvRemoteRoute
import com.remoteplus.feature.remote.TvRemoteViewModel
import com.remoteplus.feature.remote.UniversalIotControlRoute
import com.remoteplus.feature.remote.UniversalIotControlViewModel
import com.remoteplus.feature.settings.StorageOnboardingRoute
import com.remoteplus.feature.settings.ToolsSettingsRoute
import com.remoteplus.feature.settings.ToolsSettingsViewModel
import java.util.Locale

private object RemoteRoutes {
    const val STORAGE_ONBOARDING = "storage_onboarding"
    const val DEVICES = "devices"
    const val ENERGY = "energy"
    const val SMART = "smart"
    const val ASSISTANT = "assistant"
    const val SETTINGS = "settings"

    const val ADD = "add?mode={mode}"
    const val IR_LAB = "ir_lab"
    const val PAIR = "pair/{profileId}"
    const val REMOTE = "remote/{deviceId}"
    const val IOT_PLUG = "iot_plug/{deviceId}"
    const val IOT_BULB = "iot_bulb/{deviceId}"
    const val IOT_UNIVERSAL = "iot_universal/{deviceId}"
    const val GROUP = "group/{groupId}"
    const val AUTOMATION_EDIT = "automation_edit?id={id}&target={target}&template={template}"
    const val SCENE_EDIT = "scene_edit?id={id}"

    fun add(mode: String? = null): String =
        if (mode.isNullOrBlank()) "add" else "add?mode=${Uri.encode(mode)}"
    fun pair(profileId: String) = "pair/${Uri.encode(profileId)}"
    fun remote(deviceId: Long) = "remote/$deviceId"
    fun iotPlug(deviceId: Long) = "iot_plug/$deviceId"
    fun iotBulb(deviceId: Long) = "iot_bulb/$deviceId"
    fun iotUniversal(deviceId: Long) = "iot_universal/$deviceId"
    fun group(groupId: Long) = "group/$groupId"
    fun automationEdit(id: Long? = null, target: String? = null, template: String? = null): String {
        val idPart = id?.toString() ?: ""
        val targetPart = target?.let { Uri.encode(it) } ?: ""
        val templatePart = template?.let { Uri.encode(it) } ?: ""
        return "automation_edit?id=$idPart&target=$targetPart&template=$templatePart"
    }

    fun sceneEdit(id: Long? = null): String = "scene_edit?id=${id?.toString() ?: ""}"
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = RemotePlusContainer.getInstance(applicationContext)
        val lockCoordinator = AppLockCoordinator(this, container.preferencesRepository)
        setContent {
            val prefsState by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val prefs = prefsState ?: UserPreferences()
            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val localizedContext = remember(prefs.language, baseContext) {
                val locale = Locale.forLanguageTag(prefs.language.tag)
                val updated = Configuration(baseConfig).apply { setLocale(locale) }
                val res = baseContext.createConfigurationContext(updated).resources
                object : ContextWrapper(baseContext) {
                    override fun getResources(): Resources = res
                }
            }
            val darkTheme = when (prefs.theme) {
                AppThemePreference.SYSTEM -> isSystemInDarkTheme()
                AppThemePreference.PAPER_LIGHT -> false
                AppThemePreference.SLATE_DARK -> true
            }
            CompositionLocalProvider(LocalContext provides localizedContext) {
                RemotePlusTheme(darkTheme = darkTheme) {
                    val loadedPrefs = prefsState
                    if (loadedPrefs != null) {
                        val startRoute = remember(loadedPrefs.storageOnboardingCompleted) {
                            if (loadedPrefs.storageOnboardingCompleted) {
                                RemoteRoutes.DEVICES
                            } else {
                                RemoteRoutes.STORAGE_ONBOARDING
                            }
                        }
                        RemotePlusNavHost(
                            container = container,
                            lockCoordinator = lockCoordinator,
                            prefs = loadedPrefs,
                            initialStartDestination = startRoute,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemotePlusNavHost(
    container: RemotePlusContainer,
    lockCoordinator: AppLockCoordinator? = null,
    prefs: UserPreferences = UserPreferences(),
    initialStartDestination: String = RemoteRoutes.DEVICES,
) {
    val navController = rememberNavController()
    val sharedContainer = remember(container) { container }
    LaunchedEffect(sharedContainer) {
        sharedContainer.safWorkspaceManager.startAutoSyncObserver()
        sharedContainer.safWorkspaceManager.restoreNow()
        sharedContainer.modelManager.refreshFromStorage()
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var pendingPinPrompt by remember { mutableStateOf<PendingPinPrompt?>(null) }

    val onRequestAuth: (String, () -> Unit) -> Unit = { reason, onVerified ->
        val coord = lockCoordinator
        if (coord != null) {
            coord.requestAuth(
                reason = reason,
                onShowPinDialog = { pendingPinPrompt = it },
                onVerified = onVerified,
            )
        } else {
            pendingPinPrompt = PendingPinPrompt(reason, onVerified)
        }
    }

    val topLevelRoutes = setOf(
        RemoteRoutes.DEVICES,
        RemoteRoutes.ENERGY,
        RemoteRoutes.SMART,
        RemoteRoutes.ASSISTANT,
        RemoteRoutes.SETTINGS,
    )

    val reducedMotion = RemotePlusMotion.isReducedMotionEnabled()

    Scaffold(
        bottomBar = {
            if (currentRoute in topLevelRoutes) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        fun navigateTop(route: String) {
                            navController.navigate(route) {
                                popUpTo(RemoteRoutes.DEVICES) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }

                        NavigationBarItem(
                            selected = currentRoute == RemoteRoutes.DEVICES,
                            onClick = { navigateTop(RemoteRoutes.DEVICES) },
                            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                            label = { Text("Home", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == RemoteRoutes.ENERGY,
                            onClick = { navigateTop(RemoteRoutes.ENERGY) },
                            icon = { Icon(Icons.Filled.Bolt, contentDescription = null) },
                            label = { Text("Energy", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == RemoteRoutes.SMART,
                            onClick = { navigateTop(RemoteRoutes.SMART) },
                            icon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                            label = { Text("Smart", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == RemoteRoutes.ASSISTANT,
                            onClick = { navigateTop(RemoteRoutes.ASSISTANT) },
                            icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                            label = { Text("AI", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = currentRoute == RemoteRoutes.SETTINGS,
                            onClick = { navigateTop(RemoteRoutes.SETTINGS) },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            label = { Text("Settings", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        },
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .consumeWindowInsets(scaffoldPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = initialStartDestination,
                enterTransition = {
                    if (reducedMotion) EnterTransition.None else fadeIn(tween(RemotePlusMotion.standardMs))
                },
                exitTransition = {
                    if (reducedMotion) ExitTransition.None else fadeOut(tween(RemotePlusMotion.fastMs))
                },
                popEnterTransition = {
                    if (reducedMotion) EnterTransition.None else fadeIn(tween(RemotePlusMotion.standardMs))
                },
                popExitTransition = {
                    if (reducedMotion) ExitTransition.None else fadeOut(tween(RemotePlusMotion.fastMs))
                },
            ) {
                composable(RemoteRoutes.STORAGE_ONBOARDING) {
                    StorageOnboardingRoute(
                        safWorkspaceManager = sharedContainer.safWorkspaceManager,
                        preferencesRepository = sharedContainer.preferencesRepository,
                        onRefreshModelStorage = { sharedContainer.modelManager.refreshFromStorage() },
                        onCompleted = {
                            navController.navigate(RemoteRoutes.DEVICES) {
                                popUpTo(RemoteRoutes.STORAGE_ONBOARDING) { inclusive = true }
                            }
                        },
                    )
                }

                composable(RemoteRoutes.DEVICES) { backEntry ->
                    val viewModel: DevicesHomeViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                DevicesHomeViewModel(
                                    detectInfrared = sharedContainer::detectInfrared,
                                    checkNativeBridge = sharedContainer::checkNativeBridge,
                                    repository = sharedContainer.repository,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    preferencesRepo = sharedContainer.preferencesRepository,
                                    universalDispatcher = sharedContainer.universalDispatcher,
                                    energyEngine = sharedContainer.energyEngine,
                                    automationEngine = sharedContainer.automationEngine,
                                )
                            }
                        },
                    )
                    val shouldResetOnSave by backEntry.savedStateHandle
                        .getStateFlow("clear_filters_on_save", false)
                        .collectAsStateWithLifecycle()
                    LaunchedEffect(shouldResetOnSave) {
                        if (shouldResetOnSave) {
                            viewModel.onDeviceSaved()
                            backEntry.savedStateHandle["clear_filters_on_save"] = false
                        }
                    }
                    DevicesHomeRoute(
                        viewModel = viewModel,
                        onAddDevice = { navController.navigate(RemoteRoutes.add()) },
                        onOpenRemote = { deviceId -> navController.navigate(RemoteRoutes.remote(deviceId)) },
                        onOpenSmartPlug = { deviceId -> navController.navigate(RemoteRoutes.iotPlug(deviceId)) },
                        onOpenSmartBulb = { deviceId -> navController.navigate(RemoteRoutes.iotBulb(deviceId)) },
                        onOpenUniversalIot = { deviceId -> navController.navigate(RemoteRoutes.iotUniversal(deviceId)) },
                        onOpenGroup = { groupId -> navController.navigate(RemoteRoutes.group(groupId)) },
                        onOpenEnergy = { navController.navigate(RemoteRoutes.ENERGY) { launchSingleTop = true } },
                        onOpenSmart = { navController.navigate(RemoteRoutes.SMART) { launchSingleTop = true } },
                        onOpenSettings = { navController.navigate(RemoteRoutes.SETTINGS) { launchSingleTop = true } },
                        onCreateAutomation = { navController.navigate(RemoteRoutes.automationEdit()) },
                        onCreateTapToRun = { navController.navigate(RemoteRoutes.sceneEdit()) },
                        onScanQrCode = { navController.navigate(RemoteRoutes.add(AddDeviceMode.SCAN_QR.name)) },
                        onOpenAssistant = { navController.navigate(RemoteRoutes.ASSISTANT) { launchSingleTop = true } },
                        onRequestAuth = onRequestAuth,
                    )
                }

                composable(RemoteRoutes.ENERGY) {
                    val viewModel: EnergyDashboardViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                EnergyDashboardViewModel(
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    preferencesRepo = sharedContainer.preferencesRepository,
                                    energyEngine = sharedContainer.energyEngine,
                                    dispatcher = sharedContainer.universalDispatcher,
                                )
                            }
                        },
                    )
                    EnergyDashboardRoute(
                        viewModel = viewModel,
                        onOpenDevice = { deviceId -> navController.navigate(RemoteRoutes.iotPlug(deviceId)) },
                        onOpenSettings = { navController.navigate(RemoteRoutes.SETTINGS) { launchSingleTop = true } },
                    )
                }

                composable(RemoteRoutes.SMART) {
                    val viewModel: SmartHubViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                SmartHubViewModel(
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    automationEngine = sharedContainer.automationEngine,
                                    scheduler = sharedContainer.automationScheduler,
                                )
                            }
                        },
                    )
                    SmartHubRoute(
                        viewModel = viewModel,
                        onCreateAutomation = { navController.navigate(RemoteRoutes.automationEdit()) },
                        onEditAutomation = { id -> navController.navigate(RemoteRoutes.automationEdit(id = id)) },
                        onCreateScene = { navController.navigate(RemoteRoutes.sceneEdit()) },
                        onEditScene = { id -> navController.navigate(RemoteRoutes.sceneEdit(id = id)) },
                        onApplyTemplate = { key -> navController.navigate(RemoteRoutes.automationEdit(template = key)) },
                    )
                }

                composable(RemoteRoutes.ASSISTANT) {
                    val coroutineScope = rememberCoroutineScope()
                    val viewModel: AssistantViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                AssistantViewModel(
                                    modelManager = sharedContainer.modelManager,
                                    aiEngine = sharedContainer.aiEngine,
                                    speechController = sharedContainer.createSpeechController(coroutineScope),
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    scheduler = sharedContainer.automationScheduler,
                                    deviceRepository = sharedContainer.repository,
                                    aiChatRepository = sharedContainer.aiChatRepository,
                                    preferencesRepository = sharedContainer.preferencesRepository,
                                    localOpenAiClient = sharedContainer.localOpenAiClient,
                                    appContext = sharedContainer.applicationContext(),
                                    toolExecutor = sharedContainer.toolExecutor,
                                )
                            }
                        },
                    )
                    AssistantRoute(
                        viewModel = viewModel,
                        onNavigateRoute = { routeKey ->
                            when {
                                routeKey == "ir_lab" -> navController.navigate(RemoteRoutes.IR_LAB)
                                routeKey == "add_device" -> navController.navigate(RemoteRoutes.add())
                                routeKey == "smart" -> navController.navigate(RemoteRoutes.SMART) {
                                    popUpTo(RemoteRoutes.DEVICES) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                                routeKey == "settings" -> navController.navigate(RemoteRoutes.SETTINGS) { launchSingleTop = true }
                                routeKey.startsWith("ir_remote:") -> routeKey.removePrefix("ir_remote:").toLongOrNull()?.let { id ->
                                    navController.navigate(RemoteRoutes.remote(id))
                                }
                                routeKey.startsWith("iot_plug:") -> routeKey.removePrefix("iot_plug:").toLongOrNull()?.let { id ->
                                    navController.navigate(RemoteRoutes.iotPlug(id))
                                }
                                routeKey.startsWith("iot_bulb:") -> routeKey.removePrefix("iot_bulb:").toLongOrNull()?.let { id ->
                                    navController.navigate(RemoteRoutes.iotBulb(id))
                                }
                                routeKey.startsWith("iot_universal:") -> routeKey.removePrefix("iot_universal:").toLongOrNull()?.let { id ->
                                    navController.navigate(RemoteRoutes.iotUniversal(id))
                                }
                                routeKey.startsWith("group:") -> routeKey.removePrefix("group:").toLongOrNull()?.let { id ->
                                    navController.navigate(RemoteRoutes.group(id))
                                }
                            }
                        },
                    )
                }

                composable(RemoteRoutes.SETTINGS) {
                    val viewModel: ToolsSettingsViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                ToolsSettingsViewModel(
                                    repository = sharedContainer.repository,
                                    preferencesRepository = sharedContainer.preferencesRepository,
                                    modelManager = sharedContainer.modelManager,
                                    aiEngine = sharedContainer.aiEngine,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    scheduler = sharedContainer.automationScheduler,
                                    workspaceManager = sharedContainer.safWorkspaceManager,
                                    universalCatalog = sharedContainer.universalCatalog,
                                    unifiedIotCatalog = sharedContainer.unifiedIotCatalog,
                                    detectInfrared = sharedContainer::detectInfrared,
                                    checkNativeBridge = sharedContainer::checkNativeBridge,
                                    appContext = sharedContainer.applicationContext(),
                                    localOpenAiClient = sharedContainer.localOpenAiClient,
                                )
                            }
                        },
                    )
                    ToolsSettingsRoute(
                        viewModel = viewModel,
                        onOpenManualIrLab = { navController.navigate(RemoteRoutes.IR_LAB) },
                    )
                }

                composable(RemoteRoutes.IR_LAB) {
                    val viewModel: ManualIrLabViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                ManualIrLabViewModel(
                                    catalog = sharedContainer.universalCatalog,
                                    dispatcher = sharedContainer.irDispatcher,
                                    repository = sharedContainer.repository,
                                    probeCapabilities = sharedContainer::detectInfrared,
                                    probeExternalReceiver = sharedContainer::detectExternalIrReceiver,
                                )
                            }
                        },
                    )
                    ManualIrLabRoute(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = RemoteRoutes.ADD,
                    arguments = listOf(
                        navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = "" },
                    ),
                ) { backStackEntry ->
                    val modeArg = backStackEntry.arguments?.getString("mode")
                    val parsedMode = AddDeviceMode.entries.firstOrNull { it.name == modeArg } ?: AddDeviceMode.INFRARED
                    val viewModel: AddDeviceViewModel = viewModel(
                        key = "add-${modeArg.orEmpty()}",
                        factory = viewModelFactory {
                            initializer {
                                AddDeviceViewModel(
                                    catalog = sharedContainer.catalog,
                                    universalCatalog = sharedContainer.universalCatalog,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    credentialStore = sharedContainer.credentialStore,
                                    lanDiscovery = sharedContainer.lanDiscoveryManager,
                                    universalDispatcher = sharedContainer.universalDispatcher,
                                    initialMode = parsedMode,
                                    unifiedIotCatalog = sharedContainer.unifiedIotCatalog,
                                    deviceRepository = sharedContainer.repository,
                                )
                            }
                        },
                    )
                    AddDeviceRoute(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onProfileReady = { profileId -> navController.navigate(RemoteRoutes.pair(profileId)) },
                        onOpenManualIrLab = { navController.navigate(RemoteRoutes.IR_LAB) },
                    )
                }

                composable(
                    route = RemoteRoutes.PAIR,
                    arguments = listOf(navArgument("profileId") { type = NavType.StringType }),
                ) { backStackEntry ->
                    val profileId = backStackEntry.arguments?.getString("profileId").orEmpty()
                    val viewModel: PairDeviceViewModel = viewModel(
                        key = "pair-$profileId",
                        factory = viewModelFactory {
                            initializer {
                                PairDeviceViewModel(
                                    profileId = profileId,
                                    catalog = sharedContainer.catalog,
                                    dispatcher = sharedContainer.irDispatcher,
                                    repository = sharedContainer.repository,
                                    probeCapabilities = sharedContainer::detectInfrared,
                                    universalCatalog = sharedContainer.universalCatalog,
                                )
                            }
                        },
                    )
                    PairDeviceRoute(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onSaved = { _ ->
                            runCatching {
                                navController.getBackStackEntry(RemoteRoutes.DEVICES)
                                    .savedStateHandle["clear_filters_on_save"] = true
                            }
                            sharedContainer.safWorkspaceManager.scheduleSync()
                            navController.popBackStack(RemoteRoutes.DEVICES, inclusive = false)
                        },
                        onOpenManualIrLab = { navController.navigate(RemoteRoutes.IR_LAB) },
                    )
                }

                composable(
                    route = RemoteRoutes.REMOTE,
                    arguments = listOf(navArgument("deviceId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val deviceId = backStackEntry.arguments?.getLong("deviceId") ?: -1L
                    var deviceCategory by remember(deviceId) { mutableStateOf<DeviceCategory?>(null) }
                    LaunchedEffect(deviceId) {
                        deviceCategory = sharedContainer.repository.getDevice(deviceId)?.category ?: DeviceCategory.TV
                    }
                    when (deviceCategory) {
                        null -> LinearProgressIndicator()
                        DeviceCategory.AC -> {
                            val acVm: AcRemoteViewModel = viewModel(
                                key = "ac-remote-$deviceId",
                                factory = viewModelFactory {
                                    initializer {
                                        AcRemoteViewModel(
                                            deviceId = deviceId,
                                            repository = sharedContainer.repository,
                                            dispatcher = sharedContainer.irDispatcher,
                                        )
                                    }
                                },
                            )
                            AcRemoteRoute(
                                viewModel = acVm,
                                onBack = { navController.popBackStack() },
                                onOpenAssistant = {
                                    navController.navigate(RemoteRoutes.ASSISTANT) { launchSingleTop = true }
                                },
                                onDeleted = { navController.popBackStack() },
                            )
                        }
                        else -> {
                            val tvVm: TvRemoteViewModel = viewModel(
                                key = "remote-$deviceId",
                                factory = viewModelFactory {
                                    initializer {
                                        TvRemoteViewModel(
                                            deviceId = deviceId,
                                            repository = sharedContainer.repository,
                                            catalog = sharedContainer.catalog,
                                            dispatcher = sharedContainer.irDispatcher,
                                            universalCatalog = sharedContainer.universalCatalog,
                                        )
                                    }
                                },
                            )
                            TvRemoteRoute(
                                viewModel = tvVm,
                                onBack = { navController.popBackStack() },
                                onDeleted = { navController.popBackStack() },
                            )
                        }
                    }
                }

                composable(
                    route = RemoteRoutes.IOT_PLUG,
                    arguments = listOf(navArgument("deviceId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val deviceId = backStackEntry.arguments?.getLong("deviceId") ?: -1L
                    val vm: SmartPlugDetailViewModel = viewModel(
                        key = "iot-plug-$deviceId",
                        factory = viewModelFactory {
                            initializer {
                                SmartPlugDetailViewModel(
                                    deviceId = deviceId,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    preferencesRepo = sharedContainer.preferencesRepository,
                                    dispatcher = sharedContainer.universalDispatcher,
                                    energyEngine = sharedContainer.energyEngine,
                                    scheduler = sharedContainer.automationScheduler,
                                )
                            }
                        },
                    )
                    SmartPlugDetailRoute(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onRequestAuth = onRequestAuth,
                        onOpenAutomationEditor = { targetId ->
                            navController.navigate(RemoteRoutes.automationEdit(target = targetId))
                        },
                    )
                }

                composable(
                    route = RemoteRoutes.IOT_BULB,
                    arguments = listOf(navArgument("deviceId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val deviceId = backStackEntry.arguments?.getLong("deviceId") ?: -1L
                    val vm: SmartBulbRemoteViewModel = viewModel(
                        key = "iot-bulb-$deviceId",
                        factory = viewModelFactory {
                            initializer {
                                SmartBulbRemoteViewModel(
                                    deviceId = deviceId,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    dispatcher = sharedContainer.universalDispatcher,
                                )
                            }
                        },
                    )
                    SmartBulbRemoteRoute(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onRequestAuth = onRequestAuth,
                    )
                }

                composable(
                    route = RemoteRoutes.IOT_UNIVERSAL,
                    arguments = listOf(navArgument("deviceId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val deviceId = backStackEntry.arguments?.getLong("deviceId") ?: -1L
                    val vm: UniversalIotControlViewModel = viewModel(
                        key = "iot-universal-$deviceId",
                        factory = viewModelFactory {
                            initializer {
                                UniversalIotControlViewModel(
                                    deviceId = deviceId,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    dispatcher = sharedContainer.universalDispatcher,
                                )
                            }
                        },
                    )
                    UniversalIotControlRoute(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onRequestAuth = onRequestAuth,
                    )
                }

                composable(
                    route = RemoteRoutes.GROUP,
                    arguments = listOf(navArgument("groupId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val groupId = backStackEntry.arguments?.getLong("groupId") ?: -1L
                    val vm: DeviceGroupDetailViewModel = viewModel(
                        key = "group-$groupId",
                        factory = viewModelFactory {
                            initializer {
                                DeviceGroupDetailViewModel(
                                    groupId = groupId,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    deviceRepo = sharedContainer.repository,
                                    dispatcher = sharedContainer.universalDispatcher,
                                )
                            }
                        },
                    )
                    DeviceGroupDetailRoute(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenAutomationEditor = { targetId ->
                            navController.navigate(RemoteRoutes.automationEdit(target = targetId))
                        },
                    )
                }

                composable(
                    route = RemoteRoutes.AUTOMATION_EDIT,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = "" },
                        navArgument("target") { type = NavType.StringType; nullable = true; defaultValue = "" },
                        navArgument("template") { type = NavType.StringType; nullable = true; defaultValue = "" },
                    ),
                ) { backStackEntry ->
                    val editId = backStackEntry.arguments?.getString("id")?.toLongOrNull()
                    val target = backStackEntry.arguments?.getString("target")?.takeIf { it.isNotBlank() }
                    val template = backStackEntry.arguments?.getString("template")?.takeIf { it.isNotBlank() }
                    val vm: AutomationEditorViewModel = viewModel(
                        key = "auto-edit-$editId-$target-$template",
                        factory = viewModelFactory {
                            initializer {
                                AutomationEditorViewModel(
                                    editId = editId,
                                    isSceneMode = false,
                                    preselectedTargetId = target,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    deviceRepo = sharedContainer.repository,
                                    scheduler = sharedContainer.automationScheduler,
                                    templateKey = template,
                                    automationEngine = sharedContainer.automationEngine,
                                )
                            }
                        },
                    )
                    AutomationEditorRoute(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(
                    route = RemoteRoutes.SCENE_EDIT,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = "" },
                    ),
                ) { backStackEntry ->
                    val editId = backStackEntry.arguments?.getString("id")?.toLongOrNull()
                    val vm: AutomationEditorViewModel = viewModel(
                        key = "scene-edit-$editId",
                        factory = viewModelFactory {
                            initializer {
                                AutomationEditorViewModel(
                                    editId = editId,
                                    isSceneMode = true,
                                    preselectedTargetId = null,
                                    smartRepo = sharedContainer.smartHomeRepository,
                                    deviceRepo = sharedContainer.repository,
                                    scheduler = sharedContainer.automationScheduler,
                                )
                            }
                        },
                    )
                    SceneEditorRoute(viewModel = vm, onBack = { navController.popBackStack() })
                }
            }
        }
    }

    ChildLockPinDialog(
        prompt = pendingPinPrompt,
        preferencesRepo = sharedContainer.preferencesRepository,
        hasPinConfigured = prefs.appLockPinConfigured,
        onDismiss = { pendingPinPrompt = null },
    )
}
