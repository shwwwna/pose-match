package com.bysnstudio.posematch

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as Sky
import androidx.test.core.app.ApplicationProvider
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.ui.CameraScreen
import com.bysnstudio.posematch.ui.CompareScreen
import com.bysnstudio.posematch.ui.PermissionScreen
import com.bysnstudio.posematch.ui.PoseMatchTheme
import com.bysnstudio.posematch.ui.ReferenceList
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen, with a gradient in place of the camera. Pictures of each land in app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model by lazy { PoseViewModel(app) }

    private fun figure(width: Int, height: Int, lean: Float, background: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = Color.WHITE; strokeWidth = height / 18f; strokeCap = Paint.Cap.ROUND }
        Canvas(bitmap).apply {
            drawColor(background)
            rotate(lean, width / 2f, height / 2f)
            val x = width / 2f
            val h = height.toFloat()
            drawCircle(x, h * .25f, h * .07f, paint)
            drawLine(x, h * .35f, x, h * .6f, paint)
            drawLine(x, h * .4f, x + h * .15f, h * .25f, paint)
            drawLine(x, h * .4f, x - h * .12f, h * .55f, paint)
            drawLine(x, h * .6f, x - h * .1f, h * .85f, paint)
            drawLine(x, h * .6f, x + h * .1f, h * .85f, paint)
        }
        return bitmap
    }

    private fun addReference(color: Int = Color.rgb(140, 40, 60)) {
        val bytes = ByteArrayOutputStream().also {
            figure(600, 900, 8f, color).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        val uri = Uri.parse("content://other.app/$color")
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
        val before = model.reference
        model.importReference(uri)
        waitFor { model.reference !== before }
    }

    private fun show(content: @Composable () -> Unit) =
        rule.setContent { PoseMatchTheme { Surface(Modifier.fillMaxSize(), content = content) } }

    private fun showCamera() = show {
        CameraScreen(model) { Box(it.background(Brush.verticalGradient(listOf(Sky(0xFF7DA7C7), Sky(0xFF5B6B4A))))) }
    }

    /** For work on other threads, which the test clock doesn't cover. */
    private fun waitFor(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "Still not true after 5 seconds" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        rule.waitForIdle()
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        val view = rule.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(image)) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun permission() {
        var allow = 0
        var settings = 0
        show { PermissionScreen(true, { allow++ }, { settings++ }) }
        rule.onNodeWithText("Open Settings").performClick()
        rule.onNodeWithText("Ask again").performClick()
        assertEquals(1 to 1, allow to settings)
        picture("permission")
    }

    @Test fun plainCamera() {
        showCamera()
        rule.onNodeWithText("Pick a reference photo").assertIsDisplayed()
        rule.onNodeWithText("Lock").assertDoesNotExist()
        rule.onNodeWithContentDescription("Take photo").assertIsEnabled()
        picture("camera-empty")
    }

    @Test fun lockedReferenceDoesNotMove() {
        showCamera()
        addReference()
        val reference = rule.onNodeWithContentDescription("Reference photo over the camera")
        fun drag() = reference.performTouchInput {
            down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(60f, 40f)); up()
        }
        rule.onNodeWithText("Moving the reference").assertIsDisplayed()
        drag()
        rule.waitForIdle()
        val moved = model.transform
        assertTrue(moved.x > 0f)
        picture("camera-adjusting")

        rule.onNodeWithText("Lock").performClick()
        rule.onNodeWithText("Reset").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertIsNotEnabled()
        drag()
        rule.waitForIdle()
        assertEquals(moved, model.transform)
        picture("camera-locked")
    }

    @Test fun pinchResizes() {
        showCamera()
        addReference()
        rule.onNodeWithContentDescription("Reference photo over the camera").performTouchInput {
            pinch(center - Offset(40f, 0f), center - Offset(160f, 0f), center + Offset(40f, 0f), center + Offset(160f, 0f))
        }
        rule.waitForIdle()
        assertTrue(model.transform.scale > 2f)
        rule.onNodeWithText("Reset").performClick()
        rule.waitForIdle()
        assertEquals(OverlayTransform(), model.transform)
    }

    @Test fun holdingHidesTheReference() {
        showCamera()
        addReference()
        rule.onNodeWithText("Hold to hide").performTouchInput { down(center) }
        rule.onNodeWithContentDescription("Reference photo over the camera").assertDoesNotExist()
        rule.onNodeWithText("Hold to hide").performTouchInput { up() }
        rule.onNodeWithContentDescription("Reference photo over the camera").assertIsDisplayed()
    }

    @Test fun heldSideways() {
        showCamera()
        addReference()
        rule.runOnIdle { model.onDeviceTurned(Surface.ROTATION_90) }
        // Dragging down the screen is dragging right for someone holding the phone on its side.
        rule.onNodeWithContentDescription("Reference photo over the camera").performTouchInput {
            down(center); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)); up()
        }
        rule.waitForIdle()
        assertTrue(model.transform.x > 0f)
        assertEquals(0f, model.transform.y, 0.01f)
        picture("camera-sideways")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallPhone() {
        showCamera()
        addReference()
        rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        picture("camera-small")
    }

    @Test @Config(qualifiers = "w1000dp-h700dp-land-mdpi") fun tablet() {
        showCamera()
        addReference()
        rule.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        picture("camera-tablet")
    }

    @Test fun recentReferences() {
        show { ReferenceList(model, {}, {}) }
        addReference()
        addReference(Color.rgb(30, 90, 90))
        val second = model.reference!!.id
        waitFor { model.recent.size == 2 }
        picture("references")
        rule.onNodeWithContentDescription("Recent reference 2").performClick()
        waitFor { model.reference?.id != second }
        assertNotEquals(second, model.recent.first())
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Remove recent reference 1").performClick()
        rule.waitForIdle()
        assertNull(model.reference)
        assertEquals(listOf(second), model.recent)
    }

    @Test fun eachReferenceKeepsItsPlace() {
        rule.setContent {}
        addReference()
        val first = model.reference!!.id
        model.flip()
        addReference(Color.BLUE)
        assertEquals(OverlayTransform(), model.transform)
        model.openReference(first)
        waitFor { model.reference?.id == first }
        assertTrue(model.transform.flipped)
    }

    private fun showCompare(width: Int, height: Int) {
        show { CompareScreen(model) }
        addReference()
        rule.runOnIdle {
            val photo = figure(width, height, -6f, Color.rgb(70, 90, 110))
            model.setShot(Shot(photo, model.reference, OverlayTransform(scale = 1.1f)))
            model.compare()
        }
        rule.waitForIdle()
    }

    @Test fun compare() {
        showCompare(900, 1200)
        rule.onNodeWithContentDescription("Reference").assertIsDisplayed()
        rule.onNodeWithContentDescription("Your photo").assertIsDisplayed()
        picture("compare-side-by-side")
        rule.onNodeWithText("Switch between").performClick()
        rule.onNodeWithContentDescription("Reference").assertDoesNotExist()
        rule.onRoot().performTouchInput { down(center) }
        rule.onNodeWithContentDescription("Reference").assertIsDisplayed()
        picture("compare-held")
        rule.onRoot().performTouchInput { up() }
        rule.onNodeWithContentDescription("Your photo").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back to the camera").performClick()
        rule.waitForIdle()
        assertTrue(!model.comparing)
    }

    @Test fun compareWidePhoto() {
        showCompare(1200, 900)
        picture("compare-wide")
    }
}
