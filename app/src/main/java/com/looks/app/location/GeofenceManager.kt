package com.looks.app.location

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.looks.app.data.Place

object GeofenceManager {
    private const val MAX_GEOFENCES = 30

    fun sync(context: Context, cid: String, uid: String, places: List<Place>) {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val client: GeofencingClient = LocationServices.getGeofencingClient(context)
        val pendingIntent = pendingIntent(context, cid, uid)
        client.removeGeofences(pendingIntent).addOnCompleteListener {
            val active = places
                .asSequence()
                .filter { place ->
                    place.memberUids.isEmpty() || uid in place.memberUids
                }
                .filter { it.notifyEnter || it.notifyExit }
                .take(MAX_GEOFENCES)
                .map { place ->
                    var transitions = 0
                    if (place.notifyEnter) transitions = transitions or Geofence.GEOFENCE_TRANSITION_ENTER
                    if (place.notifyExit) transitions = transitions or Geofence.GEOFENCE_TRANSITION_EXIT
                    Geofence.Builder()
                        .setRequestId(place.id)
                        .setCircularRegion(
                            place.lat,
                            place.lng,
                            place.radiusM.coerceIn(100f, 1000f),
                        )
                        .setExpirationDuration(Geofence.NEVER_EXPIRE)
                        .setTransitionTypes(transitions)
                        .setNotificationResponsiveness(60_000)
                        .build()
                }
                .toList()

            if (active.isEmpty()) return@addOnCompleteListener
            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0)
                .addGeofences(active)
                .build()
            runCatching {
                client.addGeofences(request, pendingIntent)
                    .addOnFailureListener { error ->
                        Log.w("LooksGeofence", "register failed: ${error.message}")
                    }
            }.onFailure { error ->
                Log.w("LooksGeofence", "register threw: ${error.message}")
            }
        }
    }

    fun pendingIntent(context: Context, cid: String, uid: String): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java).apply {
            action = "com.looks.app.GEOFENCE.$cid.$uid"
            putExtra(GeofenceReceiver.EXTRA_CID, cid)
            putExtra(GeofenceReceiver.EXTRA_UID, uid)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
        return PendingIntent.getBroadcast(context, 31, intent, flags)
    }
}
