package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.EngineLoadState
import com.example.data.AiMode
import com.example.data.ApiProvider
import com.example.data.ConnectionStatus
import com.example.data.DkJarvisConnectionStatus
import com.example.data.ProviderUiState
import com.example.data.VerifiedModelCatalog
import com.example.data.local.LocalModelEntity
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.localization.VoiceInputLanguage
import com.example.ui.JarvisUiState
import com.example.ui.JarvisViewModel
import com.example.ui.components.JarvisGlassBackground
import com.example.ui.components.JarvisGlassCard
import com.example.ui.theme.JarvisAmberBorder
import com.example.ui.theme.JarvisAmberSurface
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
import com.example.ui.theme.JarvisThemeTokens
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: JarvisUiState,
    onBackClick: () -> Unit,
    onSelectAiMode: (AiMode) -> Unit,
    onOpenDkJarvisServer: () -> Unit = {},
    onRetryDkJarvisServer: () -> Unit = {},
    onOpenDownloadModels: () -> Unit,
    onImportModelClick: () -> Unit,
    onActivateLocalModel: (LocalModelEntity) -> Unit,
    onDeactivateLocalModels: () -> Unit,
    onDeleteLocalModel: (LocalModelEntity) -> Unit,
    onSaveApiKey: (ApiProvider, String) -> Unit,
    onDeleteApiKey: (ApiProvider) -> Unit,
    onSelectProviderModel: (ApiProvider, String) -> Unit,
    onCustomBaseUrlChanged: (String) -> Unit,
    onTestAndConnectProvider: (ApiProvider, String) -> Unit,
    onDisconnectProvider: (ApiProvider) -> Unit,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    onVoiceLanguageSelected: (VoiceInputLanguage) -> Unit,
    onAutoSpeakChanged: (Boolean) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onTestVoiceClick: () -> Unit,
    onClearChatClick: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit = {},
    onOpenMenuClick: (() -> Unit)? = null,
    bottomNavPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val strings = state.strings
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val isTestingVoice = state.speakingMessageId == JarvisViewModel.TEST_VOICE_ID

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .padding(bottomNavPadding)
            .testTag("settings_screen"),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Surface(color = glass.glassSurface, tonalElevation = 0.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onOpenMenuClick != null) {
                            IconButton(
                                onClick = onOpenMenuClick,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Menu",
                                    tint = glass.accentCyan,
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onBackClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.backContentDesc,
                                    tint = glass.accentCyan,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.settingsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary,
                        )
                    }
                    HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
                }
            }
        },
    ) { innerPadding ->
        JarvisGlassBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .let { mod -> if (onOpenMenuClick == null) mod.navigationBarsPadding() else mod },
        ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!state.statusBannerMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.statusBannerIsError) glass.error.copy(alpha = 0.14f) else glass.glassSurfaceHighlight,
                        border = BorderStroke(
                            1.dp,
                            if (state.statusBannerIsError) glass.error else glass.accentCyan.copy(alpha = 0.5f),
                        ),
                    ) {
                        Text(
                            text = state.statusBannerMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.statusBannerIsError) glass.error else glass.accentCyan,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // 0. Glassmorphism Theme Mode Selector
                SettingsSectionCard(
                    title = strings.settingsThemeSection,
                    icon = Icons.Rounded.DarkMode,
                ) {
                    Text(
                        text = strings.settingsThemeHelper,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val label = if (state.settings.appLanguage == AppLanguage.BANGLA) {
                                mode.labelBn
                            } else {
                                mode.labelEn
                            }
                            SelectionChipCard(
                                label = label,
                                selected = state.settings.themeMode == mode,
                                onClick = { onThemeModeSelected(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_theme_${mode.id}"),
                            )
                        }
                    }
                }

                // 1. AI Mode Selector
                SettingsSectionCard(
                    title = strings.settingsAiModeSection,
                    icon = Icons.Rounded.AutoAwesome,
                ) {
                    Text(
                        text = strings.settingsAiModeHelper,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiMode.entries.chunked(2).forEach { rowModes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowModes.forEach { mode ->
                                    val label = if (state.settings.appLanguage == AppLanguage.BANGLA) {
                                        mode.labelBn
                                    } else {
                                        mode.labelEn
                                    }
                                    SelectionChipCard(
                                        label = label,
                                        selected = state.settings.aiMode == mode,
                                        onClick = { onSelectAiMode(mode) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_ai_mode_${mode.id}"),
                                    )
                                }
                                if (rowModes.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 1b. DK JARVIS AI (Termux Server) Section
                SettingsSectionCard(
                    title = strings.dkJarvisSectionTitle,
                    icon = Icons.Rounded.Dns,
                ) {
                    val serverState = state.dkJarvisServerState
                    val statusLabel = when (serverState.status) {
                        DkJarvisConnectionStatus.CONNECTED -> strings.dkJarvisConnectedStatus
                        DkJarvisConnectionStatus.CONNECTING -> strings.dkJarvisConnectingStatus
                        DkJarvisConnectionStatus.OFFLINE -> strings.dkJarvisOfflineStatus
                        DkJarvisConnectionStatus.DISCONNECTED -> strings.dkJarvisDisconnectedStatus
                    }
                    val statusColor = when (serverState.status) {
                        DkJarvisConnectionStatus.CONNECTED -> glass.success
                        DkJarvisConnectionStatus.CONNECTING -> glass.accentCyan
                        DkJarvisConnectionStatus.OFFLINE -> glass.error
                        DkJarvisConnectionStatus.DISCONNECTED -> glass.textSecondary
                    }

                    Text(
                        text = strings.dkJarvisSectionSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = glass.glassSurfaceHighlight,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary,
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusColor,
                                    modifier = Modifier.testTag("settings_dk_jarvis_status"),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${serverState.modelName} • http://127.0.0.1:8095",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenDkJarvisServer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_dk_jarvis_server_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accentCyan,
                                contentColor = glass.textOnAccent,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.dkJarvisConfigureButton,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (serverState.hasSavedKey &&
                            serverState.status != DkJarvisConnectionStatus.CONNECTING
                        ) {
                            OutlinedButton(
                                onClick = onRetryDkJarvisServer,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_dk_jarvis_retry_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.accentCyan),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.retryButton,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

                // 2. Local AI Models Section
                SettingsSectionCard(
                    title = strings.settingsLocalModelsSection,
                    icon = Icons.Rounded.Memory,
                ) {
                    val activeModel = state.activeLocalModel
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = glass.glassSurfaceHighlight,
                        border = BorderStroke(
                            1.dp,
                            if (activeModel != null) glass.success.copy(alpha = 0.5f) else glass.glassBorder,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = strings.activeModelLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = activeModel?.name ?: strings.noActiveModelLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (activeModel != null) glass.success else glass.warningText,
                                modifier = Modifier.testTag("active_local_model_label"),
                            )
                            state.deviceResources?.let { res ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${strings.storageFreeLabel}: ${formatBytes(res.availableStorageBytes)} • " +
                                        "${strings.ramFreeLabel}: ${formatBytes(res.availableRamBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary,
                                )
                            }
                        }
                    }

                    if (state.engineLoadState is EngineLoadState.Loading || state.isImportingModel) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = glass.accentCyan,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.isImportingModel) "Verifying & importing GGUF..." else strings.loadingModelLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.accentCyan,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenDownloadModels,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_download_models_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accentCyan,
                                contentColor = glass.textOnAccent,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.downloadModelsButton,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = onImportModelClick,
                            enabled = !state.isImportingModel,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_model_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.accentCyan),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.importModelButton,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    if (state.localModels.isEmpty()) {
                        Text(
                            text = strings.noLocalModelsEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.localModels.forEach { model ->
                                LocalModelItemCard(
                                    model = model,
                                    strings = strings,
                                    onActivate = { onActivateLocalModel(model) },
                                    onDeactivate = onDeactivateLocalModels,
                                    onDelete = { onDeleteLocalModel(model) },
                                )
                            }
                        }
                    }
                }

                // 3. API Providers Section
                SettingsSectionCard(
                    title = strings.settingsApiProvidersSection,
                    icon = Icons.Rounded.Cloud,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ApiProviderCard(
                            provider = ApiProvider.GEMINI,
                            providerState = state.providerStates[ApiProvider.GEMINI]
                                ?: ProviderUiState(ApiProvider.GEMINI, state.settings.geminiModel),
                            availableModels = VerifiedModelCatalog.geminiModels,
                            allowCustomModelInput = false,
                            showBaseUrlField = false,
                            strings = strings,
                            onSaveKey = { key -> onSaveApiKey(ApiProvider.GEMINI, key) },
                            onDeleteKey = { onDeleteApiKey(ApiProvider.GEMINI) },
                            onSelectModel = { m -> onSelectProviderModel(ApiProvider.GEMINI, m) },
                            onBaseUrlChanged = {},
                            onConnectAndTest = { key -> onTestAndConnectProvider(ApiProvider.GEMINI, key) },
                            onDisconnect = { onDisconnectProvider(ApiProvider.GEMINI) },
                        )

                        ApiProviderCard(
                            provider = ApiProvider.GROQ,
                            providerState = state.providerStates[ApiProvider.GROQ]
                                ?: ProviderUiState(ApiProvider.GROQ, state.settings.groqModel),
                            availableModels = VerifiedModelCatalog.groqModels,
                            allowCustomModelInput = false,
                            showBaseUrlField = false,
                            strings = strings,
                            onSaveKey = { key -> onSaveApiKey(ApiProvider.GROQ, key) },
                            onDeleteKey = { onDeleteApiKey(ApiProvider.GROQ) },
                            onSelectModel = { m -> onSelectProviderModel(ApiProvider.GROQ, m) },
                            onBaseUrlChanged = {},
                            onConnectAndTest = { key -> onTestAndConnectProvider(ApiProvider.GROQ, key) },
                            onDisconnect = { onDisconnectProvider(ApiProvider.GROQ) },
                        )

                        ApiProviderCard(
                            provider = ApiProvider.CUSTOM,
                            providerState = state.providerStates[ApiProvider.CUSTOM]
                                ?: ProviderUiState(
                                    ApiProvider.CUSTOM,
                                    state.settings.customModel,
                                    state.settings.customBaseUrl,
                                ),
                            availableModels = VerifiedModelCatalog.customModelPresets,
                            allowCustomModelInput = true,
                            showBaseUrlField = true,
                            strings = strings,
                            onSaveKey = { key -> onSaveApiKey(ApiProvider.CUSTOM, key) },
                            onDeleteKey = { onDeleteApiKey(ApiProvider.CUSTOM) },
                            onSelectModel = { m -> onSelectProviderModel(ApiProvider.CUSTOM, m) },
                            onBaseUrlChanged = onCustomBaseUrlChanged,
                            onConnectAndTest = { key -> onTestAndConnectProvider(ApiProvider.CUSTOM, key) },
                            onDisconnect = { onDisconnectProvider(ApiProvider.CUSTOM) },
                        )
                    }
                }

                // 4. App Language Section
                SettingsSectionCard(
                    title = strings.settingsLanguageSection,
                    icon = Icons.Rounded.Language,
                ) {
                    Text(
                        text = strings.settingsAppLanguageLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = state.settings.appLanguage == lang
                            SelectionChipCard(
                                label = lang.displayName,
                                selected = selected,
                                onClick = { onAppLanguageSelected(lang) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("language_option_${lang.code}"),
                            )
                        }
                    }
                }

                // 5. Voice Input Language Section
                SettingsSectionCard(
                    title = strings.settingsVoiceSection,
                    icon = Icons.Rounded.Mic,
                ) {
                    Text(
                        text = strings.settingsVoiceInputLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        VoiceInputLanguage.entries.forEach { voiceLang ->
                            val selected = state.settings.voiceInputLanguage == voiceLang
                            val label = if (state.settings.appLanguage == AppLanguage.BANGLA) {
                                voiceLang.labelBn
                            } else {
                                voiceLang.labelEn
                            }
                            SelectionChipCard(
                                label = label,
                                selected = selected,
                                onClick = { onVoiceLanguageSelected(voiceLang) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voice_option_${voiceLang.name.lowercase()}"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.settingsVoiceInputHelper,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                    )
                }

                // 6. Text-to-Speech Section
                SettingsSectionCard(
                    title = strings.settingsTtsSection,
                    icon = Icons.Rounded.RecordVoiceOver,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.settingsAutoSpeakLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                color = glass.textPrimary,
                            )
                            Text(
                                text = strings.settingsAutoSpeakDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = state.settings.autoSpeakResponses,
                            onCheckedChange = onAutoSpeakChanged,
                            modifier = Modifier.testTag("auto_tts_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = glass.textOnAccent,
                                checkedTrackColor = glass.accentCyan,
                                uncheckedThumbColor = glass.textSecondary,
                                uncheckedTrackColor = glass.glassSurfaceHighlight,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(14.dp))

                    val formattedRate = ((state.settings.speechRate * 100f).roundToInt() / 100f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.settingsSpeechRateLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textPrimary,
                        )
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.2f", formattedRate)}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = glass.accentCyan,
                        )
                    }
                    Slider(
                        value = state.settings.speechRate,
                        onValueChange = onSpeechRateChanged,
                        valueRange = 0.7f..1.5f,
                        steps = 7,
                        modifier = Modifier.testTag("speech_rate_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = glass.accentCyan,
                            activeTrackColor = glass.accentCyan,
                            inactiveTrackColor = glass.glassSurfaceHighlight,
                        ),
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onTestVoiceClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_voice_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.glassSurfaceHighlight,
                            contentColor = glass.accentCyan,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = if (isTestingVoice) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isTestingVoice) {
                                strings.settingsStopVoiceButton
                            } else {
                                strings.settingsTestVoiceButton
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                // 7. Chat History Clear
                SettingsSectionCard(
                    title = strings.settingsConversationSection,
                    icon = Icons.Outlined.DeleteOutline,
                ) {
                    OutlinedButton(
                        onClick = {
                            onClearChatClick()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(strings.settingsChatClearedToast)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_clear_chat_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, glass.error.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.settingsClearChatButton,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
        }
    }
}

@Composable
private fun LocalModelItemCard(
    model: LocalModelEntity,
    strings: AppStrings,
    onActivate: () -> Unit,
    onDeactivate: () -> Unit,
    onDelete: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_model_card_${model.id}"),
        shape = RoundedCornerShape(12.dp),
        color = glass.glassSurface,
        border = BorderStroke(1.dp, if (model.isActive) glass.accentCyan else glass.glassBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                    )
                    Text(
                        text = "${formatBytes(model.fileSizeBytes)} • ${model.supportedLanguages}",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (model.isActive) glass.success.copy(alpha = 0.16f) else glass.glassSurfaceHighlight,
                ) {
                    Text(
                        text = if (model.isActive) {
                            strings.activeBadge
                        } else if (model.sourceType == "DOWNLOADED") {
                            strings.downloadedBadge
                        } else {
                            strings.importedBadge
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (model.isActive) glass.success else glass.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (model.isActive) {
                    OutlinedButton(
                        onClick = onDeactivate,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, glass.warningBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.warningText),
                    ) {
                        Text(text = strings.deactivateButton, style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onActivate,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.glassSurfaceHighlight,
                            contentColor = glass.accentCyan,
                        ),
                    ) {
                        Text(text = strings.activateButton, style = MaterialTheme.typography.labelLarge)
                    }
                }
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, glass.error.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.error),
                ) {
                    Text(text = strings.deleteButton, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ApiProviderCard(
    provider: ApiProvider,
    providerState: ProviderUiState,
    availableModels: List<String>,
    allowCustomModelInput: Boolean,
    showBaseUrlField: Boolean,
    strings: AppStrings,
    onSaveKey: (String) -> Unit,
    onDeleteKey: () -> Unit,
    onSelectModel: (String) -> Unit,
    onBaseUrlChanged: (String) -> Unit,
    onConnectAndTest: (String) -> Unit,
    onDisconnect: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    var apiKeyInput by rememberSaveable(provider.id) { mutableStateOf("") }
    var showKey by rememberSaveable(provider.id) { mutableStateOf(false) }
    var baseUrlInput by rememberSaveable(provider.id) { mutableStateOf(providerState.baseUrl) }
    var customModelInput by rememberSaveable(provider.id) { mutableStateOf(providerState.selectedModel) }

    val statusText = when (providerState.connectionStatus) {
        ConnectionStatus.CONNECTED -> strings.statusConnected
        ConnectionStatus.TESTING -> strings.statusTesting
        ConnectionStatus.ERROR -> strings.statusError
        ConnectionStatus.DISCONNECTED -> strings.statusDisconnected
    }
    val statusColor = when (providerState.connectionStatus) {
        ConnectionStatus.CONNECTED -> glass.success
        ConnectionStatus.TESTING -> glass.accentCyan
        ConnectionStatus.ERROR -> glass.error
        ConnectionStatus.DISCONNECTED -> glass.textSecondary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("api_provider_card_${provider.id}"),
        shape = RoundedCornerShape(14.dp),
        color = glass.glassSurface,
        border = BorderStroke(1.dp, glass.glassBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (!providerState.statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = providerState.statusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (providerState.connectionStatus == ConnectionStatus.ERROR) glass.error else glass.textSecondary,
                )
            }

            if (showBaseUrlField) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrlInput,
                    onValueChange = {
                        baseUrlInput = it
                        onBaseUrlChanged(it)
                    },
                    label = { Text(strings.baseUrlLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_base_url_field"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glass.accentCyan,
                        unfocusedBorderColor = glass.glassBorder,
                        focusedLabelColor = glass.accentCyan,
                        unfocusedLabelColor = glass.textSecondary,
                        focusedTextColor = glass.textPrimary,
                        unfocusedTextColor = glass.textPrimary,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = { Text(strings.apiKeyLabel) },
                placeholder = {
                    Text(
                        text = if (providerState.hasSavedKey) {
                            strings.apiKeySavedPlaceholder
                        } else {
                            strings.apiKeyPlaceholder
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                    )
                },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.testTag("toggle_key_visibility_${provider.id}"),
                    ) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) strings.hideKeyContentDesc else strings.showKeyContentDesc,
                            tint = glass.accentCyan,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input_${provider.id}"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = glass.accentCyan,
                    unfocusedBorderColor = glass.glassBorder,
                    focusedLabelColor = glass.accentCyan,
                    unfocusedLabelColor = glass.textSecondary,
                    focusedTextColor = glass.textPrimary,
                    unfocusedTextColor = glass.textPrimary,
                ),
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onSaveKey(apiKeyInput)
                        apiKeyInput = ""
                    },
                    enabled = apiKeyInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_key_button_${provider.id}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.accentCyan),
                ) {
                    Text(text = strings.saveKeyButton, style = MaterialTheme.typography.labelLarge)
                }
                if (providerState.hasSavedKey) {
                    TextButton(
                        onClick = onDeleteKey,
                        modifier = Modifier.testTag("delete_key_button_${provider.id}"),
                    ) {
                        Text(text = strings.deleteKeyButton, color = glass.error)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = strings.modelSelectionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                availableModels.forEach { model ->
                    val selected = providerState.selectedModel == model
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                customModelInput = model
                                onSelectModel(model)
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) glass.accentCyan.copy(alpha = 0.16f) else glass.glassSurfaceHighlight,
                        border = BorderStroke(1.dp, if (selected) glass.accentCyan else glass.glassBorder),
                    ) {
                        Text(
                            text = model,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) glass.accentCyan else glass.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            if (allowCustomModelInput) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = customModelInput,
                    onValueChange = {
                        customModelInput = it
                        onSelectModel(it)
                    },
                    label = { Text("Custom Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glass.accentCyan,
                        unfocusedBorderColor = glass.glassBorder,
                        focusedLabelColor = glass.accentCyan,
                        unfocusedLabelColor = glass.textSecondary,
                        focusedTextColor = glass.textPrimary,
                        unfocusedTextColor = glass.textPrimary,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onConnectAndTest(apiKeyInput) },
                    enabled = providerState.connectionStatus != ConnectionStatus.TESTING,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("connect_test_button_${provider.id}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.accentCyan,
                        contentColor = glass.textOnAccent,
                    ),
                ) {
                    if (providerState.connectionStatus == ConnectionStatus.TESTING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = glass.textOnAccent,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = strings.connectTestButton,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (providerState.connectionStatus == ConnectionStatus.CONNECTED ||
                    providerState.hasSavedKey
                ) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("disconnect_button_${provider.id}"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, glass.warningBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.warningText),
                    ) {
                        Text(text = strings.disconnectButton, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = glass.accentCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SelectionChipCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) glass.accentCyan.copy(alpha = 0.16f) else glass.glassSurfaceHighlight,
        border = BorderStroke(1.dp, if (selected) glass.accentCyan else glass.glassBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = glass.accentCyan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) glass.accentCyan else glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(java.util.Locale.US, "%.0f MB", mb)
    }
}
