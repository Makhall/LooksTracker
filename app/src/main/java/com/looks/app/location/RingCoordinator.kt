package com.looks.app.location

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleCommand
import com.looks.app.data.CommandTypes

object RingCoordinator {
    private const val PREFS = "looks_ring"
    private const val KEY_HANDLED = "handled_command_ids"

    fun handle(
        context: Context,
        command: CircleCommand,
        fromName: String? = null,
    ): Boolean {
        if (command.type != CommandTypes.RING) return false
        if (command.status == "done") return false
        if (!markHandled(context, command.id)) return false

        val name = (fromName ?: command.fromName).orEmpty()
            .ifBlank { "A circle member" }
        val targetUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        val started = RingService.start(
            context = context,
            commandId = command.id,
            fromUid = command.fromUid,
            fromName = name,
            cid = command.cid,
            targetUid = targetUid,
        )
        // The notification is also the Android 14+ fallback when a full-screen
        // activity launch is denied. Post it even when the service starts.
        RingNotifications.show(
            context = context,
            fromName = name,
            fromUid = command.fromUid,
            cid = command.cid,
            commandId = command.id,
            timeoutMs = if (started) null else 30_000L,
        )
        if (!started) {
            Log.w("LooksRing", "Ring service unavailable; notification fallback used")
        }
        return true
    }

    fun testRing(context: Context): Boolean {
        val session = TrackingPreferences.session(context)
        val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        val command = CircleCommand(
            id = "test-${System.currentTimeMillis()}",
            type = CommandTypes.RING,
            fromUid = uid,
            fromName = "Test ring",
            cid = session?.cid?.takeIf { it.isNotBlank() } ?: "test",
            timestamp = System.currentTimeMillis(),
            status = "pending",
        )
        return handle(context, command, fromName = "Test ring")
    }

    private fun markHandled(context: Context, commandId: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val handled = prefs.getStringSet(KEY_HANDLED, emptySet())
            .orEmpty()
            .toMutableSet()
        if (!handled.add(commandId)) return false
        if (handled.size > 50) handled.clear()
        prefs.edit().putStringSet(KEY_HANDLED, handled).apply()
        return true
    }
}
