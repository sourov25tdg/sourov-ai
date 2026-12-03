package com.example.ui

import android.net.Uri
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.DeviceResourceChecker
import com.example.ai.DeviceResourcesSnapshot
import com.example.ai.DkJarvisHealthResult
import com.example.ai.DkJarvisServerClient
import com.example.ai.DkJarvisServerException
import com.example.ai.EngineLoadState
import com.example.ai.LocalLlmEngine
import com.example.ai.LocalModelFileImporter
import com.example.ai.ModelDownloadManager
import com.example.ai.ModelDownloadState
import com.example.ai.ModelImportResult
import com.example.ai.OkHttpDkJarvisServerClient
import com.example.ai.RemoteAiClient
import com.example.data.AiMode
import com.example.data.AiRepository
import com.example.data.AiStreamChunk
import com.example.data.ApiProvider
import com.example.data.ChatMessage
import com.example.data.ConnectionStatus
import com.example.data.DkJarvisConnectionStatus
import com.example.data.DkJarvisServerUiState
import com.example.data.DownloadableModelSpec
import com.example.data.MessageSender
import com.example.data.ProviderUiState
import com.example.data.SettingsRepository
import com.example.data.TtsVoiceOption
import com.example.data.UserSettings
import com.example.data.VerifiedModelCatalog
import com.example.data.VoiceAssistantLanguageMode
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.LocalModelEntity
import com.example.data.local.LocalModelRepository
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.AppStringsProvider
import com.example.localization.VoiceInputLanguage
import com.example.security.ApiKeyStorage
import com.example.ui.theme.ThemeMode
import com.example.voice.LanguageDetector
import com.example.voice.TtsError
import com.example.voice.TtsState
import com.example.voice.VoicePlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class VoiceAssistantPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    UNAVAILABLE,
    PERMISSION_DENIED,
}

data class VoiceAssistantUiState(
    val isConversationActive: Boolean = false,
    val isMuted: Boolean = false,
    val phase: VoiceAssistantPhase = VoiceAssistantPhase.IDLE,
    val rmsLevel: Float = 0f,
    val recognizedText: String = "",
    val aiResponseText: String = "",
    val detectedLanguage: AppLanguage? = null,
    val isSttAvailable: Boolean = true,
    val isTtsReady: Boolean = false,
    val availableVoices: List<TtsVoiceOption> = emptyList(),
    val errorMessage: String? = null,
    val autoRestartCounter: Int = 0,
)

data class JarvisUiState(
    val messages: List<ChatMessage> = emptyList(),
    val streamingReplyText: String? = null,
    val streamingModelLabel: String? = null,
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val isListening: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val localModels: List<LocalModelEntity> = emptyList(),
    val engineLoadState: EngineLoadState = EngineLoadState.Unloaded,
    val downloadStates: Map<String, ModelDownloadState> = emptyMap(),
    val providerStates: Map<ApiProvider, ProviderUiState> = emptyMap(),
    val dkJarvisServerState: DkJarvisServerUiState = DkJarvisServerUiState(),
    val deviceResources: DeviceResourcesSnapshot? = null,
    val isImportingModel: Boolean = false,
    val speakingMessageId: String? = null,
    val isTtsReady: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusBannerIsError: Boolean = false,
    val voiceAssistant: VoiceAssistantUiState = VoiceAssistantUiState(),
) {
    val strings: AppStrings
        get() = AppStringsProvider.get(settings.appLanguage)

    val activeLocalModel: LocalModelEntity?
        get() = localModels.firstOrNull { it.isActive }

    val activeTargetDescription: String
        get() = when (settings.aiMode) {
            AiMode.DK_JARVIS_AI -> "DK JARVIS AI • ${dkJarvisServerState.modelName}"
            AiMode.LOCAL_AI -> activeLocalModel?.name ?: strings.noActiveModelLabel
            AiMode.GEMINI_API -> "Gemini • ${com.example.data.VerifiedModelCatalog.resolveGeminiModel(settings.geminiModel)}"
            AiMode.GROQ_API -> "Groq • ${settings.groqModel}"
            AiMode.CUSTOM_API -> "Custom • ${settings.customModel}"
        }

    val isCurrentModeReady: Boolean
        get() = when (settings.aiMode) {
            AiMode.DK_JARVIS_AI -> dkJarvisServerState.hasSavedKey &&
                dkJarvisServerState.status == DkJarvisConnectionStatus.CONNECTED
            AiMode.LOCAL_AI -> activeLocalModel != null
            AiMode.GEMINI_API -> providerStates[ApiProvider.GEMINI]?.hasSavedKey == true
            AiMode.GROQ_API -> providerStates[ApiProvider.GROQ]?.hasSavedKey == true
            AiMode.CUSTOM_API -> providerStates[ApiProvider.CUSTOM]?.hasSavedKey == true &&
                settings.customBaseUrl.isNotBlank()
        }
}

class NoOpVoicePlayer : VoicePlayer {
    private val _state = MutableStateFlow(TtsState())
    override val state: StateFlow<TtsState> = _state.asStateFlow()
    override fun speak(text: String, messageId: String, fallbackLanguage: AppLanguage, speechRate: Float) {}
    override fun stop() {}
    override fun clearError() {}
    override fun shutdown() {}
}

class JarvisViewModel(
    private val aiRepository: AiRepository,
    private val settingsRepository: SettingsRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val localModelRepository: LocalModelRepository,
    private val localLlmEngine: LocalLlmEngine,
    private val apiKeyStorage: ApiKeyStorage,
    private val remoteAiClient: RemoteAiClient,
    private val modelDownloadManager: ModelDownloadManager? = null,
    private val modelFileImporter: LocalModelFileImporter? = null,
    private val resourceChecker: DeviceResourceChecker? = null,
    private val voicePlayer: VoicePlayer = NoOpVoicePlayer(),
    private val dkJarvisServerClient: DkJarvisServerClient = OkHttpDkJarvisServerClient(),
) : ViewModel() {

    private val _inputText = MutableStateFlow("")
    private val _isGenerating = MutableStateFlow(false)
    private val _streamingReplyText = MutableStateFlow<String?>(null)
    private val _streamingModelLabel = MutableStateFlow<String?>(null)
    private val _isListening = MutableStateFlow(false)
    private val _isImportingModel = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
    private val _deviceResources = MutableStateFlow<DeviceResourcesSnapshot?>(null)
    private val _dkJarvisServerState = MutableStateFlow(DkJarvisServerUiState())
    private val _voiceAssistantState = MutableStateFlow(VoiceAssistantUiState())

    private val _providerRuntimeStates = MutableStateFlow(
        mapOf(
            ApiProvider.GEMINI to ProviderUiState(
                provider = ApiProvider.GEMINI,
                selectedModel = VerifiedModelCatalog.geminiModels.first(),
            ),
            ApiProvider.GROQ to ProviderUiState(
                provider = ApiProvider.GROQ,
                selectedModel = VerifiedModelCatalog.groqModels.first(),
            ),
            ApiProvider.CUSTOM to ProviderUiState(
                provider = ApiProvider.CUSTOM,
                selectedModel = VerifiedModelCatalog.customModelPresets.first(),
                baseUrl = "https://api.openai.com/v1",
            ),
        ),
    )

    private val latestSettings = MutableStateFlow(UserSettings())
    private var generationJob: Job? = null
    private var voiceGenerationJob: Job? = null
    private var lastSpeakingId: String? = null

    init {
        initializeStartupState()
        refreshDeviceResources()
        modelDownloadManager?.refreshPartialState(VerifiedModelCatalog.downloadableModels)
        viewModelScope.launch {
            voicePlayer.state.collect { ttsState ->
                val wasVoiceUtterance = lastSpeakingId?.startsWith(VOICE_UTTERANCE_PREFIX) == true
                val nowIdle = ttsState.speakingMessageId == null
                lastSpeakingId = ttsState.speakingMessageId

                val va = _voiceAssistantState.value
                val nextRestart = if (wasVoiceUtterance &&
                    nowIdle &&
                    va.isConversationActive &&
                    latestSettings.value.voiceContinuousConversation &&
                    va.isSttAvailable &&
                    va.phase == VoiceAssistantPhase.SPEAKING
                ) {
                    va.autoRestartCounter + 1
                } else {
                    va.autoRestartCounter
                }
                val nextPhase = when {
                    ttsState.speakingMessageId?.startsWith(VOICE_UTTERANCE_PREFIX) == true -> VoiceAssistantPhase.SPEAKING
                    va.phase == VoiceAssistantPhase.SPEAKING && nowIdle -> VoiceAssistantPhase.IDLE
                    else -> va.phase
                }
                _voiceAssistantState.value = va.copy(
                    isTtsReady = ttsState.isReady,
                    isMuted = ttsState.isMuted,
                    availableVoices = ttsState.availableVoices,
                    phase = nextPhase,
                    autoRestartCounter = nextRestart,
                )
            }
        }
    }

    private val combinedProvidersAndServer = combine(
        _providerRuntimeStates,
        _dkJarvisServerState,
        _voiceAssistantState,
    ) { providers, server, voiceAssistant ->
        Triple(providers, server, voiceAssistant)
    }

    val uiState: StateFlow<JarvisUiState> = combine(
        chatHistoryRepository.messages,
        _inputText,
        _isGenerating,
        _streamingReplyText,
        _streamingModelLabel,
        _isListening,
        settingsRepository.settings,
        localModelRepository.models,
        localLlmEngine.loadState,
        modelDownloadManager?.downloads ?: MutableStateFlow(emptyMap<String, ModelDownloadState>()),
        combinedProvidersAndServer,
        _deviceResources,
        _isImportingModel,
        voicePlayer.state,
        _statusBanner,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val messages = values[0] as List<ChatMessage>
        val inputText = values[1] as String
        val isGenerating = values[2] as Boolean
        val streamingText = values[3] as String?
        val streamingModel = values[4] as String?
        val isListening = values[5] as Boolean
        val settings = values[6] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val localModels = values[7] as List<LocalModelEntity>
        val loadState = values[8] as EngineLoadState
        @Suppress("UNCHECKED_CAST")
        val downloads = values[9] as Map<String, ModelDownloadState>
        @Suppress("UNCHECKED_CAST")
        val providersAndServer = values[10] as Triple<Map<ApiProvider, ProviderUiState>, DkJarvisServerUiState, VoiceAssistantUiState>
        val runtimeProviders = providersAndServer.first
        val dkJarvisState = providersAndServer.second
        val voiceAssistantState = providersAndServer.third
        val resources = values[11] as DeviceResourcesSnapshot?
        val isImporting = values[12] as Boolean
        val ttsState = values[13] as TtsState
        @Suppress("UNCHECKED_CAST")
        val bannerPair = values[14] as Pair<String, Boolean>?

        latestSettings.value = settings
        if (settings.selectedTtsVoiceName != ttsState.selectedVoiceName) {
            voicePlayer.setPreferredVoice(settings.selectedTtsVoiceName)
        }

        val mergedProviders = mapOf(
            ApiProvider.GEMINI to (runtimeProviders[ApiProvider.GEMINI] ?: ProviderUiState(
                provider = ApiProvider.GEMINI,
                selectedModel = settings.geminiModel,
            )).copy(selectedModel = settings.geminiModel),
            ApiProvider.GROQ to (runtimeProviders[ApiProvider.GROQ] ?: ProviderUiState(
                provider = ApiProvider.GROQ,
                selectedModel = settings.groqModel,
            )).copy(selectedModel = settings.groqModel),
            ApiProvider.CUSTOM to (runtimeProviders[ApiProvider.CUSTOM] ?: ProviderUiState(
                provider = ApiProvider.CUSTOM,
                selectedModel = settings.customModel,
                baseUrl = settings.customBaseUrl,
            )).copy(selectedModel = settings.customModel, baseUrl = settings.customBaseUrl),
        )

        val ttsErrorText = when (ttsState.error) {
            TtsError.ENGINE_UNAVAILABLE -> AppStringsProvider.get(settings.appLanguage).ttsUnavailableMessage
            TtsError.LANGUAGE_NOT_SUPPORTED -> AppStringsProvider.get(settings.appLanguage).ttsLanguageMissingMessage
            null -> null
        }

        val bannerMsg = bannerPair?.first ?: ttsErrorText
        val bannerIsErr = if (bannerPair != null) bannerPair.second else (ttsErrorText != null)

        JarvisUiState(
            messages = messages,
            streamingReplyText = streamingText,
            streamingModelLabel = streamingModel,
            inputText = inputText,
            isGenerating = isGenerating,
            isListening = isListening,
            settings = settings,
            localModels = localModels,
            engineLoadState = loadState,
            downloadStates = downloads,
            providerStates = mergedProviders,
            dkJarvisServerState = dkJarvisState,
            deviceResources = resources,
            isImportingModel = isImporting,
            speakingMessageId = ttsState.speakingMessageId,
            isTtsReady = ttsState.isReady,
            statusBannerMessage = bannerMsg,
            statusBannerIsError = bannerIsErr,
            voiceAssistant = voiceAssistantState.copy(
                isTtsReady = ttsState.isReady,
                isMuted = ttsState.isMuted,
                availableVoices = ttsState.availableVoices,
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = JarvisUiState(),
    )

    fun refreshDeviceResources() {
        resourceChecker?.let {
            _deviceResources.value = it.snapshot()
        }
    }

    private fun initializeStartupState() {
        viewModelScope.launch {
            val updated = _providerRuntimeStates.value.toMutableMap()
            ApiProvider.entries.forEach { provider ->
                val hasKey = apiKeyStorage.hasApiKey(provider)
                if (provider != ApiProvider.DK_JARVIS_SERVER) {
                    val existing = updated[provider] ?: ProviderUiState(provider = provider, selectedModel = "")
                    updated[provider] = existing.copy(hasSavedKey = hasKey)
                }
            }
            _providerRuntimeStates.value = updated

            val savedServerKey = apiKeyStorage.getApiKey(ApiProvider.DK_JARVIS_SERVER)
            if (!savedServerKey.isNullOrBlank()) {
                _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                    hasSavedKey = true,
                    status = DkJarvisConnectionStatus.CONNECTING,
                    detailMessage = null,
                    isAuthError = false,
                )
                verifyDkJarvisHealth(savedServerKey, saveOnSuccess = false, keepExistingSavedFlag = true)
            }
        }
    }

    fun onInputChanged(newText: String) {
        _inputText.value = newText
        if (_statusBanner.value != null) {
            _statusBanner.value = null
        }
    }

    fun sendMessage(overridePrompt: String? = null) {
        val rawPrompt = (overridePrompt ?: _inputText.value).trim()
        if (rawPrompt.isEmpty() || _isGenerating.value) return

        val historySnapshot = uiState.value.messages
        val activeSettings = latestSettings.value

        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.USER,
            text = rawPrompt,
        )

        if (overridePrompt == null) {
            _inputText.value = ""
        }
        _isGenerating.value = true
        _streamingReplyText.value = null
        _streamingModelLabel.value = uiState.value.activeTargetDescription
        _statusBanner.value = null

        generationJob = viewModelScope.launch {
            chatHistoryRepository.saveMessage(userMessage)
            var finalChunk: AiStreamChunk.Complete? = null
            try {
                aiRepository.streamReply(
                    prompt = rawPrompt,
                    history = historySnapshot,
                    settings = activeSettings,
                ).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Delta -> {
                            _streamingReplyText.value = chunk.accumulatedText
                            _streamingModelLabel.value = chunk.modelLabel
                        }
                        is AiStreamChunk.Complete -> {
                            finalChunk = chunk
                        }
                    }
                }

                val completed = finalChunk
                    ?: throw IllegalStateException("No response received from selected AI model.")

                val assistantMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ASSISTANT,
                    text = completed.finalText,
                    modelLabel = completed.modelLabel,
                    isError = false,
                )
                chatHistoryRepository.saveMessage(assistantMessage)

                if (activeSettings.autoSpeakResponses && voicePlayer.state.value.isReady) {
                    voicePlayer.speak(
                        text = assistantMessage.text,
                        messageId = assistantMessage.id,
                        fallbackLanguage = activeSettings.appLanguage,
                        speechRate = activeSettings.speechRate,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching { Log.e(TAG, "AI generation failed", e) }
                if (e is DkJarvisServerException && e.isServerUnreachable) {
                    _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                        status = DkJarvisConnectionStatus.OFFLINE,
                        detailMessage = e.localizedMessage,
                        isAuthError = false,
                    )
                }
                val errorText = e.localizedMessage ?: "Failed to generate response."
                _statusBanner.value = errorText to true
                val errorMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ASSISTANT,
                    text = errorText,
                    modelLabel = uiState.value.activeTargetDescription,
                    isError = true,
                )
                chatHistoryRepository.saveMessage(errorMessage)
            } finally {
                _streamingReplyText.value = null
                _streamingModelLabel.value = null
                _isGenerating.value = false
                refreshDeviceResources()
            }
        }
    }

    fun selectAiMode(mode: AiMode) {
        viewModelScope.launch {
            if (latestSettings.value.aiMode == AiMode.LOCAL_AI && mode != AiMode.LOCAL_AI) {
                localLlmEngine.unloadModel()
            }
            if (latestSettings.value.aiMode == AiMode.GEMINI_API && mode != AiMode.GEMINI_API) {
                remoteAiClient.resetGeminiConversation()
            }
            settingsRepository.setAiMode(mode)
            _statusBanner.value = null
        }
    }

    fun importLocalModel(uri: Uri) {
        val importer = modelFileImporter ?: return
        viewModelScope.launch {
            _isImportingModel.value = true
            _statusBanner.value = null
            when (val result = importer.importModelFromUri(uri)) {
                is ModelImportResult.Success -> {
                    localModelRepository.saveModel(result.entity)
                    _statusBanner.value = "Imported '${result.entity.name}' successfully." to false
                }
                is ModelImportResult.Error -> {
                    _statusBanner.value = result.message to true
                }
            }
            refreshDeviceResources()
            _isImportingModel.value = false
        }
    }

    fun activateLocalModel(model: LocalModelEntity) {
        viewModelScope.launch {
            _statusBanner.value = null
            localLlmEngine.unloadModel()
            val loadResult = localLlmEngine.ensureModelLoaded(model)
            if (loadResult.isSuccess) {
                localModelRepository.setActiveModel(model.id)
                settingsRepository.setAiMode(AiMode.LOCAL_AI)
                _statusBanner.value = "Activated '${model.name}'." to false
            } else {
                val err = loadResult.exceptionOrNull()?.localizedMessage
                    ?: "Failed to load '${model.name}'."
                _statusBanner.value = err to true
            }
            refreshDeviceResources()
        }
    }

    fun deactivateLocalModels() {
        viewModelScope.launch {
            localLlmEngine.unloadModel()
            localModelRepository.deactivateAll()
            _statusBanner.value = "Local model deactivated." to false
            refreshDeviceResources()
        }
    }

    fun deleteLocalModel(model: LocalModelEntity) {
        viewModelScope.launch {
            if (model.isActive) {
                localLlmEngine.unloadModel()
            }
            localModelRepository.deleteModel(model.id)
            _statusBanner.value = "Deleted '${model.name}'." to false
            refreshDeviceResources()
        }
    }

    fun startOrResumeDownload(spec: DownloadableModelSpec) {
        modelDownloadManager?.startOrResumeDownload(spec)
        refreshDeviceResources()
    }

    fun pauseDownload(modelId: String) {
        modelDownloadManager?.pauseDownload(modelId)
    }

    fun cancelDownload(spec: DownloadableModelSpec) {
        modelDownloadManager?.cancelDownload(spec)
        refreshDeviceResources()
    }

    fun saveApiKey(provider: ApiProvider, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            _statusBanner.value = "API key cannot be empty." to true
            return
        }
        viewModelScope.launch {
            apiKeyStorage.saveApiKey(provider, trimmed)
            updateProviderState(provider) {
                it.copy(
                    hasSavedKey = true,
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "Key saved securely",
                )
            }
            _statusBanner.value = "${provider.displayName} key saved securely." to false
        }
    }

    fun deleteApiKey(provider: ApiProvider) {
        viewModelScope.launch {
            apiKeyStorage.deleteApiKey(provider)
            if (provider == ApiProvider.GEMINI) {
                remoteAiClient.resetGeminiConversation()
            }
            updateProviderState(provider) {
                it.copy(
                    hasSavedKey = false,
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "Disconnected",
                )
            }
        }
    }

    fun setProviderModel(provider: ApiProvider, model: String) {
        viewModelScope.launch {
            if (provider == ApiProvider.GEMINI) {
                remoteAiClient.resetGeminiConversation()
            }
            settingsRepository.setProviderModel(provider, model)
        }
    }

    fun setCustomBaseUrl(baseUrl: String) {
        viewModelScope.launch {
            settingsRepository.setCustomBaseUrl(baseUrl)
        }
    }

    fun testAndConnectProvider(provider: ApiProvider, unsavedKeyInput: String) {
        viewModelScope.launch {
            val keyToUse = unsavedKeyInput.trim().ifEmpty {
                apiKeyStorage.getApiKey(provider).orEmpty()
            }
            if (keyToUse.isEmpty()) {
                updateProviderState(provider) {
                    it.copy(
                        connectionStatus = ConnectionStatus.ERROR,
                        statusMessage = "Enter and save an API key first.",
                    )
                }
                return@launch
            }

            if (unsavedKeyInput.trim().isNotEmpty()) {
                apiKeyStorage.saveApiKey(provider, keyToUse)
            }

            val currentSettings = latestSettings.value
            val model = when (provider) {
                ApiProvider.GEMINI -> currentSettings.geminiModel
                ApiProvider.GROQ -> currentSettings.groqModel
                ApiProvider.CUSTOM -> currentSettings.customModel
                ApiProvider.DK_JARVIS_SERVER -> "Qwen 2.5 3B"
            }

            updateProviderState(provider) {
                it.copy(
                    hasSavedKey = true,
                    connectionStatus = ConnectionStatus.TESTING,
                    statusMessage = null,
                )
            }

            val result = remoteAiClient.testConnection(
                provider = provider,
                apiKey = keyToUse,
                model = model,
                customBaseUrl = currentSettings.customBaseUrl,
            )

            if (result.isSuccess) {
                updateProviderState(provider) {
                    it.copy(
                        hasSavedKey = true,
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = result.getOrNull() ?: "Connected",
                    )
                }
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "Connection failed"
                updateProviderState(provider) {
                    it.copy(
                        hasSavedKey = true,
                        connectionStatus = ConnectionStatus.ERROR,
                        statusMessage = err,
                    )
                }
            }
        }
    }

    fun disconnectProvider(provider: ApiProvider) {
        viewModelScope.launch {
            if (provider == ApiProvider.GEMINI) {
                remoteAiClient.resetGeminiConversation()
            }
            updateProviderState(provider) {
                it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    statusMessage = "Disconnected",
                )
            }
            val currentMode = latestSettings.value.aiMode
            val matchesMode = (provider == ApiProvider.GEMINI && currentMode == AiMode.GEMINI_API) ||
                (provider == ApiProvider.GROQ && currentMode == AiMode.GROQ_API) ||
                (provider == ApiProvider.CUSTOM && currentMode == AiMode.CUSTOM_API)
            if (matchesMode) {
                settingsRepository.setAiMode(AiMode.LOCAL_AI)
            }
        }
    }

    fun connectDkJarvisServer(enteredKey: String) {
        viewModelScope.launch {
            val trimmedInput = enteredKey.trim()
            val savedKey = apiKeyStorage.getApiKey(ApiProvider.DK_JARVIS_SERVER)
            val candidateKey = trimmedInput.ifEmpty { savedKey.orEmpty() }
            if (candidateKey.isEmpty()) {
                _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                    status = DkJarvisConnectionStatus.OFFLINE,
                    detailMessage = "Paste the Bearer API Key from your Termux server first.",
                    isAuthError = true,
                )
                return@launch
            }

            _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                status = DkJarvisConnectionStatus.CONNECTING,
                detailMessage = null,
                isAuthError = false,
            )

            verifyDkJarvisHealth(
                apiKey = candidateKey,
                saveOnSuccess = trimmedInput.isNotEmpty(),
                keepExistingSavedFlag = !savedKey.isNullOrBlank(),
            )
        }
    }

    fun retryDkJarvisConnection() {
        viewModelScope.launch {
            val savedKey = apiKeyStorage.getApiKey(ApiProvider.DK_JARVIS_SERVER)
            if (savedKey.isNullOrBlank()) {
                _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                    hasSavedKey = false,
                    status = DkJarvisConnectionStatus.DISCONNECTED,
                    detailMessage = "No saved API key. Paste your Termux server API key and tap Connect.",
                    isAuthError = false,
                )
                return@launch
            }
            _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                hasSavedKey = true,
                status = DkJarvisConnectionStatus.CONNECTING,
                detailMessage = null,
                isAuthError = false,
            )
            verifyDkJarvisHealth(savedKey, saveOnSuccess = false, keepExistingSavedFlag = true)
        }
    }

    fun disconnectDkJarvisServer() {
        viewModelScope.launch {
            apiKeyStorage.deleteApiKey(ApiProvider.DK_JARVIS_SERVER)
            _dkJarvisServerState.value = DkJarvisServerUiState(
                hasSavedKey = false,
                status = DkJarvisConnectionStatus.DISCONNECTED,
                modelName = "Qwen 2.5 3B",
                detailMessage = "Disconnected and removed saved API key.",
                isAuthError = false,
            )
        }
    }

    private suspend fun verifyDkJarvisHealth(
        apiKey: String,
        saveOnSuccess: Boolean,
        keepExistingSavedFlag: Boolean,
    ) {
        when (val health = dkJarvisServerClient.checkHealth(apiKey)) {
            is DkJarvisHealthResult.Connected -> {
                if (saveOnSuccess) {
                    apiKeyStorage.saveApiKey(ApiProvider.DK_JARVIS_SERVER, apiKey)
                }
                val hasKeyNow = saveOnSuccess || keepExistingSavedFlag || apiKeyStorage.hasApiKey(ApiProvider.DK_JARVIS_SERVER)
                _dkJarvisServerState.value = DkJarvisServerUiState(
                    hasSavedKey = hasKeyNow,
                    status = DkJarvisConnectionStatus.CONNECTED,
                    modelName = health.modelName,
                    detailMessage = health.detail,
                    isAuthError = false,
                )
            }

            is DkJarvisHealthResult.Offline -> {
                _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                    hasSavedKey = keepExistingSavedFlag,
                    status = DkJarvisConnectionStatus.OFFLINE,
                    detailMessage = health.reason,
                    isAuthError = health.isAuthFailure,
                )
            }
        }
    }

    private fun updateProviderState(
        provider: ApiProvider,
        transform: (ProviderUiState) -> ProviderUiState,
    ) {
        val map = _providerRuntimeStates.value.toMutableMap()
        val existing = map[provider] ?: ProviderUiState(provider = provider, selectedModel = "")
        map[provider] = transform(existing)
        _providerRuntimeStates.value = map
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        if (uiState.value.speakingMessageId == message.id) {
            voicePlayer.stop()
        } else {
            val activeSettings = latestSettings.value
            voicePlayer.speak(
                text = message.text,
                messageId = message.id,
                fallbackLanguage = activeSettings.appLanguage,
                speechRate = activeSettings.speechRate,
            )
        }
    }

    fun testTtsVoice() {
        val activeSettings = latestSettings.value
        val strings = AppStringsProvider.get(activeSettings.appLanguage)
        if (uiState.value.speakingMessageId == TEST_VOICE_ID) {
            voicePlayer.stop()
        } else {
            voicePlayer.speak(
                text = strings.settingsTestVoiceSample,
                messageId = TEST_VOICE_ID,
                fallbackLanguage = activeSettings.appLanguage,
                speechRate = activeSettings.speechRate,
            )
        }
    }

    fun stopSpeaking() {
        voicePlayer.stop()
    }

    fun onListeningChanged(listening: Boolean) {
        _isListening.value = listening
    }

    fun onPartialSpeech(partial: String) {
        _inputText.value = partial
    }

    fun onFinalSpeech(finalText: String) {
        _inputText.value = finalText
        _statusBanner.value = null
    }

    fun onSpeechError(errorCode: Int?) {
        val strings = AppStringsProvider.get(latestSettings.value.appLanguage)
        if (errorCode == null) {
            _statusBanner.value = strings.speechUnavailableMessage to true
            return
        }
        val detail = when (errorCode) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> strings.permissionDeniedMessage
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "${strings.speechErrorPrefix} Network unavailable"
            else -> "${strings.speechErrorPrefix} ($errorCode)"
        }
        if (detail != null) {
            _statusBanner.value = detail to true
        }
    }

    fun showPermissionDeniedMessage() {
        val strings = AppStringsProvider.get(latestSettings.value.appLanguage)
        _statusBanner.value = strings.permissionDeniedMessage to true
    }

    fun dismissStatusBanner() {
        _statusBanner.value = null
        voicePlayer.clearError()
    }

    fun clearChat() {
        generationJob?.cancel()
        voicePlayer.stop()
        remoteAiClient.resetGeminiConversation()
        viewModelScope.launch {
            chatHistoryRepository.clearHistory()
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setAppLanguage(language)
        }
    }

    fun setVoiceInputLanguage(language: VoiceInputLanguage) {
        viewModelScope.launch {
            settingsRepository.setVoiceInputLanguage(language)
        }
    }

    fun setAutoSpeakResponses(enabled: Boolean) {
        if (!enabled) {
            voicePlayer.stop()
        }
        viewModelScope.launch {
            settingsRepository.setAutoSpeakResponses(enabled)
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepository.setSpeechRate(rate)
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(themeMode)
        }
    }

    // ---- AI Voice Assistant Controls ----

    fun setVoiceAssistantSttAvailable(available: Boolean) {
        val current = _voiceAssistantState.value
        _voiceAssistantState.value = current.copy(
            isSttAvailable = available,
            phase = if (!available) VoiceAssistantPhase.UNAVAILABLE else current.phase,
            errorMessage = if (!available) {
                AppStringsProvider.get(latestSettings.value.appLanguage).voiceServiceStatusMissingStt
            } else {
                current.errorMessage
            },
        )
    }

    fun startVoiceConversation() {
        if (!_voiceAssistantState.value.isSttAvailable) {
            setVoiceAssistantSttAvailable(false)
            return
        }
        voicePlayer.refreshAvailableVoices()
        voicePlayer.stop()
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            isConversationActive = true,
            phase = VoiceAssistantPhase.LISTENING,
            errorMessage = null,
        )
    }

    fun stopVoiceConversation() {
        voiceGenerationJob?.cancel()
        voicePlayer.stop()
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            isConversationActive = false,
            phase = VoiceAssistantPhase.IDLE,
            rmsLevel = 0f,
        )
    }

    fun toggleVoiceMute() {
        val newMuted = !_voiceAssistantState.value.isMuted
        voicePlayer.setMuted(newMuted)
        _voiceAssistantState.value = _voiceAssistantState.value.copy(isMuted = newMuted)
    }

    fun stopVoiceSpeaking() {
        voicePlayer.stop()
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            phase = VoiceAssistantPhase.IDLE,
        )
    }

    fun setVoiceAssistantLanguageMode(mode: VoiceAssistantLanguageMode) {
        viewModelScope.launch {
            settingsRepository.setVoiceAssistantLanguageMode(mode)
        }
    }

    fun setVoiceContinuousConversation(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setVoiceContinuousConversation(enabled)
        }
    }

    fun selectTtsVoice(voiceName: String) {
        voicePlayer.setPreferredVoice(voiceName)
        viewModelScope.launch {
            settingsRepository.setSelectedTtsVoiceName(voiceName)
        }
    }

    fun onVoiceAssistantRms(rms: Float) {
        _voiceAssistantState.value = _voiceAssistantState.value.copy(rmsLevel = rms)
    }

    fun onVoiceAssistantPermissionDenied() {
        val msg = AppStringsProvider.get(latestSettings.value.appLanguage).permissionDeniedMessage
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            isConversationActive = false,
            phase = VoiceAssistantPhase.PERMISSION_DENIED,
            errorMessage = msg,
        )
    }

    fun onVoiceAssistantListeningError(errorCode: Int?) {
        val strings = AppStringsProvider.get(latestSettings.value.appLanguage)
        if (errorCode == null) {
            _voiceAssistantState.value = _voiceAssistantState.value.copy(
                isConversationActive = false,
                isSttAvailable = false,
                phase = VoiceAssistantPhase.UNAVAILABLE,
                errorMessage = strings.speechUnavailableMessage,
            )
            return
        }
        val detail = when (errorCode) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> strings.permissionDeniedMessage
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "${strings.speechErrorPrefix} Network unavailable"
            else -> "${strings.speechErrorPrefix} ($errorCode)"
        }
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            phase = VoiceAssistantPhase.IDLE,
            rmsLevel = 0f,
            errorMessage = detail,
        )
    }

    fun onVoiceAssistantPartial(partial: String) {
        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            recognizedText = partial,
            phase = VoiceAssistantPhase.LISTENING,
            errorMessage = null,
        )
    }

    fun onVoiceAssistantFinal(transcript: String) {
        val cleanTranscript = transcript.trim()
        if (cleanTranscript.isEmpty()) return

        val activeSettings = latestSettings.value
        val detected = LanguageDetector.detectLanguage(
            text = cleanTranscript,
            mode = activeSettings.voiceAssistantLanguageMode,
            fallbackLanguage = activeSettings.appLanguage,
        )

        _voiceAssistantState.value = _voiceAssistantState.value.copy(
            recognizedText = cleanTranscript,
            detectedLanguage = detected,
            phase = VoiceAssistantPhase.THINKING,
            rmsLevel = 0f,
            aiResponseText = "",
            errorMessage = null,
        )

        val historySnapshot = uiState.value.messages
        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.USER,
            text = cleanTranscript,
        )

        voiceGenerationJob?.cancel()
        voiceGenerationJob = viewModelScope.launch {
            chatHistoryRepository.saveMessage(userMessage)
            var finalChunk: AiStreamChunk.Complete? = null
            try {
                val effectiveSettings = activeSettings.copy(appLanguage = detected)
                aiRepository.streamReply(
                    prompt = cleanTranscript,
                    history = historySnapshot,
                    settings = effectiveSettings,
                ).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Delta -> {
                            _voiceAssistantState.value = _voiceAssistantState.value.copy(
                                aiResponseText = chunk.accumulatedText,
                            )
                        }
                        is AiStreamChunk.Complete -> {
                            finalChunk = chunk
                        }
                    }
                }

                val completed = finalChunk
                    ?: throw IllegalStateException("No response received from selected AI model.")

                val assistantMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ASSISTANT,
                    text = completed.finalText,
                    modelLabel = completed.modelLabel,
                    isError = false,
                )
                chatHistoryRepository.saveMessage(assistantMessage)

                val replyLang = LanguageDetector.detectLanguage(
                    text = completed.finalText,
                    mode = activeSettings.voiceAssistantLanguageMode,
                    fallbackLanguage = detected,
                )
                val ttsReady = voicePlayer.state.value.isReady
                val muted = _voiceAssistantState.value.isMuted

                _voiceAssistantState.value = _voiceAssistantState.value.copy(
                    aiResponseText = completed.finalText,
                    detectedLanguage = replyLang,
                    phase = if (!muted && ttsReady) VoiceAssistantPhase.SPEAKING else VoiceAssistantPhase.IDLE,
                    errorMessage = if (!ttsReady && !muted) {
                        AppStringsProvider.get(activeSettings.appLanguage).ttsUnavailableMessage
                    } else {
                        null
                    },
                )

                if (!muted && ttsReady) {
                    voicePlayer.speak(
                        text = completed.finalText,
                        messageId = "$VOICE_UTTERANCE_PREFIX${assistantMessage.id}",
                        fallbackLanguage = replyLang,
                        speechRate = activeSettings.speechRate,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is DkJarvisServerException && e.isServerUnreachable) {
                    _dkJarvisServerState.value = _dkJarvisServerState.value.copy(
                        status = DkJarvisConnectionStatus.OFFLINE,
                        detailMessage = e.localizedMessage,
                        isAuthError = false,
                    )
                }
                val errMsg = e.localizedMessage ?: "Voice AI request failed."
                _voiceAssistantState.value = _voiceAssistantState.value.copy(
                    phase = VoiceAssistantPhase.IDLE,
                    isConversationActive = false,
                    errorMessage = errMsg,
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voicePlayer.shutdown()
        generationJob?.cancel()
        voiceGenerationJob?.cancel()
        kotlinx.coroutines.runBlocking {
            localLlmEngine.unloadModel()
        }
    }

    companion object {
        private const val TAG = "JarvisViewModel"
        const val TEST_VOICE_ID = "__test_voice__"
        const val VOICE_UTTERANCE_PREFIX = "__voice_assistant_"

        fun factory(
            aiRepository: AiRepository,
            settingsRepository: SettingsRepository,
            chatHistoryRepository: ChatHistoryRepository,
            localModelRepository: LocalModelRepository,
            localLlmEngine: LocalLlmEngine,
            apiKeyStorage: ApiKeyStorage,
            remoteAiClient: RemoteAiClient,
            modelDownloadManager: ModelDownloadManager?,
            modelFileImporter: LocalModelFileImporter?,
            resourceChecker: DeviceResourceChecker?,
            voicePlayer: VoicePlayer,
            dkJarvisServerClient: DkJarvisServerClient = OkHttpDkJarvisServerClient(),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return JarvisViewModel(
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
                    voicePlayer = voicePlayer,
                    dkJarvisServerClient = dkJarvisServerClient,
                ) as T
            }
        }
    }
}
