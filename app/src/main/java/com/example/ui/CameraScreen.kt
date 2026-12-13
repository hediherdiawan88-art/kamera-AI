package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.MotionPhotosOn
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AiSceneType
import com.example.model.AspectRatioOption
import com.example.model.FlashModeOption
import com.example.model.PrimaryMode
import com.example.model.SubMode
import com.example.model.ThermalStateLevel
import com.example.model.TimerOption
import com.example.ui.theme.LensaAiTeal
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaBlack
import com.example.ui.theme.LensaRecordRed
import com.example.ui.theme.LensaSurfaceElevated
import com.example.ui.theme.LensaSurfaceGlass
import com.example.ui.theme.LensaTextPrimary
import com.example.ui.theme.LensaTextSecondary
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onSystemMediaConfirmed: () -> Unit,
    onSystemCancel: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    val initialGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) viewModel.loadPickedPhotoIntoEditor(uri) }
    )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionsLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    if (state.showEditorScreen) {
        AiEditorScreen(
            state = state,
            onClose = viewModel::closeEditor,
            onPickPhoto = viewModel::loadPickedPhotoIntoEditor,
            onUndo = viewModel::undoEditor,
            onRedo = viewModel::redoEditor,
            onSaveCopy = { viewModel.saveEditorCopy {} },
            onRunAiEdit = viewModel::runAiEditAction,
            onRunBackgroundStudio = viewModel::runBackgroundStudio,
            onCancelAi = viewModel::cancelAiEdit,
            onGrantConsent = viewModel::grantGeminiConsent,
            onDismissConsent = viewModel::dismissConsentDialog
        )
        return
    }

    BackHandler(
        enabled = state.showCreativeDrawer || state.showMoreSheet || state.showSettingsSheet || state.burstCandidates.isNotEmpty()
    ) {
        when {
            state.showCreativeDrawer -> viewModel.setShowCreativeDrawer(false)
            state.showMoreSheet -> viewModel.setShowMoreSheet(false)
            state.showSettingsSheet -> viewModel.setShowSettingsSheet(false)
            state.burstCandidates.isNotEmpty() -> viewModel.dismissBurstReview()
        }
    }

    if (!hasCameraPermission) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(LensaBlack)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = LensaAmber,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.permission_camera_needed),
                    color = LensaTextPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        permissionsLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LensaAmber, contentColor = Color.Black),
                    modifier = Modifier.testTag("grant_camera_permission_btn")
                ) {
                    Text(stringResource(R.string.permission_grant))
                }
            }
        }
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val secondaryPreviewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (hasCameraPermission) {
            viewModel.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                secondaryPreview = if (state.subMode == SubMode.DUAL_CAMERA) secondaryPreviewView else null
            )
        }
    }

    // Re-bind when Dual Camera activates/deactivates so secondaryPreviewView is attached cleanly
    LaunchedEffect(state.subMode) {
        if (hasCameraPermission && state.subMode == SubMode.DUAL_CAMERA) {
            viewModel.bindCamera(lifecycleOwner, previewView, secondaryPreviewView)
        }
    }

    var flashPulseVisible by remember { mutableStateOf(false) }
    LaunchedEffect(state.shutterFlashPulse) {
        if (state.shutterFlashPulse > 0L) {
            flashPulseVisible = true
            delay(85)
            flashPulseVisible = false
        }
    }

    val isVideoActive = state.primaryMode == PrimaryMode.VIDEO || state.subMode in setOf(
        SubMode.SLOW_MOTION,
        SubMode.SUPER_SLOW_MOTION,
        SubMode.TIME_LAPSE,
        SubMode.HYPERLAPSE,
        SubMode.CINEMATIC_VIDEO,
        SubMode.PORTRAIT_VIDEO,
        SubMode.DUAL_CAMERA,
        SubMode.DIRECTORS_VIEW
    )

    var viewfinderSize by remember { mutableStateOf(IntSize(1, 1)) }
    var swipeAccumX by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LensaBlack)
    ) {
        val isLandscape = maxWidth > maxHeight

        // Fullscreen or Aspect-Ratio Viewfinder Container
        val ratioModifier = when (state.aspectRatio) {
            AspectRatioOption.FULL -> Modifier.fillMaxSize()
            AspectRatioOption.RATIO_16_9 -> Modifier
                .fillMaxWidth()
                .aspectRatio(if (isLandscape) 16f / 9f else 9f / 16f)
            AspectRatioOption.RATIO_4_3 -> Modifier
                .fillMaxWidth()
                .aspectRatio(if (isLandscape) 4f / 3f else 3f / 4f)
            AspectRatioOption.RATIO_1_1 -> Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
        ) {
            Box(
                modifier = ratioModifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(if (state.aspectRatio == AspectRatioOption.FULL) 0.dp else 18.dp))
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) {
                                viewModel.setZoomRatio(state.currentZoom * zoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.tapToFocus(
                                    offset.x,
                                    offset.y,
                                    viewfinderSize.width.toFloat(),
                                    viewfinderSize.height.toFloat(),
                                    lockAeAf = false
                                )
                            },
                            onLongPress = { offset ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.tapToFocus(
                                    offset.x,
                                    offset.y,
                                    viewfinderSize.width.toFloat(),
                                    viewfinderSize.height.toFloat(),
                                    lockAeAf = true
                                )
                            }
                        )
                    }
                    .pointerInput(state.isRecording) {
                        if (!state.isRecording) {
                            detectHorizontalDragGestures(
                                onDragStart = { swipeAccumX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    swipeAccumX += dragAmount
                                },
                                onDragEnd = {
                                    if (swipeAccumX > 120f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.swipeMode(-1)
                                    } else if (swipeAccumX < -120f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.swipeMode(1)
                                    }
                                    swipeAccumX = 0f
                                }
                            )
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                // Dual Camera PiP Secondary Preview
                if (state.subMode == SubMode.DUAL_CAMERA) {
                    AndroidView(
                        factory = { secondaryPreviewView },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 72.dp, end = 16.dp)
                            .size(width = 104.dp, height = 148.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    )
                }

                // Cinematic 21:9 letterbox bars
                if (state.subMode == SubMode.CINEMATIC_VIDEO) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .align(Alignment.TopCenter)
                            .background(LensaBlack)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .align(Alignment.BottomCenter)
                            .background(LensaBlack)
                    )
                }

                ViewfinderGridOverlay(gridMode = state.gridMode)

                CompositionAndAiOverlay(
                    levelEnabled = state.levelEnabled,
                    compositionGuideEnabled = state.compositionGuideEnabled,
                    horizonRollDegrees = state.horizonRollDegrees,
                    faces = state.detectedFaces,
                    barcodes = state.detectedBarcodes,
                    focusIndicator = state.focusIndicator,
                    onExposureDrag = viewModel::adjustExposureFromSwipe
                )

                CountdownOverlay(secondsRemaining = state.countdownRemaining)

                if (state.isPanoramaCapturing) {
                    PanoramaGuideBar(
                        frameCount = state.panoramaFrameCount,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp)
                    )
                }

                // Pro Mode Live Histogram
                if (state.primaryMode == PrimaryMode.PRO && state.proSettings.histogramEnabled) {
                    ProHistogramOverlay(
                        bins = state.histogram,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 64.dp, end = 14.dp)
                    )
                }

                // Subtle Shutter Flash Pulse
                if (flashPulseVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                }
            }
        }

        // Top Minimal Control Strip (Icons Only + Numeric Indicators)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(LensaSurfaceGlass)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                if (state.capabilities.hasFlash) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleFlash()
                        },
                        modifier = Modifier.testTag("top_flash_btn")
                    ) {
                        Icon(
                            imageVector = when (state.flashMode) {
                                FlashModeOption.OFF -> Icons.Filled.FlashOff
                                FlashModeOption.AUTO -> Icons.Filled.FlashAuto
                                FlashModeOption.ON -> Icons.Filled.FlashOn
                                FlashModeOption.TORCH -> Icons.Filled.Highlight
                            },
                            contentDescription = stringResource(R.string.cd_flash),
                            tint = if (state.flashMode == FlashModeOption.OFF) LensaTextPrimary else LensaAmber
                        )
                    }
                }

                if (!isVideoActive) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleTimer()
                        },
                        modifier = Modifier.testTag("top_timer_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = stringResource(R.string.cd_timer),
                                tint = if (state.timerOption == TimerOption.OFF) LensaTextPrimary else LensaAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            if (state.timerOption != TimerOption.OFF) {
                                Text(
                                    text = state.timerOption.label,
                                    color = LensaAmber,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleAspectRatio()
                        },
                        modifier = Modifier.testTag("top_ratio_btn")
                    ) {
                        Text(
                            text = state.aspectRatio.label,
                            color = LensaTextPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    IconButton(
                        onClick = { viewModel.toggleMotionPhoto() },
                        modifier = Modifier.testTag("top_motion_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MotionPhotosOn,
                            contentDescription = "Motion Photo",
                            tint = if (state.motionPhotoEnabled) LensaAmber else LensaTextSecondary
                        )
                    }
                } else {
                    // Video Resolution + FPS compact numeric pill
                    Text(
                        text = "${state.videoSettings.resolution.label} ${state.videoSettings.fps}",
                        color = LensaAmber,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clickable { viewModel.setShowSettingsSheet(true) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("top_video_spec_pill")
                    )
                }
            }

            // Right Cluster: Recording timer / Subtle AI scene icon / Settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.isRecording) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(LensaRecordRed.copy(alpha = 0.88f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("recording_timer_badge")
                    ) {
                        Text(
                            text = formatDurationMs(state.recordingDurationMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else if (state.aiSceneType != AiSceneType.NONE) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(LensaSurfaceGlass)
                            .testTag("ai_scene_indicator")
                    ) {
                        Icon(
                            imageVector = iconForAiScene(state.aiSceneType),
                            contentDescription = stringResource(R.string.cd_ai_status),
                            tint = LensaAiTeal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.setShowSettingsSheet(true) },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(LensaSurfaceGlass)
                        .testTag("top_settings_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = LensaTextPrimary
                    )
                }
            }
        }

        // Critical System Warnings ONLY (Storage Full / Overheating)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
        ) {
            if (state.isStorageFull) {
                CriticalWarningPill(stringResource(R.string.warning_storage_full))
            }
            if (state.thermalState == ThermalStateLevel.HOT) {
                Spacer(modifier = Modifier.height(4.dp))
                CriticalWarningPill(stringResource(R.string.warning_overheating))
            }
        }

        // Bottom / Side Ergonomic Camera Controls
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            // Portrait / Cinematic Background Blur Slider
            if (state.primaryMode == PrimaryMode.PORTRAIT || state.subMode == SubMode.PORTRAIT_VIDEO || state.subMode == SubMode.CINEMATIC_VIDEO) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(LensaSurfaceGlass)
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.BlurOn, contentDescription = null, tint = LensaAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Slider(
                        value = state.portraitBlurStrength,
                        onValueChange = viewModel::updatePortraitBlur,
                        colors = SliderDefaults.colors(
                            thumbColor = LensaAmber,
                            activeTrackColor = LensaAmber,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("portrait_blur_slider")
                    )
                }
            }

            // Pro Mode Manual Dial Bar
            if (state.primaryMode == PrimaryMode.PRO) {
                ProControlsBar(
                    proSettings = state.proSettings,
                    capabilities = state.capabilities,
                    onUpdatePro = viewModel::updateProSettings,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // Dynamic Lens Zoom Presets (0.6x / 1x / 2x / 5x)
            if (state.capabilities.zoomPresets.size > 1 || state.currentZoom != 1f) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(LensaSurfaceGlass)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    state.capabilities.zoomPresets.forEach { preset ->
                        val isSelected = kotlin.math.abs(state.currentZoom - preset.ratio) < 0.15f
                        Text(
                            text = if (isSelected) "${"%.1f".format(state.currentZoom).removeSuffix(".0")}x" else preset.label,
                            color = if (isSelected) LensaAmber else LensaTextPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) LensaAmber.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setZoomRatio(preset.ratio)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("zoom_preset_${preset.label}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Mode Selector Strip (Hidden while recording unless Director's View)
            if (!state.isRecording) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    items(PrimaryMode.entries) { mode ->
                        val isSelected = state.primaryMode == mode && state.subMode == SubMode.NONE
                        val displayLabel = if (mode == PrimaryMode.MORE && state.subMode != SubMode.NONE) {
                            state.subMode.label
                        } else if (mode == PrimaryMode.VIDEO && state.subMode != SubMode.NONE) {
                            state.subMode.label
                        } else {
                            mode.label
                        }
                        val active = isSelected ||
                            (state.subMode != SubMode.NONE && (mode == PrimaryMode.MORE || (isVideoActive && mode == PrimaryMode.VIDEO)))

                        Text(
                            text = displayLabel,
                            color = if (active) LensaAmber else LensaTextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectPrimaryMode(mode)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Main Shutter Controls: Portrait Bottom Row vs Landscape Right Rail
            if (isLandscape) {
                // In Landscape, place main shutter/flip/gallery along the right side via parent Box alignment
                Spacer(modifier = Modifier.height(4.dp))
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    if (state.isRecording) {
                        IconButton(
                            onClick = viewModel::togglePauseResumeVideo,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(LensaSurfaceGlass)
                                .testTag("video_pause_resume_btn")
                        ) {
                            Icon(
                                imageVector = if (state.isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = stringResource(
                                    if (state.isRecordingPaused) R.string.cd_record_resume else R.string.cd_record_pause
                                ),
                                tint = LensaTextPrimary
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(LensaSurfaceElevated)
                                .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clickable {
                                    if (state.lastCapturedUri != null || state.lastCapturedThumbnail != null) {
                                        viewModel.openEditorWithLatestOrPicked()
                                    } else {
                                        initialGalleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                }
                                .testTag("gallery_thumb_btn")
                        ) {
                            val thumb = state.lastCapturedThumbnail
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_gallery),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = stringResource(R.string.cd_gallery),
                                    tint = LensaTextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    if (!state.isRecording) {
                        IconButton(
                            onClick = { viewModel.setShowCreativeDrawer(true) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(LensaSurfaceGlass)
                                .testTag("open_creative_drawer_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FilterVintage,
                                contentDescription = stringResource(R.string.cd_filters_beauty),
                                tint = if (state.beautySettings.enabled || state.filterPreset.name != "NATURAL") LensaAmber else LensaTextPrimary
                            )
                        }
                    }

                    val shutterScale by animateFloatAsState(
                        targetValue = if (state.isBursting) 0.9f else 1f,
                        animationSpec = spring(),
                        label = "shutter_scale"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(78.dp)
                            .scale(shutterScale)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .pointerInput(isVideoActive, hasAudioPermission) {
                                detectTapGestures(
                                    onTap = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.onShutterPressed(hasAudioPermission)
                                    },
                                    onLongPress = {
                                        if (!isVideoActive) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.startBurstCapture()
                                        }
                                    },
                                    onPress = {
                                        tryAwaitRelease()
                                        if (state.isBursting) {
                                            viewModel.stopBurstCapture()
                                        }
                                    }
                                )
                            }
                            .testTag("shutter_button")
                    ) {
                        if (isVideoActive) {
                            Box(
                                modifier = Modifier
                                    .size(if (state.isRecording) 28.dp else 58.dp)
                                    .clip(RoundedCornerShape(if (state.isRecording) 8.dp else 29.dp))
                                    .background(LensaRecordRed)
                            )
                        } else if (state.isBursting) {
                            Text(
                                text = "${state.burstCount}",
                                color = LensaAmber,
                                style = MaterialTheme.typography.titleMedium
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isPanoramaCapturing) LensaAmber else Color.White)
                            )
                        }
                    }

                    if (state.isRecording && state.subMode != SubMode.DIRECTORS_VIEW) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.captureSnapshotDuringVideo()
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(LensaSurfaceGlass)
                                .testTag("video_snapshot_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = stringResource(R.string.cd_snapshot),
                                tint = LensaTextPrimary
                            )
                        }
                    } else {
                        if (state.capabilities.hasFrontCamera) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.flipCamera()
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(LensaSurfaceGlass)
                                    .testTag("flip_camera_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cameraswitch,
                                    contentDescription = stringResource(R.string.cd_flip_camera),
                                    tint = LensaTextPrimary
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(52.dp))
                        }
                    }
                }
            }
        }

        // Ergonomic Landscape Right Rail
        if (isLandscape) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .padding(end = 18.dp, top = 56.dp, bottom = 24.dp)
            ) {
                if (state.capabilities.hasFrontCamera) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.flipCamera()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(LensaSurfaceGlass)
                            .testTag("flip_camera_btn_land")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cameraswitch,
                            contentDescription = stringResource(R.string.cd_flip_camera),
                            tint = LensaTextPrimary
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .pointerInput(isVideoActive, hasAudioPermission) {
                            detectTapGestures(
                                onTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.onShutterPressed(hasAudioPermission)
                                },
                                onLongPress = {
                                    if (!isVideoActive) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.startBurstCapture()
                                    }
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    if (state.isBursting) {
                                        viewModel.stopBurstCapture()
                                    }
                                }
                            )
                        }
                        .testTag("shutter_button_land")
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isVideoActive && state.isRecording) 26.dp else 54.dp)
                            .clip(RoundedCornerShape(if (isVideoActive && state.isRecording) 8.dp else 27.dp))
                            .background(if (isVideoActive) LensaRecordRed else Color.White)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LensaSurfaceElevated)
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable {
                            if (state.lastCapturedUri != null || state.lastCapturedThumbnail != null) {
                                viewModel.openEditorWithLatestOrPicked()
                            } else {
                                initialGalleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        }
                        .testTag("gallery_thumb_btn_land")
                ) {
                    val thumb = state.lastCapturedThumbnail
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_gallery),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_gallery),
                            tint = LensaTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Slide-up Creative Filters / Effects / Beauty Drawer
        AnimatedVisibility(
            visible = state.showCreativeDrawer,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            CreativeDrawerSheet(
                selectedFilter = state.filterPreset,
                effectSettings = state.effectSettings,
                beautySettings = state.beautySettings,
                onSelectFilter = viewModel::selectFilter,
                onUpdateEffects = viewModel::updateEffectSettings,
                onUpdateBeauty = viewModel::updateBeautySettings,
                onClose = { viewModel.setShowCreativeDrawer(false) }
            )
        }

        // Slide-up More Modes Sheet
        AnimatedVisibility(
            visible = state.showMoreSheet,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MoreModesSheet(
                activeSubMode = state.subMode,
                capabilities = state.capabilities,
                onSelectSubMode = viewModel::selectSubMode,
                onClose = { viewModel.setShowMoreSheet(false) }
            )
        }

        // Slide-up Settings Sheet
        AnimatedVisibility(
            visible = state.showSettingsSheet,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            SettingsSheet(
                state = state,
                onCycleGrid = viewModel::cycleGridMode,
                onToggleLevel = viewModel::toggleLevel,
                onToggleMotionPhoto = viewModel::toggleMotionPhoto,
                onToggleAiEnhance = viewModel::toggleAiAutoEnhance,
                onToggleCompositionGuide = viewModel::toggleCompositionGuide,
                onToggleLocation = viewModel::toggleLocationTagging,
                onUpdateVideoSettings = viewModel::updateVideoSettings,
                onClose = { viewModel.setShowSettingsSheet(false) }
            )
        }

        // Burst Best Shot / Group Photo Review Sheet
        AnimatedVisibility(
            visible = state.burstCandidates.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BurstReviewSheet(
                candidates = state.burstCandidates,
                groupPhotoPreview = state.groupPhotoPreview,
                onSaveSelected = viewModel::saveBurstSelection,
                onDismiss = viewModel::dismissBurstReview
            )
        }

        state.cameraErrorMessage?.let { cameraErrorMessage ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(LensaSurfaceElevated.copy(alpha = 0.96f))
                    .padding(20.dp)
            ) {
                Text(
                    text = cameraErrorMessage,
                    color = LensaTextPrimary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = viewModel::retryCamera,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LensaAmber,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Coba lagi")
                }
            }
        }

        // System Camera Intent Confirm / Retake Overlay (ACTION_IMAGE_CAPTURE / ACTION_VIDEO_CAPTURE)
        if (state.systemIntentType != SystemCaptureIntentType.NONE &&
            (state.pendingSystemReturnUri != null || state.pendingSystemReturnBitmap != null)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LensaBlack)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                state.pendingSystemReturnBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 28.dp)
                ) {
                    IconButton(
                        onClick = viewModel::clearSystemReturn,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(LensaSurfaceElevated)
                            .testTag("system_retake_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Ulangi", tint = LensaTextPrimary)
                    }

                    IconButton(
                        onClick = onSystemMediaConfirmed,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(LensaAmber)
                            .testTag("system_confirm_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = "Gunakan", tint = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun CriticalWarningPill(message: String) {
    Text(
        text = message,
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LensaRecordRed.copy(alpha = 0.88f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

private fun iconForAiScene(scene: AiSceneType) = when (scene) {
    AiSceneType.LANDSCAPE -> Icons.Filled.Tune
    AiSceneType.FOOD -> Icons.Filled.Restaurant
    AiSceneType.ANIMAL -> Icons.Filled.Pets
    AiSceneType.PLANT -> Icons.Filled.LocalFlorist
    AiSceneType.NIGHT -> Icons.Filled.Nightlight
    else -> Icons.Filled.AutoAwesome
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
