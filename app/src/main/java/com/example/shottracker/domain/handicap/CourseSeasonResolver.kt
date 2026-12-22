package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.geo.LookedUpPlace
import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.repository.CourseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Works out the handicap off-season that applies at each course, from the state the
 * course is in.
 *
 * A course's state is the text saved on it. Reading the rules ([rulesByTee]) uses only
 * what is saved, so it is quick and every screen gets the same answer. Courses with no
 * state saved are filled in separately ([fillMissingStates]) by looking the state up
 * from the centre of the course's greens. A state that is already saved is never replaced.
 */
class CourseSeasonResolver @Inject constructor(
    private val courseRepository: CourseRepository,
    private val stateLookup: StateLookup,
) {
    /**
     * The off-season rule for each of [teeIds], by tee id, from the states saved on their
     * courses. Tees whose course has no off-season, has no usable state saved, or no
     * longer exists are absent. Never looks anything up.
     */
    suspend fun rulesByTee(teeIds: Collection<Long>): Map<Long, SeasonRule> {
        val ruleByCourse = HashMap<Long, SeasonRule?>()
        val rules = LinkedHashMap<Long, SeasonRule>()
        for (teeId in teeIds.distinct()) {
            val courseId = courseRepository.getTeeById(teeId)?.courseId ?: continue
            if (courseId !in ruleByCourse) {
                ruleByCourse[courseId] = courseRepository.getCourseById(courseId)?.let { course ->
                    SeasonSchedule.ruleFor(course.state, centreOfGreens(courseId)?.first)
                }
            }
            ruleByCourse[courseId]?.let { rules[teeId] = it }
        }
        return rules
    }

    /**
     * Looks up and saves the state of every course behind [teeIds] that has none saved
     * and has at least one green with coordinates.
     *
     * Only answers that can be trusted are saved: a recognised US state (or District of
     * Columbia), or a place outside the United States. Anything else is left for another
     * time. A lookup that fails or takes longer than [LOOKUP_TIMEOUT_MS] ends the call,
     * so being offline costs a single timeout.
     *
     * @return true when at least one state was saved.
     */
    suspend fun fillMissingStates(teeIds: Collection<Long>): Boolean {
        val courseIds = teeIds.distinct().mapNotNull { courseRepository.getTeeById(it)?.courseId }.distinct()
        var savedAny = false
        for (courseId in courseIds) {
            val course = courseRepository.getCourseById(courseId) ?: continue
            if (!course.state.isNullOrBlank()) continue
            val centre = centreOfGreens(courseId) ?: continue
            val place = lookUp(centre.first, centre.second) ?: break
            val state = place.stateToSave() ?: continue
            courseRepository.updateCourse(course.copy(state = state))
            savedAny = true
        }
        return savedAny
    }

    /** The text to save for this answer, or null when the answer is not good enough to keep. */
    private fun LookedUpPlace.stateToSave(): String? {
        val name = region?.takeIf { it.isNotBlank() } ?: return null
        return if (inUnitedStates && SeasonSchedule.stateCode(name) == null) null else name
    }

    private suspend fun lookUp(latitude: Double, longitude: Double): LookedUpPlace? =
        try {
            withTimeoutOrNull(LOOKUP_TIMEOUT_MS) { stateLookup.placeAt(latitude, longitude) }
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
