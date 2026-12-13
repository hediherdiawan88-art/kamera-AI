package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DetectedBarcodeInfo
import com.example.model.DetectedFaceInfo
import com.example.model.GridMode
import com.example.ui.theme.LensaAiTeal
import com.example.ui.theme.LensaAmber
import com.example.ui.theme.LensaSurfaceGlass
import com.example.ui.theme.LensaTextPrimary
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ViewfinderGridOverlay(
    gridMode: GridMode,
    modifier: Modifier = Modifier
) {
    if (gridMode == GridMode.NONE) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val color = Color.White.copy(alpha = 0.26f)
        val stroke = 1.dp.toPx()
        when (gridMode) {
            GridMode.THIRDS -> {
                val x1 = size.width / 3f
                val x2 = x1 * 2f
                val y1 = size.height / 3f
                val y2 = y1 * 2f
                drawLine(color, Offset(x1, 0f), Offset(x1, size.height), stroke)
                drawLine(color, Offset(x2, 0f), Offset(x2, size.height), stroke)
                drawLine(color, Offset(0f, y1), Offset(size.width, y1), stroke)
                drawLine(color, Offset(0f, y2), Offset(size.width, y2), stroke)
            }
            GridMode.GOLDEN -> {
                val phi = 0.382f
                val inv = 0.618f
                drawLine(color, Offset(size.width * phi, 0f), Offset(size.width * phi, size.height), stroke)
                drawLine(color, Offset(size.width * inv, 0f), Offset(size.width * inv, size.height), stroke)
                drawLine(color, Offset(0f, size.height * phi), Offset(size.width, size.height * phi), stroke)
                drawLine(color, Offset(0f, size.height * inv), Offset(size.width, size.height * inv), stroke)
            }
            GridMode.DIAGONAL -> {
                drawLine(color, Offset(0f, 0f), Offset(size.width, size.height), stroke)
                drawLine(color, Offset(size.width, 0f), Offset(0f, size.height), stroke)
            }
            GridMode.NONE -> Unit
        }
    }
}

@Composable
fun CompositionAndAiOverlay(
    levelEnabled: Boolean,
    compositionGuideEnabled: Boolean,
    horizonRollDegrees: Float,
    faces: List<DetectedFaceInfo>,
    barcodes: List<DetectedBarcodeInfo>,
    focusIndicator: FocusIndicatorState?,
    onExposureDrag: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedRoll by animateFloatAsState(
        targetValue = horizonRollDegrees.coerceIn(-45f, 45f),
        animationSpec = spring(stiffness = 380f),
        label = "horizon_roll"
    )
    val isLevel = abs(animatedRoll) < 1.8f

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Spirit Level & Visual Composition Guide (zero text)
            if (levelEnabled || compositionGuideEnabled) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                if (levelEnabled) {
                    val levelColor = if (isLevel) LensaAmber else Color.White.copy(alpha = 0.65f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(cx - 56.dp.toPx(), cy),
                        end = Offset(cx + 56.dp.toPx(), cy),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                    )
                    rotate(degrees = -animatedRoll, pivot = Offset(cx, cy)) {
                        drawLine(
                            color = levelColor,
                            start = Offset(cx - 42.dp.toPx(), cy),
                            end = Offset(cx + 42.dp.toPx(), cy),
                            strokeWidth = if (isLevel) 2.5.dp.toPx() else 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Visual directional tilt guide arrows when composition guide active & off-level
                if (compositionGuideEnabled && !isLevel && abs(animatedRoll) < 28f) {
                    val arrowOffset = 72.dp.toPx()
                    val dir = if (animatedRoll > 0) 1f else -1f
                    drawCircle(
                        color = LensaAmber.copy(alpha = 0.55f),
                        radius = 3.dp.toPx(),
                        center = Offset(cx + dir * arrowOffset, cy - dir * 8.dp.toPx())
                    )
                }
            }

            // Face / Eye / Smile subtle corner brackets
            faces.forEach { face ->
                val box = face.boundingBoxNormalized
                val left = box.left * size.width
                val top = box.top * size.height
                val right = box.right * size.width
                val bottom = box.bottom * size.height
                val cornerLen = ((right - left) * 0.18f).coerceIn(10.dp.toPx(), 24.dp.toPx())
                val bracketColor = if (face.smilingProbability > 0.6f) LensaAiTeal else LensaAmber.copy(alpha = 0.85f)
                val sw = 1.8.dp.toPx()

                // Top-left
                drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), sw)
                drawLine(bracketColor, Offset(left, top), Offset(left, top + cornerLen), sw)
                // Top-right
                drawLine(bracketColor, Offset(right - cornerLen, top), Offset(right, top), sw)
                drawLine(bracketColor, Offset(right, top), Offset(right, top + cornerLen), sw)
                // Bottom-left
                drawLine(bracketColor, Offset(left, bottom - cornerLen), Offset(left, bottom), sw)
                drawLine(bracketColor, Offset(left, bottom), Offset(left + cornerLen, bottom), sw)
                // Bottom-right
                drawLine(bracketColor, Offset(right - cornerLen, bottom), Offset(right, bottom), sw)
                drawLine(bracketColor, Offset(right, bottom - cornerLen), Offset(right, bottom), sw)
            }

            // QR / Barcode bounding highlight
            barcodes.forEach { code ->
                val box = code.boundingBoxNormalized
                drawRect(
                    color = LensaAiTeal,
                    topLeft = Offset(box.left * size.width, box.top * size.height),
                    size = Size(
                        (box.right - box.left) * size.width,
                        (box.bottom - box.top) * size.height
                    ),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Interactive Tap-to-Focus + Exposure Compensation ring
        AnimatedVisibility(
            visible = focusIndicator != null && focusIndicator.visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            focusIndicator?.let { focus ->
                val ringSize = 68.dp
                val ringPx = 68f * (wPx / 360f)
                val xOffset = (focus.normalizedX * wPx - ringPx / 2f).roundToInt()
                val yOffset = (focus.normalizedY * hPx - ringPx / 2f).roundToInt()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset { IntOffset(xOffset, yOffset) }
                        .pointerInput(focus) {
                            detectVerticalDragGestures { _, dragAmount ->
                                onExposureDrag(-dragAmount / 240f)
                            }
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(ringSize)
                            .border(
                                width = if (focus.isLocked) 2.dp else 1.5.dp,
                                color = if (focus.isLocked) LensaAmber else Color.White.copy(alpha = 0.9f),
                                shape = CircleShape
                            )
                    ) {
                        if (focus.isLocked) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "AE/AF Lock",
                                tint = LensaAmber,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = "Eksposur",
                        tint = LensaAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // QR / Barcode actionable pill (minimal, zero clutter)
        val primaryCode = barcodes.firstOrNull()
        if (primaryCode != null) {
            val uriHandler = LocalUriHandler.current
            val clipboard = LocalClipboardManager.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp, start = 24.dp, end = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(LensaSurfaceGlass)
                    .border(1.dp, LensaAiTeal.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .clickable {
                        if (primaryCode.isUrl) {
                            runCatching { uriHandler.openUri(primaryCode.rawValue) }
                        } else {
                            clipboard.setText(AnnotatedString(primaryCode.rawValue))
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("qr_result_pill")
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = LensaAiTeal,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = primaryCode.displayValue,
                    color = LensaTextPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = if (primaryCode.isUrl) Icons.Filled.OpenInBrowser else Icons.Filled.ContentCopy,
                    contentDescription = null,
                    tint = LensaAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun CountdownOverlay(
    secondsRemaining: Int,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = secondsRemaining > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = secondsRemaining.toString(),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 84.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PanoramaGuideBar(
    frameCount: Int,
    maxFrames: Int = 9,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LensaSurfaceGlass)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.2f))
        ) {
            val fraction = (frameCount.toFloat() / maxFrames).coerceIn(0.05f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .background(LensaAmber)
            )
        }
        Text(
            text = "$frameCount/$maxFrames",
            color = LensaTextPrimary,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
