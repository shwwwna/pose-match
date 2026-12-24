package com.bysnstudio.posematch

import android.view.Surface.ROTATION_0
import android.view.Surface.ROTATION_180
import android.view.Surface.ROTATION_270
import android.view.Surface.ROTATION_90
import com.bysnstudio.posematch.camera.deviceRotation
import com.bysnstudio.posematch.camera.uprightAngle
import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationTest {
    @Test fun quarterTurns() {
        assertEquals(ROTATION_0, deviceRotation(0, ROTATION_90))
        assertEquals(ROTATION_270, deviceRotation(90, ROTATION_0))
        assertEquals(ROTATION_180, deviceRotation(180, ROTATION_0))
        assertEquals(ROTATION_90, deviceRotation(270, ROTATION_0))
        assertEquals(ROTATION_0, deviceRotation(359, ROTATION_90))
    }

    @Test fun lyingFlatKeepsTheLastRotation() = assertEquals(ROTATION_90, deviceRotation(-1, ROTATION_90))

    @Test fun tiltingNearHalfwayDoesNotFlicker() {
        assertEquals(ROTATION_0, deviceRotation(50, ROTATION_0))
        assertEquals(ROTATION_270, deviceRotation(50, ROTATION_270))
        assertEquals(ROTATION_270, deviceRotation(60, ROTATION_0))
        assertEquals(ROTATION_0, deviceRotation(310, ROTATION_0))
    }

    @Test fun iconsTurnAgainstTheDevice() {
        // Turned 90 degrees clockwise, so what's on screen has to turn back.
        assertEquals(-90f, uprightAngle(ROTATION_270, ROTATION_0), 0f)
        assertEquals(90f, uprightAngle(ROTATION_90, ROTATION_0), 0f)
        assertEquals(0f, uprightAngle(ROTATION_90, ROTATION_90), 0f)
    }
}
