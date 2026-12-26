package com.bysnstudio.posematch.reference

import android.app.Application
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.bysnstudio.posematch.FakeGallery
import com.bysnstudio.posematch.FakeVideoReader
import com.bysnstudio.posematch.figures
import com.bysnstudio.posematch.isNear
import com.bysnstudio.posematch.overlay.Placement
import com.bysnstudio.posematch.plain
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], shadows = [FakeVideoReader::class])
class PoseStoreTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val store = PoseStore(app)

    @Before fun startGallery() = FakeGallery.start()

    @Test fun remembersEverythingAfterARestart() = runBlocking {
        val pose = store.import(FakeGallery.add(app, "a.jpg", plain(300, 400, Color.RED)))!!
        val library = Library(opacity = 0.65f, lines = true).add(listOf(pose))
            .place(pose.id, Placement(0.1f, -0.2f, 1.5f, 12f, true))
            .record(Shot("content://photo/1", pose.id, Placement(scale = 2f)))
        store.save(library)
        assertEquals(library, PoseStore(app).load())
    }

    @Test fun startsEmpty() = runBlocking { assertEquals(Library(), store.load()) }

    @Test fun shrinksLargePhotos() = runBlocking {
        val pose = store.import(FakeGallery.add(app, "big.jpg", plain(4000, 3000, Color.GREEN)))!!
        val picture = store.picture(pose, 9999)!!
        assertEquals(2048, picture.width)
        assertEquals(1536, picture.height)
        assertEquals(4 / 3f, pose.aspect, 0.01f)
    }

    @Test fun turnsSidewaysPhotosUpright() = runBlocking {
        // Orientation 6: the camera was held upright but wrote the pixels lying on their side.
        val pose = store.import(FakeGallery.add(app, "sideways.jpg", plain(400, 300, Color.BLUE), exifOrientation = 6))!!
        assertEquals(0.75f, pose.aspect, 0.01f)
    }

    @Test fun keepsCutoutsSeeThrough() = runBlocking {
        val pose = store.import(FakeGallery.add(app, "cutout.png", plain(200, 200, Color.TRANSPARENT).apply { setPixel(5, 5, Color.RED) }))!!
        assertEquals(0, Color.alpha(store.picture(pose, 9999)!!.getPixel(100, 100)))
    }

    @Test fun skipsWhatItCannotRead() = runBlocking {
        assertNull(store.import(Uri.parse("content://test.gallery/missing.jpg")))
        val secret = File(app.filesDir, "library.json").apply { writeText("{}") }
        assertNull("a shared file path must not reach private files", store.import(Uri.fromFile(secret)))
    }

    @Test fun removedPosesAreDeletedAtTheNextStart() = runBlocking {
        val kept = store.import(FakeGallery.add(app, "a.jpg", plain(30, 40, Color.RED)))!!
        val gone = store.import(FakeGallery.add(app, "b.jpg", plain(30, 40, Color.RED)))!!
        val file = File(app.filesDir, "poses/${gone.file}")
        store.save(Library().add(listOf(kept)))
        assertTrue("still there, so removing can be undone", file.exists())
        store.load()
        assertFalse(file.exists())
        assertTrue(File(app.filesDir, "poses/${kept.file}").exists())
    }

    @Test fun aDamagedListKeepsThePictures() = runBlocking {
        val pose = store.import(FakeGallery.add(app, "a.jpg", plain(300, 400, Color.RED)))!!
        File(app.filesDir, "library.json").writeText("{ not json")
        assertEquals(listOf(pose), store.load().poses)
        assertTrue(File(app.filesDir, "poses/${pose.file}").exists())
    }

    @Test fun aDeletedPhotoIsReportedMissing() = runBlocking {
        val uri = FakeGallery.add(app, "photo.jpg", plain(30, 40, Color.RED)).toString()
        assertNotNull(store.photo(uri, 100))
        FakeGallery.delete(app, "photo.jpg")
        assertNull(store.photo(uri, 200))
    }

    @Test fun takesInAVideoTheRightWayUp() = runBlocking {
        val pose = store.import(FakeGallery.addVideo(app, "dance.mp4", 1200, 900, turn = 90, length = 4000))!!
        assertTrue(pose.isVideo)
        assertEquals(4000, pose.length)
        assertEquals(0.75f, pose.aspect, 0.001f)
        assertTrue(store.file(pose).exists())
        assertEquals(4 / 3f, store.import(FakeGallery.addVideo(app, "wide.mp4", turn = 180))!!.aspect, 0.001f)
    }

    @Test fun readsTheMomentAskedFor() = runBlocking {
        val pose = store.import(FakeGallery.addVideo(app, "dance.mp4"))!!
        for (second in 0..3) {
            val sky = figures[second].draw(30, 40).getPixel(0, 0)
            assertTrue(store.picture(pose, 400, second * 1000 + 500)!!.isNear(2, 2, sky))
        }
        assertNotNull("the very end has no frame of its own", store.picture(pose, 400, 4000))
        assertEquals(400, store.picture(pose, 400)!!.height)
    }

    @Test fun remembersWhereAVideoStoodStill() = runBlocking {
        val pose = store.import(FakeGallery.addVideo(app, "dance.mp4"))!!
        val library = Library().add(listOf(pose)).pause(pose.id, 2500).record(Shot("content://photo/1", pose.id, Placement(), 1200))
        store.save(library)
        assertEquals(library, PoseStore(app).load())
        assertNull(library.pause(pose.id, null).toJson().toLibrary().selected!!.pausedAt)
    }

    @Test fun leavesNothingBehindFromAVideoItCannotPlay() = runBlocking {
        val broken = FakeGallery.addVideo(app, "broken.mp4")
        File(app.cacheDir, "gallery/broken.mp4").writeText("noise")
        assertNull(store.import(broken))
        assertEquals(0, File(app.filesDir, "poses").listFiles().orEmpty().size)
    }

    @Test fun readsListsFromBeforeThereWereVideos() {
        val at = """{"x":0,"y":0,"scale":1,"rotation":0,"flipped":false}"""
        val old = """{"selected":"a","opacity":0.4,"lines":false,"poses":[{"id":"a","file":"a.jpg","aspect":0.75,"at":$at}],""" +
            """"shots":[{"uri":"content://photo/1","pose":"a","at":$at}]}"""
        assertEquals(Library().add(listOf(Pose("a", "a.jpg", 0.75f))).record(Shot("content://photo/1", "a", Placement())), old.toLibrary())
    }

    @Test fun aDamagedListKeepsTheVideosToo() = runBlocking {
        val pose = store.import(FakeGallery.addVideo(app, "dance.mp4"))!!
        File(app.filesDir, "library.json").writeText("{ not json")
        assertEquals(listOf(pose), store.load().poses)
    }

    @Test fun exportPutsThePoseWhereTheOverlayHadIt() {
        val reference = plain(300, 400, Color.WHITE)
        for (x in 0..29) for (y in 0..39) reference.setPixel(x, y, Color.RED) // its top left corner
        val photo = plain(600, 800, Color.BLUE)

        val plain = pairPicture(reference, Placement(), photo)
        assertEquals(1216, plain.width)
        assertTrue(plain.isNear(10, 10, Color.RED))
        assertTrue(plain.isNear(300, 400, Color.WHITE))
        assertTrue(plain.isNear(616 + 300, 400, Color.BLUE))

        assertTrue(pairPicture(reference, Placement(flipped = true), photo).isNear(589, 10, Color.RED))
        assertTrue(pairPicture(reference, Placement(rotation = 180f), photo).isNear(589, 789, Color.RED))
        // Half size and moved right by a quarter of the short side: the corner lands at 300 + 150 - 150, 400 - 200.
        assertTrue(pairPicture(reference, Placement(x = 0.25f, scale = 0.5f), photo).isNear(305, 205, Color.RED))
        assertTrue(pairPicture(reference, Placement(x = 0.25f, scale = 0.5f), photo).isNear(290, 205, Color.BLACK))
    }

    @Test fun exportStacksWidePhotos() {
        val pair = pairPicture(plain(300, 400, Color.WHITE), Placement(), plain(800, 600, Color.BLUE))
        assertEquals(800, pair.width)
        assertEquals(1216, pair.height)
        assertTrue(pair.isNear(400, 616 + 300, Color.BLUE))
    }
}
