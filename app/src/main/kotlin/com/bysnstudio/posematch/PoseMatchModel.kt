package com.bysnstudio.posematch

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.bysnstudio.posematch.camera.CameraMode
import com.bysnstudio.posematch.camera.CameraSession
import com.bysnstudio.posematch.camera.FlashSetting
import com.bysnstudio.posematch.camera.Gallery
import com.bysnstudio.posematch.camera.Manual
import com.bysnstudio.posematch.camera.Setup
import com.bysnstudio.posematch.camera.Sounds
import com.bysnstudio.posematch.camera.TimerSetting
import com.bysnstudio.posematch.camera.after
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.reference.Library
import com.bysnstudio.posematch.reference.PosePlayer
import com.bysnstudio.posematch.reference.PoseStore
import com.bysnstudio.posematch.reference.Shot
import com.bysnstudio.posematch.reference.pairPicture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Camera, Poses, Compare }

/** A short message, with an undo when there is something to take back. */
class Notice(@param:StringRes val text: Int, val undo: (() -> Unit)? = null)

class PoseMatchModel(private val app: Application) : AndroidViewModel(app) {
    val camera = CameraSession(app)
    val store = PoseStore(app)
    private val sounds = Sounds(app)

    var library by mutableStateOf(Library())
        private set
    var loaded by mutableStateOf(false)
        private set
    var screen by mutableStateOf(Screen.Camera)
        private set
    var notice by mutableStateOf<Notice?>(null)

    var setup by mutableStateOf(Setup())
        private set
    var timer by mutableStateOf(TimerSetting.Off)
        private set
    var locked by mutableStateOf(false)
        private set
    var hidden by mutableStateOf(false)
    var manual by mutableStateOf(Manual())
        private set
    var brightness by mutableIntStateOf(0)
        private set

    /** How the phone is held, see heldRotation. */
    var held by mutableIntStateOf(0)
        private set

    /** Seconds left on the timer, or null when it isn't running. */
    var countdown by mutableStateOf<Int?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var importing by mutableStateOf(false)
        private set
    var savingPair by mutableStateOf(false)
        private set

    /** What plays the chosen pose, when that is a video and it's on the screen. */
    var player by mutableStateOf<PosePlayer?>(null)

    /** Goes up by one with every photo, so the screen can blink. */
    var shutterCount by mutableIntStateOf(0)
        private set
    var recordsSound by mutableStateOf(false)
        private set

    private var wantedFlash by mutableStateOf(FlashSetting.Off)
    private var counting: Job? = null
    private val saves = Channel<Library>(Channel.CONFLATED)
    private val loading = viewModelScope.launch {
        library = store.load()
        loaded = true
    }

    init {
        viewModelScope.launch {
            loading.join()
            for (latest in saves) store.save(latest)
        }
    }

    val flashChoices
        get() = when {
            !camera.hasFlash -> listOf(FlashSetting.Off)
            setup.mode == CameraMode.Video || manual.setsExposure -> listOf(FlashSetting.Off, FlashSetting.Torch)
            else -> FlashSetting.entries
        }
    val flash get() = wantedFlash.takeIf { it in flashChoices } ?: FlashSetting.Off
    val recording get() = camera.clip != null

    /** Leaving the camera now would lose a photo or cut a video short. */
    val occupied get() = saving || recording || countdown != null

    // Screens

    fun open(next: Screen) {
        if (occupied) return
        notice = null
        hidden = false
        screen = next
    }

    // Poses

    fun addPoses(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            // Pictures can be shared into the app before it has read its own list.
            loading.join()
            importing = true
            var added = 0
            for (uri in uris) {
                val pose = store.import(uri) ?: continue
                change { if (added == 0) add(listOf(pose)) else append(listOf(pose)) }
                added++
            }
            importing = false
            if (added < uris.size) notice = Notice(R.string.import_failed)
        }
    }

    fun select(id: String) = change { select(id) }

    fun remove(id: String) {
        val before = library
        change { remove(id) }
        notice = Notice(R.string.pose_removed) { change { restore(id, before) } }
    }

    /** Moves the overlay. Saved only once the fingers lift, see [placed]. */
    fun place(placement: Placement) {
        val id = library.selectedId ?: return
        library = library.place(id, placement)
    }

    fun placed() = change { this }

    fun mirrorPose() = adjust { copy(flipped = !flipped) }

    fun resetPose() = adjust { reset() }

    private fun adjust(edit: Placement.() -> Placement) = change {
        selected?.let { place(it.id, it.placement.edit()) } ?: this
    }

    /** Freezes a video pose where it is, or lets it go on from there. */
    fun playOrPause() = change {
        selected?.let { pause(it.id, if (it.pausedAt == null) player?.now ?: 0 else null) } ?: this
    }

    /** Freezes a video pose at [time]. Saved only once the finger lifts, see [placed]. */
    fun scrub(time: Int) {
        val id = library.selectedId ?: return
        library = library.pause(id, time)
    }

    fun toggleLock() {
        locked = !locked
    }

    fun setOpacity(value: Float) {
        library = library.copy(opacity = value)
    }

    fun toggleLines() = change { copy(lines = !lines) }

    private fun change(edit: Library.() -> Library) {
        library = library.edit()
        saves.trySend(library)
    }

    // Camera settings

    /** Keeps the camera on for as long as the caller runs. */
    suspend fun runCamera(owner: LifecycleOwner, display: Int) {
        camera.run(owner, setup, display) {
            brightness = 0
            camera.setFlash(flash)
            // Also clears Pro settings when leaving that mode. Night, HDR and Portrait don't accept any.
            if (setup.mode in listOf(CameraMode.Pro, CameraMode.Photo, CameraMode.Video)) camera.setManual(manual)
        }
        // It only returns when the lens doesn't have this mode, for example Night on the front camera.
        setup = setup.copy(mode = CameraMode.Photo)
        notice = Notice(R.string.mode_missing)
    }

    fun change(next: Setup) {
        if (occupied || next == setup) return
        // Settings from one lens or mode rarely suit another.
        manual = Manual()
        setup = next
    }

    /** Ignored mid-video: the file keeps the direction it started with. */
    fun hold(rotation: Int) {
        if (recording || rotation == held) return
        held = rotation
        camera.held = rotation
    }

    fun nextFlash() {
        wantedFlash = flashChoices.after(flash)
        camera.setFlash(flash)
    }

    fun nextTimer() {
        timer = TimerSetting.entries.after(timer)
    }

    fun tune(next: Manual) {
        manual = next
        if (next.setsExposure) camera.setFlash(flash)
        camera.setManual(next)
    }

    fun changeBrightness(step: Int) {
        brightness = step
        camera.setBrightness(step)
    }

    // Taking pictures

    /** The shutter button, a volume button or a Bluetooth remote. */
    fun shutter() {
        when {
            recording -> camera.stopVideo()
            countdown != null -> cancelTimer()
            saving || camera.request == null || screen != Screen.Camera -> Unit
            else -> counting = viewModelScope.launch {
                try {
                    for (second in timer.seconds downTo 1) {
                        countdown = second
                        sounds.tick()
                        delay(1000)
                    }
                } finally {
                    countdown = null
                }
                if (setup.mode == CameraMode.Video) startVideo() else takePhoto()
            }
        }
    }

    fun cancelTimer() {
        if (countdown != null) counting?.cancel()
    }

    private suspend fun takePhoto() {
        val pose = library.selected
        val player = player
        var time = pose?.pausedAt ?: 0
        saving = true
        try {
            val uri = camera.takePhoto(setup.front) {
                if (player != null) time = player.now
                shutterCount++
                sounds.shutter()
            }
            if (pose == null) notice = Notice(R.string.photo_saved)
            else record(Shot(uri.toString(), pose.id, pose.placement, time))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't take a photo", e)
            notice = Notice(R.string.photo_failed)
        } finally {
            saving = false
        }
    }

    internal fun record(shot: Shot) = change { record(shot) }

    private fun startVideo() {
        recordsSound = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        sounds.videoStart()
        // Each take starts together with the pose, so you can follow it from the beginning.
        player?.restart()
        camera.startVideo(recordsSound) { saved ->
            sounds.videoStop()
            notice = Notice(if (saved) R.string.video_saved else R.string.video_failed)
        }
    }

    // Comparing

    fun forget(shot: Shot) = change { forgetShot(shot.uri) }

    fun savePair(shot: Shot) {
        val pose = library.pose(shot.poseId) ?: return
        if (savingPair) return
        savingPair = true
        viewModelScope.launch {
            notice = try {
                withContext(Dispatchers.Default) {
                    val reference = checkNotNull(store.picture(pose, PAIR_SIZE, shot.time)) { "The pose is missing" }
                    val photo = checkNotNull(store.photo(shot.uri, PAIR_SIZE)) { "The photo is missing" }
                    val pair = pairPicture(reference, shot.placement, photo)
                    withContext(Dispatchers.IO) { Gallery.savePair(app, pair) }
                }
                Notice(R.string.pair_saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't save a comparison", e)
                Notice(R.string.pair_failed)
            } finally {
                savingPair = false
            }
        }
    }

    override fun onCleared() = sounds.release()

    private companion object {
        const val TAG = "PoseMatch"
        const val PAIR_SIZE = 2048
    }
}
