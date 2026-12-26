package com.bysnstudio.posematch.reference

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import java.io.File
import java.io.IOException

/** [aspect] is width over height the way it's meant to be watched, and [length] is in milliseconds. */
class VideoShape(val aspect: Float, val length: Int)

/** Null when this isn't a video the phone understands. */
fun File.videoShape(): VideoShape? = examine {
    fun number(key: Int) = extractMetadata(key)?.toIntOrNull() ?: 0
    val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
    val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
    val length = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
    // Phones film upright videos lying on their side, with a note to turn them.
    val sideways = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
    if (width <= 0 || height <= 0 || length <= 0) null
    else VideoShape(if (sideways) height.toFloat() / width else width.toFloat() / height, length)
}

/** The frame at [time] in milliseconds, or without one the frame the video itself suggests as its cover. */
fun File.videoFrame(longSide: Int, time: Int?): Bitmap? = examine {
    val at = if (time == null) -1 else time * 1000L
    fun frame(option: Int) = getScaledFrameAtTime(at, option, longSide, longSide)
    // When the sound outlasts the picture there is no exact frame near the end.
    (if (time == null) null else frame(MediaMetadataRetriever.OPTION_CLOSEST)) ?: frame(MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
}

private fun <T> File.examine(read: MediaMetadataRetriever.() -> T?): T? = try {
    MediaMetadataRetriever().use {
        it.setDataSource(path)
        it.read()
    }
} catch (e: Exception) {
    // It reports files it can't handle as a plain RuntimeException.
    if (e !is IOException && e !is RuntimeException) throw e
    Log.w("PoseMatchVideo", "Couldn't read $name", e)
    null
}
