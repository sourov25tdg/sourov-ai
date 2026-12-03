package com.example

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.DeviceResourceChecker
import com.example.ai.LlamatikLlmEngine
import com.example.ai.LocalModelFileImporter
import com.example.ai.ModelDownloadManager
import com.example.ai.OkHttpDkJarvisServerClient
import com.example.ai.OkHttpRemoteAiClient
import com.example.data.AiInferenceRouter
import com.example.data.AiMode
import com.example.data.DataStoreSettingsRepository
import com.example.data.local.AppDatabase
import com.example.data.local.RoomChatHistoryRepository
import com.example.data.local.RoomLocalModelRepository
import com.example.security.AndroidKeystoreApiKeyStore
import com.example.studio.OkHttpExecutionSandboxClient
import com.example.studio.SandboxConnectionStatus
import com.example.studio.StudioViewModel
import com.example.studio.WorkspaceManager
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisGlassBottomBar
import com.example.ui.components.JarvisGlassDrawerContent
import com.example.ui.components.JarvisGlassNavRail
import com.example.ui.components.JarvisNavSection
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DeveloperStudioScreen
import com.example.ui.screens.DkJarvisServerScreen
import com.example.ui.screens.DownloadModelsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ServerManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.JarvisThemeTokens
import com.example.ui.theme.ThemeMode
import com.example.voice.LanguageDetector
import com.example.voice.SpeechInputController
import com.example.voice.TtsController
import kotlinx.coroutines.launch

object JarvisRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val VOICE_ASSISTANT = "voice_assistant"
    const val DEVELOPER_STUDIO = "developer_studio"
    const val SERVER_MANAGER = "server_manager"
    const val PROJECTS = "projects"
    const val SETTINGS = "settings"
    const val DOWNLOAD_MODELS = "download_models"
    const val DK_JARVIS_SERVER = "dk_jarvis_server"
}

private enum class MicCaptureTarget {
    CHAT,
    VOICE_ASSISTANT,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0A0F17")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0A0F17")),
        )
        setContent {
            DkJarvisApp()
        }
    }
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun DkJarvisApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val database = remember { AppDatabase.getInstance(appContext) }
    val localModelRepository = remember { RoomLocalModelRepository(database.localModelDao()) }
    val chatHistoryRepository = remember { RoomChatHistoryRepository(database.chatHistoryDao()) }
    val settingsRepository = remember { DataStoreSettingsRepository(appContext) }
    val apiKeyStorage = remember { AndroidKeystoreApiKeyStore(appContext) }
    val resourceChecker = remember { DeviceResourceChecker(appContext) }
    val localLlmEngine = remember { LlamatikLlmEngine(resourceChecker) }
    val remoteAiClient = remember { OkHttpRemoteAiClient() }
    val dkJarvisServerClient = remember { OkHttpDkJarvisServerClient() }
    val modelDownloadManager = remember {
        ModelDownloadManager(appContext, localModelRepository, resourceChecker)
    }
    val modelFileImporter = remember { LocalModelFileImporter(appContext, resourceChecker) }
    val aiRepository = remember {
        AiInferenceRouter(
            localModelRepository = localModelRepository,
            localLlmEngine = localLlmEngine,
            apiKeyStorage = apiKeyStorage,
            remoteAiClient = remoteAiClient,
            dkJarvisServerClient = dkJarvisServerClient,
        )
    }
    val ttsController = remember { TtsController(appContext) }
    val workspaceManager = remember { WorkspaceManager(appContext) }
    val sandboxClient = remember { OkHttpExecutionSandboxClient() }

    val viewModel: JarvisViewModel = viewModel(
        factory = JarvisViewModel.factory(
            aiRepository = aiRepository,
            settingsRepository = settingsRepository,
            chatHistoryRepository = chatHistoryRepository,
            localModelRepository = localModelRepository,
            localLlmEngine = localLlmEngine,
            apiKeyStorage = apiKeyStorage,
            remoteAiClient = remoteAiClient,
            modelDownloadManager = modelDownloadManager,
            modelFileImporter = modelFileImporter,
            resourceChecker = resourceChecker,
            voicePlayer = ttsController,
            dkJarvisServerClient = dkJarvisServerClient,
        ),
    )

    val studioViewModel: StudioViewModel = viewModel(
        factory = StudioViewModel.factory(
            aiRepository = aiRepository,
            settingsRepository = settingsRepository,
            apiKeyStorage = apiKeyStorage,
            workspaceManager = workspaceManager,
            sandboxClient = sandboxClient,
        ),
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val studioState by studioViewModel.uiState.collectAsStateWithLifecycle()

    JarvisTheme(themeMode = uiState.settings.themeMode) {
        val glass = JarvisThemeTokens.glass
        val activity = remember(context) { context.findActivity() }
        LaunchedEffect(glass.isDark, activity) {
            activity?.enableEdgeToEdge(
                statusBarStyle = if (glass.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                },
                navigationBarStyle = if (glass.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                },
            )
        }

        val micCaptureTarget = remember { mutableStateOf(MicCaptureTarget.CHAT) }
        val speechController = remember(appContext) {
            SpeechInputController(
                context = appContext,
                onListeningChanged = { listening ->
                    if (micCaptureTarget.value == MicCaptureTarget.CHAT) {
                        viewModel.onListeningChanged(listening)
                    }
                },
                onPartialResult = { partial ->
                    when (micCaptureTarget.value) {
                        MicCaptureTarget.CHAT -> viewModel.onPartialSpeech(partial)
                        MicCaptureTarget.VOICE_ASSISTANT -> viewModel.onVoiceAssistantPartial(partial)
                    }
                },
                onFinalResult = { finalText ->
                    when (micCaptureTarget.value) {
                        MicCaptureTarget.CHAT -> viewModel.onFinalSpeech(finalText)
                        MicCaptureTarget.VOICE_ASSISTANT -> viewModel.onVoiceAssistantFinal(finalText)
                    }
                },
                onError = { code ->
                    when (micCaptureTarget.value) {
                        MicCaptureTarget.CHAT -> viewModel.onSpeechError(code)
                        MicCaptureTarget.VOICE_ASSISTANT -> viewModel.onVoiceAssistantListeningError(code)
                    }
                },
                onRmsChanged = { rms ->
                    if (micCaptureTarget.value == MicCaptureTarget.VOICE_ASSISTANT) {
                        viewModel.onVoiceAssistantRms(rms)
                    }
                },
            )
        }

        LaunchedEffect(speechController) {
            viewModel.setVoiceAssistantSttAvailable(speechController.isAvailable())
        }

        DisposableEffect(speechController) {
            onDispose {
                speechController.stopListening()
            }
        }

        var lastHandledAutoRestart by remember { mutableIntStateOf(uiState.voiceAssistant.autoRestartCounter) }
        LaunchedEffect(uiState.voiceAssistant.autoRestartCounter, uiState.voiceAssistant.isConversationActive) {
            val va = uiState.voiceAssistant
            if (va.autoRestartCounter > lastHandledAutoRestart) {
                lastHandledAutoRestart = va.autoRestartCounter
                if (va.isConversationActive && uiState.settings.voiceContinuousConversation) {
                    val hasPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasPermission && speechController.isAvailable()) {
                        micCaptureTarget.value = MicCaptureTarget.VOICE_ASSISTANT
                        viewModel.startVoiceConversation()
                        val locale = LanguageDetector.resolveSpeechRecognizerLocale(
                            mode = uiState.settings.voiceAssistantLanguageMode,
                            defaultVoiceTag = uiState.settings.voiceInputLanguage.localeTag,
                            lastDetectedLanguage = va.detectedLanguage,
                        )
                        speechController.startListening(locale)
                    }
                }
            }
        }

        val micPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            when (micCaptureTarget.value) {
                MicCaptureTarget.CHAT -> {
                    if (granted) {
                        speechController.startListening(uiState.settings.voiceInputLanguage.localeTag)
                    } else {
                        viewModel.showPermissionDeniedMessage()
                    }
                }
                MicCaptureTarget.VOICE_ASSISTANT -> {
                    if (granted) {
                        if (!speechController.isAvailable()) {
                            viewModel.setVoiceAssistantSttAvailable(false)
                        } else {
                            viewModel.startVoiceConversation()
                            val locale = LanguageDetector.resolveSpeechRecognizerLocale(
                                mode = uiState.settings.voiceAssistantLanguageMode,
                                defaultVoiceTag = uiState.settings.voiceInputLanguage.localeTag,
                                lastDetectedLanguage = uiState.voiceAssistant.detectedLanguage,
                            )
                            speechController.startListening(locale)
                        }
                    } else {
                        viewModel.onVoiceAssistantPermissionDenied()
                    }
                }
            }
        }

        val modelPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.importLocalModel(uri)
            }
        }

        val onChatMicClick: () -> Unit = {
            if (uiState.isListening) {
                speechController.stopListening()
            } else {
                viewModel.stopSpeaking()
                micCaptureTarget.value = MicCaptureTarget.CHAT
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED

                if (hasPermission) {
                    speechController.startListening(uiState.settings.voiceInputLanguage.localeTag)
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        val onVoiceAssistantStartOrStop: () -> Unit = {
            if (uiState.voiceAssistant.isConversationActive) {
                speechController.stopListening()
                viewModel.stopVoiceConversation()
            } else {
                micCaptureTarget.value = MicCaptureTarget.VOICE_ASSISTANT
                if (!speechController.isAvailable()) {
                    viewModel.setVoiceAssistantSttAvailable(false)
                } else {
                    val hasPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasPermission) {
                        viewModel.startVoiceConversation()
                        val locale = LanguageDetector.resolveSpeechRecognizerLocale(
                            mode = uiState.settings.voiceAssistantLanguageMode,
                            defaultVoiceTag = uiState.settings.voiceInputLanguage.localeTag,
                            lastDetectedLanguage = uiState.voiceAssistant.detectedLanguage,
                        )
                        speechController.startListening(locale)
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val coroutineScope = rememberCoroutineScope()

        val topLevelRoutes = remember { JarvisNavSection.entries.map { it.route }.toSet() }
        val isTopLevelRoute = currentRoute == null || currentRoute in topLevelRoutes

        val navigateTopLevel: (String) -> Unit = { route ->
            if (route == JarvisRoutes.SETTINGS) {
                viewModel.refreshDeviceResources()
            }
            if (route in setOf(
                    JarvisRoutes.HOME,
                    JarvisRoutes.DEVELOPER_STUDIO,
                    JarvisRoutes.PROJECTS,
                    JarvisRoutes.SERVER_MANAGER,
                ) && studioState.sandboxHealth.status != SandboxConnectionStatus.CHECKING
            ) {
                studioViewModel.checkSandboxHealth()
            }
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val openDrawer: () -> Unit = {
            coroutineScope.launch { drawerState.open() }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = isTopLevelRoute,
            drawerContent = {
                JarvisGlassDrawerContent(
                    currentRoute = currentRoute,
                    strings = uiState.strings,
                    activeAiDescription = uiState.activeTargetDescription,
                    pendingReviewCount = studioState.pendingReviewTasks.size,
                    onSelectSection = { section ->
                        coroutineScope.launch { drawerState.close() }
                        navigateTopLevel(section.route)
                    },
                    onOpenDkJarvisServer = {
                        coroutineScope.launch { drawerState.close() }
                        navController.navigate(JarvisRoutes.DK_JARVIS_SERVER)
                    },
                    onOpenDownloadModels = {
                        coroutineScope.launch { drawerState.close() }
                        viewModel.refreshDeviceResources()
                        navController.navigate(JarvisRoutes.DOWNLOAD_MODELS)
                    },
                    onToggleTheme = {
                        viewModel.setThemeMode(if (glass.isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                    },
                )
            },
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 840.dp
                Scaffold(
                    containerColor = ComposeColor.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (isTopLevelRoute && !useNavRail) {
                            JarvisGlassBottomBar(
                                currentRoute = currentRoute,
                                strings = uiState.strings,
                                onSelectSection = { section -> navigateTopLevel(section.route) },
                            )
                        }
                    },
                ) { outerPadding ->
                    val screenBottomPadding = if (isTopLevelRoute && !useNavRail) {
                        PaddingValues(bottom = outerPadding.calculateBottomPadding())
                    } else {
                        PaddingValues()
                    }

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isTopLevelRoute && useNavRail) {
                            JarvisGlassNavRail(
                                currentRoute = currentRoute,
                                strings = uiState.strings,
                                onSelectSection = { section -> navigateTopLevel(section.route) },
                            )
                        }

                        NavHost(
                            navController = navController,
                            startDestination = JarvisRoutes.HOME,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        ) {
                            composable(JarvisRoutes.HOME) {
                                HomeScreen(
                                    jarvisState = uiState,
                                    studioState = studioState,
                                    onNavigateToChat = { navigateTopLevel(JarvisRoutes.CHAT) },
                                    onNavigateToVoice = { navigateTopLevel(JarvisRoutes.VOICE_ASSISTANT) },
                                    onNavigateToStudio = { navigateTopLevel(JarvisRoutes.DEVELOPER_STUDIO) },
                                    onNavigateToServers = { navigateTopLevel(JarvisRoutes.SERVER_MANAGER) },
                                    onNavigateToProjects = { navigateTopLevel(JarvisRoutes.PROJECTS) },
                                    onNavigateToSettings = { navigateTopLevel(JarvisRoutes.SETTINGS) },
                                    onNavigateToDkJarvisServer = {
                                        navController.navigate(JarvisRoutes.DK_JARVIS_SERVER)
                                    },
                                    onToggleThemeMode = viewModel::setThemeMode,
                                    onOpenMenuClick = openDrawer,
                                    contentPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.CHAT) {
                                ChatScreen(
                                    state = uiState,
                                    onInputChanged = viewModel::onInputChanged,
                                    onSendClick = { viewModel.sendMessage() },
                                    onQuickPromptClick = { prompt -> viewModel.sendMessage(prompt) },
                                    onSelectAiMode = viewModel::selectAiMode,
                                    onMicClick = onChatMicClick,
                                    onSpeakMessageClick = viewModel::toggleSpeakMessage,
                                    onClearChatClick = viewModel::clearChat,
                                    onOpenSettingsClick = {
                                        navigateTopLevel(JarvisRoutes.SETTINGS)
                                    },
                                    onOpenDkJarvisServer = {
                                        navController.navigate(JarvisRoutes.DK_JARVIS_SERVER)
                                    },
                                    onRetryDkJarvisServer = viewModel::retryDkJarvisConnection,
                                    onDismissStatusBanner = viewModel::dismissStatusBanner,
                                    onOpenMenuClick = openDrawer,
                                    bottomNavPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.VOICE_ASSISTANT) {
                                VoiceAssistantScreen(
                                    state = uiState,
                                    onStartOrStopConversation = onVoiceAssistantStartOrStop,
                                    onToggleMute = viewModel::toggleVoiceMute,
                                    onStopSpeaking = viewModel::stopVoiceSpeaking,
                                    onLanguageModeSelected = viewModel::setVoiceAssistantLanguageMode,
                                    onContinuousChanged = viewModel::setVoiceContinuousConversation,
                                    onSpeechRateChanged = viewModel::setSpeechRate,
                                    onSelectTtsVoice = viewModel::selectTtsVoice,
                                    onOpenMenuClick = openDrawer,
                                    onOpenSettingsClick = {
                                        navigateTopLevel(JarvisRoutes.SETTINGS)
                                    },
                                    contentPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.DEVELOPER_STUDIO) {
                                DeveloperStudioScreen(
                                    studioState = studioState,
                                    strings = uiState.strings,
                                    activeAiLabel = uiState.activeTargetDescription,
                                    onSelectProject = studioViewModel::selectProject,
                                    onCreateProject = { name, framework, description ->
                                        studioViewModel.createProject(
                                            name = name,
                                            framework = framework,
                                            description = description,
                                        )
                                    },
                                    onOpenFile = studioViewModel::openFile,
                                    onEditorContentChanged = studioViewModel::onEditorContentChanged,
                                    onSaveFile = studioViewModel::saveCurrentFile,
                                    onCreateNewFile = { path -> studioViewModel.createNewFile(path) },
                                    onDeleteFile = studioViewModel::deleteFile,
                                    onSubmitAiTask = studioViewModel::submitAiTask,
                                    onCancelTask = studioViewModel::cancelTask,
                                    onApplyTaskChanges = studioViewModel::applyTaskChanges,
                                    onDiscardTaskChanges = studioViewModel::discardTaskChanges,
                                    onDismissStatus = studioViewModel::dismissStatusMessage,
                                    onOpenMenuClick = openDrawer,
                                    onCreateFolder = studioViewModel::createFolder,
                                    onSyncBackend = studioViewModel::syncBackendProjects,
                                    onRefreshTemplates = studioViewModel::refreshTemplates,
                                    onApplyTemplate = studioViewModel::applyTemplateToProject,
                                    contentPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.SERVER_MANAGER) {
                                ServerManagerScreen(
                                    studioState = studioState,
                                    strings = uiState.strings,
                                    onUpdateSandboxUrl = studioViewModel::updateSandboxUrl,
                                    onCheckSandboxHealth = { studioViewModel.checkSandboxHealth() },
                                    onCreateServer = { name, fw, port, bindHost, apiPrefix ->
                                        studioViewModel.createManagedServer(
                                            name = name,
                                            framework = fw,
                                            requestedPort = port,
                                            bindHost = bindHost,
                                            apiPrefix = apiPrefix,
                                        )
                                    },
                                    onSelectServer = studioViewModel::selectServer,
                                    onStartServer = studioViewModel::startServer,
                                    onStopServer = studioViewModel::stopServer,
                                    onRestartServer = studioViewModel::restartServer,
                                    onDeleteServer = studioViewModel::deleteServer,
                                    onUpdateServerConfig = studioViewModel::updateServerConfig,
                                    onRefreshLogs = studioViewModel::refreshServerLogs,
                                    onOpenProjectInStudio = { projectId ->
                                        studioViewModel.selectProject(projectId)
                                        navigateTopLevel(JarvisRoutes.DEVELOPER_STUDIO)
                                    },
                                    onOpenMenuClick = openDrawer,
                                    onCheckSandboxUrl = { url -> studioViewModel.checkSandboxHealth(url) },
                                    contentPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.PROJECTS) {
                                ProjectsScreen(
                                    studioState = studioState,
                                    strings = uiState.strings,
                                    onCreateProject = { name, framework, description ->
                                        studioViewModel.createProject(
                                            name = name,
                                            framework = framework,
                                            description = description,
                                        )
                                    },
                                    onOpenInStudio = { projectId ->
                                        studioViewModel.selectProject(projectId)
                                        navigateTopLevel(JarvisRoutes.DEVELOPER_STUDIO)
                                    },
                                    onOpenServers = { navigateTopLevel(JarvisRoutes.SERVER_MANAGER) },
                                    onDeleteProject = studioViewModel::deleteProject,
                                    onOpenMenuClick = openDrawer,
                                    onSyncProjects = studioViewModel::syncBackendProjects,
                                    onRefreshTemplates = studioViewModel::refreshTemplates,
                                    onApplyTemplate = studioViewModel::applyTemplateToProject,
                                    contentPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.SETTINGS) {
                                SettingsScreen(
                                    state = uiState,
                                    onBackClick = { navigateTopLevel(JarvisRoutes.HOME) },
                                    onSelectAiMode = viewModel::selectAiMode,
                                    onOpenDkJarvisServer = {
                                        navController.navigate(JarvisRoutes.DK_JARVIS_SERVER)
                                    },
                                    onRetryDkJarvisServer = viewModel::retryDkJarvisConnection,
                                    onOpenDownloadModels = {
                                        viewModel.refreshDeviceResources()
                                        navController.navigate(JarvisRoutes.DOWNLOAD_MODELS)
                                    },
                                    onImportModelClick = {
                                        modelPickerLauncher.launch(arrayOf("*/*"))
                                    },
                                    onActivateLocalModel = viewModel::activateLocalModel,
                                    onDeactivateLocalModels = viewModel::deactivateLocalModels,
                                    onDeleteLocalModel = viewModel::deleteLocalModel,
                                    onSaveApiKey = viewModel::saveApiKey,
                                    onDeleteApiKey = viewModel::deleteApiKey,
                                    onSelectProviderModel = viewModel::setProviderModel,
                                    onCustomBaseUrlChanged = viewModel::setCustomBaseUrl,
                                    onTestAndConnectProvider = viewModel::testAndConnectProvider,
                                    onDisconnectProvider = viewModel::disconnectProvider,
                                    onAppLanguageSelected = viewModel::setAppLanguage,
                                    onVoiceLanguageSelected = viewModel::setVoiceInputLanguage,
                                    onAutoSpeakChanged = viewModel::setAutoSpeakResponses,
                                    onSpeechRateChanged = viewModel::setSpeechRate,
                                    onTestVoiceClick = viewModel::testTtsVoice,
                                    onClearChatClick = viewModel::clearChat,
                                    onThemeModeSelected = viewModel::setThemeMode,
                                    onOpenMenuClick = openDrawer,
                                    bottomNavPadding = screenBottomPadding,
                                )
                            }

                            composable(JarvisRoutes.DOWNLOAD_MODELS) {
                                DownloadModelsScreen(
                                    state = uiState,
                                    onBackClick = { navController.popBackStack() },
                                    onStartOrResumeDownload = viewModel::startOrResumeDownload,
                                    onPauseDownload = viewModel::pauseDownload,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onActivateInstalledModel = viewModel::activateLocalModel,
                                )
                            }

                            composable(JarvisRoutes.DK_JARVIS_SERVER) {
                                DkJarvisServerScreen(
                                    state = uiState,
                                    onBackClick = { navController.popBackStack() },
                                    onConnectClick = viewModel::connectDkJarvisServer,
                                    onRetryClick = viewModel::retryDkJarvisConnection,
                                    onDisconnectClick = viewModel::disconnectDkJarvisServer,
                                    onOpenChatWithServer = {
                                        viewModel.selectAiMode(AiMode.DK_JARVIS_AI)
                                        navigateTopLevel(JarvisRoutes.CHAT)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
