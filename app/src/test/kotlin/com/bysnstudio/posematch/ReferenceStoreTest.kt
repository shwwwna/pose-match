package com.bysnstudio.posematch

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.bysnstudio.posematch.camera.drawPair
import com.bysnstudio.posematch.overlay.OverlayTransform
import com.bysnstudio.posematch.reference.ReferenceStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferenceStoreTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val store = ReferenceStore(app)
    private var count = 0

    private fun picture(width: Int, height: Int, color: Int, left: Int = color): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) for (x in 0 until width) setPixel(x, y, if (x < width / 2) left else color)
        }

    private fun share(bytes: ByteArray): Uri = Uri.parse("content://other.app/${count++}").also {
        shadowOf(app.contentResolver).registerInputStreamSupplier(it) { ByteArrayInputStream(bytes) }
    }

    private fun share(bitmap: Bitmap, orientation: Int? = null): Uri {
        val file = File(app.cacheDir, "shared.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (orientation != null) ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, "$orientation")
            saveAttributes()
        }
        return share(file.readBytes())
    }

    @Test fun largePicturesAreScaledDown() {
        val copy = store.load(store.import(share(picture(3000, 1500, Color.RED))))!!
        assertEquals(2048 to 1024, copy.width to copy.height)
    }

    @Test fun sidewaysPicturesAreTurnedUpright() {
        // Turned a quarter clockwise, the left half becomes the top half.
        val uri = share(picture(200, 100, Color.BLUE, left = Color.RED), ExifInterface.ORIENTATION_ROTATE_90)
        val copy = store.load(store.import(uri))!!
        assertEquals(100 to 200, copy.width to copy.height)
        assertTrue(Color.red(copy.getPixel(50, 20)) > 200)
        assertTrue(Color.blue(copy.getPixel(50, 180)) > 200)
    }

    @Test fun recentListIsNewestFirstWithoutDuplicates() {
        val red = share(picture(20, 20, Color.RED))
        val a = store.import(red)
        val b = store.import(share(picture(20, 20, Color.BLUE)))
        assertEquals(listOf(b, a), store.list())
        assertEquals(a, store.import(red))
        assertEquals(listOf(a, b), store.list())
    }

    @Test fun oldestAreDroppedPastTheLimit() {
        val ids = (0..ReferenceStore.MAX_COUNT).map { store.import(share(picture(8, 8, Color.rgb(it * 10, 0, 0)))) }
        assertEquals(ids.drop(1).reversed(), store.list())
    }

    @Test fun placeIsRememberedAndRemovedWithTheReference() {
        val id = store.import(share(picture(20, 20, Color.RED)))
        store.setPlace(id, OverlayTransform(x = 0.3f))
        assertEquals(0.3f, store.place(id).x)
        store.delete(id)
        assertNull(store.load(id))
        assertEquals(OverlayTransform(), store.place(id))
    }

    @Test fun unreadableAndPrivateAddressesAreRefused() {
        assertThrows(IOException::class.java) { store.import(share(ByteArray(50))) }
        val own = File(app.filesDir, "private").apply { writeText("x") }
        assertThrows(IOException::class.java) { store.import(Uri.fromFile(own)) }
        assertTrue(store.list().isEmpty())
    }

    @Test fun pairPutsTheAlignedReferenceFirst() {
        val photo = picture(300, 400, Color.BLUE)
        // Moved right by half the frame, a red square covers the right half only.
        val pair = drawPair(photo, picture(100, 100, Color.RED), OverlayTransform(x = 0.5f))
        assertEquals(604 to 400, pair.width to pair.height)
        assertEquals(Color.BLACK, pair.getPixel(75, 200))
        assertEquals(Color.RED, pair.getPixel(225, 200))
        assertEquals(Color.BLUE, pair.getPixel(310, 200))

        val wide = drawPair(picture(400, 300, Color.BLUE), picture(100, 100, Color.RED), OverlayTransform())
        assertEquals(400 to 604, wide.width to wide.height)
        assertNotNull(wide)
    }
}
