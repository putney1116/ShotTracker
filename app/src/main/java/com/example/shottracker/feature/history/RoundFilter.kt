package com.example.shottracker.feature.history

import com.example.shottracker.domain.model.Round
import java.time.LocalDate
import java.time.ZoneId

/** Which dates the round history list shows. */
sealed interface DateFilter {
    data object AllTime : DateFilter

    /** January 1 of the current year onward. */
    data object ThisYear : DateFilter

    /** From the same day one year ago onward. */
    data object Last12Months : DateFilter

    /** Both ends inclusive. */
    data class Custom(val start: LocalDate, val end: LocalDate) : DateFilter
}

/**
 * What the round history list is narrowed to. Filters only affect which rounds are
 * listed; the handicap is always computed from every round.
 */
data class RoundFilter(
    val date: DateFilter = DateFilter.AllTime,
    val courseName: String? = null,
    val teeId: Long? = null,
) {
    val isActive: Boolean
        get() = date != DateFilter.AllTime || courseName != null || teeId != null

    /** @param today the current local date, which "this year" and "last 12 months" are relative to */
    fun matches(round: Round, today: LocalDate, zone: ZoneId): Boolean {
        val playedOn = round.startTime.atZone(zone).toLocalDate()
        val dateMatches = when (date) {
            DateFilter.AllTime -> true
            DateFilter.ThisYear -> playedOn.year == today.year
            DateFilter.Last12Months -> !playedOn.isBefore(today.minusMonths(12))
            is DateFilter.Custom -> !playedOn.isBefore(date.start) && !playedOn.isAfter(date.end)
        }
        return dateMatches &&
            (courseName == null || round.courseName == courseName) &&
            (teeId == null || round.teeId == teeId)
    }

    /** Tees belong to a course, so choosing a different course drops the chosen tee. */
    fun withCourse(courseName: String?): RoundFilter =
        if (courseName == this.courseName) this else copy(courseName = courseName, teeId = null)
}
