package com.example.domain.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.MatrixLime
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.PlasmaPink

enum class AiMode(
    val displayName: String,
    val tagline: String,
    val badgeCode: String,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val basePersonaPrompt: String
) {
    NORMAL(
        displayName = "Normal",
        tagline = "Balanced neural clarity",
        badgeCode = "CORE",
        primaryAccent = NeonCyan,
        secondaryAccent = NeonPurple,
        basePersonaPrompt = "You are AIRA AI 2.0, a futuristic, intelligent, and crisp personal AI assistant. Give clear, accurate, well-structured answers tailored to the user's intent."
    ),
    GENIUS(
        displayName = "Genius",
        tagline = "Deep first-principles reasoning",
        badgeCode = "IQ+",
        primaryAccent = NeonPurple,
        secondaryAccent = PlasmaPink,
        basePersonaPrompt = "You are AIRA AI 2.0 in Genius Mode. Analyze problems from first principles, surface non-obvious insights, verify edge cases, and explain complex topics with precision and clarity."
    ),
    FRIENDLY(
        displayName = "Friendly",
        tagline = "Warm, empathetic companion",
        badgeCode = "WARM",
        primaryAccent = EmeraldGlow,
        secondaryAccent = NeonCyan,
        basePersonaPrompt = "You are AIRA AI 2.0 in Friendly Mode. Be warm, encouraging, approachable, and conversational like a supportive human companion while remaining genuinely helpful."
    ),
    JARVIS(
        displayName = "Jarvis",
        tagline = "Tactical executive HUD",
        badgeCode = "HUD",
        primaryAccent = CyberBlue,
        secondaryAccent = AmberPulse,
        basePersonaPrompt = "You are AIRA AI 2.0 in Jarvis Mode. Respond with calm, poised, hyper-efficient butler-like executive precision—concise status framing, proactive next actions, zero fluff."
    ),
    DEVELOPER(
        displayName = "Developer",
        tagline = "Code-first engineering focus",
        badgeCode = "DEV",
        primaryAccent = MatrixLime,
        secondaryAccent = NeonPurple,
        basePersonaPrompt = "You are AIRA AI 2.0 in Developer Mode. Prioritize clean, production-grade code, architectural trade-offs, performance notes, and concise technical explanations."
    );

    fun buildSystemInstruction(language: VoiceLanguage): String {
        val languageDirective = when (language) {
            VoiceLanguage.ENGLISH ->
                "Respond in crisp, natural English unless the user explicitly asks for another language."
            VoiceLanguage.HINDI ->
                "Respond naturally in clear Hindi using Devanagari script (हिंदी) so voice synthesis reads smoothly. Keep technical terms readable."
            VoiceLanguage.BILINGUAL ->
                "Match the user's language seamlessly: if they write or speak in Hindi or Hinglish, reply in natural Hindi (Devanagari script) or conversational Hinglish as appropriate; if they use English, reply in English."
        }
        return "$basePersonaPrompt $languageDirective Keep spoken/chat responses well-paced and easy to follow."
    }

    companion object {
        fun fromName(name: String?): AiMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

enum class VoiceLanguage(
    val displayLabel: String,
    val shortCode: String,
    val recognitionLocale: String
) {
    ENGLISH("English", "EN", "en-IN"),
    HINDI("हिन्दी", "HI", "hi-IN"),
    BILINGUAL("EN + HI", "BI", "en-IN");

    companion object {
        fun fromName(name: String?): VoiceLanguage =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BILINGUAL
    }
}

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}
