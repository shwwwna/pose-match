package com.bysnstudio.posematch.camera

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Rational
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The back camera, with preview and capture cropped to one shared 4:3 area so the photo matches the view. */
class Camera {
    val surfaceRequests = MutableStateFlow<SurfaceRequest?>(null)

    private val capture = ImageCapture.Builder()
        .setResolutionSelector(fourByThree(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY))
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .build()

    fun setDeviceRotation(surfaceRotation: Int) {
        capture.targetRotation = surfaceRotation
    }

    /** Runs the camera until cancelled. [portrait] is the shape of the viewfinder on screen. */
    suspend fun run(context: Context, owner: LifecycleOwner, portrait: Boolean, displayRotation: Int) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        val preview = Preview.Builder()
            .setResolutionSelector(fourByThree())
            .setTargetRotation(displayRotation)
            .build()
        preview.setSurfaceProvider { surfaceRequests.value = it }
        val shape = if (portrait) Rational(3, 4) else Rational(4, 3)
        val group = UseCaseGroup.Builder()
            .setViewPort(ViewPort.Builder(shape, displayRotation).build())
            .addUseCase(preview)
            .addUseCase(capture)
            .build()
        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
        try {
            awaitCancellation()
        } finally {
            provider.unbind(preview, capture)
            surfaceRequests.value = null
        }
    }

    /** Saves a photo to Pictures/Pose Match. */
    fun takePhoto(context: Context, onResult: (saved: Boolean) -> Unit) {
        val name = "PoseMatch_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Pose Match")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
        ).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) = onResult(true)
                override fun onError(exception: ImageCaptureException) = onResult(false)
            },
        )
    }

    private fun fourByThree(resolution: ResolutionStrategy? = null) = ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .apply { if (resolution != null) setResolutionStrategy(resolution) }
        .build()
}
