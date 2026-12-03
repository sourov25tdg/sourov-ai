package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.DownloadStatus
import com.example.ai.ModelDownloadState
import com.example.data.DownloadableModelSpec
import com.example.data.VerifiedModelCatalog
import com.example.data.local.LocalModelEntity
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.ui.JarvisUiState
import com.example.ui.theme.JarvisAmberBorder
import com.example.ui.theme.JarvisAmberText
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisError
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisSuccess
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisSurfaceHighlight
import com.example.ui.theme.JarvisTextOnCyan
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import kotlin.math.roundToInt

@Composable
fun DownloadModelsScreen(
    state: JarvisUiState,
    onBackClick: () -> Unit,
    onStartOrResumeDownload: (DownloadableModelSpec) -> Unit,
    onPauseDownload: (String) -> Unit,
    onCancelDownload: (DownloadableModelSpec) -> Unit,
    onActivateInstalledModel: (LocalModelEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = com.example.ui.theme.JarvisThemeTokens.glass
    val strings = state.strings

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("download_models_screen"),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = glass.glassSurface, tonalElevation = 0.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("download_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backContentDesc,
                                tint = glass.accentCyan,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.downloadModelsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary,
                        )
                    }
                    HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
                }
            }
        },
    ) { innerPadding ->
        com.example.ui.components.JarvisGlassBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "storage_header") {
                    Spacer(modifier = Modifier.height(12.dp))
                    state.deviceResources?.let { res ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = glass.glassSurfaceElevated,
                            border = BorderStroke(1.dp, glass.glassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storage,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${strings.storageFreeLabel}: ${formatBytes(res.availableStorageBytes)} • " +
                                        "${strings.ramFreeLabel}: ${formatBytes(res.availableRamBytes)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = glass.textPrimary,
                                )
                            }
                        }
                    }
                }

                items(VerifiedModelCatalog.downloadableModels, key = { it.id }) { spec ->
                    val installedEntity = state.localModels.firstOrNull {
                        it.catalogId == spec.id || it.id == spec.id
                    }
                    val dlState = state.downloadStates[spec.id] ?: ModelDownloadState(
                        modelId = spec.id,
                        status = if (installedEntity != null) DownloadStatus.INSTALLED else DownloadStatus.IDLE,
                        totalBytes = spec.approximateSizeBytes,
                    )

                    DownloadModelCard(
                        spec = spec,
                        downloadState = dlState,
                        installedEntity = installedEntity,
                        appLanguage = state.settings.appLanguage,
                        strings = strings,
                        onStartOrResume = { onStartOrResumeDownload(spec) },
                        onPause = { onPauseDownload(spec.id) },
                        onCancel = { onCancelDownload(spec) },
                        onActivate = { installedEntity?.let(onActivateInstalledModel) },
                    )
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
        }
    }
}

@Composable
private fun DownloadModelCard(
    spec: DownloadableModelSpec,
    downloadState: ModelDownloadState,
    installedEntity: LocalModelEntity?,
    appLanguage: AppLanguage,
    strings: AppStrings,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit,
) {
    val glass = com.example.ui.theme.JarvisThemeTokens.glass
    val isInstalled = installedEntity != null || downloadState.status == DownloadStatus.INSTALLED
    val languages = if (appLanguage == AppLanguage.BANGLA) spec.supportedLanguagesBn else spec.supportedLanguagesEn
    val description = if (appLanguage == AppLanguage.BANGLA) spec.descriptionBn else spec.descriptionEn

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_model_card_${spec.id}"),
        shape = RoundedCornerShape(16.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (installedEntity?.isActive == true) glass.accentCyan else glass.glassBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${spec.sizeDisplay} • ${spec.sourceRepo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.accentCyan,
                    )
                }
                if (isInstalled) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = glass.success.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, glass.success.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = glass.success,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (installedEntity?.isActive == true) strings.activeBadge else strings.installedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.success,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${strings.supportedLanguagesPrefix} $languages • Min RAM: ${spec.minRecommendedRamMb} MB",
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary,
            )

            if (downloadState.status == DownloadStatus.DOWNLOADING ||
                downloadState.status == DownloadStatus.PAUSED ||
                downloadState.status == DownloadStatus.VERIFYING
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                val pct = (downloadState.progress * 100f).roundToInt()
                LinearProgressIndicator(
                    progress = { downloadState.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = glass.accentCyan,
                    trackColor = glass.glassSurfaceHighlight,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (downloadState.status == DownloadStatus.VERIFYING) {
                        strings.verifyingLabel
                    } else {
                        "${formatBytes(downloadState.downloadedBytes)} / ${formatBytes(downloadState.totalBytes)} ($pct%)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.accentCyan,
                )
            }

            if (downloadState.status == DownloadStatus.FAILED && !downloadState.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = downloadState.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.error,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            when {
                isInstalled -> {
                    if (installedEntity != null && !installedEntity.isActive) {
                        Button(
                            onClick = onActivate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("activate_downloaded_${spec.id}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accentCyan,
                                contentColor = glass.textOnAccent,
                            ),
                        ) {
                            Text(text = strings.activateButton, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                downloadState.status == DownloadStatus.DOWNLOADING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("pause_download_${spec.id}"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, glass.warningBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.warningText),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.pauseButton, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("cancel_download_${spec.id}"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, glass.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.cancelButton, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                downloadState.status == DownloadStatus.PAUSED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStartOrResume,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("resume_download_${spec.id}"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accentCyan,
                                contentColor = glass.textOnAccent,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.resumeButton, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("cancel_download_${spec.id}"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, glass.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = strings.cancelButton, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onStartOrResume,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("start_download_${spec.id}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.accentCyan,
                            contentColor = glass.textOnAccent,
                        ),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (downloadState.status == DownloadStatus.FAILED) {
                                strings.retryButton
                            } else {
                                strings.downloadButton
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
