package com.bysnstudio.posematch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseViewModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.Reference
import com.bysnstudio.posematch.Shot
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.overlay.drawReference

@Composable
fun CompareScreen(model: PoseViewModel) {
    val shot = model.shot ?: return
    BackHandler(onBack = model::stopComparing)
    var switching by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            when {
                shot.reference == null -> BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                    val size = fitPhoto(shot, maxWidth.value, maxHeight.value)
                    PhotoPicture(shot, Modifier.size(size.first.dp, size.second.dp))
                }
                switching -> SwitchBetween(shot, shot.reference)
                else -> SideBySide(shot, shot.reference)
            }
            NoticeLabel(model.notice, model::clearNotice, Modifier.align(Alignment.BottomCenter))
        }
        if (shot.reference == null) {
            Text(stringResource(R.string.compare_without_reference), textAlign = TextAlign.Center)
        } else {
            if (switching) {
                Text(stringResource(R.string.hold_for_reference), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!switching, { switching = false }, { Text(stringResource(R.string.side_by_side)) })
                FilterChip(switching, { switching = true }, { Text(stringResource(R.string.switch_between)) })
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconButton(model::stopComparing) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back_to_camera))
            }
            if (shot.reference != null) {
                Button(model::saveComparison, Modifier.weight(1f), enabled = !model.savingPair && !model.pairSaved) {
                    Text(stringResource(if (model.pairSaved) R.string.pair_is_saved else R.string.save_pair))
                }
            }
        }
    }
}

/** Width and height of the largest frame of the photo's shape that fits. */
private fun fitPhoto(shot: Shot, maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
    val aspect = shot.photo.width.toFloat() / shot.photo.height
    val width = minOf(maxWidth, maxHeight * aspect).coerceAtLeast(0f)
    return width to width / aspect
}

/** Next to each other or one above the other, whichever shows them larger. */
@Composable
private fun SideBySide(shot: Shot, reference: Reference) {
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val gap = 6f
        val beside = fitPhoto(shot, (maxWidth.value - gap) / 2, maxHeight.value)
        val above = fitPhoto(shot, maxWidth.value, (maxHeight.value - gap) / 2)
        val useRow = beside.first >= above.first
        val size = if (useRow) beside else above
        val each = Modifier.size(size.first.dp, size.second.dp)
        if (useRow) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                ReferencePicture(reference, shot.transform, each)
                PhotoPicture(shot, each)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap.dp)) {
                ReferencePicture(reference, shot.transform, each)
                PhotoPicture(shot, each)
            }
        }
    }
}

/** Both in the same place, so any difference in pose jumps out. */
@Composable
private fun SwitchBetween(shot: Shot, reference: Reference) {
    var showReference by remember { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    showReference = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        showReference = false
                    }
                }
            }
            // With TalkBack, a double tap switches and stays.
            .semantics { onClick { showReference = !showReference; true } },
        Alignment.Center,
    ) {
        val size = fitPhoto(shot, maxWidth.value, maxHeight.value)
        val frame = Modifier.size(size.first.dp, size.second.dp)
        if (showReference) ReferencePicture(reference, shot.transform, frame) else PhotoPicture(shot, frame)
    }
}

@Composable
private fun PhotoPicture(shot: Shot, modifier: Modifier) {
    Image(
        remember(shot) { shot.photo.asImageBitmap() },
        stringResource(R.string.your_photo),
        modifier,
    )
}

@Composable
private fun ReferencePicture(reference: Reference, transform: OverlayTransform, modifier: Modifier) {
    val description = stringResource(R.string.reference)
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow).semantics { contentDescription = description }) {
        drawIntoCanvas { it.nativeCanvas.drawReference(reference.bitmap, transform, size.width, size.height) }
    }
}
