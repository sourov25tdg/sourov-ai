package com.example.studio

enum class ProjectFramework(
    val id: String,
    val displayName: String,
    val defaultEntryFile: String,
    val defaultPort: Int,
) {
    PYTHON("python", "Python Server", "app.py", 8101),
    FLASK("flask", "Flask API", "app.py", 8102),
    FASTAPI("fastapi", "FastAPI", "main.py", 8103),
    WEB("web", "HTML / CSS / JS", "index.html", 8104),
    KOTLIN("kotlin", "Kotlin", "Main.kt", 8105),
    GENERAL("general", "Multi-Language", "main.py", 8106),
}

data class WorkspaceProject(
    val id: String,
    val name: String,
    val framework: ProjectFramework,
    val description: String,
    val rootPath: String,
    val entryPoint: String,
    val defaultPort: Int,
    val bindHost: String = "127.0.0.1",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val fileCount: Int = 0,
)

data class ProjectFileEntry(
    val relativePath: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val language: String,
)

enum class AiTaskType(val id: String, val labelEn: String, val labelBn: String) {
    GENERATE_CODE("generate_code", "Generate Code", "কোড তৈরি"),
    CREATE_PROJECT("create_project", "Create Project", "প্রজেক্ট তৈরি"),
    DEBUG_CODE("debug_code", "Debug & Fix", "ডিবাগ ও ফিক্স"),
    CONFIGURE_SERVER("configure_server", "Server Config", "সার্ভার কনফিগ"),
    EXPLAIN_CODE("explain_code", "Explain Code", "কোড ব্যাখ্যা"),
}

enum class AiTaskStatus {
    QUEUED,
    RUNNING,
    AWAITING_REVIEW,
    APPLIED,
    COMPLETED,
    CANCELLED,
    FAILED,
}

data class PendingFileChange(
    val relativePath: String,
    val content: String,
    val isNewFile: Boolean,
    val originalContent: String? = null,
)

data class AiTaskRecord(
    val id: String,
    val type: AiTaskType,
    val prompt: String,
    val targetProjectId: String?,
    val status: AiTaskStatus,
    val summary: String = "",
    val explanation: String = "",
    val pendingChanges: List<PendingFileChange> = emptyList(),
    val hasExternalExposeWarning: Boolean = false,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
)

enum class ManagedServerStatus(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    STARTING("Starting"),
    FAILED("Failed"),
}

data class ManagedServerConfig(
    val id: String,
    val projectId: String,
    val name: String,
    val framework: ProjectFramework,
    val port: Int,
    val bindHost: String = "127.0.0.1",
    val entryFile: String,
    val apiPrefix: String = "/api",
    val status: ManagedServerStatus = ManagedServerStatus.OFFLINE,
    val statusDetail: String = "Stopped",
    val logs: List<String> = emptyList(),
    val lastUpdatedMillis: Long = System.currentTimeMillis(),
)

enum class SandboxConnectionStatus(val displayLabel: String) {
    UNKNOWN("Unknown"),
    CHECKING("Checking"),
    ONLINE("Connected"),
    OFFLINE("Offline"),
}

data class SandboxHealthState(
    val status: SandboxConnectionStatus = SandboxConnectionStatus.UNKNOWN,
    val endpointUrl: String = "http://127.0.0.1:8098",
    val detail: String = "Not checked yet. Developer Studio API runs on port 8098 (code execution disabled).",
    val pythonVersion: String? = null,
    val architecture: String? = null,
    val sandboxStatus: String? = null,
    val limitsDescription: String? = "Code execution is currently disabled",
    val executionDisabled: Boolean = true,
)

data class BackendProjectInfo(
    val name: String,
    val framework: String = "general",
    val description: String = "",
    val template: String? = null,
    val fileCount: Int = 0,
)

data class BackendFileItem(
    val path: String,
    val name: String,
    val sizeBytes: Long = 0L,
    val folder: String? = null,
)

data class BackendFolderItem(
    val path: String,
    val name: String,
)

data class BackendTemplateInfo(
    val id: String,
    val name: String,
    val description: String = "",
    val framework: String = "general",
)
