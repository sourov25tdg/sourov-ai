package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AiMode
import com.example.data.ChatMessage
import com.example.data.DkJarvisConnectionStatus
import com.example.data.MessageSender
import com.example.localization.AppLanguage
import com.example.localization.AppStrings
import com.example.ui.JarvisUiState
import com.example.ui.components.JarvisGlassBackground
import com.example.ui.components.JarvisGlassCard
import com.example.ui.theme.JarvisThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    state: JarvisUiState,
    onInputChanged: (String) -> Unit,
    onSendClick: () -> Unit,
    onQuickPromptClick: (String) -> Unit,
    onSelectAiMode: (AiMode) -> Unit,
    onMicClick: () -> Unit,
    onSpeakMessageClick: (ChatMessage) -> Unit,
    onClearChatClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenDkJarvisServer: () -> Unit = {},
    onRetryDkJarvisServer: () -> Unit = {},
    onDismissStatusBanner: () -> Unit,
    onOpenMenuClick: (() -> Unit)? = null,
    bottomNavPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val strings = state.strings
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.isGenerating, state.streamingReplyText) {
        val totalItems = state.messages.size + (if (state.isGenerating) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .padding(bottomNavPadding),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ChatTopBar(
                strings = strings,
                activeTarget = state.activeTargetDescription,
                isReady = state.isCurrentModeReady,
                languageBadge = state.settings.appLanguage.shortBadge,
                hasMessages = state.messages.isNotEmpty(),
                onClearChatClick = onClearChatClick,
                onOpenSettingsClick = onOpenSettingsClick,
                onOpenMenuClick = onOpenMenuClick,
            )
        },
        bottomBar = {
            ChatComposerBar(
                inputText = state.inputText,
                isGenerating = state.isGenerating,
                isListening = state.isListening,
                strings = strings,
                voiceLocaleTag = state.settings.voiceInputLanguage.localeTag,
                onInputChanged = onInputChanged,
                onSendClick = onSendClick,
                onMicClick = onMicClick,
                applyNavBarInsets = onOpenMenuClick == null,
            )
        },
    ) { innerPadding ->
        JarvisGlassBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                ) {
                    AiModeQuickStrip(
                        selectedMode = state.settings.aiMode,
                        appLanguage = state.settings.appLanguage,
                        onSelectMode = onSelectAiMode,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )

                    AnimatedVisibility(visible = !state.isCurrentModeReady) {
                        val isDkJarvisMode = state.settings.aiMode == AiMode.DK_JARVIS_AI
                        val dkServer = state.dkJarvisServerState
                        val bannerTitle = when {
                            isDkJarvisMode && dkServer.status == DkJarvisConnectionStatus.CONNECTING ->
                                strings.dkJarvisConnectingStatus
                            isDkJarvisMode && dkServer.status == DkJarvisConnectionStatus.OFFLINE ->
                                strings.dkJarvisOfflineStatus
                            else -> "${strings.setupRequiredTitle}: ${state.activeTargetDescription}"
                        }
                        ModeSetupRequiredBanner(
                            title = bannerTitle,
                            actionLabel = strings.openSettingsAction,
                            onOpenSettings = if (isDkJarvisMode) onOpenDkJarvisServer else onOpenSettingsClick,
                            secondaryActionLabel = if (
                                isDkJarvisMode &&
                                dkServer.hasSavedKey &&
                                dkServer.status != DkJarvisConnectionStatus.CONNECTING
                            ) {
                                strings.retryButton
                            } else {
                                null
                            },
                            onSecondaryAction = onRetryDkJarvisServer,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("mode_setup_banner"),
                        )
                    }

                    AnimatedVisibility(visible = !state.statusBannerMessage.isNullOrBlank()) {
                        StatusBanner(
                            message = state.statusBannerMessage.orEmpty(),
                            isError = state.statusBannerIsError,
                            onDismiss = onDismissStatusBanner,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }

                    if (state.messages.isEmpty() && !state.isGenerating) {
                        EmptyWelcomeView(
                            strings = strings,
                            onQuickPromptClick = onQuickPromptClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("chat_message_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.messages, key = { it.id }) { message ->
                                ChatMessageBubble(
                                    message = message,
                                    strings = strings,
                                    isSpeaking = state.speakingMessageId == message.id,
                                    onToggleSpeak = { onSpeakMessageClick(message) },
                                )
                            }
                            if (state.isGenerating) {
                                item(key = "streaming_or_thinking") {
                                    StreamingOrThinkingBubble(
                                        modelLabel = state.streamingModelLabel ?: state.activeTargetDescription,
                                        streamingText = state.streamingReplyText,
                                        generatingPrefix = strings.generatingWithPrefix,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    strings: AppStrings,
    activeTarget: String,
    isReady: Boolean,
    languageBadge: String,
    hasMessages: Boolean,
    onClearChatClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenMenuClick: (() -> Unit)?,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        color = glass.glassSurface,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onOpenMenuClick != null) {
                    IconButton(
                        onClick = onOpenMenuClick,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Menu",
                            tint = glass.accentCyan,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Image(
                    painter = painterResource(id = R.drawable.jarvis_core_icon_1796214220716),
                    contentDescription = strings.appTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.dp, glass.accentCyan.copy(alpha = 0.55f), CircleShape),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.appTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = glass.glassSurfaceHighlight,
                            border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = languageBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.accentCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isReady) glass.success else glass.warningText),
                        )
                        Text(
                            text = activeTarget,
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("active_model_header"),
                        )
                    }
                }
                if (hasMessages) {
                    IconButton(
                        onClick = onClearChatClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("clear_chat_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = strings.clearChatContentDesc,
                            tint = glass.textSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettingsClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.settingsContentDesc,
                        tint = glass.accentCyan,
                    )
                }
            }
            HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)
        }
    }
}

@Composable
private fun AiModeQuickStrip(
    selectedMode: AiMode,
    appLanguage: AppLanguage,
    onSelectMode: (AiMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AiMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val label = if (appLanguage == AppLanguage.BANGLA) mode.labelBn else mode.labelEn
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelectMode(mode) }
                    .testTag("chat_mode_chip_${mode.id}"),
                shape = RoundedCornerShape(20.dp),
                color = if (selected) glass.accentCyan.copy(alpha = 0.18f) else glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, if (selected) glass.accentCyan else glass.glassBorder),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) glass.accentCyan else glass.textSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun ModeSetupRequiredBanner(
    title: String,
    actionLabel: String,
    onOpenSettings: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = glass.warningSurface,
        border = BorderStroke(1.dp, glass.warningBorder),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = glass.warningText,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = glass.warningText,
                modifier = Modifier.weight(1f),
            )
            if (!secondaryActionLabel.isNullOrBlank()) {
                TextButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier.testTag("banner_retry_button"),
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.warningText,
                    )
                }
            }
            TextButton(onClick = onOpenSettings) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = glass.accentCyan,
                )
            }
        }
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val bgColor = if (isError) glass.error.copy(alpha = 0.14f) else glass.accentCyan.copy(alpha = 0.14f)
    val borderColor = if (isError) glass.error.copy(alpha = 0.5f) else glass.accentCyan.copy(alpha = 0.45f)
    val textColor = if (isError) glass.error else glass.accentCyan

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = textColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyWelcomeView(
    strings: AppStrings,
    onQuickPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(id = R.drawable.jarvis_core_icon_1796214220716),
            contentDescription = strings.appTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .border(2.dp, glass.accentCyan.copy(alpha = 0.55f), CircleShape),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = strings.welcomeTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = glass.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.welcomeBody,
            style = MaterialTheme.typography.bodyMedium,
            color = glass.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 440.dp),
        )
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = strings.quickPromptsHeader,
            style = MaterialTheme.typography.labelLarge,
            color = glass.accentCyan,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            strings.quickPrompts.forEachIndexed { index, prompt ->
                JarvisGlassCard(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .testTag("quick_prompt_chip_$index"),
                    shape = RoundedCornerShape(16.dp),
                    onClick = { onQuickPromptClick(prompt) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = glass.accentCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    strings: AppStrings,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    val isUser = message.sender == MessageSender.USER
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bubbleColor = when {
        isUser -> glass.userBubble
        message.isError -> glass.error.copy(alpha = 0.14f)
        else -> glass.aiBubble
    }
    val borderColor = when {
        isUser -> glass.userBubbleBorder
        message.isError -> glass.error.copy(alpha = 0.55f)
        else -> glass.glassBorder
    }
    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val timeText = timeFormat.format(Date(message.timestampMillis))

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .testTag(if (isUser) "user_message_bubble" else "assistant_message_bubble"),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp,
            ),
            color = bubbleColor,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!isUser && message.isError) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = glass.error,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = if (isUser) strings.userLabel else strings.jarvisLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (message.isError) glass.error else glass.accentCyan,
                    )
                    if (!isUser && message.modelLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = glass.glassSurfaceHighlight,
                            border = BorderStroke(1.dp, glass.glassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = glass.textSecondary,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = message.modelLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f, fill = false))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.isError) glass.error else glass.textPrimary,
                )

                if (!isUser && !message.isError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleSpeak() }
                            .testTag("tts_toggle_button"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSpeaking) glass.accentCyan.copy(alpha = 0.16f) else glass.glassSurfaceHighlight,
                        border = BorderStroke(
                            1.dp,
                            if (isSpeaking) glass.accentCyan else glass.glassBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isSpeaking) {
                                    strings.stopSpeakingContentDesc
                                } else {
                                    strings.speakContentDesc
                                },
                                tint = glass.accentCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSpeaking) {
                                    strings.stopSpeakingContentDesc
                                } else {
                                    strings.speakContentDesc
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.accentCyan,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingOrThinkingBubble(
    modelLabel: String,
    streamingText: String?,
    generatingPrefix: String,
) {
    val glass = JarvisThemeTokens.glass
    Surface(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .testTag("generating_indicator"),
        shape = RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = 6.dp,
            bottomEnd = 20.dp,
        ),
        color = glass.aiBubble,
        border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = glass.accentCyan,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$generatingPrefix $modelLabel...",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.accentCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!streamingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = streamingText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = glass.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    isGenerating: Boolean,
    isListening: Boolean,
    strings: AppStrings,
    voiceLocaleTag: String,
    onInputChanged: (String) -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit,
    applyNavBarInsets: Boolean,
) {
    val glass = JarvisThemeTokens.glass
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mic_scale",
    )

    Surface(
        color = glass.glassSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { mod -> if (applyNavBarInsets) mod.navigationBarsPadding() else mod }
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = glass.glassBorder, thickness = 1.dp)

            AnimatedVisibility(visible = isListening) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glass.micActive.copy(alpha = 0.14f))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = glass.micActive,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${strings.listeningBanner} ($voiceLocaleTag)",
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.micActive,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    placeholder = {
                        Text(
                            text = strings.inputPlaceholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = glass.textPrimary),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !isGenerating) {
                                onSendClick()
                            }
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = glass.glassSurfaceElevated,
                        unfocusedContainerColor = glass.glassSurfaceElevated,
                        focusedBorderColor = glass.accentCyan,
                        unfocusedBorderColor = glass.glassBorder,
                        cursorColor = glass.accentCyan,
                    ),
                )

                Surface(
                    modifier = Modifier
                        .size(50.dp)
                        .scale(if (isListening) pulseScale else 1f)
                        .testTag("mic_button"),
                    shape = CircleShape,
                    color = if (isListening) glass.micActive else glass.glassSurfaceHighlight,
                    border = BorderStroke(
                        1.dp,
                        if (isListening) glass.micActive else glass.glassBorder,
                    ),
                    onClick = onMicClick,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isListening) {
                                strings.micStopContentDesc
                            } else {
                                strings.micStartContentDesc
                            },
                            tint = if (isListening) Color.White else glass.accentCyan,
                        )
                    }
                }

                val canSend = inputText.isNotBlank() && !isGenerating
                Surface(
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("send_button"),
                    shape = CircleShape,
                    color = if (canSend) glass.accentCyan else glass.glassSurfaceHighlight,
                    enabled = canSend,
                    onClick = onSendClick,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = strings.sendContentDesc,
                            tint = if (canSend) glass.textOnAccent else glass.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
