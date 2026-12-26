package com.bysnstudio.posematch

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app as Android starts it, on a phone whose camera never answers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class MainActivityTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun startGallery() = FakeGallery.start()

    private fun allowCamera() = shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    private fun picture(index: Int) = FakeGallery.add(app, "shared$index.jpg", figures[index].draw(300, 400))
    private fun <T> ActivityScenario<MainActivity>.model(read: (PoseMatchModel) -> T): T {
        var result: T? = null
        onActivity { result = read(ViewModelProvider(it)[PoseMatchModel::class.java]) }
        @Suppress("UNCHECKED_CAST") return result as T
    }

    private fun waitFor(done: () -> Boolean) = rule.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        done()
    }

    @Test fun asksForTheCameraFirst() {
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onNodeWithText("Allow camera").assertIsDisplayed()
            it.onActivity { activity -> assertFalse("volume still changes the volume", activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, key())) }
        }
    }

    @Test fun opensTheCameraOnceAllowed() {
        allowCamera()
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onNodeWithContentDescription("Add poses").assertIsDisplayed()
            rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
            it.onActivity { activity -> assertTrue("volume is the shutter", activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, key())) }
        }
    }

    @Test fun takesInSharedPictures() {
        allowCamera()
        val several = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(picture(0), picture(1), picture(2)))
        ActivityScenario.launch<MainActivity>(several).use { scenario ->
            waitFor { scenario.model { it.library.poses.size == 3 && !it.importing } }
            rule.onNodeWithContentDescription("Pose 1 of 3").assertIsDisplayed()
            scenario.recreate()
            waitFor { scenario.model { it.loaded } }
            assertEquals("turning the phone must not add them again", 3, scenario.model { it.library.poses.size })
        }
    }

    @Test @Config(shadows = [FakeVideoReader::class])
    fun takesInASharedVideo() {
        allowCamera()
        val one = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, FakeGallery.addVideo(app, "dance.mp4"))
        assertTrue("offered when sharing a video", app.packageManager.queryIntentActivities(one, 0).any { it.activityInfo.name == MainActivity::class.java.name })
        ActivityScenario.launch<MainActivity>(one.setClass(app, MainActivity::class.java)).use { scenario ->
            waitFor { scenario.model { it.library.poses.size == 1 && !it.importing } }
            rule.onNodeWithContentDescription("Video pose 1 of 1").assertIsDisplayed()
            rule.onNodeWithContentDescription("Freeze pose").assertIsDisplayed()
        }
    }

    @Test fun saysSoWhenASharedPictureIsUnreadable() {
        allowCamera()
        val one = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("image/*")
            .putExtra(Intent.EXTRA_STREAM, Uri.parse("content://test.gallery/none.jpg"))
        ActivityScenario.launch<MainActivity>(one).use {
            waitFor { it.model { model -> model.notice != null } }
            rule.onNodeWithText("Some photos or videos couldn't be added and were skipped.").assertIsDisplayed()
        }
    }

    @Test fun posesSurviveARestart() {
        allowCamera()
        val one = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, picture(0))
        ActivityScenario.launch<MainActivity>(one).use { scenario ->
            waitFor { scenario.model { it.library.poses.size == 1 && !it.importing } }
            rule.onNodeWithContentDescription("Mirror pose").performClick()
            waitFor { File(app.filesDir, "library.json").run { exists() && readText().contains("\"flipped\":true") } }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor { scenario.model { it.library.poses.size == 1 } }
            assertTrue(scenario.model { it.library.selected!!.placement.flipped })
        }
    }

    private fun key() = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
}
