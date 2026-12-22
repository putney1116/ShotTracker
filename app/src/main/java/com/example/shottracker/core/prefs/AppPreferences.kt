package com.example.shottracker.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.example.shottracker.domain.handicap.OffSeason
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import java.time.MonthDay
import javax.inject.Singleton

/**
 * Small SharedPreferences-backed store for app-level settings that don't belong in Room.
 * Holds the auto-DND opt-in plus the state needed to restore the user's prior
 * Do-Not-Disturb filter after a round, and the handicap off-season setting.
 */
@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("shottracker_prefs", Context.MODE_PRIVATE)

    /** Remembered opt-in: silence notifications (enable DND) while a round is active. */
    var silenceDuringRound: Boolean
        get() = prefs.getBoolean(KEY_SILENCE, false)
        set(value) = prefs.edit().putBoolean(KEY_SILENCE, value).apply()

    /** True while the app is the one holding DND on (so we know to restore it). */
    var dndManagedByApp: Boolean
        get() = prefs.getBoolean(KEY_MANAGED, false)
        set(value) = prefs.edit().putBoolean(KEY_MANAGED, value).apply()

    /**
     * Absolute epoch-millis deadline at which DND should auto-restore (anchored to round start).
     * 0 = no pending timeout. Stored so it survives app close/reopen and is never reset.
     */
    var dndTimeoutAt: Long
        get() = prefs.getLong(KEY_TIMEOUT_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_TIMEOUT_AT, value).apply()

    /** Whether rounds played inside [offSeasonDates] are left out of the handicap. Off by default. */
    var offSeasonEnabled: Boolean
        get() = prefs.getBoolean(KEY_OFF_SEASON_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OFF_SEASON_ENABLED, value).apply()

    /** The off-season dates, remembered even while the setting is off. */
    var offSeasonDates: OffSeason
        get() {
            val d = OffSeason.DEFAULT
            return try {
                OffSeason(
                    start = MonthDay.of(
                        prefs.getInt(KEY_OFF_SEASON_START_MONTH, d.start.monthValue),
                        prefs.getInt(KEY_OFF_SEASON_START_DAY, d.start.dayOfMonth)
                    ),
                    end = MonthDay.of(
                        prefs.getInt(KEY_OFF_SEASON_END_MONTH, d.end.monthValue),
                        prefs.getInt(KEY_OFF_SEASON_END_DAY, d.end.dayOfMonth)
                    )
                )
            } catch (e: java.time.DateTimeException) {
                d
            }
        }
        set(value) = prefs.edit()
            .putInt(KEY_OFF_SEASON_START_MONTH, value.start.monthValue)
            .putInt(KEY_OFF_SEASON_START_DAY, value.start.dayOfMonth)
            .putInt(KEY_OFF_SEASON_END_MONTH, value.end.monthValue)
            .putInt(KEY_OFF_SEASON_END_DAY, value.end.dayOfMonth)
            .apply()

    /** The off-season in force, or null when the setting is off. */
    val offSeason: OffSeason?
        get() = if (offSeasonEnabled) offSeasonDates else null

    private companion object {
        const val KEY_SILENCE = "silence_during_round"
        const val KEY_MANAGED = "dnd_managed_by_app"
        const val KEY_TIMEOUT_AT = "dnd_timeout_at"
        const val KEY_OFF_SEASON_ENABLED = "off_season_enabled"
        const val KEY_OFF_SEASON_START_MONTH = "off_season_start_month"
        const val KEY_OFF_SEASON_START_DAY = "off_season_start_day"
        const val KEY_OFF_SEASON_END_MONTH = "off_season_end_month"
        const val KEY_OFF_SEASON_END_DAY = "off_season_end_day"
    }
}
