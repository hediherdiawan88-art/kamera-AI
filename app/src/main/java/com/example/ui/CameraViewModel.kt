package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiEditorRepository
import com.example.ai.OnDeviceAiAnalyzer
import com.example.camera.BurstAndPanoramaEngine
import com.example.camera.CameraController
import com.example.camera.GlRenderParams
import com.example.camera.LensaSurfaceProcessor
import com.example.camera.SensorOrientationManager
import com.example.data.MediaStorageRepository
import com.example.data.PreferencesRepository
import com.example.model.AiEditAction
import com.example.model.AiSceneType
import com.example.model.AspectRatioOption
import com.example.model.BeautySettings
import com.example.model.BurstCandidate
import com.example.model.DetectedBarcodeInfo
import com.example.model.DetectedFaceInfo
import com.example.model.DeviceCapabilities
import com.example.model.EffectSettings
import com.example.model.FilterPreset
import com.example.model.FlashModeOption
import com.example.model.GridMode
import com.example.model.PrimaryMode
import com.example.model.ProSettings
import com.example.model.StudioBackgroundPreset
import com.example.model.SubMode
import com.example.model.ThermalStateLevel
import com.example.model.TimerOption
import com.example.model.VideoResolutionOption
import com.example.model.VideoSettings
import com.example.model.WhiteBalanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SystemCaptureIntentType {
    NONE,
    IMAGE_CAPTURE,
    VIDEO_CAPTURE
}

data class FocusIndicatorState(
    val normalizedX: Float,
    val normalizedY: Float,
    val isLocked: Boolean,
    val exposureIndex: Int = 0,
    val visible: Boolean = true
)

sealed interface AiEditorUiState {
    data object Idle : AiEditorUiState
    data object Loading : AiEditorUiState
    data class Error(val message: String) : AiEditorUiState
}

data class CameraUiState(
    val primaryMode: PrimaryMode = PrimaryMode.PHOTO,
    val subMode: SubMode = SubMode.NONE,
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val flashMode: FlashModeOption = FlashModeOption.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val gridMode: GridMode = GridMode.NONE,
    val levelEnabled: Boolean = false,
    val motionPhotoEnabled: Boolean = false,
    val saveLocationEnabled: Boolean = false,
    val aiAutoEnhanceEnabled: Boolean = true,
    val compositionGuideEnabled: Boolean = true,

    val proSettings: ProSettings = ProSettings(),
    val videoSettings: VideoSettings = VideoSettings(),
    val filterPreset: FilterPreset = FilterPreset.NATURAL,
    val effectSettings: EffectSettings = EffectSettings(),
    val beautySettings: BeautySettings = BeautySettings(),
    val portraitBlurStrength: Float = 0.65f,

    val capabilities: DeviceCapabilities = DeviceCapabilities(),
    val currentZoom: Float = 1f,
    val cameraErrorMessage: String? = null,
    val horizonRollDegrees: Float = 0f,
    val thermalState: ThermalStateLevel = ThermalStateLevel.NORMAL,
    val isStorageFull: Boolean = false,

    val aiSceneType: AiSceneType = AiSceneType.NONE,
    val detectedFaces: List<DetectedFaceInfo> = emptyList(),
    val detectedBarcodes: List<DetectedBarcodeInfo> = emptyList(),
    val histogram: FloatArray = FloatArray(0),

    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val countdownRemaining: Int = 0,
    val shutterFlashPulse: Long = 0L,

    val isBursting: Boolean = false,
    val burstCount: Int = 0,
    val burstCandidates: List<BurstCandidate> = emptyList(),
    val groupPhotoPreview: Bitmap? = null,

    val isPanoramaCapturing: Boolean = false,
    val panoramaFrameCount: Int = 0,

    val focusIndicator: FocusIndicatorState? = null,
    val lastCapturedUri: Uri? = null,
    val lastCapturedThumbnail: Bitmap? = null,
    val isCapturedVideo: Boolean = false,

    val systemIntentType: SystemCaptureIntentType = SystemCaptureIntentType.NONE,
    val systemOutputUri: Uri? = null,
    val pendingSystemReturnUri: Uri? = null,
    val pendingSystemReturnBitmap: Bitmap? = null,

    val showCreativeDrawer: Boolean = false,
    val showMoreSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showEditorScreen: Boolean = false,

    val editorCurrentBitmap: Bitmap? = null,
    val editorUndoStack: List<Bitmap> = emptyList(),
    val editorRedoStack: List<Bitmap> = emptyList(),
    val editorIsPngTransparent: Boolean = false,
    val aiEditorState: AiEditorUiState = AiEditorUiState.Idle,
    val geminiConsentAccepted: Boolean = false,
    val showConsentDialog: Boolean = false,
    val pendingCloudEditAction: (() -> Unit)? = null
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val storageRepo = MediaStorageRepository(application)
    private val surfaceProcessor = LensaSurfaceProcessor()
    private val sensorManager = SensorOrientationManager(application)

    private val aiAnalyzer = OnDeviceAiAnalyzer { result ->
        _uiState.update { state ->
            state.copy(
                aiSceneType = result.sceneType,
                detectedFaces = result.faces,
                detectedBarcodes = result.barcodes,
                histogram = result.histogram
            )
        }
        syncGlRenderParams()
    }

    private val geminiRepo = GeminiEditorRepository(aiAnalyzer)
    private val cameraController = CameraController(
        context = application,
        storageRepo = storageRepo,
        surfaceProcessor = surfaceProcessor,
        aiAnalyzer = aiAnalyzer,
        scope = viewModelScope
    )

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var burstJob: Job? = null
    private var panoramaJob: Job? = null
    private var focusHideJob: Job? = null
    private var aiJob: Job? = null
    private var cameraBindJob: Job? = null

    private var lastLifecycleOwner: LifecycleOwner? = null
    private var lastPreviewView: PreviewView? = null
    private var lastSecondaryPreview: PreviewView? = null

    private val panoramaFrames = mutableListOf<Bitmap>()

    init {
        sensorManager.start()
        observePreferences()
        observeSensors()
        checkStorage()
    }

    fun handleLaunchIntent(intent: Intent?) {
        val action = intent?.action
        val outputUri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(MediaStore.EXTRA_OUTPUT)
        }

        when (action) {
            MediaStore.ACTION_IMAGE_CAPTURE -> _uiState.update {
                it.copy(
                    primaryMode = PrimaryMode.PHOTO,
                    subMode = SubMode.NONE,
                    systemIntentType = SystemCaptureIntentType.IMAGE_CAPTURE,
                    systemOutputUri = outputUri
                )
            }
            MediaStore.ACTION_VIDEO_CAPTURE -> _uiState.update {
                it.copy(
                    primaryMode = PrimaryMode.VIDEO,
                    subMode = SubMode.NONE,
                    systemIntentType = SystemCaptureIntentType.VIDEO_CAPTURE,
                    systemOutputUri = outputUri
                )
            }
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA -> _uiState.update {
                it.copy(primaryMode = PrimaryMode.PHOTO, subMode = SubMode.NONE)
            }
            MediaStore.INTENT_ACTION_VIDEO_CAMERA -> _uiState.update {
                it.copy(primaryMode = PrimaryMode.VIDEO, subMode = SubMode.NONE)
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        gridMode = prefs.gridMode,
                        levelEnabled = prefs.levelEnabled,
                        motionPhotoEnabled = prefs.motionPhotoEnabled,
                        saveLocationEnabled = prefs.saveLocationEnabled,
                        aiAutoEnhanceEnabled = prefs.aiAutoEnhanceEnabled,
                        compositionGuideEnabled = prefs.compositionGuideEnabled,
                        geminiConsentAccepted = prefs.geminiConsentAccepted,
                        aspectRatio = prefs.aspectRatio,
                        filterPreset = prefs.filterPreset
                    )
                }
                syncGlRenderParams()
            }
        }
    }

    private fun observeSensors() {
        viewModelScope.launch {
            sensorManager.horizonRollDegrees.collect { roll ->
                _uiState.update { it.copy(horizonRollDegrees = roll) }
                if (_uiState.value.videoSettings.horizontalLock) {
                    syncGlRenderParams()
                }
            }
        }
        viewModelScope.launch {
            sensorManager.thermalState.collect { thermal ->
                aiAnalyzer.thermalState = thermal
                _uiState.update { it.copy(thermalState = thermal) }
                if (thermal == ThermalStateLevel.HOT && _uiState.value.videoSettings.fps > 30) {
                    updateVideoSettings(_uiState.value.videoSettings.copy(fps = 30))
                }
            }
        }
    }

    private fun checkStorage() {
        _uiState.update { it.copy(isStorageFull = !storageRepo.hasEnoughStorage()) }
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        secondaryPreview: PreviewView? = null
    ) {
        lastLifecycleOwner = lifecycleOwner
        lastPreviewView = previewView
        lastSecondaryPreview = secondaryPreview

        val st = _uiState.value
        aiAnalyzer.histogramActive = st.primaryMode == PrimaryMode.PRO && st.proSettings.histogramEnabled

        cameraBindJob?.cancel()
        _uiState.update { it.copy(cameraErrorMessage = null) }
        cameraBindJob = viewModelScope.launch {
            try {
            cameraController.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                secondaryPreview = secondaryPreview,
                lensFacing = st.lensFacing,
                primaryMode = st.primaryMode,
                subMode = st.subMode,
                aspectRatio = st.aspectRatio,
                flashMode = st.flashMode,
                proSettings = st.proSettings,
                videoSettings = st.videoSettings,
                onCapabilitiesDetected = { caps ->
                    _uiState.update { cur ->
                        val sanitizedRatio = cur.aspectRatio
                        val sanitizedQuality = if (caps.supportedVideoQualities.contains(cur.videoSettings.resolution.quality)) {
                            cur.videoSettings.resolution
                        } else VideoResolutionOption.FHD_1080
                        val sanitizedFps = if (caps.supportedFps.contains(cur.videoSettings.fps)) {
                            cur.videoSettings.fps
                        } else 30
                        cur.copy(
                            capabilities = caps,
                            videoSettings = cur.videoSettings.copy(
                                resolution = sanitizedQuality,
                                fps = sanitizedFps,
                                stabilization = cur.videoSettings.stabilization && caps.supportsVideoStabilization
                            )
                        )
                    }
                },
                onZoomStateChanged = { ratio ->
                    _uiState.update { it.copy(currentZoom = ratio) }
                }
            )
            syncGlRenderParams()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("CameraViewModel", "Camera binding failed", error)
                _uiState.update {
                    it.copy(cameraErrorMessage = "Kamera belum dapat dibuka. Tutup aplikasi lain yang memakai kamera, lalu coba lagi.")
                }
            }
        }
    }

    fun retryCamera() {
        rebindCurrent()
    }

    private fun rebindCurrent() {
        val owner = lastLifecycleOwner ?: return
        val pv = lastPreviewView ?: return
        bindCamera(owner, pv, lastSecondaryPreview)
    }

    fun selectPrimaryMode(mode: PrimaryMode) {
        if (mode == PrimaryMode.MORE) {
            _uiState.update { it.copy(showMoreSheet = true) }
            return
        }
        val prev = _uiState.value.primaryMode
        if (prev == mode && _uiState.value.subMode == SubMode.NONE) return
        _uiState.update {
            it.copy(
                primaryMode = mode,
                subMode = SubMode.NONE,
                showMoreSheet = false
            )
        }
        rebindCurrent()
    }

    fun selectSubMode(subMode: SubMode) {
        val mappedPrimary = when (subMode) {
            SubMode.SLOW_MOTION,
            SubMode.SUPER_SLOW_MOTION,
            SubMode.TIME_LAPSE,
            SubMode.HYPERLAPSE,
            SubMode.CINEMATIC_VIDEO,
            SubMode.PORTRAIT_VIDEO,
            SubMode.DUAL_CAMERA,
            SubMode.DIRECTORS_VIEW -> PrimaryMode.VIDEO
            else -> PrimaryMode.MORE
        }
        _uiState.update {
            it.copy(
                primaryMode = if (mappedPrimary == PrimaryMode.VIDEO) PrimaryMode.VIDEO else PrimaryMode.PHOTO,
                subMode = subMode,
                showMoreSheet = false
            )
        }
        rebindCurrent()
    }

    fun swipeMode(direction: Int) {
        val order = listOf(
            PrimaryMode.PHOTO,
            PrimaryMode.VIDEO,
            PrimaryMode.PORTRAIT,
            PrimaryMode.NIGHT,
            PrimaryMode.PRO
        )
        val currentIdx = order.indexOf(_uiState.value.primaryMode).let { if (it < 0) 0 else it }
        val nextIdx = (currentIdx + direction).coerceIn(0, order.lastIndex)
        if (nextIdx != currentIdx) {
            selectPrimaryMode(order[nextIdx])
        }
    }

    fun flipCamera() {
        val nextFacing = if (_uiState.value.lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        _uiState.update { it.copy(lensFacing = nextFacing) }
        rebindCurrent()
    }

    fun setZoomRatio(ratio: Float) {
        val caps = _uiState.value.capabilities
        val clamped = ratio.coerceIn(caps.minZoom, caps.maxZoom)
        cameraController.setZoomRatio(clamped)
        _uiState.update { it.copy(currentZoom = clamped) }
    }

    fun tapToFocus(xPx: Float, yPx: Float, viewW: Float, viewH: Float, lockAeAf: Boolean) {
        cameraController.focusAtPoint(xPx, yPx, lockAeAf)
        val nx = (xPx / viewW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
        val ny = (yPx / viewH.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
        _uiState.update {
            it.copy(
                focusIndicator = FocusIndicatorState(
                    normalizedX = nx,
                    normalizedY = ny,
                    isLocked = lockAeAf,
                    exposureIndex = it.focusIndicator?.exposureIndex ?: 0,
                    visible = true
                )
            )
        }
        focusHideJob?.cancel()
        if (!lockAeAf) {
            focusHideJob = viewModelScope.launch {
                delay(2800)
                _uiState.update { it.copy(focusIndicator = null) }
            }
        }
    }

    fun adjustExposureFromSwipe(deltaRatio: Float) {
        val range = _uiState.value.capabilities.exposureCompensationRange
        if (range.upper <= range.lower) return
        val current = _uiState.value.focusIndicator?.exposureIndex ?: 0
        val span = (range.upper - range.lower).coerceAtLeast(1)
        val step = (deltaRatio * span * 0.8f).toInt()
        val next = (current + step).coerceIn(range.lower, range.upper)
        cameraController.setExposureCompensation(next)
        _uiState.update { st ->
            st.copy(
                focusIndicator = st.focusIndicator?.copy(exposureIndex = next)
            )
        }
    }

    fun cycleFlash() {
        val next = when (_uiState.value.flashMode) {
            FlashModeOption.OFF -> FlashModeOption.AUTO
            FlashModeOption.AUTO -> FlashModeOption.ON
            FlashModeOption.ON -> FlashModeOption.TORCH
            FlashModeOption.TORCH -> FlashModeOption.OFF
        }
        _uiState.update { it.copy(flashMode = next) }
        cameraController.updateFlashMode(next)
    }

    fun cycleTimer() {
        val values = TimerOption.entries
        val next = values[(values.indexOf(_uiState.value.timerOption) + 1) % values.size]
        _uiState.update { it.copy(timerOption = next) }
    }

    fun cycleAspectRatio() {
        val values = AspectRatioOption.entries
        val next = values[(values.indexOf(_uiState.value.aspectRatio) + 1) % values.size]
        viewModelScope.launch { prefsRepo.setAspectRatio(next) }
        _uiState.update { it.copy(aspectRatio = next) }
        rebindCurrent()
    }

    fun cycleGridMode() {
        val values = GridMode.entries
        val next = values[(values.indexOf(_uiState.value.gridMode) + 1) % values.size]
        viewModelScope.launch { prefsRepo.setGridMode(next) }
    }

    fun toggleLevel() {
        val next = !_uiState.value.levelEnabled
        viewModelScope.launch { prefsRepo.setLevelEnabled(next) }
    }

    fun toggleMotionPhoto() {
        val next = !_uiState.value.motionPhotoEnabled
        viewModelScope.launch { prefsRepo.setMotionPhotoEnabled(next) }
    }

    fun toggleLocationTagging() {
        val next = !_uiState.value.saveLocationEnabled
        viewModelScope.launch { prefsRepo.setSaveLocationEnabled(next) }
    }

    fun toggleAiAutoEnhance() {
        val next = !_uiState.value.aiAutoEnhanceEnabled
        viewModelScope.launch { prefsRepo.setAiAutoEnhanceEnabled(next) }
    }

    fun toggleCompositionGuide() {
        val next = !_uiState.value.compositionGuideEnabled
        viewModelScope.launch { prefsRepo.setCompositionGuideEnabled(next) }
    }

    fun updateProSettings(newSettings: ProSettings) {
        val rawChanged = newSettings.rawEnabled != _uiState.value.proSettings.rawEnabled
        _uiState.update { it.copy(proSettings = newSettings) }
        aiAnalyzer.histogramActive = _uiState.value.primaryMode == PrimaryMode.PRO && newSettings.histogramEnabled
        if (rawChanged) {
            rebindCurrent()
        } else {
            cameraController.applyProControls(newSettings, _uiState.value.capabilities)
        }
        syncGlRenderParams()
    }

    fun updateVideoSettings(newSettings: VideoSettings) {
        val needsRebind = newSettings.resolution != _uiState.value.videoSettings.resolution ||
            newSettings.fps != _uiState.value.videoSettings.fps ||
            newSettings.stabilization != _uiState.value.videoSettings.stabilization
        _uiState.update { it.copy(videoSettings = newSettings) }
        syncGlRenderParams()
        if (needsRebind) rebindCurrent()
    }

    fun selectFilter(preset: FilterPreset) {
        viewModelScope.launch { prefsRepo.setFilterPreset(preset) }
        _uiState.update { it.copy(filterPreset = preset) }
        syncGlRenderParams()
    }

    fun updateEffectSettings(effects: EffectSettings) {
        _uiState.update { it.copy(effectSettings = effects) }
        syncGlRenderParams()
    }

    fun updateBeautySettings(beauty: BeautySettings) {
        _uiState.update { it.copy(beautySettings = beauty) }
        syncGlRenderParams()
    }

    fun updatePortraitBlur(strength: Float) {
        _uiState.update { it.copy(portraitBlurStrength = strength.coerceIn(0f, 1f)) }
        syncGlRenderParams()
    }

    fun setShowCreativeDrawer(show: Boolean) {
        _uiState.update { it.copy(showCreativeDrawer = show, showMoreSheet = false, showSettingsSheet = false) }
    }

    fun setShowMoreSheet(show: Boolean) {
        _uiState.update { it.copy(showMoreSheet = show, showCreativeDrawer = false, showSettingsSheet = false) }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = show, showCreativeDrawer = false, showMoreSheet = false) }
    }

    private fun syncGlRenderParams() {
        val st = _uiState.value
        val firstFace = st.detectedFaces.firstOrNull()
        val hasFace = firstFace != null
        val cx = firstFace?.boundingBoxNormalized?.centerX() ?: 0.5f
        val cy = firstFace?.boundingBoxNormalized?.centerY() ?: 0.45f
        val radius = firstFace?.boundingBoxNormalized?.width()?.let { it * 0.72f } ?: 0.26f

        val isPortraitActive = st.primaryMode == PrimaryMode.PORTRAIT ||
            st.subMode == SubMode.PORTRAIT_VIDEO ||
            st.subMode == SubMode.CINEMATIC_VIDEO

        val blur = if (isPortraitActive) st.portraitBlurStrength else 0f
        val horRad = if (st.videoSettings.horizontalLock && isVideoActive()) {
            // A horizontal selfie mirror reverses rotation direction in screen space.
            val direction = if (st.lensFacing == CameraSelector.LENS_FACING_FRONT) 1.0 else -1.0
            Math.toRadians(st.horizonRollDegrees.toDouble() * direction).toFloat()
        } else 0f

        val autoEnh = if (st.aiAutoEnhanceEnabled && st.aiSceneType != AiSceneType.NONE) 0.75f else 0f

        surfaceProcessor.updateRenderParams(
            GlRenderParams(
                filterPreset = st.filterPreset,
                effectSettings = st.effectSettings,
                beautySettings = st.beautySettings,
                portraitBlurStrength = blur,
                faceCenterX = cx,
                faceCenterY = cy,
                faceRadius = radius,
                hasFace = hasFace,
                horizontalLockRad = horRad,
                autoEnhanceStrength = autoEnh,
                mirrorHorizontal = st.lensFacing == CameraSelector.LENS_FACING_FRONT
            )
        )
    }

    private fun isVideoActive(): Boolean {
        val st = _uiState.value
        return st.primaryMode == PrimaryMode.VIDEO || st.subMode in setOf(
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

    fun onShutterPressed(hasAudioPermission: Boolean) {
        checkStorage()
        if (_uiState.value.isStorageFull) return

        val st = _uiState.value
        if (st.subMode == SubMode.PANORAMA) {
            togglePanoramaCapture()
            return
        }

        if (isVideoActive()) {
            if (st.isRecording) {
                stopVideo()
            } else {
                startVideo(hasAudioPermission)
            }
            return
        }

        val delaySec = st.timerOption.seconds
        if (delaySec > 0) {
            if (timerJob?.isActive == true) {
                timerJob?.cancel()
                _uiState.update { it.copy(countdownRemaining = 0) }
                return
            }
            timerJob = viewModelScope.launch {
                for (sec in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = sec) }
                    delay(1000)
                }
                _uiState.update { it.copy(countdownRemaining = 0) }
                captureSinglePhoto()
            }
        } else {
            captureSinglePhoto()
        }
    }

    private fun captureSinglePhoto() {
        val st = _uiState.value
        _uiState.update { it.copy(shutterFlashPulse = System.currentTimeMillis()) }

        viewModelScope.launch {
            if (st.primaryMode == PrimaryMode.PRO && st.proSettings.rawEnabled && st.capabilities.supportsRaw) {
                val dngUri = storageRepo.createPhotoOutputUri("dng", "image/x-adobe-dng")
                cameraController.captureRawIfEnabled(dngUri)
            }

            val finalBitmap = if (st.primaryMode == PrimaryMode.NIGHT && !st.capabilities.supportsNightExtension) {
                val frames = mutableListOf<Bitmap>()
                repeat(3) {
                    cameraController.captureBitmap(applyGpuShader = true, maxDimension = 1920)?.let { frames.add(it) }
                }
                (BurstAndPanoramaEngine.stackNightFrames(frames) ?: frames.firstOrNull()).also { result ->
                    frames.forEach { frame -> if (frame !== result) frame.recycle() }
                }
            } else {
                val raw = cameraController.captureBitmap(applyGpuShader = true)
                if (raw != null && st.subMode == SubMode.QR_DOC) {
                    aiAnalyzer.enhanceDocumentBitmap(raw).also { enhanced ->
                        if (enhanced !== raw) raw.recycle()
                    }
                } else {
                    raw
                }
            }

            if (finalBitmap != null) {
                val targetUri = if (st.systemIntentType == SystemCaptureIntentType.IMAGE_CAPTURE) {
                    st.systemOutputUri
                } else null

                val savedUri = storageRepo.saveBitmapToGallery(
                    bitmap = finalBitmap,
                    externalTargetUri = targetUri
                )

                _uiState.update {
                    it.copy(
                        lastCapturedUri = savedUri ?: it.lastCapturedUri,
                        lastCapturedThumbnail = finalBitmap,
                        isCapturedVideo = false,
                        pendingSystemReturnUri = if (st.systemIntentType == SystemCaptureIntentType.IMAGE_CAPTURE) savedUri else null,
                        pendingSystemReturnBitmap = if (st.systemIntentType == SystemCaptureIntentType.IMAGE_CAPTURE) finalBitmap else null
                    )
                }
            }
        }
    }

    fun startBurstCapture() {
        val st = _uiState.value
        if (isVideoActive() || st.subMode == SubMode.PANORAMA || st.isStorageFull) return
        if (burstJob?.isActive == true) return

        val frames = mutableListOf<Bitmap>()
        _uiState.update { it.copy(isBursting = true, burstCount = 0) }
        burstJob = viewModelScope.launch {
            while (isActive && frames.size < 10) {
                val bmp = cameraController.captureBitmap(applyGpuShader = true, maxDimension = 1600)
                if (bmp != null) {
                    frames.add(bmp)
                    _uiState.update { it.copy(burstCount = frames.size) }
                }
                delay(140)
            }
        }
        burstJob?.invokeOnCompletion {
            if (frames.isNotEmpty()) {
                viewModelScope.launch {
                    val candidates = BurstAndPanoramaEngine.evaluateBurstCandidates(frames)
                    val groupComposite = if ((candidates.firstOrNull()?.faceCount ?: 0) >= 2) {
                        BurstAndPanoramaEngine.createGroupPhotoComposite(frames)
                    } else null
                    _uiState.update {
                        it.copy(
                            isBursting = false,
                            burstCount = 0,
                            burstCandidates = candidates,
                            groupPhotoPreview = groupComposite
                        )
                    }
                }
            } else {
                _uiState.update { it.copy(isBursting = false, burstCount = 0) }
            }
        }
    }

    fun stopBurstCapture() {
        burstJob?.cancel()
        burstJob = null
    }

    fun saveBurstSelection(bitmap: Bitmap) {
        val current = _uiState.value
        val temporaryBitmaps = current.burstCandidates.map { it.bitmap }
            .filter { it !== bitmap } +
            listOfNotNull(current.groupPhotoPreview?.takeIf { it !== bitmap })
        viewModelScope.launch {
            val uri = storageRepo.saveBitmapToGallery(bitmap)
            _uiState.update {
                it.copy(
                    lastCapturedUri = uri ?: it.lastCapturedUri,
                    lastCapturedThumbnail = bitmap,
                    burstCandidates = emptyList(),
                    groupPhotoPreview = null
                )
            }
            // Let Compose detach the old image references before recycling their pixels.
            delay(120)
            temporaryBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    fun dismissBurstReview() {
        val current = _uiState.value
        val temporaryBitmaps = current.burstCandidates.map { it.bitmap } +
            listOfNotNull(current.groupPhotoPreview)
        _uiState.update { it.copy(burstCandidates = emptyList(), groupPhotoPreview = null) }
        viewModelScope.launch {
            delay(120)
            temporaryBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun togglePanoramaCapture() {
        if (_uiState.value.isPanoramaCapturing) {
            panoramaJob?.cancel()
            panoramaJob = null
            val captured = panoramaFrames.toList()
            panoramaFrames.clear()
            _uiState.update { it.copy(isPanoramaCapturing = false, panoramaFrameCount = 0) }
            viewModelScope.launch {
                val stitched = runCatching {
                    BurstAndPanoramaEngine.stitchPanorama(captured)
                }.getOrNull()
                captured.forEach { frame ->
                    if (frame !== stitched && !frame.isRecycled) frame.recycle()
                }
                if (stitched != null) {
                    val uri = storageRepo.saveBitmapToGallery(stitched)
                    _uiState.update {
                        it.copy(
                            lastCapturedUri = uri ?: it.lastCapturedUri,
                            lastCapturedThumbnail = stitched
                        )
                    }
                }
            }
        } else {
            panoramaFrames.clear()
            _uiState.update { it.copy(isPanoramaCapturing = true, panoramaFrameCount = 0) }
            panoramaJob = viewModelScope.launch {
                while (isActive && panoramaFrames.size < 9) {
                    val bmp = cameraController.captureBitmap(applyGpuShader = true, maxDimension = 1280)
                    if (bmp != null) {
                        panoramaFrames.add(bmp)
                        _uiState.update { it.copy(panoramaFrameCount = panoramaFrames.size) }
                    }
                    delay(480)
                }
                if (_uiState.value.isPanoramaCapturing) {
                    togglePanoramaCapture()
                }
            }
        }
    }

    private fun startVideo(hasAudioPermission: Boolean) {
        val st = _uiState.value
        cameraController.startVideoRecording(
            subMode = st.subMode,
            videoSettings = st.videoSettings,
            hasAudioPermission = hasAudioPermission,
            externalTargetUri = if (st.systemIntentType == SystemCaptureIntentType.VIDEO_CAPTURE) st.systemOutputUri else null,
            onStarted = {
                _uiState.update { it.copy(isRecording = true, isRecordingPaused = false, recordingDurationMs = 0L) }
            },
            onDurationTick = { ms ->
                _uiState.update { it.copy(recordingDurationMs = ms) }
            },
            onFinalized = { uri ->
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        isRecordingPaused = false,
                        recordingDurationMs = 0L,
                        lastCapturedUri = uri ?: it.lastCapturedUri,
                        isCapturedVideo = true,
                        pendingSystemReturnUri = if (st.systemIntentType == SystemCaptureIntentType.VIDEO_CAPTURE) uri else null
                    )
                }
            },
            onError = {
                _uiState.update { it.copy(isRecording = false, isRecordingPaused = false, recordingDurationMs = 0L) }
            }
        )
    }

    fun togglePauseResumeVideo() {
        val nextPause = !_uiState.value.isRecordingPaused
        cameraController.pauseOrResumeVideo(nextPause)
        _uiState.update { it.copy(isRecordingPaused = nextPause) }
    }

    fun stopVideo() {
        val st = _uiState.value
        cameraController.stopVideoRecording(
            externalTargetUri = if (st.systemIntentType == SystemCaptureIntentType.VIDEO_CAPTURE) st.systemOutputUri else null
        ) { uri ->
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isRecordingPaused = false,
                    recordingDurationMs = 0L,
                    lastCapturedUri = uri ?: it.lastCapturedUri,
                    isCapturedVideo = true,
                    pendingSystemReturnUri = if (st.systemIntentType == SystemCaptureIntentType.VIDEO_CAPTURE) uri else null
                )
            }
        }
    }

    fun captureSnapshotDuringVideo() {
        viewModelScope.launch {
            val bmp = cameraController.captureBitmap(applyGpuShader = true) ?: return@launch
            val uri = storageRepo.saveBitmapToGallery(bmp)
            _uiState.update {
                it.copy(
                    shutterFlashPulse = System.currentTimeMillis(),
                    lastCapturedUri = uri ?: it.lastCapturedUri,
                    lastCapturedThumbnail = bmp
                )
            }
        }
    }

    fun clearSystemReturn() {
        _uiState.update { it.copy(pendingSystemReturnUri = null, pendingSystemReturnBitmap = null) }
    }

    // --- Editor AI & AI Background Studio ---

    fun openEditorWithLatestOrPicked(uri: Uri? = _uiState.value.lastCapturedUri) {
        val thumb = _uiState.value.lastCapturedThumbnail
        if (uri != null) {
            viewModelScope.launch {
                val loaded = storageRepo.loadBitmapFromUri(uri) ?: thumb
                if (loaded != null) {
                    _uiState.update {
                        it.copy(
                            showEditorScreen = true,
                            editorCurrentBitmap = loaded,
                            editorUndoStack = emptyList(),
                            editorRedoStack = emptyList(),
                            editorIsPngTransparent = false,
                            aiEditorState = AiEditorUiState.Idle
                        )
                    }
                }
            }
        } else if (thumb != null) {
            _uiState.update {
                it.copy(
                    showEditorScreen = true,
                    editorCurrentBitmap = thumb,
                    editorUndoStack = emptyList(),
                    editorRedoStack = emptyList(),
                    editorIsPngTransparent = false,
                    aiEditorState = AiEditorUiState.Idle
                )
            }
        }
    }

    fun loadPickedPhotoIntoEditor(uri: Uri) {
        viewModelScope.launch {
            val bmp = storageRepo.loadBitmapFromUri(uri) ?: return@launch
            _uiState.update {
                it.copy(
                    showEditorScreen = true,
                    editorCurrentBitmap = bmp,
                    editorUndoStack = emptyList(),
                    editorRedoStack = emptyList(),
                    editorIsPngTransparent = false,
                    aiEditorState = AiEditorUiState.Idle
                )
            }
        }
    }

    fun closeEditor() {
        cancelAiEdit()
        _uiState.update { it.copy(showEditorScreen = false) }
    }

    fun grantGeminiConsent() {
        viewModelScope.launch { prefsRepo.setGeminiConsentAccepted(true) }
        val pending = _uiState.value.pendingCloudEditAction
        _uiState.update { it.copy(geminiConsentAccepted = true, showConsentDialog = false, pendingCloudEditAction = null) }
        pending?.invoke()
    }

    fun dismissConsentDialog() {
        _uiState.update { it.copy(showConsentDialog = false, pendingCloudEditAction = null) }
    }

    fun runAiEditAction(
        action: AiEditAction,
        customDetail: String = "",
        brushStrokes: List<List<Pair<Float, Float>>> = emptyList()
    ) {
        val runBlock = {
            val current = _uiState.value.editorCurrentBitmap
            if (current != null) {
                aiJob?.cancel()
                aiJob = viewModelScope.launch {
                    _uiState.update { it.copy(aiEditorState = AiEditorUiState.Loading) }
                    val res = geminiRepo.applyAiEdit(current, action, customDetail, brushStrokes)
                    res.onSuccess { newBmp ->
                        _uiState.update { st ->
                            st.copy(
                                editorUndoStack = st.editorUndoStack + current,
                                editorRedoStack = emptyList(),
                                editorCurrentBitmap = newBmp,
                                editorIsPngTransparent = false,
                                aiEditorState = AiEditorUiState.Idle
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(aiEditorState = AiEditorUiState.Error(err.message ?: "Gagal memproses AI."))
                        }
                    }
                }
            }
        }

        if (_uiState.value.geminiConsentAccepted) {
            runBlock()
        } else {
            _uiState.update { it.copy(showConsentDialog = true, pendingCloudEditAction = runBlock) }
        }
    }

    fun runBackgroundStudio(preset: StudioBackgroundPreset, customPrompt: String = "") {
        val runBlock = {
            val current = _uiState.value.editorCurrentBitmap
            if (current != null) {
                aiJob?.cancel()
                aiJob = viewModelScope.launch {
                    _uiState.update { it.copy(aiEditorState = AiEditorUiState.Loading) }
                    val res = geminiRepo.applyBackgroundStudio(current, preset, customPrompt)
                    res.onSuccess { newBmp ->
                        _uiState.update { st ->
                            st.copy(
                                editorUndoStack = st.editorUndoStack + current,
                                editorRedoStack = emptyList(),
                                editorCurrentBitmap = newBmp,
                                editorIsPngTransparent = preset == StudioBackgroundPreset.TRANSPARENT_PNG,
                                aiEditorState = AiEditorUiState.Idle
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(aiEditorState = AiEditorUiState.Error(err.message ?: "Gagal mengganti latar."))
                        }
                    }
                }
            }
        }

        if (preset == StudioBackgroundPreset.TRANSPARENT_PNG || _uiState.value.geminiConsentAccepted) {
            runBlock()
        } else {
            _uiState.update { it.copy(showConsentDialog = true, pendingCloudEditAction = runBlock) }
        }
    }

    fun cancelAiEdit() {
        aiJob?.cancel()
        aiJob = null
        _uiState.update { it.copy(aiEditorState = AiEditorUiState.Idle) }
    }

    fun undoEditor() {
        _uiState.update { st ->
            val prev = st.editorUndoStack.lastOrNull() ?: return@update st
            val cur = st.editorCurrentBitmap ?: return@update st
            st.copy(
                editorCurrentBitmap = prev,
                editorUndoStack = st.editorUndoStack.dropLast(1),
                editorRedoStack = st.editorRedoStack + cur
            )
        }
    }

    fun redoEditor() {
        _uiState.update { st ->
            val next = st.editorRedoStack.lastOrNull() ?: return@update st
            val cur = st.editorCurrentBitmap ?: return@update st
            st.copy(
                editorCurrentBitmap = next,
                editorUndoStack = st.editorUndoStack + cur,
                editorRedoStack = st.editorRedoStack.dropLast(1)
            )
        }
    }

    fun saveEditorCopy(onSaved: () -> Unit) {
        val st = _uiState.value
        val bmp = st.editorCurrentBitmap ?: return
        viewModelScope.launch {
            val uri = storageRepo.saveBitmapToGallery(
                bitmap = bmp,
                isPngTransparent = st.editorIsPngTransparent
            )
            if (uri != null) {
                _uiState.update {
                    it.copy(
                        lastCapturedUri = uri,
                        lastCapturedThumbnail = bmp,
                        showEditorScreen = false
                    )
                }
                onSaved()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraBindJob?.cancel()
        cameraBindJob = null
        burstJob?.cancel()
        panoramaJob?.cancel()
        timerJob?.cancel()
        _uiState.value.burstCandidates.forEach {
            if (!it.bitmap.isRecycled) it.bitmap.recycle()
        }
        _uiState.value.groupPhotoPreview?.let { if (!it.isRecycled) it.recycle() }
        panoramaFrames.forEach { if (!it.isRecycled) it.recycle() }
        panoramaFrames.clear()
        sensorManager.stop()
        cameraController.release()
        surfaceProcessor.release()
        aiAnalyzer.release()
    }
}
