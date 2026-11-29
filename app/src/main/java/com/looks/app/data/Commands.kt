package com.looks.app.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.messaging.FirebaseMessaging
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

object CommandTypes {
    const val RING = "ring"
    const val LOCATE_NOW = "locate_now"
}

data class CircleCommand(
    val id: String,
    val type: String,
    val fromUid: String,
    val fromName: String?,
    val cid: String,
    val timestamp: Long,
    val status: String?,
)

class CommandRepository(
    private val database: FirebaseDatabase = FirebaseDatabaseProvider.get(),
) {
    fun observeFor(uid: String): Flow<List<CircleCommand>> = callbackFlow {
        val reference = database.getReference("commands/$uid").limitToLast(20)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val commands = snapshot.children.mapNotNull { child ->
                    val id = child.key ?: return@mapNotNull null
                    val type = child.child("type").getValue(String::class.java)
                        ?: return@mapNotNull null
                    val fromUid = child.child("fromUid").getValue(String::class.java)
                        ?: return@mapNotNull null
                    val cid = child.child("cid").getValue(String::class.java)
                        ?: return@mapNotNull null
                    val ts = child.child("ts").getValue(Long::class.java) ?: 0L
                    CircleCommand(
                        id = id,
                        type = type,
                        fromUid = fromUid,
                        fromName = child.child("fromName").getValue(String::class.java),
                        cid = cid,
                        timestamp = ts,
                        status = child.child("status").getValue(String::class.java),
                    )
                }.sortedBy { it.timestamp }
                trySend(commands)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }

    suspend fun send(
        targetUid: String,
        fromUid: String,
        fromName: String,
        cid: String,
        type: String,
    ): String {
        val reference = database.getReference("commands/$targetUid").push()
        val data = mapOf(
            "type" to type,
            "fromUid" to fromUid,
            "fromName" to fromName.take(30),
            "cid" to cid,
            "ts" to ServerValue.TIMESTAMP,
            "status" to "pending",
        )
        reference.setValue(data).await()
        return reference.key ?: ""
    }

    suspend fun markDone(targetUid: String, commandId: String) {
        database.getReference("commands/$targetUid/$commandId/status")
            .setValue("done")
            .await()
    }
}

object DeviceTokens {
    private const val PREFS = "looks_device"
    private const val KEY_DEVICE_ID = "device_id"

    suspend fun register(context: Context, uid: String): Boolean {
        val authUid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        if (authUid != uid) return false
        return runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            store(context, uid, token)
        }.getOrDefault(false)
    }

    suspend fun store(context: Context, uid: String, token: String): Boolean {
        if (uid.isBlank() || token.isBlank()) return false
        return runCatching {
            FirebaseDatabaseProvider.get()
                .getReference("tokens/$uid/${deviceId(context)}")
                .setValue(
                    mapOf(
                        "token" to token,
                        "platform" to "android",
                        "updatedAt" to ServerValue.TIMESTAMP,
                    ),
                )
                .await()
            true
        }.getOrDefault(false)
    }

    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_DEVICE_ID, null)?.let { return it }
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val id = if (!androidId.isNullOrBlank()) {
            androidId
        } else {
            UUID.randomUUID().toString()
        }
        prefs.edit().putString(KEY_DEVICE_ID, id).apply()
        return id
    }
}

/**
 * Client-side guard mirrors the Worker limits so the UI can disable actions
 * instead of relying on a failed request. The Worker remains authoritative.
 */
class CommandRateLimiter(
    private val prefs: SharedPreferences? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val ringAt = mutableMapOf<String, MutableList<Long>>()
    private val locateAt = mutableMapOf<String, Long>()

    fun canRing(targetUid: String): Boolean {
        val now = clock()
        val recent = ringAt.getOrPut(targetUid) { loadRing(targetUid) }
        recent.removeAll { now - it > HOUR_MS }
        return recent.none { now - it < RING_COOLDOWN_MS } && recent.size < RING_PER_HOUR
    }

    fun markRing(targetUid: String) {
        val recent = ringAt.getOrPut(targetUid) { loadRing(targetUid) }
        recent += clock()
        prefs?.edit()?.putString(ringKey(targetUid), recent.joinToString(","))?.apply()
    }

    fun ringCooldownRemaining(targetUid: String): Long {
        val now = clock()
        val last = (ringAt[targetUid] ?: loadRing(targetUid)).maxOrNull() ?: return 0L
        return (RING_COOLDOWN_MS - (now - last)).coerceAtLeast(0L)
    }

    fun canLocate(targetUid: String): Boolean {
        val last = locateAt[targetUid] ?: loadLocate(targetUid) ?: return true
        return clock() - last >= LOCATE_COOLDOWN_MS
    }

    fun markLocate(targetUid: String) {
        val now = clock()
        locateAt[targetUid] = now
        prefs?.edit()?.putLong(locateKey(targetUid), now)?.apply()
    }

    fun locateRemaining(targetUid: String): Long {
        val last = locateAt[targetUid] ?: loadLocate(targetUid) ?: return 0L
        return (LOCATE_COOLDOWN_MS - (clock() - last)).coerceAtLeast(0L)
    }

    private fun loadRing(targetUid: String): MutableList<Long> =
        prefs?.getString(ringKey(targetUid), null)
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            ?.toMutableList()
            ?: mutableListOf()

    private fun loadLocate(targetUid: String): Long? =
        prefs?.let { if (it.contains(locateKey(targetUid))) it.getLong(locateKey(targetUid), 0L) else null }

    private fun ringKey(targetUid: String) = "ring_$targetUid"
    private fun locateKey(targetUid: String) = "locate_$targetUid"

    companion object {
        const val RING_COOLDOWN_MS = 60_000L
        const val RING_PER_HOUR = 3
        const val LOCATE_COOLDOWN_MS = 10 * 60_000L
        private const val HOUR_MS = 60 * 60_000L
    }
}
