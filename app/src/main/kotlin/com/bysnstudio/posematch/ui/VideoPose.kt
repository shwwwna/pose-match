package com.bysnstudio.posematch.ui

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.camera.clock
import com.bysnstudio.posematch.overlay.Frame
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.reference.Pose
import com.bysnstudio.posematch.reference.PosePlayer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** A video pose over the camera, in the same place a photo would be. */
@Composable
fun VideoPose(model: PoseMatchModel, pose: Pose, opacity: Float, turn: Int) {
    val player = remember { PosePlayer(model.store.file(pose)) }
    DisposableEffect(player) {
        model.player = player
        onDispose {
            player.close()
            if (model.player === player) model.player = null
        }
    }
    // Told directly, because the screen no longer updates once the app is in the background.
    LifecycleStartEffect(player) {
        player.away = false
        onStopOrDispose { player.away = true }
    }
    // Pausing a recording pauses the pose too, so the two stay together.
    val waiting = model.camera.clip?.paused == true
    LaunchedEffect(pose.pausedAt, waiting) { player.follow(pose.pausedAt, waiting) }
    LaunchedEffect(pose.pausedAt == null) {
        while (pose.pausedAt == null) {
            player.tick()
            delay(50)
        }
    }

    if (!player.showing) {
        rememberPose(model.store, pose, 1600, pose.pausedAt ?: 0)?.let { PoseOverlay(it, pose.placement, Modifier.fillMaxSize(), opacity, turn) }
    }
    VideoSurface(player, Modifier.fillMaxSize().clipToBounds().placedAt(pose.placement, pose.aspect, opacity, turn))
}

/** A view that can be see-through, turned and resized like a picture, which the usual kind for video can't. */
@Composable
private fun VideoSurface(player: PosePlayer, modifier: Modifier) = AndroidView(
    { context ->
        TextureView(context).apply {
            isOpaque = false
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = player.open(Surface(texture))
                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = player.drawn()
                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                    player.close()
                    return true
                }
            }
        }
    },
    modifier,
)

/** Puts something of this [aspect] exactly where [PoseOverlay] would draw it. */
fun Modifier.placedAt(placement: Placement, aspect: Float, opacity: Float, turn: Int) = layout { content, area ->
    val drawn = placement.drawnIn(Frame(area.maxWidth.toFloat(), area.maxHeight.toFloat()), aspect, turn)
    val placed = content.measure(Constraints.fixed(drawn.width.roundToInt(), drawn.height.roundToInt()))
    layout(area.maxWidth, area.maxHeight) {
        placed.placeWithLayer((area.maxWidth - placed.width) / 2, (area.maxHeight - placed.height) / 2) {
            translationX = drawn.center.x
            translationY = drawn.center.y
            rotationZ = drawn.rotation
            scaleX = drawn.scaleX
            scaleY = drawn.scaleY
            alpha = opacity
        }
    }
}

/** Play or freeze the pose, and slide to the moment to copy. */
@Composable
fun VideoPoseTools(model: PoseMatchModel, pose: Pose, turn: Float) = Row(
    Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val frozen = pose.pausedAt != null
    val time = pose.pausedAt ?: model.player?.time ?: 0
    ToolButton(
        stringResource(if (frozen) R.string.play_pose else R.string.freeze_pose), model::playOrPause,
        icon = if (frozen) R.drawable.ic_play else R.drawable.ic_pause, turn = turn, size = 44.dp,
    )
    Bar(
        stringResource(R.string.pose_time), time.coerceAtMost(pose.lastTime).toFloat(), 0f..pose.lastTime.toFloat(), PoseYellow,
        Modifier.weight(1f), model::placed,
    ) { model.scrub(it.roundToInt()) }
    Text(
        clock(time / 1000L), Modifier.width(48.dp), Cream,
        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, maxLines = 1,
    )
}
