package com.bysnstudio.posematch.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.bysnstudio.posematch.overlay.OverlayTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.onNodeWithTag

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var shots = 0
    private var transform = OverlayTransform()

    private fun show(reference: ImageBitmap?) = rule.setContent {
        MaterialTheme(PoseColors) {
            CameraScreen(
                reference = reference, transform = transform, opacity = 0.4f, contentDegrees = 0, canShoot = true,
                onTransform = { transform = it(transform) }, onOpacity = {}, onReset = {}, onPick = {},
                onShoot = { shots++ },
                viewfinder = { Box(Modifier.fillMaxSize().testTag("viewfinder")) },
            )
        }
    }

    @Test fun startsByAskingForAReference() {
        show(null)
        rule.onNodeWithText("Choose a reference photo to start.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Reference opacity").assertDoesNotExist()
        rule.onNodeWithContentDescription("Take photo").performClick()
        assertEquals(1, shots)
    }

    @Test fun withAReferenceItCanBeAdjusted() {
        show(ImageBitmap(30, 40))
        rule.onNodeWithContentDescription("Reference opacity").assertIsDisplayed()
        // The overlay sits over the viewfinder, so a swipe there drags the reference.
        rule.onNodeWithTag("viewfinder").performTouchInput { swipeRight() }
        rule.runOnIdle { assertTrue(transform.offsetX > 0.1f) }
        rule.onNodeWithContentDescription("Hold to hide reference").assertIsDisplayed()
        rule.onNodeWithContentDescription("Reset position").assertIsDisplayed()
    }

    @Test fun viewfinderIsExactlyThreeByFour() {
        show(null)
        val size = rule.onNodeWithTag("viewfinder").fetchSemanticsNode().size
        assertEquals(0.75f, size.width.toFloat() / size.height, 0.005f)
    }

    @Test fun permissionScreenExplainsAndOffersSettings() {
        var opened = false
        rule.setContent { PermissionScreen(onAllow = {}, onSettings = { opened = true }) }
        rule.onNodeWithText("needs the camera", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Open Settings").performClick()
        assertTrue(opened)
    }
}
