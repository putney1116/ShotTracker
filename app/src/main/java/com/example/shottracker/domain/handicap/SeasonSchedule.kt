package com.example.shottracker.domain.handicap

import java.time.MonthDay

/**
 * The handicap off-season that applies at a course.
 *
 * @property regionName how to name the area in a sentence, e.g. "Massachusetts" or "northern Nevada".
 */
data class SeasonRule(val regionName: String, val offSeason: OffSeason)

/**
 * The handicap seasons US golf associations observe, by state.
 *
 * Source: USGA, "Handicap Active and Inactive Season Schedule",
 * https://www.usga.org/handicapping-articles/handicap-active-and-inactive-season-schedule-25489.html
 * (read 2026-12-22). The page lists each association's active season, and so does
 * [ACTIVE_SEASONS], so the two can be compared line by line; the off-season is the rest
 * of the year. Associations move these dates by a day or so between years.
 *
 * States with more than one association:
 *  - New York uses the New York State Golf Association dates (the New York City area's
 *    Metropolitan Golf Association runs Apr 1 – Nov 14).
 *  - Ohio uses the Ohio Golf Association dates (Northern Ohio and Greater Cincinnati
 *    end Nov 14; Northern Ohio starts Apr 1).
 *  - Nevada and Utah are seasonal in the north and year-round in the south; see
 *    [SOUTHERN_LATITUDE_LIMIT].
 */
object SeasonSchedule {

    /**
     * In Nevada and Utah, courses south of this latitude (Las Vegas, Mesquite, St. George)
     * are year-round; courses at or north of it follow the northern dates.
     */
    const val SOUTHERN_LATITUDE_LIMIT = 37.5

    /**
     * The two-letter code for [text], which may be a code or a full state name in any case
     * ("MA", "nebraska"). Null when it is not a US state.
     */
    fun stateCode(text: String?): String? {
        val cleaned = text?.trim()?.uppercase() ?: return null
        if (cleaned in STATE_NAMES) return cleaned
        return CODES_BY_UPPERCASE_NAME[cleaned]
    }

    /**
     * The off-season for a course in [state] (a code or a name), or null when rounds there
     * count all year: a year-round state, the south of Nevada or Utah, or a place this
     * schedule does not know.
     *
     * @param latitude the course's latitude, needed only to split Nevada and Utah; when it
     *   is unknown those two states are treated as year-round.
     */
    fun ruleFor(state: String?, latitude: Double?): SeasonRule? {
        val code = stateCode(state) ?: return null
        val active = ACTIVE_SEASONS[code] ?: return null
        val name = STATE_NAMES.getValue(code)
        val regionName = if (code in SPLIT_BY_LATITUDE) {
            if (latitude == null || latitude < SOUTHERN_LATITUDE_LIMIT) return null
            "northern $name"
        } else {
            name
        }
        return SeasonRule(regionName, OffSeason.outside(active.first, active.second))
    }

    private fun active(startMonth: Int, startDay: Int, endMonth: Int, endDay: Int) =
        MonthDay.of(startMonth, startDay) to MonthDay.of(endMonth, endDay)

    /** Seasonal for the northern region only. */
    private val SPLIT_BY_LATITUDE = setOf("NV", "UT")

    /** Active season (first day to last day) for every state that has an off-season. */
    private val ACTIVE_SEASONS: Map<String, Pair<MonthDay, MonthDay>> = mapOf(
        "AK" to active(4, 1, 10, 31),
        "CO" to active(3, 15, 11, 15),
        "CT" to active(4, 1, 11, 15),
        "DE" to active(4, 1, 11, 14),
        "ID" to active(3, 1, 11, 14),
        "IL" to active(3, 15, 11, 14),
        "IN" to active(3, 1, 11, 14),
        "IA" to active(4, 1, 11, 15),
        "KS" to active(3, 1, 12, 31),
        "KY" to active(3, 1, 11, 30),
        "ME" to active(4, 15, 10, 31),
        "MD" to active(3, 15, 11, 30),
        "MA" to active(4, 1, 11, 14),
        "MI" to active(4, 1, 10, 31),
        "MN" to active(4, 1, 10, 31),
        "MO" to active(3, 1, 11, 14),
        "MT" to active(4, 1, 10, 31),
        "NE" to active(3, 15, 11, 15),
        "NH" to active(4, 1, 11, 15),
        "NJ" to active(4, 1, 11, 14),
        "NY" to active(4, 15, 10, 31),
        "NV" to active(3, 15, 11, 30),
        "ND" to active(3, 15, 11, 15),
        "OH" to active(3, 15, 11, 30),
        "OR" to active(3, 1, 11, 30),
        "PA" to active(4, 1, 11, 14),
        "RI" to active(4, 1, 11, 15),
        "SD" to active(4, 1, 10, 31),
        "UT" to active(3, 15, 11, 14),
        "VT" to active(4, 15, 10, 31),
        "WA" to active(3, 1, 11, 14),
        "WV" to active(3, 1, 11, 30),
        "WI" to active(4, 1, 10, 31),
        "WY" to active(4, 1, 10, 31),
    )

    private val STATE_NAMES: Map<String, String> = mapOf(
        "AL" to "Alabama", "AK" to "Alaska", "AZ" to "Arizona", "AR" to "Arkansas",
        "CA" to "California", "CO" to "Colorado", "CT" to "Connecticut", "DE" to "Delaware",
        "FL" to "Florida", "GA" to "Georgia", "HI" to "Hawaii", "ID" to "Idaho",
        "IL" to "Illinois", "IN" to "Indiana", "IA" to "Iowa", "KS" to "Kansas",
        "KY" to "Kentucky", "LA" to "Louisiana", "ME" to "Maine", "MD" to "Maryland",
        "MA" to "Massachusetts", "MI" to "Michigan", "MN" to "Minnesota", "MS" to "Mississippi",
        "MO" to "Missouri", "MT" to "Montana", "NE" to "Nebraska", "NV" to "Nevada",
        "NH" to "New Hampshire", "NJ" to "New Jersey", "NM" to "New Mexico", "NY" to "New York",
        "NC" to "North Carolina", "ND" to "North Dakota", "OH" to "Ohio", "OK" to "Oklahoma",
        "OR" to "Oregon", "PA" to "Pennsylvania", "RI" to "Rhode Island", "SC" to "South Carolina",
        "SD" to "South Dakota", "TN" to "Tennessee", "TX" to "Texas", "UT" to "Utah",
        "VT" to "Vermont", "VA" to "Virginia", "WA" to "Washington", "WV" to "West Virginia",
        "WI" to "Wisconsin", "WY" to "Wyoming",
        // Not a state, but a place in the United States that a lookup can answer with.
        "DC" to "District of Columbia",
    )

    private val CODES_BY_UPPERCASE_NAME: Map<String, String> =
        STATE_NAMES.entries.associate { (code, name) -> name.uppercase() to code }
}
