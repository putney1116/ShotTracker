package com.example.shottracker.domain.round

import org.junit.Assert.assertEquals
import com.example.shottracker.domain.model.HoleScore
import org.junit.Test

class ResumeHoleTest {

    private fun holes(vararg ranges: IntRange): Set<Int> = ranges.flatMap { it.toList() }.toSet()

    @Test
    fun `nothing scored resumes on hole 1`() {
        assertEquals(1, resumeHoleNumber(emptySet(), 18))
    }

    @Test
    fun `front nine in progress resumes on the next hole`() {
        assertEquals(6, resumeHoleNumber(holes(1..5), 18))
    }

    @Test
    fun `back nine start resumes after the last scored hole`() {
        assertEquals(15, resumeHoleNumber(holes(10..14), 18))
    }

    @Test
    fun `back nine finished wraps to hole 1`() {
        assertEquals(1, resumeHoleNumber(holes(10..18), 18))
    }

    @Test
    fun `back nine start continues on the front after wrapping`() {
        assertEquals(4, resumeHoleNumber(holes(10..18, 1..3), 18))
    }

    @Test
    fun `a skipped hole is found after wrapping`() {
        assertEquals(6, resumeHoleNumber(holes(1..18) - 6, 18))
    }

    @Test
    fun `everything scored resumes on hole 1`() {
        assertEquals(1, resumeHoleNumber(holes(1..18), 18))
    }

    @Test
    fun `nine hole round fully scored resumes on hole 1`() {
        assertEquals(1, resumeHoleNumber(holes(1..9), 9))
    }

    @Test
    fun `nine hole round in progress resumes on the next hole`() {
        assertEquals(5, resumeHoleNumber(holes(1..4), 9))
    }

    @Test
    fun `only the last hole scored wraps to hole 1`() {
        assertEquals(1, resumeHoleNumber(setOf(18), 18))
    }

    @Test
    fun `hole numbers outside the round are ignored`() {
        assertEquals(4, resumeHoleNumber(setOf(1, 2, 3, 0, 27), 18))
    }

    // --- resumeHoleNumber(holeScores): a hole is finished once it has putts ---

    private fun hole(number: Int, score: Int? = null, putts: Int? = null) =
        HoleScore(roundId = 1, holeNumber = number, par = 4, score = score, putts = putts)

    private fun finished(range: IntRange) = range.map { hole(it, score = 5, putts = 2) }

    private fun untouched(range: IntRange) = range.map { hole(it) }

    @Test
    fun `a hole with shots but no putts yet is still being played`() {
        val holes = finished(1..5) + hole(6, score = 3) + untouched(7..18)
        assertEquals(6, resumeHoleNumber(holes))
    }

    @Test
    fun `a hole with putts is finished, so play resumes on the next one`() {
        val holes = finished(1..6) + untouched(7..18)
        assertEquals(7, resumeHoleNumber(holes))
    }

    @Test
    fun `reopening on the very first hole mid-hole stays on hole 1`() {
        val holes = listOf(hole(1, score = 2, putts = 0)) + untouched(2..18)
        assertEquals(1, resumeHoleNumber(holes))
    }

    @Test
    fun `a back nine start mid-hole after wrapping stays on that hole`() {
        val holes = finished(1..2) + hole(3, score = 1) + untouched(4..9) + finished(10..18)
        assertEquals(3, resumeHoleNumber(holes))
    }

    @Test
    fun `a fully finished round resumes on hole 1`() {
        assertEquals(1, resumeHoleNumber(finished(1..18)))
    }

    @Test
    fun `a nine hole round uses its own hole count`() {
        val holes = finished(1..4) + untouched(5..9)
        assertEquals(5, resumeHoleNumber(holes))
    }

    @Test
    fun `a round with no hole rows resumes on hole 1`() {
        assertEquals(1, resumeHoleNumber(emptyList()))
    }
}
