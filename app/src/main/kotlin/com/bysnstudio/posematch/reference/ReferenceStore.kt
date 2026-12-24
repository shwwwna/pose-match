package com.bysnstudio.posematch.reference

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.edit
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.overlay.shrinkToFit
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Copies of the pictures used as references, newest first, with where each was last placed. Never leaves the phone. */
class ReferenceStore(private val context: Context) {
    private val folder = File(context.filesDir, "references")
    private val places = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    /**
     * Copies the picture at [uri], upright and scaled down, and returns its ID. Access to a picked photo ends
     * soon, so call this right away. The same picture twice gives the same ID.
     */
    @Throws(IOException::class)
    fun import(uri: Uri): String {
        // Other apps can send any address, including one that points into this app's own files.
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException("Not a shared picture")
        val bitmap = try {
            decodeUpright(ImageDecoder.createSource(context.contentResolver, uri), LONG_SIDE)
        } catch (e: RuntimeException) {
            // Other apps' providers can fail in any way they like: no permission, no such item, and so on.
            throw IOException(e)
        }
        val bytes = ByteArrayOutputStream().also {
            // Cut-outs and line drawings keep their see-through background.
            val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            if (!bitmap.compress(format, 92, it)) throw IOException("Can't encode the picture")
        }.toByteArray()
        bitmap.recycle()

        val id = MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) }
        folder.mkdirs()
        val file = File(folder, id)
        if (!file.exists()) {
            val partial = File(context.cacheDir, "$id.part")
            partial.writeBytes(bytes)
            if (!partial.renameTo(file)) throw IOException("Can't store the picture")
        }
        touch(id)
        list().drop(MAX_COUNT).forEach(::delete)
        return id
    }

    fun list(): List<String> =
        folder.listFiles().orEmpty().map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first.name }

    /** Marks [id] as the most recently used. */
    fun touch(id: String) {
        val newest = folder.listFiles().orEmpty().maxOfOrNull { it.lastModified() } ?: 0
        File(folder, id).setLastModified(maxOf(System.currentTimeMillis(), newest + 1))
    }

    /** Null if it's gone or unreadable. */
    fun load(id: String, longSide: Int = LONG_SIDE): Bitmap? = try {
        decodeUpright(ImageDecoder.createSource(File(folder, id)), longSide)
    } catch (_: IOException) {
        null
    }

    fun delete(id: String) {
        File(folder, id).delete()
        places.edit { remove(id) }
    }

    fun place(id: String): OverlayTransform = OverlayTransform.parse(places.getString(id, null))

    fun setPlace(id: String, transform: OverlayTransform) = places.edit { putString(id, transform.encode()) }

    companion object {
        const val LONG_SIDE = 2048
        const val MAX_COUNT = 24
    }
}

/** ImageDecoder already applies the EXIF orientation, mirroring included. */
@Throws(IOException::class)
fun decodeUpright(source: ImageDecoder.Source, longSide: Int): Bitmap =
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val (width, height) = shrinkToFit(info.size.width, info.size.height, longSide)
        decoder.setTargetSize(width, height)
        // Software bitmaps can be drawn on any canvas, including the one for the saved pair.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
