package com.looks.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        if (!TrackingPreferences.isEnabled(context)) return
        if (TrackingPreferences.session(context) == null) return
        if (TrackingService.status.value.running) return

        // Android does not allow starting a location foreground service from
        // the background. Remind the user and resume after they open the app.
        LooksNotifications.showResumeNotification(context)
    }
}
