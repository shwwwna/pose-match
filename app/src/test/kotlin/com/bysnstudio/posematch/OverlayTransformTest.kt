package com.bysnstudio.posematch

import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.overlay.fitScale
import com.bysnstudio.posematch.overlay.normalizeDegrees
import com.bysnstudio.posematch.overlay.shrinkToFit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTransformTest {
    private val width = 300f
    private val height = 400f

    private fun OverlayTransform.step(
        cx: Float = 150f, cy: Float = 200f, px: Float = 0f, py: Float = 0f, zoom: Float = 1f, twist: Float = 0f,
        by: Float = 1f,
    ) = gesture(cx * by, cy * by, px * by, py * by, zoom, twist, width * by, height * by)

    /** Where a point of the reference, given relative to its center in fitted size, lands in the frame. */
    private fun OverlayTransform.land(px: Float, py: Float): Pair<Float, Float> {
        val angle = rotation * PI.toFloat() / 180
        val sx = px * scale
        val sy = py * scale
        return (width / 2 + x * width + sx * cos(angle) - sy * sin(angle)) to
            (height / 2 + y * width + sx * sin(angle) + sy * cos(angle))
    }

    @Test fun dragMovesByFractionOfWidth() {
        val moved = OverlayTransform().step(px = 30f, py = 30f)
        assertEquals(0.1f, moved.x, 1e-5f)
        assertEquals(0.1f, moved.y, 1e-5f)
    }

    @Test fun pointUnderTheFingersStaysUnderThem() {
        // At the start, the point 60 right and 80 below the center is under the fingers.
        val start = OverlayTransform()
        val (fx, fy) = start.land(60f, 80f)
        val end = start.step(fx, fy, px = 12f, py = -7f, zoom = 1.7f, twist = 35f)
        val (ex, ey) = end.land(60f, 80f)
        assertEquals(fx + 12f, ex, 0.01f)
        assertEquals(fy - 7f, ey, 0.01f)
    }

    @Test fun sameGestureOnAnyFrameSizeGivesTheSamePlace() {
        val small = OverlayTransform().step(40f, 50f, 9f, 5f, 1.4f, 20f)
        val large = OverlayTransform().step(40f, 50f, 9f, 5f, 1.4f, 20f, by = 7f)
        assertEquals(small.x, large.x, 1e-4f)
        assertEquals(small.y, large.y, 1e-4f)
    }

    @Test fun pinchPastTheLimitDoesNotDrift() {
        val largest = OverlayTransform(x = 0.2f, scale = OverlayTransform.MAX_SCALE)
        val after = largest.step(cx = 10f, zoom = 2f)
        assertEquals(largest.x, after.x, 1e-5f)
        assertEquals(largest.scale, after.scale, 0f)
    }

    @Test fun referenceCannotBeDraggedOutOfReach() {
        var place = OverlayTransform()
        repeat(100) { place = place.step(px = 500f, py = 500f) }
        assertTrue(place.x <= 0.9f)
        assertTrue(place.y <= 1.2f)
    }

    @Test fun emptyFrameChangesNothing() {
        assertEquals(OverlayTransform(), OverlayTransform().gesture(0f, 0f, 5f, 5f, 2f, 0f, 0f, 0f))
    }

    @Test fun storedPlaceComesBack() {
        val place = OverlayTransform(0.12f, -0.4f, 2.5f, -33f, true)
        assertEquals(place, OverlayTransform.parse(place.encode()))
        for (bad in listOf(null, "", "1,2,3", "a,b,c,d,true", "NaN,0,1,0,false")) {
            assertEquals(OverlayTransform(), OverlayTransform.parse(bad))
        }
    }

    @Test fun anglesStayWithinHalfATurn() {
        assertEquals(-170f, normalizeDegrees(190f), 0f)
        assertEquals(180f, normalizeDegrees(-180f), 0f)
        assertEquals(10f, normalizeDegrees(-710f), 0f)
    }

    @Test fun sizes() {
        assertEquals(2048 to 1536, shrinkToFit(4096, 3072, 2048))
        assertEquals(100 to 50, shrinkToFit(100, 50, 2048))
        assertEquals(1 to 2048, shrinkToFit(1, 100_000, 2048))
        assertEquals(0.5f, fitScale(600, 100, width, height), 0f)
    }
}
