package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.media.Image
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.AiSceneType
import com.example.model.DetectedBarcodeInfo
import com.example.model.DetectedFaceInfo
import com.example.model.ThermalStateLevel
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

data class FrameAiResult(
    val sceneType: AiSceneType = AiSceneType.NONE,
    val faces: List<DetectedFaceInfo> = emptyList(),
    val barcodes: List<DetectedBarcodeInfo> = emptyList(),
    val histogram: FloatArray = FloatArray(0),
    val averageLuma: Float = 0.5f
)

class OnDeviceAiAnalyzer(
    private val onResult: (FrameAiResult) -> Unit
) : ImageAnalysis.Analyzer {

    @Volatile
    var qrModeActive: Boolean = false

    @Volatile
    var histogramActive: Boolean = false

    @Volatile
    var thermalState: ThermalStateLevel = ThermalStateLevel.NORMAL

    @Volatile
    var isFrontCamera: Boolean = false

    private val lastAnalyzedMs = AtomicLong(0L)

    private val faceDetector by lazy {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking()
            .build()
        FaceDetection.getClient(opts)
    }

    private val barcodeScanner by lazy {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(opts)
    }

    private val imageLabeler by lazy {
        val opts = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
        ImageLabeling.getClient(opts)
    }

    private val selfieSegmenter by lazy {
        val opts = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(opts)
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val now = System.currentTimeMillis()
        val minIntervalMs = when (thermalState) {
            ThermalStateLevel.HOT -> 900L
            ThermalStateLevel.WARMING -> 450L
            ThermalStateLevel.NORMAL -> if (qrModeActive) 120L else 220L
        }

        if (now - lastAnalyzedMs.get() < minIntervalMs) {
            imageProxy.close()
            return
        }
        lastAnalyzedMs.set(now)

        val rotation = imageProxy.imageInfo.rotationDegrees
        val (histogram, avgLuma) = computeLumaStats(mediaImage, computeHistogram = histogramActive)

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        val rotatedWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val rotatedHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

        try {
            val faces = if (thermalState != ThermalStateLevel.HOT) {
                runCatching {
                    Tasks.await(faceDetector.process(inputImage)).map { face ->
                        val box = face.boundingBox
                        val left = (box.left.toFloat() / rotatedWidth).coerceIn(0f, 1f)
                        val right = (box.right.toFloat() / rotatedWidth).coerceIn(0f, 1f)
                        val top = (box.top.toFloat() / rotatedHeight).coerceIn(0f, 1f)
                        val bottom = (box.bottom.toFloat() / rotatedHeight).coerceIn(0f, 1f)
                        val normalized = if (isFrontCamera) {
                            RectF(1f - right, top, 1f - left, bottom)
                        } else {
                            RectF(left, top, right, bottom)
                        }
                        DetectedFaceInfo(
                            trackingId = face.trackingId,
                            boundingBoxNormalized = normalized,
                            smilingProbability = face.smilingProbability ?: 0f,
                            leftEyeOpenProbability = face.leftEyeOpenProbability ?: 1f,
                            rightEyeOpenProbability = face.rightEyeOpenProbability ?: 1f,
                            headEulerY = face.headEulerAngleY
                        )
                    }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val barcodes = if (qrModeActive || thermalState == ThermalStateLevel.NORMAL) {
                runCatching {
                    Tasks.await(barcodeScanner.process(inputImage)).mapNotNull { code ->
                        val raw = code.rawValue ?: return@mapNotNull null
                        val box = code.boundingBox
                        val rect = if (box != null) {
                            RectF(
                                (box.left.toFloat() / rotatedWidth).coerceIn(0f, 1f),
                                (box.top.toFloat() / rotatedHeight).coerceIn(0f, 1f),
                                (box.right.toFloat() / rotatedWidth).coerceIn(0f, 1f),
                                (box.bottom.toFloat() / rotatedHeight).coerceIn(0f, 1f)
                            )
                        } else {
                            RectF(0.25f, 0.25f, 0.75f, 0.75f)
                        }
                        DetectedBarcodeInfo(
                            rawValue = raw,
                            displayValue = code.displayValue ?: raw,
                            isUrl = code.valueType == Barcode.TYPE_URL || raw.startsWith("http", ignoreCase = true),
                            boundingBoxNormalized = rect
                        )
                    }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val scene = if (avgLuma < 0.16f) {
                AiSceneType.NIGHT
            } else if (faces.isNotEmpty()) {
                AiSceneType.PERSON
            } else if (thermalState == ThermalStateLevel.NORMAL) {
                runCatching {
                    val labels = Tasks.await(imageLabeler.process(inputImage))
                    mapLabelsToScene(labels.map { it.text.lowercase() })
                }.getOrDefault(AiSceneType.NONE)
            } else {
                AiSceneType.NONE
            }

            onResult(
                FrameAiResult(
                    sceneType = scene,
                    faces = faces,
                    barcodes = barcodes,
                    histogram = histogram,
                    averageLuma = avgLuma
                )
            )
        } finally {
            imageProxy.close()
        }
    }

    private fun computeLumaStats(image: Image, computeHistogram: Boolean): Pair<FloatArray, Float> {
        val yPlane = image.planes[0]
        val buffer: ByteBuffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val width = image.width
        val height = image.height
        val bins = if (computeHistogram) IntArray(48) else IntArray(0)
        var sum = 0L
        var count = 0

        val step = 8
        for (y in 0 until height step step) {
            val rowOffset = y * rowStride
            for (x in 0 until width step step) {
                val idx = rowOffset + x
                if (idx < buffer.limit()) {
                    val luma = buffer.get(idx).toInt() and 0xFF
                    sum += luma
                    count++
                    if (computeHistogram) {
                        val binIdx = ((luma * 47) / 255).coerceIn(0, 47)
                        bins[binIdx]++
                    }
                }
            }
        }
        val avg = if (count > 0) (sum.toFloat() / count) / 255f else 0.5f
        val hist = if (computeHistogram && count > 0) {
            val maxBin = (bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
            FloatArray(bins.size) { i -> (bins[i] / maxBin).coerceIn(0f, 1f) }
        } else {
            FloatArray(0)
        }
        return hist to avg
    }

    private fun mapLabelsToScene(labels: List<String>): AiSceneType {
        for (label in labels) {
            when {
                label.contains("food") || label.contains("dish") || label.contains("meal") ||
                    label.contains("cuisine") || label.contains("fruit") || label.contains("coffee") ->
                    return AiSceneType.FOOD
                label.contains("dog") || label.contains("cat") || label.contains("bird") ||
                    label.contains("animal") || label.contains("pet") ->
                    return AiSceneType.ANIMAL
                label.contains("plant") || label.contains("flower") || label.contains("leaf") ||
                    label.contains("tree") || label.contains("garden") ->
                    return AiSceneType.PLANT
                label.contains("building") || label.contains("architecture") || label.contains("house") ||
                    label.contains("skyscraper") || label.contains("city") ->
                    return AiSceneType.BUILDING
                label.contains("paper") || label.contains("document") || label.contains("book") ||
                    label.contains("text") || label.contains("receipt") ->
                    return AiSceneType.DOCUMENT
                label.contains("sky") || label.contains("mountain") || label.contains("beach") ||
                    label.contains("landscape") || label.contains("nature") ->
                    return AiSceneType.LANDSCAPE
                label.contains("night") || label.contains("dark") || label.contains("neon") ->
                    return AiSceneType.NIGHT
                label.contains("person") || label.contains("face") || label.contains("smile") ->
                    return AiSceneType.PERSON
            }
        }
        return AiSceneType.NONE
    }

    suspend fun removeBackgroundTransparent(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val input = InputImage.fromBitmap(source, 0)
        val mask = Tasks.await(selfieSegmenter.process(input))
        val maskBuffer = mask.buffer
        val maskW = mask.width
        val maskH = mask.height
        maskBuffer.rewind()

        val alphaPixels = IntArray(maskW * maskH)
        for (i in 0 until maskW * maskH) {
            val fgConfidence = maskBuffer.float
            val alpha = ((fgConfidence - 0.35f) / 0.45f).coerceIn(0f, 1f)
            alphaPixels[i] = Color.argb((alpha * 255).toInt(), 255, 255, 255)
        }
        val maskBitmap = Bitmap.createBitmap(alphaPixels, maskW, maskH, Bitmap.Config.ARGB_8888)
        val scaledMask = Bitmap.createScaledBitmap(maskBitmap, source.width, source.height, true)
        if (scaledMask != maskBitmap) maskBitmap.recycle()

        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(source, 0f, 0f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawBitmap(scaledMask, 0f, 0f, paint)
        scaledMask.recycle()
        result
    }

    suspend fun enhanceDocumentBitmap(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply {
            setSaturation(0.25f)
            val contrast = 1.42f
            val translate = (-0.5f * contrast + 0.5f) * 255f + 16f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        out
    }

    fun release() {
        runCatching { faceDetector.close() }
        runCatching { barcodeScanner.close() }
        runCatching { imageLabeler.close() }
        runCatching { selfieSegmenter.close() }
    }
}
