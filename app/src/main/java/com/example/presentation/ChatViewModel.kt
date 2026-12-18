package com.example.presentation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAssistantRepository
import com.example.data.remote.ChatMessageItem
import com.example.data.remote.ChatSessionItem
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.UserPreferences
import com.example.data.remote.formatFirestoreUserMessage
import com.example.domain.model.AiMode
import com.example.domain.model.OrbState
import com.example.domain.model.VoiceLanguage
import com.example.voice.VoiceAssistantManager
import com.example.voice.VoiceRecognitionState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

data class HomeChatUiState(
    val preferences: UserPreferences = UserPreferences(),
    val voiceState: VoiceRecognitionState = VoiceRecognitionState(),
    val activeSessionId: String? = null,
    val sessions: List<ChatSessionItem> = emptyList(),
    val recentSessions: List<ChatSessionItem> = emptyList(),
    val messages: List<ChatMessageItem> = emptyList(),
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val lastVoicePrompt: String = "",
    val lastVoiceReply: String = "",
    val canRetryLastMessage: Boolean = false,
    val errorMessage: String? = null
) {
    val orbState: OrbState
        get() = when {
            voiceState.isListening -> OrbState.LISTENING
            isGenerating -> OrbState.THINKING
            voiceState.isSpeaking -> OrbState.SPEAKING
            else -> OrbState.IDLE
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val currentUserId: String,
    private val aiRepository: AiAssistantRepository,
    private val firestoreRepository: FirestoreRepository,
    private val voiceManager: VoiceAssistantManager
) : ViewModel() {

    private val _activeSessionId = MutableStateFlow<String?>(null)
    private val _generationState = MutableStateFlow(GenerationProgress())
    private var generationJob: Job? = null

    private data class GenerationProgress(
        val isGenerating: Boolean = false,
        val streamingText: String = "",
        val lastVoicePrompt: String = "",
        val lastVoiceReply: String = "",
        val lastFailedPrompt: String? = null,
        val lastFailedFromVoice: Boolean = false,
        val errorMessage: String? = null
    )

    private val safePreferencesFlow = firestoreRepository.observeUserPreferences(currentUserId)
        .map<UserPreferences, Pair<UserPreferences, String?>> { it to null }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UserPreferences() to formatFirestoreUserMessage(firestoreError ?: error, "Unable to sync preferences."))
        }

    private val safeSessionsFlow = firestoreRepository.observeSessions(currentUserId)
        .map<List<ChatSessionItem>, Pair<List<ChatSessionItem>, String?>> { it to null }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList<ChatSessionItem>() to formatFirestoreUserMessage(firestoreError ?: error, "Unable to load chat history."))
        }

    private val safeMessagesFlow = _activeSessionId.flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
            flowOf(emptyList<ChatMessageItem>() to null)
        } else {
            firestoreRepository.observeMessages(currentUserId, sessionId)
                .map<List<ChatMessageItem>, Pair<List<ChatMessageItem>, String?>> { it to null }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList<ChatMessageItem>() to formatFirestoreUserMessage(firestoreError ?: error, "Unable to load messages."))
                }
        }
    }

    val uiState: StateFlow<HomeChatUiState> = combine(
        safePreferencesFlow,
        voiceManager.state,
        _activeSessionId,
        safeSessionsFlow,
        safeMessagesFlow,
        _generationState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefsResult = values[0] as Pair<UserPreferences, String?>
        val voice = values[1] as VoiceRecognitionState
        val sessionId = values[2] as String?
        @Suppress("UNCHECKED_CAST")
        val sessionsResult = values[3] as Pair<List<ChatSessionItem>, String?>
        @Suppress("UNCHECKED_CAST")
        val messagesResult = values[4] as Pair<List<ChatMessageItem>, String?>
        val gen = values[5] as GenerationProgress

        val streamError = prefsResult.second ?: sessionsResult.second ?: messagesResult.second

        HomeChatUiState(
            preferences = prefsResult.first,
            voiceState = voice,
            activeSessionId = sessionId,
            sessions = sessionsResult.first,
            recentSessions = sessionsResult.first.take(5),
            messages = messagesResult.first,
            isGenerating = gen.isGenerating,
            streamingText = gen.streamingText,
            lastVoicePrompt = gen.lastVoicePrompt,
            lastVoiceReply = gen.lastVoiceReply,
            canRetryLastMessage = !gen.isGenerating && !gen.lastFailedPrompt.isNullOrBlank(),
            errorMessage = gen.errorMessage ?: streamError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeChatUiState()
    )

    fun selectMode(mode: AiMode) {
        viewModelScope.launch {
            firestoreRepository.setSelectedMode(mode).onFailure { err ->
                _generationState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to update mode."))
                }
            }
        }
    }

    fun selectVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            firestoreRepository.setVoiceLanguage(language).onFailure { err ->
                _generationState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to update voice language."))
                }
            }
        }
    }

    fun toggleAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                voiceManager.stopSpeaking()
            }
            firestoreRepository.setAutoSpeakEnabled(enabled).onFailure { err ->
                _generationState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to update voice setting."))
                }
            }
        }
    }

    fun startNewSession() {
        generationJob?.cancel()
        voiceManager.stopSpeaking()
        _activeSessionId.value = null
        _generationState.update {
            it.copy(
                isGenerating = false,
                streamingText = "",
                lastFailedPrompt = null,
                errorMessage = null
            )
        }
    }

    fun openSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _generationState.update { it.copy(errorMessage = null, lastFailedPrompt = null) }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteSession(sessionId)
                .onSuccess {
                    if (_activeSessionId.value == sessionId) {
                        _activeSessionId.value = null
                    }
                }
                .onFailure { err ->
                    _generationState.update {
                        it.copy(errorMessage = formatFirestoreUserMessage(err, "Failed to delete conversation."))
                    }
                }
        }
    }

    fun toggleOrbVoiceInteraction() {
        val current = uiState.value
        when (current.orbState) {
            OrbState.LISTENING -> voiceManager.stopListening()
            OrbState.SPEAKING -> voiceManager.stopSpeaking()
            OrbState.THINKING -> {
                generationJob?.cancel()
                _generationState.update { it.copy(isGenerating = false, streamingText = "") }
            }
            OrbState.IDLE -> {
                voiceManager.startListening(current.preferences.voiceLanguage) { transcript ->
                    sendMessage(prompt = transcript, fromVoice = true)
                }
            }
        }
    }

    fun startDictation(onTranscript: (String) -> Unit) {
        val language = uiState.value.preferences.voiceLanguage
        voiceManager.startListening(language) { transcript ->
            onTranscript(transcript)
        }
    }

    fun stopListening() {
        voiceManager.stopListening()
    }

    fun speakText(text: String) {
        voiceManager.speak(text, uiState.value.preferences.voiceLanguage)
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun dismissError() {
        voiceManager.clearError()
        _generationState.update { it.copy(errorMessage = null, lastFailedPrompt = null) }
    }

    fun retryLastMessage() {
        val state = _generationState.value
        val prompt = state.lastFailedPrompt ?: return
        sendMessage(prompt = prompt, fromVoice = state.lastFailedFromVoice)
    }

    fun sendMessage(prompt: String, fromVoice: Boolean = false) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) return

        generationJob?.cancel()
        voiceManager.stopSpeaking()

        generationJob = viewModelScope.launch {
            val prefs = uiState.value.preferences
            val mode = prefs.selectedMode
            val language = prefs.voiceLanguage

            val existingSessionId = _activeSessionId.value
            val sessionId = if (!existingSessionId.isNullOrBlank()) {
                existingSessionId
            } else {
                val created = firestoreRepository.createSession(
                    title = if (trimmed.length > 42) "${trimmed.take(42)}…" else trimmed,
                    mode = mode
                )
                val newId = created.getOrElse { err ->
                    _generationState.update {
                        it.copy(
                            isGenerating = false,
                            lastFailedPrompt = trimmed,
                            lastFailedFromVoice = fromVoice,
                            errorMessage = formatFirestoreUserMessage(err, "Failed to start conversation.")
                        )
                    }
                    return@launch
                }
                _activeSessionId.value = newId
                newId
            }

            val existingHistory = firestoreRepository.getMessagesOnce(sessionId)
                .getOrElse { emptyList() }
            val isFirstUserMsg = existingHistory.none { it.role == "user" }

            val alreadyHasSameTrailingUserMsg = existingHistory.lastOrNull()?.let {
                it.role == "user" && it.content == trimmed
            } == true

            if (!alreadyHasSameTrailingUserMsg) {
                firestoreRepository.appendMessage(
                    sessionId = sessionId,
                    role = "user",
                    content = trimmed,
                    mode = mode,
                    updateTitleIfFirst = isFirstUserMsg
                ).onFailure { err ->
                    _generationState.update {
                        it.copy(
                            isGenerating = false,
                            lastFailedPrompt = trimmed,
                            lastFailedFromVoice = fromVoice,
                            errorMessage = formatFirestoreUserMessage(err, "Failed to save message.")
                        )
                    }
                    return@launch
                }
            }

            val historyBeforePrompt = if (alreadyHasSameTrailingUserMsg) {
                existingHistory.dropLast(1)
            } else {
                existingHistory
            }

            _generationState.update {
                it.copy(
                    isGenerating = true,
                    streamingText = "",
                    lastVoicePrompt = if (fromVoice) trimmed else it.lastVoicePrompt,
                    lastVoiceReply = if (fromVoice) "" else it.lastVoiceReply,
                    lastFailedPrompt = null,
                    errorMessage = null
                )
            }

            try {
                var finalReply = ""
                aiRepository.streamChatTurn(
                    historyMessages = historyBeforePrompt,
                    userPrompt = trimmed,
                    mode = mode,
                    language = language
                ).collect { accumulated ->
                    finalReply = accumulated
                    _generationState.update { state ->
                        state.copy(streamingText = accumulated)
                    }
                }

                if (finalReply.isNotBlank()) {
                    firestoreRepository.appendMessage(
                        sessionId = sessionId,
                        role = "model",
                        content = finalReply,
                        mode = mode
                    ).onFailure { err ->
                        Log.w(TAG, "Failed to persist assistant reply to Firestore", err)
                    }
                    _generationState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = "",
                            lastVoiceReply = if (fromVoice) finalReply else it.lastVoiceReply,
                            lastFailedPrompt = null
                        )
                    }
                    if (fromVoice) {
                        voiceManager.speak(finalReply, language)
                    }
                } else {
                    _generationState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = "",
                            lastFailedPrompt = trimmed,
                            lastFailedFromVoice = fromVoice,
                            errorMessage = "AIRA returned an empty response. Please try again."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", e)
                _generationState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        lastFailedPrompt = trimmed,
                        lastFailedFromVoice = fromVoice,
                        errorMessage = "Response timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed (cause=${e.cause})", e)
                _generationState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        lastFailedPrompt = trimmed,
                        lastFailedFromVoice = fromVoice,
                        errorMessage = AiAssistantRepository.formatErrorMessage(e, "Failed to connect to AIRA AI.")
                    )
                }
            }
        }
    }
}
