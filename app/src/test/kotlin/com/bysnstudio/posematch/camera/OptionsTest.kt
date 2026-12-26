package com.bysnstudio.posematch.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptionsTest {
    @Test fun zoomButtonsMatchTheLenses() {
        assertEquals(listOf(0.6f, 1f, 2f, 3f, 5f), zoomPresets(0.6f, 10f))
        assertEquals(listOf(1f, 2f, 3f), zoomPresets(1f, 4f))
        assertEquals(listOf(1f), zoomPresets(1f, 1f))
        assertEquals("0.6", zoomLabel(0.6f))
        assertEquals("1", zoomLabel(1.02f))
        assertEquals("2.5", zoomLabel(2.47f))
    }

    @Test fun shutterSpeedsReadLikeACamera() {
        val speeds = shuttersWithin(100_000L, 200_000_000L)
        assertEquals("1/8000", shutterLabel(speeds.first()))
        assertEquals("1/5", shutterLabel(speeds.last()))
        assertEquals("1s", shutterLabel(1_000_000_000L))
        assertEquals("1/125", shutterLabel(speeds.nearestTo(8_300_000L)))
        assertTrue(speeds.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun isoStaysInsideTheSensorRange() {
        assertEquals(50, isosWithin(50, 3200).first())
        assertEquals(3200, isosWithin(50, 3200).last())
    }

    @Test fun focusReadsAsDistanceOnlyWhenThePhoneIsCalibrated() {
        assertEquals("Far", focusLabel(0f, 10f, true))
        assertEquals("Near", focusLabel(10f, 10f, true))
        assertEquals("50 cm", focusLabel(2f, 10f, true))
        assertEquals("2.0 m", focusLabel(0.5f, 10f, true))
        assertEquals("20%", focusLabel(2f, 10f, false))
    }

    @Test fun settingsCycle() {
        assertEquals(TimerSetting.Short, TimerSetting.entries.after(TimerSetting.Off))
        assertEquals(TimerSetting.Off, TimerSetting.entries.after(TimerSetting.Long))
    }

    @Test fun clockPadsSeconds() = assertEquals("1:05", clock(65))
}
