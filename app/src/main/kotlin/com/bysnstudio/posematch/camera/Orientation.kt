package com.bysnstudio.posematch.camera

import com.bysnstudio.posematch.overlay.normalizeDegrees
import kotlin.math.abs

// Rotations here are the Surface.ROTATION_* values: 0 to 3, in quarter turns.

/** How far the device can lean past the halfway point before the layout turns with it. */
private const val STICKINESS = 10

/**
 * The rotation to save photos with, from the orientation sensor's [degrees] (0 to 359, clockwise).
 * Keeps [current] when the phone lies flat ([degrees] is negative) or is only just past halfway.
 */
fun deviceRotation(degrees: Int, current: Int): Int {
    if (degrees < 0) return current
    val currentDegrees = clockwiseDegrees(current)
    if (abs(normalizeDegrees((degrees - currentDegrees).toFloat())) <= 45 + STICKINESS) return current
    return (4 - ((degrees + 45) / 90) % 4) % 4
}

/** How far the device is turned clockwise, from its natural position, at [rotation]. */
private fun clockwiseDegrees(rotation: Int): Int = (360 - rotation * 90) % 360

/** Degrees to turn something on screen so it looks upright to someone holding the device at [device]. */
fun uprightAngle(device: Int, display: Int): Float =
    normalizeDegrees((clockwiseDegrees(display) - clockwiseDegrees(device)).toFloat())
