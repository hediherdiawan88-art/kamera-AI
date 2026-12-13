package com.example.model

import android.graphics.Bitmap
import android.graphics.RectF
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.util.Range
import androidx.camera.video.Quality

enum class PrimaryMode(val label: String) {
    PHOTO("Foto"),
    VIDEO("Video"),
    PORTRAIT("Potret"),
    NIGHT("Malam"),
    PRO("Pro"),
    MORE("Lainnya")
}

enum class SubMode(val label: String) {
    NONE(""),
    PANORAMA("Panorama"),
    MACRO("Makro"),
    QR_DOC("QR & Dok"),
    SLOW_MOTION("Slow-Mo"),
    SUPER_SLOW_MOTION("Super Slow"),
    TIME_LAPSE("Time Lapse"),
    HYPERLAPSE("Hyperlapse"),
    CINEMATIC_VIDEO("Sinematik"),
    PORTRAIT_VIDEO("Video Potret"),
    DUAL_CAMERA("Kamera Ganda"),
    DIRECTORS_VIEW("Director")
}

enum class AspectRatioOption(val label: String, val ratioValue: Float?) {
    RATIO_4_3("4:3", 3f / 4f),
    RATIO_16_9("16:9", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    FULL("Full", null)
}

enum class FlashModeOption {
    OFF,
    AUTO,
    ON,
    TORCH
}

enum class GridMode {
    NONE,
    THIRDS,
    GOLDEN,
    DIAGONAL
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "0"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s")
}

enum class WhiteBalanceMode(val label: String, val awbMode: Int) {
    AUTO("AWB", CameraCharacteristics.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("5500K", CameraCharacteristics.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("6500K", CameraCharacteristics.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    TUNGSTEN("3200K", CameraCharacteristics.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("4200K", CameraCharacteristics.CONTROL_AWB_MODE_FLUORESCENT)
}

data class ProSettings(
    val autoIso: Boolean = true,
    val iso: Int = 200,
    val autoShutter: Boolean = true,
    val shutterNs: Long = 16_666_666L, // 1/60s
    val whiteBalance: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val manualWarmthOffset: Float = 0f, // -1f..1f fine WB tint
    val autoFocus: Boolean = true,
    val focusDistance: Float = 0f, // 0f infinity .. minFocusDist
    val rawEnabled: Boolean = false,
    val histogramEnabled: Boolean = true
)

enum class VideoResolutionOption(val label: String, val quality: Quality) {
    HD_720("720p", Quality.HD),
    FHD_1080("1080p", Quality.FHD),
    QHD_2K("2K", Quality.UHD), // Mapped dynamically if 2K/UHD supported
    UHD_4K("4K", Quality.UHD)
}

data class VideoSettings(
    val resolution: VideoResolutionOption = VideoResolutionOption.FHD_1080,
    val fps: Int = 30,
    val stabilization: Boolean = true,
    val horizontalLock: Boolean = false,
    val audioZoom: Boolean = false,
    val windNoiseReduction: Boolean = false,
    val timeLapseIntervalMultiplier: Int = 10 // 10x speed default
)

data class ZoomPreset(
    val label: String,
    val ratio: Float
)

data class DeviceCapabilities(
    val hasBackCamera: Boolean = true,
    val hasFrontCamera: Boolean = false,
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val zoomPresets: List<ZoomPreset> = listOf(ZoomPreset("1x", 1f)),
    val hasFlash: Boolean = false,
    val supportsZsl: Boolean = false,
    val supportsNightExtension: Boolean = false,
    val supportsHdrExtension: Boolean = false,
    val supportsBokehExtension: Boolean = false,
    val supportsFaceRetouchExtension: Boolean = false,
    val supportsRaw: Boolean = false,
    val supportsManualSensor: Boolean = false,
    val supportsManualFocus: Boolean = false,
    val isoRange: Range<Int> = Range(100, 3200),
    val exposureTimeRangeNs: Range<Long> = Range(100_000L, 1_000_000_000L),
    val minFocusDistance: Float = 0f,
    val supportsMacro: Boolean = false,
    val supportedVideoQualities: List<Quality> = listOf(Quality.HD, Quality.FHD),
    val supportedFps: List<Int> = listOf(30),
    val supportedHighSpeedFps: List<Int> = emptyList(),
    val supportsSlowMotion: Boolean = false,
    val supportsSuperSlowMotion: Boolean = false,
    val supportsDualCamera: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val exposureCompensationRange: Range<Int> = Range(0, 0),
    val exposureCompensationStep: Float = 0.5f
)

enum class FilterPreset(
    val displayName: String,
    val category: String,
    val matrix: FloatArray,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignetteBoost: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f
) {
    NATURAL("Natural", "Dasar", identityMatrix()),
    CINEMATIC("Sinematik", "Film", identityMatrix(), warmth = -0.05f, contrast = 1.15f, saturation = 0.88f, fade = 0.04f, vignetteBoost = 0.2f),
    VINTAGE("Vintage", "Retro", sepiaWarmMatrix(0.32f), warmth = 0.14f, contrast = 0.94f, saturation = 0.78f, fade = 0.12f, vignetteBoost = 0.28f),
    FILM_ANALOG("Film Analog", "Film", identityMatrix(), warmth = 0.06f, tint = 0.03f, contrast = 1.08f, saturation = 0.92f, fade = 0.07f),
    WARM_FILM("Warm Film", "Film", identityMatrix(), warmth = 0.22f, tint = -0.04f, contrast = 1.06f, saturation = 1.08f, fade = 0.05f),
    SOFT_GREEN("Soft Green", "Film", greenFilmMatrix(), warmth = -0.02f, tint = -0.10f, contrast = 1.02f, saturation = 0.90f, fade = 0.06f),
    CLASSIC_RANGEFINDER("Rangefinder", "Film", identityMatrix(), warmth = 0.02f, contrast = 1.22f, saturation = 0.84f, fade = 0.03f, vignetteBoost = 0.18f),
    PORTRAIT("Potret", "Orang", identityMatrix(), warmth = 0.07f, contrast = 1.02f, saturation = 0.96f, fade = 0.02f),
    MOODY("Moody", "Gelap", identityMatrix(), warmth = -0.12f, contrast = 1.18f, saturation = 0.72f, fade = 0.06f, vignetteBoost = 0.35f),
    WARM("Hangat", "Warna", identityMatrix(), warmth = 0.24f, contrast = 1.04f, saturation = 1.08f),
    COOL("Sejuk", "Warna", identityMatrix(), warmth = -0.22f, tint = 0.04f, contrast = 1.05f, saturation = 0.95f),
    PASTEL("Pastel", "Lembut", identityMatrix(), warmth = 0.05f, contrast = 0.88f, saturation = 0.82f, fade = 0.14f),
    DREAMY("Dreamy", "Lembut", identityMatrix(), warmth = 0.08f, tint = 0.05f, contrast = 0.90f, saturation = 0.92f, fade = 0.10f),
    GOLDEN_HOUR("Golden Hour", "Cahaya", identityMatrix(), warmth = 0.32f, tint = -0.05f, contrast = 1.08f, saturation = 1.15f),
    NIGHT_CITY("Night City", "Malam", tealMagentaMatrix(), warmth = -0.10f, tint = 0.08f, contrast = 1.20f, saturation = 1.12f),
    BLACK_WHITE("Hitam Putih", "Mono", grayscaleMatrix(1.0f), contrast = 1.16f, saturation = 0f),
    MONOCHROME("Monokrom", "Mono", grayscaleMatrix(1.0f), contrast = 1.04f, saturation = 0f, fade = 0.08f),
    RETRO("Retro", "Retro", sepiaWarmMatrix(0.22f), warmth = 0.16f, contrast = 1.08f, saturation = 0.85f, fade = 0.10f),
    HDR("HDR", "Cahaya", identityMatrix(), contrast = 1.22f, saturation = 1.18f),
    MATTE("Matte", "Gelap", identityMatrix(), contrast = 0.95f, saturation = 0.88f, fade = 0.18f),
    LUXURY("Luxury", "Editorial", identityMatrix(), warmth = 0.10f, contrast = 1.16f, saturation = 0.92f, vignetteBoost = 0.22f),
    EDITORIAL("Editorial", "Editorial", identityMatrix(), warmth = -0.04f, contrast = 1.24f, saturation = 0.86f, fade = 0.02f)
}

private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f,
    0f, 1f, 0f,
    0f, 0f, 1f
)

private fun grayscaleMatrix(strength: Float): FloatArray {
    val inv = 1f - strength
    return floatArrayOf(
        0.299f * strength + inv, 0.587f * strength, 0.114f * strength,
        0.299f * strength, 0.587f * strength + inv, 0.114f * strength,
        0.299f * strength, 0.587f * strength, 0.114f * strength + inv
    )
}

private fun sepiaWarmMatrix(s: Float): FloatArray {
    val inv = 1f - s
    return floatArrayOf(
        inv + 0.393f * s, 0.769f * s, 0.189f * s,
        0.349f * s, inv + 0.686f * s, 0.168f * s,
        0.272f * s, 0.534f * s, inv + 0.131f * s
    )
}

private fun greenFilmMatrix(): FloatArray = floatArrayOf(
    0.94f, 0.04f, 0.02f,
    0.02f, 1.05f, 0.02f,
    0.03f, 0.05f, 0.93f
)

private fun tealMagentaMatrix(): FloatArray = floatArrayOf(
    0.96f, 0.00f, 0.08f,
    0.02f, 0.98f, 0.04f,
    0.08f, 0.04f, 1.08f
)

data class EffectSettings(
    val filterIntensity: Float = 1f,
    val grain: Float = 0f,
    val vignette: Float = 0f,
    val glow: Float = 0f,
    val bloom: Float = 0f,
    val lightLeak: Float = 0f,
    val lensFlare: Float = 0f,
    val softFocus: Float = 0f,
    val chromaticAberration: Float = 0f,
    val shadows: Float = 0f, // -1f..1f
    val midtones: Float = 0f, // -1f..1f
    val highlights: Float = 0f // -1f..1f
)

data class BeautySettings(
    val enabled: Boolean = false,
    val naturalBeauty: Float = 0f,
    val skinSmoothing: Float = 0f,
    val skinEnhancement: Float = 0f,
    val skinTone: Float = 0f, // -0.5..0.5 mapped from 0..1 slider (0.5 neutral)
    val blemishRemoval: Float = 0f,
    val teethWhitening: Float = 0f,
    val eyeEnhancement: Float = 0f,
    val faceSlimming: Float = 0f,
    val faceReshape: Float = 0f,
    val faceLighting: Float = 0f,
    val studioLighting: Float = 0f,
    val expressionBoost: Float = 0f,
    val lipstick: Float = 0f,
    val eyebrow: Float = 0f,
    val eyelash: Float = 0f,
    val hairColor: Float = 0f,
    val hairColorHue: Float = 0.2f, // 0..1 hue
    val hairstyleEnhance: Float = 0f
)

enum class AiSceneType {
    NONE,
    LANDSCAPE,
    FOOD,
    PERSON,
    ANIMAL,
    BUILDING,
    PLANT,
    DOCUMENT,
    NIGHT
}

data class DetectedFaceInfo(
    val trackingId: Int?,
    val boundingBoxNormalized: RectF,
    val smilingProbability: Float,
    val leftEyeOpenProbability: Float,
    val rightEyeOpenProbability: Float,
    val headEulerY: Float
)

data class DetectedBarcodeInfo(
    val rawValue: String,
    val displayValue: String,
    val isUrl: Boolean,
    val boundingBoxNormalized: RectF
)

data class BurstCandidate(
    val id: Int,
    val bitmap: Bitmap,
    val score: Float,
    val eyesOpenScore: Float,
    val smileScore: Float,
    val sharpnessScore: Float,
    val faceCount: Int
)

enum class ThermalStateLevel {
    NORMAL,
    WARMING,
    HOT
}

enum class AiEditAction(val label: String, val promptInstruction: String) {
    REMOVE_OBJECT("Hapus Objek", "Seamlessly remove the marked or unwanted foreground object/person and reconstruct the background naturally, keeping the rest of the photo identical."),
    ADD_OBJECT("Tambah Objek", "Add the requested object realistically into the scene matching the lighting, perspective, shadows, and color tone of the original photo."),
    REPLACE_BG("Ganti Latar", "Keep the main foreground subject sharp and untouched, and replace the background seamlessly with matching lighting and natural depth of field."),
    CHANGE_SKY("Ganti Langit", "Replace only the sky with a dramatic, realistic sky matching the scene lighting and reflections while preserving foreground buildings, trees, and people."),
    RELIGHT("Relighting", "Relight the photo with balanced, cinematic studio-grade illumination, enhancing facial dimensionality and natural highlights without changing identity."),
    PORTRAIT_RETOUCH("Retouch Potret", "Perform subtle, high-end editorial portrait retouching: preserve natural skin texture and skin tone while reducing harsh blemishes and under-eye shadows."),
    CHANGE_HAIR("Ubah Rambut", "Change the subject's hair style and/or hair color naturally while preserving face identity, skin tone, and background."),
    VIRTUAL_MAKEUP("Makeup AI", "Apply tasteful, natural-looking editorial makeup tailored to the person's facial features and skin tone."),
    CHANGE_OUTFIT("Ganti Pakaian", "Change the person's clothing neatly while preserving face, pose, hands, lighting, and background."),
    EXPAND_IMAGE("Perluas Gambar", "Outpaint and seamlessly expand the borders of this image, continuing the scene, textures, and perspective naturally."),
    UNBLUR("Pertajam", "Deblur and restore crisp optical sharpness and fine detail to this photo without introducing artificial oversharpening halos."),
    DENOISE("Kurangi Noise", "Remove low-light sensor noise and grain cleanly while preserving fine textures, skin detail, and natural colors."),
    UPSCALE("Tingkatkan HD", "Enhance resolution, micro-contrast, and fine texture clarity to look like a flagship full-frame camera capture."),
    REMOVE_REFLECTION("Hapus Pantulan", "Remove glass glare, lens reflections, and harsh unwanted shadows cleanly while preserving natural scene details."),
    COLORIZE("Warnai B&W", "Colorize this black-and-white photo with historically and naturally accurate skin tones, foliage, fabrics, and atmospheric lighting.")
}

enum class StudioBackgroundPreset(val label: String, val promptDescription: String?) {
    PROFESSIONAL_STUDIO("Studio", "a clean professional photography studio backdrop with soft neutral gradient lighting and subtle floor shadow"),
    BEACH("Pantai", "a sunlit tropical sandy beach with turquoise ocean waves and soft golden hour horizon"),
    MOUNTAINS("Pegunungan", "majestic misty alpine mountain peaks at golden sunrise with natural depth blur"),
    METROPOLIS("Kota", "a modern metropolitan city skyline at twilight with soft bokeh city lights"),
    CLASSROOM("Ruang Kelas", "a bright, tidy modern classroom interior with soft daylight from large windows"),
    OFFICE("Kantor", "a sleek contemporary architectural office interior with warm ambient glass lighting"),
    NATURE("Alam", "a lush green forest glade with dappled natural sunlight and soft bokeh foliage"),
    LUXURY_INTERIOR("Interior Mewah", "an upscale luxury minimalist lounge interior with travertine stone, warm accent lamps, and soft depth"),
    TRANSPARENT_PNG("Transparan PNG", null),
    CUSTOM("Kustom", null)
}
