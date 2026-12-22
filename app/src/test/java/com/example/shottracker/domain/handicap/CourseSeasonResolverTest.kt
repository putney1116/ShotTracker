package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.model.Course
import com.example.shottracker.domain.model.HoleInfo
import com.example.shottracker.domain.model.Tee
import com.example.shottracker.domain.repository.CourseRepository
import com.example.shottracker.feature.createcourse.FakeCourseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSeasonResolverTest {

    /** Courses, tees and greens held in memory; everything else behaves like the shared fake. */
    private class Courses : CourseRepository by FakeCourseRepository() {
        val courses = mutableMapOf<Long, Course>()
        val tees = mutableMapOf<Long, Tee>()
        val holes = mutableMapOf<Long, List<HoleInfo>>()
        val updates = mutableListOf<Course>()

        override suspend fun getCourseById(courseId: Long): Course? = courses[courseId]
        override suspend fun getTeeById(teeId: Long): Tee? = tees[teeId]
        override fun getHolesForCourse(courseId: Long): Flow<List<HoleInfo>> =
            flowOf(holes[courseId] ?: emptyList())

        override suspend fun updateCourse(course: Course) {
            updates += course
            courses[course.id] = course
        }

        /** Adds a course with one tee (id = courseId * 10) and a green at each given point. */
        fun add(courseId: Long, state: String?, vararg greens: Pair<Double, Double>, teeIds: List<Long> = listOf(courseId * 10)) {
            courses[courseId] = Course(id = courseId, name = "Course $courseId", state = state)
            teeIds.forEach { tees[it] = Tee(id = it, courseId = courseId, name = "Tee $it") }
            holes[courseId] = greens.mapIndexed { i, (lat, lng) ->
                HoleInfo(courseId = courseId, holeNumber = i + 1, par = 4, greenCenterLat = lat, greenCenterLng = lng)
            }
        }
    }

    /** Answers every lookup with [answer] and remembers where it was asked about. */
    private class Lookup(private val answer: String?) : StateLookup {
        val calls = mutableListOf<Pair<Double, Double>>()
        override suspend fun stateAt(latitude: Double, longitude: Double): String? {
            calls += latitude to longitude
            return answer
        }
    }

    private val boston = 42.3 to -71.1

    @Test
    fun `a saved state gives the rule without a lookup`() = runTest {
        val courses = Courses().apply { add(1, "Nebraska", 40.9 to -100.2) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertEquals("Nebraska", rules[10L]?.regionName)
        assertEquals("Nov 16 – Mar 14", rules[10L]?.offSeason?.label)
        assertTrue(lookup.calls.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `a missing state is looked up at the centre of the greens and saved`() = runTest {
        val courses = Courses().apply { add(1, null, 42.0 to -71.0, 42.2 to -71.4) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertEquals(1, lookup.calls.size)
        assertEquals(42.1, lookup.calls[0].first, 1e-9)
        assertEquals(-71.2, lookup.calls[0].second, 1e-9)
        assertEquals(listOf("Massachusetts"), courses.updates.map { it.state })
        assertEquals("Nov 15 – Mar 31", rules[10L]?.offSeason?.label)
    }

    @Test
    fun `a blank state counts as missing`() = runTest {
        val courses = Courses().apply { add(1, "  ", boston) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertEquals(1, lookup.calls.size)
        assertEquals("Massachusetts", rules[10L]?.regionName)
    }

    @Test
    fun `a lookup answer that is not a US state is saved and gives no rule`() = runTest {
        val courses = Courses().apply { add(1, null, 43.7 to -79.4) }
        val lookup = Lookup("Ontario")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertEquals(listOf("Ontario"), courses.updates.map { it.state })
    }

    @Test
    fun `a failed lookup saves nothing and gives no rule`() = runTest {
        val courses = Courses().apply { add(1, null, boston) }

        val rules = CourseSeasonResolver(courses, Lookup(null)).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `after one failed lookup the remaining courses are not looked up`() = runTest {
        val courses = Courses().apply {
            add(1, null, boston)
            add(2, null, boston)
            add(3, "MA", boston)
        }
        val lookup = Lookup(null)

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L, 20L, 30L))

        assertEquals(1, lookup.calls.size)
        // Courses that need no lookup are still resolved.
        assertEquals(setOf(30L), rules.keys)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a lookup that never answers is abandoned after three seconds`() = runTest {
        val courses = Courses().apply {
            add(1, null, boston)
            add(2, null, boston)
        }
        var calls = 0
        val neverAnswers = StateLookup { _, _ ->
            calls++
            awaitCancellation()
        }

        val rules = CourseSeasonResolver(courses, neverAnswers).rulesByTee(listOf(10L, 20L))

        assertTrue(rules.isEmpty())
        assertTrue(courses.updates.isEmpty())
        assertEquals(1, calls)
        assertEquals(3_000L, currentTime)
    }

    @Test
    fun `a lookup that throws is treated as failed`() = runTest {
        val courses = Courses().apply { add(1, null, boston) }
        val throws = StateLookup { _, _ -> throw IllegalStateException("geocoder broke") }

        val rules = CourseSeasonResolver(courses, throws).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `a course without green coordinates is not looked up`() = runTest {
        val courses = Courses().apply { add(1, null) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertTrue(lookup.calls.isEmpty())
    }

    @Test
    fun `a typed state is never overwritten`() = runTest {
        val courses = Courses().apply { add(1, "Gibberish", boston) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertTrue(lookup.calls.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `two tees of one course share one lookup`() = runTest {
        val courses = Courses().apply { add(1, null, boston, teeIds = listOf(10L, 11L)) }
        val lookup = Lookup("Massachusetts")

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L, 11L, 10L))

        assertEquals(1, lookup.calls.size)
        assertEquals(setOf(10L, 11L), rules.keys)
    }

    @Test
    fun `a tee or course that no longer exists gives no rule`() = runTest {
        val courses = Courses().apply {
            add(1, "MA", boston)
            tees[50L] = Tee(id = 50L, courseId = 99L, name = "Orphan")
        }

        val rules = CourseSeasonResolver(courses, Lookup(null)).rulesByTee(listOf(404L, 50L, 10L))

        assertEquals(setOf(10L), rules.keys)
        assertNull(rules[404L])
    }

    @Test
    fun `Nevada uses the latitude of the greens`() = runTest {
        val courses = Courses().apply {
            add(1, "NV", 36.2 to -115.2)
            add(2, "NV", 39.5 to -119.8)
        }

        val rules = CourseSeasonResolver(courses, Lookup(null)).rulesByTee(listOf(10L, 20L))

        assertEquals(setOf(20L), rules.keys)
        assertEquals("northern Nevada", rules[20L]?.regionName)
    }
}
