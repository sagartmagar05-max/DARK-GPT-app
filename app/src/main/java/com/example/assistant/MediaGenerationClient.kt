package com.example.assistant

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ImageStylePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val MEDIA_TAG = "MediaGenClient"
private const val IMAGE_TIMEOUT_MS = 60_000L

enum class StudioAspectRatio(val label: String, val ratioKey: String) {
    SQUARE("1:1 Square", "1:1"),
    LANDSCAPE("16:9 Wide", "16:9"),
    PORTRAIT("9:16 Reel", "9:16"),
    CLASSIC("4:3 Classic", "4:3"),
    POSTER("3:4 Poster", "3:4")
}

class MediaGenerationClient {

    private fun buildImageModel(aspectRatioKey: String): GenerativeModel {
        val sdkAspect = when (aspectRatioKey) {
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> null
        }
        val config = if (sdkAspect == null) {
            generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        } else {
            generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(sdkAspect)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
    }

    suspend fun generateImage(
        prompt: String,
        style: ImageStylePreset = ImageStylePreset.NONE,
        aspectRatioKey: String = "1:1"
    ): Bitmap {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotBlank()) { "Please enter an image prompt first." }
        val finalPrompt = if (style.promptSuffix.isNotBlank()) {
            "$cleanPrompt, ${style.promptSuffix}"
        } else {
            cleanPrompt
        }

        return try {
            withTimeout(IMAGE_TIMEOUT_MS) {
                val model = buildImageModel(aspectRatioKey)
                val response = model.generateContent(finalPrompt)
                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                imagePart?.image
                    ?: throw IllegalStateException("No image was returned by gemini-nano-banana-2.1.")
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("Image generation timed out after 60 seconds.", e)
        } catch (e: QuotaExceededException) {
            throw IllegalStateException("Image generation quota exceeded. Please try again shortly.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(MEDIA_TAG, "generateImage failed", e)
            throw e
        }
    }

    suspend fun editImage(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspectRatioKey: String = "1:1"
    ): Bitmap {
        val cleanInstruction = editInstruction.trim()
        require(cleanInstruction.isNotBlank()) { "Please describe how to edit this photo." }

        return try {
            withTimeout(IMAGE_TIMEOUT_MS) {
                val model = buildImageModel(aspectRatioKey)
                val response = model.generateContent(
                    content {
                        image(inputBitmap)
                        text(cleanInstruction)
                    }
                )
                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                imagePart?.image
                    ?: throw IllegalStateException("No edited image was returned by the model.")
            }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("Image editing timed out after 60 seconds.", e)
        } catch (e: QuotaExceededException) {
            throw IllegalStateException("Image editing quota exceeded. Please try again shortly.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(MEDIA_TAG, "editImage failed", e)
            throw e
        }
    }

    suspend fun removeBackground(inputBitmap: Bitmap, aspectRatioKey: String = "1:1"): Bitmap {
        return editImage(
            inputBitmap = inputBitmap,
            editInstruction = "Isolate the main foreground subject accurately and remove the entire background, placing the crisp subject on a clean, pure solid white cutout backdrop with no clutter or shadows.",
            aspectRatioKey = aspectRatioKey
        )
    }

    suspend fun enhanceImage(inputBitmap: Bitmap, aspectRatioKey: String = "1:1"): Bitmap {
        return editImage(
            inputBitmap = inputBitmap,
            editInstruction = "Enhance image resolution, sharpness, dynamic lighting, and vivid color clarity while keeping every subject detail faithful to the original photo.",
            aspectRatioKey = aspectRatioKey
        )
    }

    suspend fun generateVideoSceneFrames(
        scenes: List<VideoSceneSpec>,
        aspectRatioKey: String,
        referenceBitmap: Bitmap? = null,
        onSceneCompleted: (completedCount: Int, totalCount: Int) -> Unit
    ): List<Bitmap> {
        val total = scenes.size
        val frames = ArrayList<Bitmap>(total)
        scenes.forEachIndexed { index, scene ->
            val styledPrompt = "${scene.visualPrompt}. Cinematic film frame, high detail, consistent character & lighting."
            val frame = if (referenceBitmap != null) {
                editImage(
                    inputBitmap = referenceBitmap,
                    editInstruction = "Animate this reference image into Scene ${index + 1} of $total: $styledPrompt. Preserve subject identity while introducing dynamic cinematic motion and camera framing.",
                    aspectRatioKey = aspectRatioKey
                )
            } else {
                generateImage(
                    prompt = styledPrompt,
                    style = ImageStylePreset.CINEMATIC,
                    aspectRatioKey = aspectRatioKey
                )
            }
            frames.add(frame)
            onSceneCompleted(index + 1, total)
        }
        return frames
    }
}
