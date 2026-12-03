package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VoiceAssistantLanguageMode
import com.example.localization.AppLanguage
import com.example.ui.JarvisUiState
import com.example.ui.VoiceAssistantPhase
import com.example.ui.components.JarvisGlassBackground
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.JarvisGlassFilterChip
import com.example.ui.components.JarvisGlassPill
import com.example.ui.theme.JarvisThemeTokens
import kotlin.math.roundToInt

@Composable
fun VoiceAssistantScreen(
    state: JarvisUiState,
    onStartOrStopConversation: () -> Unit,
    onToggleMute: () -> Unit,
    onStopSpeaking: () -> Unit,
    onLanguageModeSelected: (VoiceAssistantLanguageMode) -> Unit,
    onContinuousChanged: (Boolean) -> Unit,
    onSpeechRateChanged: (Float) -> Unit,
    onSelectTtsVoice: (String) -> Unit,
    onOpenMenuClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val glass = JarvisThemeTokens.glass
    val strings = state.strings
    val va = state.voiceAssistant

    val statusText = when {
        !va.isSttAvailable -> strings.voiceServiceStatusMissingStt
        va.phase == VoiceAssistantPhase.PERMISSION_DENIED -> strings.permissionDeniedMessage
        !va.isTtsReady -> strings.voiceServiceStatusMissingTts
        va.phase == VoiceAssistantPhase.LISTENING -> strings.listeningBanner
        va.phase == VoiceAssistantPhase.THINKING -> "${strings.generatingWithPrefix} ${state.activeTargetDescription}"
        va.phase == VoiceAssistantPhase.SPEAKING -> strings.voiceAiSpeakingLabel
        else -> strings.voiceServiceStatusReady
    }

    val statusColor = when {
        !va.isSttAvailable || va.phase == VoiceAssistantPhase.PERMISSION_DENIED -> glass.error
        !va.isTtsReady -> glass.warningText
        va.phase == VoiceAssistantPhase.LISTENING -> glass.micActive
        va.phase == VoiceAssistantPhase.THINKING || va.phase == VoiceAssistantPhase.SPEAKING -> glass.accentCyan
        else -> glass.success
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("voice_assistant_screen"),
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
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Navigation menu",
                                tint = glass.accentCyan,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.voiceAssistantTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${strings.voiceAssistantSubtitle} • ${state.activeTargetDescription}",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettingsClick,
                            modifier = Modifier.size(48.dp),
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
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Voice Orb Hero Card
                    JarvisGlassCard(highlighted = va.isConversationActive) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                JarvisGlassPill(
                                    label = statusText,
                                    color = statusColor,
                                    pulsing = va.phase == VoiceAssistantPhase.LISTENING ||
                                        va.phase == VoiceAssistantPhase.SPEAKING ||
                                        va.phase == VoiceAssistantPhase.THINKING,
                                )

                                va.detectedLanguage?.let { lang ->
                                    JarvisGlassPill(
                                        label = "${strings.voiceDetectedLangPrefix} ${lang.displayName}",
                                        color = glass.accentBlue,
                                    )
                                }
                            }

                            VoiceAssistantOrb(
                                phase = va.phase,
                                rmsLevel = va.rmsLevel,
                                onClick = onStartOrStopConversation,
                            )

                            Button(
                                onClick = onStartOrStopConversation,
                                enabled = va.isSttAvailable,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("voice_conversation_toggle_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (va.isConversationActive) glass.micActive else glass.accentCyan,
                                    contentColor = if (va.isConversationActive) Color.White else glass.textOnAccent,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (va.isConversationActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (va.isConversationActive) {
                                        strings.voiceStopConversation
                                    } else {
                                        strings.voiceStartConversation
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onToggleMute,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("voice_mute_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (va.isMuted) glass.warningText else glass.glassBorderBright,
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (va.isMuted) glass.warningText else glass.accentCyan,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = if (va.isMuted) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (va.isMuted) strings.voiceUnmuteLabel else strings.voiceMuteLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                OutlinedButton(
                                    onClick = onStopSpeaking,
                                    enabled = va.phase == VoiceAssistantPhase.SPEAKING,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("voice_stop_speaking_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, glass.glassBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = glass.textPrimary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.voiceStopSpeakingLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = !va.errorMessage.isNullOrBlank()) {
                        JarvisGlassCard(accentBorder = glass.error) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = glass.error,
                                )
                                Text(
                                    text = va.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.error,
                                )
                            }
                        }
                    }

                    // Live Transcript & Spoken Response Cards
                    JarvisGlassCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.voiceRecognizedLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary,
                                )
                            }
                            Text(
                                text = va.recognizedText.ifBlank { "Tap Start Voice Conversation and speak in Bangla or English..." },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (va.recognizedText.isBlank()) glass.textSecondary else glass.textPrimary,
                                modifier = Modifier.testTag("voice_recognized_text"),
                            )
                        }
                    }

                    JarvisGlassCard(highlighted = va.phase == VoiceAssistantPhase.SPEAKING) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = glass.accentBlue,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.voiceAiSpeakingLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = glass.textPrimary,
                                    )
                                }
                                if (va.phase == VoiceAssistantPhase.THINKING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = glass.accentCyan,
                                    )
                                }
                            }
                            Text(
                                text = va.aiResponseText.ifBlank { "AI reply text appears here while speaking." },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (va.aiResponseText.isBlank()) glass.textSecondary else glass.textPrimary,
                                modifier = Modifier.testTag("voice_ai_response_text"),
                            )
                        }
                    }

                    // Voice & Language Settings Card
                    JarvisGlassCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = strings.voiceLanguageModeLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VoiceAssistantLanguageMode.entries.forEach { mode ->
                                    val label = if (state.settings.appLanguage == AppLanguage.BANGLA) {
                                        mode.labelBn
                                    } else {
                                        mode.labelEn
                                    }
                                    JarvisGlassFilterChip(
                                        label = label,
                                        selected = state.settings.voiceAssistantLanguageMode == mode,
                                        onClick = { onLanguageModeSelected(mode) },
                                        modifier = Modifier.testTag("voice_lang_${mode.id}"),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.voiceContinuousLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = state.settings.voiceContinuousConversation,
                                    onCheckedChange = onContinuousChanged,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = glass.textOnAccent,
                                        checkedTrackColor = glass.accentCyan,
                                    ),
                                )
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = strings.settingsSpeechRateLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textPrimary,
                                    )
                                    val rateLabel = ((state.settings.speechRate * 10f).roundToInt() / 10f)
                                    Text(
                                        text = "${rateLabel}x",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = glass.accentCyan,
                                    )
                                }
                                Slider(
                                    value = state.settings.speechRate,
                                    onValueChange = onSpeechRateChanged,
                                    valueRange = 0.7f..1.5f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = glass.accentCyan,
                                        activeTrackColor = glass.accentCyan,
                                    ),
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.voiceSelectTtsVoiceLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                JarvisGlassFilterChip(
                                    label = strings.voiceDefaultSystemVoice,
                                    selected = state.settings.selectedTtsVoiceName.isBlank(),
                                    onClick = { onSelectTtsVoice("") },
                                )
                                va.availableVoices.forEach { voice ->
                                    JarvisGlassFilterChip(
                                        label = voice.displayLabel,
                                        selected = state.settings.selectedTtsVoiceName == voice.name,
                                        onClick = { onSelectTtsVoice(voice.name) },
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
private fun VoiceAssistantOrb(
    phase: VoiceAssistantPhase,
    rmsLevel: Float,
    onClick: () -> Unit,
) {
    val glass = JarvisThemeTokens.glass
    val infinite = rememberInfiniteTransition(label = "voice_orb")
    val ambientPulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_pulse",
    )
    val dynamicRmsScale by animateFloatAsState(
        targetValue = if (phase == VoiceAssistantPhase.LISTENING) 1f + (rmsLevel * 0.28f) else 1f,
        animationSpec = spring(),
        label = "rms_scale",
    )
    val ringScale = when (phase) {
        VoiceAssistantPhase.LISTENING -> dynamicRmsScale
        VoiceAssistantPhase.SPEAKING, VoiceAssistantPhase.THINKING -> ambientPulse
        else -> 1f
    }

    val coreColor = when (phase) {
        VoiceAssistantPhase.LISTENING -> glass.micActive
        VoiceAssistantPhase.SPEAKING -> glass.accentCyan
        VoiceAssistantPhase.THINKING -> glass.accentBlue
        VoiceAssistantPhase.UNAVAILABLE, VoiceAssistantPhase.PERMISSION_DENIED -> glass.error
        VoiceAssistantPhase.IDLE -> glass.accentCyan
    }

    Box(
        modifier = Modifier.size(144.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .scale(ringScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(coreColor.copy(alpha = 0.34f), Color.Transparent),
                    ),
                ),
        )
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = coreColor.copy(alpha = 0.18f),
            border = BorderStroke(2.dp, coreColor.copy(alpha = 0.78f)),
            modifier = Modifier.size(92.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when (phase) {
                        VoiceAssistantPhase.UNAVAILABLE, VoiceAssistantPhase.PERMISSION_DENIED -> Icons.Rounded.MicOff
                        VoiceAssistantPhase.SPEAKING -> Icons.Rounded.GraphicEq
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = "Voice Assistant Orb",
                    tint = coreColor,
                    modifier = Modifier.size(38.dp),
                )
            }
        }
    }
}
