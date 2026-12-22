package com.example.shottracker.domain.round

import com.example.shottracker.domain.model.HoleScore

/**
 * The hole to open when an in-progress round is resumed: the first hole without a
 * score after the highest-numbered hole that has one, wrapping past the last hole
 * back to hole 1 (so a back-nine start that has reached hole 18 continues on the
 * front nine). Hole 1 when nothing is scored or everything is.
 *
 * @param scoredHoles hole numbers that are finished
 * @param holeCount number of holes in the round (9 or 18)
 */
fun resumeHoleNumber(scoredHoles: Set<Int>, holeCount: Int): Int {
    val scored = scoredHoles.filterTo(mutableSetOf()) { it in 1..holeCount }
    val last = scored.maxOrNull() ?: return 1
    for (offset in 1..holeCount) {
        val hole = (last - 1 + offset) % holeCount + 1
        if (hole !in scored) return hole
    }
    return 1
}

/**
 * The hole to open for a round with these hole rows (one per hole of the round).
 *
 * A hole counts as finished once it has putts. The score alone is not enough: it is
 * saved from the first shot tapped, so a hole with shots but no putts is still being
 * played and reopening the round mid-hole must stay on it.
 */
fun resumeHoleNumber(holeScores: List<HoleScore>): Int = resumeHoleNumber(
    scoredHoles = holeScores
        .filter { it.score != null && (it.putts ?: 0) > 0 }
        .map { it.holeNumber }
        .toSet(),
    holeCount = holeScores.maxOfOrNull { it.holeNumber } ?: 18
)
