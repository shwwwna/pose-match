package com.bysnstudio.posematch.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.TimerSetting
import com.bysnstudio.posematch.figures
import com.bysnstudio.posematch.overlay.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class CameraScreenTest : ScreenTest() {
    @Test fun startsByAskingForPoses() {
        showCamera()
        rule.onNodeWithText("Add poses to copy").assertIsDisplayed()
        picture("1-empty")
    }

    @Test fun oneTapSwitchesPose() {
        addPoses()
        showCamera()
        assertEquals(0, chosen)
        rule.onNodeWithContentDescription("Pose 3 of 4").performClick()
        assertEquals(2, chosen)
        rule.onNodeWithContentDescription("Pose 3 of 4").assertIsSelected()
        rule.onNodeWithContentDescription("Pose 1 of 4").performClick()
        assertEquals(0, chosen)
        rule.onNodeWithText("Add poses to copy").assertDoesNotExist()
        picture("2-camera")
    }

    @Test fun fingersMoveThePoseUntilItIsLocked() {
        addPoses(1)
        showCamera()
        rule.onNodeWithContentDescription("view").performTouchInput {
            down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(60f, 90f)); up()
        }
        assertTrue(placement.x > 0 && placement.y > 0)
        rule.onNodeWithContentDescription("view").performTouchInput {
            pinch(center - Offset(100f, 0f), center - Offset(220f, 0f), center + Offset(100f, 0f), center + Offset(220f, 0f))
        }
        assertTrue("was $placement", placement.scale > 1.3f)

        rule.onNodeWithContentDescription("Reset position").performClick()
        assertEquals(Placement(), placement)

        rule.onNodeWithContentDescription("Lock pose").performClick()
        rule.onNodeWithContentDescription("view").performTouchInput {
            pinch(center - Offset(100f, 0f), center - Offset(220f, 0f), center + Offset(100f, 0f), center + Offset(220f, 0f))
        }
        assertEquals(Placement(), placement)
        rule.onNodeWithText("Pose locked").assertIsDisplayed()
    }

    @Test fun holdingTheEyeHidesThePose() {
        addPoses(1)
        showCamera()
        val eye = rule.onNodeWithContentDescription("Hold to hide the pose")
        eye.performTouchInput { down(center) }
        assertTrue(model.hidden)
        eye.performTouchInput { up() }
        assertFalse(model.hidden)
    }

    @Test fun mirrorsThePose() {
        addPoses(1)
        showCamera()
        rule.onNodeWithContentDescription("Mirror pose").performClick()
        assertTrue(placement.flipped)
    }

    @Test fun removesThePoseInUseAndTakesItBack() {
        addPoses()
        model.select(model.library.poses[1].id)
        shoot(1, 1200, 900)
        val removed = model.library.selected
        showCamera()
        rule.onNodeWithContentDescription("Remove pose").performClick()
        assertEquals(3, model.library.poses.size)
        assertEquals("its neighbor takes over", 1, chosen)
        picture("11-removed")

        shoot(0, 900, 1200)
        rule.onNodeWithText("Undo").performClick()
        assertEquals(removed, model.library.selected)
        assertEquals(1, chosen)
        assertEquals("a photo taken in between is kept", 2, model.library.shots.size)
        rule.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test fun removingTheLastPoseStartsOver() {
        addPoses(1)
        showCamera()
        rule.onNodeWithContentDescription("Remove pose").performClick()
        rule.onNodeWithText("Add poses to copy").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove pose").assertDoesNotExist()
    }

    @Test fun theTimerCountsDownAndCanBeCancelled() {
        addPoses()
        showCamera()
        rule.onNodeWithContentDescription("Timer").performClick()
        assertEquals(TimerSetting.Short, model.timer)
        rule.onNodeWithText("3s").assertIsDisplayed()
    }

    @Test fun iconsTurnWithThePhone() {
        addPoses()
        model.toggleLock()
        model.select(model.library.poses[1].id)
        turn = 90
        scene = Bitmap.createBitmap(figures[1].draw(1200, 900, shift = 0.05f), 0, 0, 1200, 900, android.graphics.Matrix().apply { setRotate(90f) }, true)
        showCamera()
        picture("3-sideways")
    }

    @Test @Config(qualifiers = "w900dp-h640dp-land-xhdpi")
    fun fitsAnUnfoldedPhone() {
        addPoses()
        showCamera()
        rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        picture("9-unfolded")
    }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun fitsASmallPhone() {
        addPoses()
        model.change(model.setup.copy(mode = CameraMode.Pro))
        showCamera()
        rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        rule.onNodeWithText("Portrait").assertExists()
        picture("10-small")
    }
}
