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

    /** e.g. "Nov 15 – Mar 31", or "Jan 1 – end of Feb" when it runs to the last day of February. */
    val label: String
        get() = "${start.labelText()} – ${end.labelText()}"

    companion object {
        val DEFAULT = OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31))
        private val LABEL_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        private val LEAP_DAY = MonthDay.of(2, 29)

        /** Feb 29 stands for "the last day of February", whichever day that is in a given year. */
        private fun MonthDay.labelText(): String =
            if (this == LEAP_DAY) "end of Feb" else format(LABEL_FORMAT)

        /**
         * The off-season left by an active season running from [activeStart] to [activeEnd],
         * both inclusive: the day after it ends to the day before it starts. An active season
         * starting Mar 1 gives an off-season ending Feb 29, which covers Feb 28 in other years.
         */
        fun outside(activeStart: MonthDay, activeEnd: MonthDay): OffSeason {
            // Any leap year, so that the day before Mar 1 is Feb 29.
            val firstDayOff = activeEnd.atYear(2000).plusDays(1)
            val lastDayOff = activeStart.atYear(2000).minusDays(1)
            return OffSeason(MonthDay.from(firstDayOff), MonthDay.from(lastDayOff))
        }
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
