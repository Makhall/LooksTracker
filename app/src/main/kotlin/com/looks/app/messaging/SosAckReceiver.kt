package com.looks.app.messaging

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.looks.app.data.WorkerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SosAckReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val circleId = intent.getStringExtra(EXTRA_CIRCLE_ID) ?: return
    val eventId = intent.getStringExtra(EXTRA_EVENT_ID) ?: return
    val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)

    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        WorkerClient().ackSos(circleId, eventId)
        NotificationManagerCompat.from(context).cancel(notificationId)
      } catch (_: Throwable) {
        // Leave the notification in place so the user can retry.
      } finally {
        pending.finish()
      }
    }
  }

  companion object {
    const val EXTRA_CIRCLE_ID = "circleId"
    const val EXTRA_EVENT_ID = "eventId"
    const val EXTRA_NOTIFICATION_ID = "notificationId"
  }
}
