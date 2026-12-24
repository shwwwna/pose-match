package com.bysnstudio.posematch.overlay

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class Point(val x: Float, val y: Float) {
    operator fun plus(o: Point) = Point(x + o.x, y + o.y)
    operator fun minus(o: Point) = Point(x - o.x, y - o.y)
    operator fun times(k: Float) = Point(x * k, y * k)

    /** Clockwise on screen, where y points down. */
    fun rotated(degrees: Float): Point {
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Point(x * c - y * s, x * s + y * c)
    }
}

data class Size(val width: Float, val height: Float)

/**
 * Where the reference sits inside the frame as the user sees it, upright.
 * The offset is from the frame's centre, as a fraction of the frame's width, so it holds at any pixel size.
 */
data class OverlayTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
) {
    /**
     * Applies one step of a drag, pinch and twist. [centroid] (from the frame's centre) and [pan] are in
     * upright frame pixels; the point under the fingers stays under them.
     */
    fun gesture(centroid: Point, pan: Point, zoom: Float, twist: Float, frameWidth: Float): OverlayTransform {
        if (frameWidth <= 0f) return this
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val applied = newScale / scale
        val offset = Point(offsetX, offsetY) * frameWidth
        val moved = centroid + (offset - centroid).rotated(twist) * applied + pan
        return OverlayTransform(
            // Keep the centre near the frame so the reference can't be lost off screen.
            offsetX = (moved.x / frameWidth).coerceIn(-MAX_OFFSET, MAX_OFFSET),
            offsetY = (moved.y / frameWidth).coerceIn(-MAX_OFFSET, MAX_OFFSET),
            scale = newScale,
            rotation = (rotation + twist) % 360f,
        )
    }

    companion object {
        const val MIN_SCALE = 0.2f
        const val MAX_SCALE = 8f
        const val MAX_OFFSET = 1.5f
    }
}

/** The largest size with the image's shape that fits inside [frame]. */
fun containSize(image: Size, frame: Size): Size {
    if (image.width <= 0f || image.height <= 0f) return Size(0f, 0f)
    val k = min(frame.width / image.width, frame.height / image.height)
    return Size(image.width * k, image.height * k)
}

/** The frame as the user sees it: width and height swap when the phone is held a quarter turn round. */
fun uprightFrame(onScreen: Size, contentDegrees: Int): Size =
    if (Math.floorMod(contentDegrees, 180) == 90) Size(onScreen.height, onScreen.width) else onScreen
