package com.bysnstudio.posematch.overlay

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Where the reference sits in the photo frame. Free of pixels, so the same values work on the live view, on
 * the compare screen and in the saved pair, whatever their size.
 *
 * The frame is always the photo as it will be saved, the right way up.
 *
 * @property x center of the reference, right of the frame's center, as a fraction of the frame's width
 * @property y center of the reference, below the frame's center, also as a fraction of the frame's **width**
 * @property scale 1 means the whole reference just fits inside the frame
 * @property rotation degrees clockwise
 * @property flipped mirrored left to right
 */
data class OverlayTransform(
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipped: Boolean = false,
) {
    /**
     * Applies one step of a drag, pinch and twist. The point under the fingers stays under the fingers.
     *
     * Positions are in pixels from the frame's top left corner. [centroidX] and [centroidY] are where the
     * middle of the fingers was before the step, [panX] and [panY] how far it moved.
     */
    fun gesture(
        centroidX: Float,
        centroidY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        twist: Float,
        frameWidth: Float,
        frameHeight: Float,
    ): OverlayTransform {
        if (frameWidth <= 0f || frameHeight <= 0f) return this
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val applied = newScale / scale
        val fingersX = (centroidX - frameWidth / 2) / frameWidth
        val fingersY = (centroidY - frameHeight / 2) / frameWidth
        val angle = twist * PI.toFloat() / 180f
        val dx = (x - fingersX) * applied
        val dy = (y - fingersY) * applied
        // Always leaves part of the reference within reach.
        val aspect = frameHeight / frameWidth
        val limitX = 0.4f + newScale / 2
        val limitY = (0.4f + newScale / 2) * aspect
        return copy(
            x = (fingersX + dx * cos(angle) - dy * sin(angle) + panX / frameWidth).coerceIn(-limitX, limitX),
            y = (fingersY + dx * sin(angle) + dy * cos(angle) + panY / frameWidth).coerceIn(-limitY, limitY),
            scale = newScale,
            rotation = normalizeDegrees(rotation + twist),
        )
    }

    /** For storage. Read back with [parse]. */
    fun encode(): String = "$x,$y,$scale,$rotation,$flipped"

    companion object {
        const val MIN_SCALE = 0.2f
        const val MAX_SCALE = 8f

        /** Returns the default position when [text] is missing or damaged. */
        fun parse(text: String?): OverlayTransform {
            val parts = text?.split(",")?.takeIf { it.size == 5 } ?: return OverlayTransform()
            val numbers = parts.take(4).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return OverlayTransform() }
            return OverlayTransform(
                numbers[0],
                numbers[1],
                numbers[2].coerceIn(MIN_SCALE, MAX_SCALE),
                numbers[3],
                parts[4].toBoolean(),
            )
        }
    }
}

/** The same angle, in -180 (exclusive) to 180. */
fun normalizeDegrees(degrees: Float): Float {
    val positive = ((degrees % 360f) + 360f) % 360f
    return if (positive > 180f) positive - 360f else positive
}

/** Pixels per bitmap pixel that make a [width] x [height] picture just fit inside the frame. */
fun fitScale(width: Int, height: Int, frameWidth: Float, frameHeight: Float): Float =
    min(frameWidth / width, frameHeight / height)

/** The size of a [width] x [height] picture with its long side at most [longSide]. Never enlarges. */
fun shrinkToFit(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
    val long = maxOf(width, height)
    if (long <= longSide) return width to height
    val factor = longSide.toDouble() / long
    return maxOf(1, Math.round(width * factor).toInt()) to maxOf(1, Math.round(height * factor).toInt())
}
