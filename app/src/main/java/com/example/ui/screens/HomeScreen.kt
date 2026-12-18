package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.AiMode
import com.example.domain.model.OrbState
import com.example.domain.model.VoiceLanguage
import com.example.presentation.HomeChatUiState
import com.example.ui.components.AiraOrb
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.ModeSelectorStrip
import com.example.ui.components.VoiceLanguageSelector
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderPurple
import com.example.ui.theme.VoidBlack

private data class QuickPromptStarter(
    val title: String,
    val prompt: String,
    val tag: String
)

private val DEFAULT_STARTERS = listOf(
    QuickPromptStarter("Hindi Weather & Plan", "मुझे आज की दिनचर्या बेहतर बनाने के लिए 3 स्मार्ट टिप्स बताओ।", "हिन्दी"),
    QuickPromptStarter("Explain Quantum AI", "Explain how quantum computing could accelerate AI in 3 simple steps.", "GENIUS"),
    QuickPromptStarter("Kotlin Coroutine Check", "Show a clean Kotlin Flow debounce + retry pattern for Android search.", "DEV"),
    QuickPromptStarter("Morning Briefing", "Give me a crisp Jarvis-style morning focus checklist.", "HUD")
)

@Composable
fun HomeScreen(
    uiState: HomeChatUiState,
    userDisplayName: String,
    userEmail: String?,
    onSignOutClick: () -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onOrbClick: () -> Unit,
    onDismissError: () -> Unit,
    onQuickPromptToChat: (String) -> Unit,
    onOpenSessionInChat: (String) -> Unit,
    onNavigateToVision: () -> Unit,
    onNavigateToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showMicPermissionNotice by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        showMicPermissionNotice = !granted
        if (granted) {
            onOrbClick()
        }
    }

    fun handleOrbInteraction() {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission || uiState.orbState != OrbState.IDLE) {
            showMicPermissionNotice = false
            onOrbClick()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val activeMode = uiState.preferences.selectedMode
    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val isWide = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(activeMode.primaryAccent)
                            )
                            Text(
                                text = stringResource(R.string.brand_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            GlassBadge(
                                text = activeMode.badgeCode,
                                accentColor = activeMode.primaryAccent
                            )
                        }
                        Text(
                            text = "${activeMode.displayName} • ${activeMode.tagline}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { onToggleAutoSpeak(!uiState.preferences.autoSpeakEnabled) },
                            modifier = Modifier.testTag("home_autospeak_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.preferences.autoSpeakEnabled) {
                                    Icons.Rounded.VolumeUp
                                } else {
                                    Icons.Rounded.VolumeOff
                                },
                                contentDescription = stringResource(R.string.voice_auto_speak),
                                tint = if (uiState.preferences.autoSpeakEnabled) {
                                    activeMode.primaryAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(
                            onClick = onNavigateToVision,
                            modifier = Modifier.testTag("home_quick_vision_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.nav_vision),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("home_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.auth_sign_out_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Modes strip
                ModeSelectorStrip(
                    selectedMode = activeMode,
                    onModeSelected = onSelectMode
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Errors
                val combinedError = uiState.errorMessage ?: uiState.voiceState.errorMessage
                ErrorBannerCard(
                    message = combinedError,
                    onDismiss = onDismissError,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )

                AnimatedVisibility(visible = showMicPermissionNotice) {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        borderColors = listOf(activeMode.primaryAccent, GlassBorderPurple),
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.voice_permission_needed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = activeMode.primaryAccent,
                                    contentColor = VoidBlack
                                )
                            ) {
                                Text(stringResource(R.string.action_grant_permission))
                            }
                        }
                    }
                }

                // Centerpiece Orb + Live Voice Card
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        OrbHeroColumn(
                            uiState = uiState,
                            activeMode = activeMode,
                            onOrbClick = ::handleOrbInteraction,
                            onSelectLanguage = onSelectLanguage,
                            modifier = Modifier.weight(1f)
                        )
                        LiveVoiceTranscriptCard(
                            uiState = uiState,
                            activeMode = activeMode,
                            onOpenChat = onNavigateToChat,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    OrbHeroColumn(
                        uiState = uiState,
                        activeMode = activeMode,
                        onOrbClick = ::handleOrbInteraction,
                        onSelectLanguage = onSelectLanguage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LiveVoiceTranscriptCard(
                        uiState = uiState,
                        activeMode = activeMode,
                        onOpenChat = onNavigateToChat,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Quick Neural Starters
                Text(
                    text = "QUICK NEURAL PROMPTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(DEFAULT_STARTERS) { starter ->
                        GlassCard(
                            onClick = { onQuickPromptToChat(starter.prompt) },
                            modifier = Modifier
                                .width(220.dp)
                                .testTag("quick_prompt_card"),
                            borderColors = listOf(GlassBorderCyan, GlassBorderLight),
                            contentPadding = 14.dp
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassBadge(
                                        text = starter.tag,
                                        accentColor = activeMode.primaryAccent
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = starter.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = starter.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Recent Local Sessions
                if (uiState.recentSessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECENT MEMORY",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            onClick = onNavigateToChat,
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "Open Chat",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = activeMode.primaryAccent
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        uiState.recentSessions.take(3).forEach { session ->
                            val sessionMode = AiMode.fromName(session.modeName)
                            GlassCard(
                                onClick = { onOpenSessionInChat(session.id) },
                                modifier = Modifier.fillMaxWidth(),
                                borderColors = listOf(
                                    sessionMode.primaryAccent.copy(alpha = 0.45f),
                                    GlassBorderLight
                                ),
                                contentPadding = 14.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = sessionMode.primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${sessionMode.displayName} Mode",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        val accountLabel = listOfNotNull(
            userDisplayName.takeIf { it.isNotBlank() },
            userEmail?.takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = com.example.ui.theme.ObsidianContainer,
            title = {
                Text(
                    text = stringResource(R.string.auth_sign_out_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (accountLabel.isNotBlank()) {
                        Text(
                            text = accountLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = activeMode.primaryAccent
                        )
                    }
                    Text(
                        text = stringResource(R.string.auth_sign_out_confirm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOutClick()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeMode.primaryAccent,
                        contentColor = VoidBlack
                    )
                ) {
                    Text(stringResource(R.string.auth_sign_out))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.skills_cancel))
                }
            }
        )
    }
}

@Composable
private fun OrbHeroColumn(
    uiState: HomeChatUiState,
    activeMode: AiMode,
    onOrbClick: () -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AiraOrb(
            orbState = uiState.orbState,
            mode = activeMode,
            rmsLevel = uiState.voiceState.rmsLevel,
            onClick = onOrbClick,
            orbSize = 224.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        val statusText = when (uiState.orbState) {
            OrbState.IDLE -> stringResource(R.string.orb_idle_hint)
            OrbState.LISTENING -> stringResource(R.string.orb_listening_hint)
            OrbState.THINKING -> stringResource(R.string.orb_thinking_hint)
            OrbState.SPEAKING -> stringResource(R.string.orb_speaking_hint)
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (uiState.orbState == OrbState.IDLE) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                activeMode.primaryAccent
            },
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        VoiceLanguageSelector(
            selectedLanguage = uiState.preferences.voiceLanguage,
            onLanguageSelected = onSelectLanguage
        )
    }
}

@Composable
private fun LiveVoiceTranscriptCard(
    uiState: HomeChatUiState,
    activeMode: AiMode,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTranscript = when {
        uiState.voiceState.isListening && uiState.voiceState.partialTranscript.isNotBlank() ->
            uiState.voiceState.partialTranscript
        uiState.lastVoicePrompt.isNotBlank() -> uiState.lastVoicePrompt
        else -> null
    }
    val activeReply = when {
        uiState.isGenerating && uiState.streamingText.isNotBlank() -> uiState.streamingText
        uiState.lastVoiceReply.isNotBlank() -> uiState.lastVoiceReply
        else -> null
    }

    GlassCard(
        modifier = modifier,
        borderColors = listOf(
            activeMode.primaryAccent.copy(alpha = 0.55f),
            activeMode.secondaryAccent.copy(alpha = 0.45f)
        ),
        contentPadding = 16.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = activeMode.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "BILINGUAL VOICE HUD",
                        style = MaterialTheme.typography.labelMedium,
                        color = activeMode.primaryAccent
                    )
                }
                Surface(
                    onClick = onOpenChat,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, GlassBorderLight),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Full Chat",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (activeTranscript == null && activeReply == null) {
                Text(
                    text = "Speak in English, Hindi, or Hinglish—AIRA listens live, thinks with Gemini, and replies aloud in your language.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (activeTranscript != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        activeMode.secondaryAccent.copy(alpha = 0.16f),
                                        activeMode.primaryAccent.copy(alpha = 0.10f)
                                    )
                                )
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "You: $activeTranscript",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (activeReply != null) {
                    Text(
                        text = activeReply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (uiState.isGenerating) {
                    Text(
                        text = "Connecting to neural core…",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeMode.primaryAccent
                    )
                }
            }
        }
    }
}
