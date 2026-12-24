package com.bysnstudio.posematch.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bysnstudio.posematch.PoseViewModel
import com.bysnstudio.posematch.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceSheet(model: PoseViewModel, onPickPhoto: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        ReferenceList(model, onPickPhoto, onDismiss)
    }
}

@Composable
fun ReferenceList(model: PoseViewModel, onPickPhoto: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.references),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ onDone(); onPickPhoto() }) { Text(stringResource(R.string.choose_photo)) }
            if (model.reference != null) {
                OutlinedButton({ onDone(); model.closeReference() }) { Text(stringResource(R.string.no_reference)) }
            }
        }
        Text(
            stringResource(R.string.references_private),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        LazyVerticalGrid(
            GridCells.Adaptive(96.dp),
            Modifier.padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(model.recent, key = { _, id -> id }) { index, id ->
                RecentReference(model, id, index + 1) { onDone(); model.openReference(id) }
            }
        }
    }
}

@Composable
private fun RecentReference(model: PoseViewModel, id: String, number: Int, onOpen: () -> Unit) {
    val picture by produceState<Bitmap?>(null, id) { value = model.thumbnail(id) }
    val shape = RoundedCornerShape(12.dp)
    val current = model.reference?.id == id
    val name = stringResource(R.string.recent_reference, number)
    Box(Modifier.aspectRatio(1f)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = name; selected = current },
        ) {
            picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (current) Box(Modifier.fillMaxSize().border(3.dp, ReferenceColor, shape))
        }
        IconButton({ model.deleteReference(id) }, Modifier.align(Alignment.TopEnd)) {
            Box(Modifier.background(Scrim, CircleShape).padding(4.dp)) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_reference, number), tint = Color.White)
            }
        }
    }
}
