package com.looks.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log

/**
 * Debug-only location injector for emulator tests.
 *
 * Usage:
 *   adb shell appops set com.looks.app android:mock_location allow
 *   adb shell am broadcast -a com.looks.app.debug.SET_MOCK_LOCATION \
 *     -p com.looks.app --ed lat 53.36 --ed lng -6.26
 */
@Suppress("DEPRECATION")
class MockLocationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(LocationManager::class.java) ?: return
        when (intent.action) {
            ACTION_SET -> {
                val lat = intent.getDoubleExtra("lat", Double.NaN)
                val lng = intent.getDoubleExtra("lng", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) return

                runCatching {
                    manager.addTestProvider(
                        LocationManager.GPS_PROVIDER,
                        false,
                        false,
                        false,
                        false,
                        true,
                        true,
                        true,
                        Criteria.POWER_LOW,
                        Criteria.ACCURACY_FINE,
                    )
                }.onFailure {
                    Log.d(TAG, "GPS test provider already present")
                }

                manager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
                val location = Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = lat
                    longitude = lng
                    accuracy = 5f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                manager.setTestProviderLocation(LocationManager.GPS_PROVIDER, location)
                Log.i(TAG, "Injected mock location $lat,$lng")
            }

            ACTION_CLEAR -> {
                runCatching {
                    manager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false)
                    manager.removeTestProvider(LocationManager.GPS_PROVIDER)
                }
            }
        }
    }

    private companion object {
        const val TAG = "LooksMockLocation"
        const val ACTION_SET = "com.looks.app.debug.SET_MOCK_LOCATION"
        const val ACTION_CLEAR = "com.looks.app.debug.CLEAR_MOCK_LOCATION"
    }
}
