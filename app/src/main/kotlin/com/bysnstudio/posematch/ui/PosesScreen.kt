package com.bysnstudio.posematch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseMatchModel
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.Screen

/** Every pose at a size you can tell apart. Tap one to use it. */
@Composable
fun PosesScreen(model: PoseMatchModel, onAddPoses: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val library = model.library
    Column(Modifier.fillMaxSize().background(Ink).safeDrawingPadding()) {
        TitleBar(stringResource(R.string.all_poses), stringResource(R.string.back), { model.open(Screen.Camera) }) {
            if (library.poses.isNotEmpty()) {
                WideButton(
                    stringResource(if (editing) R.string.done else R.string.edit), { editing = !editing },
                    color = if (editing) PoseYellow else Cream,
                )
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(library.poses, key = { _, pose -> pose.id }) { index, pose ->
                Box(Modifier.animateItem()) {
                    PoseSticker(
                        model.store, pose, stringResource(R.string.pose_number, index + 1, library.poses.size),
                        selected = pose.id == library.selectedId, done = pose.id in library.finished, doneLabel = stringResource(R.string.pose_done),
                        onClick = {
                            if (!editing) {
                                model.select(pose.id)
                                model.open(Screen.Camera)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f), longSide = 512, lean = if (index % 2 == 0) -2f else 2f,
                    )
                    if (editing) {
                        ToolButton(
                            stringResource(R.string.remove_pose, index + 1), { model.remove(pose.id) }, Modifier.align(Alignment.TopEnd),
                            icon = R.drawable.ic_close, lit = true, color = Alarm,
                        )
                    }
                }
            }
        }
        WideButton(stringResource(R.string.add_poses), onAddPoses, Modifier.fillMaxWidth().padding(12.dp))
    }
}
