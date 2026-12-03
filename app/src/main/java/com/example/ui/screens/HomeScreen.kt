package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiMode
import com.example.data.DkJarvisConnectionStatus
import com.example.studio.ManagedServerStatus
import com.example.studio.SandboxConnectionStatus
import com.example.studio.StudioUiState
import com.example.ui.JarvisUiState
import com.example.ui.components.JarvisGlassBackground
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.JarvisGlassPill
import com.example.ui.theme.JarvisThemeTokens
import com.example.ui.theme.ThemeMode

@Composable
fun HomeScreen(
    jarvisState: JarvisUiState,
    studioState: StudioUiState,
    onNavigateToChat: () -> Unit,
    onNavigateToVoice: () -> Unit,
    onNavigateToStudio: () -> Unit,
    onNavigateToServers: () -> Unit,
    onNavigateToProjects: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDkJarvisServer: () -> Unit,
    onToggleThemeMode: (ThemeMode) -> Unit,
    onOpenMenuClick: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val strings = jarvisState.strings
    val isDarkActive = glass.isDark

    val onlineServersCount = studioState.servers.count { it.status == ManagedServerStatus.ONLINE }
    val pendingReviewCount = studioState.pendingReviewTasks.size

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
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
                        IconButton(
                            onClick = onOpenMenuClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open navigation menu",
                                tint = glass.accentCyan,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.homeWelcomeTagline,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                onToggleThemeMode(if (isDarkActive) ThemeMode.LIGHT else ThemeMode.DARK)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_theme_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (isDarkActive) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Toggle Dark or Light Glass theme",
                                tint = glass.accentCyan,
                            )
                        }
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = strings.settingsContentDesc,
                                tint = glass.textSecondary,
                            )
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
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // System Status Hero Card
                    JarvisGlassCard(highlighted = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = glass.accentCyan,
                                    )
                                    Text(
                                        text = jarvisState.activeTargetDescription,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = glass.textPrimary,
                                    )
                                }
                                JarvisGlassPill(
                                    label = if (jarvisState.isCurrentModeReady) "Ready" else "Setup Needed",
                                    color = if (jarvisState.isCurrentModeReady) glass.success else glass.warningText,
                                    pulsing = jarvisState.isCurrentModeReady,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val dkStatus = jarvisState.dkJarvisServerState.status
                                val dkColor = when (dkStatus) {
                                    DkJarvisConnectionStatus.CONNECTED -> glass.success
                                    DkJarvisConnectionStatus.CONNECTING -> glass.accentCyan
                                    DkJarvisConnectionStatus.OFFLINE -> glass.error
                                    DkJarvisConnectionStatus.DISCONNECTED -> glass.textSecondary
                                }
                                JarvisGlassPill(
                                    label = "Termux AI (8095): ${dkStatus.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                    color = dkColor,
                                )

                                val sbStatus = studioState.sandboxHealth.status
                                val sbColor = when (sbStatus) {
                                    SandboxConnectionStatus.ONLINE -> glass.success
                                    SandboxConnectionStatus.CHECKING -> glass.accentCyan
                                    SandboxConnectionStatus.OFFLINE -> glass.error
                                    SandboxConnectionStatus.UNKNOWN -> glass.textSecondary
                                }
                                JarvisGlassPill(
                                    label = "Studio API (8098): ${sbStatus.displayLabel}",
                                    color = sbColor,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onNavigateToChat,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("home_open_chat_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = glass.accentCyan,
                                        contentColor = glass.textOnAccent,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.navAiChat, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onNavigateToVoice,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("home_open_voice_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, glass.glassBorderBright),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.accentCyan),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.navVoiceAssistant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    Text(
                        text = strings.homeQuickModulesHeader,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                    )

                    // All 7 Sections accessible cleanly in 2-column Glass cards
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HomeModuleCard(
                                title = strings.navAiChat,
                                subtitle = "${jarvisState.messages.size} messages • Text & Voice",
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                accent = glass.accentCyan,
                                onClick = onNavigateToChat,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_chat"),
                            )
                            HomeModuleCard(
                                title = strings.navVoiceAssistant,
                                subtitle = "Bangla & English • Auto TTS",
                                icon = Icons.Rounded.Mic,
                                accent = glass.accentBlue,
                                onClick = onNavigateToVoice,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_voice"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HomeModuleCard(
                                title = strings.navDeveloperStudio,
                                subtitle = if (pendingReviewCount > 0) {
                                    "$pendingReviewCount pending review"
                                } else {
                                    "${studioState.tasks.size} tasks • Code & Debug"
                                },
                                icon = Icons.Rounded.Code,
                                accent = glass.accentCyan,
                                onClick = onNavigateToStudio,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_studio"),
                            )
                            HomeModuleCard(
                                title = strings.navServerManager,
                                subtitle = "$onlineServersCount/${studioState.servers.size} servers online",
                                icon = Icons.Rounded.Terminal,
                                accent = glass.accentBlue,
                                onClick = onNavigateToServers,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_servers"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HomeModuleCard(
                                title = strings.navProjects,
                                subtitle = "${studioState.projects.size} saved workspaces",
                                icon = Icons.Rounded.FolderOpen,
                                accent = glass.accentCyan,
                                onClick = onNavigateToProjects,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_projects"),
                            )
                            HomeModuleCard(
                                title = strings.navSettings,
                                subtitle = "Models, APIs, Theme & Voice",
                                icon = Icons.Rounded.Settings,
                                accent = glass.accentBlue,
                                onClick = onNavigateToSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_card_settings"),
                            )
                        }
                        HomeModuleCard(
                            title = strings.dkJarvisSectionTitle,
                            subtitle = if (jarvisState.settings.aiMode == AiMode.DK_JARVIS_AI) {
                                "Active mode • Termux Qwen 2.5 3B (127.0.0.1:8095)"
                            } else {
                                "Configure Termux Bearer key & health check"
                            },
                            icon = Icons.Rounded.Dns,
                            accent = glass.success,
                            onClick = onNavigateToDkJarvisServer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_card_termux"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    JarvisGlassCard(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
