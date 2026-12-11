package com.example.assistant

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ChatPersonality
import com.example.data.model.StudioMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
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
import org.json.JSONObject

private const val TAG = "GeminiAssistant"
private const val PRIMARY_TIMEOUT_MS = 30_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L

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
)

data class VideoSceneSpec(
    val sceneNumber: Int,
    val visualPrompt: String,
    val caption: String,
    val narrationLine: String
)

data class VideoStoryboard(
    val title: String,
    val summary: String,
    val scenes: List<VideoSceneSpec>
)

class GeminiAssistantClient {

    private val assistantSystemInstruction = content {
        text(
            """
            You are Dark GPT, an advanced, warm, multilingual AI assistant inside an Android AI Studio app.
            - Fluently understand and reply in English, Nepali (Devanagari & Romanized Nepali), Hindi (Devanagari & Hinglish), Japanese, and any other language the user writes.
            - Respect the requested AI personality and studio mode (Chat, Code, Game Creator, Document Tools, Video Director, Idea Spark).
            - Never invent device-control actions or pretend a file/API ran when it did not.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = assistantSystemInstruction
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val storyboardSchema = Schema.obj(
        mapOf(
            "title" to Schema.string("Short cinematic title under 6 words"),
            "summary" to Schema.string("One-sentence summary of the video story"),
            "scenes" to Schema.array(
                Schema.obj(
                    mapOf(
                        "sceneNumber" to Schema.integer("1-based scene index"),
                        "visualPrompt" to Schema.string("Detailed visual image generation prompt describing subject, lighting, camera angle, and style"),
                        "caption" to Schema.string("Short on-screen subtitle under 10 words"),
                        "narrationLine" to Schema.string("Spoken voiceover line for this scene")
                    )
                )
            )
        )
    )

    private val storyboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = storyboardSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamAssistantReply(
        userPrompt: String,
        mode: StudioMode,
        personality: ChatPersonality,
        preferredLanguageLabel: String,
        historyPairs: List<Pair<Boolean, String>>,
        attachedImage: Bitmap? = null,
        attachedDocName: String? = null,
        attachedDocMime: String? = null,
        attachedDocBytes: ByteArray? = null
    ): Flow<String> = flow {
        val modeDirective = when (mode) {
            StudioMode.CODE -> "Mode: CODE HELPER. Provide clean, working code and brief explanation."
            StudioMode.GAMES -> "Mode: GAME CREATOR. Help design concepts, characters, maps, or interactive games."
            StudioMode.IDEAS -> "Mode: IDEA SPARK. Give vivid, actionable ideas."
            StudioMode.IMAGE -> "Mode: PHOTO PROMPT COACH."
            StudioMode.VIDEO -> "Mode: VIDEO DIRECTOR."
            StudioMode.DOCS -> "Mode: DOCUMENT ASSISTANT."
            StudioMode.VOICE -> "Mode: VOICE CONVERSATION. Keep replies concise and natural for spoken TTS."
            StudioMode.CHAT -> "Mode: GENERAL ASSISTANT."
        }

        val chatHistory = historyPairs.takeLast(8).map { (isUser, text) ->
            content(if (isUser) "user" else "model") { text(text) }
        }

        val promptHeader =
            "[${personality.systemDirective} | $modeDirective | Language preference: $preferredLanguageLabel]"

        val finalBuffer = runWithFallback { model ->
            val accumulated = StringBuilder()
            if (attachedImage != null || attachedDocBytes != null) {
                val multimodalContent = content("user") {
                    if (attachedImage != null) {
                        image(attachedImage)
                    }
                    if (attachedDocBytes != null && attachedDocMime != null) {
                        if (attachedDocMime == "application/pdf") {
                            inlineData(attachedDocBytes, "application/pdf")
                        } else {
                            val textContent = attachedDocBytes.toString(Charsets.UTF_8).take(24_000)
                            text("Attached document (${attachedDocName ?: "file"}):\n$textContent")
                        }
                    }
                    text("$promptHeader\n$userPrompt")
                }
                model.generateContentStream(multimodalContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            } else {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream("$promptHeader\n$userPrompt").collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        }

        if (finalBuffer.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
    }

    suspend fun generateCodeAssistantOutput(
        language: String,
        actionLabel: String,
        userPrompt: String
    ): String {
        val directive = """
            You are Dark GPT Code Studio.
            Target language/stack: $language
            Task: $actionLabel
            Requirements:
            - Output clean, production-ready code inside fenced code blocks (e.g., ```html or ```kotlin or ```python) followed by a concise setup/debug note.
            - If generating a website or HTML starter, include complete self-contained HTML + CSS + JavaScript in a single runnable block.
            User request:
            $userPrompt
        """.trimIndent()

        return runSingleTurn(directive)
    }

    suspend fun generatePlayableHtmlGame(userPrompt: String): String {
        val directive = """
            Build a COMPLETE, fun, playable single-file HTML5 Canvas/CSS/JavaScript game for mobile touch & desktop.
            Requirements:
            - Output ONLY raw valid HTML starting with <!DOCTYPE html> and ending with </html> (no markdown fences).
            - Use a dark obsidian & neon purple aesthetic (#05040A background, #B968FF neon purple, #64DFDF cyan).
            - Include touch/tap/drag or on-screen arcade buttons sized cleanly for Android phones, score counter, start screen, and game-over restart button.
            - Zero external CDNs, scripts, or images (100% self-contained offline HTML).
            Game idea: $userPrompt
        """.trimIndent()

        val raw = runSingleTurn(directive)
        return raw
            .removePrefix("```html")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    suspend fun generateGameDesignOutput(
        category: String,
        userPrompt: String
    ): String {
        val directive = """
            You are Dark GPT Game Architect.
            Category: $category (Concepts, 2D/3D Architecture, Characters & Maps, or Game UI Systems).
            Provide a rich, structured, actionable blueprint ready for Unity, Godot, or Android Compose/HTML5.
            Request: $userPrompt
        """.trimIndent()
        return runSingleTurn(directive)
    }

    suspend fun runDocumentTool(
        toolTitle: String,
        targetLanguage: String,
        userPrompt: String,
        docBytes: ByteArray? = null,
        docMime: String? = null,
        docName: String? = null
    ): String {
        return runWithFallback { model ->
            val req = content("user") {
                if (docBytes != null && docMime != null) {
                    if (docMime == "application/pdf") {
                        inlineData(docBytes, "application/pdf")
                    } else {
                        text("Document (${docName ?: "file"}):\n${docBytes.toString(Charsets.UTF_8).take(28_000)}")
                    }
                }
                text(
                    """
                    Tool: $toolTitle
                    Output language: $targetLanguage
                    Instructions / User Input:
                    $userPrompt
                    Format cleanly with clear headings and bullet points.
                    """.trimIndent()
                )
            }
            val buffer = StringBuilder()
            model.generateContentStream(req).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim().also {
                if (it.isBlank()) throw IllegalStateException("No response generated.")
            }
        }
    }

    suspend fun generateVideoDirectorHelper(
        helperType: String,
        userPrompt: String
    ): String {
        val directive = """
            You are Dark GPT Video Director.
            Task: $helperType (Video Script, AI Subtitles SRT, Editing & Pacing Plan, or Viral Short-Form Video Ideas).
            Topic / Prompt: $userPrompt
            Return clear, practical, copy-ready output.
        """.trimIndent()
        return runSingleTurn(directive)
    }

    suspend fun generateVideoStoryboard(
        userPrompt: String,
        sceneCount: Int
    ): VideoStoryboard {
        val count = sceneCount.coerceIn(2, 4)
        val prompt = """
            Create a cohesive $count-scene cinematic storyboard for an AI video based on this prompt:
            "$userPrompt"
            Maintain consistent characters, color palette, and cinematic lighting across scenes.
            Match narrationLine and caption to the prompt's language.
        """.trimIndent()

        val responseText = withTimeout(PRIMARY_TIMEOUT_MS) {
            storyboardModel.generateContent(prompt).text.orEmpty()
        }
        if (responseText.isBlank()) {
            throw IllegalStateException("Storyboard generator returned empty JSON.")
        }

        val root = JSONObject(responseText)
        val title = root.optString("title").ifBlank { userPrompt.take(40) }
        val summary = root.optString("summary").ifBlank { userPrompt }
        val scenesArray = root.optJSONArray("scenes")
            ?: throw IllegalStateException("Storyboard JSON missing scenes array.")

        val scenes = buildList {
            for (i in 0 until scenesArray.length()) {
                val obj = scenesArray.optJSONObject(i) ?: continue
                add(
                    VideoSceneSpec(
                        sceneNumber = obj.optInt("sceneNumber", i + 1),
                        visualPrompt = obj.optString("visualPrompt").ifBlank { userPrompt },
                        caption = obj.optString("caption").ifBlank { "Scene ${i + 1}" },
                        narrationLine = obj.optString("narrationLine").ifBlank { userPrompt }
                    )
                )
            }
        }

        if (scenes.isEmpty()) {
            throw IllegalStateException("No scenes were generated for the video storyboard.")
        }
        return VideoStoryboard(
            title = title,
            summary = summary,
            scenes = scenes.take(count)
        )
    }

    private suspend fun runSingleTurn(prompt: String): String {
        val response = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim()
        }
        if (response.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return response
    }
}
