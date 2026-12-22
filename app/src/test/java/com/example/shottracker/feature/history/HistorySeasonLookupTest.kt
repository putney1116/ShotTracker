package com.example.shottracker.feature.history

import androidx.lifecycle.SavedStateHandle
import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.handicap.CourseSeasonResolver
import com.example.shottracker.domain.handicap.HandicapEvaluator
import com.example.shottracker.domain.handicap.InMemoryCourses
import com.example.shottracker.domain.handicap.MASSACHUSETTS
import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.handicap.RecordingLookup
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * How the history screens behave around the state lookup: they never wait for it, and
 * they pick up a state as soon as one is saved, whoever saved it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistorySeasonLookupTest {

    private val dispatcher = StandardTestDispatcher()
    private val neverAnswers = StateLookup { _, _ -> awaitCancellation() }

    /** A January round at tee 10, which belongs to course 1. */
    private val januaryRound = Round(
        id = 1,
        teeId = 10L,
        courseName = "Course 1",
        startTime = LocalDate.of(2027, 1, 10).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant(),
        status = RoundStatus.COMPLETED,
        totalScore = 90,
    )

    /** Course 1 has greens near Boston and no state saved. */
    private val courses = InMemoryCourses().apply { add(1, null, 42.3 to -71.1) }
    private val rounds = FakeRoundRepository(listOf(januaryRound))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun evaluator(lookup: StateLookup) = HandicapEvaluator(courses, CourseSeasonResolver(courses, lookup))

    private fun historyViewModel(lookup: StateLookup) = HistoryViewModel(rounds, courses, evaluator(lookup))

    private fun detailViewModel(lookup: StateLookup) =
        RoundDetailViewModel(SavedStateHandle(mapOf("roundId" to 1L)), rounds, courses, evaluator(lookup))

    // --- History ---

    @Test
    fun `history lists rounds without waiting for a state lookup`() = runTest(dispatcher) {
        val vm = historyViewModel(neverAnswers)
        runCurrent()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(listOf(1L), vm.uiState.value.visibleRounds.map { it.id })
        assertTrue(vm.uiState.value.notCounted.isEmpty())
    }

    @Test
    fun `history marks the round off-season once the lookup has saved the state`() = runTest(dispatcher) {
        val vm = historyViewModel(RecordingLookup(MASSACHUSETTS))
        advanceUntilIdle()

        assertEquals(mapOf(1L to NotCountedReason.OFF_SEASON), vm.uiState.value.notCounted)
    }

    @Test
    fun `history picks up a state that another screen saved`() = runTest(dispatcher) {
        val vm = historyViewModel(RecordingLookup(null))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.notCounted.isEmpty())

        courses.updateCourse(courses.getCourseById(1)!!.copy(state = "MA"))
        advanceUntilIdle()

        assertEquals(mapOf(1L to NotCountedReason.OFF_SEASON), vm.uiState.value.notCounted)
    }

    @Test
    fun `history looks each missing state up once`() = runTest(dispatcher) {
        val lookup = RecordingLookup(MASSACHUSETTS)
        historyViewModel(lookup)
        advanceUntilIdle()

        assertEquals(1, lookup.calls.size)
    }

    // --- Round detail ---

    @Test
    fun `round detail opens without waiting for a state lookup`() = runTest(dispatcher) {
        val vm = detailViewModel(neverAnswers)
        runCurrent()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.countsForHandicap)
        assertNull(vm.uiState.value.offSeasonCaption)
    }

    @Test
    fun `round detail shows the off-season once the lookup has saved the state`() = runTest(dispatcher) {
        val vm = detailViewModel(RecordingLookup(MASSACHUSETTS))
        advanceUntilIdle()

        assertFalse(vm.uiState.value.countsForHandicap)
        assertEquals("Off-season in Massachusetts: Nov 15 – Mar 31", vm.uiState.value.offSeasonCaption)
    }

    @Test
    fun `switching a round does not wait for a state lookup`() = runTest(dispatcher) {
        val vm = detailViewModel(neverAnswers)
        runCurrent()

        vm.setCountsForHandicap(false)
        runCurrent()

        assertFalse(vm.uiState.value.countsForHandicap)
        assertEquals(false, rounds.rounds.value.single().countsForHandicap)
    }
}
