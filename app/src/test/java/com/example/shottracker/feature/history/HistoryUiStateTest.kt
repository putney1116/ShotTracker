package com.example.shottracker.feature.history

import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.handicap.OffSeason
import com.example.shottracker.domain.handicap.SeasonRule
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.MonthDay

class HistoryUiStateTest {

    private val round = Round(id = 1, courseName = "Test", startTime = Instant.EPOCH, status = RoundStatus.COMPLETED)

    // --- "No rounds match these filters" ---

    @Test
    fun `no message while the rounds are still loading`() {
        assertFalse(HistoryUiState().showNoMatchesMessage)
    }

    @Test
    fun `no message when there are no rounds at all`() {
        assertFalse(HistoryUiState(isLoading = false).showNoMatchesMessage)
    }

    @Test
    fun `message when rounds exist but the filters hide all of them`() {
        val state = HistoryUiState(rounds = listOf(round), visibleRounds = emptyList(), isLoading = false)
        assertTrue(state.showNoMatchesMessage)
    }

    @Test
    fun `no message when some rounds are listed`() {
        val state = HistoryUiState(rounds = listOf(round), visibleRounds = listOf(round), isLoading = false)
        assertFalse(state.showNoMatchesMessage)
    }

    // --- the date line on a round card carries the not-counted label ---

    @Test
    fun `a counting round shows just its date`() {
        assertEquals("Jul 4, 2026", roundCardDateLine("Jul 4, 2026", null))
    }

    @Test
    fun `an off-season round is labelled on its date line`() {
        assertEquals("Jan 10, 2027 · Off-season", roundCardDateLine("Jan 10, 2027", NotCountedReason.OFF_SEASON))
    }

    @Test
    fun `a round switched off is labelled on its date line`() {
        assertEquals("Jul 4, 2026 · Not counted", roundCardDateLine("Jul 4, 2026", NotCountedReason.MANUAL))
    }

    // --- round detail: where the off-season dates come from ---

    @Test
    fun `the caption names the state and its off-season`() {
        val rule = SeasonRule("Massachusetts", OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31)))
        assertEquals("Off-season in Massachusetts: Nov 15 – Mar 31", offSeasonCaption(rule))
    }

    @Test
    fun `the caption for a season ending in February reads end of Feb`() {
        val rule = SeasonRule("Kansas", OffSeason(MonthDay.of(1, 1), MonthDay.of(2, 29)))
        assertEquals("Off-season in Kansas: Jan 1 – end of Feb", offSeasonCaption(rule))
    }
}
