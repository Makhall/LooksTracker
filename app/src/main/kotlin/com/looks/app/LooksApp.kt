package com.looks.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.looks.app.messaging.LooksMessagingService
import org.maplibre.android.MapLibre

class LooksApp : Application() {
  override fun onCreate() {
    super.onCreate()
    MapLibre.getInstance(this)
    createAlertChannel()
  }

  private fun createAlertChannel() {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(LooksMessagingService.ALERTS_CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          LooksMessagingService.ALERTS_CHANNEL_ID,
          "Place alerts",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Arrivals, departures and family alerts"
        },
      )
    }
  }

}
