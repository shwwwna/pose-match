package com.bysnstudio.posematch.overlay

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A point or direction. X grows to the right and Y grows downward, as on screen. */
data class Vec(val x: Float, val y: Float) {
    operator fun plus(other: Vec) = Vec(x + other.x, y + other.y)
    operator fun minus(other: Vec) = Vec(x - other.x, y - other.y)
    operator fun times(factor: Float) = Vec(x * factor, y * factor)
    operator fun div(factor: Float) = Vec(x / factor, y / factor)

    /** Turned clockwise around the origin. */
    fun turned(degrees: Float): Vec {
        val radians = Math.toRadians(degrees.toDouble())
        val cos = cos(radians).toFloat()
        val sin = sin(radians).toFloat()
        return Vec(x * cos - y * sin, x * sin + y * cos)
    }

    companion object {
        val Zero = Vec(0f, 0f)
    }
}

/** The picture area, in any unit. */
data class Frame(val width: Float, val height: Float) {
    val shortSide get() = min(width, height)
    val aspect get() = width / height

    /** The same area seen by someone holding the phone turned by [turn] degrees. */
    fun turned(turn: Int) = if (turn % 180 == 0) this else Frame(height, width)

    /** The largest size with this [aspect] that fits inside. */
    fun fit(aspect: Float): Frame {
        val width = min(width, height * aspect)
        return Frame(width, width / aspect)
    }
}

/**
 * Where a reference sits, relative to the picture as the photographer sees it upright.
 *
 * [x] and [y] move its center away from the frame's center, as a fraction of the frame's short side.
 * At [scale] 1 the whole reference just fits inside the frame. [rotation] is clockwise, in degrees.
 * Nothing here is in pixels, so a placement means the same on any screen and on the saved photo.
 */
data class Placement(
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipped: Boolean = false,
) {
    /** True once the reference has been dragged, resized or twisted. Flipping doesn't count. */
    val isMoved get() = copy(flipped = false) != Placement()

    fun reset() = Placement(flipped = flipped)

    /**
     * Applies one step of a drag, pinch and twist.
     *
     * [centroid] (from the frame's center) and [pan] are in the units of [frame], in screen directions.
     * [turn] is how far the picture must be turned clockwise to look upright to the photographer.
     */
    fun moved(
        centroid: Vec,
        pan: Vec,
        zoom: Float,
        twist: Float,
        frame: Frame,
        aspect: Float,
        turn: Int = 0,
    ): Placement {
        val unit = frame.shortSide
        val pivot = centroid.turned(-turn.toFloat()) / unit
        val drag = pan.turned(-turn.toFloat()) / unit
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val center = (Vec(x, y) - pivot).turned(twist) * (newScale / scale) + pivot + drag

        // Keep part of the reference inside the frame, whatever its rotation, so it can't get lost.
        val upright = frame.turned(turn)
        val size = upright.fit(aspect)
        val reach = min(size.width, size.height) * newScale * 0.3f
        val limitX = (upright.width / 2 + reach) / unit
        val limitY = (upright.height / 2 + reach) / unit
        return copy(
            x = center.x.coerceIn(-limitX, limitX),
            y = center.y.coerceIn(-limitY, limitY),
            scale = newScale,
            rotation = normalized(rotation + twist),
        )
    }

    /** Straightens a rotation that is almost level or almost a quarter turn. */
    fun snapped(): Placement {
        val quarter = (rotation / 90f).roundToInt() * 90f
        return if (abs(rotation - quarter) <= SNAP_DEGREES) copy(rotation = normalized(quarter)) else this
    }

    /** How to draw a reference of this [aspect] inside [frame]. */
    fun drawnIn(frame: Frame, aspect: Float, turn: Int = 0): Drawn {
        val size = frame.turned(turn).fit(aspect)
        return Drawn(
            width = size.width,
            height = size.height,
            center = (Vec(x, y) * frame.shortSide).turned(turn.toFloat()),
            scaleX = if (flipped) -scale else scale,
            scaleY = scale,
            rotation = rotation + turn,
        )
    }

    companion object {
        const val MIN_SCALE = 0.2f
        const val MAX_SCALE = 8f
        const val SNAP_DEGREES = 2.5f

        private fun normalized(degrees: Float): Float {
            val turned = degrees % 360f
            return when {
                turned > 180f -> turned - 360f
                turned <= -180f -> turned + 360f
                else -> turned
            }
        }
    }
}

/**
 * Drawing instructions: a [width] by [height] image centered on [center] (measured from the frame's center),
 * then scaled, then rotated clockwise, both around its own center.
 */
data class Drawn(
    val width: Float,
    val height: Float,
    val center: Vec,
    val scaleX: Float,
    val scaleY: Float,
    val rotation: Float,
)
