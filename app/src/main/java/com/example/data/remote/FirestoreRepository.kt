package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.AiMode
import com.example.domain.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val VALID_ICON_KEYS = setOf(
    "translate",
    "summarize",
    "code",
    "psychology",
    "mail",
    "auto_awesome"
)

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.unwrapFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw (firestoreError ?: error)
    }

    suspend fun ensureUserAccountExists(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeDisplayName = user.displayName
                    ?.trim()
                    ?.take(100)
                    ?.ifBlank { null }
                    ?: "AIRA Explorer"
                val safeEmail = user.email?.trim()?.take(150)?.takeIf { it.isNotBlank() }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeDisplayName,
                    "email" to safeEmail,
                    "selectedMode" to AiMode.NORMAL.name,
                    "voiceLanguage" to VoiceLanguage.BILINGUAL.name,
                    "autoSpeakEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserPreferences(uid: String): Flow<UserPreferences> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required." }
        val path = "users/$uid"
        emitAll(
            db.collection("users")
                .document(uid)
                .snapshots()
                .map { snapshot ->
                    val doc = snapshot.toObject(
                        UserAccountDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    doc?.toUserPreferences() ?: UserPreferences()
                }
                .unwrapFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    private suspend fun ensureAndUpdateAccountFields(
        updates: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("User must be signed in with Google.")
            val docRef = db.collection("users").document(user.uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                ensureUserAccountExists(user).getOrThrow()
            }
            val payload = updates + ("updatedAt" to FieldValue.serverTimestamp())
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setSelectedMode(mode: AiMode): Result<Unit> =
        ensureAndUpdateAccountFields(mapOf("selectedMode" to mode.name))

    suspend fun setVoiceLanguage(language: VoiceLanguage): Result<Unit> =
        ensureAndUpdateAccountFields(mapOf("voiceLanguage" to language.name))

    suspend fun setAutoSpeakEnabled(enabled: Boolean): Result<Unit> =
        ensureAndUpdateAccountFields(mapOf("autoSpeakEnabled" to enabled))

    fun observeSessions(uid: String): Flow<List<ChatSessionItem>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required." }
        val path = "users/$uid/sessions"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSessionItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .unwrapFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(uid: String, sessionId: String): Flow<List<ChatMessageItem>> = flow {
        require(uid.isNotBlank() && sessionId.isNotBlank()) { "Valid UID and sessionId required." }
        val path = "users/$uid/sessions/$sessionId/messages"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("sessions")
                .document(sessionId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessageItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .unwrapFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun getMessagesOnce(sessionId: String): Result<List<ChatMessageItem>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            val query = db.collection("users")
                .document(uid)
                .collection("sessions")
                .document(sessionId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
            path = "users/$uid/sessions/$sessionId/messages"
            val snapshot = query.get().await()
            val messages = snapshot.toObjects(
                ChatMessageItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(messages)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createSession(title: String, mode: AiMode): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().replace("\n", " ").take(120).ifBlank { "Neural Chat" }
            val docRef = db.collection("users").document(uid).collection("sessions").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "modeName" to mode.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        sessionId: String,
        role: String,
        content: String,
        mode: AiMode,
        attachmentLabel: String? = null,
        updateTitleIfFirst: Boolean = false
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            val safeRole = if (role == "model") "model" else "user"
            val safeContent = content.trim().take(32000)
            require(safeContent.isNotEmpty()) { "Message content cannot be blank." }
            val safeAttachment = attachmentLabel?.trim()?.take(80)?.takeIf { it.isNotBlank() }

            val sessionRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
            val msgRef = sessionRef.collection("messages").document()
            docPath = msgRef.path

            val msgPayload = mapOf(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to safeRole,
                "content" to safeContent,
                "modeName" to mode.name,
                "attachmentLabel" to safeAttachment,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            val sessionUpdates = if (updateTitleIfFirst && safeRole == "user") {
                val trimmed = safeContent.replace("\n", " ")
                val autoTitle = (if (trimmed.length > 42) "${trimmed.take(42)}…" else trimmed)
                    .take(120)
                    .ifBlank { "Neural Chat" }
                mapOf(
                    "title" to autoTitle,
                    "modeName" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "modeName" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            sessionRef.update(sessionUpdates).await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createSessionWithTranscript(
        title: String,
        mode: AiMode,
        userContent: String,
        modelContent: String,
        attachmentLabel: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().replace("\n", " ").take(120).ifBlank { "Neural Chat" }
            val safeUserContent = userContent.trim().take(32000).ifBlank { "Prompt" }
            val safeModelContent = modelContent.trim().take(32000).ifBlank { "Response" }
            val safeAttachment = attachmentLabel?.trim()?.take(80)?.takeIf { it.isNotBlank() }

            val sessionRef = db.collection("users").document(uid).collection("sessions").document()
            docPath = sessionRef.path
            val userMsgRef = sessionRef.collection("messages").document()
            val modelMsgRef = sessionRef.collection("messages").document()

            db.runBatch { batch ->
                batch.set(
                    sessionRef,
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "modeName" to mode.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    userMsgRef,
                    mapOf(
                        "userId" to uid,
                        "sessionId" to sessionRef.id,
                        "role" to "user",
                        "content" to safeUserContent,
                        "modeName" to mode.name,
                        "attachmentLabel" to safeAttachment,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )
                batch.set(
                    modelMsgRef,
                    mapOf(
                        "userId" to uid,
                        "sessionId" to sessionRef.id,
                        "role" to "model",
                        "content" to safeModelContent,
                        "modeName" to mode.name,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(sessionRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            val sessionRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
            docPath = sessionRef.path

            val messagesSnap = sessionRef.collection("messages").get().await()
            val chunks = messagesSnap.documents.chunked(400)
            for (chunk in chunks) {
                db.runBatch { batch ->
                    chunk.forEach { batch.delete(it.reference) }
                }.await()
            }
            sessionRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeCustomSkills(uid: String): Flow<List<AiraSkillItem>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required." }
        val path = "users/$uid/skills"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("skills")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiraSkillItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .unwrapFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveCustomSkill(
        existingId: String?,
        title: String,
        description: String,
        category: String,
        promptTemplate: String,
        inputHint: String,
        mode: AiMode,
        iconKey: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().take(80)
            val safeDescription = description.trim().take(300).ifBlank { "Custom AI workflow" }
            val safeCategory = category.trim().take(40).ifBlank { "Custom" }
            val safeTemplate = promptTemplate.trim().take(4000)
            val safeHint = inputHint.trim().take(120).ifBlank { "Enter your prompt input…" }
            val safeIconKey = if (iconKey in VALID_ICON_KEYS) iconKey else "auto_awesome"

            require(safeTitle.isNotBlank()) { "Skill title must not be empty." }
            require(safeTemplate.isNotBlank()) { "Prompt template must not be empty." }

            val skillsCol = db.collection("users").document(uid).collection("skills")
            if (existingId.isNullOrBlank()) {
                val docRef = skillsCol.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "description" to safeDescription,
                    "category" to safeCategory,
                    "promptTemplate" to safeTemplate,
                    "inputHint" to safeHint,
                    "modeName" to mode.name,
                    "iconKey" to safeIconKey,
                    "customSkill" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = skillsCol.document(existingId)
                docPath = docRef.path
                val updates = mapOf(
                    "title" to safeTitle,
                    "description" to safeDescription,
                    "category" to safeCategory,
                    "promptTemplate" to safeTemplate,
                    "inputHint" to safeHint,
                    "modeName" to mode.name,
                    "iconKey" to safeIconKey,
                    "customSkill" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomSkill(skillId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills/$skillId"
        return try {
            val uid = requireUserId()
            require(skillId.isNotBlank()) { "Skill ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("skills").document(skillId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
