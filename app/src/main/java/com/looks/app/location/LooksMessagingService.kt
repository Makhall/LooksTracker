package com.looks.app.location

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.looks.app.data.CircleCommand
import com.looks.app.data.CommandRepository
import com.looks.app.data.CommandTypes
import com.looks.app.data.DeviceTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LooksMessagingService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        scope.launch {
            DeviceTokens.store(applicationContext, uid, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val type = data["type"] ?: return
        val cid = data["cid"].orEmpty()
        val fromUid = data["fromUid"].orEmpty()
        val commandId = data["cmdId"].orEmpty()
        if (commandId.isBlank() || cid.isBlank() || fromUid.isBlank()) return

        when (type) {
            CommandTypes.RING -> {
                val command = CircleCommand(
                    id = commandId,
                    type = CommandTypes.RING,
                    fromUid = fromUid,
                    fromName = data["fromName"],
                    cid = cid,
                    timestamp = data["ts"]?.toLongOrNull() ?: System.currentTimeMillis(),
                    status = "pending",
                )
                RingCoordinator.handle(applicationContext, command)
            }
            CommandTypes.LOCATE_NOW -> {
                if (TrackingPreferences.isEnabled(applicationContext)) {
                    TrackingService.requestLocateNow(applicationContext)
                }
            }
        }
        scope.launch {
            runCatching {
                val targetUid = FirebaseAuth.getInstance().currentUser?.uid
                if (targetUid != null && type != CommandTypes.RING) {
                    CommandRepository().markDone(targetUid, commandId)
                }
            }
        }
    }
}
