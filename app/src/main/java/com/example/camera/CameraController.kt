package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.AudioManager
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.ExperimentalSessionConfig
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalHighSpeedVideo
import androidx.camera.video.HighSpeedVideoSessionConfig
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.PendingRecording
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.LifecycleOwner
import com.example.ai.OnDeviceAiAnalyzer
import com.example.data.MediaStorageRepository
import com.example.model.AspectRatioOption
import com.example.model.DeviceCapabilities
import com.example.model.FlashModeOption
import com.example.model.PrimaryMode
import com.example.model.ProSettings
import com.example.model.SubMode
import com.example.model.VideoSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LensaGlEffect(
    processor: SurfaceProcessor,
    executor: ExecutorService,
    onError: Consumer<Throwable>
) : CameraEffect(
    PREVIEW or VIDEO_CAPTURE,
    executor,
    processor,
    onError
)

class CameraController(
    private val context: Context,
    private val storageRepo: MediaStorageRepository,
    private val surfaceProcessor: LensaSurfaceProcessor,
    private val aiAnalyzer: OnDeviceAiAnalyzer,
    private val scope: CoroutineScope
) {
    private val bindMutex = Mutex()
    @Volatile private var released = false
    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var boundCamera: Camera? = null

    private var previewUseCase: Preview? = null
    private var imageCaptureUseCase: ImageCapture? = null
    private var imageAnalysisUseCase: ImageAnalysis? = null
    private var videoCaptureUseCase: VideoCapture<Recorder>? = null

    private var activeRecording: Recording? = null
    private var timeLapseEncoder: TimeLapseEncoder? = null
    private var timeLapseJob: Job? = null
    private var timeLapseFile: File? = null

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val glEffectExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var orientationListener: OrientationEventListener? = null
    private var currentTargetRotation: Int = Surface.ROTATION_0

    private var currentLifecycleOwner: LifecycleOwner? = null
    private var primaryPreviewView: PreviewView? = null
    private var secondaryPreviewView: PreviewView? = null

    private var isDualRecordingActive = false

    suspend fun initialize(): ProcessCameraProvider {
        val provider = cameraProvider ?: ProcessCameraProvider.getInstance(context).await().also {
            cameraProvider = it
        }
        if (extensionsManager == null) {
            extensionsManager = runCatching {
                ExtensionsManager.getInstanceAsync(context, provider).await()
            }.getOrNull()
        }
        return provider
    }

    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        secondaryPreview: PreviewView?,
        lensFacing: Int,
        primaryMode: PrimaryMode,
        subMode: SubMode,
        aspectRatio: AspectRatioOption,
        flashMode: FlashModeOption,
        proSettings: ProSettings,
        videoSettings: VideoSettings,
        onCapabilitiesDetected: (DeviceCapabilities) -> Unit,
        onZoomStateChanged: (Float) -> Unit
    ) {
        bindMutex.lock()
        try {
            if (released) return
            currentLifecycleOwner = lifecycleOwner
        primaryPreviewView = previewView
        secondaryPreviewView = secondaryPreview

        val provider = initialize()
        if (released) return
        val baseSelector = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val isVideoMode = isVideoSession(primaryMode, subMode)
        val isSlowMo = subMode == SubMode.SLOW_MOTION || subMode == SubMode.SUPER_SLOW_MOTION
        val isDualCam = subMode == SubMode.DUAL_CAMERA

        // Dual Camera ConcurrentCamera path
        if (isDualCam && secondaryPreview != null) {
            val concurrentSuccess = tryBindConcurrentCamera(
                provider = provider,
                lifecycleOwner = lifecycleOwner,
                primaryPreview = previewView,
                secondaryPreview = secondaryPreview
            )
            if (concurrentSuccess) {
                val caps = DeviceCapabilityInspector.inspect(
                    context, provider, extensionsManager, baseSelector, boundCamera?.cameraInfo
                )
                onCapabilitiesDetected(caps)
                return
            }
        }

        val targetExtMode = when {
            primaryMode == PrimaryMode.NIGHT && extensionsManager?.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) == true ->
                ExtensionMode.NIGHT
            primaryMode == PrimaryMode.PORTRAIT && extensionsManager?.isExtensionAvailable(baseSelector, ExtensionMode.BOKEH) == true ->
                ExtensionMode.BOKEH
            else -> ExtensionMode.NONE
        }

        val effectiveSelector = if (targetExtMode != ExtensionMode.NONE && !isVideoMode && !proSettings.rawEnabled) {
            extensionsManager?.getExtensionEnabledCameraSelector(baseSelector, targetExtMode) ?: baseSelector
        } else {
            baseSelector
        }

        val ratioStrategy = when (aspectRatio) {
            AspectRatioOption.RATIO_16_9, AspectRatioOption.FULL -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            AspectRatioOption.RATIO_4_3, AspectRatioOption.RATIO_1_1 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
        val resSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(ratioStrategy)
            .build()

        val preview = Preview.Builder()
            .setTargetRotation(targetRotation)
            .setResolutionSelector(resSelector)
            .build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

        val targetRotation = currentTargetRotation
        val imgCapBuilder = ImageCapture.Builder()
            .setTargetRotation(targetRotation)
            .setResolutionSelector(resSelector)
            .setCaptureMode(
                if (primaryMode == PrimaryMode.NIGHT) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            )
            .setFlashMode(mapFlashMode(flashMode))

        if (proSettings.rawEnabled && primaryMode == PrimaryMode.PRO && targetExtMode == ExtensionMode.NONE) {
            runCatching { imgCapBuilder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG) }
        }
        val imageCapture = imgCapBuilder.build()

        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(resSelector)
            .build().also {
                aiAnalyzer.isFrontCamera = lensFacing == CameraSelector.LENS_FACING_FRONT
                aiAnalyzer.qrModeActive = subMode == SubMode.QR_DOC
                it.setAnalyzer(analysisExecutor, aiAnalyzer)
            }

        val videoCapture = if (activeRecording != null && videoCaptureUseCase != null) {
            videoCaptureUseCase!!
        } else {
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(videoSettings.resolution.quality))
                .build()

            val videoCaptureBuilder = VideoCapture.Builder(recorder)
                .setTargetRotation(targetRotation)
                .setVideoStabilizationEnabled(videoSettings.stabilization)

            if (videoSettings.fps in listOf(24, 30, 60)) {
                videoCaptureBuilder.setTargetFrameRate(Range(videoSettings.fps, videoSettings.fps))
            }
            videoCaptureBuilder.build()
        }

        previewUseCase = preview
        imageCaptureUseCase = imageCapture
        imageAnalysisUseCase = analysis
        videoCaptureUseCase = videoCapture
        applyTargetRotation(currentTargetRotation)

        provider.unbindAll()

        val bound = if (isSlowMo && isVideoMode) {
            bindSlowMotionIfSupported(provider, lifecycleOwner, baseSelector, preview, videoCapture)
        } else null

        val camera = bound ?: run {
            val viewPort = previewView.viewPort ?: ViewPort.Builder(
                android.util.Rational(9, 16), targetRotation
            ).build()

            val glEffect = if (targetExtMode == ExtensionMode.NONE) {
                LensaGlEffect(surfaceProcessor, glEffectExecutor) { err ->
                    Log.w(TAG, "GL effect error", err)
                }
            } else null

            val groupBuilder = UseCaseGroup.Builder()
                .setViewPort(viewPort)
                .addUseCase(preview)

            if (isVideoMode) {
                groupBuilder.addUseCase(videoCapture)
                if (glEffect != null) groupBuilder.addEffect(glEffect)
                // Try attaching ImageCapture for live snapshot while recording
                runCatching {
                    val withSnap = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(videoCapture)
                        .addUseCase(imageCapture)
                        .apply { if (glEffect != null) addEffect(glEffect) }
                        .build()
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, withSnap)
                }.getOrElse {
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, groupBuilder.build())
                }
            } else {
                groupBuilder.addUseCase(imageCapture)
                if (targetExtMode == ExtensionMode.NONE) {
                    groupBuilder.addUseCase(analysis)
                    if (glEffect != null) groupBuilder.addEffect(glEffect)
                }
                runCatching {
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, groupBuilder.build())
                }.getOrElse {
                    // Fallback without CameraEffect if device extension/HAL rejects SurfaceProcessor
                    val simpleGroup = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(imageCapture)
                        .build()
                    provider.bindToLifecycle(lifecycleOwner, baseSelector, simpleGroup)
                }
            }
        }

        boundCamera = camera
        camera.cameraControl.enableTorch(flashMode == FlashModeOption.TORCH)

        camera.cameraInfo.zoomState.observe(lifecycleOwner) { z ->
            onZoomStateChanged(z.zoomRatio)
        }

        val caps = DeviceCapabilityInspector.inspect(
            context = context,
            cameraProvider = provider,
            extensionsManager = extensionsManager,
            cameraSelector = baseSelector,
            boundCameraInfo = camera.cameraInfo
        )
        onCapabilitiesDetected(caps)

        if (primaryMode == PrimaryMode.PRO) {
            applyProControls(proSettings, caps)
        } else {
            applyProControls(ProSettings(), caps)
        }
        } finally {
            bindMutex.unlock()
        }
    }

    private fun startOrientationTracking(previewView: PreviewView) {
        updateTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
        if (orientationListener != null) return

        val listener = object : OrientationEventListener(context.applicationContext) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val rotation = when {
                    orientation >= 315 || orientation < 45 -> Surface.ROTATION_0
                    orientation >= 225 -> Surface.ROTATION_90
                    orientation >= 135 -> Surface.ROTATION_180
                    else -> Surface.ROTATION_270
                }
                updateTargetRotation(rotation)
            }
        }
        orientationListener = listener
        if (listener.canDetectOrientation()) {
            listener.enable()
        } else {
            Log.w(TAG, "Device orientation sensor unavailable; using display rotation")
        }
    }

    private fun updateTargetRotation(rotation: Int) {
        if (
            rotation != Surface.ROTATION_0 &&
            rotation != Surface.ROTATION_90 &&
            rotation != Surface.ROTATION_180 &&
            rotation != Surface.ROTATION_270
        ) return
        if (currentTargetRotation == rotation) return
        currentTargetRotation = rotation
        applyTargetRotation(rotation)
    }

    private fun applyTargetRotation(rotation: Int) {
        previewUseCase?.targetRotation = rotation
        imageCaptureUseCase?.targetRotation = rotation
        imageAnalysisUseCase?.targetRotation = rotation
        videoCaptureUseCase?.targetRotation = rotation
    }

    private fun tryBindConcurrentCamera(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        primaryPreview: PreviewView,
        secondaryPreview: PreviewView
    ): Boolean {
        return runCatching {
            val infos = provider.availableConcurrentCameraInfos
            if (infos.isEmpty()) return false
            val pair = infos.first()
            val primarySel = pair.first().cameraSelector
            val secondarySel = pair.last().cameraSelector

            val p1 = Preview.Builder().build().also { it.surfaceProvider = primaryPreview.surfaceProvider }
            val p2 = Preview.Builder().build().also { it.surfaceProvider = secondaryPreview.surfaceProvider }
            val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
            val v1 = VideoCapture.Builder(recorder).build()
            val i1 = ImageCapture.Builder().build()

            previewUseCase = p1
            videoCaptureUseCase = v1
            imageCaptureUseCase = i1

            val c1 = ConcurrentCamera.SingleCameraConfig(
                primarySel,
                UseCaseGroup.Builder().addUseCase(p1).addUseCase(v1).addUseCase(i1).build(),
                lifecycleOwner
            )
            val c2 = ConcurrentCamera.SingleCameraConfig(
                secondarySel,
                UseCaseGroup.Builder().addUseCase(p2).build(),
                lifecycleOwner
            )
            provider.unbindAll()
            val concurrent = provider.bindToLifecycle(listOf(c1, c2))
            boundCamera = concurrent.cameras.firstOrNull()
            true
        }.getOrElse {
            Log.w(TAG, "ConcurrentCamera bind failed", it)
            false
        }
    }

    @OptIn(ExperimentalHighSpeedVideo::class, ExperimentalSessionConfig::class)
    private fun bindSlowMotionIfSupported(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        preview: Preview,
        videoCapture: VideoCapture<Recorder>
    ): Camera? {
        return runCatching {
            val info = provider.availableCameraInfos.firstOrNull() ?: return null
            val highSpeedCaps = Recorder.getHighSpeedVideoCapabilities(info) ?: return null
            val qualities = highSpeedCaps.getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
            if (qualities.isEmpty()) return null
            val hsRecorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(qualities.first()))
                .build()
            val hsVideo = VideoCapture.withOutput(hsRecorder)
            val builder = HighSpeedVideoSessionConfig.Builder(hsVideo)
                .setPreview(preview)
                .setSlowMotionEnabled(true)
            val ranges = info.getSupportedFrameRateRanges(builder.build())
            if (ranges.isNotEmpty()) {
                builder.setFrameRateRange(ranges.first())
            }
            videoCaptureUseCase = hsVideo
            provider.bindToLifecycle(lifecycleOwner, selector, builder.build())
        }.getOrNull()
    }

    fun setZoomRatio(ratio: Float) {
        boundCamera?.cameraControl?.setZoomRatio(ratio)
    }

    fun focusAtPoint(x: Float, y: Float, lockAeAf: Boolean) {
        val previewView = primaryPreviewView ?: return
        val camera = boundCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
        if (lockAeAf) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        camera.cameraControl.startFocusAndMetering(builder.build())
    }

    fun setExposureCompensation(index: Int) {
        boundCamera?.cameraControl?.setExposureCompensationIndex(index)
    }

    fun updateFlashMode(flashMode: FlashModeOption) {
        imageCaptureUseCase?.flashMode = mapFlashMode(flashMode)
        boundCamera?.cameraControl?.enableTorch(flashMode == FlashModeOption.TORCH)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProControls(proSettings: ProSettings, capabilities: DeviceCapabilities) {
        val camera = boundCamera ?: return
        runCatching {
            val c2Control = Camera2CameraControl.from(camera.cameraControl)
            val builder = CaptureRequestOptions.Builder()

            if (!proSettings.autoIso || !proSettings.autoShutter) {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CameraMetadata.CONTROL_AE_MODE_OFF
                )
                val safeIso = proSettings.iso.coerceIn(capabilities.isoRange.lower, capabilities.isoRange.upper)
                val safeExp = proSettings.shutterNs.coerceIn(
                    capabilities.exposureTimeRangeNs.lower,
                    capabilities.exposureTimeRangeNs.upper
                )
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, safeIso)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, safeExp)
            } else {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CameraMetadata.CONTROL_AE_MODE_ON
                )
            }

            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_MODE,
                proSettings.whiteBalance.awbMode
            )

            if (!proSettings.autoFocus && capabilities.supportsManualFocus) {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_OFF
                )
                val dist = proSettings.focusDistance.coerceIn(0f, capabilities.minFocusDistance)
                builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            } else {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }

            c2Control.setCaptureRequestOptions(builder.build())
        }.onFailure {
            Log.w(TAG, "Failed to apply Pro Camera2Interop options", it)
        }
    }

    suspend fun captureBitmap(
        applyGpuShader: Boolean = true,
        maxDimension: Int = 4096
    ): Bitmap? = withContext(Dispatchers.Main) {
        val safeMaxDimension = maxDimension.coerceIn(640, 4096)
        val ic = imageCaptureUseCase
        if (ic != null) {
            val deferred = CompletableDeferred<Bitmap?>()
            try {
                ic.takePicture(
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val task = Runnable {
                            var decoded: Bitmap? = null
                            try {
                                val sourceBitmap = imageProxyToBitmap(image, safeMaxDimension)
                                decoded = sourceBitmap
                                val processed = if (sourceBitmap != null && applyGpuShader) {
                                    runCatching { surfaceProcessor.renderBitmapOffscreen(sourceBitmap) }
                                        .getOrDefault(sourceBitmap)
                                } else {
                                    sourceBitmap
                                }
                                if (sourceBitmap != null && processed !== sourceBitmap) sourceBitmap.recycle()
                                if (!deferred.complete(processed)) processed?.recycle()
                            } catch (error: Exception) {
                                Log.w(TAG, "Captured frame processing failed", error)
                                decoded?.recycle()
                                deferred.complete(null)
                            } finally {
                                image.close()
                            }
                        }
                        runCatching { captureExecutor.execute(task) }
                            .onFailure {
                                image.close()
                                deferred.complete(null)
                            }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "takePicture bitmap error", exception)
                        deferred.complete(null)
                    }
                    }
                )
            } catch (error: Exception) {
                Log.w(TAG, "Unable to start image capture; using preview fallback", error)
                deferred.complete(null)
            }
            val result = deferred.await()
            if (result != null) return@withContext result
        }

        // CameraX can temporarily reject a capture during a rebind. Use a bounded
        // preview snapshot as a safe fallback instead of allocating an unbounded bitmap.
        val previewBitmap = primaryPreviewView?.bitmap ?: return@withContext null
        val boundedBitmap = scaleBitmapToFit(previewBitmap, safeMaxDimension)
        if (boundedBitmap !== previewBitmap) previewBitmap.recycle()
        if (!applyGpuShader) return@withContext boundedBitmap
        val processed = runCatching {
            surfaceProcessor.renderBitmapOffscreen(boundedBitmap)
        }.getOrDefault(boundedBitmap)
        if (processed !== boundedBitmap) boundedBitmap.recycle()
        processed
    }

    suspend fun captureRawIfEnabled(dngOutputUri: Uri?): Boolean = withContext(Dispatchers.Main) {
        val ic = imageCaptureUseCase ?: return@withContext false
        if (dngOutputUri == null) return@withContext false
        val deferred = CompletableDeferred<Boolean>()
        val opts = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "LENSA_RAW_${System.currentTimeMillis()}.dng")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
            }
        ).build()
        try {
            ic.takePicture(
                opts,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    deferred.complete(true)
                }

                override fun onError(exception: ImageCaptureException) {
                    deferred.complete(false)
                }
                }
            )
        } catch (error: Exception) {
            Log.w(TAG, "Unable to start RAW capture", error)
            deferred.complete(false)
        }
        deferred.await()
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        subMode: SubMode,
        videoSettings: VideoSettings,
        hasAudioPermission: Boolean,
        externalTargetUri: Uri?,
        onStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onFinalized: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (subMode == SubMode.TIME_LAPSE || subMode == SubMode.HYPERLAPSE) {
            startTimeLapseRecording(videoSettings, externalTargetUri, onStarted, onDurationTick, onFinalized, onError)
            return
        }

        val vc = videoCaptureUseCase ?: run {
            onError("Kamera video belum siap.")
            return
        }

        configureAudioProcessing(videoSettings)

        try {
            val outputOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(storageRepo.createVideoContentValues()).build()
    
            var pending: PendingRecording = vc.output.prepareRecording(context, outputOptions)
            if (hasAudioPermission) {
                pending = pending.withAudioEnabled()
            }
            if (subMode == SubMode.DIRECTORS_VIEW) {
                pending = pending.asPersistentRecording()
            }
    
            activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> onStarted()
                    is VideoRecordEvent.Status -> {
                        val ms = event.recordingStats.recordedDurationNanos / 1_000_000L
                        onDurationTick(ms)
                    }
                    is VideoRecordEvent.Finalize -> {
                        activeRecording = null
                        if (event.hasError()) {
                            onError("Rekaman gagal (${event.error}).")
                        } else {
                            val savedUri = event.outputResults.outputUri
                            if (externalTargetUri != null && savedUri != Uri.EMPTY) {
                                scope.launch(Dispatchers.IO) {
                                    copyUriContent(savedUri, externalTargetUri)
                                    onFinalized(externalTargetUri)
                                }
                            } else {
                                onFinalized(savedUri)
                            }
                        }
                    }
                }
            }
        } catch (error: Exception) {
            activeRecording = null
            Log.e(TAG, "Unable to start video recording", error)
            onError("Kamera tidak dapat memulai rekaman. Coba lagi.")
        }
    }

    private fun startTimeLapseRecording(
        videoSettings: VideoSettings,
        externalTargetUri: Uri?,
        onStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onFinalized: (Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val outFile = File(context.cacheDir, "timelapse_${System.currentTimeMillis()}.mp4")
        val encoder = TimeLapseEncoder(outFile)
        if (!encoder.start()) {
            onError("Encoder Time Lapse tidak didukung.")
            return
        }
        timeLapseEncoder = encoder
        timeLapseFile = outFile
        onStarted()

        val intervalMs = (videoSettings.timeLapseIntervalMultiplier * 33L).coerceIn(150L, 4000L)
        val startMs = System.currentTimeMillis()
        timeLapseJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val bmp = primaryPreviewView?.bitmap
                if (bmp != null) {
                    var processed: Bitmap? = null
                    try {
                        processed = withContext(Dispatchers.Default) {
                            surfaceProcessor.renderBitmapOffscreen(bmp)
                        }
                        val frameToEncode = processed ?: bmp
                        withContext(Dispatchers.Default) {
                            encoder.encodeFrame(frameToEncode)
                        }
                    } catch (error: Exception) {
                        Log.w(TAG, "Time-lapse frame skipped", error)
                    } finally {
                        processed?.let { frame ->
                            if (frame !== bmp && !frame.isRecycled) frame.recycle()
                        }
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                onDurationTick(System.currentTimeMillis() - startMs)
                delay(intervalMs)
            }
        }

        // Store callback reference via job completion
        timeLapseJob?.invokeOnCompletion { cause ->
            if (cause == null) return@invokeOnCompletion
            // Handled in stopVideoRecording
        }
    }

    fun pauseOrResumeVideo(pause: Boolean) {
        if (pause) {
            activeRecording?.pause()
        } else {
            activeRecording?.resume()
        }
    }

    fun stopVideoRecording(
        externalTargetUri: Uri? = null,
        onTimeLapseFinalized: ((Uri?) -> Unit)? = null
    ) {
        if (timeLapseEncoder != null) {
            timeLapseJob?.cancel()
            timeLapseJob = null
            val enc = timeLapseEncoder
            val file = timeLapseFile
            timeLapseEncoder = null
            timeLapseFile = null
            scope.launch(Dispatchers.IO) {
                val finished = enc?.finish()
                val uri = if (finished != null) {
                    storageRepo.saveVideoFileToGallery(finished, externalTargetUri)
                } else null
                finished?.delete()
                withContext(Dispatchers.Main) {
                    onTimeLapseFinalized?.invoke(uri)
                }
            }
            return
        }

        runCatching { activeRecording?.stop() }
    }

    private fun configureAudioProcessing(videoSettings: VideoSettings) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (videoSettings.windNoiseReduction) {
                am.setParameters("noise_suppression=on")
            }
            if (videoSettings.audioZoom) {
                am.setParameters("audio_zoom=on")
            }
        }
    }

    private fun copyUriContent(src: Uri, dst: Uri) {
        runCatching {
            context.contentResolver.openInputStream(src)?.use { input ->
                context.contentResolver.openOutputStream(dst)?.use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    private fun imageProxyToBitmap(image: ImageProxy, maxDimension: Int): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer.duplicate()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (
            bounds.outWidth > 0 &&
            bounds.outHeight > 0 &&
            maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension
        ) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val rotation = image.imageInfo.rotationDegrees
        val rotated = if (rotation == 0) {
            raw
        } else {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        }
        return scaleBitmapToFit(rotated, maxDimension)
    }

    private fun scaleBitmapToFit(source: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(source.width, source.height)
        if (largest <= maxDimension) return source
        val scale = maxDimension.toFloat() / largest.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true).also {
            if (it !== source) source.recycle()
        }
    }

    private fun mapFlashMode(option: FlashModeOption): Int = when (option) {
        FlashModeOption.OFF, FlashModeOption.TORCH -> ImageCapture.FLASH_MODE_OFF
        FlashModeOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashModeOption.ON -> ImageCapture.FLASH_MODE_ON
    }

    private fun isVideoSession(primaryMode: PrimaryMode, subMode: SubMode): Boolean {
        return primaryMode == PrimaryMode.VIDEO || subMode in setOf(
            SubMode.SLOW_MOTION,
            SubMode.SUPER_SLOW_MOTION,
            SubMode.TIME_LAPSE,
            SubMode.HYPERLAPSE,
            SubMode.CINEMATIC_VIDEO,
            SubMode.PORTRAIT_VIDEO,
            SubMode.DUAL_CAMERA,
            SubMode.DIRECTORS_VIEW
        )
    }

    fun release() {
        if (released) return
        released = true
        timeLapseJob?.cancel()
        timeLapseJob = null
        activeRecording?.stop()
        activeRecording = null
        runCatching { cameraProvider?.unbindAll() }
            .onFailure { Log.w(TAG, "Camera use-case unbind during release failed", it) }
        boundCamera = null
        previewUseCase = null
        imageCaptureUseCase = null
        imageAnalysisUseCase = null
        videoCaptureUseCase = null
        primaryPreviewView = null
        secondaryPreviewView = null
        currentLifecycleOwner = null
        orientationListener?.disable()
        orientationListener = null
        analysisExecutor.shutdownNow()
        captureExecutor.shutdown()
        glEffectExecutor.shutdownNow()
    }

    companion object {
        private const val TAG = "CameraController"
    }
}
