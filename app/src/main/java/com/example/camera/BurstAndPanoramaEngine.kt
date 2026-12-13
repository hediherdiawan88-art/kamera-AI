package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import com.example.model.BurstCandidate
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

object BurstAndPanoramaEngine {

    private val faceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking()
            .build()
        FaceDetection.getClient(opts)
    }

    suspend fun evaluateBurstCandidates(frames: List<Bitmap>): List<BurstCandidate> =
        withContext(Dispatchers.Default) {
            frames.mapIndexed { index, bitmap ->
                val sharpness = estimateSharpness(bitmap)
                val faces = runCatching {
                    Tasks.await(faceDetector.process(InputImage.fromBitmap(bitmap, 0)))
                }.getOrDefault(emptyList())

                val eyesScore = if (faces.isEmpty()) 1f else {
                    faces.map { f ->
                        val l = f.leftEyeOpenProbability ?: 0.8f
                        val r = f.rightEyeOpenProbability ?: 0.8f
                        (l + r) * 0.5f
                    }.average().toFloat()
                }
                val smileScore = if (faces.isEmpty()) 0.5f else {
                    faces.map { it.smilingProbability ?: 0.3f }.average().toFloat()
                }
                val totalScore = sharpness * 0.45f + eyesScore * 0.35f + smileScore * 0.20f

                BurstCandidate(
                    id = index,
                    bitmap = bitmap,
                    score = totalScore,
                    eyesOpenScore = eyesScore,
                    smileScore = smileScore,
                    sharpnessScore = sharpness,
                    faceCount = faces.size
                )
            }.sortedByDescending { it.score }
        }

    suspend fun createGroupPhotoComposite(frames: List<Bitmap>): Bitmap? =
        withContext(Dispatchers.Default) {
            if (frames.isEmpty()) return@withContext null
            if (frames.size == 1) return@withContext frames.first()

            val candidates = evaluateBurstCandidates(frames)
            val baseBitmap = candidates.first().bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(baseBitmap)

            val baseFaces = runCatching {
                Tasks.await(faceDetector.process(InputImage.fromBitmap(baseBitmap, 0)))
            }.getOrDefault(emptyList())

            if (baseFaces.isEmpty()) return@withContext baseBitmap

            val otherFramesFaces = frames.map { bmp ->
                bmp to runCatching {
                    Tasks.await(faceDetector.process(InputImage.fromBitmap(bmp, 0)))
                }.getOrDefault(emptyList())
            }

            baseFaces.forEach { baseFace ->
                val baseScore = faceExpressionScore(baseFace)
                var bestFace: Face? = null
                var bestBitmap: Bitmap? = null
                var bestScore = baseScore

                for ((bmp, faces) in otherFramesFaces) {
                    val match = faces.minByOrNull { f ->
                        abs(f.boundingBox.centerX() - baseFace.boundingBox.centerX()) +
                            abs(f.boundingBox.centerY() - baseFace.boundingBox.centerY())
                    } ?: continue
                    val dist = abs(match.boundingBox.centerX() - baseFace.boundingBox.centerX())
                    if (dist < baseBitmap.width * 0.12f) {
                        val s = faceExpressionScore(match)
                        if (s > bestScore + 0.08f) {
                            bestScore = s
                            bestFace = match
                            bestBitmap = bmp
                        }
                    }
                }

                if (bestFace != null && bestBitmap != null) {
                    val pad = (baseFace.boundingBox.width() * 0.2f).toInt()
                    val dstRect = Rect(
                        (baseFace.boundingBox.left - pad).coerceAtLeast(0),
                        (baseFace.boundingBox.top - pad).coerceAtLeast(0),
                        (baseFace.boundingBox.right + pad).coerceAtMost(baseBitmap.width),
                        (baseFace.boundingBox.bottom + pad).coerceAtMost(baseBitmap.height)
                    )
                    val srcRect = Rect(
                        (bestFace.boundingBox.left - pad).coerceAtLeast(0),
                        (bestFace.boundingBox.top - pad).coerceAtLeast(0),
                        (bestFace.boundingBox.right + pad).coerceAtMost(bestBitmap.width),
                        (bestFace.boundingBox.bottom + pad).coerceAtMost(bestBitmap.height)
                    )
                    val cropW = dstRect.width().coerceAtLeast(1)
                    val cropH = dstRect.height().coerceAtLeast(1)
                    val patch = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
                    val patchCanvas = Canvas(patch)
                    patchCanvas.drawBitmap(bestBitmap, srcRect, Rect(0, 0, cropW, cropH), null)

                    val featherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                        shader = RadialGradient(
                            cropW / 2f,
                            cropH / 2f,
                            minOf(cropW, cropH) * 0.5f,
                            intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                            floatArrayOf(0f, 0.65f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    patchCanvas.drawRect(0f, 0f, cropW.toFloat(), cropH.toFloat(), featherPaint)
                    canvas.drawBitmap(patch, dstRect.left.toFloat(), dstRect.top.toFloat(), null)
                    patch.recycle()
                }
            }
            baseBitmap
        }

    suspend fun stitchPanorama(frames: List<Bitmap>): Bitmap? = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) return@withContext null
        if (frames.size == 1) return@withContext frames.first()

        val targetH = frames.first().height
        val stripStepRatio = 0.48f
        val frameW = frames.first().width
        val stepPx = (frameW * stripStepRatio).toInt().coerceAtLeast(1)
        val totalW = frameW + stepPx * (frames.size - 1)

        val result = Bitmap.createBitmap(totalW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val blendWidth = (frameW * 0.22f).coerceAtLeast(16f)

        frames.forEachIndexed { idx, frame ->
            val scaled = if (frame.height == targetH) frame else {
                Bitmap.createScaledBitmap(frame, frameW, targetH, true)
            }
            val xOffset = idx * stepPx
            if (idx == 0) {
                canvas.drawBitmap(scaled, 0f, 0f, null)
            } else {
                val layer = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                val lc = Canvas(layer)
                lc.drawBitmap(scaled, 0f, 0f, null)
                val maskPaint = Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(
                        0f, 0f, blendWidth, 0f,
                        intArrayOf(0x00000000, 0xFFFFFFFF.toInt()),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                lc.drawRect(0f, 0f, blendWidth, scaled.height.toFloat(), maskPaint)
                canvas.drawBitmap(layer, xOffset.toFloat(), 0f, null)
                layer.recycle()
            }
        }
        result
    }

    suspend fun stackNightFrames(frames: List<Bitmap>): Bitmap? = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) return@withContext null
        if (frames.size == 1) return@withContext frames.first()

        val w = frames.first().width
        val h = frames.first().height
        val count = frames.size
        val accumR = IntArray(w * h)
        val accumG = IntArray(w * h)
        val accumB = IntArray(w * h)
        val rowPixels = IntArray(w)

        frames.forEach { frame ->
            val bmp = if (frame.width == w && frame.height == h) frame else Bitmap.createScaledBitmap(frame, w, h, true)
            for (y in 0 until h) {
                bmp.getPixels(rowPixels, 0, w, 0, y, w, 1)
                val base = y * w
                for (x in 0 until w) {
                    val c = rowPixels[x]
                    accumR[base + x] += (c shr 16) and 0xFF
                    accumG[base + x] += (c shr 8) and 0xFF
                    accumB[base + x] += c and 0xFF
                }
            }
        }

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            // Mild shadow lift curve for night clarity
            val r = (((accumR[i].toFloat() / count) / 255f).let { Math.pow(it.toDouble(), 0.84) } * 255.0)
                .toInt().coerceIn(0, 255)
            val g = (((accumG[i].toFloat() / count) / 255f).let { Math.pow(it.toDouble(), 0.84) } * 255.0)
                .toInt().coerceIn(0, 255)
            val b = (((accumB[i].toFloat() / count) / 255f).let { Math.pow(it.toDouble(), 0.84) } * 255.0)
                .toInt().coerceIn(0, 255)
            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun faceExpressionScore(face: Face): Float {
        val eyes = ((face.leftEyeOpenProbability ?: 0.5f) + (face.rightEyeOpenProbability ?: 0.5f)) * 0.5f
        val smile = face.smilingProbability ?: 0.3f
        return eyes * 0.65f + smile * 0.35f
    }

    private fun estimateSharpness(bitmap: Bitmap): Float {
        val sample = Bitmap.createScaledBitmap(bitmap, 160, 120, true)
        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)
        sample.recycle()

        var edgeEnergy = 0L
        var count = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = pixels[y * w + x] and 0xFF
                val r = pixels[y * w + x + 1] and 0xFF
                val d = pixels[(y + 1) * w + x] and 0xFF
                edgeEnergy += abs(c - r) + abs(c - d)
                count++
            }
        }
        return if (count > 0) (edgeEnergy.toFloat() / count / 40f).coerceIn(0f, 1f) else 0.5f
    }
}
