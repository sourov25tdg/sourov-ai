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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DkJarvisConnectionStatus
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

@Composable
fun DkJarvisServerScreen(
    state: JarvisUiState,
    onBackClick: () -> Unit,
    onConnectClick: (String) -> Unit,
    onRetryClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenChatWithServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = state.strings
    val serverState = state.dkJarvisServerState

    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var showKey by rememberSaveable { mutableStateOf(false) }

    val statusText = when (serverState.status) {
        DkJarvisConnectionStatus.CONNECTED -> strings.dkJarvisConnectedStatus
        DkJarvisConnectionStatus.CONNECTING -> strings.dkJarvisConnectingStatus
        DkJarvisConnectionStatus.OFFLINE -> strings.dkJarvisOfflineStatus
        DkJarvisConnectionStatus.DISCONNECTED -> strings.dkJarvisDisconnectedStatus
    }

    val glass = com.example.ui.theme.JarvisThemeTokens.glass
    val statusColor = when (serverState.status) {
        DkJarvisConnectionStatus.CONNECTED -> glass.success
        DkJarvisConnectionStatus.CONNECTING -> glass.accentCyan
        DkJarvisConnectionStatus.OFFLINE -> glass.error
        DkJarvisConnectionStatus.DISCONNECTED -> glass.textSecondary
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("dk_jarvis_server_screen"),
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
                                .testTag("dk_jarvis_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.backContentDesc,
                                tint = glass.accentCyan,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.dkJarvisServerScreenSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                // Connection Status Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = glass.glassSurfaceElevated,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = glass.accentCyan,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = glass.textPrimary,
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = statusColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (serverState.status == DkJarvisConnectionStatus.CONNECTING) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = glass.accentCyan,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(statusColor),
                                        )
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor,
                                        modifier = Modifier.testTag("dk_jarvis_status_text"),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Model: ${serverState.modelName} • Endpoint: http://127.0.0.1:8095",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.textSecondary,
                        )

                        if (serverState.hasSavedKey) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = glass.success,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Encrypted Bearer API key saved in Android Keystore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.success,
                                )
                            }
                        }

                        if (!serverState.detailMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = serverState.detailMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (serverState.status == DkJarvisConnectionStatus.OFFLINE) {
                                    glass.error
                                } else {
                                    glass.textSecondary
                                },
                                modifier = Modifier.testTag("dk_jarvis_detail_message"),
                            )
                        }
                    }
                }

                // API Key & Connection Actions Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = glass.glassSurfaceElevated,
                    border = BorderStroke(1.dp, glass.glassBorder),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = glass.accentCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.apiKeyLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = glass.textPrimary,
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.dkJarvisKeyHelper,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(strings.apiKeyLabel) },
                            placeholder = {
                                Text(
                                    text = if (serverState.hasSavedKey) {
                                        strings.dkJarvisKeySavedPlaceholder
                                    } else {
                                        strings.dkJarvisKeyPlaceholder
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
                                    modifier = Modifier.testTag("dk_jarvis_toggle_key_visibility"),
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
                                .testTag("dk_jarvis_api_key_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = glass.accentCyan,
                                unfocusedBorderColor = glass.glassBorder,
                                focusedLabelColor = glass.accentCyan,
                                unfocusedLabelColor = glass.textSecondary,
                                focusedTextColor = glass.textPrimary,
                                unfocusedTextColor = glass.textPrimary,
                            ),
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        val canAttemptConnect = serverState.status != DkJarvisConnectionStatus.CONNECTING &&
                            (apiKeyInput.isNotBlank() || serverState.hasSavedKey)

                        Button(
                            onClick = {
                                val entered = apiKeyInput.trim()
                                onConnectClick(entered)
                                if (entered.isNotEmpty()) {
                                    apiKeyInput = ""
                                }
                            },
                            enabled = canAttemptConnect,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dk_jarvis_connect_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.accentCyan,
                                contentColor = glass.textOnAccent,
                            ),
                        ) {
                            if (serverState.status == DkJarvisConnectionStatus.CONNECTING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = glass.textOnAccent,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = strings.dkJarvisConnectButton,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onRetryClick,
                                enabled = serverState.status != DkJarvisConnectionStatus.CONNECTING &&
                                    serverState.hasSavedKey,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dk_jarvis_retry_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, glass.accentCyan.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.accentCyan),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.dkJarvisRetryButton,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (serverState.hasSavedKey || serverState.status == DkJarvisConnectionStatus.CONNECTED) {
                                OutlinedButton(
                                    onClick = {
                                        apiKeyInput = ""
                                        onDisconnectClick()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dk_jarvis_disconnect_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, glass.warningBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glass.warningText),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LinkOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.disconnectButton,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (serverState.status == DkJarvisConnectionStatus.CONNECTED) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onOpenChatWithServer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dk_jarvis_open_chat_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glass.glassSurfaceHighlight,
                                    contentColor = glass.accentCyan,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.dkJarvisOpenChatButton,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

                // Independent Termux background info note
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = glass.glassSurface,
                    border = BorderStroke(1.dp, glass.glassBorder),
                ) {
                    Text(
                        text = strings.dkJarvisBackgroundNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        }
    }
}
