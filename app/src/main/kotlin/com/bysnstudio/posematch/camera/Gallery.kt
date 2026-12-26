package com.bysnstudio.posematch.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.video.MediaStoreOutputOptions
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves into a "Pose Match" album. Needs no storage permission on Android 10 and up. */
object Gallery {
    private val photos = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    fun photoOutput(context: Context, mirrored: Boolean): ImageCapture.OutputFileOptions =
        ImageCapture.OutputFileOptions.Builder(context.contentResolver, photos, entry("", "image/jpeg"))
            .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = mirrored })
            .build()

    fun videoOutput(context: Context): MediaStoreOutputOptions =
        MediaStoreOutputOptions.Builder(context.contentResolver, videos)
            .setContentValues(entry("", "video/mp4"))
            .build()

    /** Saves a side by side picture. Slow; call it off the main thread. */
    fun savePair(context: Context, picture: Bitmap): Uri {
        val resolver = context.contentResolver
        val values = entry("_compare", "image/jpeg").apply { put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val uri = resolver.insert(photos, values) ?: throw IOException("The gallery refused a new picture")
        try {
            resolver.openOutputStream(uri).use { out ->
                if (out == null || !picture.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw IOException("Couldn't write the picture")
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun entry(suffix: String, type: String) = ContentValues().apply {
        val time = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date())
        put(MediaStore.MediaColumns.DISPLAY_NAME, "PoseMatch_$time$suffix")
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Pose Match")
    }
}
