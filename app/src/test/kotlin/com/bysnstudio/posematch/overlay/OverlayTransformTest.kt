package com.bysnstudio.posematch.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTransformTest {
    private val zero = Point(0f, 0f)

    private fun assertTransform(expected: OverlayTransform, actual: OverlayTransform) {
        assertEquals(expected.offsetX, actual.offsetX, 1e-4f)
        assertEquals(expected.offsetY, actual.offsetY, 1e-4f)
        assertEquals(expected.scale, actual.scale, 1e-4f)
        assertEquals(expected.rotation, actual.rotation, 1e-4f)
    }

    @Test fun dragIsStoredAsAFractionOfTheFrameWidth() {
        val moved = OverlayTransform().gesture(zero, Point(100f, -50f), 1f, 0f, 1000f)
        assertTransform(OverlayTransform(offsetX = 0.1f, offsetY = -0.05f), moved)
    }

    @Test fun pinchKeepsThePointUnderTheFingers() {
        // Zooming 2x around a point 100px right of centre pushes the centre 100px left.
        val zoomed = OverlayTransform().gesture(Point(100f, 0f), zero, 2f, 0f, 1000f)
        assertTransform(OverlayTransform(offsetX = -0.1f, scale = 2f), zoomed)
    }

    @Test fun twistTurnsAboutTheFingers() {
        val twisted = OverlayTransform().gesture(Point(100f, 0f), zero, 1f, 90f, 1000f)
        assertTransform(OverlayTransform(offsetX = 0.1f, offsetY = -0.1f, rotation = 90f), twisted)
    }

    @Test fun scaleAndOffsetAreLimited() {
        val huge = OverlayTransform().gesture(zero, Point(1e6f, 0f), 100f, 0f, 1000f)
        assertTransform(OverlayTransform(offsetX = OverlayTransform.MAX_OFFSET, scale = OverlayTransform.MAX_SCALE), huge)
    }

    @Test fun containFitsInsideTheFrame() {
        assertEquals(Size(300f, 150f), containSize(Size(200f, 100f), Size(300f, 400f)))
    }

    @Test fun frameSwapsWhenHeldSideways() {
        assertEquals(Size(4f, 3f), uprightFrame(Size(3f, 4f), 90))
        assertEquals(Size(4f, 3f), uprightFrame(Size(3f, 4f), 270))
        assertEquals(Size(3f, 4f), uprightFrame(Size(3f, 4f), 180))
    }
}
