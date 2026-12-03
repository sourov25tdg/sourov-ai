package com.example.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.AiStreamChunk
import com.example.data.DataStoreSettingsRepository
import com.example.data.SettingsRepository
import com.example.data.UserSettings
import com.example.security.ApiKeyStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class StudioUiState(
    val projects: List<WorkspaceProject> = emptyList(),
    val selectedProjectId: String? = null,
    val projectFiles: List<ProjectFileEntry> = emptyList(),
    val projectFolders: List<BackendFolderItem> = emptyList(),
    val availableTemplates: List<BackendTemplateInfo> = emptyList(),
    val selectedFilePath: String? = null,
    val editorContent: String = "",
    val isEditorDirty: Boolean = false,
    val tasks: List<AiTaskRecord> = emptyList(),
    val servers: List<ManagedServerConfig> = emptyList(),
    val selectedServerId: String? = null,
    val sandboxHealth: SandboxHealthState = SandboxHealthState(),
    val isBackendSyncing: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val settings: UserSettings = UserSettings(),
) {
    val selectedProject: WorkspaceProject?
        get() = projects.firstOrNull { it.id == selectedProjectId }

    val selectedServer: ManagedServerConfig?
        get() = servers.firstOrNull { it.id == selectedServerId }

    val runningTask: AiTaskRecord?
        get() = tasks.firstOrNull { it.status == AiTaskStatus.RUNNING }

    val pendingReviewTasks: List<AiTaskRecord>
        get() = tasks.filter { it.status == AiTaskStatus.AWAITING_REVIEW }
}

class StudioViewModel(
    private val aiRepository: AiRepository,
    private val settingsRepository: SettingsRepository,
    @Suppress("unused")
    private val apiKeyStorage: ApiKeyStorage,
    private val workspaceManager: WorkspaceManager,
    private val sandboxClient: ExecutionSandboxClient = OkHttpExecutionSandboxClient(),
) : ViewModel() {

    private val _projects = MutableStateFlow<List<WorkspaceProject>>(emptyList())
    private val _selectedProjectId = MutableStateFlow<String?>(null)
    private val _projectFiles = MutableStateFlow<List<ProjectFileEntry>>(emptyList())
    private val _projectFolders = MutableStateFlow<List<BackendFolderItem>>(emptyList())
    private val _availableTemplates = MutableStateFlow<List<BackendTemplateInfo>>(emptyList())
    private val _selectedFilePath = MutableStateFlow<String?>(null)
    private val _editorContent = MutableStateFlow("")
    private val _isEditorDirty = MutableStateFlow(false)
    private val _tasks = MutableStateFlow<List<AiTaskRecord>>(emptyList())
    private val _servers = MutableStateFlow<List<ManagedServerConfig>>(emptyList())
    private val _selectedServerId = MutableStateFlow<String?>(null)
    private val _sandboxHealth = MutableStateFlow(SandboxHealthState())
    private val _isBackendSyncing = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<Pair<String, Boolean>?>(null)

    private val latestSettings = MutableStateFlow(UserSettings())
    private val activeTaskJobs = mutableMapOf<String, Job>()
    private var healthCheckJob: Job? = null

    private val editorStateFlow = combine(
        _projects,
        _selectedProjectId,
        _projectFiles,
        _selectedFilePath,
        _editorContent,
        _isEditorDirty,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        StudioEditorSnapshot(
            projects = arr[0] as List<WorkspaceProject>,
            selectedProjectId = arr[1] as String?,
            projectFiles = arr[2] as List<ProjectFileEntry>,
            selectedFilePath = arr[3] as String?,
            editorContent = arr[4] as String,
            isEditorDirty = arr[5] as Boolean,
        )
    }

    private val runtimeFlow = combine(
        _tasks,
        _servers,
        _selectedServerId,
        _sandboxHealth,
        _statusBanner,
        settingsRepository.settings,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        StudioRuntimeSnapshot(
            tasks = arr[0] as List<AiTaskRecord>,
            servers = arr[1] as List<ManagedServerConfig>,
            selectedServerId = arr[2] as String?,
            sandboxHealth = arr[3] as SandboxHealthState,
            banner = arr[4] as Pair<String, Boolean>?,
            settings = arr[5] as UserSettings,
        )
    }

    private val backendFlow = combine(
        _projectFolders,
        _availableTemplates,
        _isBackendSyncing,
    ) { folders, templates, syncing ->
        StudioBackendSnapshot(
            projectFolders = folders,
            availableTemplates = templates,
            isBackendSyncing = syncing,
        )
    }

    val uiState: StateFlow<StudioUiState> = combine(editorStateFlow, runtimeFlow, backendFlow) { editor, rt, backend ->
        latestSettings.value = rt.settings
        StudioUiState(
            projects = editor.projects,
            selectedProjectId = editor.selectedProjectId,
            projectFiles = editor.projectFiles,
            projectFolders = backend.projectFolders,
            availableTemplates = backend.availableTemplates,
            selectedFilePath = editor.selectedFilePath,
            editorContent = editor.editorContent,
            isEditorDirty = editor.isEditorDirty,
            tasks = rt.tasks,
            servers = rt.servers,
            selectedServerId = rt.selectedServerId,
            sandboxHealth = rt.sandboxHealth.copy(endpointUrl = rt.settings.sandboxBaseUrl),
            isBackendSyncing = backend.isBackendSyncing,
            statusMessage = rt.banner?.first,
            statusIsError = rt.banner?.second ?: false,
            settings = rt.settings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StudioUiState(),
    )

    init {
        viewModelScope.launch {
            refreshProjectsInternal(syncWithBackend = false)
            val savedServers = workspaceManager.loadServerConfigs()
            _servers.value = savedServers
            if (_selectedServerId.value == null && savedServers.isNotEmpty()) {
                _selectedServerId.value = savedServers.first().id
            }
            checkSandboxHealth()
        }
    }

    fun dismissStatusMessage() {
        _statusBanner.value = null
    }

    fun refreshProjects() {
        viewModelScope.launch {
            refreshProjectsInternal(syncWithBackend = _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE)
        }
    }

    fun syncBackendProjects() {
        healthCheckJob?.cancel()
        healthCheckJob = viewModelScope.launch {
            _isBackendSyncing.value = true
            try {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                _sandboxHealth.value = _sandboxHealth.value.copy(
                    status = SandboxConnectionStatus.CHECKING,
                    endpointUrl = endpoint,
                    detail = "Checking Developer Studio API ($endpoint)...",
                )
                val health = sandboxClient.checkHealth(endpoint, apiKey = null)
                _sandboxHealth.value = health
                if (health.status == SandboxConnectionStatus.ONLINE) {
                    refreshTemplatesInternal(endpoint, apiKey = null)
                    refreshProjectsInternal(syncWithBackend = true)
                    _statusBanner.value = "Synced projects and templates from $endpoint." to false
                } else {
                    _statusBanner.value = health.detail to true
                }
            } finally {
                _isBackendSyncing.value = false
            }
        }
    }

    private suspend fun refreshProjectsInternal(syncWithBackend: Boolean = false) {
        if (syncWithBackend && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
            val endpoint = settingsRepository.settings.first().sandboxBaseUrl
            sandboxClient.listProjects(endpoint, apiKey = null).onSuccess { remoteProjects ->
                remoteProjects.forEach { remote ->
                    runCatching { workspaceManager.ensureRemoteProjectSynced(remote) }
                }
            }
        }

        val loaded = workspaceManager.listProjects()
        _projects.value = loaded
        val currentId = _selectedProjectId.value
        val targetId = if (currentId != null && loaded.any { it.id == currentId }) {
            currentId
        } else {
            loaded.firstOrNull()?.id
        }
        if (targetId != null) {
            loadProjectContents(targetId, keepCurrentFile = currentId == targetId)
        } else {
            _selectedProjectId.value = null
            _projectFiles.value = emptyList()
            _projectFolders.value = emptyList()
            _selectedFilePath.value = null
            _editorContent.value = ""
            _isEditorDirty.value = false
        }
    }

    fun createProject(
        name: String,
        framework: ProjectFramework,
        description: String,
        port: Int = framework.defaultPort,
        bindHost: String = "127.0.0.1",
        createServerEntry: Boolean = framework in setOf(
            ProjectFramework.PYTHON,
            ProjectFramework.FLASK,
            ProjectFramework.FASTAPI,
        ),
    ) {
        viewModelScope.launch {
            val safePort = findAvailablePort(port)
            val created = workspaceManager.createProject(
                name = name,
                framework = framework,
                description = description,
                port = safePort,
                bindHost = bindHost,
            )
            if (createServerEntry) {
                val server = ManagedServerConfig(
                    id = "srv_${UUID.randomUUID().toString().take(8)}",
                    projectId = created.id,
                    name = created.name,
                    framework = framework,
                    port = safePort,
                    bindHost = created.bindHost,
                    entryFile = created.entryPoint,
                    status = ManagedServerStatus.OFFLINE,
                    statusDetail = "Configured (Code execution disabled)",
                )
                val updatedServers = _servers.value + server
                _servers.value = updatedServers
                _selectedServerId.value = server.id
                workspaceManager.saveServerConfigs(updatedServers)
            }

            var syncedToBackend = false
            if (_sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                val apiKey: String? = null
                val remoteRes = sandboxClient.createProject(
                    baseUrl = endpoint,
                    apiKey = apiKey,
                    name = created.name,
                    framework = framework.id,
                    description = created.description,
                )
                if (remoteRes.isSuccess) {
                    val localFiles = workspaceManager.listProjectFiles(created.id)
                    localFiles.forEach { fileEntry ->
                        val content = runCatching {
                            workspaceManager.readFile(created.id, fileEntry.relativePath)
                        }.getOrNull()
                        if (content != null) {
                            sandboxClient.createProjectFile(
                                baseUrl = endpoint,
                                apiKey = apiKey,
                                projectName = created.name,
                                filename = fileEntry.relativePath,
                                content = content,
                            )
                        }
                    }
                    syncedToBackend = true
                }
            }

            _selectedProjectId.value = created.id
            refreshProjectsInternal(syncWithBackend = false)
            _statusBanner.value = if (syncedToBackend) {
                "Created project '${created.name}' and synced to 8098." to false
            } else {
                "Created project '${created.name}'." to false
            }
        }
    }

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            loadProjectContents(projectId, keepCurrentFile = false)
        }
    }

    private suspend fun loadProjectContents(projectId: String, keepCurrentFile: Boolean) {
        _selectedProjectId.value = projectId
        val project = _projects.value.firstOrNull { it.id == projectId }
            ?: workspaceManager.getProject(projectId)

        if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
            val endpoint = settingsRepository.settings.first().sandboxBaseUrl
            val apiKey: String? = null
            sandboxClient.listProjectFiles(endpoint, apiKey, project.name).onSuccess { remoteFiles ->
                remoteFiles.forEach { rf ->
                    val alreadyLocal = runCatching { workspaceManager.readFile(projectId, rf.path) }.isSuccess
                    if (!alreadyLocal) {
                        sandboxClient.readProjectFile(endpoint, apiKey, project.name, rf.path).onSuccess { content ->
                            runCatching { workspaceManager.writeFile(projectId, rf.path, content) }
                        }
                    }
                }
            }
            val remoteFolders = sandboxClient.listProjectFolders(endpoint, apiKey, project.name).getOrDefault(emptyList())
            val localFolders = workspaceManager.listProjectFolders(projectId)
            val mergedFolders = (localFolders + remoteFolders)
                .distinctBy { it.path }
                .sortedBy { it.path }
            _projectFolders.value = mergedFolders
        } else {
            _projectFolders.value = workspaceManager.listProjectFolders(projectId)
        }

        val files = workspaceManager.listProjectFiles(projectId)
        _projectFiles.value = files
        val currentFile = _selectedFilePath.value
        val fileToOpen = if (keepCurrentFile && currentFile != null && files.any { it.relativePath == currentFile }) {
            currentFile
        } else {
            files.firstOrNull()?.relativePath
        }
        if (fileToOpen != null) {
            _selectedFilePath.value = fileToOpen
            _editorContent.value = runCatching { workspaceManager.readFile(projectId, fileToOpen) }.getOrDefault("")
            _isEditorDirty.value = false
        } else {
            _selectedFilePath.value = null
            _editorContent.value = ""
            _isEditorDirty.value = false
        }
    }

    fun openFile(relativePath: String) {
        val projectId = _selectedProjectId.value ?: return
        val project = _projects.value.firstOrNull { it.id == projectId }
        viewModelScope.launch {
            var content: String? = null
            if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                val apiKey: String? = null
                sandboxClient.readProjectFile(endpoint, apiKey, project.name, relativePath).onSuccess { remoteText ->
                    content = remoteText
                    runCatching { workspaceManager.writeFile(projectId, relativePath, remoteText) }
                }
            }
            val resolvedContent = content ?: runCatching { workspaceManager.readFile(projectId, relativePath) }
                .getOrElse { err ->
                    _statusBanner.value = (err.localizedMessage ?: "Could not open file.") to true
                    return@launch
                }
            _selectedFilePath.value = relativePath
            _editorContent.value = resolvedContent
            _isEditorDirty.value = false
        }
    }

    fun onEditorContentChanged(newContent: String) {
        _editorContent.value = newContent
        _isEditorDirty.value = true
    }

    fun saveCurrentFile() {
        val projectId = _selectedProjectId.value ?: return
        val filePath = _selectedFilePath.value ?: return
        val project = _projects.value.firstOrNull { it.id == projectId }
        viewModelScope.launch {
            val content = _editorContent.value
            runCatching {
                workspaceManager.writeFile(projectId, filePath, content)
            }.onSuccess {
                var synced = false
                if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                    val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                    val apiKey: String? = null
                    val putRes = sandboxClient.updateProjectFile(endpoint, apiKey, project.name, filePath, content)
                    synced = if (putRes.isSuccess) {
                        true
                    } else {
                        sandboxClient.createProjectFile(endpoint, apiKey, project.name, filePath, content).isSuccess
                    }
                }
                _isEditorDirty.value = false
                refreshProjectsInternal(syncWithBackend = false)
                _statusBanner.value = if (synced) {
                    "Saved '$filePath' and synced to 8098." to false
                } else {
                    "Saved '$filePath'." to false
                }
            }.onFailure { err ->
                _statusBanner.value = (err.localizedMessage ?: "Failed to save file.") to true
            }
        }
    }

    fun createNewFile(relativePath: String, initialContent: String = "") {
        val projectId = _selectedProjectId.value ?: return
        val project = _projects.value.firstOrNull { it.id == projectId }
        val clean = relativePath.trim()
        if (clean.isEmpty()) {
            _statusBanner.value = "File path cannot be empty." to true
            return
        }
        viewModelScope.launch {
            runCatching {
                workspaceManager.writeFile(projectId, clean, initialContent)
            }.onSuccess {
                var synced = false
                if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                    val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                    val apiKey: String? = null
                    synced = sandboxClient.createProjectFile(
                        baseUrl = endpoint,
                        apiKey = apiKey,
                        projectName = project.name,
                        filename = clean,
                        content = initialContent,
                    ).isSuccess
                }
                _selectedFilePath.value = clean
                _editorContent.value = initialContent
                _isEditorDirty.value = false
                refreshProjectsInternal(syncWithBackend = false)
                _statusBanner.value = if (synced) {
                    "Created '$clean' on workspace & 8098." to false
                } else {
                    "Created '$clean'." to false
                }
            }.onFailure { err ->
                _statusBanner.value = (err.localizedMessage ?: "Invalid file path.") to true
            }
        }
    }

    fun deleteFile(relativePath: String) {
        val projectId = _selectedProjectId.value ?: return
        val project = _projects.value.firstOrNull { it.id == projectId }
        viewModelScope.launch {
            workspaceManager.deleteFile(projectId, relativePath)
            if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                val apiKey: String? = null
                sandboxClient.deleteProjectFile(endpoint, apiKey, project.name, relativePath)
            }
            if (_selectedFilePath.value == relativePath) {
                _selectedFilePath.value = null
                _editorContent.value = ""
                _isEditorDirty.value = false
            }
            refreshProjectsInternal(syncWithBackend = false)
            _statusBanner.value = "Deleted '$relativePath'." to false
        }
    }

    fun createFolder(folderPath: String) {
        val projectId = _selectedProjectId.value ?: return
        val project = _projects.value.firstOrNull { it.id == projectId }
        val clean = folderPath.trim()
        if (clean.isEmpty()) {
            _statusBanner.value = "Folder path cannot be empty." to true
            return
        }
        viewModelScope.launch {
            runCatching {
                workspaceManager.createFolder(projectId, clean)
            }.onSuccess { createdFolder ->
                var synced = false
                if (project != null && _sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                    val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                    val apiKey: String? = null
                    synced = sandboxClient.createProjectFolder(
                        baseUrl = endpoint,
                        apiKey = apiKey,
                        projectName = project.name,
                        folderPath = createdFolder.path,
                    ).isSuccess
                }
                loadProjectContents(projectId, keepCurrentFile = true)
                _statusBanner.value = if (synced) {
                    "Created folder '${createdFolder.path}' on workspace & 8098." to false
                } else {
                    "Created folder '${createdFolder.path}'." to false
                }
            }.onFailure { err ->
                _statusBanner.value = (err.localizedMessage ?: "Invalid folder path.") to true
            }
        }
    }

    fun refreshTemplates() {
        viewModelScope.launch {
            val endpoint = settingsRepository.settings.first().sandboxBaseUrl
            refreshTemplatesInternal(endpoint, apiKey = null).onFailure { err ->
                _statusBanner.value = (err.localizedMessage ?: "Failed to load templates from 8098.") to true
            }
        }
    }

    private suspend fun refreshTemplatesInternal(endpoint: String, apiKey: String?): Result<List<BackendTemplateInfo>> {
        val result = sandboxClient.listTemplates(endpoint, apiKey)
        result.onSuccess { list ->
            _availableTemplates.value = list
        }
        return result
    }

    fun applyTemplateToProject(projectId: String, templateId: String) {
        val project = _projects.value.firstOrNull { it.id == projectId } ?: return
        viewModelScope.launch {
            _isBackendSyncing.value = true
            try {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                val apiKey: String? = null
                val res = sandboxClient.applyTemplate(endpoint, apiKey, project.name, templateId)
                res.onSuccess { msg ->
                    sandboxClient.listProjectFiles(endpoint, apiKey, project.name).onSuccess { remoteFiles ->
                        remoteFiles.forEach { rf ->
                            sandboxClient.readProjectFile(endpoint, apiKey, project.name, rf.path).onSuccess { content ->
                                runCatching { workspaceManager.writeFile(projectId, rf.path, content) }
                            }
                        }
                    }
                    loadProjectContents(projectId, keepCurrentFile = false)
                    _statusBanner.value = msg to false
                }.onFailure { err ->
                    _statusBanner.value = (err.localizedMessage ?: "Failed to apply template.") to true
                }
            } finally {
                _isBackendSyncing.value = false
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val targetName = _projects.value.firstOrNull { it.id == projectId }?.name ?: projectId
            workspaceManager.deleteProject(projectId)
            val remainingServers = _servers.value.filterNot { it.projectId == projectId }
            if (remainingServers.size != _servers.value.size) {
                _servers.value = remainingServers
                workspaceManager.saveServerConfigs(remainingServers)
            }
            refreshProjectsInternal(syncWithBackend = false)
            _statusBanner.value = "Deleted project '$targetName'." to false
        }
    }

    fun submitAiTask(
        type: AiTaskType,
        prompt: String,
        targetProjectId: String? = _selectedProjectId.value,
    ) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            _statusBanner.value = "Enter a coding task or prompt first." to true
            return
        }

        val taskId = "task_${UUID.randomUUID().toString().take(8)}"
        val initialRecord = AiTaskRecord(
            id = taskId,
            type = type,
            prompt = trimmed,
            targetProjectId = targetProjectId,
            status = AiTaskStatus.RUNNING,
            summary = "Running ${type.labelEn}...",
        )
        _tasks.value = listOf(initialRecord) + _tasks.value

        val job = viewModelScope.launch {
            try {
                val project = targetProjectId?.let { id -> _projects.value.firstOrNull { it.id == id } }
                val activeFile = _selectedFilePath.value
                val activeContent = if (project != null && activeFile != null) _editorContent.value else null

                val engineeredPrompt = ProjectArtifactParser.buildPrompt(
                    taskType = type,
                    userPrompt = trimmed,
                    project = project,
                    activeFilePath = activeFile,
                    activeFileContent = activeContent,
                )

                var finalReply: String? = null
                var latestPartial = ""
                aiRepository.streamReply(
                    prompt = engineeredPrompt,
                    history = emptyList(),
                    settings = latestSettings.value,
                ).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Delta -> {
                            latestPartial = chunk.accumulatedText
                            updateTask(taskId) {
                                it.copy(summary = "Generating (${latestPartial.length} chars)...")
                            }
                        }
                        is AiStreamChunk.Complete -> {
                            finalReply = chunk.finalText
                        }
                    }
                }

                val rawOutput = finalReply?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("AI returned an empty response.")

                val existingFilesMap = if (project != null) {
                    workspaceManager.listProjectFiles(project.id).associate { entry ->
                        entry.relativePath to runCatching {
                            workspaceManager.readFile(project.id, entry.relativePath)
                        }.getOrDefault("")
                    }
                } else {
                    emptyMap()
                }

                val parsed = if (type == AiTaskType.EXPLAIN_CODE) {
                    ParsedStudioOutput(
                        explanation = rawOutput,
                        files = emptyList(),
                        hasExternalExposeWarning = false,
                    )
                } else {
                    ProjectArtifactParser.parseAiOutput(
                        rawReply = rawOutput,
                        existingFiles = existingFilesMap,
                        fallbackFileName = project?.entryPoint ?: "generated_code.py",
                    )
                }

                val newStatus = if (parsed.files.isNotEmpty()) {
                    AiTaskStatus.AWAITING_REVIEW
                } else {
                    AiTaskStatus.COMPLETED
                }

                updateTask(taskId) {
                    it.copy(
                        status = newStatus,
                        summary = if (parsed.files.isNotEmpty()) {
                            "${parsed.files.size} file change(s) ready for review"
                        } else {
                            "Explanation completed"
                        },
                        explanation = parsed.explanation,
                        pendingChanges = parsed.files,
                        hasExternalExposeWarning = parsed.hasExternalExposeWarning,
                        completedAtMillis = System.currentTimeMillis(),
                    )
                }
            } catch (_: CancellationException) {
                updateTask(taskId) {
                    it.copy(
                        status = AiTaskStatus.CANCELLED,
                        summary = "Task cancelled by user",
                        completedAtMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "AI task failed."
                updateTask(taskId) {
                    it.copy(
                        status = AiTaskStatus.FAILED,
                        summary = "Failed",
                        errorMessage = msg,
                        completedAtMillis = System.currentTimeMillis(),
                    )
                }
                _statusBanner.value = msg to true
            } finally {
                activeTaskJobs.remove(taskId)
            }
        }
        activeTaskJobs[taskId] = job
    }

    fun cancelTask(taskId: String) {
        activeTaskJobs[taskId]?.cancel()
        activeTaskJobs.remove(taskId)
        updateTask(taskId) {
            if (it.status == AiTaskStatus.RUNNING || it.status == AiTaskStatus.QUEUED) {
                it.copy(
                    status = AiTaskStatus.CANCELLED,
                    summary = "Cancelled by user",
                    completedAtMillis = System.currentTimeMillis(),
                )
            } else {
                it
            }
        }
    }

    fun applyTaskChanges(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.pendingChanges.isEmpty()) return

        viewModelScope.launch {
            val targetId = task.targetProjectId
            val existingProject = targetId?.let { id -> _projects.value.firstOrNull { it.id == id } }
            val effectiveProject = if (existingProject != null && task.type != AiTaskType.CREATE_PROJECT) {
                workspaceManager.applyPendingChanges(existingProject.id, task.pendingChanges)
                existingProject
            } else {
                val inferredFramework = inferFrameworkFromFiles(task.pendingChanges, task.prompt)
                val newName = "ai-${inferredFramework.id}-${System.currentTimeMillis() % 1000}"
                val filesMap = task.pendingChanges.associate { it.relativePath to it.content }
                workspaceManager.createProject(
                    name = newName,
                    framework = inferredFramework,
                    description = task.prompt.take(120),
                    initialFiles = filesMap,
                )
            }

            if (_sandboxHealth.value.status == SandboxConnectionStatus.ONLINE) {
                val endpoint = settingsRepository.settings.first().sandboxBaseUrl
                val apiKey: String? = null
                if (existingProject == null || task.type == AiTaskType.CREATE_PROJECT) {
                    sandboxClient.createProject(
                        baseUrl = endpoint,
                        apiKey = apiKey,
                        name = effectiveProject.name,
                        framework = effectiveProject.framework.id,
                        description = effectiveProject.description,
                    )
                }
                task.pendingChanges.forEach { change ->
                    if (change.isNewFile) {
                        sandboxClient.createProjectFile(endpoint, apiKey, effectiveProject.name, change.relativePath, change.content)
                    } else {
                        val putRes = sandboxClient.updateProjectFile(endpoint, apiKey, effectiveProject.name, change.relativePath, change.content)
                        if (putRes.isFailure) {
                            sandboxClient.createProjectFile(endpoint, apiKey, effectiveProject.name, change.relativePath, change.content)
                        }
                    }
                }
            }

            updateTask(taskId) {
                it.copy(
                    status = AiTaskStatus.APPLIED,
                    targetProjectId = effectiveProject.id,
                    summary = "Applied ${it.pendingChanges.size} file(s)",
                    completedAtMillis = System.currentTimeMillis(),
                )
            }
            _selectedProjectId.value = effectiveProject.id
            refreshProjectsInternal(syncWithBackend = false)
            val firstChanged = task.pendingChanges.firstOrNull()?.relativePath
            if (firstChanged != null) {
                openFile(firstChanged)
            }
            _statusBanner.value = "Applied ${task.pendingChanges.size} file change(s)." to false
        }
    }

    fun discardTaskChanges(taskId: String) {
        updateTask(taskId) {
            it.copy(
                status = AiTaskStatus.CANCELLED,
                pendingChanges = emptyList(),
                summary = "Changes discarded",
                completedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    // ---- Server Configuration & Project API (8098) Actions ----

    fun updateSandboxUrl(url: String) {
        viewModelScope.launch {
            settingsRepository.setSandboxBaseUrl(url)
        }
    }

    fun checkSandboxHealth(overrideUrl: String? = null) {
        healthCheckJob?.cancel()
        healthCheckJob = viewModelScope.launch {
            if (overrideUrl != null) {
                settingsRepository.setSandboxBaseUrl(overrideUrl)
            }
            val endpoint = overrideUrl?.let { DataStoreSettingsRepository.migrateLegacyStudioUrl(it) }
                ?: settingsRepository.settings.first().sandboxBaseUrl
            _sandboxHealth.value = _sandboxHealth.value.copy(
                status = SandboxConnectionStatus.CHECKING,
                endpointUrl = endpoint,
                detail = "Checking Developer Studio API ($endpoint)...",
            )
            val result = sandboxClient.checkHealth(endpoint, apiKey = null)
            val currentConfigured = settingsRepository.settings.first().sandboxBaseUrl
            if (overrideUrl != null || endpoint == currentConfigured) {
                _sandboxHealth.value = result
                if (result.status == SandboxConnectionStatus.ONLINE) {
                    refreshTemplatesInternal(endpoint, apiKey = null)
                    refreshProjectsInternal(syncWithBackend = true)
                }
            }
        }
    }

    fun createManagedServer(
        name: String,
        framework: ProjectFramework,
        requestedPort: Int,
        bindHost: String,
        apiPrefix: String = "/api",
        existingProjectId: String? = null,
    ) {
        viewModelScope.launch {
            val safeHost = WorkspaceManager.normalizeBindHost(bindHost)
            val safePort = findAvailablePort(requestedPort)
            val project = existingProjectId?.let { id -> _projects.value.firstOrNull { it.id == id } }
                ?: workspaceManager.createProject(
                    name = name,
                    framework = framework,
                    description = "Configured ${framework.displayName} backend",
                    port = safePort,
                    bindHost = safeHost,
                )

            val server = ManagedServerConfig(
                id = "srv_${UUID.randomUUID().toString().take(8)}",
                projectId = project.id,
                name = name.trim().ifEmpty { project.name },
                framework = framework,
                port = safePort,
                bindHost = safeHost,
                entryFile = framework.defaultEntryFile,
                apiPrefix = apiPrefix.trim().ifEmpty { "/api" },
                status = ManagedServerStatus.OFFLINE,
                statusDetail = "Configured on $safeHost:$safePort (Code execution disabled)",
            )
            val updated = _servers.value + server
            _servers.value = updated
            _selectedServerId.value = server.id
            workspaceManager.saveServerConfigs(updated)
            refreshProjectsInternal(syncWithBackend = false)
            _statusBanner.value = "Created ${framework.displayName} '${server.name}' on port $safePort." to false
        }
    }

    fun selectServer(serverId: String) {
        _selectedServerId.value = serverId
    }

    fun updateServerConfig(
        serverId: String,
        port: Int,
        bindHost: String,
        apiPrefix: String,
    ) {
        val conflict = _servers.value.any { it.id != serverId && it.port == port }
        if (conflict) {
            _statusBanner.value = "Port $port is already assigned to another server." to true
            return
        }
        viewModelScope.launch {
            val safeHost = WorkspaceManager.normalizeBindHost(bindHost)
            val updated = _servers.value.map { srv ->
                if (srv.id == serverId) {
                    srv.copy(
                        port = port.coerceIn(1024, 65535),
                        bindHost = safeHost,
                        apiPrefix = apiPrefix.trim().ifEmpty { "/api" },
                        lastUpdatedMillis = System.currentTimeMillis(),
                    )
                } else {
                    srv
                }
            }
            _servers.value = updated
            workspaceManager.saveServerConfigs(updated)
            _statusBanner.value = "Updated server port/network configuration." to false
        }
    }

    fun startServer(serverId: String) {
        val server = _servers.value.firstOrNull { it.id == serverId } ?: return
        viewModelScope.launch {
            updateServer(serverId) {
                it.copy(
                    status = ManagedServerStatus.STARTING,
                    statusDetail = "Syncing files to Project API (8098) — execution disabled...",
                )
            }
            val filesMap = workspaceManager.listProjectFiles(server.projectId).associate { entry ->
                entry.relativePath to runCatching {
                    workspaceManager.readFile(server.projectId, entry.relativePath)
                }.getOrDefault("")
            }
            val response = sandboxClient.syncAndStartServer(
                baseUrl = settingsRepository.settings.first().sandboxBaseUrl,
                apiKey = null,
                server = server,
                files = filesMap,
            )
            updateServer(serverId) {
                it.copy(
                    status = response.status,
                    statusDetail = response.detail,
                    logs = if (response.logs.isNotEmpty()) response.logs else it.logs + "[studio-8098] ${response.detail}",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            _statusBanner.value = response.detail to (response.status != ManagedServerStatus.ONLINE)
        }
    }

    fun stopServer(serverId: String) {
        viewModelScope.launch {
            val response = sandboxClient.stopServer(
                baseUrl = settingsRepository.settings.first().sandboxBaseUrl,
                apiKey = null,
                serverId = serverId,
            )
            updateServer(serverId) {
                it.copy(
                    status = response.status,
                    statusDetail = response.detail,
                    logs = if (response.logs.isNotEmpty()) response.logs else it.logs + "[studio-8098] ${response.detail}",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    fun restartServer(serverId: String) {
        viewModelScope.launch {
            val response = sandboxClient.restartServer(
                baseUrl = settingsRepository.settings.first().sandboxBaseUrl,
                apiKey = null,
                serverId = serverId,
            )
            updateServer(serverId) {
                it.copy(
                    status = response.status,
                    statusDetail = response.detail,
                    logs = if (response.logs.isNotEmpty()) response.logs else it.logs + "[studio-8098] ${response.detail}",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            sandboxClient.deleteServer(settingsRepository.settings.first().sandboxBaseUrl, null, serverId)
            val remaining = _servers.value.filterNot { it.id == serverId }
            _servers.value = remaining
            if (_selectedServerId.value == serverId) {
                _selectedServerId.value = remaining.firstOrNull()?.id
            }
            workspaceManager.saveServerConfigs(remaining)
            _statusBanner.value = "Server removed." to false
        }
    }

    fun refreshServerLogs(serverId: String) {
        viewModelScope.launch {
            val res = sandboxClient.fetchLogs(settingsRepository.settings.first().sandboxBaseUrl, null, serverId)
            res.onSuccess { logs ->
                updateServer(serverId) {
                    it.copy(logs = logs, lastUpdatedMillis = System.currentTimeMillis())
                }
            }.onFailure { err ->
                _statusBanner.value = (err.localizedMessage ?: "Failed to fetch logs.") to true
            }
        }
    }

    private fun updateTask(taskId: String, transform: (AiTaskRecord) -> AiTaskRecord) {
        _tasks.value = _tasks.value.map { if (it.id == taskId) transform(it) else it }
    }

    private fun updateServer(serverId: String, transform: (ManagedServerConfig) -> ManagedServerConfig) {
        _servers.value = _servers.value.map { if (it.id == serverId) transform(it) else it }
    }

    private fun findAvailablePort(preferred: Int): Int {
        var port = preferred.coerceIn(1024, 65535)
        val used = _servers.value.map { it.port }.toSet()
        while (port in used && port < 65535) {
            port++
        }
        return port
    }

    private fun inferFrameworkFromFiles(files: List<PendingFileChange>, prompt: String): ProjectFramework {
        val combined = files.joinToString("\n") { it.relativePath + "\n" + it.content }.lowercase()
        val p = prompt.lowercase()
        return when {
            combined.contains("fastapi") || p.contains("fastapi") -> ProjectFramework.FASTAPI
            combined.contains("flask") || p.contains("flask") -> ProjectFramework.FLASK
            files.any { it.relativePath.endsWith(".html") } -> ProjectFramework.WEB
            files.any { it.relativePath.endsWith(".kt") } -> ProjectFramework.KOTLIN
            files.any { it.relativePath.endsWith(".py") } -> ProjectFramework.PYTHON
            else -> ProjectFramework.GENERAL
        }
    }

    override fun onCleared() {
        super.onCleared()
        healthCheckJob?.cancel()
        activeTaskJobs.values.forEach { it.cancel() }
        activeTaskJobs.clear()
    }

    private data class StudioEditorSnapshot(
        val projects: List<WorkspaceProject>,
        val selectedProjectId: String?,
        val projectFiles: List<ProjectFileEntry>,
        val selectedFilePath: String?,
        val editorContent: String,
        val isEditorDirty: Boolean,
    )

    private data class StudioRuntimeSnapshot(
        val tasks: List<AiTaskRecord>,
        val servers: List<ManagedServerConfig>,
        val selectedServerId: String?,
        val sandboxHealth: SandboxHealthState,
        val banner: Pair<String, Boolean>?,
        val settings: UserSettings,
    )

    private data class StudioBackendSnapshot(
        val projectFolders: List<BackendFolderItem>,
        val availableTemplates: List<BackendTemplateInfo>,
        val isBackendSyncing: Boolean,
    )

    companion object {
        fun factory(
            aiRepository: AiRepository,
            settingsRepository: SettingsRepository,
            apiKeyStorage: ApiKeyStorage,
            workspaceManager: WorkspaceManager,
            sandboxClient: ExecutionSandboxClient = OkHttpExecutionSandboxClient(),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StudioViewModel(
                    aiRepository = aiRepository,
                    settingsRepository = settingsRepository,
                    apiKeyStorage = apiKeyStorage,
                    workspaceManager = workspaceManager,
                    sandboxClient = sandboxClient,
                ) as T
            }
        }
    }
}
