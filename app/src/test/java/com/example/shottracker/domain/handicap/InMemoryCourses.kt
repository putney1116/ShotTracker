package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.geo.LookedUpPlace
import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.model.Course
import com.example.shottracker.domain.model.HoleInfo
import com.example.shottracker.domain.model.Tee
import com.example.shottracker.domain.repository.CourseRepository
import com.example.shottracker.feature.createcourse.FakeCourseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Courses, tees and greens held in memory; everything else behaves like the shared fake. */
class InMemoryCourses : CourseRepository by FakeCourseRepository() {
    private val courseList = MutableStateFlow<List<Course>>(emptyList())
    val tees = mutableMapOf<Long, Tee>()
    val holes = mutableMapOf<Long, List<HoleInfo>>()

    /** Every course passed to [updateCourse], in order. */
    val updates = mutableListOf<Course>()

    /** Emits again whenever a course is added or updated, as the database does. */
    override fun getAllCourses(): Flow<List<Course>> = courseList
    override suspend fun getCourseById(courseId: Long): Course? = courseList.value.find { it.id == courseId }
    override suspend fun getTeeById(teeId: Long): Tee? = tees[teeId]
    override fun getTeesForCourse(courseId: Long): Flow<List<Tee>> =
        flowOf(tees.values.filter { it.courseId == courseId })
    override fun getHolesForCourse(courseId: Long): Flow<List<HoleInfo>> =
        flowOf(holes[courseId] ?: emptyList())

    override suspend fun updateCourse(course: Course) {
        updates += course
        courseList.value = courseList.value.map { if (it.id == course.id) course else it }
    }

    /** Adds a course with a green at each given point and, unless told otherwise, one tee (id = courseId * 10). */
    fun add(
        courseId: Long,
        state: String?,
        vararg greens: Pair<Double, Double>,
        teeIds: List<Long> = listOf(courseId * 10),
    ) {
        courseList.value = courseList.value + Course(id = courseId, name = "Course $courseId", state = state)
        teeIds.forEach { tees[it] = Tee(id = it, courseId = courseId, name = "Tee $it") }
        holes[courseId] = greens.mapIndexed { i, (lat, lng) ->
            HoleInfo(courseId = courseId, holeNumber = i + 1, par = 4, greenCenterLat = lat, greenCenterLng = lng)
        }
    }
}

/** Answers every lookup with [answer] (null = the lookup failed) and remembers where it was asked about. */
class RecordingLookup(private val answer: LookedUpPlace?) : StateLookup {
    val calls = mutableListOf<Pair<Double, Double>>()
    override suspend fun placeAt(latitude: Double, longitude: Double): LookedUpPlace? {
        calls += latitude to longitude
        return answer
    }
}

val MASSACHUSETTS = LookedUpPlace(region = "Massachusetts", inUnitedStates = true)
