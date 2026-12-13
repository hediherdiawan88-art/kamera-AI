package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LensaDarkColorScheme = darkColorScheme(
    primary = LensaAmber,
    onPrimary = LensaBlack,
    primaryContainer = LensaAmberDim,
    onPrimaryContainer = LensaAmber,
    secondary = LensaAiTeal,
    onSecondary = LensaBlack,
    background = LensaBlack,
    onBackground = LensaTextPrimary,
    surface = LensaObsidian,
    onSurface = LensaTextPrimary,
    surfaceVariant = LensaSurfaceElevated,
    onSurfaceVariant = LensaTextSecondary,
    error = LensaRecordRed,
    onError = LensaTextPrimary,
    outline = LensaOutline
)

private val LensaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(28.dp)
)

@Composable
fun LensaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LensaDarkColorScheme,
        typography = LensaTypography,
        shapes = LensaShapes,
        content = content
    )
}
