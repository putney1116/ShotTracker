package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId

class OffSeasonTest {

    private val zone = ZoneId.of("America/Chicago")
    private val winter = OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31))

    private fun roundOn(date: LocalDate, countsForHandicap: Boolean? = null) = Round(
        id = 1,
        courseName = "Test",
        startTime = date.atTime(10, 0).atZone(zone).toInstant(),
        status = RoundStatus.COMPLETED,
        countsForHandicap = countsForHandicap,
    )

    // --- contains: range wrapping the new year ---

    @Test
    fun `wrapping season includes both end days`() {
        assertTrue(winter.contains(LocalDate.of(2026, 11, 15)))
        assertTrue(winter.contains(LocalDate.of(2027, 3, 31)))
    }

    @Test
    fun `wrapping season includes the days around new year`() {
        assertTrue(winter.contains(LocalDate.of(2026, 12, 31)))
        assertTrue(winter.contains(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `wrapping season excludes the days just outside and midsummer`() {
        assertFalse(winter.contains(LocalDate.of(2026, 11, 14)))
        assertFalse(winter.contains(LocalDate.of(2027, 4, 1)))
        assertFalse(winter.contains(LocalDate.of(2026, 7, 4)))
    }

    // --- contains: range inside one year ---

    @Test
    fun `non-wrapping season includes only its own days`() {
        val summer = OffSeason(MonthDay.of(6, 1), MonthDay.of(8, 31))
        assertTrue(summer.contains(LocalDate.of(2026, 6, 1)))
        assertTrue(summer.contains(LocalDate.of(2026, 8, 31)))
        assertFalse(summer.contains(LocalDate.of(2026, 5, 31)))
        assertFalse(summer.contains(LocalDate.of(2026, 9, 1)))
        assertFalse(summer.contains(LocalDate.of(2026, 12, 25)))
    }

    @Test
    fun `single day season contains just that day`() {
        val oneDay = OffSeason(MonthDay.of(2, 1), MonthDay.of(2, 1))
        assertTrue(oneDay.contains(LocalDate.of(2026, 2, 1)))
        assertFalse(oneDay.contains(LocalDate.of(2026, 2, 2)))
    }

    @Test
    fun `label reads as month and day with an en dash`() {
        assertEquals("Nov 15 – Mar 31", winter.label)
    }

    @Test
    fun `default season is Nov 15 to Mar 31`() {
        assertEquals(winter, OffSeason.DEFAULT)
    }

    // --- outside: the off-season is whatever the active season leaves ---

    @Test
    fun `outside an Apr 1 to Nov 14 active season is Nov 15 to Mar 31`() {
        assertEquals(winter, OffSeason.outside(MonthDay.of(4, 1), MonthDay.of(11, 14)))
    }

    @Test
    fun `outside a Mar 1 to Dec 31 active season is Jan 1 to Feb 29`() {
        assertEquals(
            OffSeason(MonthDay.of(1, 1), MonthDay.of(2, 29)),
            OffSeason.outside(MonthDay.of(3, 1), MonthDay.of(12, 31))
        )
    }

    @Test
    fun `a season ending on Feb 29 is labelled end of Feb`() {
        assertEquals("Jan 1 – end of Feb", OffSeason(MonthDay.of(1, 1), MonthDay.of(2, 29)).label)
    }

    @Test
    fun `a season ending on Feb 29 covers Feb 28 and Feb 29 but not Mar 1`() {
        val untilEndOfFeb = OffSeason(MonthDay.of(11, 15), MonthDay.of(2, 29))
        assertTrue(untilEndOfFeb.contains(LocalDate.of(2027, 2, 28)))
        assertTrue(untilEndOfFeb.contains(LocalDate.of(2028, 2, 29)))
        assertFalse(untilEndOfFeb.contains(LocalDate.of(2027, 3, 1)))
        assertFalse(untilEndOfFeb.contains(LocalDate.of(2028, 3, 1)))
    }

    // --- notCountedReason ---

    @Test
    fun `a round inside the off-season does not count`() {
        assertEquals(
            NotCountedReason.OFF_SEASON,
            roundOn(LocalDate.of(2027, 1, 10)).notCountedReason(winter, zone)
        )
    }

    @Test
    fun `an off-season round switched on counts`() {
        assertNull(roundOn(LocalDate.of(2027, 1, 10), countsForHandicap = true).notCountedReason(winter, zone))
    }

    @Test
    fun `an in-season round switched off does not count`() {
        assertEquals(
            NotCountedReason.MANUAL,
            roundOn(LocalDate.of(2026, 7, 4), countsForHandicap = false).notCountedReason(winter, zone)
        )
    }

    @Test
    fun `with no off-season set every round counts`() {
        assertNull(roundOn(LocalDate.of(2027, 1, 10)).notCountedReason(null, zone))
    }

    @Test
    fun `the round's local date decides, not the UTC date`() {
        // 04:30 UTC on Nov 15 is 22:30 on Nov 14 in Chicago: the day before the season starts.
        val round = Round(
            id = 1,
            courseName = "Test",
            startTime = Instant.parse("2026-11-15T04:30:00Z"),
            status = RoundStatus.COMPLETED,
        )
        assertNull(round.notCountedReason(winter, zone))
    }

    // --- handicapOverrideFor: what the per-round switch stores ---

    @Test
    fun `switching an in-season round off stores an explicit no`() {
        assertEquals(false, roundOn(LocalDate.of(2026, 7, 4)).handicapOverrideFor(false, winter, zone))
    }

    @Test
    fun `switching an off-season round on stores an explicit yes`() {
        assertEquals(true, roundOn(LocalDate.of(2027, 1, 10)).handicapOverrideFor(true, winter, zone))
    }

    @Test
    fun `switching back to what the dates give clears the override`() {
        val summerSwitchedOff = roundOn(LocalDate.of(2026, 7, 4), countsForHandicap = false)
        assertNull(summerSwitchedOff.handicapOverrideFor(true, winter, zone))

        val winterSwitchedOn = roundOn(LocalDate.of(2027, 1, 10), countsForHandicap = true)
        assertNull(winterSwitchedOn.handicapOverrideFor(false, winter, zone))
    }

    @Test
    fun `with no off-season set switching a round off still stores a no`() {
        assertEquals(false, roundOn(LocalDate.of(2027, 1, 10)).handicapOverrideFor(false, null, zone))
    }
}
