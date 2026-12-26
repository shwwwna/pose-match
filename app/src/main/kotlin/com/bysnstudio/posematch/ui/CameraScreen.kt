package com.bysnstudio.posematch.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.Screen
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.CameraProblem
import com.bysnstudio.posematch.camera.FlashSetting
import com.bysnstudio.posematch.camera.PhotoShape
import com.bysnstudio.posematch.camera.TimerSetting
import com.bysnstudio.posematch.camera.after
import com.bysnstudio.posematch.camera.clock
import com.bysnstudio.posematch.camera.zoomLabel
import com.bysnstudio.posematch.camera.zoomPresets
import com.bysnstudio.posematch.overlay.Frame
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.overlay.Vec
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs

/**
 * [turn] is how far to turn things so they look upright to the person holding the phone.
 * [viewfinder] is a slot so the screen can be drawn in tests, where there is no camera.
 */
@Composable
fun CameraScreen(model: PoseMatchModel, turn: Int, onAddPoses: () -> Unit, viewfinder: @Composable (Modifier) -> Unit) {
    val iconTurn = animatedTurn(turn)
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink).safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { Viewfinder(model, turn, iconTurn, onAddPoses, viewfinder) }
                Column(Modifier.width(360.dp).fillMaxHeight(), Arrangement.Bottom) {
                    QuickSettings(model, iconTurn)
                    Spacer(Modifier.weight(1f))
                    Controls(model, iconTurn, onAddPoses)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                QuickSettings(model, iconTurn)
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Viewfinder(model, turn, iconTurn, onAddPoses, viewfinder) }
                Controls(model, iconTurn, onAddPoses)
            }
        }
    }
}

@Composable
private fun Controls(model: PoseMatchModel, turn: Float, onAddPoses: () -> Unit) {
    // Which Pro setting the slider is showing, if any.
    var tuning by remember(model.setup.mode) { mutableStateOf<ProSetting?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        PoseStrip(model, onAddPoses)
        if (model.setup.mode == CameraMode.Pro) ProRow(model, tuning) { tuning = if (tuning == it) null else it }
        val setting = tuning
        if (setting != null) {
            ProSlider(model, setting)
        } else {
            model.library.selected?.let { if (it.isVideo) VideoPoseTools(model, it, turn) }
            PoseTools(model, turn)
        }
        ShutterRow(model, turn)
        ModeRow(model)
    }
}

// The picture

@Composable
private fun Viewfinder(model: PoseMatchModel, turn: Int, iconTurn: Float, onAddPoses: () -> Unit, viewfinder: @Composable (Modifier) -> Unit) {
    val camera = model.camera
    val pose = model.library.selected
    val movesPose = pose != null && !model.locked && !model.hidden
    var focus by remember { mutableStateOf<Offset?>(null) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(focus, touches) {
        delay(4000)
        focus = null
    }

    Box(Modifier.aspectRatio(camera.frameAspect).background(Color.Black)) {
        viewfinder(Modifier.fillMaxSize())

        when {
            pose == null -> Unit
            // Stays there while hidden, or it would start over each time.
            pose.isVideo -> key(pose.id) { VideoPose(model, pose, if (model.hidden) 0f else model.library.opacity, turn) }
            else -> {
                val picture = rememberPose(model.store, pose, 1600)
                if (picture != null && !model.hidden) PoseOverlay(picture, pose.placement, Modifier.fillMaxSize(), model.library.opacity, turn)
            }
        }
        if (model.library.lines) GridLines()

        val canFocus = model.manual.focus == null && camera.request != null
        Touch(
            placement = pose?.placement.takeIf { movesPose },
            aspect = pose?.aspect ?: 1f,
            turn = turn,
            onPlace = model::place,
            onPlaced = model::placed,
            onZoom = camera::zoomBy,
            onTap = { point ->
                if (canFocus) {
                    focus = point
                    model.changeBrightness(0)
                    camera.focusAt(point)
                }
            },
        )
        focus?.let { FocusRing(it) }

        val clip = camera.clip
        val tags = Modifier.align(Alignment.TopStart).padding(10.dp)
        when {
            clip != null -> Tag(
                listOfNotNull(clock(clip.seconds), stringResource(R.string.no_sound).takeIf { !model.recordsSound }).joinToString(" · "),
                if (clip.paused) Slab else Alarm, tags, if (clip.paused) Cream else Ink,
            )
            pose == null -> Unit
            model.locked -> Tag(stringResource(R.string.tag_locked), CameraPink, tags)
            else -> Tag(stringResource(R.string.tag_moving), PoseYellow, tags)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterHorizontally,
        ) {
            if (focus != null && !camera.brightnessSteps.isEmpty() && camera.brightnessSteps.last > 0 && !model.manual.setsExposure) {
                BrightnessSlider(model) { touches++ }
            }
            if (camera.request != null || camera.zoom.max > 1f) ZoomButtons(camera.zoom.ratio, zoomPresets(camera.zoom.min, camera.zoom.max), iconTurn, camera::zoomTo)
        }
        if (movesPose && pose!!.placement.isMoved) {
            ToolButton(
                stringResource(R.string.reset_pose), model::resetPose, Modifier.align(Alignment.TopEnd).padding(8.dp),
                icon = R.drawable.ic_reset, lit = true, color = PoseYellow, size = 44.dp, turn = iconTurn,
            )
        }

        val problem = camera.problem
        when {
            problem != null -> CenterMessage(
                stringResource(
                    when (problem) {
                        CameraProblem.InUse -> R.string.problem_in_use
                        CameraProblem.Blocked -> R.string.problem_blocked
                        CameraProblem.Failed -> R.string.problem_failed
                    },
                ),
            )
            model.loaded && model.library.poses.isEmpty() && model.countdown == null && clip == null -> EmptyState(onAddPoses)
        }
        if (model.saving && model.setup.mode == CameraMode.Night) {
            Tag(stringResource(R.string.hold_still), CameraPink, Modifier.align(Alignment.Center))
        }
        model.countdown?.let { Countdown(it, iconTurn) }
        Blink(model.shutterCount)
    }
}

/** Drags, pinches and twists. They move the pose when there is a [placement], and otherwise zoom the camera. */
@Composable
private fun Touch(
    placement: Placement?,
    aspect: Float,
    turn: Int,
    onPlace: (Placement) -> Unit,
    onPlaced: () -> Unit,
    onZoom: (Float) -> Unit,
    onTap: (Offset) -> Unit,
) {
    val current by rememberUpdatedState(placement)
    val tap by rememberUpdatedState(onTap)
    Box(
        Modifier.fillMaxSize()
            .pointerInput(aspect, turn) {
                val frame = Frame(size.width.toFloat(), size.height.toFloat())
                val middle = Offset(size.width / 2f, size.height / 2f)
                // Follows the fingers exactly, while what is shown snaps to straight.
                var exact: Placement? = null
                detectMoves(
                    onStart = { exact = current },
                    onMove = { centroid, pan, zoom, twist ->
                        val from = exact
                        if (from == null) {
                            if (zoom != 1f) onZoom(zoom)
                        } else {
                            val next = from.moved((centroid - middle).vec, pan.vec, zoom, twist, frame, aspect, turn)
                            exact = next
                            onPlace(next.snapped())
                        }
                    },
                    onEnd = { if (exact != null) onPlaced() },
                )
            }
            .pointerInput(Unit) { detectTapGestures { tap(it) } },
    )
}

private val Offset.vec get() = Vec(x, y)

/** Compose's own transform detector, plus a start and an end. */
private suspend fun PointerInputScope.detectMoves(
    onStart: () -> Unit,
    onMove: (centroid: Offset, pan: Offset, zoom: Float, twist: Float) -> Unit,
    onEnd: () -> Unit,
) = awaitEachGesture {
    var moving = false
    var pan = Offset.Zero
    var zoom = 1f
    var twist = 0f
    awaitFirstDown(requireUnconsumed = false)
    try {
        do {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) break
            if (!moving) {
                pan += event.calculatePan()
                zoom *= event.calculateZoom()
                twist += event.calculateRotation()
                val span = event.calculateCentroidSize(useCurrent = false)
                val slop = viewConfiguration.touchSlop
                if (pan.getDistance() > slop || abs(1 - zoom) * span > slop || abs(twist * PI.toFloat() * span / 180f) > slop) {
                    moving = true
                    onStart()
                }
            }
            // There is no center once the last finger has lifted.
            val centroid = event.calculateCentroid(useCurrent = false)
            if (moving && centroid.isSpecified) {
                onMove(centroid, event.calculatePan(), event.calculateZoom(), event.calculateRotation())
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    } finally {
        if (moving) onEnd()
    }
}

@Composable
private fun GridLines() = Canvas(Modifier.fillMaxSize()) {
    for (third in 1..2) {
        val x = size.width * third / 3
        val y = size.height * third / 3
        // A dark edge keeps the lines visible over bright scenes.
        for ((color, width) in listOf(Color.Black.copy(alpha = 0.35f) to 3.dp.toPx(), Cream.copy(alpha = 0.75f) to 1.dp.toPx())) {
            drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
            drawLine(color, Offset(0f, y), Offset(size.width, y), width)
        }
    }
}

@Composable
private fun FocusRing(at: Offset) {
    val grow = remember(at) { Animatable(1.5f) }
    LaunchedEffect(at) { grow.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
    val half = 34.dp
    with(LocalDensity.current) {
        Box(
            Modifier.offset(at.x.toDp() - half, at.y.toDp() - half).size(half * 2)
                .graphicsLayer { scaleX = grow.value; scaleY = grow.value }
                .border(3.dp, CameraPink, CircleShape),
        )
    }
}

@Composable
private fun BrightnessSlider(model: PoseMatchModel, onTouch: () -> Unit) = Row(
    Modifier.width(240.dp).clip(CircleShape).background(Ink.copy(alpha = 0.7f)).padding(start = 12.dp, end = 16.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    val steps = model.camera.brightnessSteps
    Icon(painterResource(R.drawable.ic_bright), null, Modifier.size(20.dp), Cream)
    Bar(
        stringResource(R.string.brightness), model.brightness.toFloat(), steps.first.toFloat()..steps.last.toFloat(), CameraPink,
        Modifier.height(40.dp),
    ) {
        onTouch()
        model.changeBrightness(Math.round(it))
    }
}

@Composable
private fun ZoomButtons(ratio: Float, presets: List<Float>, turn: Float, onZoom: (Float) -> Unit) = Row {
    val active = presets.lastOrNull { it <= ratio + 0.05f } ?: presets.firstOrNull()
    for (preset in presets) {
        val on = preset == active
        val spoken = stringResource(R.string.zoom_to, zoomLabel(preset))
        Box(
            Modifier.weight(1f, fill = false).size(44.dp).clip(CircleShape).clickable(role = Role.Button) { onZoom(preset) }
                .semantics { contentDescription = spoken },
            Alignment.Center,
        ) {
            Box(
                Modifier.size(if (on) 40.dp else 34.dp).clip(CircleShape).background(if (on) CameraPink else Ink.copy(alpha = 0.7f)),
                Alignment.Center,
            ) {
                Text(
                    if (on) "${zoomLabel(ratio)}×" else zoomLabel(preset), Modifier.graphicsLayer { rotationZ = turn },
                    color = if (on) Ink else Cream, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BoxScope.EmptyState(onAddPoses: () -> Unit) = Column(
    Modifier.align(Alignment.Center).padding(20.dp).clip(RoundedCornerShape(28.dp)).background(Ink.copy(alpha = 0.88f)).padding(24.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterHorizontally,
) {
    Text(stringResource(R.string.empty_title), color = Cream, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(stringResource(R.string.empty_body), color = Cream, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    WideButton(stringResource(R.string.add_poses), onAddPoses, Modifier.padding(top = 4.dp))
}

@Composable
private fun BoxScope.CenterMessage(text: String) = Text(
    text,
    Modifier.align(Alignment.Center).padding(24.dp).clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.88f)).padding(20.dp),
    color = Cream, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
)

/** Big enough to read from across the room, for solo shoots on a tripod. */
@Composable
private fun BoxScope.Countdown(second: Int, turn: Float) {
    val pop = remember(second) { Animatable(1.25f) }
    LaunchedEffect(second) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
    Box(
        Modifier.align(Alignment.Center).size(230.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = turn }
            .clip(Burst()).background(CameraPink),
        Alignment.Center,
    ) { Text("$second", color = Ink, style = MaterialTheme.typography.displayLarge) }
}

@Composable
private fun Blink(count: Int) {
    val dark = remember { Animatable(0f) }
    val before = remember { count }
    LaunchedEffect(count) {
        if (count == before) return@LaunchedEffect
        dark.snapTo(1f)
        dark.animateTo(0f, tween(180))
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = dark.value }.background(Color.Black))
}

// Controls

@Composable
private fun QuickSettings(model: PoseMatchModel, turn: Float) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
) {
    if (model.recording) return@Row Spacer(Modifier.height(44.dp))
    val small = 44.dp
    if (model.flashChoices.size > 1) {
        val flash = model.flash
        ToolButton(
            stringResource(R.string.flash), model::nextFlash, size = small, turn = turn, lit = flash != FlashSetting.Off,
            icon = when (flash) {
                FlashSetting.Off -> R.drawable.ic_flash_off
                FlashSetting.Auto -> R.drawable.ic_flash_auto
                FlashSetting.On -> R.drawable.ic_flash
                FlashSetting.Torch -> R.drawable.ic_torch
            },
            state = stringResource(
                when (flash) {
                    FlashSetting.Off -> R.string.flash_off
                    FlashSetting.Auto -> R.string.flash_auto
                    FlashSetting.On -> R.string.flash_on
                    FlashSetting.Torch -> R.string.flash_torch
                },
            ),
        )
    }
    val timer = model.timer
    ToolButton(
        stringResource(R.string.timer), model::nextTimer, size = small, turn = turn, lit = timer != TimerSetting.Off,
        icon = R.drawable.ic_timer.takeIf { timer == TimerSetting.Off },
        text = "${timer.seconds}s".takeIf { timer != TimerSetting.Off },
        state = if (timer == TimerSetting.Off) stringResource(R.string.timer_off) else stringResource(R.string.timer_seconds, timer.seconds),
    )
    val setup = model.setup
    if (setup.mode == CameraMode.Video) {
        val sizes = model.camera.videoSizes
        if (sizes.size > 1) {
            ToolButton(
                stringResource(R.string.video_size), { model.change(setup.copy(videoSize = sizes.after(setup.videoSize))) },
                size = small, turn = turn, text = setup.videoSize.label, state = setup.videoSize.label,
            )
        }
    } else {
        ToolButton(
            stringResource(R.string.photo_shape), { model.change(setup.copy(shape = PhotoShape.entries.after(setup.shape))) },
            size = small, turn = turn, text = setup.shape.label, state = setup.shape.label,
        )
    }
    ToolButton(
        stringResource(R.string.lines), model::toggleLines, size = small, icon = R.drawable.ic_lines, lit = model.library.lines,
        state = stringResource(if (model.library.lines) R.string.on else R.string.off),
    )
}

@Composable
private fun PoseStrip(model: PoseMatchModel, onAddPoses: () -> Unit) = Row(
    Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp),
    Arrangement.spacedBy(6.dp),
    Alignment.CenterVertically,
) {
    val library = model.library
    val list = rememberLazyListState()
    val chosen = library.poses.indexOfFirst { it.id == library.selectedId }
    LaunchedEffect(chosen) {
        // Keep the pose before it in view too, so both neighbors can be tapped.
        if (chosen >= 0) list.animateScrollToItem((chosen - 1).coerceAtLeast(0))
    }
    ToolButton(stringResource(R.string.add_poses), onAddPoses, icon = R.drawable.ic_add, lit = true, color = PoseYellow)
    if (model.importing) {
        // Copying a long video takes a moment.
        val label = stringResource(R.string.adding_poses)
        CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(28.dp).semantics { contentDescription = label }, PoseYellow)
    }
    LazyRow(Modifier.weight(1f), list, PaddingValues(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(library.poses, key = { _, pose -> pose.id }) { index, pose ->
            PoseSticker(
                model.store, pose, poseLabel(pose, index, library.poses.size),
                selected = index == chosen, done = pose.id in library.finished, doneLabel = stringResource(R.string.pose_done),
                onClick = { model.select(pose.id) },
                modifier = Modifier.size(52.dp, 64.dp), lean = if (index % 2 == 0) -4f else 4f,
            )
        }
    }
}

@Composable
private fun PoseTools(model: PoseMatchModel, turn: Float) = Row(
    Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val pose = model.library.selected
    if (pose == null) return@Row
    val hideLabel = stringResource(R.string.hide_pose)
    val toggleLabel = stringResource(R.string.hide_toggle)
    Box(
        Modifier.size(48.dp, 44.dp).clip(RoundedCornerShape(16.dp)).background(if (model.hidden) PoseYellow else Slab)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    model.hidden = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        model.hidden = false
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = hideLabel
                onClick(toggleLabel) { model.hidden = !model.hidden; true }
            },
        Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_eye), null, Modifier.size(24.dp).graphicsLayer { rotationZ = turn }, if (model.hidden) Ink else Cream)
    }
    Bar(stringResource(R.string.opacity), model.library.opacity, 0.05f..1f, PoseYellow, Modifier.weight(1f), model::placed, model::setOpacity)
    ToolButton(
        stringResource(R.string.mirror_pose), model::mirrorPose, icon = R.drawable.ic_mirror, turn = turn,
        lit = pose.placement.flipped, color = PoseYellow, state = stringResource(if (pose.placement.flipped) R.string.on else R.string.off),
    )
    ToolButton(stringResource(R.string.remove_this_pose), { model.remove(pose.id) }, icon = R.drawable.ic_remove, turn = turn)
}

@Composable
fun Bar(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
    onChange: (Float) -> Unit,
) = Slider(
    value, onChange, modifier.semantics { contentDescription = label },
    onValueChangeFinished = onDone, valueRange = range,
    colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Slab),
)

@Composable
private fun ShutterRow(model: PoseMatchModel, turn: Float) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    val recording = model.recording
    LastShot(model, turn)
    if (recording) {
        val paused = model.camera.clip?.paused == true
        ToolButton(
            stringResource(if (paused) R.string.resume_video else R.string.pause_video), model.camera::pauseOrResumeVideo,
            icon = if (paused) R.drawable.ic_play else R.drawable.ic_pause, turn = turn, size = 52.dp,
        )
    } else if (model.camera.hasBothSides) {
        ToolButton(
            stringResource(R.string.switch_camera), { model.change(model.setup.copy(front = !model.setup.front)) },
            icon = R.drawable.ic_turn_camera, turn = turn, size = 52.dp,
        )
    } else {
        Spacer(Modifier.size(52.dp))
    }
    ShutterButton(model)
    if (model.library.selected != null) {
        ToolButton(
            stringResource(R.string.lock), model::toggleLock, size = 52.dp, turn = turn, lit = true,
            color = if (model.locked) CameraPink else PoseYellow,
            icon = if (model.locked) R.drawable.ic_locked else R.drawable.ic_unlocked,
            state = stringResource(if (model.locked) R.string.lock_on else R.string.lock_off),
        )
    } else {
        Spacer(Modifier.size(52.dp))
    }
    if (model.library.poses.isNotEmpty() && !recording) {
        ToolButton(stringResource(R.string.all_poses), { model.open(Screen.Poses) }, icon = R.drawable.ic_all, size = 52.dp)
    } else {
        Spacer(Modifier.size(52.dp))
    }
}

@Composable
private fun LastShot(model: PoseMatchModel, turn: Float) {
    val shot = model.library.shots.firstOrNull()
    if (shot == null || model.recording) {
        // Keeps the shutter in the middle.
        Box(Modifier.size(52.dp), Alignment.Center) { if (model.saving) CircularProgressIndicator(Modifier.size(28.dp), CameraPink) }
        return
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(shot.uri) {
        pop.snapTo(0.6f)
        pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy))
    }
    val label = stringResource(R.string.compare_last)
    Box(
        Modifier.size(52.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = turn }
            .clip(RoundedCornerShape(16.dp)).background(Slab).border(2.dp, Cream, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { model.open(Screen.Compare) }
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        PhotoView(model.store, shot.uri, 256, Modifier.fillMaxSize(), crop = true)
        if (model.saving) CircularProgressIndicator(Modifier.size(28.dp), CameraPink)
    }
}

@Composable
private fun ShutterButton(model: PoseMatchModel) {
    val haptics = LocalHapticFeedback.current
    val video = model.setup.mode == CameraMode.Video
    val spin by animateFloatAsState(
        model.shutterCount * 360f / 14, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "spin",
    )
    val label = stringResource(
        when {
            model.recording -> R.string.stop_video
            model.countdown != null -> R.string.cancel_timer
            video -> R.string.start_video
            else -> R.string.take_photo
        },
    )
    Box(
        Modifier.size(82.dp).clip(CircleShape)
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                model.shutter()
            }
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }.clip(Burst()).background(if (video) Alarm else CameraPink))
        when {
            model.recording -> Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Cream))
            model.countdown != null -> Icon(painterResource(R.drawable.ic_close), null, Modifier.size(36.dp), Ink)
            else -> Box(Modifier.size(50.dp).clip(CircleShape).background(if (model.saving) Muted else Cream))
        }
    }
}

@Composable
private fun ModeRow(model: PoseMatchModel) = Row(
    Modifier.height(40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (model.recording) return@Row
    for (mode in model.camera.modes) {
        val on = mode == model.setup.mode
        Box(
            Modifier.fillMaxHeight().clip(CircleShape)
                .selectable(on, role = Role.Tab) { model.change(model.setup.copy(mode = mode)) },
            Alignment.Center,
        ) {
            Text(
                stringResource(mode.title),
                Modifier.clip(CircleShape).background(if (on) CameraPink else Color.Transparent).padding(horizontal = 9.dp, vertical = 6.dp),
                color = if (on) Ink else Cream, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            )
        }
    }
}

private val CameraMode.title
    get() = when (this) {
        CameraMode.Video -> R.string.mode_video
        CameraMode.Photo -> R.string.mode_photo
        CameraMode.Pro -> R.string.mode_pro
        CameraMode.Hdr -> R.string.mode_hdr
        CameraMode.Night -> R.string.mode_night
        CameraMode.Portrait -> R.string.mode_portrait
    }
