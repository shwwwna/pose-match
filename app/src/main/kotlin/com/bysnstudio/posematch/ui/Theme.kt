package com.bysnstudio.posematch.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Anything to do with the reference is this color. Anything to do with the camera is white. */
val ReferenceColor = Color(0xFFFF8A5C)

/** Behind text and buttons that sit on a picture. */
val Scrim = Color(0xB3000000)

private val Colors = darkColorScheme(
    primary = ReferenceColor,
    onPrimary = Color.Black,
    secondaryContainer = Color(0xFF33302E),
    onSecondaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFCFCAC6),
    surfaceContainerLow = Color(0xFF1B1918),
    surfaceContainerHighest = Color(0xFF33302E),
    outline = Color(0xFF8F8984),
)

/** Always dark, so the screen doesn't light up the scene or the photographer's eyes. */
@Composable
fun PoseMatchTheme(content: @Composable () -> Unit) = MaterialTheme(Colors, content = content)
