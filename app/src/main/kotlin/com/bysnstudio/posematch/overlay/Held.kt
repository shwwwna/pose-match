package com.bysnstudio.posematch.overlay

import kotlin.math.abs
import kotlin.math.min

/**
 * How the phone is being held, as the clockwise turn (0, 90, 180 or 270) that makes a picture look upright.
 * Same meaning as Android's Surface.ROTATION constants, in degrees.
 *
 * [tilt] is the orientation sensor's reading, or negative when the phone lies flat and it can't tell.
 * The phone has to turn well past the diagonal before the answer changes, so it doesn't flicker.
 */
fun heldRotation(tilt: Int, current: Int): Int {
    if (tilt < 0) return current
    val difference = abs(tilt - (360 - current) % 360) % 360
    if (min(difference, 360 - difference) <= 60) return current
    val nearest = (tilt + 45) / 90 % 4 * 90
    return (360 - nearest) % 360
}

/** How far to turn things drawn on a display that is itself rotated by [display] degrees. */
fun turnOnDisplay(held: Int, display: Int) = (held - display + 360) % 360
