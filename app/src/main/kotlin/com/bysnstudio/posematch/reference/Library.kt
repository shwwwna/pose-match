package com.bysnstudio.posematch.reference

import com.bysnstudio.posematch.overlay.Placement

/** A reference photo. [file] is its name inside the app's own storage and [aspect] is width over height. */
data class Pose(
    val id: String,
    val file: String,
    val aspect: Float,
    val placement: Placement = Placement(),
)

/** A photo taken with a pose, with the overlay's position at that moment so the two can be compared. */
data class Shot(val uri: String, val poseId: String, val placement: Placement)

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

    fun place(id: String, placement: Placement) =
        copy(poses = poses.map { if (it.id == id) it.copy(placement = placement) else it })

    fun record(shot: Shot) =
        if (pose(shot.poseId) == null) this else copy(shots = (listOf(shot) + shots).take(MAX_SHOTS))

    fun forgetShot(uri: String) = copy(shots = shots.filterNot { it.uri == uri })

    companion object {
        const val DEFAULT_OPACITY = 0.4f
        const val MAX_SHOTS = 300
    }
}
