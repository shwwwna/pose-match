package com.bysnstudio.posematch.reference

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferenceStoreTest {
    @Test fun scalesTheLongSideDownButNeverUp() {
        assertEquals(2048 to 1536, referenceSize(4000, 3000))
        assertEquals(1536 to 2048, referenceSize(3000, 4000))
        assertEquals(800 to 600, referenceSize(800, 600))
    }

    @Test fun keepsAScaledCopy() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val original = File(context.cacheDir, "big.png")
        original.outputStream().use {
            Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val store = ReferenceStore(context)
        store.import(ImageDecoder.createSource(original))
        original.delete()

        val kept = store.load()
        assertNotNull(kept)
        assertEquals(2048, kept!!.width)
        assertEquals(1024, kept.height)
    }
}
