package com.bysnstudio.posematch.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bysnstudio.posematch.PoseViewModel
import com.bysnstudio.posematch.R

@Composable
fun PoseMatchApp(model: PoseViewModel) = PoseMatchTheme {
    Surface(Modifier.fillMaxSize()) {
        val context = LocalContext.current
        fun isAllowed() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        var allowed by remember { mutableStateOf(isAllowed()) }
        var refused by rememberSaveable { mutableStateOf(false) }
        // It may have been changed in Settings meanwhile.
        LifecycleResumeEffect(Unit) {
            allowed = isAllowed()
            onPauseOrDispose {}
        }
        val request = rememberLauncherForActivityResult(RequestPermission()) {
            allowed = it
            refused = !it
        }
        when {
            !allowed -> PermissionScreen(
                refused = refused,
                onAllow = { request.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val address = Uri.fromParts("package", context.packageName, null)
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, address))
                },
            )
            model.comparing -> CompareScreen(model)
            else -> CameraScreen(model) { modifier -> LiveView(model, modifier) }
        }
    }
}

@Composable
fun PermissionScreen(refused: Boolean, onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom),
    ) {
        Text(
            stringResource(R.string.permission_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(stringResource(R.string.permission_reason), style = MaterialTheme.typography.bodyLarge)
        if (refused) {
            // Android stops showing its question after two refusals, so Settings is the way that always works.
            Text(stringResource(R.string.permission_refused), style = MaterialTheme.typography.bodyLarge)
            Button(onOpenSettings) { Text(stringResource(R.string.open_settings)) }
            OutlinedButton(onAllow) { Text(stringResource(R.string.ask_again)) }
        } else {
            Button(onAllow) { Text(stringResource(R.string.allow_camera)) }
        }
    }
}
