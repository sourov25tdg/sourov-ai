package com.example

import com.example.ai.EngineLoadState
import com.example.ai.LocalLlmEngine
import com.example.ai.RemoteAiClient
import com.example.data.AiInferenceRouter
import com.example.data.AiMode
import com.example.data.ApiProvider
import com.example.data.ChatMessage
import com.example.data.InMemorySettingsRepository
import com.example.data.TtsVoiceOption
import com.example.data.VoiceAssistantLanguageMode
import com.example.data.local.InMemoryChatHistoryRepository
import com.example.data.local.InMemoryLocalModelRepository
import com.example.data.local.LocalModelEntity
import com.example.localization.AppLanguage
import com.example.security.InMemoryApiKeyStore
import com.example.studio.AiTaskStatus
import com.example.studio.AiTaskType
import com.example.studio.ManagedServerStatus
import com.example.studio.OkHttpExecutionSandboxClient
import com.example.studio.ProjectArtifactParser
import com.example.studio.ProjectFramework
import com.example.studio.SandboxConnectionStatus
import com.example.studio.StudioViewModel
import com.example.studio.WorkspaceManager
import com.example.ui.JarvisViewModel
import com.example.ui.VoiceAssistantPhase
import com.example.ui.theme.ThemeMode
import com.example.voice.LanguageDetector
import com.example.voice.TtsState
import com.example.voice.VoicePlayer
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

private class FakeVoiceAssistantPlayer : VoicePlayer {
    private val _state = MutableStateFlow(
        TtsState(
            isReady = true,
            availableVoices = listOf(
                TtsVoiceOption("bn-bd-x-default", "bn-BD", "Bangla (BD)", false),
                TtsVoiceOption("en-us-x-default", "en-US", "English (US)", false),
            ),
        ),
    )
    override val state: StateFlow<TtsState> = _state.asStateFlow()
    val spokenCalls = mutableListOf<Triple<String, AppLanguage, String>>()

    override fun speak(text: String, messageId: String, fallbackLanguage: AppLanguage, speechRate: Float) {
        if (_state.value.isMuted) return
        spokenCalls += Triple(text, fallbackLanguage, messageId)
        _state.value = _state.value.copy(speakingMessageId = messageId)
    }

    fun finishUtterance() {
        _state.value = _state.value.copy(speakingMessageId = null)
    }

    override fun stop() {
        _state.value = _state.value.copy(speakingMessageId = null)
    }

    override fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    override fun shutdown() = stop()

    override fun setMuted(muted: Boolean) {
        _state.value = _state.value.copy(
            isMuted = muted,
            speakingMessageId = if (muted) null else _state.value.speakingMessageId,
        )
    }

    override fun setPreferredVoice(voiceName: String) {
        _state.value = _state.value.copy(selectedVoiceName = voiceName)
    }
}

private class StudioTestLocalEngine(
    private val delayMillis: Long = 0L,
    private val replyOverride: String? = null,
) : LocalLlmEngine {
    private val _loadState = MutableStateFlow<EngineLoadState>(EngineLoadState.Unloaded)
    override val loadState: StateFlow<EngineLoadState> = _loadState.asStateFlow()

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
        if (delayMillis > 0L) {
            delay(delayMillis)
        }
        val text = replyOverride ?: when {
            prompt.contains("আজকের") || preferredLanguage == AppLanguage.BANGLA ->
                "আজকের দিনটি কাজের জন্য দারুণ। আমি সাহায্য করতে প্রস্তুত।"
            else ->
                """
                Here is your generated Flask endpoint:
                <<<FILE: app.py>>>
                from flask import Flask, jsonify
                app = Flask(__name__)

                @app.get("/api/ping")
                def ping():
                    return jsonify({"ok": True})

                if __name__ == "__main__":
                    app.run(host="127.0.0.1", port=8105)
                <<<END_FILE>>>
                """.trimIndent()
        }
        emit(text)
    }

    override suspend fun cancelGeneration() {}
    override suspend fun unloadModel() {
        _loadState.value = EngineLoadState.Unloaded
    }
}

private class DummyRemoteClient : RemoteAiClient {
    override suspend fun testConnection(provider: ApiProvider, apiKey: String, model: String, customBaseUrl: String) =
        Result.success("OK")

    override suspend fun generateReply(
        mode: AiMode,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        history: List<ChatMessage>,
        prompt: String,
        preferredLanguage: AppLanguage,
    ) = "Remote OK"
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudioUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        tempDir = Files.createTempDirectory("dk_jarvis_studio_test").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    @Test
    fun `language detector handles auto bangla, english, forced modes, and recognizer locales`() {
        assertEquals(
            AppLanguage.BANGLA,
            LanguageDetector.detectLanguage("হ্যালো জারভিস, কেমন আছো?", VoiceAssistantLanguageMode.AUTO, AppLanguage.ENGLISH),
        )
        assertEquals(
            AppLanguage.ENGLISH,
            LanguageDetector.detectLanguage("Build a FastAPI server", VoiceAssistantLanguageMode.AUTO, AppLanguage.BANGLA),
        )
        assertEquals(
            AppLanguage.BANGLA,
            LanguageDetector.detectLanguage("Hello", VoiceAssistantLanguageMode.BANGLA, AppLanguage.ENGLISH),
        )
        assertEquals(
            AppLanguage.ENGLISH,
            LanguageDetector.detectLanguage("বাংলা", VoiceAssistantLanguageMode.ENGLISH, AppLanguage.BANGLA),
        )
        assertEquals(
            "bn-BD",
            LanguageDetector.resolveSpeechRecognizerLocale(VoiceAssistantLanguageMode.BANGLA, "en-US", AppLanguage.ENGLISH),
        )
        assertEquals(
            "en-US",
            LanguageDetector.resolveSpeechRecognizerLocale(VoiceAssistantLanguageMode.AUTO, "bn-BD", AppLanguage.ENGLISH),
        )
    }

    @Test
    fun `voice assistant reports unavailable honestly, handles bangla conversation, mute, continuous restart, and theme mode`() = runTest {
        val localRepo = InMemoryLocalModelRepository()
        val historyRepo = InMemoryChatHistoryRepository()
        val settingsRepo = InMemorySettingsRepository()
        val localEngine = StudioTestLocalEngine()
        val keyStore = InMemoryApiKeyStore()
        val remoteClient = DummyRemoteClient()
        val voice = FakeVoiceAssistantPlayer()
        val router = AiInferenceRouter(localRepo, localEngine, keyStore, remoteClient)

        val model = LocalModelEntity(
            id = "qwen_va",
            name = "Qwen 2.5 Test",
            description = "Test",
            fileName = "qwen.gguf",
            filePath = "/tmp/qwen.gguf",
            fileSizeBytes = 250_000_000L,
            supportedLanguages = "Bangla, English",
            sourceType = "DOWNLOADED",
            isActive = true,
        )
        localRepo.saveModel(model)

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
        val collectJob = backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        // 1. Unavailable STT never pretends to listen
        vm.setVoiceAssistantSttAvailable(false)
        vm.startVoiceConversation()
        assertFalse(vm.uiState.value.voiceAssistant.isConversationActive)
        assertEquals(VoiceAssistantPhase.UNAVAILABLE, vm.uiState.value.voiceAssistant.phase)

        // 2. Restore STT -> start conversation & process Bangla query
        vm.setVoiceAssistantSttAvailable(true)
        vm.startVoiceConversation()
        assertTrue(vm.uiState.value.voiceAssistant.isConversationActive)
        assertEquals(VoiceAssistantPhase.LISTENING, vm.uiState.value.voiceAssistant.phase)

        vm.onVoiceAssistantFinal("আজকের পরিকল্পনা বলো")
        advanceUntilIdle()
        val vaAfterReply = vm.uiState.value.voiceAssistant
        assertEquals(AppLanguage.BANGLA, vaAfterReply.detectedLanguage)
        assertTrue(vaAfterReply.aiResponseText.contains("দারুণ"))
        assertEquals(VoiceAssistantPhase.SPEAKING, vaAfterReply.phase)
        assertEquals(1, voice.spokenCalls.size)
        assertEquals(AppLanguage.BANGLA, voice.spokenCalls.first().second)

        // 3. Completing utterance increments continuous autoRestartCounter
        val restartBefore = vm.uiState.value.voiceAssistant.autoRestartCounter
        voice.finishUtterance()
        advanceUntilIdle()
        assertEquals(restartBefore + 1, vm.uiState.value.voiceAssistant.autoRestartCounter)

        // 4. Mute prevents speaking while still showing AI text
        vm.toggleVoiceMute()
        assertTrue(vm.uiState.value.voiceAssistant.isMuted)
        vm.onVoiceAssistantFinal("আজকের আবহাওয়া")
        advanceUntilIdle()
        assertEquals(1, voice.spokenCalls.size) // Still 1 because muted

        // 5. Theme mode changes propagate cleanly
        vm.setThemeMode(ThemeMode.LIGHT)
        advanceUntilIdle()
        assertEquals(ThemeMode.LIGHT, vm.uiState.value.settings.themeMode)

        collectJob.cancel()
    }

    @Test
    fun `workspace manager enforces path confinement, creates localhost scaffolds, and persists servers`() = runTest {
        val manager = WorkspaceManager(
            workspaceRoot = File(tempDir, "workspace"),
            serversRegistryFile = File(tempDir, "servers.json"),
        )

        val flaskProject = manager.createProject(
            name = "My Flask API",
            framework = ProjectFramework.FLASK,
            description = "Local REST test",
            port = 8120,
            bindHost = "127.0.0.1",
        )
        assertEquals(ProjectFramework.FLASK, flaskProject.framework)
        assertEquals("127.0.0.1", flaskProject.bindHost)
        val entryContent = manager.readFile(flaskProject.id, "app.py")
        assertTrue(entryContent.contains("127.0.0.1"))
        assertTrue(entryContent.contains("8120"))

        // Path traversal must be blocked
        for (unsafe in listOf("../secret.txt", "../../etc/passwd", "routes/../../escape.py", ".")) {
            try {
                manager.writeFile(flaskProject.id, unsafe, "hacked")
                fail("Expected traversal failure for $unsafe")
            } catch (_: IllegalArgumentException) {
                // Expected
            }
        }

        manager.writeFile(flaskProject.id, "routes/users.py", "def list_users(): return []\n")
        val files = manager.listProjectFiles(flaskProject.id)
        assertTrue(files.any { it.relativePath == "routes/users.py" })
        assertTrue(manager.deleteFile(flaskProject.id, "routes/users.py"))
        assertTrue(manager.deleteProject(flaskProject.id))
    }

    @Test
    fun `artifact parser extracts multi-file changes and flags external network bind warning`() {
        val aiText = """
        Created your FastAPI service:
        <<<FILE: main.py>>>
        import uvicorn
        from fastapi import FastAPI
        app = FastAPI()
        if __name__ == "__main__":
            uvicorn.run(app, host="0.0.0.0", port=8102)
        <<<END_FILE>>>
        <<<FILE: requirements.txt>>>
        fastapi
        uvicorn
        <<<END_FILE>>>
        """.trimIndent()

        val parsed = ProjectArtifactParser.parseAiOutput(
            rawReply = aiText,
            existingFiles = mapOf("main.py" to "# old"),
            fallbackFileName = "main.py",
        )
        assertEquals(2, parsed.files.size)
        assertFalse(parsed.files[0].isNewFile)
        assertTrue(parsed.files[1].isNewFile)
        assertTrue(parsed.hasExternalExposeWarning)
    }

    @Test
    fun `studio viewmodel queues, reviews, applies, saves editor files, and cancels running tasks`() = runTest {
        val localRepo = InMemoryLocalModelRepository()
        val settingsRepo = InMemorySettingsRepository()
        val keyStore = InMemoryApiKeyStore()
        val manager = WorkspaceManager(
            workspaceRoot = File(tempDir, "vm_workspace"),
            serversRegistryFile = File(tempDir, "vm_servers.json"),
        )
        val model = LocalModelEntity(
            id = "qwen_studio",
            name = "Qwen Studio",
            description = "Test",
            fileName = "qwen.gguf",
            filePath = "/tmp/qwen.gguf",
            fileSizeBytes = 250_000_000L,
            supportedLanguages = "Bangla, English",
            sourceType = "DOWNLOADED",
            isActive = true,
        )
        localRepo.saveModel(model)

        val slowEngine = StudioTestLocalEngine(delayMillis = 150L)
        val router = AiInferenceRouter(localRepo, slowEngine, keyStore, DummyRemoteClient())
        val studioVm = StudioViewModel(
            aiRepository = router,
            settingsRepository = settingsRepo,
            apiKeyStorage = keyStore,
            workspaceManager = manager,
            sandboxClient = OkHttpExecutionSandboxClient(),
        )
        val collectJob = backgroundScope.launch(testDispatcher) { studioVm.uiState.collect {} }

        suspend fun awaitStudio(predicate: (com.example.studio.StudioUiState) -> Boolean) {
            withContext(Dispatchers.Default) {
                withTimeout(5_000L) {
                    while (!predicate(studioVm.uiState.value)) {
                        delay(10L)
                    }
                }
            }
        }

        studioVm.createProject("Flask Starter", ProjectFramework.FLASK, "API", port = 8105)
        awaitStudio { it.selectedProject != null }
        val project = studioVm.uiState.value.selectedProject
        assertNotNull(project)

        // 1. Submit AI task -> enters AWAITING_REVIEW -> apply writes app.py cleanly
        studioVm.submitAiTask(AiTaskType.GENERATE_CODE, "Add /api/ping endpoint", project!!.id)
        awaitStudio { it.pendingReviewTasks.isNotEmpty() }
        val reviewTask = studioVm.uiState.value.pendingReviewTasks.first()
        assertEquals(AiTaskStatus.AWAITING_REVIEW, reviewTask.status)
        assertFalse(reviewTask.hasExternalExposeWarning)

        studioVm.applyTaskChanges(reviewTask.id)
        awaitStudio { it.tasks.firstOrNull { t -> t.id == reviewTask.id }?.status == AiTaskStatus.APPLIED }
        assertTrue(manager.readFile(project.id, "app.py").contains("/api/ping"))

        // 2. Live editor dirty state and save
        studioVm.onEditorContentChanged("# updated locally\n")
        assertTrue(studioVm.uiState.value.isEditorDirty)
        studioVm.saveCurrentFile()
        awaitStudio { !it.isEditorDirty }
        assertFalse(studioVm.uiState.value.isEditorDirty)
        assertEquals("# updated locally\n", manager.readFile(project.id, "app.py"))

        // 3. Running task can be cancelled explicitly
        studioVm.submitAiTask(AiTaskType.DEBUG_CODE, "Fix slow task", project.id)
        awaitStudio { it.tasks.firstOrNull()?.status == AiTaskStatus.RUNNING }
        val running = studioVm.uiState.value.tasks.first()
        assertEquals(AiTaskStatus.RUNNING, running.status)
        studioVm.cancelTask(running.id)
        awaitStudio { it.tasks.firstOrNull { t -> t.id == running.id }?.status == AiTaskStatus.CANCELLED }
        val cancelled = studioVm.uiState.value.tasks.first { it.id == running.id }
        assertEquals(AiTaskStatus.CANCELLED, cancelled.status)

        collectJob.cancel()
    }

    @Test
    fun `project backend client enforces port 8098 isolation and integrates all 12 Project Management endpoints`() = runTest {
        // 1. Default & legacy 8097 migration to 8098
        assertEquals("http://127.0.0.1:8098", com.example.data.UserSettings().sandboxBaseUrl)
        assertEquals(
            "http://127.0.0.1:8098",
            com.example.data.DataStoreSettingsRepository.migrateLegacyStudioUrl("http://127.0.0.1:8097"),
        )
        assertEquals(
            "http://127.0.0.1:8098",
            com.example.data.DataStoreSettingsRepository.migrateLegacyStudioUrl("http://localhost:8097/"),
        )

        // 2. Reject AI inference ports (8095, 8096), deprecated 8097, and non-loopback http:// URLs
        val backendClient = OkHttpExecutionSandboxClient()
        for (blockedPort in listOf(8095, 8096, 8097)) {
            val res = backendClient.checkHealth("http://127.0.0.1:$blockedPort", "tok")
            assertEquals(SandboxConnectionStatus.OFFLINE, res.status)
            assertTrue("Expected port $blockedPort rejection detail, got: ${res.detail}", res.detail.contains("8098"))
        }
        val blockedRemoteHttp = backendClient.checkHealth("http://192.168.1.50:8098", "tok")
        assertEquals(SandboxConnectionStatus.OFFLINE, blockedRemoteHttp.status)
        assertTrue(blockedRemoteHttp.detail.contains("loopback", ignoreCase = true))

        // 3. Real loopback HTTP Project Management Server covering all 12 endpoints
        val capturedRequests = CopyOnWriteArrayList<String>()
        val remoteProjects = LinkedHashMap<String, String>() // name -> framework
        val remoteFolders = LinkedHashMap<String, MutableSet<String>>()
        val remoteFiles = LinkedHashMap<String, LinkedHashMap<String, String>>()

        remoteProjects["remote-starter"] = "flask"
        remoteFolders["remote-starter"] = linkedSetOf("routes")
        remoteFiles["remote-starter"] = linkedMapOf(
            "app.py" to "from flask import Flask\napp = Flask(__name__)\n",
        )

        fun sendJson(ex: com.sun.net.httpserver.HttpExchange, code: Int, json: String) {
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/health") { ex ->
            capturedRequests.add("${ex.requestMethod}:/health")
            sendJson(
                ex,
                200,
                """{"status":"ok","message":"Project Management API ready","python_version":"Python 3.11.9","execution_enabled":false}""",
            )
        }
        server.createContext("/api/templates") { ex ->
            capturedRequests.add("${ex.requestMethod}:/api/templates")
            sendJson(
                ex,
                200,
                """{"templates":[{"id":"flask-rest","name":"Flask REST Starter","description":"Starter REST layout","framework":"flask"},{"id":"fastapi-crud","name":"FastAPI CRUD","description":"FastAPI template","framework":"fastapi"}]}""",
            )
        }
        server.createContext("/api/projects") { ex ->
            val path = ex.requestURI.path.trimEnd('/')
            val rawQuery = ex.requestURI.rawQuery.orEmpty()
            val method = ex.requestMethod.uppercase()
            val body = ex.requestBody.bufferedReader().readText()
            capturedRequests.add("$method:$path${if (rawQuery.isNotBlank()) "?$rawQuery" else ""}")

            when {
                path == "/api/projects" && method == "GET" -> {
                    val items = remoteProjects.entries.joinToString(",") { (pName, fw) ->
                        """{"name":"$pName","framework":"$fw","description":"Backend workspace"}"""
                    }
                    sendJson(ex, 200, """{"projects":[$items]}""")
                }
                path == "/api/projects" && method == "POST" -> {
                    val parsed = com.example.ai.JsonCodec.parseObject(body)
                    val pName = parsed["name"] as String
                    val fw = (parsed["framework"] as? String) ?: "general"
                    remoteProjects[pName] = fw
                    remoteFolders.putIfAbsent(pName, linkedSetOf())
                    remoteFiles.putIfAbsent(pName, linkedMapOf())
                    sendJson(ex, 201, """{"name":"$pName","framework":"$fw"}""")
                }
                path.startsWith("/api/projects/") -> {
                    val remainder = path.removePrefix("/api/projects/")
                    val rawProjName = remainder.substringBefore('/')
                    val projName = java.net.URLDecoder.decode(rawProjName, "UTF-8")
                    val sub = remainder.substringAfter('/', "")
                    val projFiles = remoteFiles.getOrPut(projName) { linkedMapOf() }
                    val projFolders = remoteFolders.getOrPut(projName) { linkedSetOf() }

                    when {
                        sub == "files" && method == "GET" -> {
                            val listJson = projFiles.entries.joinToString(",") { (fPath, content) ->
                                """{"path":"$fPath","size":${content.length}}"""
                            }
                            sendJson(ex, 200, """{"files":[$listJson]}""")
                        }
                        sub == "files" && method == "POST" -> {
                            val parsed = com.example.ai.JsonCodec.parseObject(body)
                            val fPath = (parsed["filename"] as? String) ?: (parsed["path"] as String)
                            val content = (parsed["content"] as? String).orEmpty()
                            projFiles[fPath] = content
                            sendJson(ex, 201, """{"path":"$fPath"}""")
                        }
                        sub == "file" -> {
                            val filename = rawQuery.split('&')
                                .mapNotNull { kv ->
                                    val parts = kv.split('=', limit = 2)
                                    if (parts.size == 2 && parts[0] == "filename") {
                                        java.net.URLDecoder.decode(parts[1], "UTF-8")
                                    } else null
                                }
                                .firstOrNull().orEmpty()
                            when (method) {
                                "GET" -> {
                                    val text = projFiles[filename]
                                    if (text == null) {
                                        sendJson(ex, 404, """{"error":"File not found"}""")
                                    } else {
                                        sendJson(ex, 200, com.example.ai.JsonCodec.encode(linkedMapOf("filename" to filename, "content" to text)))
                                    }
                                }
                                "PUT" -> {
                                    val parsed = com.example.ai.JsonCodec.parseObject(body)
                                    val content = (parsed["content"] as? String).orEmpty()
                                    projFiles[filename] = content
                                    sendJson(ex, 200, """{"filename":"$filename","updated":true}""")
                                }
                                "DELETE" -> {
                                    projFiles.remove(filename)
                                    sendJson(ex, 200, """{"deleted":true}""")
                                }
                                else -> sendJson(ex, 405, """{"error":"Method not allowed"}""")
                            }
                        }
                        sub == "folders" && method == "GET" -> {
                            val listJson = projFolders.joinToString(",") { fld -> """{"path":"$fld"}""" }
                            sendJson(ex, 200, """{"folders":[$listJson]}""")
                        }
                        sub == "folders" && method == "POST" -> {
                            val parsed = com.example.ai.JsonCodec.parseObject(body)
                            val fld = (parsed["folder"] as? String) ?: (parsed["path"] as String)
                            projFolders.add(fld)
                            sendJson(ex, 201, """{"path":"$fld"}""")
                        }
                        sub == "template" && method == "POST" -> {
                            val parsed = com.example.ai.JsonCodec.parseObject(body)
                            val tpl = (parsed["template"] as? String) ?: "flask-rest"
                            projFiles["template_config.py"] = "# Applied $tpl\nTEMPLATE_ID = '$tpl'\n"
                            sendJson(ex, 200, """{"message":"Applied template '$tpl' to '$projName'"}""")
                        }
                        else -> sendJson(ex, 404, """{"error":"Unknown sub-resource"}""")
                    }
                }
                else -> sendJson(ex, 404, """{"error":"Unknown endpoint"}""")
            }
        }
        server.start()

        try {
            val backendUrl = "http://127.0.0.1:${server.address.port}"
            val localRepo = InMemoryLocalModelRepository()
            val settingsRepo = InMemorySettingsRepository()
            val keyStore = InMemoryApiKeyStore()
            val manager = WorkspaceManager(
                workspaceRoot = File(tempDir, "sb_workspace"),
                serversRegistryFile = File(tempDir, "sb_servers.json"),
            )
            val router = AiInferenceRouter(localRepo, StudioTestLocalEngine(), keyStore, DummyRemoteClient())
            val studioVm = StudioViewModel(
                aiRepository = router,
                settingsRepository = settingsRepo,
                apiKeyStorage = keyStore,
                workspaceManager = manager,
                sandboxClient = backendClient,
            )
            val collectJob = backgroundScope.launch(testDispatcher) { studioVm.uiState.collect {} }

            suspend fun awaitStudio(predicate: (com.example.studio.StudioUiState) -> Boolean) {
                withContext(Dispatchers.Default) {
                    withTimeout(5_000L) {
                        while (!predicate(studioVm.uiState.value)) {
                            delay(10L)
                        }
                    }
                }
            }

            // Connect to dynamic loopback test server and sync projects + templates
            studioVm.updateSandboxUrl(backendUrl)
            awaitStudio { it.settings.sandboxBaseUrl == backendUrl }

            studioVm.syncBackendProjects()
            awaitStudio {
                it.sandboxHealth.status == SandboxConnectionStatus.ONLINE &&
                    it.availableTemplates.size == 2 &&
                    it.projects.any { p -> p.name == "remote-starter" }
            }
            assertTrue(studioVm.uiState.value.sandboxHealth.executionDisabled)
            assertEquals("Python 3.11.9", studioVm.uiState.value.sandboxHealth.pythonVersion)

            // Create new project -> POST /api/projects + POST files
            studioVm.createProject("Flask 8098 Test", ProjectFramework.FLASK, "API test", port = 8110)
            awaitStudio { it.projects.any { p -> p.name == "Flask 8098 Test" } }
            val testProj = studioVm.uiState.value.projects.first { it.name == "Flask 8098 Test" }
            studioVm.selectProject(testProj.id)
            awaitStudio { it.selectedProjectId == testProj.id }

            // Create folder -> POST /api/projects/{name}/folders
            studioVm.createFolder("api/v1")
            awaitStudio { it.projectFolders.any { f -> f.path == "api/v1" } }

            // Create file -> POST /api/projects/{name}/files
            studioVm.createNewFile("api/v1/health.py", "def ok(): return True\n")
            awaitStudio { it.selectedFilePath == "api/v1/health.py" }

            // Read file -> GET /api/projects/{name}/file?filename=...
            studioVm.openFile("api/v1/health.py")
            awaitStudio { it.editorContent.contains("def ok()") }

            // Update file -> PUT /api/projects/{name}/file?filename=...
            studioVm.onEditorContentChanged("def ok(): return {'status': 'ok'}\n")
            studioVm.saveCurrentFile()
            awaitStudio { !it.isEditorDirty }

            // Apply template -> POST /api/projects/{name}/template
            studioVm.applyTemplateToProject(testProj.id, "flask-rest")
            awaitStudio { it.projectFiles.any { f -> f.relativePath == "template_config.py" } }
            assertTrue(manager.readFile(testProj.id, "template_config.py").contains("flask-rest"))

            // Delete file -> DELETE /api/projects/{name}/file?filename=...
            studioVm.deleteFile("api/v1/health.py")
            awaitStudio { it.projectFiles.none { f -> f.relativePath == "api/v1/health.py" } }

            // Managed server actions report code execution disabled honestly
            val srvId = studioVm.uiState.value.servers.first { it.projectId == testProj.id }.id
            studioVm.startServer(srvId)
            awaitStudio {
                val srv = it.servers.first { s -> s.id == srvId }
                srv.status == ManagedServerStatus.OFFLINE && srv.logs.any { l -> l.contains("Synced", ignoreCase = true) }
            }
            val syncedServer = studioVm.uiState.value.servers.first { s -> s.id == srvId }
            assertEquals(ManagedServerStatus.OFFLINE, syncedServer.status)
            assertTrue(syncedServer.statusDetail.contains("disabled", ignoreCase = true))

            studioVm.refreshServerLogs(srvId)
            awaitStudio {
                it.servers.first { s -> s.id == srvId }.logs.any { l -> l.contains("Project files and folders", ignoreCase = true) }
            }

            // Verify all 12 required endpoint routes were actually invoked over HTTP
            assertTrue(capturedRequests.any { it == "GET:/health" })
            assertTrue(capturedRequests.any { it == "GET:/api/projects" })
            assertTrue(capturedRequests.any { it == "POST:/api/projects" })
            assertTrue(capturedRequests.any { it == "GET:/api/templates" })
            assertTrue(capturedRequests.any { it.startsWith("GET:/api/projects/") && it.endsWith("/files") })
            assertTrue(capturedRequests.any { it.startsWith("POST:/api/projects/") && it.endsWith("/files") })
            assertTrue(capturedRequests.any { it.startsWith("GET:/api/projects/") && it.contains("/file?filename=") })
            assertTrue(capturedRequests.any { it.startsWith("PUT:/api/projects/") && it.contains("/file?filename=") })
            assertTrue(capturedRequests.any { it.startsWith("DELETE:/api/projects/") && it.contains("/file?filename=") })
            assertTrue(capturedRequests.any { it.startsWith("GET:/api/projects/") && it.endsWith("/folders") })
            assertTrue(capturedRequests.any { it.startsWith("POST:/api/projects/") && it.endsWith("/folders") })
            assertTrue(capturedRequests.any { it.startsWith("POST:/api/projects/") && it.endsWith("/template") })

            collectJob.cancel()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `developer studio health check handles 8098 online payload, trailing health path, atomic viewmodel check, and genuine offline errors`() = runTest {
        assertEquals(
            "http://127.0.0.1:8098",
            com.example.data.DataStoreSettingsRepository.migrateLegacyStudioUrl("http://127.0.0.1:8098/health"),
        )

        val authHeadersSeen = CopyOnWriteArrayList<String?>()
        val pathsSeen = CopyOnWriteArrayList<String>()
        var healthMode = "online_exact"

        fun sendRaw(ex: com.sun.net.httpserver.HttpExchange, code: Int, body: String, contentType: String = "application/json") {
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            ex.responseHeaders.add("Content-Type", contentType)
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/health") { ex ->
            pathsSeen.add("${ex.requestMethod}:${ex.requestURI.path}")
            authHeadersSeen.add(ex.requestHeaders.getFirst("Authorization"))
            when (healthMode) {
                "online_exact" -> sendRaw(
                    ex,
                    200,
                    """{"architecture":"aarch64","execution":"disabled","python":"3.13.5","sandbox":"ready","status":"online"}""",
                )
                "offline_status" -> sendRaw(ex, 200, """{"status":"offline","message":"Maintenance"}""")
                "invalid_json" -> sendRaw(ex, 200, "not-json", "text/plain")
                "server_503" -> sendRaw(ex, 503, """{"error":"Service unavailable"}""")
                "slow_timeout" -> {
                    Thread.sleep(450L)
                    sendRaw(ex, 200, """{"status":"online"}""")
                }
            }
        }
        server.createContext("/api/projects") { ex -> sendRaw(ex, 200, """{"projects":[]}""") }
        server.createContext("/api/templates") { ex -> sendRaw(ex, 200, """{"templates":[]}""") }
        server.start()

        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            val client = OkHttpExecutionSandboxClient()

            // 1. Exact 8098 health payload returns ONLINE ("Connected") + parsed metadata
            val okHealth = client.checkHealth(baseUrl, apiKey = null)
            assertEquals(SandboxConnectionStatus.ONLINE, okHealth.status)
            assertEquals("Connected", okHealth.status.displayLabel)
            assertEquals("3.13.5", okHealth.pythonVersion)
            assertEquals("aarch64", okHealth.architecture)
            assertEquals("ready", okHealth.sandboxStatus)
            assertTrue(okHealth.executionDisabled)

            // 2. User pasting /health into endpoint URL still requests GET /health (not /health/health)
            val normalizedHealth = client.checkHealth("$baseUrl/health/", apiKey = null)
            assertEquals(SandboxConnectionStatus.ONLINE, normalizedHealth.status)
            assertEquals(baseUrl, normalizedHealth.endpointUrl)
            assertTrue(pathsSeen.all { it == "GET:/health" })

            // 3. Genuine server errors / offline status / invalid JSON return OFFLINE
            healthMode = "offline_status"
            assertEquals(SandboxConnectionStatus.OFFLINE, client.checkHealth(baseUrl, null).status)

            healthMode = "invalid_json"
            assertEquals(SandboxConnectionStatus.OFFLINE, client.checkHealth(baseUrl, null).status)

            healthMode = "server_503"
            val errHealth = client.checkHealth(baseUrl, null)
            assertEquals(SandboxConnectionStatus.OFFLINE, errHealth.status)
            assertTrue(errHealth.detail.contains("503"))

            // 4. Connection timeout returns OFFLINE cleanly
            healthMode = "slow_timeout"
            val shortTimeoutClient = OkHttpExecutionSandboxClient(
                okhttp3.OkHttpClient.Builder()
                    .connectTimeout(150, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .readTimeout(150, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .callTimeout(250, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .build(),
            )
            val timedOutHealth = shortTimeoutClient.checkHealth(baseUrl, null)
            assertEquals(SandboxConnectionStatus.OFFLINE, timedOutHealth.status)

            // 5. Closed port returns OFFLINE cleanly
            val closedSocket = java.net.ServerSocket(0).use { it.localPort }
            val closedHealth = client.checkHealth("http://127.0.0.1:$closedSocket", null)
            assertEquals(SandboxConnectionStatus.OFFLINE, closedHealth.status)

            // 6. StudioViewModel auto-checks health on init and handles atomic checkSandboxHealth(overrideUrl) without 8095 token
            healthMode = "online_exact"
            authHeadersSeen.clear()
            val localRepo = InMemoryLocalModelRepository()
            val settingsRepo = InMemorySettingsRepository(
                com.example.data.UserSettings(sandboxBaseUrl = baseUrl),
            )
            val keyStore = InMemoryApiKeyStore().apply {
                saveApiKey(ApiProvider.DK_JARVIS_SERVER, "secret_8095_token")
            }
            val manager = WorkspaceManager(
                workspaceRoot = File(tempDir, "health_vm_workspace"),
                serversRegistryFile = File(tempDir, "health_vm_servers.json"),
            )
            val router = AiInferenceRouter(localRepo, StudioTestLocalEngine(), keyStore, DummyRemoteClient())
            val studioVm = StudioViewModel(
                aiRepository = router,
                settingsRepository = settingsRepo,
                apiKeyStorage = keyStore,
                workspaceManager = manager,
                sandboxClient = client,
            )
            val collectJob = backgroundScope.launch(testDispatcher) { studioVm.uiState.collect {} }

            suspend fun awaitHealth(predicate: (com.example.studio.StudioUiState) -> Boolean) {
                withContext(Dispatchers.Default) {
                    withTimeout(5_000L) {
                        while (!predicate(studioVm.uiState.value)) {
                            delay(10L)
                        }
                    }
                }
            }

            awaitHealth { it.sandboxHealth.status == SandboxConnectionStatus.ONLINE }
            assertEquals("3.13.5", studioVm.uiState.value.sandboxHealth.pythonVersion)
            assertEquals("aarch64", studioVm.uiState.value.sandboxHealth.architecture)

            // Atomic override check with trailing /health does not race and does not leak 8095 Bearer key
            studioVm.checkSandboxHealth("$baseUrl/health")
            awaitHealth {
                it.settings.sandboxBaseUrl == baseUrl &&
                    it.sandboxHealth.status == SandboxConnectionStatus.ONLINE
            }
            assertTrue(authHeadersSeen.all { it == null })

            collectJob.cancel()
        } finally {
            server.stop(0)
        }
    }
}
