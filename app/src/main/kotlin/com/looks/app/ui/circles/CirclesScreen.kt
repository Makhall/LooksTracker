package com.looks.app.ui.circles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import com.looks.app.data.CircleMember
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import com.looks.app.data.Place
import com.looks.app.ui.designsystem.LooksAvatar
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.designsystem.LooksTextField
import com.looks.app.ui.theme.LocalLooksExtendedColors
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CirclesScreen(
  onBack: () -> Unit,
  onOpenMap: (CircleSummary) -> Unit,
  onOpenHistory: (CircleSummary) -> Unit,
  onEditPlace: (CircleSummary, Place) -> Unit = { _, _ -> },
  onOpenMember: (CircleSummary, CircleMember) -> Unit = { _, _ -> },
  showBack: Boolean = true,
  onDetailVisibilityChanged: (Boolean) -> Unit = {},
  onJoined: () -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: CirclesViewModel = viewModel { CirclesViewModel(CirclesRepository()) },
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var showCreate by rememberSaveable { mutableStateOf(false) }
  var showJoin by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(state.selected) {
    onDetailVisibilityChanged(state.selected != null)
  }
  LaunchedEffect(state.permissionsPrompt) {
    if (state.permissionsPrompt) {
      viewModel.consumePermissionsPrompt()
      onJoined()
    }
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
          onEditPlace = { place -> onEditPlace(state.selected!!, place) },
          onOpenMember = { member -> onOpenMember(state.selected!!, member) },
        )
      }
    }
  }

  if (showCreate) {
    TextInputDialog(
      title = "Create circle",
      label = "Circle name",
      confirm = "Create and share",
      disclosure = "Creating a circle turns on live location and history sharing, and lets members ring your phone. You can leave at any time.",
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
      label = "6-digit PIN",
      confirm = "Join and share",
      disclosure = "Joining turns on live location and history sharing, and lets members ring your phone. You can leave at any time.",
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      digitsOnly = true,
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
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MessageBlock(state)

    LooksSectionLabel("Your circles")

    LooksCard(modifier = Modifier.fillMaxWidth()) {
      Text("Sharing is always on", style = MaterialTheme.typography.titleSmall)
      Spacer(Modifier.height(3.dp))
      Text(
        "Joining turns on live location and history, and lets members ring your phone.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (state.circles.isEmpty() && !state.loading) {
      LooksCard {
        Text("No circles yet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
          "Create a family circle or join one with a 6-digit PIN.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    state.circles.forEach { circle ->
      CircleCard(circle = circle, onOpen = { onOpen(circle) })
    }

    if (state.busy) {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      LooksButton(
        text = "Create circle",
        onClick = onCreate,
        modifier = Modifier.weight(1f),
        enabled = !state.busy,
      )
      LooksButton(
        text = "Join with PIN",
        onClick = onJoin,
        modifier = Modifier.weight(1f),
        variant = LooksButtonVariant.Outlined,
        enabled = !state.busy,
      )
    }
  }
}

@Composable
private fun CircleCard(
  circle: CircleSummary,
  onOpen: () -> Unit,
) {
  LooksCard(
    modifier = Modifier.fillMaxWidth(),
    onClick = onOpen,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      LooksAvatar(
        initials = circle.name.take(1).uppercase(),
        size = 44.dp,
      )
      Column(Modifier.weight(1f)) {
        Text(circle.name, style = MaterialTheme.typography.titleLarge)
      }
      LooksStatusPill(if (circle.isOwner) "Owner" else "Member")
      Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Open ${circle.name}",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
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
  onEditPlace: (Place) -> Unit,
  onOpenMember: (CircleMember) -> Unit,
) {
  val circle = state.selected ?: return
  val invite = state.invite
  val clipboard = LocalClipboardManager.current
  var placesExpanded by rememberSaveable(circle.id) { mutableStateOf(true) }
  val placesAngle by animateFloatAsState(
    targetValue = if (placesExpanded) 180f else 0f,
    label = "places-chevron",
  )

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MessageBlock(state)

    LooksCard(modifier = Modifier.fillMaxWidth()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(circle.name, style = MaterialTheme.typography.headlineMedium)
          Text(
            "${if (circle.isOwner) "Owner" else "Member"} · ${state.members.size} members",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LooksStatusPill(if (circle.isOwner) "Owner" else "Member")
      }
    }

    if (invite != null) {
      var nowMs by remember(invite.code) { mutableStateOf(System.currentTimeMillis()) }
      val expiresAtMs = remember(invite.expiresAt) {
        runCatching { Instant.parse(invite.expiresAt).toEpochMilli() }.getOrNull()
      }
      val remainingMs = (expiresAtMs ?: 0L) - nowMs
      val expired = expiresAtMs == null || remainingMs <= 0
      LaunchedEffect(invite.code) {
        while (true) {
          delay(1_000)
          nowMs = System.currentTimeMillis()
        }
      }
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        LooksSectionLabel("Invite PIN")
        Spacer(Modifier.height(4.dp))
        Text(
          text = invite.code.chunked(3).joinToString(" "),
          fontFamily = FontFamily.Monospace,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 3.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = if (expired) {
            "Expired · create a new PIN"
          } else {
            "Expires in ${formatCountdown(remainingMs)} · single use"
          },
          style = MaterialTheme.typography.bodySmall,
          color = if (expired) {
            MaterialTheme.colorScheme.error
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LooksButton(
            text = "Copy PIN",
            onClick = { clipboard.setText(AnnotatedString(invite.code)) },
            modifier = Modifier.weight(1f),
            variant = LooksButtonVariant.Outlined,
            enabled = !expired,
          )
          LooksButton(
            text = "Done",
            onClick = onDismissInvite,
            modifier = Modifier.weight(1f),
            variant = LooksButtonVariant.Text,
          )
        }
      }
    }

    if (circle.isOwner && invite == null) {
      LooksButton(
        text = "Create invite PIN",
        onClick = onInvite,
        modifier = Modifier.fillMaxWidth(),
        variant = LooksButtonVariant.Outlined,
        enabled = !state.busy,
      )
    }

    LooksSectionLabel("Members")

    LooksCard(modifier = Modifier.fillMaxWidth()) {
      if (state.members.isEmpty()) {
        Text(
          "No members loaded.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        state.members.forEachIndexed { index, member ->
          MemberRow(
            member = member,
            isSelf = member.uid == state.myUid,
            canRemove = circle.isOwner && member.uid != state.myUid && !member.isOwner,
            enabled = !state.busy,
            onOpen = { onOpenMember(member) },
            onRemove = { onRemove(member.uid) },
          )
          if (index != state.members.lastIndex) HorizontalDivider()
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable { placesExpanded = !placesExpanded },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LooksSectionLabel("Places", modifier = Modifier.weight(1f))
      Text(
        "${state.places.size}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.size(4.dp))
      Icon(
        Icons.Filled.KeyboardArrowDown,
        contentDescription = if (placesExpanded) "Collapse places" else "Expand places",
        modifier = Modifier
          .size(20.dp)
          .rotate(placesAngle),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    AnimatedVisibility(
      visible = placesExpanded,
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        if (state.places.isEmpty()) {
          Text(
            "No places yet. Add one from the live map.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          state.places.forEachIndexed { index, place ->
            PlaceRow(place = place, onClick = { onEditPlace(place) })
            if (index != state.places.lastIndex) HorizontalDivider()
          }
        }
      }
    }

    LooksButton(
      text = "Live map",
      onClick = onOpenMap,
      modifier = Modifier.fillMaxWidth(),
      enabled = !state.busy,
    )
    LooksButton(
      text = "History",
      onClick = onOpenHistory,
      modifier = Modifier.fillMaxWidth(),
      variant = LooksButtonVariant.Outlined,
      enabled = !state.busy,
    )

    TextButton(
      onClick = onLeave,
      enabled = !state.busy,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        "Leave circle",
        color = MaterialTheme.colorScheme.error,
        fontWeight = FontWeight.Medium,
      )
    }

    Text(
      text = "Removing a member revokes their access to this circle's data.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun PlaceRow(
  place: Place,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier
        .size(30.dp)
        .background(LocalLooksExtendedColors.current.placeContainer, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        Icons.Filled.Place,
        contentDescription = null,
        modifier = Modifier.size(15.dp),
        tint = LocalLooksExtendedColors.current.onPlaceContainer,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(place.name, style = MaterialTheme.typography.titleSmall)
      Text(
        "${place.radiusM.toInt()} m radius · alerts on",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = "Edit ${place.name}",
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.outline,
    )
  }
}

@Composable
private fun MemberRow(
  member: CircleMember,
  isSelf: Boolean,
  canRemove: Boolean,
  enabled: Boolean,
  onOpen: () -> Unit,
  onRemove: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    LooksAvatar(
      initials = member.displayName.take(1).uppercase(),
      size = 36.dp,
    )
    Column(Modifier.weight(1f)) {
      Text(
        text = member.displayName,
        style = MaterialTheme.typography.titleSmall,
      )
      Text(
        text = when {
          member.isOwner -> "Owner"
          isSelf -> "You · Member"
          else -> "Member"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (canRemove) {
      TextButton(onClick = onRemove, enabled = enabled) {
        Text("Remove")
      }
    }
    Icon(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = "Open ${member.displayName}",
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.outline,
    )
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
  disclosure: String,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  digitsOnly: Boolean = false,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var value by rememberSaveable { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = disclosure,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LooksTextField(
          value = value,
          onValueChange = {
            value = if (digitsOnly) it.filter(Char::isDigit).take(6) else it
          },
          label = label,
          keyboardOptions = keyboardOptions,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(value) }) { Text(confirm) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private fun formatCountdown(remainingMs: Long): String {
  val totalSeconds = ((remainingMs + 999) / 1_000).coerceAtLeast(0)
  return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
