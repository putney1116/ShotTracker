package com.example.shottracker.data.remote.api

import com.example.shottracker.data.remote.dto.OverpassResponse
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import retrofit2.http.Url

interface OverpassApiService {

    @FormUrlEncoded
    @POST("interpreter")
    suspend fun query(@Field("data") data: String): OverpassResponse

    /** Query a specific interpreter endpoint (used to rotate across mirrors on failure). */
    @FormUrlEncoded
    @POST
    suspend fun queryUrl(@Url url: String, @Field("data") data: String): OverpassResponse

    companion object {
        const val BASE_URL = "https://overpass-api.de/api/"

        /**
         * Interpreter endpoints tried in order (see `withEndpointFailover`).
         *
         * Ordered by observed reliability (Dec 2026): the OSM France instance answered
         * the full search query in 1-4s every time; the main server is "at capacity"
         * (502) roughly half the time and takes ~40s when it does answer; the VK Maps
         * instance is intermittent. The last two were returning an HTML database-error
         * page with HTTP 200 at the time of writing and are kept only as last resorts
         * in case they recover.
         */
        val ENDPOINTS = listOf(
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter"
        )
    }
}
