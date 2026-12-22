package com.example.shottracker.domain.geo

/** Finds which state a point on the map is in. */
fun interface StateLookup {
    /**
     * The name of the state (or, outside the US, the province or country) at the point,
     * or null when the lookup failed or found nothing there.
     */
    suspend fun stateAt(latitude: Double, longitude: Double): String?
}
