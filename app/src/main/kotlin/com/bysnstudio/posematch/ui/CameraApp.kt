package com.bysnstudio.posematch.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.OrientationEventListener
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bysnstudio.posematch.R
import com.bysnstudio.posematch.camera.Camera
import com.bysnstudio.posematch.camera.contentDegrees
import com.bysnstudio.posematch.camera.snapOrientation
import com.bysnstudio.posematch.camera.surfaceRotationFor
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.reference.ReferenceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val PoseColors = darkColorScheme(
    primary = Color(0xFFFFC53D),
    onPrimary = Color.Black,
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF2A2A2A),
    secondaryContainer = Color(0xFF3A3A3A),
    onSurface = Color.White,
)

private val TransformSaver = listSaver<OverlayTransform, Float>(
    save = { listOf(it.offsetX, it.offsetY, it.scale, it.rotation) },
    restore = { OverlayTransform(it[0], it[1], it[2], it[3]) },
)

private fun Context.hasCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
fun CameraApp() {
    val context = LocalContext.current
    MaterialTheme(PoseColors) {
        Surface(Modifier) {
            var granted by remember { mutableStateOf(context.hasCamera()) }
            var asked by rememberSaveable { mutableStateOf(false) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
            // The user may have changed the permission in Settings.
            LifecycleResumeEffect(Unit) {
                granted = context.hasCamera()
                onPauseOrDispose {}
            }
            LaunchedEffect(Unit) {
                if (!granted && !asked) {
                    asked = true
                    request.launch(Manifest.permission.CAMERA)
                }
            }
            if (granted) {
                LiveCamera()
            } else {
                PermissionScreen(
                    onAllow = { request.launch(Manifest.permission.CAMERA) },
                    onSettings = {
                        val uri = Uri.fromParts("package", context.packageName, null)
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveCamera() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val camera = remember { Camera() }
    val store = remember { ReferenceStore(context.applicationContext) }

    var reference by remember { mutableStateOf<ImageBitmap?>(null) }
    var transform by rememberSaveable(stateSaver = TransformSaver) { mutableStateOf(OverlayTransform()) }
    var opacity by rememberSaveable { mutableFloatStateOf(0.4f) }
    var saving by remember { mutableStateOf(false) }

    fun say(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { store.load() }?.asImageBitmap()
        if (reference == null) reference = saved
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            try {
                reference = withContext(Dispatchers.IO) { store.import(uri) }.asImageBitmap()
                transform = OverlayTransform()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(R.string.import_failed)
            }
        }
    }

    var deviceDegrees by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                deviceDegrees = snapOrientation(orientation, deviceDegrees)
                camera.setDeviceRotation(surfaceRotationFor(deviceDegrees))
            }
        }
        listener.enable()
        onPauseOrDispose { listener.disable() }
    }

    val displayRotation = LocalView.current.display?.rotation ?: 0
    val surfaceRequest by camera.surfaceRequests.collectAsState()

    CameraScreen(
        reference = reference,
        transform = transform,
        opacity = opacity,
        contentDegrees = contentDegrees(deviceDegrees, displayRotation),
        canShoot = surfaceRequest != null && !saving,
        onTransform = { change -> transform = change(transform) },
        onOpacity = { opacity = it },
        onReset = { transform = OverlayTransform() },
        onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onShoot = {
            saving = true
            camera.takePhoto(context) { saved ->
                saving = false
                say(if (saved) R.string.saved else R.string.save_failed)
            }
        },
        viewfinder = { portrait ->
            LaunchedEffect(owner, portrait, displayRotation) {
                try {
                    camera.run(context, owner, portrait, displayRotation)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    say(R.string.camera_failed)
                }
            }
            surfaceRequest?.let { CameraXViewfinder(it, Modifier.fillMaxSize()) }
        },
    )
}
