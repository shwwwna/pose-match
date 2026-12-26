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

    @Test fun undoingARemovalKeepsWhatHappenedSince() {
        val before = three.select("b").record(Shot("1", "a", Placement())).record(Shot("2", "b", Placement()))
        val after = before.remove("b").record(Shot("3", "c", Placement())).place("c", Placement(scale = 2f)).add(listOf(pose("d")))
        val back = after.restore("b", before)
        assertEquals(listOf("a", "b", "c", "d"), back.poses.map { it.id })
        assertEquals(listOf("3", "2", "1"), back.shots.map { it.uri })
        assertEquals(2f, back.pose("c")!!.placement.scale)
        assertEquals("b", back.selectedId)
        assertEquals(back, back.restore("b", before))
        assertEquals("only what was selected is selected again", "d", after.restore("b", before.select("a")).selectedId)
    }

    @Test fun undoWorksOnceEverythingElseIsGoneToo() {
        assertEquals(listOf("c"), three.remove("a").remove("b").remove("c").restore("c", three).poses.map { it.id })
    }

    @Test fun aVideoStandsStillWithinItsLength() {
        val library = Library().add(listOf(Pose("v", "v.mp4", 0.75f, length = 4000), pose("a")))
        assertEquals(1500, library.pause("v", 1500).pose("v")!!.pausedAt)
        assertEquals(3900, library.pause("v", 9000).pose("v")!!.pausedAt)
        assertNull(library.pause("v", 1500).pause("v", null).pose("v")!!.pausedAt)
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
