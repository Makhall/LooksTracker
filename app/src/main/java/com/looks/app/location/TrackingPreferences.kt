package com.looks.app.location

import android.content.Context

object TrackingPreferences {
    private const val FILE = "looks_tracking"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_CID = "cid"
    private const val KEY_UID = "uid"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_SHARE_HISTORY = "share_history"
    private const val KEY_LAST_LAT = "last_lat"
    private const val KEY_LAST_LNG = "last_lng"
    private const val KEY_LAST_ACCURACY = "last_accuracy"
    private const val KEY_LAST_FIX_AT = "last_fix_at"
    private const val KEY_LAST_UPLOAD_AT = "last_upload_at"
    private const val KEY_UPLOAD_COUNT = "upload_count"
    private const val KEY_BATTERY = "battery"
    private const val KEY_CHARGING = "charging"
    private const val KEY_MOTION = "motion"

    data class Session(
        val cid: String,
        val uid: String,
        val displayName: String,
        val shareHistory: Boolean = true,
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun saveSession(context: Context, session: Session, enabled: Boolean = true) {
        prefs(context).edit()
            .putString(KEY_CID, session.cid)
            .putString(KEY_UID, session.uid)
            .putString(KEY_DISPLAY_NAME, session.displayName)
            .putBoolean(KEY_SHARE_HISTORY, session.shareHistory)
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun session(context: Context): Session? {
        val prefs = prefs(context)
        val cid = prefs.getString(KEY_CID, null).orEmpty()
        val uid = prefs.getString(KEY_UID, null).orEmpty()
        if (cid.isBlank() || uid.isBlank()) return null
        return Session(
            cid = cid,
            uid = uid,
            displayName = prefs.getString(KEY_DISPLAY_NAME, null).orEmpty(),
            shareHistory = prefs.getBoolean(KEY_SHARE_HISTORY, true),
        )
    }

    fun clearSession(context: Context) {
        prefs(context).edit()
            .remove(KEY_CID)
            .remove(KEY_UID)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_SHARE_HISTORY)
            .putBoolean(KEY_ENABLED, false)
            .apply()
    }

    fun saveStatus(context: Context, status: TrackingStatus) {
        val editor = prefs(context).edit()
            .putLong(KEY_LAST_FIX_AT, status.lastFixAt)
            .putLong(KEY_LAST_UPLOAD_AT, status.lastUploadAt)
            .putInt(KEY_UPLOAD_COUNT, status.uploadCount)
            .putBoolean(KEY_CHARGING, status.charging)
            .putString(KEY_MOTION, status.motion.name)

        status.lastLat?.let { editor.putString(KEY_LAST_LAT, it.toString()) }
        status.lastLng?.let { editor.putString(KEY_LAST_LNG, it.toString()) }
        status.lastAccuracy?.let { editor.putFloat(KEY_LAST_ACCURACY, it) }
        status.batteryLevel?.let { editor.putInt(KEY_BATTERY, it) }
        editor.apply()
    }

    fun readStatus(context: Context): TrackingStatus {
        val prefs = prefs(context)
        val motion = runCatching {
            MotionState.valueOf(prefs.getString(KEY_MOTION, null) ?: MotionState.Unknown.name)
        }.getOrDefault(MotionState.Unknown)

        return TrackingStatus(
            motion = motion,
            lastLat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull(),
            lastLng = prefs.getString(KEY_LAST_LNG, null)?.toDoubleOrNull(),
            lastAccuracy = if (prefs.contains(KEY_LAST_ACCURACY)) {
                prefs.getFloat(KEY_LAST_ACCURACY, 0f)
            } else {
                null
            },
            lastFixAt = prefs.getLong(KEY_LAST_FIX_AT, 0L),
            lastUploadAt = prefs.getLong(KEY_LAST_UPLOAD_AT, 0L),
            uploadCount = prefs.getInt(KEY_UPLOAD_COUNT, 0),
            batteryLevel = if (prefs.contains(KEY_BATTERY)) {
                prefs.getInt(KEY_BATTERY, 0)
            } else {
                null
            },
            charging = prefs.getBoolean(KEY_CHARGING, false),
        )
    }

    fun clearLastState(context: Context) {
        prefs(context).edit()
            .remove(KEY_LAST_LAT)
            .remove(KEY_LAST_LNG)
            .remove(KEY_LAST_ACCURACY)
            .remove(KEY_LAST_FIX_AT)
            .remove(KEY_LAST_UPLOAD_AT)
            .remove(KEY_UPLOAD_COUNT)
            .remove(KEY_BATTERY)
            .remove(KEY_CHARGING)
            .remove(KEY_MOTION)
            .apply()
    }
}
