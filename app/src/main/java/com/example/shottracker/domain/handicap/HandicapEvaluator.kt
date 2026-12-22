package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.repository.CourseRepository
import java.time.ZoneId
import javax.inject.Inject

/**
 * The single entry point screens use for handicap numbers. Supplies what the pure
 * [HandicapCalculator.evaluate] needs — tee ratings and the off-season of the course each
 * round was played at — so the history list, round detail, and the index snapshotted at
 * round start always agree.
 */
class HandicapEvaluator @Inject constructor(
    private val courseRepository: CourseRepository,
    private val seasonResolver: CourseSeasonResolver,
) {
    /** The off-season rule where [round] was played, or null when rounds there count all year. */
    suspend fun seasonRuleFor(round: Round): SeasonRule? {
        val teeId = round.teeId ?: return null
        return seasonResolver.rulesByTee(listOf(teeId))[teeId]
    }

    /** @param rounds All known rounds, most-recent-first. */
    suspend fun evaluate(rounds: List<Round>): HandicapEvaluation {
        val teeIds = rounds.mapNotNull { it.teeId }.distinct()
        val teeRatings = teeIds.mapNotNull { teeId ->
            val tee = courseRepository.getTeeById(teeId) ?: return@mapNotNull null
            val rating = tee.rating ?: return@mapNotNull null
            val slope = tee.slope ?: return@mapNotNull null
            teeId to TeeRating(rating, slope)
        }.toMap()
        val offSeasons = seasonResolver.rulesByTee(teeIds).mapValues { it.value.offSeason }
        return HandicapCalculator.evaluate(rounds, teeRatings, offSeasons, ZoneId.systemDefault())
    }
}
