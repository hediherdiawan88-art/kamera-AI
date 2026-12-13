package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.Log
import com.example.model.AiEditAction
import com.example.model.StudioBackgroundPreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

class GeminiEditorRepository(
    private val onDeviceAnalyzer: OnDeviceAiAnalyzer
) {

    private val imageEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun applyAiEdit(
        sourceBitmap: Bitmap,
        action: AiEditAction,
        customDetail: String = "",
        brushStrokesNormalized: List<List<Pair<Float, Float>>> = emptyList()
    ): Result<Bitmap> {
        return try {
            val preparedInput = prepareInputForCloud(sourceBitmap, brushStrokesNormalized)
            val fullPrompt = buildString {
                append(action.promptInstruction)
                if (brushStrokesNormalized.isNotEmpty()) {
                    append(" The magenta brush highlight indicates the exact target area to modify; remove the magenta mark completely in the final image.")
                }
                if (customDetail.isNotBlank()) {
                    append(" Specific user instruction: ")
                    append(customDetail.trim())
                }
                append(" Preserve original photo realism, lighting consistency, and subject identity.")
            }

            val edited = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                val response = imageEditModel.generateContent(
                    content {
                        image(preparedInput)
                        text(fullPrompt)
                    }
                )
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }

            if (edited != null) {
                Result.success(edited)
            } else {
                Result.failure(IllegalStateException("Gemini tidak mengembalikan gambar hasil."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini image edit timed out", e)
            Result.failure(IllegalStateException("Waktu pemrosesan habis. Coba lagi."))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Gemini quota exceeded", e)
            Result.failure(IllegalStateException("Kuota AI tercapai. Coba lagi nanti."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini image edit failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memproses AI."))
        }
    }

    suspend fun applyBackgroundStudio(
        sourceBitmap: Bitmap,
        preset: StudioBackgroundPreset,
        customPrompt: String = ""
    ): Result<Bitmap> {
        if (preset == StudioBackgroundPreset.TRANSPARENT_PNG) {
            return try {
                val transparent = onDeviceAnalyzer.removeBackgroundTransparent(sourceBitmap)
                Result.success(transparent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "On-device transparent background failed", e)
                Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memisahkan latar."))
            }
        }

        val bgDesc = if (preset == StudioBackgroundPreset.CUSTOM) {
            customPrompt.ifBlank { "a clean minimalist studio backdrop" }
        } else {
            preset.promptDescription ?: "a professional studio backdrop"
        }

        return applyAiEdit(
            sourceBitmap = sourceBitmap,
            action = AiEditAction.REPLACE_BG,
            customDetail = "Replace the background with $bgDesc. Match edge lighting, shadows, and natural depth of field on the subject."
        )
    }

    private fun prepareInputForCloud(
        source: Bitmap,
        strokes: List<List<Pair<Float, Float>>>
    ): Bitmap {
        // Keep payload well under 20MB (max 1536px longest edge)
        val longest = maxOf(source.width, source.height)
        val scaled = if (longest > 1536) {
            val scale = 1536f / longest
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }

        if (strokes.isEmpty()) return scaled

        val annotated = scaled.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(annotated)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAAFF00AA.toInt()
            style = Paint.Style.STROKE
            strokeWidth = (maxOf(annotated.width, annotated.height) * 0.032f).coerceAtLeast(14f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.size >= 2) {
                val path = Path()
                path.moveTo(stroke.first().first * annotated.width, stroke.first().second * annotated.height)
                for (i in 1 until stroke.size) {
                    path.lineTo(stroke[i].first * annotated.width, stroke[i].second * annotated.height)
                }
                canvas.drawPath(path, paint)
            }
        }
        return annotated
    }

    companion object {
        private const val TAG = "GeminiEditorRepo"
        private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
    }
}
