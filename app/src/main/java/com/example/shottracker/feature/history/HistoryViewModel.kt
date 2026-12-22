package com.example.shottracker.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shottracker.core.prefs.AppPreferences
import com.example.shottracker.domain.handicap.HandicapEvaluator
import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.handicap.OffSeason
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.repository.CourseRepository
import com.example.shottracker.domain.repository.RoundRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryUiState(
    val rounds: List<Round> = emptyList(),
    val differentialsById: Map<Long, Double> = emptyMap(),
    val handicapIndex: Double? = null,
    val handicapEligibleRoundCount: Int = 0,
    val handicapCountedRoundIds: Set<Long> = emptySet(),
    /** The most recent (up to 20) counting rounds: the input to the index formula. */
    val handicapWindowRoundIds: Set<Long> = emptySet(),
    /** Rounds left out of the handicap (off-season or switched off), with why. */
    val notCounted: Map<Long, NotCountedReason> = emptyMap(),
    val handicapFormulaDescription: String? = null,
    val offSeasonEnabled: Boolean = false,
    val offSeasonDates: OffSeason = OffSeason.DEFAULT,
    val isLoading: Boolean = true
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val roundRepository: RoundRepository,
    private val courseRepository: CourseRepository,
    private val handicapEvaluator: HandicapEvaluator,
    private val prefs: AppPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        loadRounds()
    }

    /** Every round, most recent first, as last emitted by the repository. */
    private var allRounds: List<Round> = emptyList()

    private fun loadRounds() {
        viewModelScope.launch {
            roundRepository.getAllRounds().collect { rounds ->
                allRounds = rounds
                publish()
            }
        }
    }

    /** Recomputes the handicap from all rounds and the current off-season setting. */
    private suspend fun publish() {
        val rounds = allRounds
        val evaluation = handicapEvaluator.evaluate(rounds)
        val result = evaluation.result
        _uiState.value = _uiState.value.copy(
            rounds = rounds,
            differentialsById = evaluation.differentialsById,
            handicapIndex = result?.index,
            handicapEligibleRoundCount = evaluation.eligibleRoundCount,
            handicapCountedRoundIds = result?.countedRoundIds ?: emptySet(),
            handicapWindowRoundIds = evaluation.windowRoundIds,
            notCounted = evaluation.notCounted,
            handicapFormulaDescription = result?.formulaDescription,
            offSeasonEnabled = prefs.offSeasonEnabled,
            offSeasonDates = prefs.offSeasonDates,
            isLoading = false
        )
    }

    /** Saves the off-season setting and re-evaluates every round against it. */
    fun setOffSeason(enabled: Boolean, dates: OffSeason) {
        prefs.offSeasonEnabled = enabled
        prefs.offSeasonDates = dates
        viewModelScope.launch { publish() }
    }

    fun deleteRound(roundId: Long) {
        viewModelScope.launch {
            roundRepository.deleteRound(roundId)
        }
    }
}
