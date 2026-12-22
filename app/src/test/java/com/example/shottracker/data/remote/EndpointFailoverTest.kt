package com.example.shottracker.data.remote

import com.example.shottracker.data.remote.dto.OverpassResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * Tests for [withEndpointFailover] and [OverpassResponse.requireUsable] — the policy
 * that keeps course search working when individual public Overpass servers are busy
 * or broken.
 */
class EndpointFailoverTest {

    private val endpoints = listOf("a", "b", "c")

    @Test
    fun `returns the first endpoint's result without touching the others`() = runTest {
        val tried = mutableListOf<String>()
        val result = withEndpointFailover(endpoints) { url ->
            tried += url
            "ok-$url"
        }
        assertEquals("ok-a", result)
        assertEquals(listOf("a"), tried)
    }

    @Test
    fun `falls through to the next endpoint when one fails`() = runTest {
        val tried = mutableListOf<String>()
        val result = withEndpointFailover(endpoints) { url ->
            tried += url
            if (url == "a") throw IOException("502 at capacity")
            "ok-$url"
        }
        assertEquals("ok-b", result)
        assertEquals(listOf("a", "b"), tried)
    }

    @Test
    fun `makes a second pass when every endpoint failed the first time`() = runTest {
        // Reproduces the reported bug: the main server is at capacity and the mirrors
        // are broken, so a single pass fails — but the main server recovers moments later.
        val tried = mutableListOf<String>()
        val result = withEndpointFailover(endpoints, rounds = 2) { url ->
            tried += url
            if (tried.size <= endpoints.size) throw IOException("busy")
            "ok-$url"
        }
        assertEquals("ok-a", result)
        assertEquals(listOf("a", "b", "c", "a"), tried)
    }

    @Test
    fun `gives up after all rounds and reports the last failure as the cause`() = runTest {
        var attempts = 0
        val last = IOException("last failure")
        try {
            withEndpointFailover(endpoints, rounds = 2) { url ->
                attempts++
                throw if (attempts == endpoints.size * 2) last else IOException("fail $url")
            }
            fail("expected CourseServiceUnavailableException")
        } catch (e: CourseServiceUnavailableException) {
            assertEquals(6, attempts)
            assertSame(last, e.cause)
        }
    }

    @Test
    fun `reports each failure to the observer`() = runTest {
        val seen = mutableListOf<String>()
        withEndpointFailover(
            endpoints,
            onFailure = { url, e -> seen += "$url:${e.message}" }
        ) { url ->
            if (url != "c") throw IOException("down")
            "ok"
        }
        assertEquals(listOf("a:down", "b:down"), seen)
    }

    @Test
    fun `cancellation stops immediately instead of trying other endpoints`() = runTest {
        var attempts = 0
        try {
            withEndpointFailover(endpoints) {
                attempts++
                throw CancellationException("user left the screen")
            }
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertEquals(1, attempts)
        }
    }

    @Test
    fun `a response carrying an Overpass runtime error is rejected`() {
        // Overpass answers HTTP 200 with a "remark" and no data when a query times out
        // or runs out of memory. That must count as a failure, not as "no courses here".
        val response = OverpassResponse(
            elements = emptyList(),
            remark = "runtime error: Query timed out in \"query\" at line 3 after 91 seconds."
        )
        try {
            response.requireUsable()
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("timed out"))
        }
    }

    @Test
    fun `a normal response passes through unchanged`() {
        val response = OverpassResponse(elements = emptyList(), remark = null)
        assertSame(response, response.requireUsable())
    }

    @Test
    fun `gives up at the overall deadline instead of waiting on every server`() = runTest {
        val tried = mutableListOf<String>()
        try {
            withEndpointFailover(endpoints, overallTimeoutMs = 150_000) { url ->
                tried += url
                delay(60_000) // a server that hangs, then fails
                throw IOException("timeout from $url")
            }
            fail("expected CourseServiceUnavailableException")
        } catch (e: CourseServiceUnavailableException) {
            // Two full attempts, and a third cut short at the deadline.
            assertEquals(listOf("a", "b", "c"), tried)
            assertEquals("timeout from b", e.cause?.message)
        }
    }

    @Test
    fun `a slow success inside the deadline is still returned`() = runTest {
        val result = withEndpointFailover(endpoints, overallTimeoutMs = 150_000) { url ->
            delay(100_000)
            "ok-$url"
        }
        assertEquals("ok-a", result)
    }
}
