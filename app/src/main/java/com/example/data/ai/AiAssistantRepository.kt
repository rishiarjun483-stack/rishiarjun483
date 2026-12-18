package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.remote.ChatMessageItem
import com.example.domain.model.AiMode
import com.example.domain.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.UnsupportedUserLocationException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeoutException

private const val TAG = "AiAssistantRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "timed out",
    "timeout",
    "connection reset",
    "broken pipe",
    "unable to resolve host",
    "failed to connect"
)

class AiAssistantRepository {

    private val modelCache = ConcurrentHashMap<String, GenerativeModel>()

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        mode: AiMode,
        language: VoiceLanguage
    ): GenerativeModel {
        val key = "$modelName|${mode.name}|${language.name}"
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                },
                systemInstruction = content {
                    text(mode.buildSystemInstruction(language))
                }
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is InvalidAPIKeyException ||
            e is PromptBlockedException ||
            e is UnsupportedUserLocationException ||
            e is APINotConfiguredException
        ) {
            return false
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        if (e is UnknownException) {
            var cause: Throwable? = e.cause
            while (cause != null) {
                val msg = cause.message.orEmpty().lowercase()
                if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                    return false
                }
                if (cause is IOException || cause is TimeoutException) {
                    return true
                }
                if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                    TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in msg }
                ) {
                    return true
                }
                cause = cause.cause
            }
        }
        return false
    }

    private fun streamWithFailover(
        mode: AiMode,
        language: VoiceLanguage,
        streamCall: suspend (GenerativeModel, suspend (String) -> Unit) -> Unit
    ): Flow<String> = flow {
        val primary = getOrCreateModel(PRIMARY_MODEL, ThinkingLevel.LOW, mode, language)
        val fallback = getOrCreateModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mode, language)

        var emittedAnyFromPrimary = false
        var shouldFallback = false

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                streamCall(primary) { delta ->
                    buffer.append(delta)
                    emittedAnyFromPrimary = true
                    emit(buffer.toString())
                }
                if (buffer.isBlank()) {
                    throw IllegalStateException("Model returned an empty response.")
                }
            }
            return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyFromPrimary) throw e
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
            shouldFallback = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnyFromPrimary || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error (${e.javaClass.simpleName}: ${e.cause?.message}); falling back", e)
            shouldFallback = true
        }

        if (shouldFallback) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buffer = StringBuilder()
                streamCall(fallback) { delta ->
                    buffer.append(delta)
                    emit(buffer.toString())
                }
                if (buffer.isBlank()) {
                    throw IllegalStateException("Fallback model returned an empty response.")
                }
            }
        }
    }

    fun streamChatTurn(
        historyMessages: List<ChatMessageItem>,
        userPrompt: String,
        mode: AiMode,
        language: VoiceLanguage
    ): Flow<String> {
        val historyContent: List<Content> = historyMessages.map { msg ->
            content(role = if (msg.role == "user") "user" else "model") {
                text(msg.content)
            }
        }
        return streamWithFailover(mode, language) { model, onDelta ->
            val chat = model.startChat(history = historyContent)
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    onDelta(delta)
                }
            }
        }
    }

    fun streamVisionAnalysis(
        bitmap: Bitmap,
        prompt: String,
        mode: AiMode,
        language: VoiceLanguage
    ): Flow<String> {
        val visionContent = content {
            image(bitmap)
            text(prompt)
        }
        return streamWithFailover(mode, language) { model, onDelta ->
            model.generateContentStream(visionContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    onDelta(delta)
                }
            }
        }
    }

    fun streamSkillExecution(
        prompt: String,
        mode: AiMode,
        language: VoiceLanguage
    ): Flow<String> {
        return streamWithFailover(mode, language) { model, onDelta ->
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    onDelta(delta)
                }
            }
        }
    }

    companion object {
        fun formatErrorMessage(e: Throwable, fallbackMessage: String): String {
            val root = generateSequence(e) { it.cause }.lastOrNull() ?: e
            return when {
                root is UnknownHostException ->
                    "Unable to reach AIRA cloud. Check your internet connection and retry."
                root is SocketTimeoutException || root is TimeoutException || e is RequestTimeoutException ->
                    "Connection timed out. Please retry."
                root is ConnectException || root is IOException ->
                    "Network connection interrupted (${root.localizedMessage ?: "I/O error"}). Please retry."
                e is UnknownException && e.cause != null -> {
                    val causeMsg = e.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                    causeMsg ?: "${e.cause?.javaClass?.simpleName}: $fallbackMessage"
                }
                else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: fallbackMessage
            }
        }
    }
}
