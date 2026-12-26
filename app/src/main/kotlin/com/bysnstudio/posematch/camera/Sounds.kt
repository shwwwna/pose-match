package com.bysnstudio.posematch.camera

import android.content.Context
import android.media.AudioManager
import android.media.MediaActionSound
import android.media.ToneGenerator
import android.os.Build

/** Shutter and timer sounds. Silent when the phone is, except where the law requires a shutter sound. */
class Sounds(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val actions = lazy { MediaActionSound() }

    // Creating one fails when the phone has no free audio track, which isn't worth interrupting a shoot for.
    private val tones = lazy { runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, 80) }.getOrNull() }

    private val audible get() = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
    private val required get() = Build.VERSION.SDK_INT >= 33 && MediaActionSound.mustPlayShutterSound()

    fun tick() {
        if (audible) tones.value?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
    }

    fun shutter() = play(MediaActionSound.SHUTTER_CLICK)
    fun videoStart() = play(MediaActionSound.START_VIDEO_RECORDING)
    fun videoStop() = play(MediaActionSound.STOP_VIDEO_RECORDING)

    private fun play(sound: Int) {
        if (audible || required) actions.value.play(sound)
    }

    fun release() {
        if (actions.isInitialized()) actions.value.release()
        if (tones.isInitialized()) tones.value?.release()
    }
}
