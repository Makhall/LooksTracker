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
    createSosChannel()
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

  private fun createSosChannel() {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(LooksMessagingService.SOS_CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          LooksMessagingService.SOS_CHANNEL_ID,
          "SOS alerts",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Emergency alerts from family members"
        },
      )
    }
  }
}
