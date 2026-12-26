package com.bysnstudio.posematch.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.Screen
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.reference.PoseStore

/** A gallery photo, which may have been deleted since. */
sealed interface Photo {
    data object Loading : Photo
    data object Gone : Photo
    data class Ready(val picture: ImageBitmap) : Photo
}

@Composable
fun rememberPhoto(store: PoseStore, uri: String, longSide: Int): Photo {
    var photo by remember(uri, longSide) { mutableStateOf<Photo>(Photo.Loading) }
    LaunchedEffect(uri, longSide) {
        photo = store.photo(uri, longSide)?.let { Photo.Ready(it.asImageBitmap()) } ?: Photo.Gone
    }
    return photo
}

@Composable
fun PhotoView(store: PoseStore, uri: String, longSide: Int, modifier: Modifier, crop: Boolean = false) {
    val photo = rememberPhoto(store, uri, longSide)
    if (photo is Photo.Ready) Image(photo.picture, null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
}

/** The photo next to the pose it was copied from, framed the way the overlay had it. */
@Composable
fun CompareScreen(model: PoseMatchModel) {
    val shots = model.library.shots
    var chosen by rememberSaveable { mutableStateOf(shots.firstOrNull()?.uri) }
    var swapping by rememberSaveable { mutableStateOf(false) }
    val shot = shots.find { it.uri == chosen } ?: shots.firstOrNull()
    val pose = shot?.let { model.library.pose(it.poseId) }

    Column(Modifier.fillMaxSize().background(Ink).safeDrawingPadding()) {
        TitleBar(stringResource(R.string.compare), stringResource(R.string.back), { model.open(Screen.Camera) })
        if (shot == null || pose == null) {
            LaunchedEffect(Unit) { model.open(Screen.Camera) }
            return@Column
        }

        Row(Modifier.padding(horizontal = 12.dp).clip(CircleShape).background(Slab)) {
            for ((title, value) in listOf(R.string.side_by_side to false, R.string.swap to true)) {
                val on = swapping == value
                Box(
                    Modifier.weight(1f).height(48.dp).padding(4.dp).clip(CircleShape).background(if (on) PoseYellow else Slab)
                        .selectable(on, role = Role.Tab) { swapping = value },
                    Alignment.Center,
                ) { Text(stringResource(title), color = if (on) Ink else Cream, style = MaterialTheme.typography.labelMedium) }
            }
        }

        val photo = rememberPhoto(model.store, shot.uri, 2048)
        val reference = rememberPose(model.store, pose, 1600, shot.time)
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), Alignment.Center) {
            when {
                photo is Photo.Gone -> {
                    Text(
                        stringResource(R.string.photo_gone), color = Cream, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    )
                }
                photo !is Photo.Ready || reference == null -> CircularProgressIndicator(color = CameraPink)
                swapping -> Swap(reference, shot.placement, photo.picture)
                else -> SideBySide(reference, shot.placement, photo.picture)
            }
        }

        if (shots.size > 1) {
            LazyRow(
                Modifier.fillMaxWidth().height(68.dp), contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(shots, key = { _, item -> item.uri }) { index, item ->
                    val on = item == shot
                    val label = stringResource(R.string.photo_number, index + 1, shots.size)
                    Box(
                        Modifier.size(52.dp, 68.dp).clip(RoundedCornerShape(14.dp)).background(Slab)
                            .border(if (on) 4.dp else 2.dp, if (on) CameraPink else Slab, RoundedCornerShape(14.dp))
                            .selectable(on, role = Role.Tab) { chosen = item.uri }
                            .semantics { contentDescription = label },
                    ) { PhotoView(model.store, item.uri, 256, Modifier.fillMaxSize(), crop = true) }
                }
            }
        }
        if (photo is Photo.Gone) {
            WideButton(stringResource(R.string.done), { model.forget(shot) }, Modifier.fillMaxWidth().padding(12.dp))
        } else {
            WideButton(
                stringResource(R.string.save_pair), { model.savePair(shot) }, Modifier.fillMaxWidth().padding(12.dp),
                color = CameraPink, enabled = photo is Photo.Ready && reference != null && !model.savingPair,
            )
        }
    }
}

/** Next to each other, or one above the other when the photo is wider than tall. */
@Composable
private fun SideBySide(reference: ImageBitmap, placement: Placement, photo: ImageBitmap) {
    val aspect = photo.width.toFloat() / photo.height
    val pose = @Composable { modifier: Modifier ->
        Labeled(stringResource(R.string.the_pose), modifier) { PoseOverlay(reference, placement, Modifier.aspectRatio(aspect).background(Slab)) }
    }
    val taken = @Composable { modifier: Modifier ->
        Labeled(stringResource(R.string.your_photo), modifier) { Image(photo, null, Modifier.aspectRatio(aspect)) }
    }
    if (aspect > 1) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            pose(Modifier.weight(1f, fill = false))
            taken(Modifier.weight(1f, fill = false))
        }
    } else {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            pose(Modifier.weight(1f, fill = false))
            taken(Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun Labeled(label: String, modifier: Modifier, picture: @Composable () -> Unit) = Column(
    modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.weight(1f, fill = false)) { picture() }
    Text(label, color = Cream, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun Swap(reference: ImageBitmap, placement: Placement, photo: ImageBitmap) {
    var showPose by remember { mutableStateOf(false) }
    val aspect = photo.width.toFloat() / photo.height
    val hint = stringResource(R.string.swap_hint)
    Labeled(if (showPose) stringResource(R.string.the_pose) else hint, Modifier.fillMaxHeight()) {
        Box(
            Modifier.aspectRatio(aspect)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        showPose = true
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            showPose = false
                        }
                    }
                }
                .semantics {
                    contentDescription = hint
                    onClick { showPose = !showPose; true }
                },
        ) {
            Image(photo, null, Modifier.fillMaxSize())
            if (showPose) PoseOverlay(reference, placement, Modifier.fillMaxSize().background(Slab))
        }
    }
}
