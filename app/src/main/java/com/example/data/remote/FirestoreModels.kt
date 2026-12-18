package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.AiMode
import com.example.domain.model.VoiceLanguage
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class UserPreferences(
    val selectedMode: AiMode = AiMode.NORMAL,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.BILINGUAL,
    val autoSpeakEnabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class UserAccountDoc(
    val userId: String = "",
    val displayName: String = "AIRA Explorer",
    val email: String? = null,
    val selectedMode: String = AiMode.NORMAL.name,
    val voiceLanguage: String = VoiceLanguage.BILINGUAL.name,
    val autoSpeakEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUserPreferences(): UserPreferences = UserPreferences(
        selectedMode = AiMode.fromName(selectedMode),
        voiceLanguage = VoiceLanguage.fromName(voiceLanguage),
        autoSpeakEnabled = autoSpeakEnabled
    )
}

@Keep
@IgnoreExtraProperties
data class ChatSessionItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val modeName: String = AiMode.NORMAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val updatedAtMillis: Long
        get() = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: System.currentTimeMillis()
}

@Keep
@IgnoreExtraProperties
data class ChatMessageItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "user",
    val content: String = "",
    val modeName: String = AiMode.NORMAL.name,
    val attachmentLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val timestampMillis: Long
        get() = createdAt?.toDate()?.time ?: System.currentTimeMillis()
}

@Keep
@IgnoreExtraProperties
data class AiraSkillItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "Custom",
    val promptTemplate: String = "",
    val inputHint: String = "",
    val modeName: String = AiMode.NORMAL.name,
    val iconKey: String = "auto_awesome",
    val customSkill: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

val PRESET_SKILLS: List<AiraSkillItem> = listOf(
    AiraSkillItem(
        id = "preset_translate",
        title = "Hindi <-> English Bridge",
        description = "Translate and adapt tone naturally between English, Hindi (Devanagari), and Hinglish.",
        category = "Bilingual",
        promptTemplate = "Translate and adapt the following text naturally between English and Hindi. Provide both the direct translation and a conversational version:\n\n{{input}}",
        inputHint = "Paste text in Hindi, Hinglish, or English…",
        modeName = AiMode.FRIENDLY.name,
        iconKey = "translate",
        customSkill = false
    ),
    AiraSkillItem(
        id = "preset_summarize",
        title = "Executive Brief",
        description = "Distill dense articles, notes, or transcripts into crisp bulleted takeaways.",
        category = "Productivity",
        promptTemplate = "Create an executive summary with 1-sentence core thesis, 4 key takeaways, and concrete next actions for:\n\n{{input}}",
        inputHint = "Paste meeting notes, article text, or topic…",
        modeName = AiMode.JARVIS.name,
        iconKey = "summarize",
        customSkill = false
    ),
    AiraSkillItem(
        id = "preset_code",
        title = "Kotlin & Code Architect",
        description = "Review snippets for bugs, performance bottlenecks, and idiomatic clean fixes.",
        category = "Coding",
        promptTemplate = "Analyze the following code or technical problem. Identify bugs, edge cases, complexity, and provide an improved solution:\n\n{{input}}",
        inputHint = "Paste code snippet or describe bug…",
        modeName = AiMode.DEVELOPER.name,
        iconKey = "code",
        customSkill = false
    ),
    AiraSkillItem(
        id = "preset_psychology",
        title = "First-Principles Deep Dive",
        description = "Break down complex science, math, or strategy concepts from ground truth.",
        category = "Learning",
        promptTemplate = "Explain this concept from first principles with clear mental models, an everyday analogy, and a quick self-check question:\n\n{{input}}",
        inputHint = "Enter a topic or question to master…",
        modeName = AiMode.GENIUS.name,
        iconKey = "psychology",
        customSkill = false
    ),
    AiraSkillItem(
        id = "preset_mail",
        title = "Smart Email & Reply Crafter",
        description = "Turn rough bullet points into polished, high-impact messages.",
        category = "Productivity",
        promptTemplate = "Draft a polished, clear message based on these rough notes. Provide a concise version and a warm detailed version:\n\n{{input}}",
        inputHint = "Who is it for and what key points should it cover?",
        modeName = AiMode.NORMAL.name,
        iconKey = "mail",
        customSkill = false
    ),
    AiraSkillItem(
        id = "preset_creative",
        title = "Voice Script & Hook Studio",
        description = "Generate crisp scripts, introductions, or Hindi/English social hooks.",
        category = "Creative",
        promptTemplate = "Write 3 compelling hooks and a structured 45-second script for the following idea:\n\n{{input}}",
        inputHint = "Describe your video, speech, or topic…",
        modeName = AiMode.FRIENDLY.name,
        iconKey = "auto_awesome",
        customSkill = false
    )
)
