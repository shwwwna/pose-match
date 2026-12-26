package com.bysnstudio.posematch.reference

import com.bysnstudio.posematch.overlay.Placement

/**
 * A reference photo or video. [file] is its name inside the app's own storage and [aspect] is width over height.
 *
 * Times are in milliseconds. [length] is 0 for a photo. [pausedAt] is where a video stands still, or null while it plays.
 */
data class Pose(
    val id: String,
    val file: String,
    val aspect: Float,
    val placement: Placement = Placement(),
    val length: Int = 0,
    val pausedAt: Int? = null,
) {
    val isVideo get() = length > 0

    /** The latest moment to ask for. Right at the end there may be no picture left. */
    val lastTime get() = (length - 100).coerceAtLeast(0)
}

/**
 * A photo taken with a pose, with the overlay's position at that moment so the two can be compared.
 * [time] is where a video pose was, in milliseconds.
 */
data class Shot(val uri: String, val poseId: String, val placement: Placement, val time: Int = 0)

/** Everything the app remembers. Poses keep the order they were added in; shots are newest first. */
data class Library(
    val poses: List<Pose> = emptyList(),
    val shots: List<Shot> = emptyList(),
    val selectedId: String? = null,
    val opacity: Float = DEFAULT_OPACITY,
    val lines: Boolean = false,
) {
    val selected get() = poses.find { it.id == selectedId }
    val finished: Set<String> get() = shots.mapTo(mutableSetOf()) { it.poseId }

    fun pose(id: String) = poses.find { it.id == id }

    fun select(id: String) = if (pose(id) == null) this else copy(selectedId = id)

    /** Adds to the end and selects the first new pose, so a set picked in order starts at its beginning. */
    fun add(new: List<Pose>) =
        if (new.isEmpty()) this else append(new).copy(selectedId = new.first().id)

    fun append(new: List<Pose>) = copy(poses = poses + new)

    /** Removes a pose and its comparisons. The photos themselves stay in the gallery. */
    fun remove(id: String): Library {
        val index = poses.indexOfFirst { it.id == id }
        if (index < 0) return this
        val left = poses.filterNot { it.id == id }
        return copy(
            poses = left,
            shots = shots.filterNot { it.poseId == id },
            selectedId = if (selectedId == id) left.getOrNull(index.coerceAtMost(left.lastIndex))?.id else selectedId,
        )
    }

    /** Takes back a removal, but keeps what happened since. [before] is how things were just before it. */
    fun restore(id: String, before: Library): Library {
        val pose = before.pose(id)
        if (pose == null || pose(id) != null) return this
        val index = before.poses.indexOf(pose).coerceAtMost(poses.size)
        return copy(
            poses = poses.take(index) + pose + poses.drop(index),
            shots = shots.filterNot { it in before.shots } + before.shots.filter { it.poseId == id || it in shots },
            selectedId = if (before.selectedId == id) id else selectedId,
        )
    }

    fun place(id: String, placement: Placement) = edit(id) { it.copy(placement = placement) }

    /** Makes a video pose stand still at [time], or play when that is null. */
    fun pause(id: String, time: Int?) = edit(id) { it.copy(pausedAt = time?.coerceIn(0, it.lastTime)) }

    private fun edit(id: String, change: (Pose) -> Pose) = copy(poses = poses.map { if (it.id == id) change(it) else it })

    fun record(shot: Shot) =
        if (pose(shot.poseId) == null) this else copy(shots = (listOf(shot) + shots).take(MAX_SHOTS))

    fun forgetShot(uri: String) = copy(shots = shots.filterNot { it.uri == uri })

    companion object {
        const val DEFAULT_OPACITY = 0.4f
        const val MAX_SHOTS = 300
    }
}
