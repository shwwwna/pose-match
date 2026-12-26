package com.bysnstudio.posematch.reference

import com.bysnstudio.posematch.overlay.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryTest {
    private fun pose(id: String) = Pose(id, "$id.jpg", 0.75f)
    private val three = Library().add(listOf(pose("a"), pose("b"), pose("c")))

    @Test fun addingSelectsTheFirstNewPose() {
        assertEquals("a", three.selectedId)
        val more = three.add(listOf(pose("d"), pose("e")))
        assertEquals(listOf("a", "b", "c", "d", "e"), more.poses.map { it.id })
        assertEquals("d", more.selectedId)
        assertEquals(more, more.add(emptyList()))
    }

    @Test fun removingTheSelectedPoseMovesToItsNeighbor() {
        assertEquals("c", three.select("b").remove("b").selectedId)
        assertEquals("b", three.select("c").remove("c").selectedId)
        assertEquals("a", three.remove("b").selectedId)
        assertNull(Library().add(listOf(pose("a"))).remove("a").selectedId)
    }

    @Test fun eachPoseKeepsItsOwnPosition() {
        val moved = three.place("b", Placement(scale = 2f))
        assertEquals(1f, moved.select("a").selected!!.placement.scale)
        assertEquals(2f, moved.select("b").selected!!.placement.scale)
    }

    @Test fun shotsAreNewestFirstAndFollowTheirPose() {
        val shot = three.record(Shot("1", "a", Placement())).record(Shot("2", "b", Placement()))
        assertEquals(listOf("2", "1"), shot.shots.map { it.uri })
        assertEquals(setOf("a", "b"), shot.finished)
        assertEquals(setOf("b"), shot.remove("a").finished)
        assertEquals(setOf("a"), shot.forgetShot("2").finished)
        assertEquals(shot, shot.record(Shot("3", "gone", Placement())))
    }
}
