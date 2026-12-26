package com.bysnstudio.posematch.reference

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.AtomicFile
import android.util.Log
import android.util.LruCache
import com.bysnstudio.posematch.overlay.Placement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

/** Keeps the poses and the list of shots in the app's own storage. Nothing here leaves the phone. */
class PoseStore(private val context: Context) {
    private val folder = File(context.filesDir, "poses")
    private val index = AtomicFile(File(context.filesDir, "library.json"))
    private val pictures = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024
    }

    suspend fun load(): Library = withContext(Dispatchers.IO) {
        val library = try {
            index.readFully().decodeToString().toLibrary()
        } catch (_: java.io.FileNotFoundException) {
            Library()
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't read the pose list, rebuilding it from the pictures", e)
            rebuilt()
        }
        // Removing a pose leaves its file until the next start, so that removing can be undone.
        val used = library.poses.mapTo(mutableSetOf()) { it.file }
        folder.listFiles()?.filterNot { it.name in used }?.forEach { it.delete() }
        library.copy(poses = library.poses.filter { File(folder, it.file).exists() })
    }

    /** A damaged list shouldn't also cost the pictures. Positions and comparisons are lost. */
    private fun rebuilt() = Library().add(
        folder.listFiles().orEmpty().sortedBy { it.lastModified() }.mapNotNull { file ->
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, size)
            if (size.outHeight <= 0) null
            else Pose(file.nameWithoutExtension, file.name, size.outWidth.toFloat() / size.outHeight)
        },
    )

    suspend fun save(library: Library) = withContext(Dispatchers.IO) {
        val out = index.startWrite()
        try {
            out.write(library.toJson().toByteArray())
            index.finishWrite(out)
        } catch (e: IOException) {
            index.failWrite(out)
            Log.e(TAG, "Couldn't save the pose list", e)
        }
    }

    /**
     * Copies a picture into the app, because access to a picked or shared photo ends soon after.
     * Decoding also turns sideways photos upright. Returns null when it isn't a picture we can read.
     */
    suspend fun import(uri: Uri): Pose? = withContext(Dispatchers.IO) {
        // A file path could point at this app's own private files, so only accept content from other apps.
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return@withContext null
        val id = UUID.randomUUID().toString()
        try {
            val picture = decode(ImageDecoder.createSource(context.contentResolver, uri), LONG_SIDE)
            folder.mkdirs()
            val file = File(folder, if (picture.hasAlpha()) "$id.webp" else "$id.jpg")
            file.outputStream().use { if (!picture.compress(formatFor(picture), 92, it)) throw IOException("Couldn't write $file") }
            Pose(id, file.name, picture.width.toFloat() / picture.height)
        } catch (e: Exception) {
            if (e !is IOException && e !is SecurityException && e !is IllegalArgumentException) throw e
            Log.w(TAG, "Couldn't import a picture", e)
            null
        }
    }

    /** The picture if it's already in memory, so switching between poses doesn't blink. */
    fun pictureNow(pose: Pose, longSide: Int): Bitmap? = pictures.get("${pose.file}@$longSide")

    suspend fun picture(pose: Pose, longSide: Int): Bitmap? =
        cached("${pose.file}@$longSide") { ImageDecoder.createSource(File(folder, pose.file)) to longSide }

    /** A photo from the gallery, or null when it has been deleted there. */
    suspend fun photo(uri: String, longSide: Int): Bitmap? =
        cached("$uri@$longSide") { ImageDecoder.createSource(context.contentResolver, Uri.parse(uri)) to longSide }

    private suspend fun cached(key: String, source: () -> Pair<ImageDecoder.Source, Int>): Bitmap? =
        pictures.get(key) ?: withContext(Dispatchers.IO) {
            try {
                val (from, longSide) = source()
                decode(from, longSide).also { pictures.put(key, it) }
            } catch (e: Exception) {
                if (e !is IOException && e !is SecurityException) throw e
                Log.w(TAG, "Couldn't open $key", e)
                null
            }
        }

    private fun decode(source: ImageDecoder.Source, longSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val factor = longSide.toFloat() / max(info.size.width, info.size.height)
            if (factor < 1) {
                decoder.setTargetSize(
                    (info.size.width * factor).toInt().coerceAtLeast(1),
                    (info.size.height * factor).toInt().coerceAtLeast(1),
                )
            }
            // Saving and exporting need to read the pixels, which hardware bitmaps don't allow.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    /** See-through cutouts keep their transparency. */
    @Suppress("DEPRECATION")
    private fun formatFor(picture: Bitmap) = when {
        !picture.hasAlpha() -> Bitmap.CompressFormat.JPEG
        Build.VERSION.SDK_INT >= 30 -> Bitmap.CompressFormat.WEBP_LOSSY
        else -> Bitmap.CompressFormat.WEBP
    }

    private companion object {
        const val TAG = "PoseMatchStore"
        const val LONG_SIDE = 2048
    }
}

fun Library.toJson(): String = JSONObject()
    .put("selected", selectedId)
    .put("opacity", opacity.toDouble())
    .put("lines", lines)
    .put("poses", JSONArray(poses.map {
        JSONObject().put("id", it.id).put("file", it.file).put("aspect", it.aspect.toDouble()).put("at", it.placement.toJson())
    }))
    .put("shots", JSONArray(shots.map {
        JSONObject().put("uri", it.uri).put("pose", it.poseId).put("at", it.placement.toJson())
    }))
    .toString()

fun String.toLibrary(): Library {
    val json = JSONObject(this)
    return Library(
        poses = json.getJSONArray("poses").objects().map {
            Pose(it.getString("id"), it.getString("file"), it.getDouble("aspect").toFloat(), it.getJSONObject("at").toPlacement())
        },
        shots = json.getJSONArray("shots").objects().map {
            Shot(it.getString("uri"), it.getString("pose"), it.getJSONObject("at").toPlacement())
        },
        selectedId = if (json.isNull("selected")) null else json.getString("selected"),
        opacity = json.getDouble("opacity").toFloat(),
        lines = json.getBoolean("lines"),
    )
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

private fun Placement.toJson() = JSONObject()
    .put("x", x.toDouble()).put("y", y.toDouble()).put("scale", scale.toDouble())
    .put("rotation", rotation.toDouble()).put("flipped", flipped)

private fun JSONObject.toPlacement() = Placement(
    x = getDouble("x").toFloat(),
    y = getDouble("y").toFloat(),
    scale = getDouble("scale").toFloat(),
    rotation = getDouble("rotation").toFloat(),
    flipped = getBoolean("flipped"),
)
