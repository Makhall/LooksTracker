package com.looks.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.LooksLogo

@Composable
fun WelcomeScreen(
    state: MainUiState,
    onGetStarted: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LooksLogo()
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Looks",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "Your circle,\non one map.",
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "See where the people you trust are, right now — privately, and without draining everyone's battery.",
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(24.dp))
            MapPreview()

            Spacer(Modifier.height(24.dp))
            ValueRow(
                color = MaterialTheme.colorScheme.secondary,
                title = "Live map, only when you need it",
                body = "Live Watch boosts updates while someone is watching.",
            )
            ValueRow(
                color = MaterialTheme.colorScheme.primary,
                title = "Battery and arrival status",
                body = "See charging, last seen and place alerts.",
            )
            ValueRow(
                color = Color(0xFFF79009),
                title = "Private by design",
                body = "Invite-only circles. Pause sharing anytime.",
            )

            if (state.error != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = state.error,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onGetStarted,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (state.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = "Get started",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "No account or password. This device becomes your anonymous identity.",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = "Location is shared only with your circle. You can pause or stop at any time.",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MapPreview() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        Box(
            modifier = Modifier
                .offset(24.dp, 48.dp)
                .size(width = 112.dp, height = 78.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFFC7E8D4))
        )
        Box(
            modifier = Modifier
                .offset(226.dp, 132.dp)
                .size(width = 126.dp, height = 76.dp)
                .clip(CircleShape)
                .background(Color(0xFFC9E2FF))
        )
        Box(
            modifier = Modifier
                .offset(8.dp, 56.dp)
                .fillMaxWidth()
                .height(8.dp)
                .rotate(-8f)
                .background(Color.White.copy(alpha = 0.7f))
        )
        Box(
            modifier = Modifier
                .offset(250.dp, 12.dp)
                .size(width = 8.dp, height = 210.dp)
                .rotate(10f)
                .background(Color.White.copy(alpha = 0.6f))
        )

        AvatarBadge(
            emoji = "A",
            colorHex = "#2F6BFF",
            size = 36.dp,
            modifier = Modifier.offset(64.dp, 54.dp),
        )
        AvatarBadge(
            emoji = "M",
            colorHex = "#F79009",
            size = 34.dp,
            modifier = Modifier.offset(174.dp, 92.dp),
        )
        AvatarBadge(
            emoji = "J",
            colorHex = "#17B26A",
            size = 36.dp,
            modifier = Modifier.offset(252.dp, 38.dp),
        )

        Surface(
            modifier = Modifier
                .offset(20.dp, 172.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Text(
                text = "Family · 5 nearby",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ValueRow(
    color: Color,
    title: String,
    body: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = body,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
