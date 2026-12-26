package com.bysnstudio.posematch.camera

import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.util.Log
import android.util.Rational
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.camera2.interop.applyCamera2InteropAsync
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.ResolutionInfo
import androidx.camera.core.SessionConfig
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCase
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionSessionConfig
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Everything that needs the camera restarted when it changes. */
data class Setup(
    val mode: CameraMode = CameraMode.Photo,
    val front: Boolean = false,
    val shape: PhotoShape = PhotoShape.Standard,
    val videoSize: VideoSize = VideoSize.FullHd,
)

enum class CameraProblem { InUse, Blocked, Failed }

/** A running video. */
data class Clip(val seconds: Long = 0, val paused: Boolean = false)

/**
 * The one place that talks to CameraX. Its properties are Compose state, and all of it runs on the main thread.
 *
 * Preview and capture are bound with one shared [ViewPort], and the screen sizes the viewfinder from
 * [frameAspect], so the saved picture shows exactly what the viewfinder showed.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraSession(private val context: Context) {
    var request by mutableStateOf<SurfaceRequest?>(null)
        internal set
    var frameAspect by mutableFloatStateOf(3f / 4f)
        internal set
    var modes by mutableStateOf(listOf(CameraMode.Video, CameraMode.Photo))
        internal set
    var videoSizes by mutableStateOf(listOf(VideoSize.FullHd))
        internal set
    var hasBothSides by mutableStateOf(false)
        internal set
    var hasFlash by mutableStateOf(false)
        internal set
    var zoom by mutableStateOf(Zoom())
        internal set
    var brightnessSteps by mutableStateOf(0..0)
        internal set
    var limits by mutableStateOf(ManualLimits())
        internal set
    var metered by mutableStateOf(Metered())
        internal set
    var problem by mutableStateOf<CameraProblem?>(null)
        internal set
    var clip by mutableStateOf<Clip?>(null)
        internal set

    val transformer = MutableCoordinateTransformer()

    /** How the phone is held, see heldRotation. Decides which way up photos and videos are saved. */
    var held = 0
        set(value) {
            field = value
            photo?.targetRotation = surfaceRotation(value)
            video?.targetRotation = surfaceRotation(value)
        }

    private val running = Mutex()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Night, HDR and Portrait, looked up once for each side of the phone. */
    private val extras = mutableMapOf<Boolean, Deferred<Extras>>()
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var photo: ImageCapture? = null
    private var video: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var zoomTarget = 1f

    /**
     * Runs the camera until cancelled. Returns early, leaving the camera off, when this lens doesn't offer
     * the requested mode; [modes] then says what it does offer. Calls [onReady] each time the camera starts.
     */
    suspend fun run(owner: LifecycleOwner, setup: Setup, display: Int, onReady: () -> Unit) = running.withLock {
        val zoomObserver = Observer<androidx.camera.core.ZoomState> {
            zoom = Zoom(it.zoomRatio, it.minZoomRatio, it.maxZoomRatio)
        }
        val stateObserver = Observer<CameraState> { problem = it.error?.let(::problemFor) }
        var provider: ProcessCameraProvider? = null
        try {
            provider = ProcessCameraProvider.awaitInstance(context)
            hasBothSides = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) &&
                provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)

            val wanted = if (setup.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val lens = if (provider.hasCamera(wanted)) wanted else provider.availableCameraInfos.first().cameraSelector
            val info = provider.getCameraInfo(lens)
            limits = limitsOf(info)
            if (setup.mode == CameraMode.Video) videoSizes = videoSizesOf(info)
            val basic = listOfNotNull(CameraMode.Video, CameraMode.Photo, CameraMode.Pro.takeIf { limits.any })
            val search = extras.getOrPut(setup.front) { findExtras(provider, lens) }
            // Asking the phone about its extra modes can take seconds, so only wait for that when one is wanted.
            // Until the answer comes, keep showing the ones there were.
            modes = basic + if (setup.mode !in basic || search.isCompleted) search.await().modes else modes.filter { it.extension != ExtensionMode.NONE }
            if (setup.mode !in modes) return@withLock

            val bound = bind(provider, owner, lens, info, setup, display)
            camera = bound
            problem = null
            zoomTarget = 1f
            hasFlash = bound.cameraInfo.hasFlashUnit() && setup.mode.extension == ExtensionMode.NONE
            brightnessSteps = bound.cameraInfo.exposureState.let {
                if (it.isExposureCompensationSupported) it.exposureCompensationRange.lower..it.exposureCompensationRange.upper
                else 0..0
            }
            bound.cameraInfo.zoomState.observe(owner, zoomObserver)
            bound.cameraInfo.cameraState.observe(owner, stateObserver)
            onReady()
            modes = basic + search.await().modes
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't start the camera", e)
            problem = CameraProblem.Failed
            awaitCancellation()
        } finally {
            recording?.stop()
            camera?.cameraInfo?.run {
                zoomState.removeObserver(zoomObserver)
                cameraState.removeObserver(stateObserver)
            }
            camera = null
            preview = null
            photo = null
            video = null
            request = null
            provider?.unbindAll()
        }
    }

    private class Extras(val manager: ExtensionsManager?, val modes: List<CameraMode>)

    private fun findExtras(provider: ProcessCameraProvider, lens: CameraSelector) = background.async {
        try {
            val manager = ExtensionsManager.getInstance(context, provider)
            Extras(manager, CameraMode.entries.filter { it.extension != ExtensionMode.NONE && manager.isExtensionAvailable(lens, it.extension) })
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't find out about Night, HDR and Portrait", e)
            Extras(null, emptyList())
        }
    }

    private suspend fun bind(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        lens: CameraSelector,
        info: CameraInfo,
        setup: Setup,
        display: Int,
    ): Camera {
        val wide = setup.mode == CameraMode.Video || setup.shape == PhotoShape.Wide
        val resolution = ResolutionSelector.Builder().setAspectRatioStrategy(
            if (wide) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY,
        ).build()

        val newPreview = Preview.Builder()
            .setResolutionSelector(resolution)
            .setTargetRotation(surfaceRotation(display))
            .build()
        newPreview.setSurfaceProvider { request = it }

        // The shape is given for the display, so it lies on its side when the sensor does.
        val (short, long) = if (setup.mode == CameraMode.Video) PhotoShape.Wide.ratio else setup.shape.ratio
        val sensorOnItsSide = info.getSensorRotationDegrees(surfaceRotation(display)) % 180 != 0
        val shape = if (sensorOnItsSide) Rational(short, long) else Rational(long, short)
        val viewPort = ViewPort.Builder(shape, surfaceRotation(display)).build()

        val capture: UseCase = if (setup.mode == CameraMode.Video) {
            val quality = if (setup.videoSize == VideoSize.UltraHd) Quality.UHD else Quality.FHD
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
                .setAspectRatio(AspectRatio.RATIO_16_9)
                .build()
            VideoCapture.Builder(recorder)
                .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                .setTargetRotation(surfaceRotation(held))
                .build()
                .also { video = it }
        } else {
            ImageCapture.Builder()
                .setResolutionSelector(resolution)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetRotation(surfaceRotation(held))
                .build()
                .also { photo = it }
        }
        val both = listOf(newPreview, capture)
        val session =
            if (setup.mode.extension != ExtensionMode.NONE) {
                val manager = checkNotNull(extras.getValue(setup.front).await().manager)
                ExtensionSessionConfig(setup.mode.extension, manager, both, viewPort)
            } else {
                val builder = SessionConfig.Builder(both).setViewPort(viewPort)
                if (setup.mode == CameraMode.Pro) {
                    builder.camera2Interop { setRepeatingCaptureCallback(ContextCompat.getMainExecutor(context), meter) }
                }
                builder.build()
            }
        provider.unbindAll()
        val bound = provider.bindToLifecycle(owner, lens, session)
        preview = newPreview
        measureFrame()
        return bound
    }

    /** Call when the display itself rotates, which only happens on tablets and unfolded phones. */
    fun displayRotated(display: Int) {
        preview?.targetRotation = surfaceRotation(display)
        measureFrame()
    }

    private fun measureFrame() {
        val seen = seenInfo ?: return
        frameAspect = seen.uprightAspect
        Log.i(TAG, "Preview $seen, saved $savedInfo")
    }

    internal val seenInfo get() = preview?.resolutionInfo
    internal val savedInfo get() = photo?.resolutionInfo ?: video?.resolutionInfo

    // Picture controls

    fun zoomBy(factor: Float) = zoomTo(zoomTarget * factor)

    fun zoomTo(ratio: Float) {
        zoomTarget = ratio.coerceIn(zoom.min, zoom.max)
        camera?.cameraControl?.setZoomRatio(zoomTarget)
    }

    fun focusAt(point: Offset) {
        val size = request?.resolution ?: return
        val onSurface = with(transformer) { point.transform() }
        val target = SurfaceOrientedMeteringPointFactory(size.width.toFloat(), size.height.toFloat())
            .createPoint(onSurface.x, onSurface.y)
        camera?.cameraControl?.startFocusAndMetering(
            FocusMeteringAction.Builder(target).setAutoCancelDuration(FOCUS_SECONDS, TimeUnit.SECONDS).build(),
        )
    }

    fun setBrightness(step: Int) {
        if (step in brightnessSteps) camera?.cameraControl?.setExposureCompensationIndex(step)
    }

    fun setFlash(flash: FlashSetting) {
        photo?.flashMode = when (flash) {
            FlashSetting.Auto -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.On -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        if (hasFlash) camera?.cameraControl?.enableTorch(flash == FlashSetting.Torch)
    }

    fun setManual(manual: Manual) {
        val control = camera?.cameraControl ?: return
        control.applyCamera2InteropAsync {
            clearAllCaptureRequestOptions()
            if (manual.iso != null && manual.shutter != null) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, manual.iso)
                setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, manual.shutter)
            }
            if (manual.whiteBalance != WhiteBalance.Auto) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, manual.whiteBalance.awbMode)
            }
            if (manual.focus != null) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, manual.focus)
            }
        }
    }

    private val meter = object : CameraCaptureSession.CaptureCallback() {
        private var frames = 0

        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            if (frames++ % 10 != 0) return
            metered = Metered(
                iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0,
                shutter = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0,
                focus = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f,
            )
        }
    }

    // Saving

    /** Takes a photo and returns where it was saved. */
    suspend fun takePhoto(front: Boolean, onShutter: () -> Unit): Uri {
        val capture = photo ?: throw IllegalStateException("The camera isn't ready")
        return suspendCancellableCoroutine { waiting ->
            capture.takePicture(
                Gallery.photoOutput(context, mirrored = front),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onCaptureStarted() = onShutter()

                    override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                        val uri = results.savedUri
                        if (uri != null) waiting.resume(uri)
                        else waiting.resumeWithException(IllegalStateException("The photo was saved without an address"))
                    }

                    override fun onError(exception: ImageCaptureException) = waiting.resumeWithException(exception)
                },
            )
        }
    }

    /** Starts recording. [onDone] gets true once the video is in the gallery, or false if it was lost. */
    @Suppress("MissingPermission") // The caller only asks for sound once the microphone is allowed.
    fun startVideo(sound: Boolean, onDone: (saved: Boolean) -> Unit) {
        val capture = video ?: return
        if (recording != null) return
        clip = Clip()
        recording = capture.output.prepareRecording(context, Gallery.videoOutput(context))
            .apply { if (sound) withAudioEnabled() }
            .start(ContextCompat.getMainExecutor(context)) { event ->
                val seconds = TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos)
                when (event) {
                    is VideoRecordEvent.Pause -> clip = Clip(seconds, paused = true)
                    is VideoRecordEvent.Resume -> clip = Clip(seconds)
                    is VideoRecordEvent.Status -> clip = clip?.copy(seconds = seconds)
                    is VideoRecordEvent.Finalize -> {
                        recording = null
                        clip = null
                        if (event.hasError()) Log.w(TAG, "Recording ended with error ${event.error}", event.cause)
                        onDone(event.error in endedButSaved)
                    }
                }
            }
    }

    fun stopVideo() {
        recording?.stop()
    }

    fun pauseOrResumeVideo() {
        if (clip?.paused == true) recording?.resume() else recording?.pause()
    }

    // What the hardware offers

    private fun limitsOf(info: CameraInfo): ManualLimits {
        val lens = info.cameraCharacteristics
        fun <T> read(key: CameraCharacteristics.Key<T>): T? = lens.get(key)
        val capabilities = read(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()
        val manualSensor = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capabilities
        val iso = read(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val shutter = read(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val offered = read(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toList().orEmpty()
        val calibration = read(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)
        return ManualLimits(
            isos = if (manualSensor && iso != null) isosWithin(iso.lower, iso.upper) else emptyList(),
            shutters = if (manualSensor && shutter != null) shuttersWithin(shutter.lower, shutter.upper) else emptyList(),
            whiteBalances = WhiteBalance.entries.filter { it.awbMode in offered },
            nearestFocus = if (manualSensor) read(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f else 0f,
            focusInMeters = calibration != null &&
                calibration != CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED,
        )
    }

    private fun videoSizesOf(info: CameraInfo): List<VideoSize> {
        val offered = Recorder.getVideoCapabilities(info).getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
        return if (Quality.UHD in offered) VideoSize.entries else listOf(VideoSize.FullHd)
    }

    private fun problemFor(error: CameraState.StateError) = when (error.code) {
        CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> CameraProblem.InUse
        CameraState.ERROR_CAMERA_DISABLED, CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> CameraProblem.Blocked
        // CameraX retries this one by itself.
        CameraState.ERROR_OTHER_RECOVERABLE_ERROR -> null
        else -> CameraProblem.Failed
    }

    private companion object {
        const val TAG = "PoseMatchCamera"
        const val FOCUS_SECONDS = 5L

        /** The video file is complete in these cases; recording just stopped sooner than asked. */
        val endedButSaved = setOf(
            VideoRecordEvent.Finalize.ERROR_NONE,
            VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
            VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
            VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
            VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
        )
    }
}

private val CameraMode.extension
    get() = when (this) {
        CameraMode.Hdr -> ExtensionMode.HDR
        CameraMode.Night -> ExtensionMode.NIGHT
        CameraMode.Portrait -> ExtensionMode.BOKEH
        else -> ExtensionMode.NONE
    }

private val WhiteBalance.awbMode
    get() = when (this) {
        WhiteBalance.Auto -> CameraMetadata.CONTROL_AWB_MODE_AUTO
        WhiteBalance.Daylight -> CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT
        WhiteBalance.Cloudy -> CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        WhiteBalance.Shade -> CameraMetadata.CONTROL_AWB_MODE_SHADE
        WhiteBalance.Bulb -> CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT
        WhiteBalance.Fluorescent -> CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT
    }

/** Width over height of the part of the picture that is shown, once turned upright on the display. */
internal val ResolutionInfo.uprightAspect
    get() = cropRect.width().toFloat().div(cropRect.height()).let { if (rotationDegrees % 180 == 0) it else 1 / it }

private fun surfaceRotation(degrees: Int) = when (degrees) {
    90 -> Surface.ROTATION_90
    180 -> Surface.ROTATION_180
    270 -> Surface.ROTATION_270
    else -> Surface.ROTATION_0
}
