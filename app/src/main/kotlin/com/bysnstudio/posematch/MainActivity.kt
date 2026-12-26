package com.bysnstudio.posematch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.OrientationEventListener
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.CameraProblem
import com.bysnstudio.posematch.overlay.heldRotation
import com.bysnstudio.posematch.overlay.turnOnDisplay
import com.bysnstudio.posematch.ui.CameraScreen
import com.bysnstudio.posematch.ui.CompareScreen
import com.bysnstudio.posematch.ui.Cream
import com.bysnstudio.posematch.ui.Ink
import com.bysnstudio.posematch.ui.PermissionScreen
import com.bysnstudio.posematch.ui.PoseMatchTheme
import com.bysnstudio.posematch.ui.PosesScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: PoseMatchModel by viewModels { viewModelFactory { initializer { PoseMatchModel(application) } } }
    private var cameraAllowed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        val reopened = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !reopened) receive(intent)
        setContent { PoseMatchTheme { App() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onStop() {
        super.onStop()
        model.cancelTimer()
    }

    /** Photos and videos shared from another app become poses. */
    private fun receive(intent: Intent) {
        val shared = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        model.open(Screen.Camera)
        model.addPoses(shared)
    }

    /** Volume buttons take the photo, and so do Bluetooth remotes, which pretend to be one. */
    private fun isShutter(key: Int) = cameraAllowed && model.screen == Screen.Camera &&
        (key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN || key == KeyEvent.KEYCODE_CAMERA)

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isShutter(keyCode)) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) model.shutter()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent) = isShutter(keyCode) || super.onKeyUp(keyCode, event)

    private fun allowed(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun App() {
        var refused by rememberSaveable { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) {
            cameraAllowed = allowed(Manifest.permission.CAMERA)
            onPauseOrDispose {}
        }
        val askForCamera = rememberLauncherForActivityResult(RequestPermission()) { granted ->
            cameraAllowed = granted
            refused = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        }
        val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { model.addPoses(it) }
        val addPoses = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) }

        Box(Modifier.fillMaxSize().background(Ink)) {
            when {
                !cameraAllowed -> PermissionScreen(
                    refused,
                    onAllow = { askForCamera.launch(Manifest.permission.CAMERA) },
                    onSettings = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) },
                )
                model.screen == Screen.Poses -> PosesScreen(model, addPoses)
                model.screen == Screen.Compare -> CompareScreen(model)
                else -> LiveCamera(addPoses)
            }
            NoticeBar(model)
        }
        BackHandler(model.screen != Screen.Camera) { model.open(Screen.Camera) }
        BackHandler(model.recording) { model.camera.stopVideo() }
    }

    @Composable
    private fun LiveCamera(addPoses: () -> Unit) {
        val camera = model.camera
        val owner = LocalLifecycleOwner.current
        val display = rememberDisplayRotation()
        var attempt by remember { mutableIntStateOf(0) }
        LifecycleStartEffect(Unit) {
            if (camera.problem == CameraProblem.Failed) attempt++
            onStopOrDispose {}
        }
        LaunchedEffect(model.setup, attempt) { model.runCamera(owner, display) }
        LaunchedEffect(display) { camera.displayRotated(display) }
        TrackHeld()
        KeepScreenOn()

        val askForSound = rememberLauncherForActivityResult(RequestPermission()) {}
        var asked by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(model.setup.mode) {
            if (model.setup.mode == CameraMode.Video && !asked && !allowed(Manifest.permission.RECORD_AUDIO)) {
                asked = true
                askForSound.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        CameraScreen(model, turnOnDisplay(model.held, display), addPoses) { modifier ->
            camera.request?.let { CameraXViewfinder(it, modifier, coordinateTransformer = camera.transformer) }
        }
    }

    @Composable
    private fun TrackHeld() {
        val context = LocalContext.current
        LifecycleResumeEffect(context) {
            val sensor = object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) = model.hold(heldRotation(orientation, model.held))
            }
            sensor.enable()
            onPauseOrDispose { sensor.disable() }
        }
    }
}

@Composable
private fun rememberDisplayRotation(): Int {
    val view = LocalView.current
    val read = { (view.display?.rotation ?: 0) * 90 }
    var rotation by remember { mutableIntStateOf(read()) }
    DisposableEffect(view) {
        val displays = view.context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = Unit
            override fun onDisplayChanged(id: Int) {
                rotation = read()
            }
        }
        displays.registerDisplayListener(listener, view.handler)
        rotation = read()
        onDispose { displays.unregisterDisplayListener(listener) }
    }
    return rotation
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** At the top, away from the shutter and the pose strip. */
@Composable
fun BoxScope.NoticeBar(model: PoseMatchModel) {
    val notice = model.notice ?: return
    LaunchedEffect(notice) {
        delay(if (notice.undo == null) 3500 else 6000)
        if (model.notice === notice) model.notice = null
    }
    Row(
        Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(12.dp)
            .clip(RoundedCornerShape(20.dp)).background(Cream)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Text(stringResource(notice.text), Modifier.weight(1f, fill = false), Ink, style = MaterialTheme.typography.bodyLarge)
        if (notice.undo != null) {
            Text(
                stringResource(R.string.undo),
                Modifier.clickable(role = Role.Button) {
                    notice.undo()
                    model.notice = null
                },
                Ink, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
