package com.example.studio

import com.example.ai.JsonCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit

data class SandboxServerResponse(
    val status: ManagedServerStatus,
    val detail: String,
    val logs: List<String> = emptyList(),
)

interface ExecutionSandboxClient {
    suspend fun checkHealth(baseUrl: String, apiKey: String?): SandboxHealthState

    suspend fun listProjects(baseUrl: String, apiKey: String?): Result<List<BackendProjectInfo>>
    suspend fun createProject(
        baseUrl: String,
        apiKey: String?,
        name: String,
        framework: String = "general",
        description: String = "",
    ): Result<BackendProjectInfo>

    suspend fun listProjectFiles(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
    ): Result<List<BackendFileItem>>

    suspend fun createProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
        content: String,
    ): Result<BackendFileItem>

    suspend fun readProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
    ): Result<String>

    suspend fun updateProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
        content: String,
    ): Result<BackendFileItem>

    suspend fun deleteProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
    ): Result<Unit>

    suspend fun listProjectFolders(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
    ): Result<List<BackendFolderItem>>

    suspend fun createProjectFolder(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        folderPath: String,
    ): Result<BackendFolderItem>

    suspend fun listTemplates(baseUrl: String, apiKey: String?): Result<List<BackendTemplateInfo>>
    suspend fun applyTemplate(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        templateId: String,
    ): Result<String>

    suspend fun syncAndStartServer(
        baseUrl: String,
        apiKey: String?,
        server: ManagedServerConfig,
        files: Map<String, String>,
    ): SandboxServerResponse

    suspend fun stopServer(baseUrl: String, apiKey: String?, serverId: String): SandboxServerResponse
    suspend fun restartServer(baseUrl: String, apiKey: String?, serverId: String): SandboxServerResponse
    suspend fun deleteServer(baseUrl: String, apiKey: String?, serverId: String): Result<String>
    suspend fun fetchLogs(baseUrl: String, apiKey: String?, serverId: String): Result<List<String>>
}

/**
 * Developer Studio & Project Management HTTP client (default http://127.0.0.1:8098).
 * Strictly separated from:
 *  - DK JARVIS AI API on 127.0.0.1:8095
 *  - Qwen model backend on 127.0.0.1:8096
 *  - Legacy port 8097 (rejected/unused)
 * Code execution is disabled on this backend; it exposes health, project, file, folder, and template APIs.
 */
class OkHttpExecutionSandboxClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) : ExecutionSandboxClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun checkHealth(baseUrl: String, apiKey: String?): SandboxHealthState =
        withContext(Dispatchers.IO) {
            val normalized = runCatching { validateStudioBackendUrl(baseUrl) }.getOrElse { err ->
                return@withContext SandboxHealthState(
                    status = SandboxConnectionStatus.OFFLINE,
                    endpointUrl = baseUrl,
                    detail = err.localizedMessage ?: "Invalid Developer Studio API URL.",
                    executionDisabled = true,
                )
            }
            val url = buildUrl(normalized, listOf("health"))
            val requestBuilder = Request.Builder().url(url).get()
            applyAuthHeader(requestBuilder, apiKey)
            try {
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext SandboxHealthState(
                            status = SandboxConnectionStatus.OFFLINE,
                            endpointUrl = normalized,
                            detail = extractError(response.code, bodyStr),
                            executionDisabled = true,
                        )
                    }
                    val map = runCatching { JsonCodec.parseObject(bodyStr) }.getOrNull()
                        ?: return@withContext SandboxHealthState(
                            status = SandboxConnectionStatus.OFFLINE,
                            endpointUrl = normalized,
                            detail = "Developer Studio API returned an invalid JSON health response.",
                            executionDisabled = true,
                        )

                    val statusVal = (map["status"] as? String)?.trim()?.lowercase().orEmpty()
                    val isOnline = statusVal in setOf("online", "ok", "healthy", "connected", "ready")
                    if (!isOnline) {
                        val reason = (map["message"] as? String)?.takeIf { it.isNotBlank() }
                            ?: (map["error"] as? String)?.takeIf { it.isNotBlank() }
                            ?: if (statusVal.isNotEmpty()) {
                                "Developer Studio API reported status '$statusVal'."
                            } else {
                                "Developer Studio API health response did not report online status."
                            }
                        return@withContext SandboxHealthState(
                            status = SandboxConnectionStatus.OFFLINE,
                            endpointUrl = normalized,
                            detail = reason,
                            executionDisabled = true,
                        )
                    }

                    val pythonVersion = (map["python"] as? String)?.takeIf { it.isNotBlank() }
                        ?: (map["python_version"] as? String)?.takeIf { it.isNotBlank() }
                        ?: (map["version"] as? String)?.takeIf { it.isNotBlank() }
                    val architecture = (map["architecture"] as? String)?.takeIf { it.isNotBlank() }
                    val sandboxStatus = (map["sandbox"] as? String)?.takeIf { it.isNotBlank() }
                    val executionState = (map["execution"] as? String)?.trim()?.lowercase()
                        ?: if (map["execution_enabled"] as? Boolean == false) "disabled" else "disabled"

                    val runtimeSummary = listOfNotNull(
                        pythonVersion?.let { "Python $it" },
                        architecture,
                    ).joinToString(", ")
                    val rawMessage = (map["message"] as? String)?.takeIf { it.isNotBlank() }
                        ?: if (runtimeSummary.isNotEmpty()) {
                            "Developer Studio API connected ($runtimeSummary)"
                        } else {
                            "Developer Studio API connected on $normalized"
                        }

                    SandboxHealthState(
                        status = SandboxConnectionStatus.ONLINE,
                        endpointUrl = normalized,
                        detail = "$rawMessage • Execution: $executionState",
                        pythonVersion = pythonVersion,
                        architecture = architecture,
                        sandboxStatus = sandboxStatus,
                        limitsDescription = buildString {
                            if (sandboxStatus != null) append("Sandbox: $sandboxStatus • ")
                            append("Code execution is currently disabled")
                        },
                        executionDisabled = true,
                    )
                }
            } catch (_: ConnectException) {
                SandboxHealthState(
                    status = SandboxConnectionStatus.OFFLINE,
                    endpointUrl = normalized,
                    detail = "Developer Studio API is offline at $normalized. AI on 8095 and Qwen on 8096 remain unaffected.",
                    executionDisabled = true,
                )
            } catch (_: SocketTimeoutException) {
                SandboxHealthState(
                    status = SandboxConnectionStatus.OFFLINE,
                    endpointUrl = normalized,
                    detail = "Developer Studio API health check timed out at $normalized.",
                    executionDisabled = true,
                )
            } catch (e: IOException) {
                SandboxHealthState(
                    status = SandboxConnectionStatus.OFFLINE,
                    endpointUrl = normalized,
                    detail = e.localizedMessage ?: "Network error contacting Developer Studio API.",
                    executionDisabled = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SandboxHealthState(
                    status = SandboxConnectionStatus.OFFLINE,
                    endpointUrl = normalized,
                    detail = e.localizedMessage ?: "Failed to verify Developer Studio API health.",
                    executionDisabled = true,
                )
            }
        }

    override suspend fun listProjects(
        baseUrl: String,
        apiKey: String?,
    ): Result<List<BackendProjectInfo>> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects"),
            method = "GET",
        ) { bodyStr ->
            val list = extractList(bodyStr, "projects", "items", "data")
            list.mapNotNull { item ->
                when (item) {
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let { BackendProjectInfo(name = it) }
                    is Map<*, *> -> {
                        val name = (item["name"] as? String)?.trim().orEmpty()
                        if (name.isEmpty()) return@mapNotNull null
                        BackendProjectInfo(
                            name = name,
                            framework = (item["framework"] as? String)?.takeIf { it.isNotBlank() } ?: "general",
                            description = (item["description"] as? String).orEmpty(),
                            template = item["template"] as? String,
                            fileCount = (item["file_count"] as? Number)?.toInt()
                                ?: (item["fileCount"] as? Number)?.toInt()
                                ?: (item["files"] as? List<*>)?.size
                                ?: 0,
                        )
                    }
                    else -> null
                }
            }
        }
    }

    override suspend fun createProject(
        baseUrl: String,
        apiKey: String?,
        name: String,
        framework: String,
        description: String,
    ): Result<BackendProjectInfo> = withContext(Dispatchers.IO) {
        val safeName = runCatching { sanitizeProjectName(name) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val payload = JsonCodec.encode(
            linkedMapOf(
                "name" to safeName,
                "framework" to framework,
                "description" to description,
            ),
        )
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects"),
            method = "POST",
            jsonPayload = payload,
        ) { bodyStr ->
            val map = runCatching { JsonCodec.parseObject(bodyStr) }.getOrNull()
            val nested = (map?.get("project") as? Map<*, *>) ?: map
            val respName = (nested?.get("name") as? String)?.takeIf { it.isNotBlank() } ?: safeName
            BackendProjectInfo(
                name = respName,
                framework = (nested?.get("framework") as? String)?.takeIf { it.isNotBlank() } ?: framework,
                description = (nested?.get("description") as? String) ?: description,
                template = nested?.get("template") as? String,
            )
        }
    }

    override suspend fun listProjectFiles(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
    ): Result<List<BackendFileItem>> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "files"),
            method = "GET",
        ) { bodyStr ->
            val list = extractList(bodyStr, "files", "items", "data")
            list.mapNotNull { item ->
                when (item) {
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        BackendFileItem(path = raw, name = raw.substringAfterLast('/'))
                    }
                    is Map<*, *> -> {
                        val path = ((item["path"] as? String)
                            ?: (item["filename"] as? String)
                            ?: (item["name"] as? String))
                            ?.trim()
                            .orEmpty()
                        if (path.isEmpty()) return@mapNotNull null
                        BackendFileItem(
                            path = path,
                            name = (item["name"] as? String)?.takeIf { it.isNotBlank() }
                                ?: path.substringAfterLast('/'),
                            sizeBytes = (item["size"] as? Number)?.toLong()
                                ?: (item["sizeBytes"] as? Number)?.toLong()
                                ?: 0L,
                            folder = item["folder"] as? String,
                        )
                    }
                    else -> null
                }
            }
        }
    }

    override suspend fun createProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
        content: String,
    ): Result<BackendFileItem> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeFilename = runCatching { sanitizeRelativePath(filename) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val payload = JsonCodec.encode(
            linkedMapOf(
                "filename" to safeFilename,
                "path" to safeFilename,
                "content" to content,
            ),
        )
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "files"),
            method = "POST",
            jsonPayload = payload,
        ) {
            BackendFileItem(
                path = safeFilename,
                name = safeFilename.substringAfterLast('/'),
                sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
            )
        }
    }

    override suspend fun readProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeFilename = runCatching { sanitizeRelativePath(filename) }.getOrElse {
            return@withContext Result.failure(it)
        }
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "file"),
            queryParams = mapOf("filename" to safeFilename),
            method = "GET",
        ) { bodyStr ->
            val parsed = runCatching { JsonCodec.parseObject(bodyStr) }.getOrNull()
            if (parsed != null && parsed.containsKey("content")) {
                (parsed["content"] as? String).orEmpty()
            } else {
                bodyStr
            }
        }
    }

    override suspend fun updateProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
        content: String,
    ): Result<BackendFileItem> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeFilename = runCatching { sanitizeRelativePath(filename) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val payload = JsonCodec.encode(
            linkedMapOf(
                "filename" to safeFilename,
                "content" to content,
            ),
        )
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "file"),
            queryParams = mapOf("filename" to safeFilename),
            method = "PUT",
            jsonPayload = payload,
        ) {
            BackendFileItem(
                path = safeFilename,
                name = safeFilename.substringAfterLast('/'),
                sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
            )
        }
    }

    override suspend fun deleteProjectFile(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        filename: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeFilename = runCatching { sanitizeRelativePath(filename) }.getOrElse {
            return@withContext Result.failure(it)
        }
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "file"),
            queryParams = mapOf("filename" to safeFilename),
            method = "DELETE",
        ) { Unit }
    }

    override suspend fun listProjectFolders(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
    ): Result<List<BackendFolderItem>> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "folders"),
            method = "GET",
        ) { bodyStr ->
            val list = extractList(bodyStr, "folders", "items", "data")
            list.mapNotNull { item ->
                when (item) {
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        BackendFolderItem(path = raw, name = raw.substringAfterLast('/'))
                    }
                    is Map<*, *> -> {
                        val path = ((item["path"] as? String)
                            ?: (item["folder"] as? String)
                            ?: (item["name"] as? String))
                            ?.trim()
                            .orEmpty()
                        if (path.isEmpty()) return@mapNotNull null
                        BackendFolderItem(
                            path = path,
                            name = (item["name"] as? String)?.takeIf { it.isNotBlank() }
                                ?: path.substringAfterLast('/'),
                        )
                    }
                    else -> null
                }
            }
        }
    }

    override suspend fun createProjectFolder(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        folderPath: String,
    ): Result<BackendFolderItem> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeFolder = runCatching { sanitizeRelativePath(folderPath) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val payload = JsonCodec.encode(
            linkedMapOf(
                "folder" to safeFolder,
                "path" to safeFolder,
                "name" to safeFolder,
            ),
        )
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "folders"),
            method = "POST",
            jsonPayload = payload,
        ) {
            BackendFolderItem(
                path = safeFolder,
                name = safeFolder.substringAfterLast('/'),
            )
        }
    }

    override suspend fun listTemplates(
        baseUrl: String,
        apiKey: String?,
    ): Result<List<BackendTemplateInfo>> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "templates"),
            method = "GET",
        ) { bodyStr ->
            val list = extractList(bodyStr, "templates", "items", "data")
            list.mapNotNull { item ->
                when (item) {
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let {
                        BackendTemplateInfo(id = it, name = it)
                    }
                    is Map<*, *> -> {
                        val id = ((item["id"] as? String) ?: (item["name"] as? String))?.trim().orEmpty()
                        if (id.isEmpty()) return@mapNotNull null
                        BackendTemplateInfo(
                            id = id,
                            name = (item["name"] as? String)?.takeIf { it.isNotBlank() } ?: id,
                            description = (item["description"] as? String).orEmpty(),
                            framework = (item["framework"] as? String)?.takeIf { it.isNotBlank() } ?: "general",
                        )
                    }
                    else -> null
                }
            }
        }
    }

    override suspend fun applyTemplate(
        baseUrl: String,
        apiKey: String?,
        projectName: String,
        templateId: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeProject = runCatching { sanitizeProjectName(projectName) }.getOrElse {
            return@withContext Result.failure(it)
        }
        val safeTemplate = templateId.trim()
        if (safeTemplate.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Template ID cannot be empty."))
        }
        val payload = JsonCodec.encode(
            linkedMapOf(
                "template" to safeTemplate,
                "template_id" to safeTemplate,
            ),
        )
        executeJsonRequest(
            baseUrl = baseUrl,
            apiKey = apiKey,
            pathSegments = listOf("api", "projects", safeProject, "template"),
            method = "POST",
            jsonPayload = payload,
        ) { bodyStr ->
            val parsed = runCatching { JsonCodec.parseObject(bodyStr) }.getOrNull()
            (parsed?.get("message") as? String)?.takeIf { it.isNotBlank() }
                ?: "Applied template '$safeTemplate' to '$safeProject'."
        }
    }

    /**
     * Code execution is disabled on the 8098 backend.
     * Instead of pretending to boot an execution sandbox, sync the server's project & files to 8098
     * and report accurately that code execution is disabled.
     */
    override suspend fun syncAndStartServer(
        baseUrl: String,
        apiKey: String?,
        server: ManagedServerConfig,
        files: Map<String, String>,
    ): SandboxServerResponse {
        val health = checkHealth(baseUrl, apiKey)
        if (health.status != SandboxConnectionStatus.ONLINE) {
            return SandboxServerResponse(
                status = ManagedServerStatus.OFFLINE,
                detail = "Project API (8098) is offline. Code execution is currently disabled.",
                logs = listOf("[studio-8098] ${health.detail}"),
            )
        }

        val syncLogs = mutableListOf("[studio-8098] Connected to ${health.endpointUrl}")
        val projectName = server.name.ifBlank { server.projectId }
        createProject(
            baseUrl = baseUrl,
            apiKey = apiKey,
            name = projectName,
            framework = server.framework.id,
            description = "Server config ${server.bindHost}:${server.port}${server.apiPrefix}",
        )
        var syncedCount = 0
        files.forEach { (path, content) ->
            val res = createProjectFile(baseUrl, apiKey, projectName, path, content)
            if (res.isSuccess) {
                syncedCount++
            }
        }
        syncLogs += "[studio-8098] Synced $syncedCount/${files.size} project file(s) to '$projectName'."
        syncLogs += "[studio-8098] Code execution is currently disabled on this backend."
        return SandboxServerResponse(
            status = ManagedServerStatus.OFFLINE,
            detail = "Synced $syncedCount file(s) to 8098. Code execution is currently disabled.",
            logs = syncLogs,
        )
    }

    override suspend fun stopServer(
        baseUrl: String,
        apiKey: String?,
        serverId: String,
    ): SandboxServerResponse = SandboxServerResponse(
        status = ManagedServerStatus.OFFLINE,
        detail = "Code execution is currently disabled on the Developer Studio backend (8098).",
        logs = listOf("[studio-8098] Execution disabled; server process control is inactive."),
    )

    override suspend fun restartServer(
        baseUrl: String,
        apiKey: String?,
        serverId: String,
    ): SandboxServerResponse = SandboxServerResponse(
        status = ManagedServerStatus.OFFLINE,
        detail = "Code execution is currently disabled on the Developer Studio backend (8098).",
        logs = listOf("[studio-8098] Execution disabled; restart is unavailable."),
    )

    override suspend fun deleteServer(
        baseUrl: String,
        apiKey: String?,
        serverId: String,
    ): Result<String> = Result.success("Removed server configuration.")

    override suspend fun fetchLogs(
        baseUrl: String,
        apiKey: String?,
        serverId: String,
    ): Result<List<String>> = Result.success(
        listOf(
            "[studio-8098] Code execution is currently disabled on the backend.",
            "[studio-8098] Project files and folders can still be managed via 127.0.0.1:8098.",
        ),
    )

    private fun <T> executeJsonRequest(
        baseUrl: String,
        apiKey: String?,
        pathSegments: List<String>,
        queryParams: Map<String, String> = emptyMap(),
        method: String,
        jsonPayload: String? = null,
        parse: (String) -> T,
    ): Result<T> {
        val normalized = runCatching { validateStudioBackendUrl(baseUrl) }.getOrElse {
            return Result.failure(it)
        }
        val url = buildUrl(normalized, pathSegments, queryParams)
        val builder = Request.Builder().url(url)
        applyAuthHeader(builder, apiKey)
        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post((jsonPayload ?: "{}").toRequestBody(jsonMediaType))
            "PUT" -> builder.put((jsonPayload ?: "{}").toRequestBody(jsonMediaType))
            "DELETE" -> builder.delete()
            else -> builder.method(method, jsonPayload?.toRequestBody(jsonMediaType))
        }
        return try {
            client.newCall(builder.build()).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException(extractError(response.code, bodyStr)))
                }
                Result.success(parse(bodyStr))
            }
        } catch (_: ConnectException) {
            Result.failure(
                IllegalStateException("Developer Studio API offline at $normalized."),
            )
        } catch (_: SocketTimeoutException) {
            Result.failure(
                IllegalStateException("Developer Studio API request timed out."),
            )
        } catch (e: IOException) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Network error contacting Developer Studio API."),
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to parse Developer Studio API response."),
            )
        }
    }

    private fun buildUrl(
        normalizedBase: String,
        pathSegments: List<String>,
        queryParams: Map<String, String> = emptyMap(),
    ): HttpUrl {
        val baseHttpUrl = normalizedBase.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Developer Studio API URL.")
        val builder = baseHttpUrl.newBuilder()
        pathSegments.forEach { segment ->
            builder.addPathSegment(segment)
        }
        queryParams.forEach { (k, v) ->
            builder.addQueryParameter(k, v)
        }
        return builder.build()
    }

    private fun applyAuthHeader(builder: Request.Builder, apiKey: String?) {
        if (!apiKey.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }
    }

    private fun extractList(bodyStr: String, vararg keys: String): List<Any?> {
        if (bodyStr.isBlank()) return emptyList()
        val parsed = runCatching { JsonCodec.parseAny(bodyStr) }.getOrNull() ?: return emptyList()
        return when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                keys.firstNotNullOfOrNull { key -> parsed[key] as? List<*> }.orEmpty()
            }
            else -> emptyList()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "http://127.0.0.1:8098"

        fun validateSandboxUrl(rawUrl: String): String = validateStudioBackendUrl(rawUrl)

        fun validateStudioBackendUrl(rawUrl: String): String {
            var trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.lowercase().endsWith("/health")) {
                trimmed = trimmed.dropLast("/health".length).trimEnd('/')
            }
            val uri = try {
                URI(trimmed)
            } catch (_: Exception) {
                throw IllegalArgumentException("Invalid Developer Studio API URL.")
            }
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase().orEmpty()
            val port = uri.port
            val isLoopback = host == "127.0.0.1" || host == "localhost"
            if (scheme == "http" && !isLoopback) {
                throw IllegalArgumentException("HTTP is permitted only for local loopback (127.0.0.1/localhost). Use HTTPS for remote hosts.")
            }
            if (scheme != "http" && scheme != "https") {
                throw IllegalArgumentException("Developer Studio URL must use http://127.0.0.1 or https://")
            }
            if (isLoopback && (port == 8095 || port == 8096 || port == 8097)) {
                throw IllegalArgumentException(
                    "Port $port cannot be used for Developer Studio. Use port 8098 (8095 is DK JARVIS AI, 8096 is Qwen backend, and 8097 is disabled).",
                )
            }
            return trimmed
        }

        fun sanitizeProjectName(rawName: String): String {
            val trimmed = rawName.trim()
            require(trimmed.isNotEmpty()) { "Project name cannot be empty." }
            require(!trimmed.contains('\u0000')) { "Invalid character in project name." }
            require(
                !trimmed.contains('/') &&
                    !trimmed.contains('\\') &&
                    trimmed != "." &&
                    trimmed != ".." &&
                    !trimmed.contains(".."),
            ) {
                "Project name cannot contain path separators or traversal segments."
            }
            return trimmed
        }

        fun sanitizeRelativePath(rawPath: String): String {
            val cleaned = rawPath.trim()
                .replace('\\', '/')
                .trimStart('/')
                .trimEnd('/')
            require(cleaned.isNotEmpty()) { "Path cannot be empty." }
            require(!cleaned.contains('\u0000')) { "Invalid character in path." }
            val segments = cleaned.split('/')
            require(segments.none { it.isBlank() || it == "." || it == ".." }) {
                "Path traversal or empty path segment is not allowed."
            }
            return cleaned
        }

        private fun extractError(code: Int, body: String): String {
            val json = runCatching { JsonCodec.parseObject(body) }.getOrNull()
            val msg = (json?.get("error") as? Map<*, *>)?.get("message") as? String
                ?: json?.get("error") as? String
                ?: json?.get("detail") as? String
                ?: json?.get("message") as? String
            if (!msg.isNullOrBlank()) return "HTTP $code: $msg"
            return when (code) {
                401, 403 -> "Developer Studio API authentication failed (HTTP $code)."
                404 -> "Developer Studio API endpoint not found (HTTP 404)."
                else -> "Developer Studio API request failed (HTTP $code)."
            }
        }
    }
}
