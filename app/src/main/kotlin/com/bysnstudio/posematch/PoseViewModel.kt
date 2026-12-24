package com.bysnstudio.posematch

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.Surface
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bysnstudio.posematch.camera.CameraController
import com.bysnstudio.posematch.camera.drawPair
import com.bysnstudio.posematch.camera.loadPhoto
import com.bysnstudio.posematch.camera.savePair
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.reference.ReferenceStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Long enough for a night shot on a slow phone. */
private const val PHOTO_TIMEOUT_MILLIS = 30_000L

class Reference(val id: String, val bitmap: Bitmap)

/** A photo just taken, with the reference as it was lined up at that moment. */
class Shot(val photo: Bitmap, val reference: Reference?, val transform: OverlayTransform)

/** A short note over the live view. A new object each time, so repeating one shows it again. */
class Notice(@get:StringRes val text: Int)

class PoseViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = ReferenceStore(app)
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val camera = CameraController(app)

    var recent by mutableStateOf(emptyList<String>())
        private set
    var reference by mutableStateOf<Reference?>(null)
        private set
    var transform by mutableStateOf(OverlayTransform())
        private set
    var locked by mutableStateOf(false)
        private set
    var opacity by mutableFloatStateOf(settings.getFloat("opacity", 0.4f))
    var timerSeconds by mutableIntStateOf(settings.getInt("timer", 0))
        private set
    var frontCamera by mutableStateOf(settings.getBoolean("front", false))
        private set

    /** Which way the device is held, as a Surface.ROTATION_* value. */
    var deviceRotation by mutableIntStateOf(Surface.ROTATION_0)
        private set

    /** Seconds left on the timer, or 0 when it isn't running. */
    var countdown by mutableIntStateOf(0)
        private set
    var capturing by mutableStateOf(false)
        private set

    /** Counts exposures, so the screen can blink at each one. */
    var exposures by mutableIntStateOf(0)
        private set
    var shot by mutableStateOf<Shot?>(null)
        private set
    var comparing by mutableStateOf(false)
        private set
    var savingPair by mutableStateOf(false)
        private set
    var pairSaved by mutableStateOf(false)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set

    private var timer: Job? = null
    private var opening: Job? = null

    init {
        val last = settings.getString("reference", null)
        opening = viewModelScope.launch {
            recent = withContext(Dispatchers.IO) { store.list() }
            if (last != null) show(last)
        }
    }

    // Reference

    fun importReference(uri: Uri) = open {
        try {
            show(withContext(Dispatchers.IO) { store.import(uri) })
        } catch (_: IOException) {
            notice = Notice(R.string.reference_failed)
        }
    }

    fun openReference(id: String) = open {
        withContext(Dispatchers.IO) { store.touch(id) }
        show(id)
    }

    /** Only the latest choice counts, however long an earlier one takes to load. */
    private fun open(block: suspend () -> Unit) {
        comparing = false
        opening?.cancel()
        opening = viewModelScope.launch { block() }
    }

    private suspend fun show(id: String) {
        val bitmap = withContext(Dispatchers.IO) { store.load(id) }
        recent = withContext(Dispatchers.IO) { store.list() }
        if (bitmap == null) {
            notice = Notice(R.string.reference_failed)
            return
        }
        savePlace()
        transform = store.place(id)
        locked = false
        reference = Reference(id, bitmap)
        settings.edit { putString("reference", id) }
    }

    /** Back to a plain camera. The reference stays in the recent list. */
    fun closeReference() {
        opening?.cancel()
        savePlace()
        reference = null
        locked = false
        settings.edit { remove("reference") }
    }

    fun deleteReference(id: String) {
        if (reference?.id == id) closeReference()
        recent = recent - id
        viewModelScope.launch(Dispatchers.IO) { store.delete(id) }
    }

    suspend fun thumbnail(id: String): Bitmap? = withContext(Dispatchers.IO) { store.load(id, 320) }

    fun moveReference(
        centroidX: Float, centroidY: Float, panX: Float, panY: Float, zoom: Float, twist: Float,
        frameWidth: Float, frameHeight: Float,
    ) {
        transform = transform.gesture(centroidX, centroidY, panX, panY, zoom, twist, frameWidth, frameHeight)
    }

    fun toggleLock() {
        locked = !locked
        savePlace()
    }

    fun flip() {
        transform = transform.copy(flipped = !transform.flipped)
    }

    fun resetPlace() {
        transform = OverlayTransform(flipped = transform.flipped)
    }

    private fun savePlace() {
        reference?.let { store.setPlace(it.id, transform) }
    }

    // Camera

    fun onDeviceTurned(rotation: Int) {
        deviceRotation = rotation
        camera.setDeviceRotation(rotation)
    }

    fun switchCamera() {
        cancelTimer()
        frontCamera = !frontCamera
        settings.edit { putBoolean("front", frontCamera) }
    }

    fun nextTimer() {
        cancelTimer()
        timerSeconds = when (timerSeconds) {
            0 -> 3
            3 -> 10
            else -> 0
        }
        settings.edit { putInt("timer", timerSeconds) }
    }

    /** Takes a photo, starts the timer, or stops it if it's running. */
    fun shutter() {
        if (comparing || capturing) return
        if (countdown > 0) return cancelTimer()
        if (!camera.isReady) return
        if (timerSeconds == 0) {
            takePhoto()
            return
        }
        countdown = timerSeconds
        timer = viewModelScope.launch {
            while (countdown > 0) {
                delay(1000)
                countdown--
            }
            takePhoto()
        }
    }

    fun cancelTimer() {
        timer?.cancel()
        countdown = 0
    }

    private fun takePhoto() {
        if (capturing) return
        capturing = true
        // As lined up now, not as it may be moved while the photo saves.
        val reference = reference
        val transform = transform
        viewModelScope.launch {
            try {
                // Some cameras never answer. Without a limit the shutter would stay dead until a restart.
                val uri = withTimeoutOrNull(PHOTO_TIMEOUT_MILLIS) { camera.takePhoto(deviceRotation) { exposures++ } }
                    ?: throw IOException("The camera didn't deliver the photo")
                val photo = withContext(Dispatchers.IO) { app.contentResolver.loadPhoto(uri) }
                shot = Shot(photo, reference, transform)
                pairSaved = false
                notice = Notice(R.string.saved)
            } catch (_: IOException) {
                notice = Notice(R.string.photo_failed)
            } finally {
                capturing = false
            }
        }
    }

    fun clearNotice() {
        notice = null
    }

    // Compare

    fun compare() {
        if (shot == null || capturing) return
        cancelTimer()
        notice = null
        comparing = true
    }

    fun stopComparing() {
        notice = null
        comparing = false
    }

    fun saveComparison() {
        val shot = shot ?: return
        val reference = shot.reference ?: return
        if (savingPair || pairSaved) return
        savingPair = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    app.contentResolver.savePair(drawPair(shot.photo, reference.bitmap, shot.transform))
                }
                if (this@PoseViewModel.shot === shot) pairSaved = true
                notice = Notice(R.string.pair_saved)
            } catch (_: IOException) {
                notice = Notice(R.string.pair_failed)
            } finally {
                savingPair = false
            }
        }
    }

    /** The app is going to the background. */
    fun onStop() {
        cancelTimer()
        savePlace()
        settings.edit { putFloat("opacity", opacity) }
    }

    /** For tests and previews, which have no camera. */
    internal fun setShot(shot: Shot) {
        this.shot = shot
        pairSaved = false
    }
}
