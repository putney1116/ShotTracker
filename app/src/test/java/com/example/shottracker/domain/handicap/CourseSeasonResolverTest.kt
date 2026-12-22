package com.example.shottracker.domain.handicap

import com.example.shottracker.domain.geo.LookedUpPlace
import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.model.Tee
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSeasonResolverTest {

    private val boston = 42.3 to -71.1

    // --- rulesByTee: reads what is saved, never looks anything up ---

    @Test
    fun `a saved state gives the rule`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "Nebraska", 40.9 to -100.2) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertEquals("Nebraska", rules[10L]?.regionName)
        assertEquals("Nov 16 – Mar 14", rules[10L]?.offSeason?.label)
        assertTrue(lookup.calls.isEmpty())
    }

    @Test
    fun `reading the rules never looks a state up`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        val rules = CourseSeasonResolver(courses, lookup).rulesByTee(listOf(10L))

        assertTrue(rules.isEmpty())
        assertTrue(lookup.calls.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `a tee or course that no longer exists gives no rule`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, "MA", boston)
            tees[50L] = Tee(id = 50L, courseId = 99L, name = "Orphan")
        }
        val resolver = CourseSeasonResolver(courses, RecordingLookup(null))

        val rules = resolver.rulesByTee(listOf(404L, 50L, 10L))

        assertEquals(setOf(10L), rules.keys)
        assertNull(rules[404L])
        assertFalse(resolver.fillMissingStates(listOf(404L, 50L, 10L)))
    }

    @Test
    fun `two tees of one course get the same rule`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "MA", boston, teeIds = listOf(10L, 11L)) }

        val rules = CourseSeasonResolver(courses, RecordingLookup(null)).rulesByTee(listOf(10L, 11L, 10L))

        assertEquals(setOf(10L, 11L), rules.keys)
    }

    @Test
    fun `Nevada uses the latitude of the greens`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, "NV", 36.2 to -115.2)
            add(2, "NV", 39.5 to -119.8)
        }

        val rules = CourseSeasonResolver(courses, RecordingLookup(null)).rulesByTee(listOf(10L, 20L))

        assertEquals(setOf(20L), rules.keys)
        assertEquals("northern Nevada", rules[20L]?.regionName)
    }

    // --- fillMissingStates: looks up and saves the states that are missing ---

    // --- fillMissingState: one course, by id, for when a course has just been added ---

    @Test
    fun `a newly added course is filled in by id even before it has a tee`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston, teeIds = emptyList()) }
        val resolver = CourseSeasonResolver(courses, RecordingLookup(MASSACHUSETTS))

        assertTrue(resolver.fillMissingState(1))

        assertEquals(listOf("Massachusetts"), courses.updates.map { it.state })
    }

    @Test
    fun `filling in one course leaves a saved state alone`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "NH", boston) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        assertFalse(CourseSeasonResolver(courses, lookup).fillMissingState(1))

        assertTrue(lookup.calls.isEmpty())
        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `filling in a course that does not exist or whose lookup fails saves nothing`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston) }
        val resolver = CourseSeasonResolver(courses, RecordingLookup(null))

        assertFalse(resolver.fillMissingState(99))
        assertFalse(resolver.fillMissingState(1))

        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `a missing state is looked up at the centre of the greens and saved`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, 42.0 to -71.0, 42.2 to -71.4) }
        val lookup = RecordingLookup(MASSACHUSETTS)
        val resolver = CourseSeasonResolver(courses, lookup)

        assertTrue(resolver.fillMissingStates(listOf(10L)))

        assertEquals(1, lookup.calls.size)
        assertEquals(42.1, lookup.calls[0].first, 1e-9)
        assertEquals(-71.2, lookup.calls[0].second, 1e-9)
        assertEquals(listOf("Massachusetts"), courses.updates.map { it.state })
        assertEquals("Nov 15 – Mar 31", resolver.rulesByTee(listOf(10L))[10L]?.offSeason?.label)
    }

    @Test
    fun `a blank state counts as missing`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "  ", boston) }
        val resolver = CourseSeasonResolver(courses, RecordingLookup(MASSACHUSETTS))

        assertTrue(resolver.fillMissingStates(listOf(10L)))

        assertEquals("Massachusetts", resolver.rulesByTee(listOf(10L))[10L]?.regionName)
    }

    @Test
    fun `nothing is looked up when every state is saved`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "MA", boston) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        assertFalse(CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L)))

        assertTrue(lookup.calls.isEmpty())
    }

    @Test
    fun `a place outside the United States is saved and gives no rule`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, 43.7 to -79.4) }
        val resolver = CourseSeasonResolver(courses, RecordingLookup(LookedUpPlace("Ontario", inUnitedStates = false)))

        assertTrue(resolver.fillMissingStates(listOf(10L)))

        assertEquals(listOf("Ontario"), courses.updates.map { it.state })
        assertTrue(resolver.rulesByTee(listOf(10L)).isEmpty())
    }

    @Test
    fun `a United States answer that is not a state is not saved`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, null, boston)
            add(2, null, boston)
        }
        val lookup = RecordingLookup(LookedUpPlace("United States", inUnitedStates = true))

        assertFalse(CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L, 20L)))

        assertTrue(courses.updates.isEmpty())
        // An unusable answer is not a sign of being offline: the next course is still tried.
        assertEquals(2, lookup.calls.size)
    }

    @Test
    fun `District of Columbia is accepted as a United States answer`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, 38.9 to -77.0) }
        val resolver = CourseSeasonResolver(
            courses, RecordingLookup(LookedUpPlace("District of Columbia", inUnitedStates = true))
        )

        assertTrue(resolver.fillMissingStates(listOf(10L)))

        assertEquals(listOf("District of Columbia"), courses.updates.map { it.state })
        assertTrue(resolver.rulesByTee(listOf(10L)).isEmpty())
    }

    @Test
    fun `nothing found at the point is not saved and the next course is still tried`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, null, 0.0 to 0.0)
            add(2, null, boston)
        }
        val lookup = RecordingLookup(LookedUpPlace(region = null, inUnitedStates = false))

        assertFalse(CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L, 20L)))

        assertTrue(courses.updates.isEmpty())
        assertEquals(2, lookup.calls.size)
    }

    @Test
    fun `a failed lookup saves nothing`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston) }

        assertFalse(CourseSeasonResolver(courses, RecordingLookup(null)).fillMissingStates(listOf(10L)))

        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `after one failed lookup the remaining courses are not looked up`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, null, boston)
            add(2, null, boston)
        }
        val lookup = RecordingLookup(null)

        CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L, 20L))

        assertEquals(1, lookup.calls.size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `a lookup that never answers is abandoned after three seconds`() = runTest {
        val courses = InMemoryCourses().apply {
            add(1, null, boston)
            add(2, null, boston)
        }
        var calls = 0
        val neverAnswers = StateLookup { _, _ ->
            calls++
            awaitCancellation()
        }

        assertFalse(CourseSeasonResolver(courses, neverAnswers).fillMissingStates(listOf(10L, 20L)))

        assertTrue(courses.updates.isEmpty())
        assertEquals(1, calls)
        assertEquals(3_000L, currentTime)
    }

    @Test
    fun `a lookup that throws is treated as failed`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston) }
        val throws = StateLookup { _, _ -> throw IllegalStateException("geocoder broke") }

        assertFalse(CourseSeasonResolver(courses, throws).fillMissingStates(listOf(10L)))

        assertTrue(courses.updates.isEmpty())
    }

    @Test
    fun `a course without green coordinates is not looked up`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        assertFalse(CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L)))

        assertTrue(lookup.calls.isEmpty())
    }

    @Test
    fun `a typed state is never overwritten`() = runTest {
        val courses = InMemoryCourses().apply { add(1, "Gibberish", boston) }
        val lookup = RecordingLookup(MASSACHUSETTS)
        val resolver = CourseSeasonResolver(courses, lookup)

        assertFalse(resolver.fillMissingStates(listOf(10L)))

        assertTrue(lookup.calls.isEmpty())
        assertTrue(courses.updates.isEmpty())
        assertTrue(resolver.rulesByTee(listOf(10L)).isEmpty())
    }

    @Test
    fun `two tees of one course share one lookup`() = runTest {
        val courses = InMemoryCourses().apply { add(1, null, boston, teeIds = listOf(10L, 11L)) }
        val lookup = RecordingLookup(MASSACHUSETTS)

        CourseSeasonResolver(courses, lookup).fillMissingStates(listOf(10L, 11L, 10L))

        assertEquals(1, lookup.calls.size)
        assertEquals(1, courses.updates.size)
    }
}
