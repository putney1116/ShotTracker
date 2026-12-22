package com.example.shottracker.core.geo

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import com.example.shottracker.domain.geo.LookedUpPlace
import com.example.shottracker.domain.geo.StateLookup
import com.example.shottracker.domain.model.GpsLocation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Converts a zip code or place name (e.g. "60515" or "Naperville, IL") into coordinates using
 * Android's built-in [Geocoder]. Returns null if the device geocoder is unavailable, there's no
 * network, or nothing matched. Never throws.
 *
 * Also answers which state a point is in ([placeAt]), for the handicap season of a course.
 */
@Singleton
class GeocodingService @Inject constructor(
    @ApplicationContext private val context: Context
) : StateLookup {

    /**
     * What is at a point, with names in English whatever the phone's language. Null if
     * the lookup failed (no geocoder, no connection, an error). Never throws.
     */
    override suspend fun placeAt(latitude: Double, longitude: Double): LookedUpPlace? {
        if (!Geocoder.isPresent()) {
            Log.w("GeocodingService", "Geocoder not present on device")
            return null
        }
        val geocoder = Geocoder(context, Locale.US)
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            reverseAsync(geocoder, latitude, longitude)
        } else {
            reverseBlocking(geocoder, latitude, longitude)
        } ?: return null
        val address = addresses.firstOrNull() ?: return LookedUpPlace(region = null, inUnitedStates = false)
        Log.d("GeocodingService", "placeAt: country=${address.countryCode} adminArea=${address.adminArea}")
        val inUnitedStates = address.countryCode == "US"
        val region = if (inUnitedStates) address.adminArea else address.adminArea ?: address.countryName
        return LookedUpPlace(region, inUnitedStates)
    }

    /** The addresses at a point (possibly none), or null when the lookup failed. */
    private suspend fun reverseAsync(geocoder: Geocoder, latitude: Double, longitude: Double): List<Address>? =
        suspendCancellableCoroutine { cont ->
            try {
                geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        cont.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        Log.w("GeocodingService", "reverse geocode error: $errorMessage")
                        cont.resume(null)
                    }
                })
            } catch (e: Exception) {
                Log.w("GeocodingService", "reverseAsync failed", e)
                cont.resume(null)
            }
        }

    @Suppress("DEPRECATION")
    private suspend fun reverseBlocking(geocoder: Geocoder, latitude: Double, longitude: Double): List<Address>? =
        withContext(Dispatchers.IO) {
            try {
                geocoder.getFromLocation(latitude, longitude, 1) ?: emptyList()
            } catch (e: Exception) {
                Log.w("GeocodingService", "reverseBlocking failed", e)
                null
            }
        }

    suspend fun geocode(query: String): GpsLocation? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        if (!Geocoder.isPresent()) {
            Log.w("GeocodingService", "Geocoder not present on device")
            return null
        }
        val geocoder = Geocoder(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocodeAsync(geocoder, trimmed)
        } else {
            geocodeBlocking(geocoder, trimmed)
        }
    }

    private suspend fun geocodeAsync(geocoder: Geocoder, query: String): GpsLocation? =
        suspendCancellableCoroutine { cont ->
            try {
                geocoder.getFromLocationName(query, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        cont.resume(addresses.firstOrNull()?.toGps())
                    }

                    override fun onError(errorMessage: String?) {
                        Log.w("GeocodingService", "geocode error: $errorMessage")
                        cont.resume(null)
                    }
                })
            } catch (e: Exception) {
                Log.w("GeocodingService", "geocodeAsync failed", e)
                cont.resume(null)
            }
        }

    @Suppress("DEPRECATION")
    private suspend fun geocodeBlocking(geocoder: Geocoder, query: String): GpsLocation? =
        withContext(Dispatchers.IO) {
            try {
                geocoder.getFromLocationName(query, 1)?.firstOrNull()?.toGps()
            } catch (e: Exception) {
                Log.w("GeocodingService", "geocodeBlocking failed", e)
                null
            }
        }

    private fun Address.toGps() = GpsLocation(latitude = latitude, longitude = longitude)
}
