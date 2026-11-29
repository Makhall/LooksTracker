package com.looks.app

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.looks.app.data.FirebaseDatabaseProvider
import com.looks.app.location.LooksNotifications
import com.looks.app.location.PlaceNotifications
import com.looks.app.location.RingNotifications
import org.maplibre.android.MapLibre

class LooksApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        LooksNotifications.ensureChannels(this)
        PlaceNotifications.ensureChannel(this)
        RingNotifications.ensureChannel(this)

        if (BuildConfig.USE_EMULATOR) {
            // Explicit local testing build: assembleDebug -PlooksUseEmulator=true
            FirebaseAuth.getInstance().useEmulator(EMULATOR_HOST, AUTH_PORT)
            FirebaseFirestore.getInstance().useEmulator(EMULATOR_HOST, FIRESTORE_PORT)
        }

        // App Check is wired but not enforced. Debug builds keep it
        // uninitialized so emulator runs do not depend on Play Integrity.
        if (!BuildConfig.DEBUG) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }

        // Some devices keep a dead RTDB/Firestore socket after airplane mode or
        // a network handover. Nudge the SDKs back online when a network returns.
        runCatching {
            getSystemService(ConnectivityManager::class.java)
                ?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // A simple goOnline() can leave a dead socket in place
                        // after airplane mode; bounce the connection instead.
                        runCatching {
                            val database = FirebaseDatabaseProvider.get()
                            database.goOffline()
                            database.goOnline()
                        }
                        runCatching { FirebaseFirestore.getInstance().enableNetwork() }
                    }
                })
        }
    }

    private companion object {
        const val EMULATOR_HOST = "10.0.2.2"
        const val AUTH_PORT = 9099
        const val FIRESTORE_PORT = 8080
    }
}
