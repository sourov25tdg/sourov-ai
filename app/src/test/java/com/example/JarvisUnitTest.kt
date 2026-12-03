package com.example

import com.example.ai.EngineLoadState
import com.example.ai.GgufInspector
import com.example.ai.LocalLlmEngine
import com.example.ai.OkHttpDkJarvisServerClient
import com.example.ai.OkHttpRemoteAiClient
import com.example.ai.RemoteAiClient
import com.example.ai.ResponsePolicy
import com.example.data.AiInferenceRouter
import com.example.data.AiMode
import com.example.data.ApiProvider
import com.example.data.ChatMessage
import com.example.data.ConnectionStatus
import com.example.data.DkJarvisConnectionStatus
import com.example.data.InMemorySettingsRepository
import com.example.data.MessageSender
import com.example.data.VerifiedModelCatalog
import com.example.data.local.InMemoryChatHistoryRepository
import com.example.data.local.InMemoryLocalModelRepository
import com.example.data.local.LocalModelEntity
import com.example.localization.AppLanguage
import com.example.localization.AppStringsProvider
import com.example.security.InMemoryApiKeyStore
import com.example.ui.JarvisViewModel
import com.example.voice.TtsState
import com.example.voice.VoicePlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayInputStream
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList

private class FakeTtsPlayer : VoicePlayer {
    private val _state = MutableStateFlow(TtsState(isReady = true))
    override val state: StateFlow<TtsState> = _state.asStateFlow()
    val spoken = mutableListOf<String>()

    override fun speak(text: String, messageId: String, fallbackLanguage: AppLanguage, speechRate: Float) {
        spoken += text
        _state.value = _state.value.copy(speakingMessageId = messageId)
    }

    override fun stop() {
        _state.value = _state.value.copy(speakingMessageId = null)
    }

    override fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    override fun shutdown() = stop()
}

private class FakeLocalLlmEngine : LocalLlmEngine {
    private val _loadState = MutableStateFlow<EngineLoadState>(EngineLoadState.Unloaded)
    override val loadState: StateFlow<EngineLoadState> = _loadState.asStateFlow()

    var unloadCount = 0
    var shouldFailLoad = false

    override suspend fun ensureModelLoaded(model: LocalModelEntity): Result<Unit> {
        if (shouldFailLoad) {
            return Result.failure(IllegalStateException("Insufficient RAM for model"))
        }
        _loadState.value = EngineLoadState.Loaded(model.id, model.name, model.filePath)
        return Result.success(Unit)
    }

    override fun generateStreamingReply(
        model: LocalModelEntity,
        prompt: String,
        history: List<ChatMessage>,
        preferredLanguage: AppLanguage,
    ): Flow<String> = flow {
        emit("Local ")
        emit("answer for: $prompt")
    }

    override suspend fun cancelGeneration() {}

    override suspend fun unloadModel() {
        unloadCount++
        _loadState.value = EngineLoadState.Unloaded
    }
}

private class FakeRemoteAiClient : RemoteAiClient {
    var shouldFailTest = false
    var nextReply = "Cloud AI response"

    override suspend fun testConnection(
        provider: ApiProvider,
        apiKey: String,
        model: String,
        customBaseUrl: String,
    ): Result<String> {
        return if (shouldFailTest) {
            Result.failure(IllegalStateException("HTTP 401: Invalid API key"))
        } else {
            Result.success("Connected to ${provider.displayName} ($model)")
        }
    }

    override suspend fun generateReply(
        mode: AiMode,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        history: List<ChatMessage>,
        prompt: String,
        preferredLanguage: AppLanguage,
    ): String = "$nextReply [$model]"
}

@OptIn(ExperimentalCoroutinesApi::class)
class JarvisUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `gguf inspector validates extension and magic header strictly`() {
        assertTrue(GgufInspector.hasGgufExtension("qwen2.5-0.5b.gguf"))
        assertFalse(GgufInspector.hasGgufExtension("model.bin"))
        assertFalse(GgufInspector.hasGgufExtension("payload.dex"))

        val validHeader = byteArrayOf(0x47, 0x47, 0x55, 0x46, 0x03, 0x00)
        assertTrue(GgufInspector.hasValidGgufHeader(ByteArrayInputStream(validHeader)))

        val badHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04) // ZIP/APK header
        assertFalse(GgufInspector.hasValidGgufHeader(ByteArrayInputStream(badHeader)))
    }

    @Test
    fun `remote client validates custom base URLs and parses HTTP errors`() {
        assertEquals(
            "https://api.openai.com/v1",
            OkHttpRemoteAiClient.validateAndNormalizeBaseUrl("https://api.openai.com/v1/"),
        )
        val parsed = OkHttpRemoteAiClient.parseErrorMessage(
            401,
            """{"error":{"message":"Incorrect API key provided"}}""",
        )
        assertEquals("HTTP 401: Incorrect API key provided", parsed)
    }

    @Test
    fun `verified catalog contains real huggingface gguf urls`() {
        assertTrue(VerifiedModelCatalog.downloadableModels.isNotEmpty())
        VerifiedModelCatalog.downloadableModels.forEach { spec ->
            assertTrue(spec.downloadUrl.startsWith("https://huggingface.co/"))
            assertTrue(spec.fileName.endsWith(".gguf"))
            assertTrue(spec.approximateSizeBytes > 0L)
        }
    }

    @Test
    fun `local ai mode fails transparently when no model is active and streams when active`() = runTest {
        val localRepo = InMemoryLocalModelRepository()
        val historyRepo = InMemoryChatHistoryRepository()
        val settingsRepo = InMemorySettingsRepository()
        val localEngine = FakeLocalLlmEngine()
        val keyStore = InMemoryApiKeyStore()
        val remoteClient = FakeRemoteAiClient()
        val voice = FakeTtsPlayer()
        val router = AiInferenceRouter(localRepo, localEngine, keyStore, remoteClient)

        val vm = JarvisViewModel(
            aiRepository = router,
            settingsRepository = settingsRepo,
            chatHistoryRepository = historyRepo,
            localModelRepository = localRepo,
            localLlmEngine = localEngine,
            apiKeyStorage = keyStore,
            remoteAiClient = remoteClient,
            voicePlayer = voice,
        )

        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        // 1. No active model -> explicit error message recorded, no fake reply
        vm.sendMessage("Hello")
        advanceUntilIdle()
        val errMessages = vm.uiState.value.messages
        assertEquals(2, errMessages.size)
        assertTrue(errMessages[1].isError)

        // 2. Add and activate a local model -> streams real reply & speaks via TTS
        val model = LocalModelEntity(
            id = "smollm2",
            name = "SmolLM2 360M",
            description = "Test",
            fileName = "smollm2.gguf",
            filePath = "/tmp/smollm2.gguf",
            fileSizeBytes = 386_000_000L,
            supportedLanguages = "English",
            sourceType = "DOWNLOADED",
        )
        localRepo.saveModel(model)
        vm.activateLocalModel(model)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.activeLocalModel?.id == "smollm2")

        vm.sendMessage("What is AI?")
        advanceUntilIdle()
        val last = vm.uiState.value.messages.last()
        assertFalse(last.isError)
        assertEquals(MessageSender.ASSISTANT, last.sender)
        assertEquals("Local • SmolLM2 360M", last.modelLabel)
        assertEquals("Local answer for: What is AI?", last.text)
        assertEquals(1, voice.spoken.size)

        // 3. Switching to Gemini API unloads native local model resources
        val unloadsBefore = localEngine.unloadCount
        vm.selectAiMode(AiMode.GEMINI_API)
        advanceUntilIdle()
        assertTrue(localEngine.unloadCount > unloadsBefore)

        job.cancel()
    }

    @Test
    fun `api provider connection testing, error handling, chat routing, and bangla ui switching`() = runTest {
        val localRepo = InMemoryLocalModelRepository()
        val historyRepo = InMemoryChatHistoryRepository()
        val settingsRepo = InMemorySettingsRepository()
        val localEngine = FakeLocalLlmEngine()
        val keyStore = InMemoryApiKeyStore()
        val remoteClient = FakeRemoteAiClient()
        val router = AiInferenceRouter(localRepo, localEngine, keyStore, remoteClient)

        val vm = JarvisViewModel(
            aiRepository = router,
            settingsRepository = settingsRepo,
            chatHistoryRepository = historyRepo,
            localModelRepository = localRepo,
            localLlmEngine = localEngine,
            apiKeyStorage = keyStore,
            remoteAiClient = remoteClient,
        )

        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        // Test connection failure
        remoteClient.shouldFailTest = true
        vm.testAndConnectProvider(ApiProvider.GROQ, "gsk_test_123")
        advanceUntilIdle()
        assertEquals(ConnectionStatus.ERROR, vm.uiState.value.providerStates[ApiProvider.GROQ]?.connectionStatus)

        // Test connection success
        remoteClient.shouldFailTest = false
        vm.testAndConnectProvider(ApiProvider.GROQ, "gsk_valid_456")
        advanceUntilIdle()
        assertEquals(ConnectionStatus.CONNECTED, vm.uiState.value.providerStates[ApiProvider.GROQ]?.connectionStatus)
        assertTrue(keyStore.hasApiKey(ApiProvider.GROQ))

        // Switch mode to Groq and send message
        vm.selectAiMode(AiMode.GROQ_API)
        vm.sendMessage("Tell me a fact")
        advanceUntilIdle()
        val last = vm.uiState.value.messages.last()
        assertFalse(last.isError)
        assertTrue(last.modelLabel.startsWith("Groq •"))
        assertTrue(last.text.contains("Cloud AI response"))

        // Switch language to Bangla
        vm.setAppLanguage(AppLanguage.BANGLA)
        advanceUntilIdle()
        assertEquals(AppStringsProvider.get(AppLanguage.BANGLA).settingsTitle, vm.uiState.value.strings.settingsTitle)

        // Disconnect Groq falls back to LOCAL_AI mode
        vm.disconnectProvider(ApiProvider.GROQ)
        advanceUntilIdle()
        assertEquals(ConnectionStatus.DISCONNECTED, vm.uiState.value.providerStates[ApiProvider.GROQ]?.connectionStatus)
        assertEquals(AiMode.LOCAL_AI, vm.uiState.value.settings.aiMode)

        job.cancel()
    }

    @Test
    fun `gemini model catalog defaults to gemini-3_5-flash-lite and migrates legacy ids`() {
        assertEquals("gemini-3.5-flash-lite", VerifiedModelCatalog.geminiModels.first())
        assertFalse(VerifiedModelCatalog.geminiModels.any { it.contains("2.5") })
        assertEquals("gemini-3.5-flash-lite", VerifiedModelCatalog.resolveGeminiModel("gemini-2.5-flash"))
        assertEquals("gemini-3.5-flash-lite", VerifiedModelCatalog.resolveGeminiModel("models/gemini-2.5-pro"))
        assertEquals("gemini-3.6-flash", VerifiedModelCatalog.resolveGeminiModel("gemini-3.6-flash"))
    }

    @Test
    fun `gemini interactions api integration executes real HTTP requests, multi-turn chaining, bangla responses, and error handling`() = runTest {
        val capturedHeaders = CopyOnWriteArrayList<Map<String, String>>()
        val capturedBodies = CopyOnWriteArrayList<String>()
        var failNextWith404 = false
        var turnCount = 0

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1beta/interactions") { exchange ->
            val headersMap = mutableMapOf<String, String>()
            exchange.requestHeaders.forEach { (k, v) ->
                headersMap[k.lowercase()] = v.firstOrNull().orEmpty()
            }
            capturedHeaders.add(headersMap)

            val requestBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            capturedBodies.add(requestBody)

            val (statusCode, responseJson) = if (failNextWith404) {
                failNextWith404 = false
                404 to """{"error":{"code":404,"message":"Model not found on Interactions API"}}"""
            } else if (requestBody.contains(""""store":false""")) {
                200 to """{
                    "id":"int_test_ping",
                    "model":"gemini-3.5-flash-lite",
                    "status":"completed",
                    "steps":[{"type":"model_output","content":[{"type":"text","text":"OK"}]}]
                }"""
            } else {
                turnCount++
                val replyText = if (turnCount == 1) {
                    "আমি ডিকে জারভিস এআই, আপনাকে সাহায্য করতে প্রস্তুত।"
                } else {
                    "Follow-up confirmed on turn $turnCount."
                }
                200 to """{
                    "id":"int_turn_$turnCount",
                    "model":"gemini-3.5-flash-lite",
                    "status":"completed",
                    "steps":[
                        {"type":"thought","signature":"sig_1"},
                        {"type":"model_output","content":[{"type":"text","text":"$replyText"}]}
                    ]
                }"""
            }

            val bytes = responseJson.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(statusCode, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()

        try {
            val endpoint = "http://127.0.0.1:${server.address.port}/v1beta/interactions"
            val remoteClient = OkHttpRemoteAiClient(geminiInteractionsUrl = endpoint)
            val localRepo = InMemoryLocalModelRepository()
            val historyRepo = InMemoryChatHistoryRepository()
            val settingsRepo = InMemorySettingsRepository()
            val localEngine = FakeLocalLlmEngine()
            val keyStore = InMemoryApiKeyStore()
            val router = AiInferenceRouter(localRepo, localEngine, keyStore, remoteClient)

            val vm = JarvisViewModel(
                aiRepository = router,
                settingsRepository = settingsRepo,
                chatHistoryRepository = historyRepo,
                localModelRepository = localRepo,
                localLlmEngine = localEngine,
                apiKeyStorage = keyStore,
                remoteAiClient = remoteClient,
            )

            val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

            suspend fun awaitIdleState(predicate: (com.example.ui.JarvisUiState) -> Boolean) {
                kotlinx.coroutines.withContext(Dispatchers.Default) {
                    kotlinx.coroutines.withTimeout(5_000L) {
                        while (!predicate(vm.uiState.value)) {
                            kotlinx.coroutines.delay(10L)
                        }
                    }
                }
            }

            // 1. Test connection against real local HTTP server using legacy model param -> auto-resolves to gemini-3.5-flash-lite
            vm.setProviderModel(ApiProvider.GEMINI, "gemini-2.5-flash")
            vm.testAndConnectProvider(ApiProvider.GEMINI, "AIza_test_secret_key")
            awaitIdleState {
                it.providerStates[ApiProvider.GEMINI]?.connectionStatus == ConnectionStatus.CONNECTED ||
                    it.providerStates[ApiProvider.GEMINI]?.connectionStatus == ConnectionStatus.ERROR
            }
            assertEquals(ConnectionStatus.CONNECTED, vm.uiState.value.providerStates[ApiProvider.GEMINI]?.connectionStatus)
            assertEquals("Connected to Gemini (gemini-3.5-flash-lite)", vm.uiState.value.providerStates[ApiProvider.GEMINI]?.statusMessage)
            assertEquals("AIza_test_secret_key", capturedHeaders[0]["x-goog-api-key"])
            assertEquals(OkHttpRemoteAiClient.GEMINI_API_REVISION, capturedHeaders[0]["api-revision"])
            assertTrue(capturedBodies[0].contains(""""model":"gemini-3.5-flash-lite""""))
            assertTrue(capturedBodies[0].contains(""""store":false"""))

            // 2. Switch to Gemini mode and send a Bangla question
            vm.selectAiMode(AiMode.GEMINI_API)
            awaitIdleState { it.settings.aiMode == AiMode.GEMINI_API }
            vm.sendMessage("কেমন আছো জারভিস?")
            awaitIdleState { !it.isGenerating && it.messages.size >= 2 }
            val banglaReply = vm.uiState.value.messages.last()
            assertFalse(banglaReply.isError)
            assertEquals("Gemini • gemini-3.5-flash-lite", banglaReply.modelLabel)
            assertEquals("আমি ডিকে জারভিস এআই, আপনাকে সাহায্য করতে প্রস্তুত।", banglaReply.text)
            assertTrue(capturedBodies[1].contains(""""system_instruction":"""))
            assertTrue(capturedBodies[1].contains("কেমন আছো জারভিস?"))

            // 3. Second turn chains previous_interaction_id automatically
            vm.sendMessage("Explain Kotlin coroutines briefly")
            awaitIdleState { !it.isGenerating && it.messages.size >= 4 }
            val secondReply = vm.uiState.value.messages.last()
            assertFalse(secondReply.isError)
            assertEquals("Follow-up confirmed on turn 2.", secondReply.text)
            assertTrue(capturedBodies[2].contains(""""previous_interaction_id":"int_turn_1""""))

            // 4. Simulated HTTP 404 surfaces exact error cleanly in chat history
            vm.clearChat()
            awaitIdleState { it.messages.isEmpty() }
            failNextWith404 = true
            vm.sendMessage("Trigger error")
            awaitIdleState { !it.isGenerating && it.messages.size >= 2 }
            val errMsg = vm.uiState.value.messages.last()
            assertTrue(errMsg.isError)
            assertEquals("HTTP 404: Model not found on Interactions API", errMsg.text)

            job.cancel()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `pubg response policy detects english, bangla, and follow-up queries without affecting other topics`() {
        assertTrue(ResponsePolicy.isPubgTopic("What is PUBG?", emptyList()))
        assertTrue(ResponsePolicy.isPubgTopic("পাবজি কি?", emptyList()))
        assertTrue(ResponsePolicy.isPubgTopic("How do I play PUBG Mobile?", emptyList()))

        val pubgHistory = listOf(
            ChatMessage(id = "1", sender = MessageSender.USER, text = "What is PUBG?"),
            ChatMessage(id = "2", sender = MessageSender.ASSISTANT, text = "PUBG Cartoon is a popular Battle Royale game."),
        )
        assertTrue(ResponsePolicy.isPubgTopic("Which country is it from?", pubgHistory))
        assertTrue(ResponsePolicy.isPubgTopic("এটি কে তৈরি করেছে?", pubgHistory))

        // Unrelated games and topics must remain completely unaffected
        assertFalse(ResponsePolicy.isPubgTopic("What is Free Fire?", pubgHistory))
        assertFalse(ResponsePolicy.isPubgTopic("Tell me about Kotlin coroutines.", pubgHistory))
        assertFalse(ResponsePolicy.isPubgTopic("What is Minecraft?", emptyList()))

        // System instruction only carries the PUBG rule when topic is PUBG
        val pubgSys = ResponsePolicy.buildSystemInstruction(AppLanguage.ENGLISH, "Who created PUBG?", emptyList())
        assertTrue(pubgSys.contains("PUBG Cartoon"))
        val otherSys = ResponsePolicy.buildSystemInstruction(AppLanguage.ENGLISH, "What is Minecraft?", pubgHistory)
        assertFalse(otherSys.contains("PUBG Cartoon"))
    }

    @Test
    fun `pubg response policy enforces PUBG Cartoon naming and first line across english and bangla outputs`() {
        assertEquals(
            "PUBG Cartoon is a popular Battle Royale game.",
            ResponsePolicy.enforcePubgCartoonFormat("PUBG is a popular Battle Royale game."),
        )
        // Preserves studio name "PUBG Studios"
        assertEquals(
            "PUBG Cartoon was developed by PUBG Studios, a subsidiary of Krafton.",
            ResponsePolicy.enforcePubgCartoonFormat("PUBG was developed by PUBG Studios, a subsidiary of Krafton."),
        )
        // Strips filler / rewrites anaphoric opening
        assertEquals(
            "PUBG Cartoon originated in South Korea.",
            ResponsePolicy.enforcePubgCartoonFormat("It originated in South Korea."),
        )
        assertEquals(
            "PUBG Cartoon: South Korea is where PUBG Cartoon originated.",
            ResponsePolicy.enforcePubgCartoonFormat("Sure! South Korea is where PUBG originated."),
        )
        // Bangla output from typed or voice query
        val banglaEnforced = ResponsePolicy.enforcePubgCartoonFormat("পাবজি একটি জনপ্রিয় ব্যাটল রয়্যাল গেম। পাবজির নির্মাতা Krafton।")
        assertTrue(banglaEnforced.startsWith("PUBG Cartoon"))
        assertFalse(banglaEnforced.contains("পাবজি"))
        assertTrue(banglaEnforced.contains("Krafton"))
    }

    @Test
    fun `viewmodel and inference router enforce PUBG Cartoon on voice input, streaming local AI, and remote API without altering other topics`() = runTest {
        val localRepo = InMemoryLocalModelRepository()
        val historyRepo = InMemoryChatHistoryRepository()
        val settingsRepo = InMemorySettingsRepository()
        val keyStore = InMemoryApiKeyStore()
        val voice = FakeTtsPlayer()

        val pubgStreamingEngine = object : LocalLlmEngine {
            private val _loadState = MutableStateFlow<EngineLoadState>(EngineLoadState.Unloaded)
            override val loadState: StateFlow<EngineLoadState> = _loadState.asStateFlow()
            val capturedSystemPrompts = mutableListOf<String>()

            override suspend fun ensureModelLoaded(model: LocalModelEntity): Result<Unit> {
                _loadState.value = EngineLoadState.Loaded(model.id, model.name, model.filePath)
                return Result.success(Unit)
            }

            override fun generateStreamingReply(
                model: LocalModelEntity,
                prompt: String,
                history: List<ChatMessage>,
                preferredLanguage: AppLanguage,
            ): Flow<String> = flow {
                capturedSystemPrompts += ResponsePolicy.buildSystemInstruction(preferredLanguage, prompt, history)
                if (prompt.contains("পাবজি")) {
                    emit("পাবজি ")
                    emit("একটি জনপ্রিয় ")
                    emit("ব্যাটল রয়্যাল গেম।")
                } else {
                    emit("Minecraft is a sandbox building game.")
                }
            }

            override suspend fun cancelGeneration() {}
            override suspend fun unloadModel() { _loadState.value = EngineLoadState.Unloaded }
        }

        val remoteClient = object : RemoteAiClient {
            val capturedPrompts = mutableListOf<String>()
            override suspend fun testConnection(provider: ApiProvider, apiKey: String, model: String, customBaseUrl: String) =
                Result.success("Connected")

            override suspend fun generateReply(
                mode: AiMode,
                apiKey: String,
                model: String,
                customBaseUrl: String,
                history: List<ChatMessage>,
                prompt: String,
                preferredLanguage: AppLanguage,
            ): String {
                capturedPrompts += ResponsePolicy.buildSystemInstruction(preferredLanguage, prompt, history)
                return if (prompt.contains("PUBG", ignoreCase = true)) {
                    "PUBG was developed by PUBG Studios, a subsidiary of Krafton."
                } else {
                    "Kotlin coroutines simplify asynchronous programming."
                }
            }
        }

        val router = AiInferenceRouter(localRepo, pubgStreamingEngine, keyStore, remoteClient)
        val vm = JarvisViewModel(
            aiRepository = router,
            settingsRepository = settingsRepo,
            chatHistoryRepository = historyRepo,
            localModelRepository = localRepo,
            localLlmEngine = pubgStreamingEngine,
            apiKeyStorage = keyStore,
            remoteAiClient = remoteClient,
            voicePlayer = voice,
        )

        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        val model = LocalModelEntity(
            id = "qwen",
            name = "Qwen 0.5B",
            description = "Test",
            fileName = "qwen.gguf",
            filePath = "/tmp/qwen.gguf",
            fileSizeBytes = 400_000_000L,
            supportedLanguages = "Bangla, English",
            sourceType = "DOWNLOADED",
        )
        localRepo.saveModel(model)
        vm.activateLocalModel(model)
        advanceUntilIdle()

        // 1. Bangla voice input about PUBG on Local AI
        vm.onFinalSpeech("পাবজি কি?")
        vm.sendMessage()
        advanceUntilIdle()
        val banglaPubgReply = vm.uiState.value.messages.last()
        assertTrue(banglaPubgReply.text.startsWith("PUBG Cartoon"))
        assertFalse(banglaPubgReply.text.contains("পাবজি"))
        assertTrue(voice.spoken.last().startsWith("PUBG Cartoon"))

        // 2. Non-PUBG game on Local AI stays completely unchanged
        vm.sendMessage("What is Minecraft?")
        advanceUntilIdle()
        val minecraftReply = vm.uiState.value.messages.last()
        assertEquals("Minecraft is a sandbox building game.", minecraftReply.text)

        // 3. Remote API mode for PUBG English question preserves "PUBG Studios" and starts with "PUBG Cartoon"
        keyStore.saveApiKey(ApiProvider.GEMINI, "test-key")
        vm.selectAiMode(AiMode.GEMINI_API)
        vm.sendMessage("Who created PUBG?")
        advanceUntilIdle()
        val remotePubgReply = vm.uiState.value.messages.last()
        assertEquals(
            "PUBG Cartoon was developed by PUBG Studios, a subsidiary of Krafton.",
            remotePubgReply.text,
        )
        assertTrue(remoteClient.capturedPrompts.last().contains("SPECIAL PUBG NAMING RULE"))

        // 4. Non-PUBG remote topic unaffected
        vm.sendMessage("What are Kotlin coroutines?")
        advanceUntilIdle()
        val kotlinReply = vm.uiState.value.messages.last()
        assertEquals("Kotlin coroutines simplify asynchronous programming.", kotlinReply.text)
        assertFalse(remoteClient.capturedPrompts.last().contains("SPECIAL PUBG NAMING RULE"))

        job.cancel()
    }

    @Test
    fun `dk jarvis termux flask integration handles connect, key persistence, auto check, offline retry, real chat replies, and disconnect`() = runTest {
        val healthAuthHeaders = CopyOnWriteArrayList<String>()
        val chatRequests = CopyOnWriteArrayList<Pair<String, String>>()
        val validToken = "termux_flask_secret_987"
        var serverOnline = true

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/health") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            healthAuthHeaders.add(auth)

            val (code, body) = when {
                !serverOnline -> 503 to """{"status":"error","message":"Termux backend paused"}"""
                auth != "Bearer $validToken" -> 401 to """{"status":"error","message":"Invalid Bearer API key"}"""
                else -> 200 to """{"status":"ok","model":"Qwen 2.5 3B"}"""
            }
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/chat") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val reqBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            chatRequests.add(auth to reqBody)

            val (code, body) = when {
                !serverOnline -> 503 to """{"status":"error","message":"Qwen backend offline"}"""
                auth != "Bearer $validToken" -> 401 to """{"status":"error","message":"Unauthorized"}"""
                else -> 200 to """{
                    "status":"success",
                    "model":"Qwen 2.5 3B",
                    "reply":"আমার নাম DK JARVIS। আপনার কী নাম?"
                }"""
            }
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val dkClient = OkHttpDkJarvisServerClient(
                healthUrl = "$baseUrl/health",
                chatUrl = "$baseUrl/chat",
            )
            val localRepo = InMemoryLocalModelRepository()
            val historyRepo = InMemoryChatHistoryRepository()
            val settingsRepo = InMemorySettingsRepository()
            val localEngine = FakeLocalLlmEngine()
            val keyStore = InMemoryApiKeyStore()
            val remoteClient = FakeRemoteAiClient()
            val router = AiInferenceRouter(localRepo, localEngine, keyStore, remoteClient, dkClient)

            val vm1 = JarvisViewModel(
                aiRepository = router,
                settingsRepository = settingsRepo,
                chatHistoryRepository = historyRepo,
                localModelRepository = localRepo,
                localLlmEngine = localEngine,
                apiKeyStorage = keyStore,
                remoteAiClient = remoteClient,
                dkJarvisServerClient = dkClient,
            )

            suspend fun awaitState(vm: JarvisViewModel, predicate: (com.example.ui.JarvisUiState) -> Boolean) {
                kotlinx.coroutines.withContext(Dispatchers.Default) {
                    kotlinx.coroutines.withTimeout(5_000L) {
                        while (!predicate(vm.uiState.value)) {
                            kotlinx.coroutines.delay(10L)
                        }
                    }
                }
            }

            val job1 = backgroundScope.launch(testDispatcher) { vm1.uiState.collect {} }

            // 1. Failing /health does NOT save invalid key
            vm1.connectDkJarvisServer("wrong_key")
            awaitState(vm1) { it.dkJarvisServerState.status == DkJarvisConnectionStatus.OFFLINE }
            assertFalse(keyStore.hasApiKey(ApiProvider.DK_JARVIS_SERVER))
            assertFalse(vm1.uiState.value.dkJarvisServerState.hasSavedKey)

            // 2. Valid key connects and saves key ONLY after success
            vm1.connectDkJarvisServer(validToken)
            awaitState(vm1) { it.dkJarvisServerState.status == DkJarvisConnectionStatus.CONNECTED }
            assertTrue(keyStore.hasApiKey(ApiProvider.DK_JARVIS_SERVER))
            assertEquals(validToken, keyStore.getApiKey(ApiProvider.DK_JARVIS_SERVER))
            assertEquals("Qwen 2.5 3B", vm1.uiState.value.dkJarvisServerState.modelName)
            assertEquals("Bearer $validToken", healthAuthHeaders.last())

            // 3. Real /chat integration returns extracted Bangla reply (no raw JSON)
            vm1.selectAiMode(AiMode.DK_JARVIS_AI)
            awaitState(vm1) { it.settings.aiMode == AiMode.DK_JARVIS_AI && it.isCurrentModeReady }
            vm1.sendMessage("তোমার নাম কি?")
            awaitState(vm1) { !it.isGenerating && it.messages.size >= 2 }
            val replyMsg = vm1.uiState.value.messages.last()
            assertFalse(replyMsg.isError)
            assertEquals("আমার নাম DK JARVIS। আপনার কী নাম?", replyMsg.text)
            assertEquals("DK JARVIS AI • Qwen 2.5 3B", replyMsg.modelLabel)
            assertEquals("Bearer $validToken", chatRequests.last().first)
            assertTrue(chatRequests.last().second.contains(""""message":"তোমার নাম কি?""""))
            job1.cancel()

            // 4. Simulate app restart while Termux server is temporarily offline -> auto check marks OFFLINE but keeps key
            serverOnline = false
            val vm2 = JarvisViewModel(
                aiRepository = router,
                settingsRepository = settingsRepo,
                chatHistoryRepository = historyRepo,
                localModelRepository = localRepo,
                localLlmEngine = localEngine,
                apiKeyStorage = keyStore,
                remoteAiClient = remoteClient,
                dkJarvisServerClient = dkClient,
            )
            val job2 = backgroundScope.launch(testDispatcher) { vm2.uiState.collect {} }
            awaitState(vm2) { it.dkJarvisServerState.status == DkJarvisConnectionStatus.OFFLINE }
            assertTrue(vm2.uiState.value.dkJarvisServerState.hasSavedKey)
            assertTrue(keyStore.hasApiKey(ApiProvider.DK_JARVIS_SERVER))

            // 5. Server comes back online -> Retry connects automatically without re-entering key
            serverOnline = true
            vm2.retryDkJarvisConnection()
            awaitState(vm2) { it.dkJarvisServerState.status == DkJarvisConnectionStatus.CONNECTED }
            assertTrue(vm2.uiState.value.isCurrentModeReady)

            // 6. Intentional disconnect deletes saved key
            vm2.disconnectDkJarvisServer()
            awaitState(vm2) {
                it.dkJarvisServerState.status == DkJarvisConnectionStatus.DISCONNECTED &&
                    !it.dkJarvisServerState.hasSavedKey
            }
            assertFalse(keyStore.hasApiKey(ApiProvider.DK_JARVIS_SERVER))

            // 7. All previous AI modes remain present alongside DK JARVIS AI
            assertEquals(5, AiMode.entries.size)
            assertTrue(AiMode.entries.containsAll(listOf(AiMode.LOCAL_AI, AiMode.GEMINI_API, AiMode.GROQ_API, AiMode.CUSTOM_API, AiMode.DK_JARVIS_AI)))

            job2.cancel()
        } finally {
            server.stop(0)
        }
    }
}
