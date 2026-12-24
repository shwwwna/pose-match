package com.bysnstudio.posematch.reference

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

const val MAX_REFERENCE_SIDE = 2048

/** The size to decode at so the long side is at most [MAX_REFERENCE_SIDE]. Never enlarges. */
fun referenceSize(width: Int, height: Int): Pair<Int, Int> {
    val long = max(width, height)
    if (long <= MAX_REFERENCE_SIDE) return width to height
    val k = MAX_REFERENCE_SIDE.toDouble() / long
    return max(1, (width * k).roundToInt()) to max(1, (height * k).roundToInt())
}

/** Keeps the app's own copy of the current reference, because the photo picker's access is temporary. */
class ReferenceStore(private val context: Context) {
    private val file = File(context.filesDir, "reference")

    fun load(): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.path) else null

    /** Copies [uri] in, upright and scaled down. Throws if it can't be read; the old reference then stays. */
    fun import(uri: Uri): Bitmap = import(ImageDecoder.createSource(context.contentResolver, uri))

    internal fun import(source: ImageDecoder.Source): Bitmap {
        // ImageDecoder applies the EXIF orientation itself.
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = referenceSize(info.size.width, info.size.height)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val partial = File(context.filesDir, "reference.partial")
        partial.outputStream().use {
            // PNG keeps cut-out renders see-through.
            val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            if (!bitmap.compress(format, 92, it)) throw IOException("Could not save the reference")
        }
        if (!partial.renameTo(file)) throw IOException("Could not save the reference")
        return bitmap
    }
}
