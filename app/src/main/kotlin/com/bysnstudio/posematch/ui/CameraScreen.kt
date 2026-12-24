package com.bysnstudio.posematch.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.overlay.Point
import com.bysnstudio.posematch.overlay.Size
import com.bysnstudio.posematch.overlay.containSize
import com.bysnstudio.posematch.overlay.uprightFrame
import kotlin.math.roundToInt

/** The camera screen, without the camera: [viewfinder] fills the frame. */
@Composable
fun CameraScreen(
    reference: ImageBitmap?,
    transform: OverlayTransform,
    opacity: Float,
    contentDegrees: Int,
    canShoot: Boolean,
    onTransform: ((OverlayTransform) -> OverlayTransform) -> Unit,
    onOpacity: (Float) -> Unit,
    onReset: () -> Unit,
    onPick: () -> Unit,
    onShoot: () -> Unit,
    viewfinder: @Composable (portrait: Boolean) -> Unit,
) {
    var hidden by remember { mutableStateOf(false) }
    val turn = shortestTurn(contentDegrees)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        val portrait = maxHeight >= maxWidth

        val frame: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) {
                // Exactly the camera's shape, so nothing shown here is cropped from the photo.
                Box(Modifier.aspectRatio(if (portrait) 3f / 4f else 4f / 3f, !portrait).clipToBounds()) {
                    viewfinder(portrait)
                    if (reference != null) {
                        Overlay(reference, transform, if (hidden) 0f else opacity, contentDegrees, onTransform)
                    } else {
                        Text(
                            stringResource(R.string.start_hint),
                            Modifier.align(Alignment.Center).padding(24.dp).rotate(turn)
                                .background(Color.Black.copy(alpha = 0.7f)).padding(12.dp),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                if (reference != null) {
                    val label = stringResource(R.string.opacity)
                    Slider(opacity, onOpacity, Modifier.semantics { contentDescription = label })
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    RoundButton(R.drawable.ic_picture, R.string.pick_reference, turn, Modifier.clickable(onClick = onPick))
                    RoundButton(
                        R.drawable.ic_eye_off, R.string.hide_reference, turn,
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                hidden = true
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    hidden = false
                                }
                            })
                        },
                        enabled = reference != null,
                    )
                    Shutter(canShoot, onShoot)
                    RoundButton(
                        R.drawable.ic_reset, R.string.reset_position, turn,
                        Modifier.clickable(enabled = reference != null, onClick = onReset),
                        enabled = reference != null,
                    )
                }
            }
        }

        if (portrait) {
            Column(Modifier.fillMaxSize()) {
                frame(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                frame(Modifier.weight(1f).align(Alignment.CenterVertically))
                controls(Modifier.width(320.dp))
            }
        }
    }
}

@Composable
private fun Overlay(
    image: ImageBitmap,
    transform: OverlayTransform,
    alpha: Float,
    contentDegrees: Int,
    onTransform: ((OverlayTransform) -> OverlayTransform) -> Unit,
) {
    val degrees by rememberUpdatedState(contentDegrees)
    val apply by rememberUpdatedState(onTransform)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, twist ->
                // Fingers move in screen space; the transform lives in the upright frame.
                val fromCentre = Point(centroid.x - size.width / 2f, centroid.y - size.height / 2f)
                val width = uprightFrame(Size(size.width.toFloat(), size.height.toFloat()), degrees).width
                apply {
                    it.gesture(
                        fromCentre.rotated(-degrees.toFloat()),
                        Point(pan.x, pan.y).rotated(-degrees.toFloat()),
                        zoom, twist, width,
                    )
                }
            }
        },
    ) {
        val upright = uprightFrame(Size(size.width, size.height), contentDegrees)
        val fit = containSize(Size(image.width.toFloat(), image.height.toFloat()), upright)
        val drawn = IntSize(fit.width.roundToInt(), fit.height.roundToInt())
        withTransform({
            translate(center.x, center.y)
            rotate(contentDegrees.toFloat(), pivot = androidx.compose.ui.geometry.Offset.Zero)
            translate(transform.offsetX * upright.width, transform.offsetY * upright.width)
            rotate(transform.rotation, pivot = androidx.compose.ui.geometry.Offset.Zero)
            scale(transform.scale, transform.scale, pivot = androidx.compose.ui.geometry.Offset.Zero)
        }) {
            translate(-drawn.width / 2f, -drawn.height / 2f) {
                drawImage(image, dstOffset = IntOffset.Zero, dstSize = drawn, alpha = alpha)
            }
        }
    }
}

/** Turns icons with the phone, taking the short way round. */
@Composable
private fun shortestTurn(degrees: Int): Float {
    var total by remember { mutableIntStateOf(degrees) }
    total += Math.floorMod(degrees - total + 180, 360) - 180
    val animated by animateFloatAsState(total.toFloat(), label = "turn")
    return animated
}

@Composable
private fun RoundButton(icon: Int, label: Int, turn: Float, action: Modifier, enabled: Boolean = true) {
    val description = stringResource(label)
    Box(
        Modifier.size(56.dp).alpha(if (enabled) 1f else 0.35f)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .then(if (enabled) action else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.rotate(turn), tint = Color.White)
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.take_photo)
    Box(
        Modifier.size(76.dp).alpha(if (enabled) 1f else 0.35f)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .background(Color.White, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    )
}

@Composable
fun PermissionScreen(onAllow: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.permission_why), textAlign = TextAlign.Center)
        Button(onAllow) { Text(stringResource(R.string.permission_allow)) }
        OutlinedButton(onSettings) { Text(stringResource(R.string.permission_settings)) }
    }
}
