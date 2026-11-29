package com.looks.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.looks.app.data.PlaceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handle(appContext, intent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val transition = event.geofenceTransition
        if (transition != Geofence.GEOFENCE_TRANSITION_ENTER &&
            transition != Geofence.GEOFENCE_TRANSITION_EXIT
        ) {
            return
        }

        val cid = intent.getStringExtra(EXTRA_CID) ?: return
        val uid = intent.getStringExtra(EXTRA_UID) ?: return
        val entered = transition == Geofence.GEOFENCE_TRANSITION_ENTER
        val repository = PlaceRepository()
        val displayName = TrackingPreferences.session(context)?.displayName

        event.triggeringGeofences.orEmpty().forEach { geofence ->
            val place = repository.getPlace(cid, geofence.requestId) ?: return@forEach
            PlaceAlertDispatcher.dispatch(
                context = context,
                cid = cid,
                uid = uid,
                place = place,
                entered = entered,
                displayName = displayName,
            )
        }
    }

    companion object {
        const val EXTRA_CID = "cid"
        const val EXTRA_UID = "uid"
    }
}
