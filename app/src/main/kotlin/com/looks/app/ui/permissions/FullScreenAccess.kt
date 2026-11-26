package com.looks.app.ui.permissions

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

object FullScreenAccess {
  fun isGranted(context: Context, manager: NotificationManager): Boolean =
    Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()

  fun openSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 34) {
      Intent(
        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
        Uri.parse("package:${context.packageName}"),
      )
    } else {
      Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
      )
    }
    context.startActivity(intent)
  }
}
