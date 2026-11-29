package com.looks.app.location

import android.content.Context
import android.location.Geocoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * On-device reverse geocoding. Nothing leaves the device for this lookup; the
 * platform Geocoder may use its own network service, but the app does not call
 * a paid API and does not persist the address to Firebase.
 */
class AddressResolver(context: Context) {
    private val appContext = context.applicationContext
    private val geocoder = Geocoder(appContext, Locale.getDefault())
    private val cache = LinkedHashMap<String, String>(16, 0.75f, true)

    @Suppress("DEPRECATION")
    suspend fun resolve(latitude: Double, longitude: Double): String? {
        val key = key(latitude, longitude)
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        if (!Geocoder.isPresent()) return null

        val address = withContext(Dispatchers.IO) {
            withTimeoutOrNull(TIMEOUT_MS) {
                runCatching {
                    geocoder.getFromLocation(latitude, longitude, 1)
                        ?.firstOrNull()
                        ?.let { result ->
                            result.getAddressLine(0)?.takeIf { it.isNotBlank() }
                                ?: listOfNotNull(
                                    result.locality,
                                    result.subAdminArea,
                                    result.adminArea,
                                    result.countryName,
                                ).filter { it.isNotBlank() }
                                    .distinct()
                                    .joinToString(", ")
                                    .takeIf { it.isNotBlank() }
                        }
                }.getOrNull()
            }
        } ?: return null

        synchronized(cache) {
            if (cache.size >= MAX_CACHE_ENTRIES) {
                cache.keys.firstOrNull()?.let(cache::remove)
            }
            cache[key] = address
        }
        return address
    }

    private fun key(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.4f,%.4f", latitude, longitude)

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val MAX_CACHE_ENTRIES = 64
    }
}
