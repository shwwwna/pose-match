package com.bysnstudio.posematch.ui

import android.view.OrientationEventListener
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bysnstudio.posematch.Notice
import com.bysnstudio.posematch.PoseViewModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.camera.deviceRotation
import com.bysnstudio.posematch.camera.uprightAngle
import com.bysnstudio.posematch.overlay.drawReference
import com.bysnstudio.posematch.overlay.normalizeDegrees
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The screen's rotation as a Surface.ROTATION_* value. Not the device's: phones keep this screen upright. */
@Composable
fun displayRotation(): Int {
    LocalConfiguration.current // Read again when the screen turns.
    return LocalView.current.display?.rotation ?: Surface.ROTATION_0
}

/** [liveView] fills the frame with the camera picture. Tests put a plain box there. */
@Composable
fun CameraScreen(model: PoseViewModel, liveView: @Composable (Modifier) -> Unit) {
    TrackDeviceRotation(model)
    KeepScreenOn()

    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(model::importReference) }
    val pickPhoto = { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val choose = {
        model.cancelTimer()
        if (model.recent.isEmpty()) pickPhoto() else choosing = true
    }
    var peeking by remember { mutableStateOf(false) }

    val display = displayRotation()
    val upright = uprightAngle(model.deviceRotation, display)
    // Icons turn the short way round, so the target keeps counting past 180 instead of jumping back.
    var turn by remember { mutableFloatStateOf(upright) }
    LaunchedEffect(upright) { turn += normalizeDegrees(upright - turn) }
    val iconAngle by animateFloatAsState(turn, label = "icon angle")

    val frame: @Composable (Modifier) -> Unit = { modifier ->
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            // Exactly the photo's shape, with black around it instead of a cropped picture.
            val aspect = if (model.camera.isPortrait(display)) 3f / 4f else 4f / 3f
            val width = min(maxWidth, maxHeight * aspect)
            Frame(model, width, width / aspect, upright, peeking, choose, liveView)
        }
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        CameraControls(model, iconAngle, peeking, { peeking = it }, choose, modifier)
    }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                frame(Modifier.weight(1f))
                controls(Modifier.width(340.dp))
            }
        } else {
            Column {
                frame(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        }
    }
    if (choosing) {
        ReferenceSheet(model, onPickPhoto = pickPhoto, onDismiss = { choosing = false })
    }
}

@Composable
private fun Frame(
    model: PoseViewModel,
    width: Dp,
    height: Dp,
    uprightAngle: Float,
    peeking: Boolean,
    onChooseReference: () -> Unit,
    liveView: @Composable (Modifier) -> Unit,
) {
    val reference = model.reference
    val adjusting = reference != null && !model.locked
    var focusing by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusing) {
        delay(900)
        focusing = null
    }
    Box(
        Modifier.size(width, height).clipToBounds().pointerInput(Unit) {
            detectTapGestures { if (model.camera.focus(it)) focusing = it }
        },
        contentAlignment = Alignment.Center,
    ) {
        liveView(Modifier.fillMaxSize())

        // From here on, everything is laid out as the saved photo will be, and turned to match the device.
        val sideways = (uprightAngle / 90f).roundToInt() % 2 != 0
        val photoWidth = if (sideways) height else width
        val photoHeight = if (sideways) width else height
        Box(
            Modifier
                .requiredSize(photoWidth, photoHeight)
                .rotate(uprightAngle)
                .pointerInput(adjusting) {
                    detectTransformGestures { centroid, pan, zoom, twist ->
                        if (adjusting) {
                            model.moveReference(
                                centroid.x, centroid.y, pan.x, pan.y, zoom, twist,
                                size.width.toFloat(), size.height.toFloat(),
                            )
                        } else {
                            model.camera.zoomBy(zoom)
                        }
                    }
                },
        ) {
            if (reference != null && !peeking) {
                val description = stringResource(R.string.reference_over_camera)
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
                    drawIntoCanvas {
                        it.nativeCanvas.drawReference(
                            reference.bitmap, model.transform, size.width, size.height, model.opacity,
                        )
                    }
                }
            }
            if (reference == null && !model.camera.unavailable && model.countdown == 0) {
                Button(onChooseReference, Modifier.align(Alignment.Center)) {
                    Text(stringResource(R.string.pick_reference))
                }
            }
            if (model.camera.unavailable) {
                Label(stringResource(R.string.camera_unavailable), Modifier.align(Alignment.Center).padding(24.dp))
            }
            ModeLabel(model, adjusting, Modifier.align(Alignment.TopCenter).padding(12.dp))
            if (model.countdown > 0) {
                Text(
                    "${model.countdown}",
                    Modifier.align(Alignment.Center).semantics { liveRegion = LiveRegionMode.Assertive },
                    color = Color.White,
                    fontSize = 160.sp,
                    style = MaterialTheme.typography.displayLarge.copy(shadow = Shadow(Color.Black, blurRadius = 24f)),
                )
            }
            NoticeLabel(model.notice, model::clearNotice, Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }
        if (adjusting) Box(Modifier.fillMaxSize().border(2.dp, ReferenceColor))
        focusing?.let { FocusRing(it, Modifier.align(Alignment.TopStart)) }
        ShutterBlink(model.exposures)
    }
}

/** Says what a pinch does right now. */
@Composable
private fun ModeLabel(model: PoseViewModel, adjusting: Boolean, modifier: Modifier) {
    val zoom = "%.1f".format(model.camera.zoomRatio)
    when {
        adjusting -> Label(stringResource(R.string.mode_adjusting), modifier, ReferenceColor)
        model.reference != null -> Label(stringResource(R.string.mode_locked, zoom), modifier)
        model.camera.zoomRatio != 1f -> Label(stringResource(R.string.zoom, zoom), modifier)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    Text(
        text,
        modifier.background(Scrim, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        color = color,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
    )
}

/** Shows [notice] for a moment and reads it out. */
@Composable
fun NoticeLabel(notice: Notice?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2500)
            done()
        }
    }
    if (notice != null) {
        Label(stringResource(notice.text), modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

/** A short dark blink, so it's clear when the photo was taken. */
@Composable
private fun ShutterBlink(exposures: Int) {
    val darkness = remember { Animatable(0f) }
    val before = remember { exposures }
    LaunchedEffect(exposures) {
        if (exposures == before) return@LaunchedEffect
        darkness.snapTo(0.9f)
        darkness.animateTo(0f, tween(220))
    }
    Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = darkness.value) }
}

/** The camera picture. Runs the camera while it's on screen. */
@Composable
fun LiveView(model: PoseViewModel, modifier: Modifier) {
    val camera = model.camera
    val owner = LocalLifecycleOwner.current
    val display = displayRotation()
    LaunchedEffect(owner, model.frontCamera, display) { camera.start(owner, model.frontCamera, display) }
    DisposableEffect(owner) { onDispose { camera.stop() } }

    val request = camera.surfaceRequest ?: return
    CameraXViewfinder(request, modifier, coordinateTransformer = camera.screenToSurface)
}

@Composable
private fun TrackDeviceRotation(model: PoseViewModel) {
    val context = LocalContext.current
    val display = displayRotation()
    DisposableEffect(context, display) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                // Not blocked by the timer: people start it, then put the phone on a tripod.
                if (model.capturing) return
                val rotation = deviceRotation(orientation, model.deviceRotation)
                if (rotation != model.deviceRotation) model.onDeviceTurned(rotation)
            }
        }
        if (listener.canDetectOrientation()) listener.enable() else model.onDeviceTurned(display)
        onDispose { listener.disable() }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** A ring where the camera is focusing. */
@Composable
private fun FocusRing(position: Offset, modifier: Modifier) {
    Box(
        modifier
            .offset { IntOffset((position.x - 32.dp.toPx()).roundToInt(), (position.y - 32.dp.toPx()).roundToInt()) }
            .size(64.dp)
            .border(2.dp, Color.White, CircleShape),
    )
}
