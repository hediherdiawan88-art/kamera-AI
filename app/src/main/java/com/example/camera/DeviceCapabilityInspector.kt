package com.example.camera

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Range
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalHighSpeedVideo
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import com.example.model.DeviceCapabilities
import com.example.model.ZoomPreset

object DeviceCapabilityInspector {

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalHighSpeedVideo::class)
    fun inspect(
        context: Context,
        cameraProvider: ProcessCameraProvider,
        extensionsManager: ExtensionsManager?,
        cameraSelector: CameraSelector,
        boundCameraInfo: CameraInfo?
    ): DeviceCapabilities {
        val hasBack = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(true)
        val hasFront = runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)

        val zoomState = boundCameraInfo?.zoomState?.value
        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = zoomState?.maxZoomRatio ?: 4f

        val presets = buildList {
            if (minZoom <= 0.75f) {
                add(ZoomPreset("0.6x", minZoom.coerceAtLeast(0.5f)))
            }
            add(ZoomPreset("1x", 1f))
            if (maxZoom >= 2f) {
                add(ZoomPreset("2x", 2f))
            }
            if (maxZoom >= 5f) {
                add(ZoomPreset("5x", 5f))
            }
        }

        val hasFlash = boundCameraInfo?.hasFlashUnit() ?: false
        val supportsZsl = boundCameraInfo?.isZslSupported ?: false

        val supportsNightExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.NIGHT) ?: false
        val supportsHdrExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.HDR) ?: false
        val supportsBokehExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.BOKEH) ?: false
        val supportsFaceRetouchExt = extensionsManager?.isExtensionAvailable(cameraSelector, ExtensionMode.FACE_RETOUCH) ?: false

        var supportsRaw = false
        var supportsManualSensor = false
        var supportsManualFocus = false
        var isoRange = Range(100, 3200)
        var exposureRangeNs = Range(100_000L, 1_000_000_000L)
        var minFocusDist = 0f

        if (boundCameraInfo != null) {
            runCatching {
                val c2Info = Camera2CameraInfo.from(boundCameraInfo)
                val chars = (context.getSystemService(Context.CAMERA_SERVICE) as CameraManager)
                    .getCameraCharacteristics(c2Info.cameraId)

                val capabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
                val imgCaps = ImageCapture.getImageCaptureCapabilities(boundCameraInfo)
                supportsRaw = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) &&
                    imgCaps.supportedOutputFormats.contains(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
                supportsManualSensor = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)

                chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let {
                    isoRange = it
                }
                chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let {
                    exposureRangeNs = it
                }
                minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
                supportsManualFocus = minFocusDist > 0f
            }
        }

        val supportsMacro = supportsManualFocus || minZoom <= 0.75f

        val videoCapabilities = boundCameraInfo?.let { Recorder.getVideoCapabilities(it) }
        val supportedQualities = videoCapabilities?.getSupportedQualities(DynamicRange.SDR)
            ?.ifEmpty { listOf(Quality.HD, Quality.FHD) }
            ?: listOf(Quality.HD, Quality.FHD)
        val supportsStabilization = videoCapabilities?.isStabilizationSupported ?: false

        val fpsSet = linkedSetOf(30)
        val supportedFpsRanges = boundCameraInfo?.supportedFrameRateRanges ?: emptySet()
        if (supportedFpsRanges.any { it.upper >= 24 && it.lower <= 24 }) fpsSet.add(24)
        if (supportedFpsRanges.any { it.upper >= 60 }) fpsSet.add(60)
        if (supportedFpsRanges.any { it.upper >= 120 }) fpsSet.add(120)

        val highSpeedCaps = boundCameraInfo?.let { Recorder.getHighSpeedVideoCapabilities(it) }
        val highSpeedQualities = highSpeedCaps?.getSupportedQualities(DynamicRange.SDR).orEmpty()
        val supportsSlowMotion = highSpeedQualities.isNotEmpty() || fpsSet.contains(120)
        val supportsSuperSlowMotion = supportedFpsRanges.any { it.upper >= 240 }

        val supportsConcurrentFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_CONCURRENT)
        val supportsDualCamera = supportsConcurrentFeature &&
            runCatching { cameraProvider.availableConcurrentCameraInfos.isNotEmpty() }.getOrDefault(false)

        val expState = boundCameraInfo?.exposureState
        val expRange = expState?.exposureCompensationRange ?: Range(0, 0)
        val expStep = expState?.exposureCompensationStep?.toFloat() ?: 0.5f

        return DeviceCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            minZoom = minZoom,
            maxZoom = maxZoom,
            zoomPresets = presets,
            hasFlash = hasFlash,
            supportsZsl = supportsZsl,
            supportsNightExtension = supportsNightExt,
            supportsHdrExtension = supportsHdrExt,
            supportsBokehExtension = supportsBokehExt,
            supportsFaceRetouchExtension = supportsFaceRetouchExt,
            supportsRaw = supportsRaw,
            supportsManualSensor = supportsManualSensor,
            supportsManualFocus = supportsManualFocus,
            isoRange = isoRange,
            exposureTimeRangeNs = exposureRangeNs,
            minFocusDistance = minFocusDist,
            supportsMacro = supportsMacro,
            supportedVideoQualities = supportedQualities,
            supportedFps = fpsSet.sorted(),
            supportedHighSpeedFps = if (supportsSlowMotion) listOf(120) else emptyList(),
            supportsSlowMotion = supportsSlowMotion,
            supportsSuperSlowMotion = supportsSuperSlowMotion,
            supportsDualCamera = supportsDualCamera,
            supportsVideoStabilization = supportsStabilization,
            exposureCompensationRange = expRange,
            exposureCompensationStep = expStep
        )
    }
}
