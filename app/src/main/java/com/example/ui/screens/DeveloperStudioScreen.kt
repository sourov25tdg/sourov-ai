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
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.studio.AiTaskRecord
import com.example.studio.AiTaskStatus
import com.example.studio.AiTaskType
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
fun DeveloperStudioScreen(
    studioState: StudioUiState,
    strings: AppStrings,
    activeAiLabel: String,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, ProjectFramework, String) -> Unit,
    onOpenFile: (String) -> Unit,
    onEditorContentChanged: (String) -> Unit,
    onSaveFile: () -> Unit,
    onCreateNewFile: (String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onSubmitAiTask: (AiTaskType, String, String?) -> Unit,
    onCancelTask: (String) -> Unit,
    onApplyTaskChanges: (String) -> Unit,
    onDiscardTaskChanges: (String) -> Unit,
    onDismissStatus: () -> Unit,
    onOpenMenuClick: () -> Unit,
    onCreateFolder: (String) -> Unit = {},
    onSyncBackend: () -> Unit = {},
    onRefreshTemplates: () -> Unit = {},
    onApplyTemplate: (String, String) -> Unit = { _, _ -> },
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedTaskType by rememberSaveable { mutableStateOf(AiTaskType.GENERATE_CODE) }
    var taskPrompt by rememberSaveable { mutableStateOf("") }

    var showNewFileDialog by rememberSaveable { mutableStateOf(false) }
    var newFilePathInput by rememberSaveable { mutableStateOf("routes/new_route.py") }
    var showNewFolderDialog by rememberSaveable { mutableStateOf(false) }
    var newFolderPathInput by rememberSaveable { mutableStateOf("src/routes") }
    var showTemplatesDialog by rememberSaveable { mutableStateOf(false) }
    var showNewProjectDialog by rememberSaveable { mutableStateOf(false) }
    var newProjName by rememberSaveable { mutableStateOf("") }
    var newProjFramework by rememberSaveable { mutableStateOf(ProjectFramework.FLASK) }

    var pendingDeleteFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingExternalApplyTaskId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("developer_studio_screen"),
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
                                text = strings.studioTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$activeAiLabel • ${studioState.selectedProject?.name ?: "No Project Selected"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { showNewProjectDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("studio_new_project_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "New Project", tint = glass.accentCyan)
                        }
                    }

                    // Sub-tabs: AI Tasks | Code & Files | Pending Review
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        JarvisGlassFilterChip(
                            label = strings.studioTasksTab,
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.testTag("studio_tab_tasks"),
                        )
                        JarvisGlassFilterChip(
                            label = "${strings.studioEditorTab} (${studioState.projectFiles.size})",
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("studio_tab_editor"),
                        )
                        JarvisGlassFilterChip(
                            label = "${strings.studioReviewTab} (${studioState.pendingReviewTasks.size})",
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            modifier = Modifier.testTag("studio_tab_review"),
                        )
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
                    AnimatedVisibility(visible = !studioState.statusMessage.isNullOrBlank()) {
                        JarvisGlassCard(
                            accentBorder = if (studioState.statusIsError) glass.error else glass.accentCyan,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = studioState.statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (studioState.statusIsError) glass.error else glass.accentCyan,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = onDismissStatus, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = glass.textSecondary)
                                }
                            }
                        }
                    }

                    // Developer Studio API (8098) Status & Execution Disabled Strip
                    val apiStatus = studioState.sandboxHealth.status
                    val apiStatusColor = when (apiStatus) {
                        SandboxConnectionStatus.ONLINE -> glass.success
                        SandboxConnectionStatus.CHECKING -> glass.accentCyan
                        SandboxConnectionStatus.OFFLINE -> glass.error
                        SandboxConnectionStatus.UNKNOWN -> glass.textSecondary
                    }
                    JarvisGlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    JarvisGlassPill(
                                        label = "API (8098): ${apiStatus.displayLabel}",
                                        color = apiStatusColor,
                                        pulsing = apiStatus == SandboxConnectionStatus.CHECKING,
                                    )
                                    JarvisGlassPill(
                                        label = "Execution Disabled",
                                        color = glass.warningText,
                                    )
                                }
                                Text(
                                    text = studioState.sandboxHealth.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = onSyncBackend,
                                enabled = !studioState.isBackendSyncing,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("studio_sync_backend_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sync")
                            }
                        }
                    }

                    // Active Workspace Selector Strip
                    if (studioState.projects.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            studioState.projects.forEach { project ->
                                JarvisGlassFilterChip(
                                    label = "${project.name} (${project.framework.displayName})",
                                    selected = project.id == studioState.selectedProjectId,
                                    onClick = { onSelectProject(project.id) },
                                )
                            }
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            // AI Task Panel
                            JarvisGlassCard(highlighted = true) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = "AI Task Controls",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = glass.textPrimary,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AiTaskType.entries.forEach { type ->
                                            val label = if (studioState.settings.appLanguage == AppLanguage.BANGLA) {
                                                type.labelBn
                                            } else {
                                                type.labelEn
                                            }
                                            JarvisGlassFilterChip(
                                                label = label,
                                                selected = selectedTaskType == type,
                                                onClick = { selectedTaskType = type },
                                                modifier = Modifier.testTag("task_type_${type.id}"),
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = taskPrompt,
                                        onValueChange = { taskPrompt = it },
                                        placeholder = {
                                            Text(strings.studioPromptPlaceholder, color = glass.textSecondary)
                                        },
                                        minLines = 3,
                                        maxLines = 6,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("studio_task_prompt_input"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = glass.accentCyan,
                                            unfocusedBorderColor = glass.glassBorder,
                                            focusedTextColor = glass.textPrimary,
                                            unfocusedTextColor = glass.textPrimary,
                                        ),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Button(
                                            onClick = {
                                                onSubmitAiTask(
                                                    selectedTaskType,
                                                    taskPrompt,
                                                    if (selectedTaskType == AiTaskType.CREATE_PROJECT) {
                                                        null
                                                    } else {
                                                        studioState.selectedProjectId
                                                    },
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("studio_submit_task_button"),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = glass.accentCyan,
                                                contentColor = glass.textOnAccent,
                                            ),
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.studioSubmitTaskButton)
                                        }

                                        val activeTask = studioState.runningTask
                                        if (activeTask != null) {
                                            OutlinedButton(
                                                onClick = { onCancelTask(activeTask.id) },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("studio_cancel_task_button"),
                                                shape = RoundedCornerShape(14.dp),
                                                border = BorderStroke(1.dp, glass.error),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                                            ) {
                                                Text(strings.studioCancelTaskButton)
                                            }
                                        }
                                    }
                                }
                            }

                            if (studioState.tasks.isEmpty()) {
                                JarvisEmptyGlassCard(
                                    title = "No AI Developer Tasks Yet",
                                    description = "Submit a coding, Flask/FastAPI project creation, debugging, or explanation task above. Generated files are held for your review before applying.",
                                )
                            } else {
                                studioState.tasks.forEach { task ->
                                    AiTaskRecordCard(
                                        task = task,
                                        strings = strings,
                                        onCancel = { onCancelTask(task.id) },
                                        onReview = { selectedTab = 2 },
                                    )
                                }
                            }
                        }

                        1 -> {
                            // Code & Files Workspace Editor
                            if (studioState.selectedProject == null) {
                                JarvisEmptyGlassCard(
                                    title = "No Workspace Project Selected",
                                    description = "Create a new Python, Flask, FastAPI, Web, or Kotlin project to inspect and edit files.",
                                    actionLabel = "Create Project",
                                    onAction = { showNewProjectDialog = true },
                                )
                            } else {
                                JarvisGlassCard {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "Project Files",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = glass.textPrimary,
                                            )
                                            if (studioState.selectedFilePath != null) {
                                                IconButton(
                                                    onClick = { pendingDeleteFile = studioState.selectedFilePath },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete File",
                                                        tint = glass.error,
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { showNewFolderDialog = true },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, glass.glassBorderBright),
                                                modifier = Modifier.testTag("studio_new_folder_button"),
                                            ) {
                                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("New Folder")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onRefreshTemplates()
                                                    showTemplatesDialog = true
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, glass.glassBorderBright),
                                                modifier = Modifier.testTag("studio_templates_button"),
                                            ) {
                                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Templates")
                                            }
                                            OutlinedButton(
                                                onClick = { showNewFileDialog = true },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, glass.glassBorderBright),
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("New File")
                                            }
                                        }

                                        if (studioState.projectFolders.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "Folders:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = glass.textSecondary,
                                                )
                                                studioState.projectFolders.forEach { folder ->
                                                    JarvisGlassPill(
                                                        label = "${folder.path}/",
                                                        color = glass.accentBlue,
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            studioState.projectFiles.forEach { file ->
                                                JarvisGlassFilterChip(
                                                    label = file.relativePath,
                                                    selected = file.relativePath == studioState.selectedFilePath,
                                                    onClick = { onOpenFile(file.relativePath) },
                                                )
                                            }
                                        }

                                        if (studioState.selectedFilePath != null) {
                                            OutlinedTextField(
                                                value = studioState.editorContent,
                                                onValueChange = onEditorContentChanged,
                                                textStyle = TextStyle(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 13.sp,
                                                    color = glass.textPrimary,
                                                ),
                                                minLines = 10,
                                                maxLines = 22,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("studio_code_editor"),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = glass.accentCyan,
                                                    unfocusedBorderColor = glass.glassBorder,
                                                ),
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Button(
                                                    onClick = onSaveFile,
                                                    enabled = studioState.isEditorDirty,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("studio_save_file_button"),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = glass.accentCyan,
                                                        contentColor = glass.textOnAccent,
                                                    ),
                                                ) {
                                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Save")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onSubmitAiTask(
                                                            AiTaskType.DEBUG_CODE,
                                                            "Find and fix any bugs, security issues, or syntax errors in ${studioState.selectedFilePath}.",
                                                            studioState.selectedProjectId,
                                                        )
                                                        selectedTab = 0
                                                    },
                                                    modifier = Modifier.height(48.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                ) {
                                                    Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Debug")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onSubmitAiTask(
                                                            AiTaskType.EXPLAIN_CODE,
                                                            "Explain what ${studioState.selectedFilePath} does step by step.",
                                                            studioState.selectedProjectId,
                                                        )
                                                        selectedTab = 0
                                                    },
                                                    modifier = Modifier.height(48.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Explain")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Pending Review Before Applying Changes
                            val reviewList = studioState.pendingReviewTasks
                            if (reviewList.isEmpty()) {
                                JarvisEmptyGlassCard(
                                    title = "No Pending Code Changes",
                                    description = "Generated or debugged files appear here for inspection before anything is written to your workspace.",
                                )
                            } else {
                                reviewList.forEach { task ->
                                    JarvisGlassCard(highlighted = true) {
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
                                                Text(
                                                    text = task.type.labelEn,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = glass.accentCyan,
                                                )
                                                JarvisGlassPill(
                                                    label = "${task.pendingChanges.size} file(s)",
                                                    color = glass.warningText,
                                                )
                                            }
                                            Text(
                                                text = task.explanation,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = glass.textPrimary,
                                            )

                                            if (task.hasExternalExposeWarning) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = glass.warningSurface,
                                                    border = BorderStroke(1.dp, glass.warningBorder),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = glass.warningText)
                                                        Text(
                                                            text = "Warning: Generated code references 0.0.0.0 (external LAN exposure). Review before applying.",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = glass.warningText,
                                                        )
                                                    }
                                                }
                                            }

                                            task.pendingChanges.forEach { change ->
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = glass.glassSurface,
                                                    border = BorderStroke(1.dp, glass.glassBorder),
                                                ) {
                                                    Column(modifier = Modifier.padding(12.dp)) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                        ) {
                                                            Text(
                                                                text = change.relativePath,
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = glass.accentCyan,
                                                            )
                                                            Text(
                                                                text = if (change.isNewFile) "NEW FILE" else "UPDATE",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = glass.success,
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = change.content.take(1600),
                                                            style = TextStyle(
                                                                fontFamily = FontFamily.Monospace,
                                                                fontSize = 12.sp,
                                                                color = glass.textSecondary,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Button(
                                                    onClick = {
                                                        if (task.hasExternalExposeWarning) {
                                                            pendingExternalApplyTaskId = task.id
                                                        } else {
                                                            onApplyTaskChanges(task.id)
                                                            selectedTab = 1
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("studio_apply_changes_button"),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = glass.success,
                                                        contentColor = glass.textOnAccent,
                                                    ),
                                                ) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(strings.studioApplyChangesButton)
                                                }
                                                OutlinedButton(
                                                    onClick = { onDiscardTaskChanges(task.id) },
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("studio_discard_changes_button"),
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, glass.error),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                                                ) {
                                                    Text(strings.studioDiscardChangesButton)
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
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Create New File", color = glass.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newFilePathInput,
                    onValueChange = { newFilePathInput = it },
                    label = { Text("Relative path (e.g. routes/users.py)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateNewFile(newFilePathInput)
                        showNewFileDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Create New Folder", color = glass.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newFolderPathInput,
                    onValueChange = { newFolderPathInput = it },
                    label = { Text("Folder path (e.g. src/routes)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(newFolderPathInput)
                        showNewFolderDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showTemplatesDialog) {
        val currentProject = studioState.selectedProject
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Apply Project Template (8098)", color = glass.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (studioState.availableTemplates.isEmpty()) {
                        Text(
                            text = "No templates loaded yet. Ensure Developer Studio API is online on http://127.0.0.1:8098 and tap Refresh.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                        )
                    } else {
                        studioState.availableTemplates.forEach { tpl ->
                            JarvisGlassCard(
                                onClick = {
                                    if (currentProject != null) {
                                        onApplyTemplate(currentProject.id, tpl.id)
                                        showTemplatesDialog = false
                                    }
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
                TextButton(onClick = { showTemplatesDialog = false }) { Text("Close") }
            },
        )
    }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            containerColor = if (glass.isDark) Color(0xFF101C30) else Color(0xFFF6FBFF),
            title = { Text("Create New Workspace Project", color = glass.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newProjName,
                        onValueChange = { newProjName = it },
                        label = { Text("Project Name") },
                        placeholder = { Text("my-flask-api") },
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProjectFramework.entries.forEach { fw ->
                            JarvisGlassFilterChip(
                                label = fw.displayName,
                                selected = newProjFramework == fw,
                                onClick = { newProjFramework = fw },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateProject(newProjName, newProjFramework, "Created in Developer Studio")
                        newProjName = ""
                        showNewProjectDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteFile?.let { fileToDelete ->
        JarvisConfirmationDialog(
            title = "Delete File",
            message = "Permanently delete '$fileToDelete' from this project?",
            confirmLabel = strings.deleteButton,
            cancelLabel = strings.cancelButton,
            isDestructive = true,
            onConfirm = {
                onDeleteFile(fileToDelete)
                pendingDeleteFile = null
            },
            onDismiss = { pendingDeleteFile = null },
        )
    }

    pendingExternalApplyTaskId?.let { taskId ->
        JarvisConfirmationDialog(
            title = "Confirm External Bind Code",
            message = "Generated files reference 0.0.0.0 which could expose a server beyond localhost. Apply these changes anyway?",
            confirmLabel = strings.studioApplyChangesButton,
            cancelLabel = strings.cancelButton,
            isDestructive = false,
            onConfirm = {
                onApplyTaskChanges(taskId)
                pendingExternalApplyTaskId = null
                selectedTab = 1
            },
            onDismiss = { pendingExternalApplyTaskId = null },
        )
    }
}

@Composable
private fun AiTaskRecordCard(
    task: AiTaskRecord,
    strings: AppStrings,
    onCancel: () -> Unit,
    onReview: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    val statusColor = when (task.status) {
        AiTaskStatus.RUNNING, AiTaskStatus.QUEUED -> glass.accentCyan
        AiTaskStatus.AWAITING_REVIEW -> glass.warningText
        AiTaskStatus.APPLIED, AiTaskStatus.COMPLETED -> glass.success
        AiTaskStatus.CANCELLED -> glass.textSecondary
        AiTaskStatus.FAILED -> glass.error
    }

    JarvisGlassCard {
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
                    Icon(Icons.Rounded.Code, contentDescription = null, tint = glass.accentCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = task.type.labelEn,
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                    )
                }
                JarvisGlassPill(
                    label = task.status.name.replace('_', ' '),
                    color = statusColor,
                    pulsing = task.status == AiTaskStatus.RUNNING,
                )
            }

            Text(
                text = task.prompt,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (task.status == AiTaskStatus.RUNNING) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = glass.accentCyan)
                    Text(task.summary, style = MaterialTheme.typography.labelSmall, color = glass.accentCyan)
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancel) {
                        Text(strings.studioCancelTaskButton, color = glass.error)
                    }
                }
            } else if (!task.errorMessage.isNullOrBlank()) {
                Text(task.errorMessage, style = MaterialTheme.typography.bodyMedium, color = glass.error)
            } else if (task.explanation.isNotBlank()) {
                Text(
                    text = task.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textPrimary,
                    modifier = Modifier.heightIn(max = 180.dp),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (task.status == AiTaskStatus.AWAITING_REVIEW) {
                Button(
                    onClick = onReview,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.accentCyan,
                        contentColor = glass.textOnAccent,
                    ),
                ) {
                    Text("Review ${task.pendingChanges.size} Change(s)")
                }
            }
        }
    }
}
