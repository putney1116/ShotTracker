package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.model.Course
import com.example.shottracker.domain.repository.CourseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Works out the handicap off-season that applies at each course, from the state the
 * course is in.
 *
 * A course's state is the text saved on it. When none is saved, it is looked up once
 * from the centre of the course's greens and saved, so the lookup is not repeated. A
 * state that is already saved is never replaced.
 */
class CourseSeasonResolver @Inject constructor(
    private val courseRepository: CourseRepository,
    private val stateLookup: StateLookup,
) {
    /**
     * The off-season rule for each of [teeIds], by tee id. Tees whose course has no
     * off-season, is in an unknown state, or no longer exists are absent.
     *
     * A lookup that fails or takes longer than [LOOKUP_TIMEOUT_MS] saves nothing, and no
     * further lookups are made during this call: when the phone is offline that keeps the
     * wait to a single timeout. The courses left unresolved are tried again next time.
     */
    suspend fun rulesByTee(teeIds: Collection<Long>): Map<Long, SeasonRule> {
        val ruleByCourse = HashMap<Long, SeasonRule?>()
        val pass = Pass()
        val rules = LinkedHashMap<Long, SeasonRule>()
        for (teeId in teeIds.distinct()) {
            val courseId = courseRepository.getTeeById(teeId)?.courseId ?: continue
            if (courseId !in ruleByCourse) {
                ruleByCourse[courseId] = courseRepository.getCourseById(courseId)?.let { ruleFor(it, pass) }
            }
            ruleByCourse[courseId]?.let { rules[teeId] = it }
        }
        return rules
    }

    /** State kept for the length of one [rulesByTee] call. */
    private class Pass {
        var lookupsAllowed = true
    }

    private suspend fun ruleFor(course: Course, pass: Pass): SeasonRule? {
        val centre = centreOfGreens(course.id)
        var state = course.state?.takeIf { it.isNotBlank() }
        if (state == null && centre != null && pass.lookupsAllowed) {
            state = lookUp(centre.first, centre.second)
            if (state == null) {
                pass.lookupsAllowed = false
            } else {
                courseRepository.updateCourse(course.copy(state = state))
            }
        }
        return SeasonSchedule.ruleFor(state, centre?.first)
    }

    private suspend fun lookUp(latitude: Double, longitude: Double): String? =
        try {
            withTimeoutOrNull(LOOKUP_TIMEOUT_MS) { stateLookup.stateAt(latitude, longitude) }
                ?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    /** The mean position of the course's greens, or null when none has coordinates. */
    private suspend fun centreOfGreens(courseId: Long): Pair<Double, Double>? {
        val greens = courseRepository.getHolesForCourse(courseId).first().mapNotNull { hole ->
            val lat = hole.greenCenterLat ?: return@mapNotNull null
            val lng = hole.greenCenterLng ?: return@mapNotNull null
            lat to lng
        }
        if (greens.isEmpty()) return null
        return greens.map { it.first }.average() to greens.map { it.second }.average()
    }

    companion object {
        const val LOOKUP_TIMEOUT_MS = 3_000L
    }
}
