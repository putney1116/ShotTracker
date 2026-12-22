package com.example.shottracker.domain.handicap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.MonthDay

class SeasonScheduleTest {

    /**
     * One row per seasonal state, written as the off-season. The schedule itself stores
     * the active seasons the USGA publishes, so this is an independent statement of
     * the same table.
     */
    private val expectedOffSeasons = mapOf(
        "AK" to "Nov 1 – Mar 31", "MI" to "Nov 1 – Mar 31", "MN" to "Nov 1 – Mar 31",
        "MT" to "Nov 1 – Mar 31", "SD" to "Nov 1 – Mar 31", "WI" to "Nov 1 – Mar 31",
        "WY" to "Nov 1 – Mar 31",
        "ME" to "Nov 1 – Apr 14", "VT" to "Nov 1 – Apr 14", "NY" to "Nov 1 – Apr 14",
        "DE" to "Nov 15 – Mar 31", "MA" to "Nov 15 – Mar 31", "NJ" to "Nov 15 – Mar 31",
        "PA" to "Nov 15 – Mar 31",
        "CT" to "Nov 16 – Mar 31", "IA" to "Nov 16 – Mar 31", "NH" to "Nov 16 – Mar 31",
        "RI" to "Nov 16 – Mar 31",
        "IL" to "Nov 15 – Mar 14",
        "CO" to "Nov 16 – Mar 14", "NE" to "Nov 16 – Mar 14", "ND" to "Nov 16 – Mar 14",
        "MD" to "Dec 1 – Mar 14", "OH" to "Dec 1 – Mar 14",
        "ID" to "Nov 15 – end of Feb", "IN" to "Nov 15 – end of Feb",
        "MO" to "Nov 15 – end of Feb", "WA" to "Nov 15 – end of Feb",
        "KY" to "Dec 1 – end of Feb", "OR" to "Dec 1 – end of Feb", "WV" to "Dec 1 – end of Feb",
        "KS" to "Jan 1 – end of Feb",
    )

    private val yearRound = listOf(
        "AL", "AZ", "AR", "CA", "FL", "GA", "HI", "LA", "MS", "NM", "NC", "OK", "SC", "TN", "TX", "VA"
    )

    @Test
    fun `every seasonal state has the USGA off-season`() {
        val actual = expectedOffSeasons.keys.associateWith { SeasonSchedule.ruleFor(it, 45.0)?.offSeason?.label }
        assertEquals(expectedOffSeasons, actual)
    }

    @Test
    fun `year-round states have no rule`() {
        assertEquals(emptyList<String>(), yearRound.filter { SeasonSchedule.ruleFor(it, 35.0) != null })
    }

    @Test
    fun `the region is named by the state`() {
        assertEquals("Massachusetts", SeasonSchedule.ruleFor("MA", 42.3)!!.regionName)
    }

    @Test
    fun `state text is understood as a code or a name in any case`() {
        assertEquals("MA", SeasonSchedule.stateCode("MA"))
        assertEquals("MA", SeasonSchedule.stateCode("ma"))
        assertEquals("MA", SeasonSchedule.stateCode(" Massachusetts "))
        assertEquals("NE", SeasonSchedule.stateCode("nebraska"))
        assertEquals("NH", SeasonSchedule.stateCode("New Hampshire"))
        assertEquals("FL", SeasonSchedule.stateCode("Florida"))
    }

    @Test
    fun `text that is not a US state has no code and no rule`() {
        assertNull(SeasonSchedule.stateCode("Ontario"))
        assertNull(SeasonSchedule.stateCode("Mass."))
        assertNull(SeasonSchedule.stateCode(""))
        assertNull(SeasonSchedule.stateCode(null))
        assertNull(SeasonSchedule.ruleFor("Ontario", 43.0))
        assertNull(SeasonSchedule.ruleFor(null, 43.0))
    }

    @Test
    fun `District of Columbia is a known place with no off-season`() {
        assertEquals("DC", SeasonSchedule.stateCode("District of Columbia"))
        assertEquals("DC", SeasonSchedule.stateCode("dc"))
        assertNull(SeasonSchedule.ruleFor("DC", 38.9))
    }

    @Test
    fun `northern Nevada is seasonal and southern Nevada is year-round`() {
        assertEquals(
            SeasonRule("northern Nevada", OffSeason(MonthDay.of(12, 1), MonthDay.of(3, 14))),
            SeasonSchedule.ruleFor("NV", 39.5)
        )
        assertNull(SeasonSchedule.ruleFor("NV", 36.2))
        assertNotNull(SeasonSchedule.ruleFor("NV", 37.5))
        assertNull(SeasonSchedule.ruleFor("NV", null))
    }

    @Test
    fun `northern Utah is seasonal and southern Utah is year-round`() {
        assertEquals(
            SeasonRule("northern Utah", OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 14))),
            SeasonSchedule.ruleFor("Utah", 40.7)
        )
        assertNull(SeasonSchedule.ruleFor("UT", 37.1))
        assertNull(SeasonSchedule.ruleFor("UT", null))
    }

    @Test
    fun `a state rule does not need a latitude`() {
        assertEquals("Nov 15 – Mar 31", SeasonSchedule.ruleFor("MA", null)!!.offSeason.label)
    }
}
