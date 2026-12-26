package com.bysnstudio.posematch.camera

import android.app.Application
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import android.os.Looper
import android.util.Range
import android.util.Size
import android.util.SizeF
import androidx.activity.ComponentActivity
import androidx.camera.core.ResolutionInfo
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowCameraCharacteristics
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowMediaCodecList
import org.robolectric.shadows.StreamConfigurationMapBuilder

/** What camera hardware calls JPEG (HAL_PIXEL_FORMAT_BLOB). */
private const val HAL_JPEG = 0x21

/** Real CameraX against a made-up phone, to check that the saved picture is framed like the preview. */
@RunWith(RobolectricTestRunner::class)
// Android 11, because the simulated Android 12 and up waits forever for the system's Night and HDR service.
@Config(sdk = [30], qualifiers = "w360dp-h780dp-xxhdpi")
class CameraSessionTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val session = CameraSession(app)
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private fun lens(facing: Int, rotation: Int) = ShadowCameraCharacteristics.newCameraCharacteristics().also { lens ->
        val sizes = listOf(Size(4000, 3000), Size(4000, 2252), Size(3840, 2160), Size(2992, 2992), Size(1920, 1440), Size(1920, 1080), Size(1440, 1080), Size(1280, 720), Size(640, 480))
        val map = StreamConfigurationMapBuilder.newBuilder().apply {
            for (size in sizes) {
                addOutputSize(size)
                addOutputSize(HAL_JPEG, size)
                addOutputSize(ImageFormat.YUV_420_888, size)
                addOutputSize(ImageFormat.PRIVATE, size)
            }
        }.build()
        shadowOf(lens).apply {
            set(CameraCharacteristics.LENS_FACING, facing)
            set(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE, CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME)
            set(CameraCharacteristics.SENSOR_ORIENTATION, rotation)
            set(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL, CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL)
            set(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP, map)
            set(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE, Rect(0, 0, 4000, 3000))
            set(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE, Size(4000, 3000))
            set(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE, SizeF(8f, 6f))
            set(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS, floatArrayOf(5f))
            set(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES, intArrayOf(
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE, CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR))
            set(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE, Range(50, 3200))
            set(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE, Range(60_000L, 100_000_000L))
            set(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES, intArrayOf(CameraMetadata.CONTROL_AWB_MODE_AUTO, CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT))
            set(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE, 10f)
            set(CameraCharacteristics.FLASH_INFO_AVAILABLE, facing == CameraMetadata.LENS_FACING_BACK)
        }
    }

    @Before fun likeAPhone() {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 3840, 2160)
        val encoder = MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(format).setIsEncoder(true)
            .setProfileLevels(arrayOf(CodecProfileLevel().apply { profile = CodecProfileLevel.AVCProfileHigh; level = CodecProfileLevel.AVCLevel52 }))
            .setColorFormats(intArrayOf(CodecCapabilities.COLOR_FormatSurface)).build()
        ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName("test.avc").setIsEncoder(true).setCapabilities(encoder).build())
        val manager = shadowOf(app.getSystemService(CameraManager::class.java))
        manager.addCamera("0", lens(CameraMetadata.LENS_FACING_BACK, 90))
        manager.addCamera("1", lens(CameraMetadata.LENS_FACING_FRONT, 270))
        shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA)
        shadowOf(app.packageManager).setSystemFeature("android.hardware.camera", true)
        shadowOf(app.packageManager).setSystemFeature("android.hardware.camera.front", true)
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done()) {
            val log = { ShadowLog.getLogsForTag("PoseMatchCamera").joinToString { "${it.msg} ${it.throwable?.stackTraceToString()?.take(1500)}" } }
            if (System.nanoTime() > end || session.problem != null) throw AssertionError("no $what, problem ${session.problem}: ${log().takeLast(1500)}")
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun <T> running(setup: Setup, display: Int = 0, check: () -> T): T {
        var ready = false
        val job: Job = activity.lifecycleScope.launch { session.run(activity, setup, display) { ready = true } }
        var crash: Throwable? = null
        job.invokeOnCompletion { crash = it }
        waitFor("$setup") { crash?.let { throw AssertionError("$setup crashed", it) }; ready }
        try {
            return check()
        } finally {
            job.cancel()
            waitFor("the camera to stop") { job.isCompleted }
        }
    }

    /** The part of the sensor's full view that a stream shows, as fractions, taking its own cropping into account. */
    private fun view(info: ResolutionInfo): List<Float> {
        val streamAspect = info.resolution.width.toFloat() / info.resolution.height
        val sensorAspect = 4f / 3f
        val height = if (streamAspect > sensorAspect) sensorAspect / streamAspect else 1f
        val width = if (streamAspect < sensorAspect) streamAspect / sensorAspect else 1f
        val crop = info.cropRect
        return listOf(
            (1 - width) / 2 + width * crop.left / info.resolution.width, (1 - height) / 2 + height * crop.top / info.resolution.height,
            (1 - width) / 2 + width * crop.right / info.resolution.width, (1 - height) / 2 + height * crop.bottom / info.resolution.height,
        )
    }

    @Test fun savedPictureShowsWhatThePreviewShowed() {
        val setups = listOf(false, true).flatMap { front ->
            PhotoShape.entries.flatMap { shape -> listOf(CameraMode.Photo, CameraMode.Pro).map { Setup(it, front, shape) } } +
                // Front video is missing: mirroring it needs OpenGL, which tests don't have. Check that one on a phone.
                if (front) emptyList() else VideoSize.entries.map { Setup(CameraMode.Video, videoSize = it) }
        }
        for (setup in setups) running(setup) {
            val seen = session.seenInfo!!
            val saved = session.savedInfo!!
            println("$setup: preview ${seen.resolution} ${seen.cropRect}, saved ${saved.resolution} ${saved.cropRect}")
            val (short, long) = if (setup.mode == CameraMode.Video) 9 to 16 else setup.shape.ratio
            assertEquals("$setup frame", short.toFloat() / long, session.frameAspect, 0.01f)
            view(seen).zip(view(saved)).forEach { (a, b) -> assertEquals("$setup: $seen but saved $saved", a, b, 0.01f) }
        }
    }

    @Test fun turningThePhoneTurnsThePhotoButKeepsItsFraming() = running(Setup()) {
        val framing = view(session.savedInfo!!)
        // The sensor sits sideways, so an upright phone needs a quarter turn and a phone held on its left side needs none.
        for ((held, turn) in listOf(0 to 90, 90 to 0, 180 to 270, 270 to 180)) {
            session.held = held
            assertEquals("held $held", turn, session.savedInfo!!.rotationDegrees)
            assertEquals(framing, view(session.savedInfo!!))
        }
    }

    @Test fun photosUseTheFullSensor() = running(Setup()) {
        assertEquals(Size(4000, 3000), session.savedInfo!!.resolution)
        assertEquals(Rect(0, 0, 4000, 3000), session.savedInfo!!.cropRect)
    }

    @Test fun aRotatedTabletGetsAWideFrame() {
        running(Setup(), display = 90) { assertEquals(4 / 3f, session.frameAspect, 0.01f) }
        running(Setup()) {
            session.displayRotated(270)
            assertEquals(4 / 3f, session.frameAspect, 0.01f)
        }
    }

    @Test fun offersWhatTheHardwareHas() = running(Setup()) {
        assertEquals(listOf(CameraMode.Video, CameraMode.Photo, CameraMode.Pro), session.modes)
        assertTrue(session.hasBothSides)
        assertTrue(session.hasFlash)
        assertEquals(50, session.limits.isos.first())
        assertEquals(listOf(WhiteBalance.Auto, WhiteBalance.Daylight), session.limits.whiteBalances)
        assertNull(session.problem)
    }

    @Test fun leavesWhenALensLacksTheMode() {
        val job = activity.lifecycleScope.launch { session.run(activity, Setup(CameraMode.Night), 0) { throw AssertionError("Night isn't offered here") } }
        waitFor("run to give up") { job.isCompleted }
        assertTrue(CameraMode.Night !in session.modes)
    }

    @Test(timeout = 20_000) @Config(sdk = [35])
    fun startsWithoutWaitingForTheExtraModes() {
        val start = System.nanoTime()
        activity.lifecycleScope.launch { session.run(activity, Setup(), 0) { assertEquals(listOf(CameraMode.Video, CameraMode.Photo, CameraMode.Pro), session.modes) } }
        waitFor("the camera") { session.seenInfo != null }
        assertTrue(System.nanoTime() - start < 5_000_000_000)
    }
}
