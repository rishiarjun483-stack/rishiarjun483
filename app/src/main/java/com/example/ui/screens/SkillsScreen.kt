package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.AiraSkillItem
import com.example.domain.model.AiMode
import com.example.presentation.SkillsUiState
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.ModeSelectorStrip
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderPurple
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.ObsidianContainerHigh
import com.example.ui.theme.VoidBlack

private fun skillIconForKey(key: String): ImageVector = when (key) {
    "translate" -> Icons.Rounded.Translate
    "summarize" -> Icons.Rounded.Summarize
    "code" -> Icons.Rounded.Code
    "psychology" -> Icons.Rounded.Psychology
    "mail" -> Icons.Rounded.MailOutline
    else -> Icons.Rounded.AutoAwesome
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsScreen(
    uiState: SkillsUiState,
    onSelectCategory: (String) -> Unit,
    onOpenSkill: (AiraSkillItem) -> Unit,
    onCloseSkill: () -> Unit,
    onUpdateSkillInput: (String) -> Unit,
    onRunSkill: () -> Unit,
    onSaveCustomSkill: (
        existingId: String?,
        title: String,
        description: String,
        category: String,
        promptTemplate: String,
        inputHint: String,
        mode: AiMode,
        iconKey: String
    ) -> Unit,
    onDeleteCustomSkill: (String) -> Unit,
    onSpeakOutput: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismissError: () -> Unit,
    onSaveSkillToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeMode = uiState.preferences.selectedMode
    var editingSkill by remember { mutableStateOf<AiraSkillItem?>(null) }
    var showSkillCreator by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.skills_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.skills_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = {
                        editingSkill = null
                        showSkillCreator = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("create_skill_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeMode.primaryAccent,
                        contentColor = VoidBlack
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.skills_create))
                }
            }

            // Category chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.categories) { category ->
                    val selected = category == uiState.selectedCategory
                    Surface(
                        onClick = { onSelectCategory(category) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            activeMode.secondaryAccent.copy(alpha = 0.22f)
                        } else {
                            ObsidianContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) activeMode.secondaryAccent else GlassBorderLight
                        )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            ErrorBannerCard(
                message = if (uiState.activeSkill == null) uiState.errorMessage else null,
                onDismiss = onDismissError,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            val chunkedSkills = remember(uiState.filteredSkills, isWide) {
                if (isWide) uiState.filteredSkills.chunked(2)
                else uiState.filteredSkills.map { listOf(it) }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(chunkedSkills) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { skill ->
                            SkillCard(
                                skill = skill,
                                onOpen = { onOpenSkill(skill) },
                                onEdit = {
                                    editingSkill = skill
                                    showSkillCreator = true
                                },
                                onDelete = { onDeleteCustomSkill(skill.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (isWide && rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    // Skill Runner Sheet
    val runningSkill = uiState.activeSkill
    if (runningSkill != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val skillMode = AiMode.fromName(runningSkill.modeName)

        ModalBottomSheet(
            onDismissRequest = onCloseSkill,
            sheetState = sheetState,
            containerColor = ObsidianContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = runningSkill.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = runningSkill.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassBadge(
                        text = skillMode.displayName,
                        accentColor = skillMode.primaryAccent
                    )
                }

                ErrorBannerCard(
                    message = uiState.errorMessage,
                    onDismiss = onDismissError,
                    onRetry = if (!uiState.isRunningSkill && uiState.skillInput.isNotBlank()) onRunSkill else null
                )

                OutlinedTextField(
                    value = uiState.skillInput,
                    onValueChange = onUpdateSkillInput,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_runner_input"),
                    label = { Text(runningSkill.inputHint) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = skillMode.primaryAccent,
                        unfocusedBorderColor = GlassBorderLight,
                        focusedContainerColor = ObsidianContainerHigh,
                        unfocusedContainerColor = ObsidianContainerHigh
                    )
                )

                Button(
                    onClick = onRunSkill,
                    enabled = !uiState.isRunningSkill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("run_skill_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = skillMode.primaryAccent,
                        contentColor = VoidBlack
                    )
                ) {
                    if (uiState.isRunningSkill) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = VoidBlack
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Synthesizing…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.skills_run))
                    }
                }

                if (uiState.skillOutput.isNotBlank()) {
                    GlassCard(
                        borderColors = listOf(skillMode.primaryAccent, skillMode.secondaryAccent),
                        contentPadding = 14.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassBadge(
                                    text = "SKILL OUTPUT",
                                    accentColor = skillMode.primaryAccent
                                )
                                Row {
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(
                                                ClipData.newPlainText("AIRA Skill", uiState.skillOutput)
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.chat_copy_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (uiState.isSpeaking) onStopSpeaking() else onSpeakOutput()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.isSpeaking) {
                                                Icons.Rounded.Stop
                                            } else {
                                                Icons.Rounded.VolumeUp
                                            },
                                            contentDescription = stringResource(R.string.chat_speak_cd),
                                            tint = skillMode.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = uiState.skillOutput,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (!uiState.isRunningSkill) {
                                OutlinedButton(
                                    onClick = onSaveSkillToChat,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, skillMode.primaryAccent.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.vision_continue_chat),
                                        color = skillMode.primaryAccent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = skillMode.primaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Custom Skill Creator / Editor Sheet
    if (showSkillCreator) {
        SkillEditorSheet(
            existing = editingSkill,
            defaultMode = activeMode,
            onDismiss = { showSkillCreator = false },
            onSave = { title, desc, cat, template, hint, mode, iconKey ->
                onSaveCustomSkill(
                    editingSkill?.id?.takeIf { it.isNotBlank() },
                    title,
                    desc,
                    cat,
                    template,
                    hint,
                    mode,
                    iconKey
                )
                showSkillCreator = false
            }
        )
    }
}

@Composable
private fun SkillCard(
    skill: AiraSkillItem,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mode = AiMode.fromName(skill.modeName)
    GlassCard(
        onClick = onOpen,
        modifier = modifier.testTag("skill_card_${skill.id}"),
        borderColors = listOf(
            mode.primaryAccent.copy(alpha = 0.5f),
            GlassBorderPurple.copy(alpha = 0.4f)
        ),
        contentPadding = 16.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = skillIconForKey(skill.iconKey),
                        contentDescription = null,
                        tint = mode.primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    GlassBadge(
                        text = if (skill.customSkill) "${skill.category} • CUSTOM" else skill.category,
                        accentColor = mode.primaryAccent
                    )
                }

                if (skill.customSkill) {
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.skills_edit_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.skills_delete_cd),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = skill.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = skill.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${mode.displayName} Mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = mode.secondaryAccent
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = mode.primaryAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkillEditorSheet(
    existing: AiraSkillItem?,
    defaultMode: AiMode,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        category: String,
        promptTemplate: String,
        inputHint: String,
        mode: AiMode,
        iconKey: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: "Custom") }
    var promptTemplate by remember {
        mutableStateOf(
            existing?.promptTemplate
                ?: "Analyze the input carefully and respond clearly:\n\n{{input}}"
        )
    }
    var inputHint by remember { mutableStateOf(existing?.inputHint ?: "Enter your prompt input…") }
    var selectedMode by remember {
        mutableStateOf(existing?.let { AiMode.fromName(it.modeName) } ?: defaultMode)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "Create Custom Skill" else "Edit Custom Skill",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Skill Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skill_editor_title"),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("Category (e.g. Custom, Coding, Study)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Short Description") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = promptTemplate,
                onValueChange = { promptTemplate = it },
                label = { Text("Prompt Template (use {{input}} placeholder)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skill_editor_template"),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = inputHint,
                onValueChange = { inputHint = it },
                label = { Text("Input Placeholder Hint") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Text(
                text = "Preferred AI Mode",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ModeSelectorStrip(
                selectedMode = selectedMode,
                onModeSelected = { selectedMode = it }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.skills_cancel))
                }
                Button(
                    onClick = {
                        onSave(
                            title,
                            description,
                            category,
                            promptTemplate,
                            inputHint,
                            selectedMode,
                            "auto_awesome"
                        )
                    },
                    enabled = title.isNotBlank() && promptTemplate.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("skill_editor_save"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = selectedMode.primaryAccent,
                        contentColor = VoidBlack
                    )
                ) {
                    Text(stringResource(R.string.skills_save))
                }
            }
        }
    }
}
