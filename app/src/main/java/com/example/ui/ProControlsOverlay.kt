package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.DeviceCapabilities
import com.example.model.ProSettings
import com.example.model.WhiteBalanceMode
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaSurfaceGlass
import com.example.ui.theme.LensaTextPrimary
import com.example.ui.theme.LensaTextSecondary
import kotlin.math.roundToInt

private enum class ActiveProControl {
    NONE, ISO, SHUTTER, WB, FOCUS
}

@Composable
fun ProHistogramOverlay(
    bins: FloatArray,
    modifier: Modifier = Modifier
) {
    if (bins.isEmpty()) return
    Box(
        modifier = modifier
            .width(96.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(LensaSurfaceGlass)
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(4.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val path = Path()
            path.moveTo(0f, size.height)
            val stepX = size.width / (bins.size - 1).coerceAtLeast(1)
            bins.forEachIndexed { i, v ->
                val x = i * stepX
                val y = size.height - (v.coerceIn(0f, 1f) * size.height)
                path.lineTo(x, y)
            }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path = path, color = Color.White.copy(alpha = 0.72f), style = Fill)
            drawLine(
                color = LensaAmber.copy(alpha = 0.4f),
                start = Offset(size.width * 0.5f, 0f),
                end = Offset(size.width * 0.5f, size.height),
                strokeWidth = 1f
            )
        }
    }
}

@Composable
fun ProControlsBar(
    proSettings: ProSettings,
    capabilities: DeviceCapabilities,
    onUpdatePro: (ProSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeControl by remember { mutableStateOf(ActiveProControl.NONE) }
    val haptic = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // Active slider popup
        when (activeControl) {
            ActiveProControl.ISO -> {
                val minIso = capabilities.isoRange.lower.toFloat()
                val maxIso = capabilities.isoRange.upper.coerceAtMost(12800).toFloat()
                ProSliderPanel(
                    valueLabel = if (proSettings.autoIso) "AUTO" else "${proSettings.iso}",
                    value = proSettings.iso.toFloat().coerceIn(minIso, maxIso),
                    range = minIso..maxIso,
                    isAuto = proSettings.autoIso,
                    onToggleAuto = {
                        onUpdatePro(proSettings.copy(autoIso = !proSettings.autoIso))
                    },
                    onValueChange = { v ->
                        onUpdatePro(proSettings.copy(autoIso = false, iso = v.roundToInt()))
                    }
                )
            }
            ActiveProControl.SHUTTER -> {
                val shutterSteps = listOf(
                    1_000_000L to "1/1000",
                    2_000_000L to "1/500",
                    4_000_000L to "1/250",
                    8_333_333L to "1/120",
                    16_666_666L to "1/60",
                    33_333_333L to "1/30",
                    66_666_666L to "1/15",
                    125_000_000L to "1/8",
                    250_000_000L to "1/4",
                    500_000_000L to "1/2",
                    1_000_000_000L to "1s"
                ).filter { (ns, _) ->
                    ns in capabilities.exposureTimeRangeNs.lower..capabilities.exposureTimeRangeNs.upper
                }.ifEmpty { listOf(16_666_666L to "1/60") }

                val currentIndex = shutterSteps.indexOfFirst { it.first >= proSettings.shutterNs }
                    .let { if (it < 0) 0 else it }

                ProSliderPanel(
                    valueLabel = if (proSettings.autoShutter) "AUTO" else shutterSteps[currentIndex].second,
                    value = currentIndex.toFloat(),
                    range = 0f..(shutterSteps.lastIndex.coerceAtLeast(1)).toFloat(),
                    isAuto = proSettings.autoShutter,
                    onToggleAuto = {
                        onUpdatePro(proSettings.copy(autoShutter = !proSettings.autoShutter))
                    },
                    onValueChange = { idx ->
                        val step = shutterSteps[idx.roundToInt().coerceIn(0, shutterSteps.lastIndex)]
                        onUpdatePro(proSettings.copy(autoShutter = false, shutterNs = step.first))
                    }
                )
            }
            ActiveProControl.WB -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(LensaSurfaceGlass)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    items(WhiteBalanceMode.entries) { mode ->
                        val selected = mode == proSettings.whiteBalance
                        Text(
                            text = mode.label,
                            color = if (selected) LensaAmber else LensaTextPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) LensaAmber.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdatePro(proSettings.copy(whiteBalance = mode))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            ActiveProControl.FOCUS -> {
                val maxDist = capabilities.minFocusDistance.coerceAtLeast(1f)
                ProSliderPanel(
                    valueLabel = if (proSettings.autoFocus) "AF" else "%.1f".format(proSettings.focusDistance),
                    value = proSettings.focusDistance.coerceIn(0f, maxDist),
                    range = 0f..maxDist,
                    isAuto = proSettings.autoFocus,
                    onToggleAuto = {
                        onUpdatePro(proSettings.copy(autoFocus = !proSettings.autoFocus))
                    },
                    onValueChange = { v ->
                        onUpdatePro(proSettings.copy(autoFocus = false, focusDistance = v))
                    }
                )
            }
            ActiveProControl.NONE -> Unit
        }

        // Bottom pill selector row for Pro values
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(LensaSurfaceGlass)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            ProPillButton(
                title = "ISO",
                value = if (proSettings.autoIso) "A" else "${proSettings.iso}",
                selected = activeControl == ActiveProControl.ISO,
                tag = "pro_iso_btn"
            ) {
                activeControl = if (activeControl == ActiveProControl.ISO) ActiveProControl.NONE else ActiveProControl.ISO
            }

            ProPillButton(
                title = "S",
                value = if (proSettings.autoShutter) "A" else formatShutter(proSettings.shutterNs),
                selected = activeControl == ActiveProControl.SHUTTER,
                tag = "pro_shutter_btn"
            ) {
                activeControl = if (activeControl == ActiveProControl.SHUTTER) ActiveProControl.NONE else ActiveProControl.SHUTTER
            }

            ProPillButton(
                title = "WB",
                value = proSettings.whiteBalance.label,
                selected = activeControl == ActiveProControl.WB,
                tag = "pro_wb_btn"
            ) {
                activeControl = if (activeControl == ActiveProControl.WB) ActiveProControl.NONE else ActiveProControl.WB
            }

            if (capabilities.supportsManualFocus) {
                ProPillButton(
                    title = "MF",
                    value = if (proSettings.autoFocus) "AF" else "%.1f".format(proSettings.focusDistance),
                    selected = activeControl == ActiveProControl.FOCUS,
                    tag = "pro_focus_btn"
                ) {
                    activeControl = if (activeControl == ActiveProControl.FOCUS) ActiveProControl.NONE else ActiveProControl.FOCUS
                }
            }

            if (capabilities.supportsRaw) {
                ProPillButton(
                    title = "RAW",
                    value = if (proSettings.rawEnabled) "ON" else "OFF",
                    selected = proSettings.rawEnabled,
                    tag = "pro_raw_btn"
                ) {
                    onUpdatePro(proSettings.copy(rawEnabled = !proSettings.rawEnabled))
                }
            }
        }
    }
}

@Composable
private fun ProPillButton(
    title: String,
    value: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) LensaAmber.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag(tag)
    ) {
        Text(
            text = title,
            color = if (selected) LensaAmber else LensaTextSecondary,
            style = MaterialTheme.typography.labelSmall
        )
        Text(
            text = value,
            color = if (selected) LensaAmber else LensaTextPrimary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun ProSliderPanel(
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    isAuto: Boolean,
    onToggleAuto: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LensaSurfaceGlass)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = "A",
            color = if (isAuto) Color.Black else LensaTextPrimary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (isAuto) LensaAmber else Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onToggleAuto)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LensaAmber,
                activeTrackColor = LensaAmber,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f)
            ),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = valueLabel,
            color = LensaAmber,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

private fun formatShutter(ns: Long): String {
    if (ns >= 1_000_000_000L) return "${ns / 1_000_000_000L}s"
    val denom = (1_000_000_000.0 / ns.coerceAtLeast(1L)).roundToInt()
    return "1/$denom"
}
