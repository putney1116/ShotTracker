package com.example.shottracker.domain.geo

/**
 * What a lookup found at a point on the map.
 *
 * @property region the state's name; outside the United States, the province or, failing
 *   that, the country. Null when nothing is known about the point.
 * @property inUnitedStates whether the point is in the United States.
 */
data class LookedUpPlace(val region: String?, val inUnitedStates: Boolean)

/** Finds which state a point on the map is in. */
fun interface StateLookup {
    /**
     * What is at the point, or null when the lookup itself failed (no connection, an
     * error) and is worth trying again later.
     */
    suspend fun placeAt(latitude: Double, longitude: Double): LookedUpPlace?
}
