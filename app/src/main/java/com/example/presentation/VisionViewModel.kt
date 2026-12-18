package com.example.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiAssistantRepository
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.UserPreferences
import com.example.data.remote.formatFirestoreUserMessage
import com.example.voice.VoiceAssistantManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import kotlin.math.max

private const val TAG = "VisionViewModel"
private const val MAX_IMAGE_DIMENSION = 1600

data class VisionUiState(
    val selectedImageUri: Uri? = null,
    val preparedBitmap: Bitmap? = null,
    val promptText: String = "",
    val isCameraOpen: Boolean = false,
    val isAnalyzing: Boolean = false,
    val analysisText: String = "",
    val errorMessage: String? = null,
    val preferences: UserPreferences = UserPreferences(),
    val isSpeaking: Boolean = false
)

class VisionViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val aiRepository: AiAssistantRepository,
    private val firestoreRepository: FirestoreRepository,
    private val voiceManager: VoiceAssistantManager
) : ViewModel() {

    private val _localState = MutableStateFlow(VisionLocalState())
    private var analysisJob: Job? = null

    private data class VisionLocalState(
        val selectedImageUri: Uri? = null,
        val preparedBitmap: Bitmap? = null,
        val promptText: String = "",
        val isCameraOpen: Boolean = false,
        val isAnalyzing: Boolean = false,
        val analysisText: String = "",
        val errorMessage: String? = null
    )

    private val safePreferencesFlow = firestoreRepository.observeUserPreferences(currentUserId)
        .map<UserPreferences, UserPreferences> { it }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UserPreferences())
        }

    val uiState: StateFlow<VisionUiState> = combine(
        _localState,
        safePreferencesFlow,
        voiceManager.state
    ) { local, prefs, voice ->
        VisionUiState(
            selectedImageUri = local.selectedImageUri,
            preparedBitmap = local.preparedBitmap,
            promptText = local.promptText,
            isCameraOpen = local.isCameraOpen,
            isAnalyzing = local.isAnalyzing,
            analysisText = local.analysisText,
            errorMessage = local.errorMessage,
            preferences = prefs,
            isSpeaking = voice.isSpeaking
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VisionUiState()
    )

    fun setCameraOpen(open: Boolean) {
        _localState.update { it.copy(isCameraOpen = open, errorMessage = null) }
    }

    fun updatePrompt(text: String) {
        _localState.update { it.copy(promptText = text) }
    }

    fun onImageSelected(uri: Uri) {
        viewModelScope.launch {
            _localState.update {
                it.copy(
                    selectedImageUri = uri,
                    isCameraOpen = false,
                    analysisText = "",
                    errorMessage = null
                )
            }
            val scaledBitmap = withContext(Dispatchers.IO) {
                loadScaledBitmapFromUri(uri)
            }
            if (scaledBitmap != null) {
                _localState.update { it.copy(preparedBitmap = scaledBitmap) }
            } else {
                _localState.update {
                    it.copy(errorMessage = "Could not load selected image. Try another photo.")
                }
            }
        }
    }

    fun clearImage() {
        analysisJob?.cancel()
        _localState.update {
            it.copy(
                selectedImageUri = null,
                preparedBitmap = null,
                analysisText = "",
                isAnalyzing = false,
                errorMessage = null
            )
        }
    }

    fun analyzeImage(overridePrompt: String? = null) {
        val state = _localState.value
        val bitmap = state.preparedBitmap
        if (bitmap == null) {
            _localState.update { it.copy(errorMessage = "Please capture or pick an image first.") }
            return
        }

        val effectivePrompt = (overridePrompt ?: state.promptText).trim().ifBlank {
            "Describe what you see in detail, highlight key objects, text, or actionable insights."
        }
        if (overridePrompt != null) {
            _localState.update { it.copy(promptText = overridePrompt) }
        }

        analysisJob?.cancel()
        voiceManager.stopSpeaking()

        analysisJob = viewModelScope.launch {
            val prefs = uiState.value.preferences
            _localState.update {
                it.copy(
                    isAnalyzing = true,
                    analysisText = "",
                    errorMessage = null
                )
            }
            try {
                var result = ""
                aiRepository.streamVisionAnalysis(
                    bitmap = bitmap,
                    prompt = effectivePrompt,
                    mode = prefs.selectedMode,
                    language = prefs.voiceLanguage
                ).collect { accumulated ->
                    result = accumulated
                    _localState.update { it.copy(analysisText = accumulated) }
                }
                _localState.update { it.copy(isAnalyzing = false) }
                if (prefs.autoSpeakEnabled && result.isNotBlank()) {
                    voiceManager.speak(result, prefs.voiceLanguage)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision analysis timed out", e)
                _localState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = "Vision analysis timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed (cause=${e.cause})", e)
                _localState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = AiAssistantRepository.formatErrorMessage(e, "Vision analysis failed.")
                    )
                }
            }
        }
    }

    fun speakAnalysis() {
        val text = _localState.value.analysisText
        if (text.isNotBlank()) {
            voiceManager.speak(text, uiState.value.preferences.voiceLanguage)
        }
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun dismissError() {
        _localState.update { it.copy(errorMessage = null) }
    }

    fun saveAnalysisToChatSession(onSessionCreated: (String) -> Unit) {
        val state = _localState.value
        val reply = state.analysisText
        if (reply.isBlank()) return
        val prompt = state.promptText.ifBlank { "Analyze this visual capture" }
        val mode = uiState.value.preferences.selectedMode

        viewModelScope.launch {
            firestoreRepository.createSessionWithTranscript(
                title = "Vision: ${prompt.take(32)}",
                mode = mode,
                userContent = prompt,
                modelContent = reply,
                attachmentLabel = "Vision Image"
            ).onSuccess { sessionId ->
                onSessionCreated(sessionId)
            }.onFailure { err ->
                _localState.update {
                    it.copy(errorMessage = formatFirestoreUserMessage(err, "Could not save Vision session."))
                }
            }
        }
    }

    private fun loadScaledBitmapFromUri(uri: Uri): Bitmap? {
        return try {
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = false
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
            }
            scaleBitmapIfNeeded(rawBitmap)
        } catch (e: Exception) {
            Log.e(TAG, "ImageDecoder failed, trying BitmapFactory stream", e)
            try {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { scaleBitmapIfNeeded(it) }
                }
            } catch (inner: Exception) {
                Log.e(TAG, "Fallback bitmap load failed", inner)
                null
            }
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = max(bitmap.width, bitmap.height)
        if (maxDim <= MAX_IMAGE_DIMENSION) return bitmap
        val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
