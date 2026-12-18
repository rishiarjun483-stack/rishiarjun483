package com.example.presentation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAssistantRepository
import com.example.data.remote.AiraSkillItem
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.PRESET_SKILLS
import com.example.data.remote.UserPreferences
import com.example.data.remote.formatFirestoreUserMessage
import com.example.domain.model.AiMode
import com.example.voice.VoiceAssistantManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SkillsViewModel"

data class SkillsUiState(
    val skills: List<AiraSkillItem> = PRESET_SKILLS,
    val selectedCategory: String = "All",
    val activeSkill: AiraSkillItem? = null,
    val skillInput: String = "",
    val isRunningSkill: Boolean = false,
    val skillOutput: String = "",
    val errorMessage: String? = null,
    val preferences: UserPreferences = UserPreferences(),
    val isSpeaking: Boolean = false
) {
    val categories: List<String>
        get() = listOf("All") + skills.map { it.category }.distinct()

    val filteredSkills: List<AiraSkillItem>
        get() = if (selectedCategory == "All") skills
        else skills.filter { it.category == selectedCategory }
}

class SkillsViewModel(
    private val currentUserId: String,
    private val aiRepository: AiAssistantRepository,
    private val firestoreRepository: FirestoreRepository,
    private val voiceManager: VoiceAssistantManager
) : ViewModel() {

    private val _localState = MutableStateFlow(SkillsLocalState())
    private var executionJob: Job? = null

    private data class SkillsLocalState(
        val selectedCategory: String = "All",
        val activeSkill: AiraSkillItem? = null,
        val skillInput: String = "",
        val isRunningSkill: Boolean = false,
        val skillOutput: String = "",
        val errorMessage: String? = null
    )

    private val safeCustomSkillsFlow = firestoreRepository.observeCustomSkills(currentUserId)
        .map<List<AiraSkillItem>, Pair<List<AiraSkillItem>, String?>> { custom ->
            (custom + PRESET_SKILLS) to null
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(PRESET_SKILLS to formatFirestoreUserMessage(firestoreError ?: error, "Unable to sync custom skills."))
        }

    private val safePreferencesFlow = firestoreRepository.observeUserPreferences(currentUserId)
        .map<UserPreferences, UserPreferences> { it }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UserPreferences())
        }

    val uiState: StateFlow<SkillsUiState> = combine(
        safeCustomSkillsFlow,
        _localState,
        safePreferencesFlow,
        voiceManager.state
    ) { skillsResult, local, prefs, voice ->
        SkillsUiState(
            skills = skillsResult.first,
            selectedCategory = local.selectedCategory,
            activeSkill = local.activeSkill,
            skillInput = local.skillInput,
            isRunningSkill = local.isRunningSkill,
            skillOutput = local.skillOutput,
            errorMessage = local.errorMessage ?: skillsResult.second,
            preferences = prefs,
            isSpeaking = voice.isSpeaking
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SkillsUiState()
    )

    fun selectCategory(category: String) {
        _localState.update { it.copy(selectedCategory = category) }
    }

    fun openSkillRunner(skill: AiraSkillItem) {
        executionJob?.cancel()
        voiceManager.stopSpeaking()
        _localState.update {
            it.copy(
                activeSkill = skill,
                skillInput = "",
                isRunningSkill = false,
                skillOutput = "",
                errorMessage = null
            )
        }
    }

    fun closeSkillRunner() {
        executionJob?.cancel()
        voiceManager.stopSpeaking()
        _localState.update {
            it.copy(
                activeSkill = null,
                isRunningSkill = false,
                errorMessage = null
            )
        }
    }

    fun updateSkillInput(input: String) {
        _localState.update { it.copy(skillInput = input) }
    }

    fun runActiveSkill() {
        val state = _localState.value
        val skill = state.activeSkill ?: return
        val input = state.skillInput.trim()
        if (input.isBlank()) {
            _localState.update { it.copy(errorMessage = "Enter input for this skill first.") }
            return
        }

        val finalPrompt = if (skill.promptTemplate.contains("{{input}}")) {
            skill.promptTemplate.replace("{{input}}", input)
        } else {
            "${skill.promptTemplate.trim()}\n\nUser input:\n$input"
        }

        executionJob?.cancel()
        voiceManager.stopSpeaking()

        executionJob = viewModelScope.launch {
            val prefs = uiState.value.preferences
            val skillMode = AiMode.fromName(skill.modeName)
            _localState.update {
                it.copy(
                    isRunningSkill = true,
                    skillOutput = "",
                    errorMessage = null
                )
            }
            try {
                var result = ""
                aiRepository.streamSkillExecution(
                    prompt = finalPrompt,
                    mode = skillMode,
                    language = prefs.voiceLanguage
                ).collect { accumulated ->
                    result = accumulated
                    _localState.update { it.copy(skillOutput = accumulated) }
                }
                _localState.update { it.copy(isRunningSkill = false) }
                if (prefs.autoSpeakEnabled && result.isNotBlank()) {
                    voiceManager.speak(result, prefs.voiceLanguage)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Skill execution timed out", e)
                _localState.update {
                    it.copy(
                        isRunningSkill = false,
                        errorMessage = "Skill execution timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Skill execution failed (cause=${e.cause})", e)
                _localState.update {
                    it.copy(
                        isRunningSkill = false,
                        errorMessage = AiAssistantRepository.formatErrorMessage(e, "Failed to run skill.")
                    )
                }
            }
        }
    }

    fun saveCustomSkill(
        existingId: String? = null,
        title: String,
        description: String,
        category: String,
        promptTemplate: String,
        inputHint: String,
        mode: AiMode,
        iconKey: String
    ) {
        viewModelScope.launch {
            firestoreRepository.saveCustomSkill(
                existingId = existingId,
                title = title,
                description = description,
                category = category,
                promptTemplate = promptTemplate,
                inputHint = inputHint,
                mode = mode,
                iconKey = iconKey
            ).onFailure { err ->
                _localState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to save custom skill."))
                }
            }
        }
    }

    fun deleteCustomSkill(id: String) {
        viewModelScope.launch {
            firestoreRepository.deleteCustomSkill(id).onFailure { err ->
                _localState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to delete skill."))
                }
            }
        }
    }

    fun speakOutput() {
        val output = _localState.value.skillOutput
        if (output.isNotBlank()) {
            voiceManager.speak(output, uiState.value.preferences.voiceLanguage)
        }
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun dismissError() {
        _localState.update { it.copy(errorMessage = null) }
    }

    fun saveSkillOutputToChat(onSessionCreated: (String) -> Unit) {
        val state = _localState.value
        val skill = state.activeSkill ?: return
        val output = state.skillOutput
        if (output.isBlank()) return
        val mode = AiMode.fromName(skill.modeName)

        viewModelScope.launch {
            firestoreRepository.createSessionWithTranscript(
                title = "${skill.title}: ${state.skillInput.take(24)}",
                mode = mode,
                userContent = state.skillInput,
                modelContent = output,
                attachmentLabel = "Skill: ${skill.title}"
            ).onSuccess { sessionId ->
                closeSkillRunner()
                onSessionCreated(sessionId)
            }.onFailure { err ->
                _localState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Could not save skill output to chat."))
                }
            }
        }
    }
}
