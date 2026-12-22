package com.example.shottracker.feature.history

import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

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
}
