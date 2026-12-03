package com.example.studio

import android.content.Context
import com.example.ai.JsonCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class WorkspaceManager(
    private val workspaceRoot: File,
    private val serversRegistryFile: File,
) {
    constructor(context: Context) : this(
        workspaceRoot = File(context.applicationContext.filesDir, "dk_jarvis_workspace"),
        serversRegistryFile = File(context.applicationContext.filesDir, "dk_jarvis_servers.json"),
    )

    init {
        if (!workspaceRoot.exists()) {
            workspaceRoot.mkdirs()
        }
    }

    private fun resolveProjectDir(projectId: String): File {
        val cleanId = projectId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        require(cleanId.isNotEmpty()) { "Invalid project ID." }
        val rootCanonical = workspaceRoot.canonicalFile
        val projectDir = File(rootCanonical, cleanId).canonicalFile
        require(projectDir.path.startsWith(rootCanonical.path + File.separator)) {
            "Project directory outside workspace root."
        }
        return projectDir
    }

    private fun resolveConfinedFile(projectDir: File, relativePath: String): File {
        val cleaned = relativePath.trim()
            .replace('\\', '/')
            .trimStart('/')
        require(cleaned.isNotEmpty()) { "File path cannot be empty." }
        val segments = cleaned.split('/')
        require(segments.none { it == ".." || it == "." || it.isBlank() }) {
            "Path traversal or empty segment is not allowed."
        }
        val baseCanonical = projectDir.canonicalFile
        val target = File(baseCanonical, cleaned).canonicalFile
        require(target.path.startsWith(baseCanonical.path + File.separator)) {
            "Resolved path escapes project workspace."
        }
        return target
    }

    suspend fun listProjects(): List<WorkspaceProject> = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) return@withContext emptyList()
        val dirs = workspaceRoot.listFiles { file -> file.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir -> readProjectMetadata(dir) }
            .sortedByDescending { it.updatedAtMillis }
    }

    suspend fun getProject(projectId: String): WorkspaceProject? = withContext(Dispatchers.IO) {
        val dir = runCatching { resolveProjectDir(projectId) }.getOrNull() ?: return@withContext null
        if (!dir.exists()) return@withContext null
        readProjectMetadata(dir)
    }

    suspend fun createProject(
        name: String,
        framework: ProjectFramework,
        description: String,
        port: Int = framework.defaultPort,
        bindHost: String = "127.0.0.1",
        initialFiles: Map<String, String>? = null,
    ): WorkspaceProject = withContext(Dispatchers.IO) {
        val safeName = name.trim().ifEmpty { "project-${System.currentTimeMillis() % 10000}" }
        val slug = safeName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifEmpty { "project" }
            .take(28)
        val projectId = "${slug}_${UUID.randomUUID().toString().take(6)}"
        val projectDir = resolveProjectDir(projectId)
        projectDir.mkdirs()

        val filesMap = initialFiles ?: ProjectScaffolds.defaultFilesFor(
            projectName = safeName,
            framework = framework,
            port = port,
            bindHost = bindHost,
        )
        filesMap.forEach { (relPath, content) ->
            val target = resolveConfinedFile(projectDir, relPath)
            target.parentFile?.mkdirs()
            target.writeText(content)
        }

        val now = System.currentTimeMillis()
        val project = WorkspaceProject(
            id = projectId,
            name = safeName,
            framework = framework,
            description = description.trim().ifEmpty { "${framework.displayName} workspace" },
            rootPath = projectDir.absolutePath,
            entryPoint = framework.defaultEntryFile,
            defaultPort = port.coerceIn(1024, 65535),
            bindHost = normalizeBindHost(bindHost),
            createdAtMillis = now,
            updatedAtMillis = now,
            fileCount = filesMap.size,
        )
        writeProjectMetadata(projectDir, project)
        project
    }

    suspend fun deleteProject(projectId: String): Boolean = withContext(Dispatchers.IO) {
        val dir = resolveProjectDir(projectId)
        if (!dir.exists()) return@withContext false
        dir.deleteRecursively()
    }

    suspend fun listProjectFiles(projectId: String): List<ProjectFileEntry> = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        if (!projectDir.exists()) return@withContext emptyList()
        val basePath = projectDir.canonicalPath
        projectDir.walkTopDown()
            .filter { it.isFile && it.name != METADATA_FILE }
            .map { file ->
                val rel = file.canonicalPath
                    .removePrefix(basePath)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                ProjectFileEntry(
                    relativePath = rel,
                    name = file.name,
                    sizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified(),
                    language = inferLanguage(file.name),
                )
            }
            .sortedBy { it.relativePath }
            .toList()
    }

    suspend fun readFile(projectId: String, relativePath: String): String = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        val file = resolveConfinedFile(projectDir, relativePath)
        require(file.exists() && file.isFile) { "File '$relativePath' not found." }
        file.readText()
    }

    suspend fun writeFile(
        projectId: String,
        relativePath: String,
        content: String,
    ): ProjectFileEntry = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        require(projectDir.exists()) { "Project '$projectId' does not exist." }
        val file = resolveConfinedFile(projectDir, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
        touchProjectMetadata(projectDir)
        ProjectFileEntry(
            relativePath = relativePath.trim().replace('\\', '/').trimStart('/'),
            name = file.name,
            sizeBytes = file.length(),
            lastModifiedMillis = file.lastModified(),
            language = inferLanguage(file.name),
        )
    }

    suspend fun applyPendingChanges(
        projectId: String,
        changes: List<PendingFileChange>,
    ): List<ProjectFileEntry> = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        require(projectDir.exists()) { "Target project not found." }
        changes.forEach { change ->
            val file = resolveConfinedFile(projectDir, change.relativePath)
            file.parentFile?.mkdirs()
            file.writeText(change.content)
        }
        touchProjectMetadata(projectDir)
        listProjectFiles(projectId)
    }

    suspend fun deleteFile(projectId: String, relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        val file = resolveConfinedFile(projectDir, relativePath)
        if (!file.exists()) return@withContext false
        val deleted = file.delete()
        if (deleted) {
            touchProjectMetadata(projectDir)
        }
        deleted
    }

    suspend fun listProjectFolders(projectId: String): List<BackendFolderItem> = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        if (!projectDir.exists()) return@withContext emptyList()
        val basePath = projectDir.canonicalPath
        projectDir.walkTopDown()
            .filter { it.isDirectory && it.canonicalPath != basePath }
            .map { dir ->
                val rel = dir.canonicalPath
                    .removePrefix(basePath)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                BackendFolderItem(path = rel, name = dir.name)
            }
            .sortedBy { it.path }
            .toList()
    }

    suspend fun createFolder(projectId: String, relativeFolderPath: String): BackendFolderItem = withContext(Dispatchers.IO) {
        val projectDir = resolveProjectDir(projectId)
        require(projectDir.exists()) { "Project '$projectId' does not exist." }
        val folder = resolveConfinedFile(projectDir, relativeFolderPath)
        folder.mkdirs()
        touchProjectMetadata(projectDir)
        val clean = relativeFolderPath.trim().replace('\\', '/').trimStart('/').trimEnd('/')
        BackendFolderItem(
            path = clean,
            name = clean.substringAfterLast('/'),
        )
    }

    suspend fun ensureRemoteProjectSynced(info: BackendProjectInfo): WorkspaceProject = withContext(Dispatchers.IO) {
        val existing = listProjects().firstOrNull {
            it.name.equals(info.name.trim(), ignoreCase = true)
        }
        if (existing != null) return@withContext existing

        val fw = ProjectFramework.entries.firstOrNull {
            it.id.equals(info.framework, ignoreCase = true) ||
                it.displayName.equals(info.framework, ignoreCase = true)
        } ?: ProjectFramework.GENERAL
        createProject(
            name = info.name,
            framework = fw,
            description = info.description.ifBlank { "Synced from Developer Studio API (8098)" },
            initialFiles = emptyMap(),
        )
    }

    suspend fun loadServerConfigs(): List<ManagedServerConfig> = withContext(Dispatchers.IO) {
        if (!serversRegistryFile.exists()) return@withContext emptyList()
        runCatching {
            val root = JsonCodec.parseObject(serversRegistryFile.readText())
            val items = root["servers"] as? List<*> ?: return@withContext emptyList()
            items.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val frameworkId = map["framework"] as? String ?: "python"
                val framework = ProjectFramework.entries.firstOrNull { it.id == frameworkId }
                    ?: ProjectFramework.PYTHON
                ManagedServerConfig(
                    id = map["id"] as? String ?: return@mapNotNull null,
                    projectId = map["projectId"] as? String ?: return@mapNotNull null,
                    name = map["name"] as? String ?: "Server",
                    framework = framework,
                    port = (map["port"] as? Number)?.toInt() ?: framework.defaultPort,
                    bindHost = normalizeBindHost(map["bindHost"] as? String ?: "127.0.0.1"),
                    entryFile = map["entryFile"] as? String ?: framework.defaultEntryFile,
                    apiPrefix = map["apiPrefix"] as? String ?: "/api",
                    status = ManagedServerStatus.OFFLINE,
                    statusDetail = map["statusDetail"] as? String ?: "Stopped",
                    logs = emptyList(),
                    lastUpdatedMillis = (map["lastUpdatedMillis"] as? Number)?.toLong()
                        ?: System.currentTimeMillis(),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveServerConfigs(configs: List<ManagedServerConfig>) = withContext(Dispatchers.IO) {
        val serialized = configs.map { cfg ->
            linkedMapOf<String, Any?>(
                "id" to cfg.id,
                "projectId" to cfg.projectId,
                "name" to cfg.name,
                "framework" to cfg.framework.id,
                "port" to cfg.port,
                "bindHost" to cfg.bindHost,
                "entryFile" to cfg.entryFile,
                "apiPrefix" to cfg.apiPrefix,
                "statusDetail" to cfg.statusDetail,
                "lastUpdatedMillis" to cfg.lastUpdatedMillis,
            )
        }
        serversRegistryFile.parentFile?.mkdirs()
        serversRegistryFile.writeText(JsonCodec.encode(linkedMapOf("servers" to serialized)))
    }

    private fun readProjectMetadata(projectDir: File): WorkspaceProject? {
        val metaFile = File(projectDir, METADATA_FILE)
        val fileCount = projectDir.walkTopDown().count { it.isFile && it.name != METADATA_FILE }
        if (!metaFile.exists()) {
            return WorkspaceProject(
                id = projectDir.name,
                name = projectDir.name,
                framework = ProjectFramework.GENERAL,
                description = "Workspace project",
                rootPath = projectDir.absolutePath,
                entryPoint = "main.py",
                defaultPort = 8100,
                fileCount = fileCount,
            )
        }
        return runCatching {
            val map = JsonCodec.parseObject(metaFile.readText())
            val fwId = map["framework"] as? String ?: "general"
            val framework = ProjectFramework.entries.firstOrNull { it.id == fwId }
                ?: ProjectFramework.GENERAL
            WorkspaceProject(
                id = projectDir.name,
                name = map["name"] as? String ?: projectDir.name,
                framework = framework,
                description = map["description"] as? String ?: "",
                rootPath = projectDir.absolutePath,
                entryPoint = map["entryPoint"] as? String ?: framework.defaultEntryFile,
                defaultPort = (map["defaultPort"] as? Number)?.toInt() ?: framework.defaultPort,
                bindHost = normalizeBindHost(map["bindHost"] as? String ?: "127.0.0.1"),
                createdAtMillis = (map["createdAtMillis"] as? Number)?.toLong() ?: projectDir.lastModified(),
                updatedAtMillis = (map["updatedAtMillis"] as? Number)?.toLong() ?: projectDir.lastModified(),
                fileCount = fileCount,
            )
        }.getOrNull()
    }

    private fun writeProjectMetadata(projectDir: File, project: WorkspaceProject) {
        val payload = linkedMapOf<String, Any?>(
            "id" to project.id,
            "name" to project.name,
            "framework" to project.framework.id,
            "description" to project.description,
            "entryPoint" to project.entryPoint,
            "defaultPort" to project.defaultPort,
            "bindHost" to project.bindHost,
            "createdAtMillis" to project.createdAtMillis,
            "updatedAtMillis" to project.updatedAtMillis,
        )
        File(projectDir, METADATA_FILE).writeText(JsonCodec.encode(payload))
    }

    private fun touchProjectMetadata(projectDir: File) {
        val current = readProjectMetadata(projectDir) ?: return
        writeProjectMetadata(projectDir, current.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    companion object {
        private const val METADATA_FILE = ".jarvis_project.json"

        fun normalizeBindHost(host: String): String {
            val trimmed = host.trim()
            return if (trimmed == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
        }

        fun inferLanguage(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase()) {
                "py" -> "Python"
                "kt", "kts" -> "Kotlin"
                "html", "htm" -> "HTML"
                "css" -> "CSS"
                "js", "mjs" -> "JavaScript"
                "ts" -> "TypeScript"
                "json" -> "JSON"
                "md" -> "Markdown"
                "txt" -> "Text"
                "sh" -> "Shell"
                else -> "Code"
            }
        }
    }
}
