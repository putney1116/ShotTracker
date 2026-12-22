package com.example.shottracker.feature.history

import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RoundFilterTest {

    private val zone = ZoneId.of("America/Chicago")
    private val today = LocalDate.of(2026, 12, 21)

    private fun roundOn(
        date: LocalDate,
        courseName: String = "Pine Hills",
        teeId: Long? = 1L,
    ) = Round(
        id = 1,
        teeId = teeId,
        courseName = courseName,
        startTime = date.atTime(10, 0).atZone(zone).toInstant(),
        status = RoundStatus.COMPLETED,
    )

    private fun RoundFilter.matchesOn(date: LocalDate) = matches(roundOn(date), today, zone)

    @Test
    fun `the default filter matches everything and is not active`() {
        val filter = RoundFilter()
        assertFalse(filter.isActive)
        assertTrue(filter.matchesOn(LocalDate.of(2019, 3, 3)))
        assertTrue(filter.matches(roundOn(today, courseName = "Anywhere", teeId = null), today, zone))
    }

    @Test
    fun `any chosen filter makes it active`() {
        assertTrue(RoundFilter(date = DateFilter.ThisYear).isActive)
        assertTrue(RoundFilter(courseName = "Pine Hills").isActive)
        assertTrue(RoundFilter(teeId = 1L).isActive)
    }

    @Test
    fun `this year starts on January 1`() {
        val filter = RoundFilter(date = DateFilter.ThisYear)
        assertTrue(filter.matchesOn(LocalDate.of(2026, 1, 1)))
        assertFalse(filter.matchesOn(LocalDate.of(2025, 12, 31)))
    }

    @Test
    fun `last 12 months starts on the same day a year ago`() {
        val filter = RoundFilter(date = DateFilter.Last12Months)
        assertTrue(filter.matchesOn(LocalDate.of(2025, 12, 21)))
        assertFalse(filter.matchesOn(LocalDate.of(2025, 12, 20)))
    }

    @Test
    fun `a custom range includes both end days`() {
        val filter = RoundFilter(date = DateFilter.Custom(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
        assertTrue(filter.matchesOn(LocalDate.of(2026, 6, 1)))
        assertTrue(filter.matchesOn(LocalDate.of(2026, 6, 30)))
        assertFalse(filter.matchesOn(LocalDate.of(2026, 5, 31)))
        assertFalse(filter.matchesOn(LocalDate.of(2026, 7, 1)))
    }

    @Test
    fun `a round late in the evening belongs to its local day`() {
        // 23:30 on Jun 30 in Chicago is already Jul 1 in UTC.
        val round = roundOn(today).copy(
            startTime = LocalDate.of(2026, 6, 30).atTime(23, 30).atZone(zone).toInstant()
        )
        val june = RoundFilter(date = DateFilter.Custom(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
        assertTrue(june.matches(round, today, zone))
    }

    @Test
    fun `the course filter matches the exact course name`() {
        val filter = RoundFilter(courseName = "Pine Hills")
        assertTrue(filter.matches(roundOn(today, courseName = "Pine Hills"), today, zone))
        assertFalse(filter.matches(roundOn(today, courseName = "Pine Hills North"), today, zone))
    }

    @Test
    fun `the tee filter matches only rounds played from that tee`() {
        val filter = RoundFilter(teeId = 1L)
        assertTrue(filter.matches(roundOn(today, teeId = 1L), today, zone))
        assertFalse(filter.matches(roundOn(today, teeId = 2L), today, zone))
        assertFalse(filter.matches(roundOn(today, teeId = null), today, zone))
    }

    @Test
    fun `date, course and tee must all match`() {
        val filter = RoundFilter(date = DateFilter.ThisYear, courseName = "Pine Hills", teeId = 1L)
        val inYear = LocalDate.of(2026, 7, 4)
        assertTrue(filter.matches(roundOn(inYear), today, zone))
        assertFalse(filter.matches(roundOn(LocalDate.of(2025, 7, 4)), today, zone))
        assertFalse(filter.matches(roundOn(inYear, courseName = "Other"), today, zone))
        assertFalse(filter.matches(roundOn(inYear, teeId = 2L), today, zone))
    }

    @Test
    fun `choosing a different course clears the tee`() {
        val filter = RoundFilter(date = DateFilter.ThisYear, courseName = "A", teeId = 5L).withCourse("B")
        assertEquals("B", filter.courseName)
        assertNull(filter.teeId)
        assertEquals(DateFilter.ThisYear, filter.date)
    }

    @Test
    fun `choosing the same course keeps the tee`() {
        assertEquals(5L, RoundFilter(courseName = "A", teeId = 5L).withCourse("A").teeId)
    }
}
