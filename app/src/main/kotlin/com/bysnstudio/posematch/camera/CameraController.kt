package com.bysnstudio.posematch.camera

import android.content.Context
import android.net.Uri
import android.util.Rational
import android.view.Surface
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.LifecycleOwner
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** The camera itself. Preview and photo share one 4:3 frame, so what you see is what you save. */
class CameraController(private val context: Context) {
    var surfaceRequest by mutableStateOf<SurfaceRequest?>(null)
        private set

    /** The camera can't be used right now: none on this device, taken by another app, or turned off. */
    var unavailable by mutableStateOf(false)
        private set
    var hasBothSides by mutableStateOf(false)
        private set
    var zoomRatio by mutableFloatStateOf(1f)
        private set

    /** Whether the picture is taller than wide while the device is in its natural position. */
    var naturalIsPortrait by mutableStateOf(true)
        private set

    /** Turns a place in the live view into a place in the camera's own picture. Kept up to date by the live view. */
    val screenToSurface = MutableCoordinateTransformer()

    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var capture: ImageCapture? = null
    private var isFront = false

    val isReady get() = capture != null && !unavailable

    /**
     * Starts the front or back camera, or the only one there is. [displayRotation] is the screen's rotation;
     * the device's own goes to [setDeviceRotation].
     */
    suspend fun start(owner: LifecycleOwner, front: Boolean, displayRotation: Int) {
        try {
            val provider = ProcessCameraProvider.awaitInstance(context).also { this.provider = it }
            val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            hasBothSides = hasFront && hasBack
            isFront = if (hasBothSides) front else hasFront
            val selector = when {
                isFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                // USB and other cameras that say neither.
                else -> CameraSelector.Builder().build()
            }
            bind(provider, owner, selector, displayRotation)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            stop()
            unavailable = true
        }
    }

    private fun bind(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        selector: CameraSelector,
        displayRotation: Int,
    ) {
        stop()
        val fourByThree = AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)
        val preview = Preview.Builder()
            .setTargetRotation(displayRotation)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(fourByThree).build())
            .build()
        preview.setSurfaceProvider { surfaceRequest = it }
        val capture = ImageCapture.Builder()
            .setTargetRotation(displayRotation)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(fourByThree)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build(),
            )
            .build()

        val info = provider.getCameraInfo(selector)
        naturalIsPortrait = info.getSensorRotationDegrees(Surface.ROTATION_0) % 180 != 0
        val shape = if (isPortrait(displayRotation)) Rational(3, 4) else Rational(4, 3)
        val group = UseCaseGroup.Builder()
            .addUseCase(preview)
            .addUseCase(capture)
            .setViewPort(ViewPort.Builder(shape, displayRotation).build())
            .build()
        val camera = provider.bindToLifecycle(owner, selector, group)
        camera.cameraInfo.cameraState.removeObservers(owner)
        camera.cameraInfo.cameraState.observe(owner) { state ->
            if (camera === this.camera) {
                unavailable = state.error != null && state.type != CameraState.Type.OPEN
            }
        }
        this.camera = camera
        this.capture = capture
        unavailable = false
        zoomRatio = 1f
    }

    fun stop() {
        provider?.unbindAll()
        surfaceRequest = null
        camera = null
        capture = null
    }

    /** Whether the picture is taller than wide with the device or screen at [rotation]. */
    fun isPortrait(rotation: Int): Boolean = naturalIsPortrait == (rotation % 2 == 0)

    fun setDeviceRotation(rotation: Int) {
        capture?.targetRotation = rotation
    }

    fun zoomBy(factor: Float) {
        val camera = camera ?: return
        val range = camera.cameraInfo.zoomState.value ?: return
        zoomRatio = (zoomRatio * factor).coerceIn(range.minZoomRatio, range.maxZoomRatio)
        camera.cameraControl.setZoomRatio(zoomRatio)
    }

    /** Focuses and sets the exposure at [position] in the live view for a few seconds. False if the camera is off. */
    fun focus(position: Offset): Boolean {
        val request = surfaceRequest ?: return false
        val control = camera?.cameraControl ?: return false
        val (x, y) = with(screenToSurface) { position.transform() }
        val surface = SurfaceOrientedMeteringPointFactory(
            request.resolution.width.toFloat(),
            request.resolution.height.toFloat(),
        )
        control.startFocusAndMetering(FocusMeteringAction.Builder(surface.createPoint(x, y)).build())
        return true
    }

    /** Takes a photo at full resolution and returns its place in the gallery. [onShutter] runs at the moment of exposure. */
    @Throws(IOException::class)
    suspend fun takePhoto(rotation: Int, onShutter: () -> Unit): Uri {
        val capture = capture ?: throw IOException("The camera isn't running")
        capture.targetRotation = rotation
        val options = ImageCapture.OutputFileOptions.Builder(context.contentResolver, photoCollection, photoDetails())
            // The front camera's live view is a mirror. The photo has to match it.
            .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = isFront })
            .build()
        val result = try {
            capture.takePicture(options, onCaptureStarted = onShutter)
        } catch (e: ImageCaptureException) {
            throw IOException(e)
        }
        return result.savedUri ?: throw IOException("The gallery didn't say where the photo is")
    }
}
