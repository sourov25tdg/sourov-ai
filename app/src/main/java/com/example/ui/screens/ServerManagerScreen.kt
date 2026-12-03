package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.localization.AppStrings
import com.example.studio.ManagedServerConfig
import com.example.studio.ManagedServerStatus
import com.example.studio.ProjectFramework
import com.example.studio.SandboxConnectionStatus
import com.example.studio.StudioUiState
import com.example.ui.components.JarvisConfirmationDialog
import com.example.ui.components.JarvisEmptyGlassCard
import com.example.ui.components.JarvisGlassBackground
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.JarvisGlassFilterChip
import com.example.ui.components.JarvisGlassPill
import com.example.ui.theme.JarvisThemeTokens

private enum class ServerConfirmAction { STOP, RESTART, DELETE }

@Composable
fun ServerManagerScreen(
    studioState: StudioUiState,
    strings: AppStrings,
    onUpdateSandboxUrl: (String) -> Unit,
    onCheckSandboxHealth: () -> Unit,
    onCreateServer: (String, ProjectFramework, Int, String, String) -> Unit,
    onSelectServer: (String) -> Unit,
    onStartServer: (String) -> Unit,
    onStopServer: (String) -> Unit,
    onRestartServer: (String) -> Unit,
    onDeleteServer: (String) -> Unit,
    onUpdateServerConfig: (String, Int, String, String) -> Unit,
    onRefreshLogs: (String) -> Unit,
    onOpenProjectInStudio: (String) -> Unit,
    onOpenMenuClick: () -> Unit,
    onCheckSandboxUrl: (String) -> Unit = { url ->
        onUpdateSandboxUrl(url)
        onCheckSandboxHealth()
    },
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    var sandboxUrlInput by rememberSaveable(studioState.settings.sandboxBaseUrl) {
        mutableStateOf(studioState.settings.sandboxBaseUrl)
    }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }

    var createDialogFramework by rememberSaveable { mutableStateOf<ProjectFramework?>(null) }
    var serverNameInput by rememberSaveable { mutableStateOf("") }
    var serverPortInput by rememberSaveable { mutableStateOf("8101") }
    var serverApiPrefixInput by rememberSaveable { mutableStateOf("/api") }
    var serverBindHostInput by rememberSaveable { mutableStateOf("127.0.0.1") }
    var pendingExternalExposeCreate by rememberSaveable { mutableStateOf(false) }

    var editConfigServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var editPortInput by rememberSaveable { mutableStateOf("8101") }
    var editBindInput by rememberSaveable { mutableStateOf("127.0.0.1") }
    var editApiInput by rememberSaveable { mutableStateOf("/api") }
    var pendingExternalExposeEdit by rememberSaveable { mutableStateOf(false) }

    var confirmAction by rememberSaveable { mutableStateOf<Pair<String, ServerConfirmAction>?>(null) }
    var logsServerId by rememberSaveable { mutableStateOf<String?>(null) }

    val sbStatus = studioState.sandboxHealth.status
    val sbColor = when (sbStatus) {
        SandboxConnectionStatus.ONLINE -> glass.success
        SandboxConnectionStatus.CHECKING -> glass.accentCyan
        SandboxConnectionStatus.OFFLINE -> glass.error
        SandboxConnectionStatus.UNKNOWN -> glass.textSecondary
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("server_manager_screen"),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = glass.glassSurface, tonalElevation = 0.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onOpenMenuClick, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = glass.accentCyan)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.serverManagerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.serverManagerSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { showGuideDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sandbox_guide_button"),
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = strings.sandboxSetupGuideButton, tint = glass.accentCyan)
                        }
                    }
                    HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
                }
            }
        },
    ) { innerPadding ->
        JarvisGlassBackground(
            modifier = Modifier
                .padding(innerPadding)
                .padding(contentPadding),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Developer Studio & Project Management API Card (8098)
                    JarvisGlassCard(highlighted = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = glass.accentCyan)
                                    Text(
                                        text = "Developer Studio & Project API (8098)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                JarvisGlassPill(
                                    label = sbStatus.displayLabel,
                                    color = sbColor,
                                    pulsing = sbStatus == SandboxConnectionStatus.CHECKING,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                JarvisGlassPill(
                                    label = "Code Execution: Disabled",
                                    color = glass.warningText,
                                )
                                Text(
                                    text = "AI: 8095 • Qwen: 8096",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary,
                                )
                            }

                            val runtimeMeta = listOfNotNull(
                                studioState.sandboxHealth.pythonVersion?.let { "Python $it" },
                                studioState.sandboxHealth.architecture,
                                studioState.sandboxHealth.sandboxStatus?.let { "Sandbox: $it" },
                            ).joinToString(" • ")
                            if (runtimeMeta.isNotEmpty()) {
                                Text(
                                    text = runtimeMeta,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = glass.accentCyan,
                                )
                            }

                            Text(
                                text = studioState.sandboxHealth.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (sbStatus == SandboxConnectionStatus.OFFLINE) glass.error else glass.textSecondary,
                            )

                            OutlinedTextField(
                                value = sandboxUrlInput,
                                onValueChange = { sandboxUrlInput = it },
                                label = { Text(strings.sandboxEndpointLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sandbox_url_input"),
                                shape = RoundedCornerShape(12.dp),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onCheckSandboxUrl(sandboxUrlInput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("sandbox_check_health_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = glass.accentCyan,
                                        contentColor = glass.textOnAccent,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.sandboxCheckHealthButton)
                                }
                                OutlinedButton(
                                    onClick = { showGuideDialog = true },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(strings.sandboxSetupGuideButton)
                                }
                            }
                        }
                    }

                    // Create Server Quick Actions
                    JarvisGlassCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Create Managed Server",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    ProjectFramework.PYTHON to "Create Python Server",
                                    ProjectFramework.FLASK to "Create Flask Server",
                                    ProjectFramework.FASTAPI to "Create FastAPI Server",
                                ).forEach { (fw, label) ->
                                    OutlinedButton(
                                        onClick = {
                                            createDialogFramework = fw
                                            serverNameInput = "${fw.id}-service"
                                            serverPortInput = fw.defaultPort.toString()
                                            serverBindHostInput = "127.0.0.1"
                                            serverApiPrefixInput = "/api"
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("create_server_${fw.id}_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, glass.glassBorderBright),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = glass.accentCyan)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(label, color = glass.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    // Managed Servers List
                    if (studioState.servers.isEmpty()) {
                        JarvisEmptyGlassCard(
                            title = "No Managed Servers Yet",
                            description = "Create a Python, Flask, or FastAPI server config above. Files are saved locally and synced via the 8098 Project API (code execution is currently disabled).",
                        )
                    } else {
                        studioState.servers.forEach { server ->
                            ManagedServerCard(
                                server = server,
                                isSelected = server.id == studioState.selectedServerId,
                                onSelect = { onSelectServer(server.id) },
                                onStart = { onStartServer(server.id) },
                                onStop = { confirmAction = server.id to ServerConfirmAction.STOP },
                                onRestart = { confirmAction = server.id to ServerConfirmAction.RESTART },
                                onDelete = { confirmAction = server.id to ServerConfirmAction.DELETE },
                                onEditPortAndApi = {
                                    editConfigServerId = server.id
                                    editPortInput = server.port.toString()
                                    editBindInput = server.bindHost
                                    editApiInput = server.apiPrefix
                                },
                                onOpenLogs = {
                                    logsServerId = server.id
                                    onRefreshLogs(server.id)
                                },
                                onOpenFiles = { onOpenProjectInStudio(server.projectId) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Create Server Dialog
    createDialogFramework?.let { fw ->
        AlertDialog(
            onDismissRequest = { createDialogFramework = null },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Create ${fw.displayName}", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = serverNameInput,
                        onValueChange = { serverNameInput = it },
                        label = { Text("Server Name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = serverPortInput,
                        onValueChange = { serverPortInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port (1024-65535)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = serverApiPrefixInput,
                        onValueChange = { serverApiPrefixInput = it },
                        label = { Text("API Base Prefix") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisGlassFilterChip(
                            label = "127.0.0.1 (Local)",
                            selected = serverBindHostInput == "127.0.0.1",
                            onClick = { serverBindHostInput = "127.0.0.1" },
                        )
                        JarvisGlassFilterChip(
                            label = "0.0.0.0 (External)",
                            selected = serverBindHostInput == "0.0.0.0",
                            onClick = { serverBindHostInput = "0.0.0.0" },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (serverBindHostInput == "0.0.0.0") {
                            pendingExternalExposeCreate = true
                        } else {
                            val port = serverPortInput.toIntOrNull() ?: fw.defaultPort
                            onCreateServer(serverNameInput, fw, port, serverBindHostInput, serverApiPrefixInput)
                            createDialogFramework = null
                        }
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { createDialogFramework = null }) { Text("Cancel") }
            },
        )
    }

    if (pendingExternalExposeCreate && createDialogFramework != null) {
        val fw = createDialogFramework!!
        JarvisConfirmationDialog(
            title = "External Network Exposure Warning",
            message = "Binding to 0.0.0.0 exposes this server to devices on the same Wi-Fi/LAN. Keep 127.0.0.1 unless external access is required. Continue?",
            confirmLabel = "Expose 0.0.0.0",
            cancelLabel = "Cancel",
            onConfirm = {
                val port = serverPortInput.toIntOrNull() ?: fw.defaultPort
                onCreateServer(serverNameInput, fw, port, "0.0.0.0", serverApiPrefixInput)
                pendingExternalExposeCreate = false
                createDialogFramework = null
            },
            onDismiss = { pendingExternalExposeCreate = false },
        )
    }

    // Edit Port & API Dialog
    editConfigServerId?.let { srvId ->
        AlertDialog(
            onDismissRequest = { editConfigServerId = null },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Port & API Management", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editPortInput,
                        onValueChange = { editPortInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = editApiInput,
                        onValueChange = { editApiInput = it },
                        label = { Text("API Route Prefix") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisGlassFilterChip(
                            label = "127.0.0.1",
                            selected = editBindInput == "127.0.0.1",
                            onClick = { editBindInput = "127.0.0.1" },
                        )
                        JarvisGlassFilterChip(
                            label = "0.0.0.0",
                            selected = editBindInput == "0.0.0.0",
                            onClick = { editBindInput = "0.0.0.0" },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editBindInput == "0.0.0.0") {
                            pendingExternalExposeEdit = true
                        } else {
                            onUpdateServerConfig(
                                srvId,
                                editPortInput.toIntOrNull() ?: 8101,
                                editBindInput,
                                editApiInput,
                            )
                            editConfigServerId = null
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editConfigServerId = null }) { Text("Cancel") }
            },
        )
    }

    if (pendingExternalExposeEdit && editConfigServerId != null) {
        val srvId = editConfigServerId!!
        JarvisConfirmationDialog(
            title = "Confirm External Network Exposure",
            message = "Allowing 0.0.0.0 binds this server beyond localhost. Are you sure?",
            confirmLabel = "Confirm",
            cancelLabel = "Cancel",
            onConfirm = {
                onUpdateServerConfig(srvId, editPortInput.toIntOrNull() ?: 8101, "0.0.0.0", editApiInput)
                pendingExternalExposeEdit = false
                editConfigServerId = null
            },
            onDismiss = { pendingExternalExposeEdit = false },
        )
    }

    confirmAction?.let { (srvId, action) ->
        val (title, msg, destructive) = when (action) {
            ServerConfirmAction.STOP -> Triple("Stop Server", "Code execution is currently disabled on the 8098 backend. Mark this server configuration as stopped?", false)
            ServerConfirmAction.RESTART -> Triple("Restart Server", "Restart this server now?", false)
            ServerConfirmAction.DELETE -> Triple("Delete Server", "Remove this managed server configuration from Server Manager?", true)
        }
        JarvisConfirmationDialog(
            title = title,
            message = msg,
            confirmLabel = title.substringBefore(' '),
            cancelLabel = strings.cancelButton,
            isDestructive = destructive,
            onConfirm = {
                when (action) {
                    ServerConfirmAction.STOP -> onStopServer(srvId)
                    ServerConfirmAction.RESTART -> onRestartServer(srvId)
                    ServerConfirmAction.DELETE -> onDeleteServer(srvId)
                }
                confirmAction = null
            },
            onDismiss = { confirmAction = null },
        )
    }

    logsServerId?.let { srvId ->
        val server = studioState.servers.firstOrNull { it.id == srvId }
        AlertDialog(
            onDismissRequest = { logsServerId = null },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Server Logs • ${server?.name.orEmpty()}", color = glass.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    val logs = server?.logs.orEmpty()
                    Text(
                        text = if (logs.isEmpty()) {
                            "No logs captured yet. Code execution is currently disabled on the 8098 backend; use Sync/Start to push files to 8098 or tap Refresh."
                        } else {
                            logs.joinToString("\n")
                        },
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = glass.textSecondary,
                        ),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onRefreshLogs(srvId) }) { Text("Refresh") }
            },
            dismissButton = {
                TextButton(onClick = { logsServerId = null }) { Text("Close") }
            },
        )
    }

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Developer Studio & Project API (8098)", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Main DK JARVIS AI API runs on http://127.0.0.1:8095 and the Qwen model backend runs on http://127.0.0.1:8096. Code execution is currently disabled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Text(
                        text = "Developer Studio & Project Management API runs on http://127.0.0.1:8098 exposing:\n• GET /health\n• GET /api/projects\n• POST /api/projects\n• GET /api/projects/{name}/files\n• POST /api/projects/{name}/files\n• GET /api/projects/{name}/file?filename=...\n• PUT /api/projects/{name}/file?filename=...\n• DELETE /api/projects/{name}/file?filename=...\n• GET /api/projects/{name}/folders\n• POST /api/projects/{name}/folders\n• GET /api/templates\n• POST /api/projects/{name}/template",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = glass.accentCyan),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showGuideDialog = false }) { Text("Got It") }
            },
        )
    }
}

@Composable
private fun ManagedServerCard(
    server: ManagedServerConfig,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onDelete: () -> Unit,
    onEditPortAndApi: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    val statusColor = when (server.status) {
        ManagedServerStatus.ONLINE -> glass.success
        ManagedServerStatus.STARTING -> glass.accentCyan
        ManagedServerStatus.OFFLINE -> glass.textSecondary
        ManagedServerStatus.FAILED -> glass.error
    }

    JarvisGlassCard(highlighted = isSelected, onClick = onSelect) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                    )
                    Text(
                        text = "${server.framework.displayName} • ${server.bindHost}:${server.port} • ${server.apiPrefix}",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                    )
                }
                JarvisGlassPill(
                    label = server.status.label,
                    color = statusColor,
                    pulsing = server.status == ManagedServerStatus.STARTING || server.status == ManagedServerStatus.ONLINE,
                    modifier = Modifier.testTag("server_status_${server.id}"),
                )
            }

            Text(
                text = server.statusDetail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (server.status == ManagedServerStatus.FAILED) glass.error else glass.textSecondary,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStart,
                    enabled = server.status != ManagedServerStatus.STARTING,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.success,
                        contentColor = glass.textOnAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Start")
                }

                OutlinedButton(
                    onClick = onStop,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop")
                }

                OutlinedButton(
                    onClick = onRestart,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restart")
                }

                OutlinedButton(onClick = onOpenLogs, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Logs")
                }

                OutlinedButton(onClick = onEditPortAndApi, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Port/API")
                }

                OutlinedButton(onClick = onOpenFiles, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Files")
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete server", tint = glass.error)
                }
            }
        }
    }
}
