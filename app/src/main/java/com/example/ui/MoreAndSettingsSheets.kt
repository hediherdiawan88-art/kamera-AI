package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MotionPhotosOn
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.VideoCameraBack
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WindPower
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.camera.video.Quality
import com.example.model.BurstCandidate
import com.example.model.DeviceCapabilities
import com.example.model.GridMode
import com.example.model.SubMode
import com.example.model.VideoResolutionOption
import com.example.model.VideoSettings
import com.example.ui.theme.LensaAiTeal
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaSurface
import com.example.ui.theme.LensaSurfaceElevated
import com.example.ui.theme.LensaTextPrimary
import com.example.ui.theme.LensaTextSecondary

private data class MoreModeItem(
    val subMode: SubMode,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreModesSheet(
    activeSubMode: SubMode,
    capabilities: DeviceCapabilities,
    onSelectSubMode: (SubMode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Only include modes supported by this device!
    val items = buildList {
        add(MoreModeItem(SubMode.PANORAMA, Icons.Filled.Panorama))
        if (capabilities.supportsMacro) {
            add(MoreModeItem(SubMode.MACRO, Icons.Filled.FilterCenterFocus))
        }
        add(MoreModeItem(SubMode.QR_DOC, Icons.Filled.QrCodeScanner))
        if (capabilities.supportsSlowMotion) {
            add(MoreModeItem(SubMode.SLOW_MOTION, Icons.Filled.SlowMotionVideo))
        }
        if (capabilities.supportsSuperSlowMotion) {
            add(MoreModeItem(SubMode.SUPER_SLOW_MOTION, Icons.Filled.Speed))
        }
        add(MoreModeItem(SubMode.TIME_LAPSE, Icons.Filled.Timelapse))
        add(MoreModeItem(SubMode.HYPERLAPSE, Icons.Filled.FastForward))
        add(MoreModeItem(SubMode.CINEMATIC_VIDEO, Icons.Filled.MovieFilter))
        add(MoreModeItem(SubMode.PORTRAIT_VIDEO, Icons.Filled.Portrait))
        if (capabilities.supportsDualCamera) {
            add(MoreModeItem(SubMode.DUAL_CAMERA, Icons.Filled.Cameraswitch))
        }
        add(MoreModeItem(SubMode.DIRECTORS_VIEW, Icons.Filled.VideoCameraBack))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(LensaSurface.copy(alpha = 0.95f))
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Lainnya",
                color = LensaTextPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("more_close_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = LensaTextPrimary)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            maxItemsInEachRow = 4,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items.forEach { item ->
                val selected = item.subMode == activeSubMode
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(76.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) LensaAmber.copy(alpha = 0.18f) else LensaSurfaceElevated)
                        .border(
                            width = if (selected) 1.5.dp else 0.dp,
                            color = if (selected) LensaAmber else Color.Transparent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectSubMode(item.subMode) }
                        .padding(vertical = 12.dp, horizontal = 6.dp)
                        .testTag("submode_${item.subMode.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.subMode.label,
                        tint = if (selected) LensaAmber else LensaTextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.subMode.label,
                        color = if (selected) LensaAmber else LensaTextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSheet(
    state: CameraUiState,
    onCycleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleMotionPhoto: () -> Unit,
    onToggleAiEnhance: () -> Unit,
    onToggleCompositionGuide: () -> Unit,
    onToggleLocation: () -> Unit,
    onUpdateVideoSettings: (VideoSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val caps = state.capabilities
    val supportedResOptions = buildList {
        if (caps.supportedVideoQualities.contains(Quality.HD)) add(VideoResolutionOption.HD_720)
        if (caps.supportedVideoQualities.contains(Quality.FHD)) add(VideoResolutionOption.FHD_1080)
        if (caps.supportedVideoQualities.contains(Quality.UHD)) {
            add(VideoResolutionOption.QHD_2K)
            add(VideoResolutionOption.UHD_4K)
        }
    }.ifEmpty { listOf(VideoResolutionOption.HD_720, VideoResolutionOption.FHD_1080) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(LensaSurface.copy(alpha = 0.96f))
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Pengaturan",
                color = LensaTextPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("settings_close_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = LensaTextPrimary)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Video Resolution & FPS (Capability-filtered)
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, tint = LensaAmber, modifier = Modifier.size(20.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(supportedResOptions) { resOpt ->
                            val selected = state.videoSettings.resolution == resOpt
                            PillOption(
                                text = resOpt.label,
                                selected = selected,
                                tag = "res_${resOpt.label}"
                            ) {
                                onUpdateVideoSettings(state.videoSettings.copy(resolution = resOpt))
                            }
                        }
                        items(caps.supportedFps) { fps ->
                            val selected = state.videoSettings.fps == fps
                            PillOption(
                                text = "${fps}fps",
                                selected = selected,
                                tag = "fps_$fps"
                            ) {
                                onUpdateVideoSettings(state.videoSettings.copy(fps = fps))
                            }
                        }
                    }
                }
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.GridOn,
                    label = when (state.gridMode) {
                        GridMode.NONE -> "Grid: Off"
                        GridMode.THIRDS -> "Grid: 3x3"
                        GridMode.GOLDEN -> "Grid: Phi"
                        GridMode.DIAGONAL -> "Grid: Diag"
                    },
                    checked = state.gridMode != GridMode.NONE,
                    tag = "setting_grid",
                    onToggle = { onCycleGrid() }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.Straighten,
                    label = "Level",
                    checked = state.levelEnabled,
                    tag = "setting_level",
                    onToggle = { onToggleLevel() }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.CenterFocusStrong,
                    label = "Panduan Komposisi",
                    checked = state.compositionGuideEnabled,
                    tag = "setting_composition",
                    onToggle = { onToggleCompositionGuide() }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.MotionPhotosOn,
                    label = "Motion Photo",
                    checked = state.motionPhotoEnabled,
                    tag = "setting_motion",
                    onToggle = { onToggleMotionPhoto() }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.AutoAwesome,
                    label = "AI Auto-Enhance",
                    checked = state.aiAutoEnhanceEnabled,
                    tag = "setting_ai_enhance",
                    onToggle = { onToggleAiEnhance() }
                )
            }

            if (caps.supportsVideoStabilization) {
                item {
                    SettingToggleRow(
                        icon = Icons.Filled.ScreenLockRotation,
                        label = "Stabilisasi Video",
                        checked = state.videoSettings.stabilization,
                        tag = "setting_stab",
                        onToggle = {
                            onUpdateVideoSettings(
                                state.videoSettings.copy(stabilization = !state.videoSettings.stabilization)
                            )
                        }
                    )
                }
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.Straighten,
                    label = "Horizontal Lock",
                    checked = state.videoSettings.horizontalLock,
                    tag = "setting_hlock",
                    onToggle = {
                        onUpdateVideoSettings(
                            state.videoSettings.copy(horizontalLock = !state.videoSettings.horizontalLock)
                        )
                    }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.GraphicEq,
                    label = "Audio Zoom",
                    checked = state.videoSettings.audioZoom,
                    tag = "setting_audio_zoom",
                    onToggle = {
                        onUpdateVideoSettings(
                            state.videoSettings.copy(audioZoom = !state.videoSettings.audioZoom)
                        )
                    }
                )
            }

            item {
                SettingToggleRow(
                    icon = Icons.Filled.WindPower,
                    label = "Redam Angin",
                    checked = state.videoSettings.windNoiseReduction,
                    tag = "setting_wind_nr",
                    onToggle = {
                        onUpdateVideoSettings(
                            state.videoSettings.copy(windNoiseReduction = !state.videoSettings.windNoiseReduction)
                        )
                    }
                )
            }

            item {
                SettingToggleRow(
                    icon = if (state.saveLocationEnabled) Icons.Filled.LocationOn else Icons.Filled.LocationOff,
                    label = "Lokasi Foto",
                    checked = state.saveLocationEnabled,
                    tag = "setting_location",
                    onToggle = { onToggleLocation() }
                )
            }
        }
    }
}

@Composable
private fun PillOption(
    text: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = if (selected) Color.Black else LensaTextPrimary,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) LensaAmber else LensaSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag)
    )
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    tag: String,
    onToggle: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LensaSurfaceElevated)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (checked) LensaAmber else LensaTextSecondary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = label, color = LensaTextPrimary, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = LensaAmber
            )
        )
    }
}

@Composable
fun BurstReviewSheet(
    candidates: List<BurstCandidate>,
    groupPhotoPreview: android.graphics.Bitmap?,
    onSaveSelected: (android.graphics.Bitmap) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (candidates.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(LensaSurface.copy(alpha = 0.96f))
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Best Shot (${candidates.size})",
                color = LensaAmber,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = LensaTextPrimary)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (groupPhotoPreview != null) {
                item {
                    Box(
                        modifier = Modifier
                            .size(width = 110.dp, height = 148.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(2.dp, LensaAiTeal, RoundedCornerShape(14.dp))
                            .clickable { onSaveSelected(groupPhotoPreview) }
                            .testTag("burst_group_photo")
                    ) {
                        Image(
                            bitmap = groupPhotoPreview.asImageBitmap(),
                            contentDescription = "Group Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = null,
                            tint = LensaAiTeal,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(20.dp)
                        )
                    }
                }
            }

            items(candidates) { cand ->
                val isBest = cand == candidates.first()
                Box(
                    modifier = Modifier
                        .size(width = 110.dp, height = 148.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isBest) 2.dp else 1.dp,
                            color = if (isBest) LensaAmber else Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSaveSelected(cand.bitmap) }
                ) {
                    Image(
                        bitmap = cand.bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    if (isBest) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Best Shot",
                            tint = LensaAmber,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
