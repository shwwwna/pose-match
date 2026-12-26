package com.bysnstudio.posematch.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class HeldTest {
    @Test fun clockwiseTiltTurnsPicturesTheOtherWay() {
        assertEquals(0, heldRotation(0, current = 0))
        assertEquals(270, heldRotation(90, current = 0))
        assertEquals(180, heldRotation(180, current = 0))
        assertEquals(90, heldRotation(270, current = 0))
        assertEquals(0, heldRotation(350, current = 90))
    }

    @Test fun ignoresSmallTiltsAndLyingFlat() {
        assertEquals(0, heldRotation(55, current = 0))
        assertEquals(0, heldRotation(305, current = 0))
        assertEquals(270, heldRotation(35, current = 270))
        assertEquals(90, heldRotation(-1, current = 90))
    }

    @Test fun nothingTurnsWhenTheDisplayAlreadyRotated() {
        assertEquals(0, turnOnDisplay(held = 270, display = 270))
        assertEquals(270, turnOnDisplay(held = 270, display = 0))
        assertEquals(90, turnOnDisplay(held = 0, display = 270))
    }
}
