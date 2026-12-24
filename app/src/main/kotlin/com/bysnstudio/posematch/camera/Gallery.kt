package com.bysnstudio.posematch.camera

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.overlay.drawReference
import com.bysnstudio.posematch.reference.decodeUpright
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

val photoCollection: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

/** Gallery details for a new JPEG called "PoseMatch_date_time[suffix]". */
fun photoDetails(suffix: String = ""): ContentValues = ContentValues().apply {
    val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"))
    put(MediaStore.MediaColumns.DISPLAY_NAME, "PoseMatch_$time$suffix.jpg")
    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pose Match")
}

@Throws(IOException::class)
fun ContentResolver.loadPhoto(uri: Uri, longSide: Int = 2048): Bitmap =
    decodeUpright(ImageDecoder.createSource(this, uri), longSide)

/** The reference as it was lined up, next to the photo, or above it when the photo is wide. */
fun drawPair(photo: Bitmap, reference: Bitmap, transform: OverlayTransform): Bitmap {
    val width = photo.width
    val height = photo.height
    val gap = maxOf(width, height) / 100
    val stacked = width > height
    val pair = if (stacked) {
        Bitmap.createBitmap(width, height * 2 + gap, Bitmap.Config.ARGB_8888)
    } else {
        Bitmap.createBitmap(width * 2 + gap, height, Bitmap.Config.ARGB_8888)
    }
    Canvas(pair).apply {
        drawColor(android.graphics.Color.BLACK)
        drawReference(reference, transform, width.toFloat(), height.toFloat())
        if (stacked) drawBitmap(photo, 0f, (height + gap).toFloat(), null)
        else drawBitmap(photo, (width + gap).toFloat(), 0f, null)
    }
    return pair
}

@Throws(IOException::class)
fun ContentResolver.savePair(pair: Bitmap): Uri {
    val details = photoDetails("_pair").apply { put(MediaStore.MediaColumns.IS_PENDING, 1) }
    val uri = insert(photoCollection, details) ?: throw IOException("The gallery refused the picture")
    try {
        val written = openOutputStream(uri)?.use { pair.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (written != true) throw IOException("Can't write the picture")
        update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        delete(uri, null, null)
        throw e as? IOException ?: IOException(e)
    }
    return uri
}
