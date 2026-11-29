package com.looks.app.data

import com.google.firebase.database.FirebaseDatabase
import com.looks.app.BuildConfig

/**
 * Keeps the Realtime Database instance explicit in local builds.
 *
 * The regional database URL plus the Auth emulator token is reliable when the
 * emulator endpoint is supplied as a full URL, rather than relying only on
 * [FirebaseDatabase.useEmulator].
 */
object FirebaseDatabaseProvider {
    private const val EMULATOR_DATABASE_URL =
        "http://10.0.2.2:9000?ns=looks-b3c51-default-rtdb"

    @Volatile
    private var database: FirebaseDatabase? = null

    fun get(): FirebaseDatabase {
        database?.let { return it }
        return synchronized(this) {
            database ?: (
                if (BuildConfig.USE_EMULATOR) {
                    FirebaseDatabase.getInstance(EMULATOR_DATABASE_URL)
                } else {
                    FirebaseDatabase.getInstance()
                }
                ).also { database = it }
        }
    }
}
