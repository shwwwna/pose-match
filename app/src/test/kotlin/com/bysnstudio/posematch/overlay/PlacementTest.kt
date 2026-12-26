package com.bysnstudio.posematch.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlacementTest {
    private val portrait = Frame(300f, 400f)

    private fun Placement.step(
        centroid: Vec = Vec.Zero, pan: Vec = Vec.Zero, zoom: Float = 1f, twist: Float = 0f,
        frame: Frame = portrait, aspect: Float = 0.75f, turn: Int = 0,
    ) = moved(centroid, pan, zoom, twist, frame, aspect, turn)

    /** Where a point on the reference (in fractions of its size, from its center) lands on screen. */
    private fun Placement.onScreen(point: Vec, frame: Frame = portrait, aspect: Float = 0.75f, turn: Int = 0): Vec {
        val drawn = drawnIn(frame, aspect, turn)
        val local = Vec(point.x * drawn.width * drawn.scaleX, point.y * drawn.height * drawn.scaleY)
        return local.turned(drawn.rotation) + drawn.center
    }

    private fun assertNear(expected: Vec, actual: Vec) =
        assertTrue("expected $expected but was $actual", abs(expected.x - actual.x) < 0.01f && abs(expected.y - actual.y) < 0.01f)

    @Test fun untouchedReferenceFitsInsideTheFrame() {
        val wide = Placement().drawnIn(portrait, aspect = 1.5f)
        assertEquals(300f, wide.width, 0.01f)
        assertEquals(200f, wide.height, 0.01f)
        val tall = Placement().drawnIn(portrait, aspect = 0.5f)
        assertEquals(200f, tall.width, 0.01f)
        assertEquals(400f, tall.height, 0.01f)
    }

    @Test fun dragFollowsTheFinger() {
        for (turn in listOf(0, 90, 180, 270)) {
            val before = Placement(rotation = 20f, scale = 1.3f)
            val after = before.step(pan = Vec(30f, -45f), turn = turn)
            assertNear(before.onScreen(Vec.Zero, turn = turn) + Vec(30f, -45f), after.onScreen(Vec.Zero, turn = turn))
        }
    }

    @Test fun pinchAndTwistKeepThePointUnderTheFingersStill() {
        for (turn in listOf(0, 90, 180, 270)) for (flipped in listOf(false, true)) {
            val before = Placement(x = 0.1f, y = -0.05f, scale = 1.2f, rotation = 10f, flipped = flipped)
            val point = Vec(0.2f, 0.15f)
            val fingers = before.onScreen(point, turn = turn)
            val after = before.step(centroid = fingers, zoom = 1.4f, twist = 25f, turn = turn)
            assertNear(fingers, after.onScreen(point, turn = turn))
        }
    }

    @Test fun placementMeansTheSameOnAnyScreenSize() {
        val placement = Placement(x = 0.2f, y = -0.1f, scale = 1.5f, rotation = 30f)
        val point = Vec(0.3f, -0.4f)
        val small = placement.onScreen(point)
        val large = placement.onScreen(point, frame = Frame(3000f, 4000f))
        assertNear(small * 10f, large)
    }

    @Test fun sidewaysPhoneMatchesTheUprightLandscapePhoto() {
        // Turning what was on the portrait-locked screen must give exactly what is drawn over the landscape photo.
        val placement = Placement(x = 0.3f, y = 0.1f, scale = 1.1f, rotation = -12f)
        val point = Vec(0.25f, 0.4f)
        val onScreen = placement.onScreen(point, turn = 90)
        val onPhoto = placement.onScreen(point, frame = Frame(400f, 300f))
        assertNear(onPhoto.turned(90f), onScreen)
    }

    @Test fun referenceCannotBeLost() {
        for (aspect in listOf(0.3f, 0.75f, 3f)) for (scale in listOf(0.2f, 1f, 8f)) {
            val thrown = Placement(scale = scale).step(pan = Vec(99999f, 99999f), aspect = aspect)
            val drawn = thrown.drawnIn(portrait, aspect)
            val radius = minOf(drawn.width, drawn.height) * scale / 2
            val gap = Vec(drawn.center.x - 150f, drawn.center.y - 200f)
            assertTrue(gap.x * gap.x + gap.y * gap.y < radius * radius)
        }
    }

    @Test fun scaleHasLimits() {
        assertEquals(Placement.MAX_SCALE, Placement().step(zoom = 100f).scale)
        assertEquals(Placement.MIN_SCALE, Placement().step(zoom = 0.001f).scale)
    }

    @Test fun nearlyStraightSnapsStraight() {
        assertEquals(0f, Placement(rotation = 2f).snapped().rotation)
        assertEquals(-90f, Placement(rotation = -88f).snapped().rotation)
        assertEquals(180f, Placement(rotation = -179f).snapped().rotation)
        assertEquals(5f, Placement(rotation = 5f).snapped().rotation)
    }

    @Test fun rotationStaysInRange() {
        assertEquals(-170f, Placement(rotation = 170f).step(twist = 20f).rotation, 0.01f)
    }

    @Test fun flippingIsNotMoving() {
        assertFalse(Placement(flipped = true).isMoved)
        assertTrue(Placement(x = 0.1f).isMoved)
        assertEquals(Placement(flipped = true), Placement(x = 0.1f, flipped = true).reset())
    }
}
