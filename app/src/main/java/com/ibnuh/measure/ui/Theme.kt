package com.ibnuh.measure.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF16181D)
val Tape = Color(0xFFFFC933)
val LevelGreen = Color(0xFF1FA855)

private val colors = darkColorScheme(
    primary = Tape,
    onPrimary = Ink,
    background = Color.Black,
    onBackground = Color.White,
    surface = Ink,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB4B8C2),
    surfaceContainerHigh = Ink,
    surfaceContainerHighest = Color(0xFF2A2D35),
    secondaryContainer = Color(0xFF4A3D14),
    onSecondaryContainer = Color(0xFFFFE08A),
    outline = Color(0xFF7C818D),
)

/** Always dark: the camera and the level fill the screen. */
@Composable
fun MeasureTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
