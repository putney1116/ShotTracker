package com.example.shottracker.domain.handicap

import com.example.shottracker.core.prefs.AppPreferences
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.repository.CourseRepository
import java.time.ZoneId
import javax.inject.Inject

/**
 * The single entry point screens use for handicap numbers. Supplies what the pure
 * [HandicapCalculator.evaluate] needs — tee ratings and the off-season setting — so the
 * history list, round detail, and the index snapshotted at round start always agree.
 */
class HandicapEvaluator @Inject constructor(
    private val courseRepository: CourseRepository,
    private val prefs: AppPreferences,
) {
    /** The off-season in force, or null when the setting is off. */
    val offSeason: OffSeason?
        get() = prefs.offSeason

    /** @param rounds All known rounds, most-recent-first. */
    suspend fun evaluate(rounds: List<Round>): HandicapEvaluation {
        val teeRatings = rounds.mapNotNull { it.teeId }.distinct().mapNotNull { teeId ->
            val tee = courseRepository.getTeeById(teeId) ?: return@mapNotNull null
            val rating = tee.rating ?: return@mapNotNull null
            val slope = tee.slope ?: return@mapNotNull null
            teeId to TeeRating(rating, slope)
        }.toMap()
        return HandicapCalculator.evaluate(rounds, teeRatings, prefs.offSeason, ZoneId.systemDefault())
    }
}
