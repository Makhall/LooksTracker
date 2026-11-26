package com.looks.app.ui.circles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.data.CircleMember
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CirclesScreen(
  onBack: () -> Unit,
  onOpenMap: (CircleSummary) -> Unit,
  onOpenHistory: (CircleSummary) -> Unit,
  showBack: Boolean = true,
  onDetailVisibilityChanged: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: CirclesViewModel = viewModel { CirclesViewModel(CirclesRepository()) },
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var showCreate by rememberSaveable { mutableStateOf(false) }
  var showJoin by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(state.selected) {
    onDetailVisibilityChanged(state.selected != null)
  }
  BackHandler(enabled = state.selected != null) {
    viewModel.closeDetail()
  }

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = { Text(state.selected?.name ?: "Circles") },
        navigationIcon = {
          if (state.selected != null || showBack) {
            TextButton(
              onClick = {
                if (state.selected != null) viewModel.closeDetail() else onBack()
              },
            ) {
              Text("Back")
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      when {
        state.loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        state.selected == null -> CircleList(
          state = state,
          onCreate = { showCreate = true },
          onJoin = { showJoin = true },
          onOpen = viewModel::open,
        )
        else -> CircleDetail(
          state = state,
          onInvite = viewModel::createInvite,
          onLeave = viewModel::leaveCircle,
          onRemove = viewModel::removeMember,
          onDismissInvite = viewModel::dismissInvite,
          onOpenMap = { onOpenMap(state.selected!!) },
          onOpenHistory = { onOpenHistory(state.selected!!) },
        )
      }
    }
  }

  if (showCreate) {
    TextInputDialog(
      title = "Create circle",
      label = "Circle name",
      confirm = "Create",
      onDismiss = { showCreate = false },
      onConfirm = { name ->
        showCreate = false
        viewModel.createCircle(name)
      },
    )
  }

  if (showJoin) {
    TextInputDialog(
      title = "Join a circle",
      label = "Invite code",
      confirm = "Join",
      onDismiss = { showJoin = false },
      onConfirm = { code ->
        showJoin = false
        viewModel.joinCircle(code)
      },
    )
  }
}

@Composable
private fun CircleList(
  state: CirclesUiState,
  onCreate: () -> Unit,
  onJoin: () -> Unit,
  onOpen: (CircleSummary) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MessageBlock(state)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onCreate, enabled = !state.busy, modifier = Modifier.weight(1f)) {
        Text("Create circle")
      }
      OutlinedButton(onClick = onJoin, enabled = !state.busy, modifier = Modifier.weight(1f)) {
        Text("Join with code")
      }
    }

    if (state.busy) {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }

    if (state.circles.isEmpty() && !state.loading) {
      Text(
        text = "You are not in a circle yet. Create one, or join with an invite code.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    state.circles.forEach { circle ->
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onOpen(circle) },
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = circle.name, style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (circle.isOwner) "Owner" else "Member",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text("Open", color = MaterialTheme.colorScheme.primary)
        }
      }
    }
  }
}

@Composable
private fun CircleDetail(
  state: CirclesUiState,
  onInvite: () -> Unit,
  onLeave: () -> Unit,
  onRemove: (String) -> Unit,
  onDismissInvite: () -> Unit,
  onOpenMap: () -> Unit,
  onOpenHistory: () -> Unit,
) {
  val circle = state.selected ?: return
  val invite = state.invite
  val clipboard = LocalClipboardManager.current

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MessageBlock(state)

    Card(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = circle.name, style = MaterialTheme.typography.headlineSmall)
        Text(
          text = if (circle.isOwner) "You are the owner" else "You are a member",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (invite != null) {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Invite code", style = MaterialTheme.typography.titleSmall)
          Text(
            text = invite.code,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyLarge,
          )
          Text(
            text = "Expires ${formatExpiry(invite.expiresAt)} - up to ${invite.maxUses} uses",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { clipboard.setText(AnnotatedString(invite.code)) },
            ) {
              Text("Copy code")
            }
            TextButton(onClick = onDismissInvite) { Text("Done") }
          }
        }
      }
    }

    if (circle.isOwner && state.invite == null) {
      OutlinedButton(
        onClick = onInvite,
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Create invite code")
      }
    }

    Text("Members", style = MaterialTheme.typography.titleMedium)

    Card(modifier = Modifier.fillMaxWidth()) {
      Column {
        state.members.forEachIndexed { index, member ->
          MemberRow(
            member = member,
            canRemove = circle.isOwner && member.uid != state.myUid && !member.isOwner,
            enabled = !state.busy,
            onRemove = { onRemove(member.uid) },
          )
          if (index != state.members.lastIndex) HorizontalDivider()
        }
      }
    }

    Spacer(Modifier.height(4.dp))

    Button(
      onClick = onOpenMap,
      enabled = !state.busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Live map")
    }

    OutlinedButton(
      onClick = onOpenHistory,
      enabled = !state.busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("History")
    }

    OutlinedButton(
      onClick = onLeave,
      enabled = !state.busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Leave circle")
    }

    Text(
      text = "Removing a member revokes their access to this circle's data.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MemberRow(
  member: CircleMember,
  canRemove: Boolean,
  enabled: Boolean,
  onRemove: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = member.displayName,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (member.isOwner) FontWeight.SemiBold else FontWeight.Normal,
      )
      Text(
        text = if (member.isOwner) "Owner" else "Member",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (member.isOwner) {
      AssistChip(onClick = {}, label = { Text("Owner") })
    }
    if (canRemove) {
      TextButton(onClick = onRemove, enabled = enabled) { Text("Remove") }
    }
  }
}

@Composable
private fun MessageBlock(state: CirclesUiState) {
  if (state.error != null) {
    Text(
      text = state.error,
      color = MaterialTheme.colorScheme.error,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
  if (state.message != null) {
    Text(
      text = state.message,
      color = MaterialTheme.colorScheme.primary,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

@Composable
private fun TextInputDialog(
  title: String,
  label: String,
  confirm: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var value by rememberSaveable { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(label) },
        singleLine = true,
      )
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(value) }) { Text(confirm) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private fun formatExpiry(iso: String): String = runCatching {
  Instant.parse(iso)
    .atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm"))
}.getOrDefault(iso)
