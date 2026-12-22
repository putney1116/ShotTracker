package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId

class HandicapEvaluationTest {

    private val zone = ZoneId.of("America/Chicago")
    private val winter = OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31))

    /** Rating 72.0 / slope 113 makes a round's differential simply score − 72. */
    private val teeRatings = mapOf(1L to TeeRating(rating = 72.0, slope = 113))

    private fun round(
        id: Long,
        date: LocalDate,
        score: Int? = 90,
        teeId: Long? = 1L,
        countsForHandicap: Boolean? = null,
    ) = Round(
        id = id,
        teeId = teeId,
        courseName = "Test",
        startTime = date.atTime(10, 0).atZone(zone).toInstant(),
        status = RoundStatus.COMPLETED,
        totalScore = score,
        countsForHandicap = countsForHandicap,
    )

    private val july = LocalDate.of(2026, 7, 31)
    private val january = LocalDate.of(2027, 1, 31)

    @Test
    fun `differential applies adjustment, rating, pcc and slope`() {
        assertEquals(
            (90 - 2 - 71.5 - 1) * 113.0 / 125,
            HandicapCalculator.differential(totalScore = 90, totalAdjustment = 2, rating = 71.5, slope = 125, pcc = 1),
            1e-9
        )
    }

    @Test
    fun `with the setting off the result matches the plain index calculation`() {
        // Most recent first, as the DAO returns them. Some of these are winter dates.
        val rounds = (1..20).map { i -> round(i.toLong(), january.minusDays(i * 10L), score = 80 + i) }
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, offSeason = null, zone = zone)

        val expected = HandicapCalculator.computeIndex(rounds, rounds.associate { it.id to (it.totalScore!! - 72.0) })
        assertEquals(expected, evaluation.result)
        assertTrue(evaluation.notCounted.isEmpty())
        assertEquals(20, evaluation.eligibleRoundCount)
    }

    @Test
    fun `off-season rounds do not use up slots in the 20 round window`() {
        val offSeasonRounds = (1..5).map { i -> round(i.toLong(), january.minusDays(i.toLong())) }
        val summerRounds = (6..25).map { i -> round(i.toLong(), july.minusDays(i.toLong())) }
        val evaluation = HandicapCalculator.evaluate(offSeasonRounds + summerRounds, teeRatings, winter, zone)

        assertEquals((1L..5L).associateWith { NotCountedReason.OFF_SEASON }, evaluation.notCounted)
        assertEquals((6L..25L).toSet(), evaluation.windowRoundIds)
        assertEquals(20, evaluation.eligibleRoundCount)
        // Still shown in history with a differential, just not counted.
        assertEquals(18.0, evaluation.differentialsById.getValue(1L), 1e-9)
    }

    @Test
    fun `an off-season round does not lower the index`() {
        val rounds = listOf(
            round(1, january, score = 75),          // best score, but off-season
            round(2, july, score = 80),
            round(3, july.minusDays(1), score = 85),
            round(4, july.minusDays(2), score = 90),
        )
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, winter, zone)
        // Three counting rounds: lowest differential (8.0) minus 2.0.
        assertEquals(6.0, evaluation.result!!.index, 1e-9)
        assertFalse(1L in evaluation.result!!.countedRoundIds)
    }

    @Test
    fun `switching a round off removes it from the calculation`() {
        val rounds = listOf(
            round(1, july, score = 80, countsForHandicap = false),
            round(2, july.minusDays(1), score = 85),
            round(3, july.minusDays(2), score = 90),
        )
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, winter, zone)
        assertNull(evaluation.result)
        assertEquals(2, evaluation.eligibleRoundCount)
        assertEquals(NotCountedReason.MANUAL, evaluation.notCounted[1L])
    }

    @Test
    fun `an off-season round switched on is counted`() {
        val rounds = listOf(
            round(1, january, score = 80, countsForHandicap = true),
            round(2, july, score = 85),
            round(3, july.minusDays(1), score = 90),
        )
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, winter, zone)
        assertTrue(1L in evaluation.windowRoundIds)
        assertTrue(evaluation.notCounted.isEmpty())
        assertEquals(6.0, evaluation.result!!.index, 1e-9)
    }

    @Test
    fun `rounds without a score or a rated tee have no differential and are outside the window`() {
        val rounds = listOf(
            round(1, july, score = null),
            round(2, july.minusDays(1), teeId = null),
            round(3, july.minusDays(2), teeId = 99L), // tee with no rating
            round(4, july.minusDays(3)),
        )
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, winter, zone)
        assertEquals(setOf(4L), evaluation.differentialsById.keys)
        assertEquals(setOf(4L), evaluation.windowRoundIds)
        assertEquals(1, evaluation.eligibleRoundCount)
    }

    @Test
    fun `an unrated off-season round is still reported as not counted`() {
        val rounds = listOf(round(1, january, teeId = null))
        val evaluation = HandicapCalculator.evaluate(rounds, teeRatings, winter, zone)
        assertEquals(NotCountedReason.OFF_SEASON, evaluation.notCounted[1L])
    }
}
