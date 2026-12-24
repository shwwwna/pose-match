package com.bysnstudio.posematch.camera

import android.view.Surface
import kotlin.math.abs

/**
 * Snaps a sensor reading (0..359, clockwise from the device's natural position) to a quarter turn.
 * It holds [current] until the phone is well past halfway, and when the reading is unknown (negative).
 */
fun snapOrientation(reading: Int, current: Int): Int {
    if (reading < 0) return current
    val distance = abs(((reading - current + 540) % 360) - 180)
    if (distance <= 55) return current
    return ((reading + 45) / 90 * 90) % 360
}

/** The CameraX target rotation for a device turned [degrees] clockwise. */
fun surfaceRotationFor(degrees: Int): Int = when (Math.floorMod(degrees, 360)) {
    90 -> Surface.ROTATION_270
    180 -> Surface.ROTATION_180
    270 -> Surface.ROTATION_90
    else -> Surface.ROTATION_0
}

/** How far to turn on-screen content so it reads upright, given the display's own rotation. */
fun contentDegrees(deviceDegrees: Int, displayRotation: Int): Int {
    val displayDegrees = Math.floorMod(-displayRotation * 90, 360)
    return Math.floorMod(displayDegrees - deviceDegrees, 360)
}
