package com.looks.app.ui.circle

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.data.CircleMember
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.SectionLabel

@Composable
fun CircleManageScreen(
    state: MainUiState,
    onCreateInvite: () -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeave: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    val circle = state.circle ?: return
    val members = state.members
    var pendingRemove by remember { mutableStateOf<CircleMember?>(null) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    val ownerCanLeave = members.size <= 1
    val context = LocalContext.current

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
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("‹  Back", fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRefresh) {
                    Text("Refresh")
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = circle.name,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${members.size} ${if (members.size == 1) "member" else "members"} · ${if (state.isOwner) "you own this circle" else "you are a member"}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            SectionLabel("Invite")
            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (!state.isOwner) {
                        Text(
                            text = "Ask the owner for a 6-digit PIN.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else if (state.invite == null) {
                        Text(
                            text = "Create a single-use PIN for someone you trust.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onCreateInvite,
                            enabled = !state.circleBusy,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (state.circleBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text("Generate PIN")
                            }
                        }
                    } else {
                        Text(
                            text = "INVITE PIN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = inviteCodeSpaced(state.invite.code),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 3.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Expires in ${state.invite.expiresInSeconds / 60} minutes · single use",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onCreateInvite, enabled = !state.circleBusy) {
                                Text("New PIN")
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my Looks circle \"${circle.name}\" with PIN " +
                                                "${inviteCodeSpaced(state.invite.code)}. " +
                                                "It expires in 10 minutes and works once.",
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(share, "Share invite PIN"),
                                    )
                                },
                            ) {
                                Text("Share PIN")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Members")
            Spacer(Modifier.height(8.dp))
            members.forEach { member ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarBadge(
                            emoji = member.avatarEmoji,
                            colorHex = member.avatarColor,
                            size = 42.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (member.isOwner) "Owner" else "Member",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.isOwner && !member.isOwner) {
                            TextButton(onClick = { pendingRemove = member }) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            if (state.circleError != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.circleError,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { showLeaveConfirm = true },
                enabled = !state.circleBusy &&
                    !(state.isOwner && !ownerCanLeave),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = if (state.isOwner) "Leave circle" else "Leave circle",
                    fontWeight = FontWeight.Bold,
                )
            }
            if (state.isOwner && !ownerCanLeave) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Remove the other members before leaving.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (pendingRemove != null) {
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("Remove member?") },
            text = {
                Text("${pendingRemove?.displayName} will lose access to this circle.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pendingRemove
                        pendingRemove = null
                        if (target != null) onRemoveMember(target.uid)
                    },
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave circle?") },
            text = {
                Text(
                    if (state.isOwner) {
                        "This is your last member. The circle will be deleted."
                    } else {
                        "You will stop seeing this circle's members and history."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeave()
                    },
                ) {
                    Text("Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun inviteCodeSpaced(code: String): String = code.chunked(3).joinToString(" ")
