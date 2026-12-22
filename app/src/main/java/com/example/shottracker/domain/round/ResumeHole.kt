package com.example.shottracker.domain.round

/**
 * The hole to open when an in-progress round is resumed: the first hole without a
 * score after the highest-numbered hole that has one, wrapping past the last hole
 * back to hole 1 (so a back-nine start that has reached hole 18 continues on the
 * front nine). Hole 1 when nothing is scored or everything is.
 *
 * @param scoredHoles hole numbers that already have a score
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
