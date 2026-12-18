package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.remote.ChatMessageItem
import com.example.domain.model.AiMode
import com.example.presentation.HomeChatUiState
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.ModeSelectorStrip
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderPurple
import com.example.ui.theme.GlassFill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.VoidBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    uiState: HomeChatUiState,
    onSelectMode: (AiMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onNewSession: () -> Unit,
    onOpenSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onStartDictation: ((String) -> Unit) -> Unit,
    onStopListening: () -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onDismissError: () -> Unit,
    onRetryLastMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputText by rememberSaveable { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartDictation { transcript ->
                inputText = if (inputText.isBlank()) transcript else "$inputText $transcript"
            }
        }
    }

    fun triggerMicDictation() {
        if (uiState.voiceState.isListening) {
            onStopListening()
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            onStartDictation { transcript ->
                inputText = if (inputText.isBlank()) transcript else "$inputText $transcript"
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val activeMode = uiState.preferences.selectedMode
    val activeSessionTitle = uiState.sessions
        .firstOrNull { it.id == uiState.activeSessionId }
        ?.title
        ?: stringResource(R.string.chat_new_session)

    LaunchedEffect(uiState.messages.size, uiState.streamingText.length) {
        val total = uiState.messages.size + if (uiState.isGenerating) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.testTag("chat_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.chat_history_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = activeSessionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeMode.displayName} • ${uiState.preferences.voiceLanguage.displayLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = activeMode.primaryAccent
                    )
                }

                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("chat_new_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.chat_new_session),
                        tint = activeMode.primaryAccent
                    )
                }
            }

            ModeSelectorStrip(
                selectedMode = activeMode,
                onModeSelected = onSelectMode
            )

            Spacer(modifier = Modifier.height(8.dp))

            ErrorBannerCard(
                message = uiState.errorMessage ?: uiState.voiceState.errorMessage,
                onDismiss = onDismissError,
                onRetry = if (uiState.canRetryLastMessage) onRetryLastMessage else null,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Message Thread
            if (uiState.messages.isEmpty() && !uiState.isGenerating) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        borderColors = listOf(
                            activeMode.primaryAccent.copy(alpha = 0.5f),
                            activeMode.secondaryAccent.copy(alpha = 0.5f)
                        ),
                        contentPadding = 22.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(activeMode.primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = activeMode.primaryAccent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.chat_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.chat_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                listOf(
                                    "नमस्ते AIRA, मेरी मदद करो",
                                    "Plan my day"
                                ).forEach { sample ->
                                    Surface(
                                        onClick = { onSendMessage(sample) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = activeMode.primaryAccent.copy(alpha = 0.12f),
                                        border = BorderStroke(
                                            1.dp,
                                            activeMode.primaryAccent.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = sample,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = activeMode.primaryAccent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.messages, key = { it.id }) { message ->
                        ChatMessageBubble(
                            message = message,
                            isSpeaking = uiState.voiceState.isSpeaking,
                            onCopy = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("AIRA Reply", message.content))
                            },
                            onSpeak = {
                                if (uiState.voiceState.isSpeaking) onStopSpeaking()
                                else onSpeakText(message.content)
                            }
                        )
                    }

                    if (uiState.isGenerating) {
                        item(key = "streaming_bubble") {
                            StreamingAssistantBubble(
                                mode = activeMode,
                                text = uiState.streamingText
                            )
                        }
                    }
                }
            }

            // Live dictation preview bar
            if (uiState.voiceState.isListening) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = activeMode.primaryAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, activeMode.primaryAccent.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = activeMode.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = uiState.voiceState.partialTranscript.ifBlank {
                                stringResource(R.string.orb_listening_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Composer Bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(24.dp),
                color = GlassFill,
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(GlassBorderCyan, GlassBorderPurple))
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = ::triggerMicDictation,
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.voiceState.isListening) {
                                Icons.Rounded.Stop
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = stringResource(R.string.voice_mic_cd),
                            tint = if (uiState.voiceState.isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                activeMode.primaryAccent
                            }
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_input_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() && !uiState.isGenerating) {
                                    val prompt = inputText
                                    inputText = ""
                                    onSendMessage(prompt)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            cursorColor = activeMode.primaryAccent
                        )
                    )

                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank() && !uiState.isGenerating) {
                                val prompt = inputText
                                inputText = ""
                                onSendMessage(prompt)
                            }
                        },
                        enabled = inputText.isNotBlank() && !uiState.isGenerating,
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send_cd),
                            tint = if (inputText.isNotBlank() && !uiState.isGenerating) {
                                activeMode.primaryAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = sheetState,
            containerColor = ObsidianContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_history_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (uiState.sessions.isEmpty()) {
                    Text(
                        text = "No saved conversations yet. Send a message or tap the orb to start.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        modifier = Modifier.heightIn(max = 420.dp)
                    ) {
                        items(uiState.sessions, key = { it.id }) { session ->
                            val sessionMode = AiMode.fromName(session.modeName)
                            val isActive = session.id == uiState.activeSessionId
                            GlassCard(
                                onClick = {
                                    onOpenSession(session.id)
                                    showHistorySheet = false
                                },
                                borderColors = if (isActive) {
                                    listOf(sessionMode.primaryAccent, sessionMode.secondaryAccent)
                                } else {
                                    listOf(GlassBorderLight, GlassBorderLight)
                                },
                                contentPadding = 12.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${sessionMode.displayName} • ${formatTime(session.updatedAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteSession(session.id) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.chat_delete_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageItem,
    isSpeaking: Boolean,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "user"
    val mode = AiMode.fromName(message.modeName)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                shape = RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp),
                color = mode.secondaryAccent.copy(alpha = 0.24f),
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            mode.secondaryAccent.copy(alpha = 0.8f),
                            mode.primaryAccent.copy(alpha = 0.55f)
                        )
                    )
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (!message.attachmentLabel.isNullOrBlank()) {
                        GlassBadge(
                            text = message.attachmentLabel,
                            accentColor = mode.primaryAccent,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        } else {
            GlassCard(
                modifier = Modifier.widthIn(max = 330.dp),
                shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp),
                borderColors = listOf(
                    mode.primaryAccent.copy(alpha = 0.5f),
                    GlassBorderLight
                ),
                contentPadding = 14.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GlassBadge(
                            text = "AIRA • ${mode.displayName}",
                            accentColor = mode.primaryAccent
                        )
                        Text(
                            text = formatTime(message.timestampMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = message.content,
                        style = if (mode == AiMode.DEVELOPER) {
                            MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onSpeak) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.chat_speak_cd),
                                tint = mode.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    mode: AiMode,
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        GlassCard(
            modifier = Modifier.widthIn(max = 330.dp),
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp),
            borderColors = listOf(mode.primaryAccent, mode.secondaryAccent),
            contentPadding = 14.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassBadge(
                    text = "AIRA • STREAMING",
                    accentColor = mode.primaryAccent
                )
                Text(
                    text = text.ifBlank { "Thinking…" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (text.isBlank()) mode.primaryAccent else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (text.isBlank()) FontWeight.Medium else FontWeight.Normal
                )
            }
        }
    }
}

private fun formatTime(timestamp: Long): String {
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(Date(timestamp))
}
