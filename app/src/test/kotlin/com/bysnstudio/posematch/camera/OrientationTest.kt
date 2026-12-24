package com.bysnstudio.posematch.camera

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationTest {
    @Test fun snapsWithSomeSlack() {
        assertEquals(0, snapOrientation(50, 0))
        assertEquals(90, snapOrientation(60, 0))
        assertEquals(0, snapOrientation(350, 0))
        assertEquals(270, snapOrientation(280, 0))
        assertEquals(0, snapOrientation(358, 90))
        assertEquals(90, snapOrientation(-1, 90))
    }

    @Test fun mapsToCameraRotation() {
        assertEquals(Surface.ROTATION_0, surfaceRotationFor(0))
        assertEquals(Surface.ROTATION_270, surfaceRotationFor(90))
        assertEquals(Surface.ROTATION_90, surfaceRotationFor(270))
    }

    @Test fun contentStaysUprightWhetherOrNotTheScreenTurned() {
        // Portrait-locked phone turned anticlockwise: content turns clockwise.
        assertEquals(90, contentDegrees(270, Surface.ROTATION_0))
        // Large screen that rotated itself: nothing more to do.
        assertEquals(0, contentDegrees(270, Surface.ROTATION_90))
        assertEquals(0, contentDegrees(90, Surface.ROTATION_270))
    }
}
