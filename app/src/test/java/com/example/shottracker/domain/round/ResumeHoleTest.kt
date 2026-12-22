package com.example.shottracker.domain.round

import org.junit.Assert.assertEquals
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
}
