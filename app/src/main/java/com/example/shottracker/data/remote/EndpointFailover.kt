package com.example.shottracker.data.remote

import com.example.shottracker.data.remote.dto.OverpassResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Thrown when every endpoint failed on every pass. The message is written for the
 * user: callers surface it directly in the UI.
 */
class CourseServiceUnavailableException(cause: Throwable?) : IOException(
    "Couldn't reach the course data servers. Check your connection and try again in a minute.",
    cause
)

/**
 * Runs [attempt] against each of [endpoints] in order until one succeeds, making up
 * to [rounds] passes over the whole list.
 *
 * Public Overpass servers fail in two ways that a single pass does not survive: the
 * main server is often briefly "at capacity" (502/504), and mirrors can be broken for
 * days while still answering HTTP 200 with an error page. A short pause separates
 * endpoints, and a longer one separates passes so a busy server has time to recover.
 *
 * Cancellation is never swallowed: it propagates immediately.
 *
 * @throws CourseServiceUnavailableException when nothing succeeded; its cause is the
 *   last failure seen.
 */
internal suspend fun <T> withEndpointFailover(
    endpoints: List<String>,
    rounds: Int = 2,
    pauseBetweenEndpointsMs: Long = 500,
    pauseBetweenRoundsMs: Long = 3_000,
    onFailure: (url: String, error: Exception) -> Unit = { _, _ -> },
    attempt: suspend (url: String) -> T,
): T {
    require(endpoints.isNotEmpty()) { "endpoints must not be empty" }
    require(rounds >= 1) { "rounds must be at least 1" }

    var lastError: Exception? = null
    for (round in 0 until rounds) {
        if (round > 0) delay(pauseBetweenRoundsMs)
        for ((index, url) in endpoints.withIndex()) {
            if (index > 0) delay(pauseBetweenEndpointsMs)
            try {
                return attempt(url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                onFailure(url, e)
            }
        }
    }
    throw CourseServiceUnavailableException(lastError)
}

/**
 * Overpass answers HTTP 200 with a `remark` (and little or no data) when a query
 * times out or runs out of memory. Treat that as a failure so the caller moves on to
 * another server instead of reporting "no courses found".
 */
fun OverpassResponse.requireUsable(): OverpassResponse {
    val problem = remark
    if (problem != null && problem.contains("runtime error", ignoreCase = true)) {
        throw IOException("Overpass $problem")
    }
    return this
}
