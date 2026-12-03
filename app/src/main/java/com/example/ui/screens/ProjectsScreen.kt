package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.AppStrings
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

@Composable
fun ProjectsScreen(
    studioState: StudioUiState,
    strings: AppStrings,
    onCreateProject: (String, ProjectFramework, String) -> Unit,
    onOpenInStudio: (String) -> Unit,
    onOpenServers: () -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenMenuClick: () -> Unit,
    onSyncProjects: () -> Unit = {},
    onRefreshTemplates: () -> Unit = {},
    onApplyTemplate: (String, String) -> Unit = { _, _ -> },
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var nameInput by rememberSaveable { mutableStateOf("") }
    var descInput by rememberSaveable { mutableStateOf("") }
    var selectedFramework by rememberSaveable { mutableStateOf(ProjectFramework.FLASK) }
    var pendingDeleteProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var templateTargetProjectId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("projects_screen"),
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
                                text = strings.projectsTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${strings.projectsSubtitle} (${studioState.projects.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("projects_create_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "New Project", tint = glass.accentCyan)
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val apiStatus = studioState.sandboxHealth.status
                    val apiColor = when (apiStatus) {
                        SandboxConnectionStatus.ONLINE -> glass.success
                        SandboxConnectionStatus.CHECKING -> glass.accentCyan
                        SandboxConnectionStatus.OFFLINE -> glass.error
                        SandboxConnectionStatus.UNKNOWN -> glass.textSecondary
                    }
                    JarvisGlassCard(highlighted = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = glass.accentCyan)
                                    Text(
                                        text = "Project API (8098)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                    )
                                }
                                JarvisGlassPill(
                                    label = apiStatus.displayLabel,
                                    color = apiColor,
                                    pulsing = apiStatus == SandboxConnectionStatus.CHECKING,
                                )
                            }
                            Text(
                                text = studioState.sandboxHealth.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (apiStatus == SandboxConnectionStatus.OFFLINE) glass.error else glass.textSecondary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = onSyncProjects,
                                    enabled = !studioState.isBackendSyncing,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("projects_sync_8098_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sync 8098")
                                }
                                JarvisGlassPill(
                                    label = "Code Execution: Disabled",
                                    color = glass.warningText,
                                )
                            }
                        }
                    }

                    if (studioState.projects.isEmpty()) {
                        JarvisEmptyGlassCard(
                            title = "No Saved Projects Yet",
                            description = "Create a Python, Flask, FastAPI, Web, or Kotlin project or generate one using AI Developer Studio.",
                            actionLabel = "Create Project",
                            onAction = { showCreateDialog = true },
                        )
                    } else {
                        studioState.projects.forEach { project ->
                            val isSelected = project.id == studioState.selectedProjectId
                            JarvisGlassCard(
                                highlighted = isSelected,
                                onClick = { onOpenInStudio(project.id) },
                                modifier = Modifier.testTag("project_card_${project.id}"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = glass.accentCyan)
                                            Text(
                                                text = project.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = glass.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        JarvisGlassPill(
                                            label = project.framework.displayName,
                                            color = glass.accentBlue,
                                        )
                                    }

                                    if (project.description.isNotBlank()) {
                                        Text(
                                            text = project.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = glass.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Text(
                                        text = "${project.fileCount} files • Entry: ${project.entryPoint} • ${project.bindHost}:${project.defaultPort}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.textSecondary,
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Button(
                                            onClick = { onOpenInStudio(project.id) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = glass.accentCyan,
                                                contentColor = glass.textOnAccent,
                                            ),
                                        ) {
                                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Open in Studio")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onRefreshTemplates()
                                                templateTargetProjectId = project.id
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, glass.glassBorderBright),
                                        ) {
                                            Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Template")
                                        }
                                        if (project.framework in setOf(
                                                ProjectFramework.PYTHON,
                                                ProjectFramework.FLASK,
                                                ProjectFramework.FASTAPI,
                                            )
                                        ) {
                                            OutlinedButton(
                                                onClick = onOpenServers,
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, glass.glassBorderBright),
                                            ) {
                                                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Servers")
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingDeleteProjectId = project.id },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = glass.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("New Project", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Project Name") },
                        placeholder = { Text("jarvis-api-service") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { descInput = it },
                        label = { Text("Description") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProjectFramework.entries.forEach { fw ->
                            JarvisGlassFilterChip(
                                label = fw.displayName,
                                selected = selectedFramework == fw,
                                onClick = { selectedFramework = fw },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateProject(nameInput, selectedFramework, descInput)
                        nameInput = ""
                        descInput = ""
                        showCreateDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteProjectId?.let { projId ->
        val project = studioState.projects.firstOrNull { it.id == projId }
        JarvisConfirmationDialog(
            title = "Delete Project",
            message = "Delete '${project?.name ?: projId}' and all files inside its workspace folder?",
            confirmLabel = strings.deleteButton,
            cancelLabel = strings.cancelButton,
            isDestructive = true,
            onConfirm = {
                onDeleteProject(projId)
                pendingDeleteProjectId = null
            },
            onDismiss = { pendingDeleteProjectId = null },
        )
    }

    templateTargetProjectId?.let { projId ->
        val targetProject = studioState.projects.firstOrNull { it.id == projId }
        AlertDialog(
            onDismissRequest = { templateTargetProjectId = null },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Apply Template to ${targetProject?.name.orEmpty()}", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (studioState.availableTemplates.isEmpty()) {
                        Text(
                            text = "No templates loaded from 8098 yet. Ensure Project API (8098) is online and tap Refresh.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                        )
                    } else {
                        studioState.availableTemplates.forEach { tpl ->
                            JarvisGlassCard(
                                onClick = {
                                    onApplyTemplate(projId, tpl.id)
                                    templateTargetProjectId = null
                                },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = tpl.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = glass.accentCyan,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (tpl.description.isNotBlank()) {
                                        Text(
                                            text = tpl.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = onRefreshTemplates) { Text("Refresh") }
            },
            dismissButton = {
                TextButton(onClick = { templateTargetProjectId = null }) { Text("Close") }
            },
        )
    }
}
