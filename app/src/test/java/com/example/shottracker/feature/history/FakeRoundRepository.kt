package com.example.shottracker.feature.history

import com.example.shottracker.domain.model.HoleScore
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import com.example.shottracker.domain.model.Shot
import com.example.shottracker.domain.repository.RoundRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Rounds held in memory. Hole scores and shots are empty; the history screens under test don't need them. */
class FakeRoundRepository(rounds: List<Round> = emptyList()) : RoundRepository {
    val rounds = MutableStateFlow(rounds)

    override fun getAllRounds(): Flow<List<Round>> = rounds
    override suspend fun getRoundById(roundId: Long): Round? = rounds.value.find { it.id == roundId }
    override fun getRoundByIdFlow(roundId: Long): Flow<Round?> = rounds.map { all -> all.find { it.id == roundId } }
    override suspend fun updateRound(round: Round) {
        rounds.value = rounds.value.map { if (it.id == round.id) round else it }
    }
    override suspend fun deleteRound(roundId: Long) {
        rounds.value = rounds.value.filterNot { it.id == roundId }
    }

    override fun getActiveRound(): Flow<Round?> = flowOf(null)
    override suspend fun getActiveRoundSync(): Round? = null
    override fun getRecentCompletedRounds(limit: Int): Flow<List<Round>> = flowOf(emptyList())
    override suspend fun startNewRound(
        courseName: String, teeId: Long?, courseId: Long?, holeCount: Int, handicapIndex: Double?
    ): Long = 0L
    override suspend fun updateRoundStatus(roundId: Long, status: RoundStatus) {}

    override fun getHoleScoresForRound(roundId: Long): Flow<List<HoleScore>> = flowOf(emptyList())
    override suspend fun getHoleScoresForRoundSync(roundId: Long): List<HoleScore> = emptyList()
    override suspend fun getHoleScore(roundId: Long, holeNumber: Int): HoleScore? = null
    override fun getHoleScoreFlow(roundId: Long, holeNumber: Int): Flow<HoleScore?> = flowOf(null)
    override suspend fun createHoleScore(holeScore: HoleScore): Long = 0L
    override suspend fun updateHoleScore(holeScore: HoleScore) {}
    override suspend fun updateHoleScoreStats(
        holeScoreId: Long, score: Int?, putts: Int?, penalties: Int?, adjustment: Int?,
        fairwayHit: Boolean?, gir: Boolean?
    ) {}
    override suspend fun recalculateRoundTotals(roundId: Long) {}

    override fun getShotsForHole(holeScoreId: Long): Flow<List<Shot>> = flowOf(emptyList())
    override suspend fun getShotsForHoleSync(holeScoreId: Long): List<Shot> = emptyList()
    override suspend fun recordShot(shot: Shot): Long = 0L
    override suspend fun deleteShot(shotId: Long) {}
    override suspend fun updateShotDistance(shotId: Long, distance: Int) {}
    override suspend fun getLastShot(holeScoreId: Long): Shot? = null
    override suspend fun getAllShotsForRound(roundId: Long): List<Shot> = emptyList()

    override suspend fun getAverageDistanceForClub(clubId: Long): Double? = null
    override suspend fun getShotsForClub(clubId: Long): List<Shot> = emptyList()
}
