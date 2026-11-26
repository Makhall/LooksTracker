package com.looks.app.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

object DeviceIdentity {
  fun id(context: Context): String =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
      ?: "android"
}

class DeviceRepository(
  private val context: Context,
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
  suspend fun register() {
    val uid = auth.currentUser?.uid ?: return
    val token = try {
      FirebaseMessaging.getInstance().token.await()
    } catch (t: Throwable) {
      Log.w(TAG, "token retrieval failed: ${t.message}")
      return
    }
    if (token.isBlank()) return
    Log.i(TAG, "register token=${token.take(12)}...")

    firestore.collection("users").document(uid).collection("devices")
      .document(DeviceIdentity.id(context))
      .set(
        mapOf(
          "token" to token,
          "deviceLabel" to Build.MODEL,
          "platform" to "android",
          "notificationsOptIn" to true,
          "ringOptIn" to false,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
        SetOptions.merge(),
      ).await()
  }

  fun updateToken(uid: String, token: String) {
    Log.i(TAG, "onNewToken ${token.take(12)}...")
    firestore.collection("users").document(uid).collection("devices")
      .document(DeviceIdentity.id(context))
      .set(
        mapOf("token" to token, "updatedAt" to FieldValue.serverTimestamp()),
        SetOptions.merge(),
      )
  }

  private companion object {
    const val TAG = "LooksDevice"
  }
}
