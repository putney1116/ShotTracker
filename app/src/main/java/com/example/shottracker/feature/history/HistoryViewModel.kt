package com.example.shottracker.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shottracker.domain.handicap.HandicapEvaluator
import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.Tee
import com.example.shottracker.domain.repository.CourseRepository
import com.example.shottracker.domain.repository.RoundRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class HistoryUiState(
    /** Every round, most recent first. The handicap is always computed from these. */
    val rounds: List<Round> = emptyList(),
    val filter: RoundFilter = RoundFilter(),
    /** The rounds to list: [rounds] narrowed by [filter]. */
    val visibleRounds: List<Round> = emptyList(),
    /** Names of every course played, for the course filter. */
    val courseOptions: List<String> = emptyList(),
    /** Tees played at the chosen course, for the tee filter; empty until a course is chosen. */
    val teeOptions: List<Tee> = emptyList(),
    val differentialsById: Map<Long, Double> = emptyMap(),
    val handicapIndex: Double? = null,
    val handicapEligibleRoundCount: Int = 0,
    val handicapCountedRoundIds: Set<Long> = emptySet(),
    /** The most recent (up to 20) counting rounds: the input to the index formula. */
    val handicapWindowRoundIds: Set<Long> = emptySet(),
    /** Rounds left out of the handicap (off-season or switched off), with why. */
    val notCounted: Map<Long, NotCountedReason> = emptyMap(),
    val handicapFormulaDescription: String? = null,
    val isLoading: Boolean = true
) {
    /** True when there are rounds but the filters hide every one of them. */
    val showNoMatchesMessage: Boolean
        get() = rounds.isNotEmpty() && visibleRounds.isEmpty()
}

/**
 * The date line of a round card. A round left out of the handicap is labelled here, on
 * a line every card already has, so the label never changes a card's height or layout.
 */
fun roundCardDateLine(formattedDate: String, notCountedReason: NotCountedReason?): String =
    when (notCountedReason) {
        null -> formattedDate
        NotCountedReason.OFF_SEASON -> "$formattedDate · Off-season"
        NotCountedReason.MANUAL -> "$formattedDate · Not counted"
    }

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val roundRepository: RoundRepository,
    private val courseRepository: CourseRepository,
    private val handicapEvaluator: HandicapEvaluator
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        loadRounds()
    }

    /** Every round, most recent first, as last emitted by the repository. */
    private var allRounds: List<Round> = emptyList()

    /** The background lookup of course states that are not saved yet, while one is running. */
    private var stateLookup: Job? = null

    /**
     * Republishes whenever the rounds change, and also whenever a course changes: a
     * course's state decides its rounds' off-season, and it may be saved after the rounds
     * are first shown, by the lookup below or by another screen.
     */
    private fun loadRounds() {
        viewModelScope.launch {
            combine(roundRepository.getAllRounds(), courseRepository.getAllCourses()) { rounds, _ -> rounds }
                .collect { rounds ->
                    allRounds = rounds
                    publish()
                    lookUpMissingStates(rounds)
                }
        }
    }

    /**
     * Fills in missing course states without holding up the list. Saving one changes the
     * course, which brings [loadRounds] round again with the new off-season applied.
     */
    private fun lookUpMissingStates(rounds: List<Round>) {
        if (stateLookup?.isActive == true) return
        stateLookup = viewModelScope.launch { handicapEvaluator.fillMissingCourseStates(rounds) }
    }

    /** Recomputes the handicap from all rounds and the season of the course each was played at. */
    private suspend fun publish() {
        val rounds = allRounds
        val evaluation = handicapEvaluator.evaluate(rounds)
        val result = evaluation.result
        val teeOptionsCourse = _uiState.value.filter.courseName
        val teeOptions = teeOptionsFor(teeOptionsCourse)
        // Read the filter only now: it may have changed while the calls above were suspended.
        val filter = _uiState.value.filter
        _uiState.value = _uiState.value.copy(
            rounds = rounds,
            visibleRounds = visible(rounds, filter),
            courseOptions = rounds.map { it.courseName }.distinct().sorted(),
            teeOptions = if (filter.courseName == teeOptionsCourse) teeOptions else _uiState.value.teeOptions,
            differentialsById = evaluation.differentialsById,
            handicapIndex = result?.index,
            handicapEligibleRoundCount = evaluation.eligibleRoundCount,
            handicapCountedRoundIds = result?.countedRoundIds ?: emptySet(),
            handicapWindowRoundIds = evaluation.windowRoundIds,
            notCounted = evaluation.notCounted,
            handicapFormulaDescription = result?.formulaDescription,
            isLoading = false
        )
    }

    fun setDateFilter(date: DateFilter) = applyFilter(_uiState.value.filter.copy(date = date))

    /** Choosing a different course also clears the tee filter. */
    fun setCourseFilter(courseName: String?) = applyFilter(_uiState.value.filter.withCourse(courseName))

    fun setTeeFilter(teeId: Long?) = applyFilter(_uiState.value.filter.copy(teeId = teeId))

    fun clearFilters() = applyFilter(RoundFilter())

    /** Narrows the list only; the handicap keeps using every round. */
    private fun applyFilter(filter: RoundFilter) {
        val courseChanged = filter.courseName != _uiState.value.filter.courseName
        _uiState.value = _uiState.value.copy(
            filter = filter,
            visibleRounds = visible(allRounds, filter),
            teeOptions = if (courseChanged) emptyList() else _uiState.value.teeOptions
        )
        if (courseChanged) {
            viewModelScope.launch {
                val teeOptions = teeOptionsFor(filter.courseName)
                if (_uiState.value.filter.courseName == filter.courseName) {
                    _uiState.value = _uiState.value.copy(teeOptions = teeOptions)
                }
            }
        }
    }

    private fun visible(rounds: List<Round>, filter: RoundFilter): List<Round> {
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        return rounds.filter { filter.matches(it, today, zone) }
    }

    /** The tees that rounds at [courseName] were played from. */
    private suspend fun teeOptionsFor(courseName: String?): List<Tee> {
        if (courseName == null) return emptyList()
        return allRounds
            .filter { it.courseName == courseName }
            .mapNotNull { it.teeId }
            .distinct()
            .mapNotNull { courseRepository.getTeeById(it) }
            .sortedBy { it.name }
    }

    fun deleteRound(roundId: Long) {
        viewModelScope.launch {
            roundRepository.deleteRound(roundId)
        }
    }
}
