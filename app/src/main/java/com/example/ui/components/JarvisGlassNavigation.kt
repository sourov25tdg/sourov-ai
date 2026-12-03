package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.AppStrings
import com.example.ui.theme.JarvisThemeTokens

enum class JarvisNavSection(
    val route: String,
    val icon: ImageVector,
    val primaryBottomBar: Boolean,
) {
    HOME("home", Icons.Rounded.Home, true),
    CHAT("chat", Icons.AutoMirrored.Rounded.Chat, true),
    VOICE_ASSISTANT("voice_assistant", Icons.Rounded.Mic, true),
    DEVELOPER_STUDIO("developer_studio", Icons.Rounded.Code, true),
    SERVER_MANAGER("server_manager", Icons.Rounded.Terminal, true),
    PROJECTS("projects", Icons.Rounded.FolderOpen, false),
    SETTINGS("settings", Icons.Rounded.Settings, false),
}

fun JarvisNavSection.label(strings: AppStrings): String = when (this) {
    JarvisNavSection.HOME -> strings.navHome
    JarvisNavSection.CHAT -> strings.navAiChat
    JarvisNavSection.VOICE_ASSISTANT -> strings.navVoiceAssistant
    JarvisNavSection.DEVELOPER_STUDIO -> strings.navDeveloperStudio
    JarvisNavSection.SERVER_MANAGER -> strings.navServerManager
    JarvisNavSection.PROJECTS -> strings.navProjects
    JarvisNavSection.SETTINGS -> strings.navSettings
}

@Composable
fun JarvisGlassDrawerContent(
    currentRoute: String?,
    strings: AppStrings,
    activeAiDescription: String,
    pendingReviewCount: Int,
    onSelectSection: (JarvisNavSection) -> Unit,
    onOpenDkJarvisServer: () -> Unit,
    onOpenDownloadModels: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    ModalDrawerSheet(
        modifier = modifier
            .width(296.dp)
            .testTag("jarvis_glass_drawer"),
        drawerContainerColor = if (glass.isDark) {
            Color(0xF00D1726)
        } else {
            Color(0xF2F4F8FF)
        },
        drawerContentColor = glass.textPrimary,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 16.dp),
        ) {
            // Drawer Header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorderBright),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = glass.accentCyan,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = if (glass.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Toggle theme",
                                tint = glass.accentCyan,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = activeAiDescription,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.accentCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            JarvisNavSection.entries.forEach { section ->
                val selected = currentRoute == section.route
                val badgeText = if (section == JarvisNavSection.DEVELOPER_STUDIO && pendingReviewCount > 0) {
                    "$pendingReviewCount"
                } else {
                    null
                }
                NavigationDrawerItem(
                    label = {
                        Text(
                            text = section.label(strings),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    selected = selected,
                    onClick = { onSelectSection(section) },
                    icon = {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = null,
                        )
                    },
                    badge = badgeText?.let { count ->
                        {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = glass.warningSurface,
                            ) {
                                Text(
                                    text = count,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.warningText,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .testTag("drawer_nav_${section.route}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = glass.accentCyan.copy(alpha = 0.16f),
                        selectedIconColor = glass.accentCyan,
                        selectedTextColor = glass.accentCyan,
                        unselectedContainerColor = Color.Transparent,
                        unselectedIconColor = glass.textSecondary,
                        unselectedTextColor = glass.textPrimary,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            NavigationDrawerItem(
                label = { Text(text = "DK JARVIS AI (8095)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selected = currentRoute == "dk_jarvis_server",
                onClick = onOpenDkJarvisServer,
                icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .testTag("drawer_nav_dk_jarvis_server"),
                shape = RoundedCornerShape(14.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = glass.accentCyan.copy(alpha = 0.16f),
                    selectedIconColor = glass.accentCyan,
                    selectedTextColor = glass.accentCyan,
                    unselectedContainerColor = Color.Transparent,
                    unselectedIconColor = glass.textSecondary,
                    unselectedTextColor = glass.textPrimary,
                ),
            )

            NavigationDrawerItem(
                label = { Text(text = strings.downloadModelsTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selected = currentRoute == "download_models",
                onClick = onOpenDownloadModels,
                icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .testTag("drawer_nav_download_models"),
                shape = RoundedCornerShape(14.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = glass.accentCyan.copy(alpha = 0.16f),
                    selectedIconColor = glass.accentCyan,
                    selectedTextColor = glass.accentCyan,
                    unselectedContainerColor = Color.Transparent,
                    unselectedIconColor = glass.textSecondary,
                    unselectedTextColor = glass.textPrimary,
                ),
            )
        }
    }
}

@Composable
fun JarvisGlassBottomBar(
    currentRoute: String?,
    strings: AppStrings,
    onSelectSection: (JarvisNavSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val primarySections = JarvisNavSection.entries.filter { it.primaryBottomBar }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = glass.glassSurface.copy(alpha = if (glass.isDark) 0.92f else 0.94f),
        border = BorderStroke(1.dp, glass.glassBorder),
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                primarySections.forEach { section ->
                    val selected = currentRoute == section.route
                    val tint = if (selected) glass.accentCyan else glass.textSecondary
                    val pillColor = if (selected) {
                        glass.accentCyan.copy(alpha = 0.15f)
                    } else {
                        Color.Transparent
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSection(section) }
                            .testTag("bottom_nav_${section.route}"),
                        color = pillColor,
                        shape = RoundedCornerShape(14.dp),
                        border = if (selected) {
                            BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.42f))
                        } else {
                            null
                        },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = section.label(strings),
                                tint = tint,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = section.label(strings),
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JarvisGlassNavRail(
    currentRoute: String?,
    strings: AppStrings,
    onSelectSection: (JarvisNavSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = glass.glassSurface.copy(alpha = if (glass.isDark) 0.90f else 0.92f),
        border = BorderStroke(1.dp, glass.glassBorder),
    ) {
        NavigationRail(
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding(),
            containerColor = Color.Transparent,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            JarvisNavSection.entries.forEach { section ->
                val selected = currentRoute == section.route
                NavigationRailItem(
                    selected = selected,
                    onClick = { onSelectSection(section) },
                    icon = {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = section.label(strings),
                        )
                    },
                    label = {
                        Text(
                            text = section.label(strings),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = glass.accentCyan,
                        selectedTextColor = glass.accentCyan,
                        indicatorColor = glass.accentCyan.copy(alpha = 0.16f),
                        unselectedIconColor = glass.textSecondary,
                        unselectedTextColor = glass.textSecondary,
                    ),
                    modifier = Modifier.testTag("rail_nav_${section.route}"),
                )
            }
        }
    }
}
