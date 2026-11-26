package com.looks.app.ui.ring

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.looks.app.MainActivity
import com.looks.app.messaging.RingService
import com.looks.app.ui.designsystem.LooksAvatar
import com.looks.app.ui.designsystem.LooksAvatarTone
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.designsystem.LooksStatusTone
import com.looks.app.ui.theme.BrandBackgroundDark
import com.looks.app.ui.theme.LooksTheme
import com.looks.app.ui.theme.LooksThemeMode
import kotlinx.coroutines.delay

class RingActivity : ComponentActivity() {
  private val finishedReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      finish()
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    ContextCompat.registerReceiver(
      this,
      finishedReceiver,
      IntentFilter(RingService.ACTION_FINISHED),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    enableEdgeToEdge()

    val fromName = intent.getStringExtra(RingService.EXTRA_FROM_NAME) ?: "a family member"
    val notificationManager = getSystemService(NotificationManager::class.java)
    val dndGranted = notificationManager.isNotificationPolicyAccessGranted

    setContent {
      LooksTheme(LooksThemeMode.Dark) {
        BackHandler { stopRing() }
        LaunchedEffect(Unit) {
          delay(20_000)
          finish()
        }
        RingScreen(
          fromName = fromName,
          dndGranted = dndGranted,
          onStop = ::stopRing,
          onOpenMap = ::openMap,
        )
      }
    }
  }

  private fun stopRing() {
    startService(
      Intent(this, RingService::class.java).setAction(RingService.ACTION_STOP),
    )
    finish()
  }

  override fun onDestroy() {
    runCatching { unregisterReceiver(finishedReceiver) }
    super.onDestroy()
  }

  private fun openMap() {
    startActivity(
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
    )
    finish()
  }
}

@Composable
private fun RingScreen(
  fromName: String,
  dndGranted: Boolean,
  onStop: () -> Unit,
  onOpenMap: () -> Unit,
) {
  Box(
    Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(Color(0xFF122033), BrandBackgroundDark),
        ),
      )
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    Column(
      Modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "INCOMING RING",
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
          ),
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          "From your circle",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(Modifier.height(28.dp))

      Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Box(
          Modifier
            .size(220.dp)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), CircleShape),
        )
        Box(
          Modifier
            .size(168.dp)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.26f), CircleShape),
        )
        LooksAvatar(
          initials = fromName.take(1).uppercase(),
          size = 104.dp,
          tone = LooksAvatarTone.Peer,
        )
      }

      Spacer(Modifier.height(20.dp))
      Text(
        fromName,
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        "is ringing your phone",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        LooksStatusPill("Up to 20 s")
        LooksStatusPill("Alarm stream")
        LooksStatusPill(
          text = if (dndGranted) "DND access" else "DND off",
          tone = if (dndGranted) LooksStatusTone.Positive else LooksStatusTone.Warning,
        )
      }

      Spacer(Modifier.weight(1f))

      Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LooksButton(
          text = "Stop ring",
          onClick = onStop,
          modifier = Modifier.fillMaxWidth(),
          leadingIcon = {
            Icon(
              Icons.Filled.Notifications,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
        )
        LooksButton(
          text = "Open map",
          onClick = onOpenMap,
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Outlined,
          leadingIcon = {
            Icon(
              Icons.Filled.Place,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
        )
        Text(
          "Stops automatically after 20 s · best effort",
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}
