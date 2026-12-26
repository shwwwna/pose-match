package com.bysnstudio.posematch.ui

import android.graphics.Color
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Looper
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import com.bysnstudio.posematch.FakeGallery
import com.bysnstudio.posematch.FakeVideoReader
import com.bysnstudio.posematch.Screen
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.Clip
import com.bysnstudio.posematch.figures
import com.bysnstudio.posematch.isNear
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.plain
import com.bysnstudio.posematch.reference.Shot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowMediaPlayer.MediaInfo
import java.time.Duration

/** Real playback needs a phone. These check what the app asks of the player, and what it shows around it. */
@Config(shadows = [FakeVideoReader::class])
class VideoPoseTest : ScreenTest() {
    private val players = mutableListOf<MediaPlayer>()
    private val playing get() = players.last().isPlaying
    private val pose get() = model.library.selected!!

    @Before fun watchPlayers() {
        ShadowMediaPlayer.setMediaInfoProvider { MediaInfo(4000, 0) }
        ShadowMediaPlayer.setCreateListener { player, _ -> players += player }
    }

    private fun addVideo(count: Int = 1) {
        val before = model.library.poses.size
        model.addPoses(List(count) { FakeGallery.addVideo(app, "dance$it.mp4") })
        waitFor { !model.importing && model.library.poses.size == before + count }
    }

    private fun View.textures(): List<TextureView> =
        if (this is TextureView) listOf(this) else (this as? ViewGroup)?.run { List(childCount) { getChildAt(it).textures() }.flatten() }.orEmpty()

    private fun texture() = rule.runOnIdle { rule.activity.window.decorView.textures().single() }

    /** Does what a phone does by itself once the view is on the screen. */
    private fun startVideo(): TextureView {
        val view = texture()
        rule.runOnUiThread { view.surfaceTextureListener!!.onSurfaceTextureAvailable(SurfaceTexture(0), 300, 400) }
        pass(100)
        rule.runOnUiThread { view.surfaceTextureListener!!.onSurfaceTextureUpdated(view.surfaceTexture ?: SurfaceTexture(1)) }
        rule.waitForIdle()
        return view
    }

    private fun pass(milliseconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))
        rule.mainClock.advanceTimeBy(milliseconds)
        rule.waitForIdle()
    }

    @Test fun playsSilentlyInALoop() {
        addVideo()
        showCamera()
        startVideo()
        assertTrue(playing)
        assertTrue(players.last().isLooping)
        assertEquals(0f, shadowOf(players.last()).leftVolume)
        assertEquals(0f, shadowOf(players.last()).rightVolume)
        pass(1000)
        assertTrue("was ${model.player!!.time}", model.player!!.time in 900..1300)
        rule.onNodeWithText("0:01").assertIsDisplayed()
    }

    @Test fun showsAStillUntilTheVideoIsReady() {
        addVideo()
        model.setOpacity(1f)
        showCamera()
        picture("12-video-pose")
        assertFalse(model.player!!.showing)
        startVideo()
        assertTrue(model.player!!.showing)
    }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun fitsASmallPhone() {
        addVideo()
        addPoses(4)
        model.select(model.library.poses[0].id)
        showCamera()
        rule.onNodeWithContentDescription("Freeze pose").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove pose").assertIsDisplayed()
        rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        picture("16-video-pose-small")
    }

    @Test fun freezesAndGoesOn() {
        addVideo()
        showCamera()
        startVideo()
        pass(1500)
        rule.onNodeWithContentDescription("Freeze pose").performClick()
        pass(50)
        assertFalse(playing)
        assertTrue("was ${pose.pausedAt}", pose.pausedAt!! in 1400..1800)
        rule.onNodeWithContentDescription("Play pose").performClick()
        pass(50)
        assertTrue(playing)
        assertNull(pose.pausedAt)
        assertTrue("goes on from there", model.player!!.now >= 1400)
    }

    @Test fun slidingPicksAMomentAndStaysThere() {
        addVideo()
        showCamera()
        startVideo()
        rule.onNodeWithContentDescription("Moment in the pose video").performTouchInput { swipe(centerLeft + Offset(30f, 0f), center) }
        pass(100)
        assertFalse(playing)
        assertTrue("was ${pose.pausedAt}", pose.pausedAt!! in 1500..2200)
        assertEquals(pose.pausedAt, players.last().currentPosition)
        pass(1000)
        assertEquals(pose.pausedAt, players.last().currentPosition)
    }

    @Test fun aFrozenVideoShowsItsMomentWithoutPlaying() {
        addVideo()
        model.scrub(2500)
        model.setOpacity(1f)
        showCamera()
        picture("13-video-pose-frozen")
        val sky = figures[2].draw(30, 40).getPixel(0, 0)
        val screen = drawn()
        assertTrue(screen.isNear(screen.width / 4, screen.height * 3 / 10, sky))
        startVideo()
        assertFalse(playing)
        assertEquals(2500, players.last().currentPosition)
    }

    @Test fun eachTakeStartsWithThePose() {
        addVideo()
        model.change(model.setup.copy(mode = CameraMode.Video))
        showCamera()
        startVideo()
        pass(2000)
        rule.runOnUiThread { model.player!!.restart() }
        pass(50)
        assertTrue("was ${model.player!!.now}", model.player!!.now < 300)

        camera.clip = Clip(3)
        rule.waitForIdle()
        assertTrue(playing)
        picture("14-video-pose-recording")
        camera.clip = Clip(3, paused = true)
        rule.waitForIdle()
        assertFalse("waits along with the recording", playing)
        assertNull("but it isn't frozen", pose.pausedAt)
        camera.clip = Clip(3)
        rule.waitForIdle()
        assertTrue(playing)

        model.scrub(1000)
        rule.runOnUiThread { model.player!!.restart() }
        pass(50)
        assertEquals("a frozen pose stays put", 1000, model.player!!.now)
    }

    @Test fun hidingDoesNotStartItOver() {
        addVideo()
        showCamera()
        val view = startVideo()
        pass(1000)
        val eye = rule.onNodeWithContentDescription("Hold to hide the pose")
        eye.performTouchInput { down(center) }
        assertTrue(model.hidden)
        assertSame(view, texture())
        eye.performTouchInput { up() }
        assertEquals(1, players.size)
        assertTrue(playing)
    }

    @Test fun stopsInTheBackgroundAndGoesOnAfterwards() {
        addVideo()
        showCamera()
        startVideo()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertFalse(playing)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue(playing)
    }

    @Test fun switchingAndRemovingLetGoOfTheVideo() {
        addVideo(2)
        showCamera()
        startVideo()
        val first = players.last()
        rule.onNodeWithContentDescription("Video pose 2 of 2").performClick()
        rule.waitForIdle()
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(first).state)
        assertNotNull(model.player)
        startVideo()
        assertTrue(playing)
        rule.onNodeWithContentDescription("Remove pose").performClick()
        rule.onNodeWithContentDescription("Remove pose").performClick()
        rule.waitForIdle()
        assertTrue(players.all { shadowOf(it).state == ShadowMediaPlayer.State.END })
        assertNull(model.player)
        rule.onNodeWithContentDescription("Freeze pose").assertDoesNotExist()
    }

    @Test fun aVideoThatFailsFallsBackToItsStill() {
        addVideo()
        showCamera()
        startVideo()
        rule.runOnUiThread { shadowOf(players.last()).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0) }
        rule.waitForIdle()
        assertFalse(model.player!!.showing)
        rule.onNodeWithContentDescription("Freeze pose").performClick()
        assertNotNull(pose.pausedAt)
    }

    @Test fun comparesWithTheMomentOfThePhoto() {
        addVideo()
        val photo = FakeGallery.add(app, "shot.jpg", figures[3].draw(900, 1200)).toString()
        model.record(Shot(photo, pose.id, Placement(), time = 3200))
        model.open(Screen.Compare)
        show { CompareScreen(model) }
        waitFor { rule.onNodeWithText("Your photo").isShown() }
        picture("15-compare-video-pose")
        val sky = figures[3].draw(30, 40).getPixel(0, 0)
        val screen = drawn()
        assertTrue(screen.isNear(screen.width / 4, screen.height / 2 - screen.width / 4, sky))
    }

    @Test fun aVideoGoesExactlyWhereAPhotoWould() {
        // Every quarter a different color, so any wrong turn or flip shows.
        val picture = plain(300, 400, Color.WHITE)
        for (x in 0 until 300) for (y in 0 until 400) {
            picture.setPixel(x, y, if (y < 200) (if (x < 150) Color.RED else Color.GREEN) else (if (x < 150) Color.BLUE else Color.YELLOW))
        }
        val image = picture.asImageBitmap()
        var asVideo by mutableStateOf(false)
        var placement by mutableStateOf(Placement())
        show {
            Box(Modifier.aspectRatio(3f / 4f)) {
                if (asVideo) Image(image, null, Modifier.fillMaxSize().clipToBounds().placedAt(placement, 0.75f, 1f, turn), contentScale = ContentScale.FillBounds)
                else PoseOverlay(image, placement, Modifier.fillMaxSize(), 1f, turn)
            }
        }
        val places = listOf(Placement(), Placement(0.1f, -0.2f, 0.6f, 25f), Placement(-0.15f, 0.1f, 1.7f, -70f, flipped = true))
        for (degrees in listOf(0, 90, 270)) for (place in places) {
            turn = degrees
            placement = place
            asVideo = false
            val expected = drawn()
            asVideo = true
            val seen = drawn()
            var different = 0
            var checked = 0
            for (x in 5 until expected.width step 20) for (y in 5 until expected.width * 4 / 3 step 20) {
                checked++
                if (!seen.isNear(x, y, expected.getPixel(x, y))) different++
            }
            // Edges may differ by a pixel.
            assertTrue("$different of $checked differ at $degrees, $place", different < checked / 100)
        }
    }
}
