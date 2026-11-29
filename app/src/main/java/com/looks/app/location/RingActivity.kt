package com.looks.app.location

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.ui.theme.LooksTheme
import kotlinx.coroutines.delay

class RingActivity : ComponentActivity() {
    private var fromName by mutableStateOf("A circle member")
    private var fromUid by mutableStateOf("")
    private var cid by mutableStateOf("")
    private var commandId by mutableStateOf("")
    private var remaining by mutableIntStateOf(RING_SECONDS)
    private var restartToken by mutableIntStateOf(0)
    private var localPlayback: RingPlayback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        readIntent(intent)
        setContent {
            LooksTheme {
                RingScreen(
                    fromName = fromName,
                    remaining = remaining,
                    onStop = { stopAndFinish() },
                )
                LaunchedEffect(restartToken) {
                    remaining = RING_SECONDS
                    while (remaining > 0) {
                        delay(1_000L)
                        remaining -= 1
                    }
                    stopAndFinish()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
        restartToken += 1
    }

    private fun readIntent(intent: Intent?) {
        fromName = intent?.getStringExtra(RingService.EXTRA_FROM_NAME).orEmpty()
            .ifBlank { "A circle member" }
        fromUid = intent?.getStringExtra(RingService.EXTRA_FROM_UID).orEmpty()
        cid = intent?.getStringExtra(RingService.EXTRA_CID).orEmpty()
        commandId = intent?.getStringExtra(RingService.EXTRA_COMMAND_ID).orEmpty()
        val started = RingService.start(
            context = this,
            commandId = commandId.ifBlank { "manual-${System.currentTimeMillis()}" },
            fromUid = fromUid,
            fromName = fromName,
            cid = cid,
            targetUid = intent?.getStringExtra(RingService.EXTRA_TARGET_UID).orEmpty(),
        )
        if (!started) {
            localPlayback = RingPlayback(this).also { it.start() }
        }
    }

    private fun stopAndFinish() {
        RingService.stop(this)
        localPlayback?.stop()
        localPlayback = null
        finish()
    }

    override fun onDestroy() {
        localPlayback?.stop()
        localPlayback = null
        super.onDestroy()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching {
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        }
    }

    companion object {
        private const val RING_SECONDS = 30

        fun intent(
            context: Context,
            fromName: String,
            fromUid: String,
            cid: String,
            commandId: String,
        ): Intent = Intent(context, RingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(RingService.EXTRA_FROM_NAME, fromName)
            putExtra(RingService.EXTRA_FROM_UID, fromUid)
            putExtra(RingService.EXTRA_CID, cid)
            putExtra(RingService.EXTRA_COMMAND_ID, commandId)
        }
    }
}

@Composable
private fun RingScreen(
    fromName: String,
    remaining: Int,
    onStop: () -> Unit,
) {
    BackHandler(onBack = onStop)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07111F))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "🔔", fontSize = 76.sp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "$fromName is ringing you",
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Looks is playing the alarm so you can find this phone.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = Color(0xFFB9C6DA),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(44.dp))
        Button(
            onClick = onStop,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFEF4444),
                contentColor = Color.White,
            ),
        ) {
            Text("Stop ring", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Stops automatically in ${remaining}s",
            fontSize = 12.sp,
            color = Color(0xFF8FA3BC),
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = "If the alarm is silent, check Do Not Disturb and alarm volume in Settings.",
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = Color(0xFF7387A0),
            textAlign = TextAlign.Center,
        )
    }
}
