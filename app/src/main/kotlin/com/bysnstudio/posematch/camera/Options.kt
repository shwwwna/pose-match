package com.bysnstudio.posematch.camera

import kotlin.math.abs
import kotlin.math.roundToInt

enum class CameraMode { Video, Photo, Pro, Hdr, Night, Portrait }

/** Photo shapes, as short side over long side. */
enum class PhotoShape(val label: String, val ratio: Pair<Int, Int>) {
    Standard("4:3", 3 to 4),
    Wide("16:9", 9 to 16),
    Square("1:1", 1 to 1),
}

enum class FlashSetting { Off, Auto, On, Torch }

enum class TimerSetting(val seconds: Int) { Off(0), Short(3), Long(10) }

enum class VideoSize(val label: String) { FullHd("HD"), UltraHd("4K") }

enum class WhiteBalance { Auto, Daylight, Cloudy, Shade, Bulb, Fluorescent }

/** The next value after this one, going back to the start at the end. */
fun <T> List<T>.after(current: T): T = this[(indexOf(current) + 1) % size]

/** What Pro mode has taken over from the phone. ISO and shutter speed are always set together. */
data class Manual(
    val iso: Int? = null,
    val shutter: Long? = null,
    val whiteBalance: WhiteBalance = WhiteBalance.Auto,
    val focus: Float? = null,
) {
    val setsExposure get() = iso != null && shutter != null
}

/** What this lens lets apps control. Shutter speeds are in nanoseconds, [nearestFocus] in diopters. */
data class ManualLimits(
    val isos: List<Int> = emptyList(),
    val shutters: List<Long> = emptyList(),
    val whiteBalances: List<WhiteBalance> = emptyList(),
    val nearestFocus: Float = 0f,
    val focusInMeters: Boolean = false,
) {
    val canSetExposure get() = isos.size > 1 && shutters.size > 1
    val canSetFocus get() = nearestFocus > 0f
    val any get() = canSetExposure || canSetFocus || whiteBalances.size > 1
}

/** What the phone's own metering is choosing right now. */
data class Metered(val iso: Int = 0, val shutter: Long = 0, val focus: Float = 0f)

data class Zoom(val ratio: Float = 1f, val min: Float = 1f, val max: Float = 1f)

/** Zoom buttons worth showing: the wide lens if there is one, then 1x and closer. */
fun zoomPresets(min: Float, max: Float): List<Float> = buildList {
    if (min < 0.95f) add(min)
    for (preset in listOf(1f, 2f, 3f, 5f)) if (preset in min..max) add(preset)
}

fun zoomLabel(ratio: Float): String {
    val tenths = (ratio * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

private val standardIsos = listOf(
    25, 32, 40, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800,
    1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12800,
)

/** Third-stop speeds: 1/8000 up to one second. Slower than that, the live view stops being usable. */
private val standardShutters = listOf(
    8000, 6400, 5000, 4000, 3200, 2500, 2000, 1600, 1250, 1000, 800, 640, 500, 400, 320, 250, 200, 160,
    125, 100, 80, 60, 50, 40, 30, 25, 20, 15, 13, 10, 8, 6, 5, 4, 3, 2, 1,
).map { NANOS / it }

private const val NANOS = 1_000_000_000L

fun isosWithin(min: Int, max: Int) = standardIsos.filter { it in min..max }

fun shuttersWithin(min: Long, max: Long) = standardShutters.filter { it in min..max }

/** The stop closest to [value] in relative terms, since exposure works in doublings. */
fun List<Long>.nearestTo(value: Long): Long = minBy { stop ->
    if (value <= 0) stop.toDouble() else abs(kotlin.math.ln(stop.toDouble() / value))
}

fun shutterLabel(nanos: Long): String = when {
    nanos <= 0 -> "–"
    nanos >= NANOS -> "${(nanos.toDouble() / NANOS).roundToInt()}s"
    else -> "1/${(NANOS.toDouble() / nanos).roundToInt()}"
}

fun focusLabel(diopters: Float, nearest: Float, inMeters: Boolean): String = when {
    diopters <= 0.01f -> "Far"
    diopters >= nearest - 0.01f -> "Near"
    !inMeters -> "${(100 * diopters / nearest).roundToInt()}%"
    diopters > 1f -> "${(100 / diopters).roundToInt()} cm"
    else -> "${((10 / diopters).roundToInt()) / 10f} m"
}

fun clock(seconds: Long): String = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
