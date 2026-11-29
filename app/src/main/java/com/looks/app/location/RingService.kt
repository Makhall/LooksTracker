package com.looks.app.location

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.looks.app.data.CommandRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RingService : Service() {
    private val playback by lazy { RingPlayback(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeCommandId: String? = null
    private var activeTargetUid: String? = null
    private val stopRunnable = Runnable { stopRing() }

    override fun onCreate() {
        super.onCreate()
        RingNotifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRing()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) {
            stopSelf()
            return START_NOT_STICKY
        }

        val commandId = intent.getStringExtra(EXTRA_COMMAND_ID).orEmpty()
        val fromName = intent.getStringExtra(EXTRA_FROM_NAME).orEmpty()
            .ifBlank { "A circle member" }
        val fromUid = intent.getStringExtra(EXTRA_FROM_UID).orEmpty()
        val cid = intent.getStringExtra(EXTRA_CID).orEmpty()
        val targetUid = intent.getStringExtra(EXTRA_TARGET_UID).orEmpty()
        if (commandId.isBlank() || cid.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        activeCommandId = commandId
        activeTargetUid = targetUid
        try {
            ServiceCompat.startForeground(
                this,
                RingNotifications.RING_NOTIFICATION_ID,
                RingNotifications.ringNotification(
                    context = this,
                    fromName = fromName,
                    fromUid = fromUid,
                    cid = cid,
                    commandId = commandId,
                ),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                },
            )
        } catch (error: Exception) {
            Log.w("LooksRing", "Could not start ring foreground service: ${error.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        playback.start()
        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, RING_DURATION_MS)

        if (targetUid.isNotBlank()) {
            scope.launch {
                runCatching {
                    CommandRepository().markDone(targetUid, commandId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(stopRunnable)
        playback.stop()
        scope.cancel()
        RingNotifications.cancel(this)
        super.onDestroy()
    }

    private fun stopRing() {
        handler.removeCallbacks(stopRunnable)
        playback.stop()
        RingNotifications.cancel(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.looks.app.action.RING_START"
        const val ACTION_STOP = "com.looks.app.action.RING_STOP"
        const val EXTRA_COMMAND_ID = "ring_command_id"
        const val EXTRA_FROM_UID = "ring_from_uid"
        const val EXTRA_FROM_NAME = "ring_from_name"
        const val EXTRA_CID = "ring_cid"
        const val EXTRA_TARGET_UID = "ring_target_uid"
        private const val RING_DURATION_MS = 30_000L

        fun start(
            context: Context,
            commandId: String,
            fromUid: String,
            fromName: String,
            cid: String,
            targetUid: String,
        ): Boolean {
            val intent = Intent(context, RingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_COMMAND_ID, commandId)
                putExtra(EXTRA_FROM_UID, fromUid)
                putExtra(EXTRA_FROM_NAME, fromName)
                putExtra(EXTRA_CID, cid)
                putExtra(EXTRA_TARGET_UID, targetUid)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.onFailure { error ->
                Log.w("LooksRing", "Could not start ring service: ${error.message}")
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, RingService::class.java).apply {
                        action = ACTION_STOP
                    },
                )
            }
        }
    }
}
