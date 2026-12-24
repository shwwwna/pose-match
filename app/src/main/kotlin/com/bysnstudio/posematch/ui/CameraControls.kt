package com.bysnstudio.posematch.ui

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseViewModel
import com.bysnstudio.posematch.R

/** Everything a thumb needs, at the bottom of the screen. [iconAngle] keeps icons upright when the phone is turned. */
@Composable
fun CameraControls(
    model: PoseViewModel,
    iconAngle: Float,
    peeking: Boolean,
    onPeek: (Boolean) -> Unit,
    onChooseReference: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasReference = model.reference != null
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasReference) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HideButton(peeking, onPeek)
                val label = stringResource(R.string.opacity)
                Slider(
                    model.opacity,
                    { model.opacity = it },
                    Modifier.weight(1f).semantics { contentDescription = label },
                    valueRange = 0.05f..1f,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            if (hasReference) {
                if (model.locked) Tool(R.drawable.ic_lock, stringResource(R.string.unlock), iconAngle, true, model::toggleLock)
                else Tool(R.drawable.ic_lock_open, stringResource(R.string.lock), iconAngle, onClick = model::toggleLock)
                // A locked reference stays exactly where it is.
                Tool(R.drawable.ic_flip, stringResource(R.string.flip), iconAngle, enabled = !model.locked, onClick = model::flip)
                Tool(R.drawable.ic_reset, stringResource(R.string.reset), iconAngle, enabled = !model.locked, onClick = model::resetPlace)
            }
            val seconds = model.timerSeconds
            val timer = if (seconds == 0) stringResource(R.string.timer_off) else stringResource(R.string.timer_seconds, seconds)
            Tool(R.drawable.ic_timer, timer, iconAngle, highlighted = seconds > 0, onClick = model::nextTimer)
            if (model.camera.hasBothSides) {
                Tool(
                    R.drawable.ic_switch_camera, stringResource(R.string.switch_camera), iconAngle,
                    enabled = !model.capturing, onClick = model::switchCamera,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            val shot = model.shot
            if (shot == null) Box(Modifier.size(64.dp))
            else PictureButton(shot.photo, R.drawable.ic_compare, stringResource(R.string.compare), iconAngle, !model.capturing, model::compare)
            ShutterButton(model)
            PictureButton(
                model.reference?.bitmap, R.drawable.ic_add_photo, stringResource(R.string.reference), iconAngle,
                true, onChooseReference,
            )
        }
    }
}

/** Hides the reference while held down. With TalkBack, where holding is awkward, it switches instead. */
@Composable
private fun HideButton(peeking: Boolean, onPeek: (Boolean) -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (peeking) Color.White else MaterialTheme.colorScheme.secondaryContainer)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    onPeek(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPeek(false)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { onPeek(!peeking); true }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        val color = if (peeking) Color.Black else Color.White
        Icon(painterResource(R.drawable.ic_hide), null, tint = color)
        Text(stringResource(R.string.hide), color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Tool(
    @DrawableRes icon: Int,
    label: String,
    angle: Float,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) = Tool(icon, label, angle, highlighted, true, onClick)

@Composable
private fun Tool(
    @DrawableRes icon: Int,
    label: String,
    angle: Float,
    highlighted: Boolean = false,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color = if (highlighted) ReferenceColor else Color.White
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .size(64.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .rotate(angle),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), null, tint = color)
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PictureButton(
    picture: Bitmap?,
    @DrawableRes icon: Int,
    label: String,
    angle: Float,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(64.dp)
            .rotate(angle)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape)
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        Alignment.Center,
    ) {
        if (picture != null) {
            Image(remember(picture) { picture.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.background(Scrim, CircleShape).padding(6.dp)) { Icon(painterResource(icon), null, tint = Color.White) }
        } else {
            Icon(painterResource(icon), null, tint = Color.White)
        }
    }
}

@Composable
private fun ShutterButton(model: PoseViewModel) {
    val haptics = LocalHapticFeedback.current
    val waiting = model.countdown > 0
    val label = stringResource(if (waiting) R.string.stop_timer else R.string.take_photo)
    Box(
        Modifier
            .size(80.dp)
            .clip(CircleShape)
            .clickable(!model.capturing, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                model.shutter()
            }
            .semantics { contentDescription = label }
            .border(4.dp, Color.White, CircleShape)
            .padding(9.dp)
            .alpha(if (model.capturing) 0.4f else 1f),
        Alignment.Center,
    ) {
        if (waiting) Box(Modifier.size(28.dp).background(Color.White, RoundedCornerShape(4.dp)))
        else Box(Modifier.fillMaxSize().background(Color.White, CircleShape))
    }
}
