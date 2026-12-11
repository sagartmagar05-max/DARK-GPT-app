package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioMode(val label: String) {
    CHAT("Ask Anything"),
    IMAGE("Generate Image"),
    VIDEO("Create Video"),
    GAMES("Game Creator"),
    CODE("Code Helper"),
    IDEAS("Get Ideas"),
    DOCS("Document Tools"),
    VOICE("Voice Studio");

    companion object {
        fun fromRaw(raw: String?): StudioMode =
            entries.firstOrNull { it.name == raw } ?: CHAT
    }
}

enum class CreationType(val label: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    GAME("Game"),
    CODE("Code"),
    DOC("Document");

    companion object {
        fun fromRaw(raw: String?): CreationType =
            entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class ChatPersonality(val label: String, val tagline: String, val systemDirective: String) {
    DARK_ASSISTANT(
        "Dark GPT",
        "Sharp, futuristic & balanced",
        "You are Dark GPT: fast, articulate, futuristic, helpful, and concise."
    ),
    FRIENDLY_GIRL(
        "Nova (Warm)",
        "Friendly, warm & conversational",
        "You are Nova, a warm, upbeat, supportive female AI companion who speaks naturally."
    ),
    SENIOR_DEV(
        "Code Architect",
        "Clean engineering & debugging",
        "You are a Principal Software Engineer. Prioritize production-grade, well-structured, secure code."
    ),
    STUDY_TUTOR(
        "Study Mentor",
        "Step-by-step teaching & notes",
        "You are a patient Study Mentor. Explain concepts step-by-step with clear examples and key takeaways."
    ),
    FILM_DIRECTOR(
        "Film Director",
        "Cinematic scripts & visuals",
        "You are a Visionary Film Director. Think in camera angles, lighting, pacing, and dramatic storytelling."
    );

    companion object {
        fun fromRaw(raw: String?): ChatPersonality =
            entries.firstOrNull { it.name == raw } ?: DARK_ASSISTANT
    }
}

enum class ImageStylePreset(val label: String, val promptSuffix: String) {
    NONE("Auto", ""),
    REALISTIC("Realistic", "photorealistic, 8k ultra detailed DSLR photography, natural lighting"),
    ANIME("Anime", "high-detail anime illustration, vibrant cel shading, studio art"),
    THREE_D("3D Render", "3D octane render, volumetric neon lighting, Unreal Engine 5 quality"),
    CINEMATIC("Cinematic", "cinematic film still, anamorphic lens, dramatic lighting, moody atmosphere")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val photoUrl: String? = null,
    val preferredLanguage: String = "ENGLISH",
    val voiceGender: String = "FEMALE",
    val personality: String = "DARK_ASSISTANT",
    val ttsEnabled: Boolean = true,
    val plan: String = "FREE",
    val dailyRequestsUsed: Long = 0L,
    val lastUsageDate: String = "",
    val totalRequests: Long = 0L,
    val banned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "USER",
    val text: String = "",
    val mode: String = "CHAT",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isFromUser: Boolean
        get() = role == "USER"
}

@Keep
@IgnoreExtraProperties
data class ConversationSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val lastMessagePreview: String = "",
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiCreation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mediaType: String = "IMAGE",
    val prompt: String = "",
    val title: String = "",
    val aspectRatio: String = "1:1",
    val localFileName: String = "",
    val sceneCount: Long = 1L,
    val scriptSummary: String? = null,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeatureConfig(
    @DocumentId val id: String = "",
    val imageGenEnabled: Boolean = true,
    val videoGenEnabled: Boolean = true,
    val codeHelperEnabled: Boolean = true,
    val gameCreatorEnabled: Boolean = true,
    val docToolsEnabled: Boolean = true,
    val freeDailyLimit: Long = 25L,
    val proDailyLimit: Long = 500L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val feature: String = "",
    val severity: String = "ERROR",
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
