package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.model.Round
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The part of the year in which rounds are not acceptable for handicap purposes
 * (the "inactive season" observed in northern states). Both ends are inclusive, and
 * the range may wrap the new year, e.g. Nov 15 – Mar 31.
 */
data class OffSeason(val start: MonthDay, val end: MonthDay) {

    fun contains(date: LocalDate): Boolean {
        val day = MonthDay.from(date)
        return if (start <= end) {
            day >= start && day <= end
        } else {
            day >= start || day <= end
        }
    }

    /** e.g. "Nov 15 – Mar 31". */
    val label: String
        get() = "${start.format(LABEL_FORMAT)} – ${end.format(LABEL_FORMAT)}"

    companion object {
        val DEFAULT = OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31))
        private val LABEL_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    }
}

/** Why a round is left out of the handicap calculation. */
enum class NotCountedReason {
    /** Played inside the off-season, with no per-round override. */
    OFF_SEASON,

    /** Switched off for this round by the player. */
    MANUAL
}

/**
 * Returns why this round does not count toward the handicap, or null if it counts.
 *
 * The per-round switch ([Round.countsForHandicap]) wins when set; otherwise the round
 * counts unless its local start date falls inside [offSeason].
 *
 * @param offSeason the configured off-season, or null when the setting is off
 */
fun Round.notCountedReason(offSeason: OffSeason?, zone: ZoneId): NotCountedReason? {
    when (countsForHandicap) {
        true -> return null
        false -> return NotCountedReason.MANUAL
        null -> Unit
    }
    val playedOn = startTime.atZone(zone).toLocalDate()
    return if (offSeason != null && offSeason.contains(playedOn)) NotCountedReason.OFF_SEASON else null
}

/**
 * The value to store in [Round.countsForHandicap] when the player sets the per-round
 * switch to [counts]: null when that is what the off-season dates alone would give
 * (so the round goes back to following the setting), otherwise [counts] itself.
 */
fun Round.handicapOverrideFor(counts: Boolean, offSeason: OffSeason?, zone: ZoneId): Boolean? {
    val countsByDatesAlone = copy(countsForHandicap = null).notCountedReason(offSeason, zone) == null
    return if (counts == countsByDatesAlone) null else counts
}
