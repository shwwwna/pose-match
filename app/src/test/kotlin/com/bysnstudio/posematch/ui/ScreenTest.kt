package com.bysnstudio.posematch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.bysnstudio.posematch.FakeGallery
import com.bysnstudio.posematch.NoticeBar
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.ManualLimits
import com.bysnstudio.posematch.camera.Metered
import com.bysnstudio.posematch.camera.WhiteBalance
import com.bysnstudio.posematch.camera.Zoom
import com.bysnstudio.posematch.camera.isosWithin
import com.bysnstudio.posematch.camera.shuttersWithin
import com.bysnstudio.posematch.figures
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.reference.Shot
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the real screens with a painted scene in place of the camera. Pictures of them land in
 * app/build/screenshots, which is the only way to see the app where there is no phone or emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = GALAXY)
abstract class ScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected val app = ApplicationProvider.getApplicationContext<Application>()
    protected val model = PoseMatchModel(app)
    protected val camera = model.camera
    protected var turn by mutableIntStateOf(0)
    protected var scene by mutableStateOf(figures[0].draw(900, 1200, shift = 0.06f, zoom = 0.9f))

    @Before fun likeAGalaxy() {
        FakeGallery.start()
        camera.modes = CameraMode.entries
        camera.hasBothSides = true
        camera.hasFlash = true
        camera.zoom = Zoom(1f, 0.6f, 10f)
        camera.brightnessSteps = -20..20
        camera.limits = ManualLimits(isosWithin(50, 3200), shuttersWithin(100_000, 500_000_000), WhiteBalance.entries, 10f, true)
        camera.metered = Metered(iso = 200, shutter = 8_000_000, focus = 0.6f)
    }

    protected fun addPoses(count: Int = figures.size) {
        val before = model.library.poses.size
        model.addPoses(List(count) { FakeGallery.add(app, "pose$it.jpg", figures[it % figures.size].draw(if (it == 1) 1200 else 900, if (it == 1) 900 else 1200)) })
        waitFor { !model.importing && model.library.poses.size == before + count }
    }

    protected fun show(content: @Composable () -> Unit) = rule.setContent {
        PoseMatchTheme {
            Box {
                content()
                NoticeBar(model)
            }
        }
    }

    protected fun showCamera() = show {
        CameraScreen(model, turn, {}) { Image(scene.asImageBitmap(), "view", it, contentScale = ContentScale.FillBounds) }
    }

    /** Waits for work on other threads, such as reading files. */
    protected fun waitFor(done: () -> Boolean) = rule.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        done()
    }

    protected fun drawn(): Bitmap = rule.runOnIdle {
        val view = rule.activity.window.decorView
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    /** Gives pictures that load on other threads time to arrive. */
    protected fun settle() = repeat(20) {
        Thread.sleep(10)
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    protected fun picture(name: String) {
        settle()
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use { drawn().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun shoot(pose: Int, width: Int, height: Int) {
        val uri = FakeGallery.add(app, "shot$pose.jpg", figures[pose].draw(width, height, shift = 0.05f, zoom = 0.94f)).toString()
        model.record(Shot(uri, model.library.poses[pose].id, Placement()))
    }

    protected fun SemanticsNodeInteraction.isShown() = runCatching { assertIsDisplayed() }.isSuccess

    protected val chosen get() = model.library.poses.indexOf(model.library.selected)
    protected val placement get() = model.library.selected!!.placement
}

/** A Galaxy S24, less the height of its system bars, which tests don't draw. */
const val GALAXY = "w360dp-h732dp-xxhdpi"
