package com.bysnstudio.posematch.ui

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.bysnstudio.posematch.FakeGallery
import com.bysnstudio.posematch.Screen
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.Clip
import com.bysnstudio.posematch.figures
import com.bysnstudio.posematch.isNear
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.plain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtherScreensTest : ScreenTest() {
    @Test fun theOverlayIsDrawnWhereTheExportPutsIt() {
        // A red corner on a white pose, over a blue camera view, with the phone upright and then on its side.
        val pose = plain(300, 400, Color.WHITE)
        for (x in 0..59) for (y in 0..59) pose.setPixel(x, y, Color.RED)
        model.addPoses(listOf(FakeGallery.add(app, "corner.png", pose)))
        waitFor { model.library.poses.size == 1 && !model.importing }
        model.setOpacity(1f)
        model.toggleLock()
        scene = plain(300, 400, Color.BLUE)
        show { Box { PoseOverlay(rememberPose(model.store, model.library.selected!!, 1600) ?: return@Box, Placement(), Modifier.fillMaxSize(), 1f, turn) } }
        picture("test-overlay")
        val upright = drawn()
        val height = upright.width * 4 / 3
        val top = (upright.height - height) / 2
        assertTrue(upright.isNear(20, top + 20, Color.RED))
        turn = 90
        val side = drawn()
        // Turned clockwise, the top left corner of the pose is at the top right.
        val shown = side.width * 3 / 4
        assertTrue(side.isNear(side.width - 20, (side.height - shown) / 2 + 20, Color.RED))
    }

    @Test fun videoShowsTheClockAndAStopButton() {
        addPoses()
        model.change(model.setup.copy(mode = CameraMode.Video))
        camera.frameAspect = 9f / 16f
        scene = figures[0].draw(900, 1600)
        showCamera()
        rule.onNodeWithContentDescription("Start recording").assertIsDisplayed()
        camera.clip = Clip(72)
        rule.onNodeWithText("1:12 · no sound").assertIsDisplayed()
        rule.onNodeWithContentDescription("Stop recording").assertIsDisplayed()
        rule.onNodeWithContentDescription("Pose 2 of 4").performClick()
        assertEquals("poses can change mid-video", 1, chosen)
        rule.onNodeWithContentDescription("Pose 1 of 4").performClick()
        picture("5-video")
    }

    @Test fun proModeTakesOverExposure() {
        addPoses()
        model.change(model.setup.copy(mode = CameraMode.Pro))
        showCamera()
        rule.onNodeWithText("1/125").assertIsDisplayed()
        rule.onNodeWithText("ISO").performClick()
        rule.onNodeWithContentDescription("ISO").performTouchInput { swipe(center, centerRight) }
        rule.waitForIdle()
        assertEquals(3200, model.manual.iso)
        assertEquals("speed is held where metering left it", 8_000_000L, model.manual.shutter)
        picture("4-pro")
        model.tune(ProSetting.Iso.automatic(model.manual))
        assertNull(model.manual.shutter)
    }

    @Test fun allPosesPicksRemovesAndUndoes() {
        addPoses(9)
        model.open(Screen.Poses)
        show { PosesScreen(model) {} }
        rule.onNodeWithText("Edit").performClick()
        rule.onNodeWithContentDescription("Remove pose 2").performClick()
        assertEquals(8, model.library.poses.size)
        rule.onNodeWithText("Undo").performClick()
        assertEquals(9, model.library.poses.size)
        rule.onNodeWithText("Done").performClick()
        picture("6-all-poses")
        rule.onNodeWithContentDescription("Pose 5 of 9").performClick()
        assertEquals(4, chosen)
        assertEquals(Screen.Camera, model.screen)
    }

    @Test fun comparesTheLatestPhoto() {
        addPoses()
        shoot(1, 1200, 900)
        shoot(0, 900, 1200)
        model.open(Screen.Compare)
        show { CompareScreen(model) }
        waitFor { rule.onNodeWithText("Your photo").isShown() }
        picture("7-compare")
        rule.onNodeWithText("Hold to swap").performClick()
        val photo = rule.onNodeWithContentDescription("Hold the photo to see the pose")
        photo.performTouchInput { down(center) }
        rule.onNodeWithText("The pose").assertIsDisplayed()
        photo.performTouchInput { up() }
        rule.onNodeWithText("The pose").assertDoesNotExist()
        picture("8-compare-swap")
    }

    @Test fun saysSoWhenThePhotoWasDeleted() {
        addPoses(1)
        shoot(0, 900, 1200)
        FakeGallery.delete(app, "shot0.jpg")
        model.open(Screen.Compare)
        show { CompareScreen(model) }
        waitFor { rule.onNodeWithText("This photo is no longer in your gallery.").isShown() }
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()
        assertEquals(Screen.Camera, model.screen)
    }

    @Test fun explainsWhyItNeedsTheCamera() {
        show { PermissionScreen(refused = false, {}, {}) }
        rule.onNodeWithText("Allow camera").assertIsDisplayed()
        picture("0-permission")
    }
}
