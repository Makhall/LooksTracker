package com.looks.app.location

import android.content.Context
import android.util.Log
import com.looks.app.data.FirebaseDatabaseProvider
import com.looks.app.data.Place

/**
 * Single path for place transition side effects so the system geofence receiver
 * and the in-service location check cannot produce duplicate alerts.
 */
object PlaceAlertDispatcher {
    private const val PREFS = "looks_geofence"
    private const val DEDUPE_MS = 10 * 60_000L

    fun dispatch(
        context: Context,
        cid: String,
        uid: String,
        place: Place,
        entered: Boolean,
        displayName: String?,
    ): Boolean {
        if (place.memberUids.isNotEmpty() && uid !in place.memberUids) return false
        if (entered && !place.notifyEnter) return false
        if (!entered && !place.notifyExit) return false

        val now = System.currentTimeMillis()
        val eventType = if (entered) "geofence_enter" else "geofence_exit"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dedupeKey = "last_${cid}_${place.id}_$eventType"
        if (now - prefs.getLong(dedupeKey, 0L) < DEDUPE_MS) return false
        prefs.edit().putLong(dedupeKey, now).apply()
        Log.i("LooksGeofence", "dispatch $eventType ${place.name} uid=$uid")

        PlaceNotifications.showGeofence(
            context = context,
            place = place,
            entered = entered,
            displayName = displayName,
        )

        val eventId = "${place.id}_${eventType}_$now"
        val data = mapOf(
            "type" to eventType,
            "actorUid" to uid,
            "targetUid" to uid,
            "placeId" to place.id,
            "ts" to now,
            "data" to mapOf(
                "placeName" to place.name,
                "lat" to place.lat,
                "lng" to place.lng,
            ),
        )
        FirebaseDatabaseProvider.get()
            .getReference("events/$cid/$eventId")
            .setValue(data)
        return true
    }

    fun readInside(context: Context, cid: String, placeId: String): Boolean? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = insideKey(cid, placeId)
        return if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    }

    fun writeInside(context: Context, cid: String, placeId: String, inside: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(insideKey(cid, placeId), inside)
            .apply()
    }

    private fun insideKey(cid: String, placeId: String) = "inside_${cid}_$placeId"
}
