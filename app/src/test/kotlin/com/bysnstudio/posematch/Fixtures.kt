package com.bysnstudio.posematch

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import org.robolectric.Robolectric
import java.io.File

/** Stands in for the gallery: serves pictures to the app the way another app would. */
class FakeGallery : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(folder(context!!.applicationContext as Application), uri.lastPathSegment!!), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(uri: Uri) = "image/*"
    override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0

    companion object {
        private const val AUTHORITY = "test.gallery"
        private fun folder(app: Application) = File(app.cacheDir, "gallery").apply { mkdirs() }

        fun start() {
            Robolectric.buildContentProvider(FakeGallery::class.java).create(AUTHORITY)
        }

        fun add(app: Application, name: String, picture: Bitmap, exifOrientation: Int? = null): Uri {
            val file = File(folder(app), name)
            val format = if (name.endsWith("png")) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            file.outputStream().use { picture.compress(format, 95, it) }
            if (exifOrientation != null) {
                ExifInterface(file.path).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, "$exifOrientation")
                    saveAttributes()
                }
            }
            return Uri.parse("content://$AUTHORITY/$name")
        }

        fun delete(app: Application, name: String) = File(folder(app), name).delete()
    }
}

fun plain(width: Int, height: Int, color: Int): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

/** A drawn mannequin, so the screenshots show something you could line up. Points are fractions of the short side. */
class Figure(private val sky: Int, private val ground: Int, private val body: Int, private val skin: Int, vararg val limbs: List<Pair<Float, Float>>) {
    fun draw(width: Int, height: Int, shift: Float = 0f, zoom: Float = 1f): Bitmap {
        val picture = plain(width, height, sky)
        val canvas = Canvas(picture)
        val unit = minOf(width, height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = ground
        canvas.drawRect(0f, height * 0.72f, width.toFloat(), height.toFloat(), paint)
        canvas.translate(width / 2f + shift * unit, height / 2f)
        canvas.scale(zoom * unit, zoom * unit)
        paint.color = body
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.085f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        for (limb in limbs) {
            canvas.drawPath(Path().apply { limb.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } }, paint)
        }
        paint.style = Paint.Style.FILL
        val torso = Path().apply { moveTo(-0.11f, -0.27f); lineTo(0.11f, -0.27f); lineTo(0.07f, 0.06f); lineTo(-0.07f, 0.06f); close() }
        canvas.drawPath(torso, paint)
        paint.color = skin
        canvas.drawCircle(0f, -0.39f, 0.075f, paint)
        return picture
    }
}

private val leftHip = -0.05f to 0.05f
private val rightHip = 0.05f to 0.05f
private val left = -0.09f to -0.24f
private val right = 0.09f to -0.24f

/** Cosplay staples: hero landing-ish, archer, victory, guard. */
val figures = listOf(
    Figure(0xFF7FB7C9.toInt(), 0xFF5B7F5E.toInt(), 0xFFB3261E.toInt(), 0xFFE8B690.toInt(),
        listOf(left, -0.24f to -0.33f, -0.26f to -0.52f), listOf(right, 0.22f to -0.12f, 0.1f to -0.02f), listOf(leftHip, -0.16f to 0.26f, -0.2f to 0.5f), listOf(rightHip, 0.18f to 0.22f, 0.16f to 0.5f)),
    Figure(0xFFF0C9A0.toInt(), 0xFF8C5E3C.toInt(), 0xFF23395B.toInt(), 0xFFC98B62.toInt(),
        listOf(left, -0.25f to -0.25f, -0.42f to -0.26f), listOf(right, 0.26f to -0.27f, 0.08f to -0.3f), listOf(leftHip, -0.18f to 0.25f, -0.28f to 0.5f), listOf(rightHip, 0.14f to 0.27f, 0.2f to 0.5f)),
    Figure(0xFFCAB8E0.toInt(), 0xFF6D6A75.toInt(), 0xFF1E6B52.toInt(), 0xFF8D5A3B.toInt(),
        listOf(left, -0.22f to -0.42f, -0.3f to -0.58f), listOf(right, 0.22f to -0.42f, 0.3f to -0.58f), listOf(leftHip, -0.08f to 0.28f, -0.1f to 0.5f), listOf(rightHip, 0.22f to 0.12f, 0.12f to 0.3f)),
    Figure(0xFF3B4A6B.toInt(), 0xFF20242E.toInt(), 0xFFE0A526.toInt(), 0xFFF1CDB0.toInt(),
        listOf(left, -0.2f to -0.1f, -0.02f to -0.18f), listOf(right, 0.24f to -0.14f, 0.14f to -0.36f), listOf(leftHip, -0.17f to 0.2f, -0.12f to 0.5f), listOf(rightHip, 0.2f to 0.2f, 0.26f to 0.5f)),
)

fun Bitmap.isNear(x: Int, y: Int, color: Int, tolerance: Int = 24): Boolean {
    val seen = getPixel(x, y)
    return listOf(Color.red(seen) - Color.red(color), Color.green(seen) - Color.green(color), Color.blue(seen) - Color.blue(color))
        .all { kotlin.math.abs(it) <= tolerance }
}
