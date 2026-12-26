package com.bysnstudio.posematch.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.bysnstudio.posematch.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Ink = Color(0xFF13110F)
val Slab = Color(0xFF2E2A26)
val Cream = Color(0xFFFFF6E5)
val Muted = Color(0xFFBDB4A8)
val Alarm = Color(0xFFFF4D3D)

/** Anything that changes the pose is yellow, and anything that changes the camera is pink. */
val PoseYellow = Color(0xFFFFDD2E)
val CameraPink = Color(0xFFFF77B7)

private val Poster = FontFamily(Font(R.font.dela_gothic_one))

private val type = Typography().run {
    fun TextStyle.poster(size: Int, line: Int) = copy(fontFamily = Poster, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    copy(
        displayLarge = displayLarge.poster(112, 120),
        headlineMedium = headlineMedium.poster(26, 32),
        titleLarge = titleLarge.poster(20, 26),
        labelLarge = labelLarge.poster(15, 20),
        labelMedium = labelMedium.poster(13, 16),
        labelSmall = labelSmall.poster(11, 14),
    )
}

@Composable
fun PoseMatchTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = PoseYellow, onPrimary = Ink,
        secondary = CameraPink, onSecondary = Ink,
        background = Ink, onBackground = Cream,
        surface = Ink, onSurface = Cream,
        surfaceVariant = Slab, onSurfaceVariant = Muted,
        error = Alarm, onError = Ink,
    ),
    typography = type,
    content = content,
)

/** A comic book burst: the shutter button and the countdown. */
class Burst(private val points: Int = 14, private val depth: Float = 0.16f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        for (corner in 0 until points * 2) {
            val reach = if (corner % 2 == 0) 1f else 1f - depth
            val angle = PI * corner / points - PI / 2
            val x = size.width / 2 * (1 + reach * cos(angle).toFloat())
            val y = size.height / 2 * (1 + reach * sin(angle).toFloat())
            if (corner == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
