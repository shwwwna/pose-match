package com.bysnstudio.posematch.reference

import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException

/**
 * Plays one video pose in a loop, without its sound, so it can't end up in a recording.
 * Its properties are Compose state, and all of it runs on the main thread. Times are in milliseconds.
 */
class PosePlayer(private val file: File) {
    /** Where the video is. Only as fresh as the last [tick]; use [now] to be exact. */
    var time by mutableIntStateOf(0)
        private set

    /** True once the video has drawn something. Until then the screen shows a still. */
    var showing by mutableStateOf(false)
        private set

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var ready = false
    private var pausedAt: Int? = null
    private var waiting = false

    /** Set while the app is in the background, where nobody can see the video. */
    var away = false
        set(value) {
            field = value
            obey()
        }

    private val active get() = player?.takeIf { ready }
    val now get() = pausedAt ?: active?.currentPosition ?: time

    fun open(on: Surface) {
        close()
        val opening = MediaPlayer()
        surface = on
        player = opening
        opening.setOnPreparedListener {
            ready = true
            // It draws nothing until it has played, so start it even if it should then stand still.
            it.start()
            if (time > 0) it.seekTo(time.toLong(), MediaPlayer.SEEK_CLOSEST)
            obey()
        }
        opening.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "Couldn't play a video pose: $what, $extra")
            // A player that failed can't be asked where it is.
            ready = false
            close()
            true
        }
        try {
            opening.setDataSource(file.path)
            opening.setSurface(on)
            opening.setVolume(0f, 0f)
            opening.isLooping = true
            opening.prepareAsync()
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't open a video pose", e)
            close()
        }
    }

    /** Stands still at [pausedAt], or plays when that is null. [waiting] holds it where it is, whatever it was doing. */
    fun follow(pausedAt: Int?, waiting: Boolean) {
        this.pausedAt = pausedAt
        this.waiting = waiting
        if (pausedAt != null) time = pausedAt
        obey()
    }

    private fun obey() {
        val player = active ?: return
        if (pausedAt == null && !waiting && !away) player.start() else player.pause()
        pausedAt?.let { player.seekTo(it.toLong(), MediaPlayer.SEEK_CLOSEST) }
    }

    /** Back to the beginning, unless it was told to stand still. */
    fun restart() {
        if (pausedAt != null) return
        time = 0
        active?.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
    }

    fun tick() {
        time = now
    }

    fun drawn() {
        if (ready) showing = true
    }

    fun close() {
        tick()
        ready = false
        showing = false
        player?.release()
        player = null
        surface?.release()
        surface = null
    }

    private companion object {
        const val TAG = "PoseMatchPlayer"
    }
}
