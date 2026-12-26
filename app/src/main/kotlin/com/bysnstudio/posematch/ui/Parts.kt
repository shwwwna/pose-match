package com.bysnstudio.posematch.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.overlay.Frame
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.reference.Pose
import com.bysnstudio.posematch.reference.PoseStore

/** A square control. [lit] fills it with [color]; [turn] keeps the icon upright when the phone is held sideways. */
@Composable
fun ToolButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    text: String? = null,
    state: String? = null,
    lit: Boolean = false,
    color: Color = CameraPink,
    size: Dp = 48.dp,
    turn: Float = 0f,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(if (lit) color else Slab)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
            }
            .graphicsLayer { rotationZ = turn },
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        val tint = if (lit) Ink else Cream
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(if (text == null) 24.dp else 20.dp), tint)
        if (text != null) Text(text, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** A small label or choice that sits on the picture or in a row. */
@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier, content: Color = Ink) = Text(
    text,
    modifier.clip(CircleShape).background(color).padding(horizontal = 12.dp, vertical = 6.dp),
    color = content,
    style = MaterialTheme.typography.labelSmall,
    maxLines = 1,
)

@Composable
fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = PoseYellow, enabled: Boolean = true) = Box(
    modifier
        .defaultMinSize(minHeight = 56.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(if (enabled) color else Slab)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 24.dp, vertical = 12.dp),
    Alignment.Center,
) {
    Text(text, color = if (enabled) Ink else Muted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

@Composable
fun TitleBar(title: String, back: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    ToolButton(back, onBack, icon = com.bysnstudio.posematch.R.drawable.ic_back)
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Cream)
    actions()
}

/** A pose in a strip or grid, cropped to fill. The chosen one stands up straight; the rest lean like stickers. */
@Composable
fun PoseSticker(
    store: PoseStore,
    pose: Pose,
    label: String,
    selected: Boolean,
    done: Boolean,
    doneLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    longSide: Int = 256,
    lean: Float = 0f,
) {
    val picture = rememberPose(store, pose, longSide)
    val tilt by animateFloatAsState(if (selected) 0f else lean, spring(Spring.DampingRatioMediumBouncy), label = "tilt")
    val size by animateFloatAsState(if (selected) 1f else 0.88f, spring(Spring.DampingRatioMediumBouncy), label = "size")
    Box(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected(selected)
                if (done) stateDescription = doneLabel
            }
            .graphicsLayer {
                rotationZ = tilt
                scaleX = size
                scaleY = size
            },
    ) {
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxSize().clip(shape).background(Slab)
                .border(if (selected) 4.dp else 2.dp, if (selected) PoseYellow else Cream, shape),
        ) {
            if (picture != null) {
                Image(
                    picture, null,
                    Modifier.fillMaxSize().padding(if (selected) 4.dp else 2.dp).clip(RoundedCornerShape(11.dp))
                        .graphicsLayer { if (pose.placement.flipped) scaleX = -1f },
                    contentScale = ContentScale.Crop,
                )
            }
        }
        if (pose.isVideo) {
            Icon(
                painterResource(com.bysnstudio.posematch.R.drawable.ic_play), null,
                Modifier.align(Alignment.BottomStart).size(20.dp).clip(CircleShape).background(PoseYellow).padding(3.dp),
                Ink,
            )
        }
        if (done) {
            Icon(
                painterResource(com.bysnstudio.posematch.R.drawable.ic_check), null,
                Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(CameraPink).padding(3.dp),
                Ink,
            )
        }
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.selected(value: Boolean) {
    this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = value
}

@Composable
fun poseLabel(pose: Pose, index: Int, count: Int) = stringResource(
    if (pose.isVideo) com.bysnstudio.posematch.R.string.video_pose_number else com.bysnstudio.posematch.R.string.pose_number, index + 1, count,
)

/** Draws the reference exactly where [placement] puts it, cropped to this composable's area. */
@Composable
fun PoseOverlay(picture: ImageBitmap, placement: Placement, modifier: Modifier = Modifier, opacity: Float = 1f, turn: Int = 0) =
    Canvas(modifier.clipToBounds()) {
        val drawn = placement.drawnIn(Frame(size.width, size.height), picture.width.toFloat() / picture.height, turn)
        withTransform({
            translate(size.width / 2 + drawn.center.x, size.height / 2 + drawn.center.y)
            rotate(drawn.rotation, Offset.Zero)
            scale(drawn.scaleX * drawn.width / picture.width, drawn.scaleY * drawn.height / picture.height, Offset.Zero)
        }) {
            drawImage(picture, Offset(-picture.width / 2f, -picture.height / 2f), opacity)
        }
    }

@Composable
fun rememberPose(store: PoseStore, pose: Pose, longSide: Int, time: Int? = null): ImageBitmap? {
    var picture by remember(pose.file, longSide, time) { mutableStateOf(store.pictureNow(pose, longSide, time)?.asImageBitmap()) }
    LaunchedEffect(pose.file, longSide, time) {
        if (picture == null) picture = store.picture(pose, longSide, time)?.asImageBitmap()
    }
    return picture
}

/** The angle to draw icons at, animated the short way round. */
@Composable
fun animatedTurn(turn: Int): Float {
    var target by remember { mutableFloatStateOf(turn.toFloat()) }
    LaunchedEffect(turn) {
        val step = ((turn - target) % 360 + 540) % 360 - 180
        target += step
    }
    val angle by animateFloatAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "turn")
    return angle
}
