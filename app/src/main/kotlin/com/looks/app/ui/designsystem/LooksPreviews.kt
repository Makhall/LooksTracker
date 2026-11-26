package com.looks.app.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.ui.theme.BrandBackgroundDark
import com.looks.app.ui.theme.LocalLooksExtendedColors
import com.looks.app.ui.theme.LooksTheme
import com.looks.app.ui.theme.LooksThemeMode
import com.looks.app.ui.theme.LooksTokens
import com.looks.app.auth.AuthUiState
import com.looks.app.auth.AuthUser
import com.looks.app.ui.settings.SettingsScreen

@Preview(name = "Auth · dark", group = "Looks screens", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun AuthPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(Modifier.fillMaxSize().padding(LooksTokens.ScreenPadding)) {
        Spacer(Modifier.height(24.dp))
        Text("Looks", style = MaterialTheme.typography.headlineLarge)
        Text(
          "Private family location sharing",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        var email by remember { mutableStateOf("you@example.com") }
        var password by remember { mutableStateOf("password") }
        LooksCard {
          Text("Sign in", style = MaterialTheme.typography.titleLarge)
          Spacer(Modifier.height(12.dp))
          LooksTextField(
            value = email,
            onValueChange = { email = it },
            label = "Email",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          )
          Spacer(Modifier.height(10.dp))
          LooksTextField(
            value = password,
            onValueChange = { password = it },
            label = "Password",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          )
          Spacer(Modifier.height(12.dp))
          LooksButton("Sign in", {}, Modifier.fillMaxWidth())
          LooksButton(
            "Create an account",
            {},
            Modifier.fillMaxWidth(),
            variant = LooksButtonVariant.Text,
          )
        }
        Spacer(Modifier.height(12.dp))
        LooksButton(
          "Continue with Google",
          {},
          Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Outlined,
          leadingIcon = {
            Text("G", color = Color(0xFF4285F4), fontWeight = FontWeight.Bold)
          },
        )
        Spacer(Modifier.weight(1f))
        Text(
          "Joining a circle turns on location and history sharing.\nThis app is not an emergency service.",
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Preview(name = "Map overlay · dark", group = "Looks screens", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun MapOverlayPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Box(
      Modifier
        .fillMaxSize()
        .background(Color(0xFF101720)),
    ) {
      MapBackdrop(Modifier.matchParentSize())
      Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          PreviewPill("Family", trailingChevron = true)
          PreviewPill("Live · 30 s", leadingDot = true)
        }
        Spacer(Modifier.height(8.dp))
        PreviewPill("Sharing always on · history on", leadingDot = true)
        Spacer(Modifier.weight(1f))
        LooksCard(Modifier.fillMaxWidth()) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MapMember("A", "A · you", "12s · ±10 m · 55%", peer = false, Modifier.weight(1f))
            MapMember("B", "B", "40s · ±100 m · 95%", peer = true, Modifier.weight(1f))
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          MapNavItem("Map", Icons.Filled.Place, active = true)
          MapNavItem("Circles", Icons.Filled.Person, active = false)
          MapNavItem("Alerts", Icons.Filled.Notifications, active = false)
          MapNavItem("Settings", Icons.Filled.Settings, active = false)
        }
      }
      Column(
        Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
      ) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Icon(
            Icons.Filled.Place,
            contentDescription = "Recenter",
            modifier = Modifier.padding(12.dp),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.errorContainer,
          contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) {
          Text(
            "SOS",
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          )
        }
      }
    }
  }
}

@Preview(name = "Circle card · light", group = "Looks screens", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun CircleCardPreview() {
  LooksTheme(LooksThemeMode.Light) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(LooksTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("Circles", style = MaterialTheme.typography.headlineLarge)
        CircleSummaryCard(
          name = "Family",
          role = "Owner",
          meta = "Live + history · 1 place · 3 members",
          initials = listOf("A", "B", "+1"),
        )
        CircleSummaryCard(
          name = "Work",
          role = "Member",
          meta = "Live + history · 0 places · 2 members",
          initials = listOf("C", "D"),
        )
        LooksButton("Create circle", {}, Modifier.fillMaxWidth())
        LooksButton("Join with code", {}, Modifier.fillMaxWidth(), variant = LooksButtonVariant.Outlined)
        LooksCard {
          Text("Sharing is always on", style = MaterialTheme.typography.titleSmall)
          Spacer(Modifier.height(4.dp))
          Text(
            "Joining turns on live location and history, and lets members ring your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Preview(name = "Member detail · dark", group = "Looks screens", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun MemberDetailPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(LooksTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PreviewTopBar("Family")
        LooksCard {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            LooksAvatar("B", size = 52.dp, tone = LooksAvatarTone.Peer)
            Column(Modifier.weight(1f)) {
              Text("Budi Santoso", style = MaterialTheme.typography.titleLarge)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                LooksLiveDot()
                Text(
                  "Live · 40 s ago · Family",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            LooksStatusPill("Member")
          }
        }
        MemberLocationCard()
        StatusGrid()
        LastAlertCard()
        var activityExpanded by remember { mutableStateOf(true) }
        LooksExpandableSection(
          label = "Recent activity",
          count = "2 events",
          expanded = activityExpanded,
          onExpandedChange = { activityExpanded = it },
        ) {
          LooksCard {
            ActivityRow("Arrived at Home", "2 min ago")
            HorizontalDivider()
            ActivityRow("Left Work", "1 h ago")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LooksButton(
            "Ring phone",
            {},
            Modifier.weight(1f),
            leadingIcon = { Icon(Icons.Filled.Notifications, contentDescription = null, Modifier.size(18.dp)) },
          )
          LooksButton(
            "History",
            {},
            Modifier.weight(1f),
            variant = LooksButtonVariant.Outlined,
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, Modifier.size(18.dp)) },
          )
        }
        TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
          Text("Remove from circle", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Preview(name = "Place edit · dark", group = "Looks screens", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun PlaceEditPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(LooksTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PreviewTopBar("Edit place")
        PlaceMapCard()
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            Icons.Filled.Place,
            contentDescription = null,
            tint = LocalLooksExtendedColors.current.place,
          )
          Column(Modifier.weight(1f)) {
            Text("Jl. Karya Barat No. 12", style = MaterialTheme.typography.titleSmall)
            Text(
              "Jakarta · −6.1754, 106.8272",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          TextButton(onClick = {}) { Text("Change") }
        }
        LooksTextField("Home", {}, "Place name")
        LooksCard {
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Radius", style = MaterialTheme.typography.titleSmall)
            Text(
              "120 m",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(value = 0.07f, onValueChange = {})
          Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("50 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            Text("1 km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
          }
        }
        LooksCard {
          LooksStatusRow("Alert on arrive", "Sent immediately") {
            LooksStatusPill("On", tone = LooksStatusTone.Positive)
          }
          HorizontalDivider()
          LooksStatusRow("Alert on leave", "Sent immediately") {
            LooksStatusPill("On", tone = LooksStatusTone.Positive)
          }
        }
        Text(
          "Alerts are sent immediately and can't be turned off.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
        LooksButton("Save changes", {}, Modifier.fillMaxWidth())
        TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
          Text("Delete place", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Preview(name = "Incoming ring · dark", group = "Looks screens", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun IncomingRingPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Box(
      Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors = listOf(Color(0xFF122033), BrandBackgroundDark),
          ),
        ),
    ) {
      Column(
        Modifier
          .fillMaxSize()
          .padding(24.dp),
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            LooksLiveDot()
            Text(
              "Family",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(Modifier.height(24.dp))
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
          LooksAvatar("B", size = 104.dp, tone = LooksAvatarTone.Peer)
        }
        Spacer(Modifier.height(20.dp))
        Text("Budi Santoso", style = MaterialTheme.typography.headlineLarge)
        Text(
          "is ringing your phone",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          PreviewPill("Up to 20 s")
          PreviewPill("Alarm stream")
          PreviewPill("DND access")
        }
        Spacer(Modifier.weight(1f))
        LooksButton(
          "Stop ring",
          {},
          Modifier.fillMaxWidth(),
          leadingIcon = { Icon(Icons.Filled.Notifications, contentDescription = null, Modifier.size(18.dp)) },
        )
        Spacer(Modifier.height(8.dp))
        LooksButton(
          "Open map",
          {},
          Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Outlined,
          leadingIcon = { Icon(Icons.Filled.Place, contentDescription = null, Modifier.size(18.dp)) },
        )
        Spacer(Modifier.height(8.dp))
        Text(
          "Stops automatically after 20 s · best effort",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }
    }
  }
}

@Preview(name = "Permissions · dark", group = "Looks screens", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun PermissionsPreview() {
  LooksTheme(LooksThemeMode.Dark) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(LooksTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          Text("Permissions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
          Text(
            "2 of 4",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LooksCard {
          Box(
            Modifier
              .size(42.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Spacer(Modifier.height(12.dp))
          Text("Set up Looks", style = MaterialTheme.typography.headlineMedium)
          Text(
            "These permissions keep location sharing and ringing working while the screen is off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        LooksCard {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
              Text("In a circle, sharing is always on", style = MaterialTheme.typography.titleSmall)
              Text(
                "Location, history and ringing stay on while you are a member. You can leave any time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        LooksCard {
          LooksPermissionRow(
            icon = Icons.Filled.Place,
            title = "Location",
            subtitle = "Precise · while using the app",
            state = LooksPermissionState.Granted,
          )
          HorizontalDivider()
          LooksPermissionRow(
            icon = Icons.Filled.Home,
            title = "Background location",
            subtitle = "Keep sharing when the screen is off",
            state = LooksPermissionState.Required,
          )
          HorizontalDivider()
          LooksPermissionRow(
            icon = Icons.Filled.Notifications,
            title = "Notifications",
            subtitle = "Alerts, SOS and ring requests",
            state = LooksPermissionState.Granted,
          )
          HorizontalDivider()
          LooksPermissionRow(
            icon = Icons.Filled.Lock,
            title = "Do Not Disturb access",
            subtitle = "Lets ringing use the alarm stream",
            state = LooksPermissionState.Required,
          )
        }
        Text(
          "Android controls these permissions. You can change them later in system settings.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
        LooksButton("Continue", {}, Modifier.fillMaxWidth(), enabled = false)
        Text(
          "Grant background location and DND access to continue.",
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Preview(name = "Circle detail · light", group = "Looks screens", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun CircleDetailPreview() {  LooksTheme(LooksThemeMode.Light) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(LooksTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PreviewTopBar("Circle")
        LooksCard {
          Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text("Family", style = MaterialTheme.typography.headlineMedium)
              Text(
                "3 members · 2 places · 1 invite active",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            LooksStatusPill("Owner")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LooksButton(
            "Live map",
            {},
            Modifier.weight(1f),
            leadingIcon = { Icon(Icons.Filled.Place, contentDescription = null, Modifier.size(17.dp)) },
          )
          LooksButton(
            "History",
            {},
            Modifier.weight(1f),
            variant = LooksButtonVariant.Outlined,
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, Modifier.size(17.dp)) },
          )
        }
        LooksSectionLabel("Members")
        LooksCard {
          DetailMemberRow("A", "Ayu Pratama", "You · Owner", "Live", peer = false)
          HorizontalDivider()
          DetailMemberRow("B", "Budi Santoso", "Member", "40 s", peer = true)
          HorizontalDivider()
          DetailMemberRow("C", "Citra Lestari", "Member", "2 min", peer = false)
        }
        var placesExpanded by remember { mutableStateOf(true) }
        LooksExpandableSection(
          label = "Places",
          count = "2",
          expanded = placesExpanded,
          onExpandedChange = { placesExpanded = it },
        ) {
          LooksCard {
            DetailPlaceRow("Home", "120 m radius · Jl. Karya Barat No. 12")
            HorizontalDivider()
            DetailPlaceRow("Work", "200 m radius · Menara Karya")
            TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
              Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add place")
            }
          }
        }
        LooksCard {
          Text("INVITE CODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            "K7F2Q9",
            style = MaterialTheme.typography.titleLarge.copy(
              fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
              letterSpacing = 1.sp,
            ),
          )
          Text(
            "Expires in 24 h · 5 uses",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
          )
        }
        TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
          Text("Leave circle", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

@Preview(name = "Settings · light", group = "Looks screens", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun SettingsPreview() {
  val user = AuthUser(
    uid = "preview",
    email = "ayu.pratama@example.com",
    displayName = "Ayu Pratama",
    isEmailVerified = true,
    providerIds = setOf("password", "google.com"),
  )
  LooksTheme(LooksThemeMode.Light) {
    SettingsScreen(
      user = user,
      state = AuthUiState(user = user, loading = false),
      themeMode = LooksThemeMode.System,
      ringOptIn = true,
      onThemeModeChange = {},
      onRingOptInChange = {},
      onSignOut = {},
      onGoogleToken = {},
      onGoogleError = {},
      onResendVerification = {},
    )
  }
}

@Composable
private fun PreviewTopBar(title: String) {
  Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
    Icon(Icons.Filled.MoreVert, contentDescription = "More")
  }
}

@Composable
private fun CircleSummaryCard(
  name: String,
  role: String,
  meta: String,
  initials: List<String>,
) {
  LooksCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.titleLarge)
      }
      LooksStatusPill(role)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      initials.forEach { LooksAvatar(it, size = 32.dp) }
    }
    Spacer(Modifier.height(10.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      LooksLiveDot()
      Text(
        meta,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MemberLocationCard() {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = LooksTokens.CardShape,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha),
    ),
  ) {
    Column {
      Box(
        Modifier
          .fillMaxWidth()
          .height(100.dp)
          .background(Color(0xFF101720)),
      ) {
        MapBackdrop(Modifier.matchParentSize())
        Box(
          Modifier
            .align(Alignment.Center)
            .size(64.dp)
            .border(1.dp, LocalLooksExtendedColors.current.peer.copy(alpha = 0.3f), CircleShape),
        )
        LooksAvatar(
          "B",
          modifier = Modifier.align(Alignment.Center),
          size = 28.dp,
          tone = LooksAvatarTone.Peer,
        )
      }
      Column(Modifier.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            Icons.Filled.Home,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = LocalLooksExtendedColors.current.place,
          )
          Spacer(Modifier.width(5.dp))
          Text("At Home", style = MaterialTheme.typography.titleSmall)
          Spacer(Modifier.weight(1f))
          TextButton(onClick = {}) { Text("Open in Maps") }
        }
        Text(
          "Jl. Karya Barat No. 12, Jakarta",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          "−6.1754, 106.8272 · ±100 m",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }
    }
  }
}

@Composable
private fun StatusGrid() {
  LooksCard {
    Row {
      StatusCell("Battery", "95%", "Charging", Modifier.weight(1f))
      StatusCell("Accuracy", "±100 m", null, Modifier.weight(1f))
    }
    HorizontalDivider()
    Row {
      StatusCell("Motion", "Stationary", null, Modifier.weight(1f))
      StatusCell("Updated", "40 s ago", null, Modifier.weight(1f))
    }
  }
}

@Composable
private fun StatusCell(
  label: String,
  value: String,
  unit: String?,
  modifier: Modifier = Modifier,
) {
  Column(modifier.padding(vertical = 4.dp)) {
    Text(
      label.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
      ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.Bottom) {
      Text(
        value,
        style = MaterialTheme.typography.titleMedium.copy(
          fontWeight = FontWeight.SemiBold,
          fontFeatureSettings = "tnum",
        ),
      )
      if (unit != null) {
        Spacer(Modifier.width(5.dp))
        Text(
          unit,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun LastAlertCard() {
  LooksCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        Icons.Filled.Home,
        contentDescription = null,
        tint = LocalLooksExtendedColors.current.success,
      )
      Spacer(Modifier.width(10.dp))
      Column(Modifier.weight(1f)) {
        Text("Last alert · Arrived at Home", style = MaterialTheme.typography.titleSmall)
        Text(
          "2 min ago · Family",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ActivityRow(title: String, time: String) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      Icons.Filled.Place,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = LocalLooksExtendedColors.current.success,
    )
    Spacer(Modifier.width(8.dp))
    Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Text(
      time,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.outline,
    )
  }
}

@Composable
private fun PlaceMapCard() {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = LooksTokens.CardShape,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha),
    ),
  ) {
    Box(
      Modifier
        .fillMaxWidth()
        .height(220.dp)
        .background(Color(0xFF101720)),
    ) {
      MapBackdrop(Modifier.matchParentSize())
      Box(
        Modifier
          .align(Alignment.Center)
          .size(150.dp)
          .background(LocalLooksExtendedColors.current.place.copy(alpha = 0.10f), CircleShape)
          .border(1.dp, LocalLooksExtendedColors.current.place.copy(alpha = 0.5f), CircleShape),
      )
      Box(
        Modifier
          .align(Alignment.Center)
          .size(28.dp)
          .clip(CircleShape)
          .background(LocalLooksExtendedColors.current.place)
          .border(3.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Filled.Home,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = Color(0xFF3D2A00),
        )
      }
    }
  }
}

@Composable
private fun PreviewPill(
  text: String,
  leadingDot: Boolean = false,
  trailingChevron: Boolean = false,
) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (leadingDot) LooksLiveDot()
      Text(text, style = MaterialTheme.typography.labelSmall)
      if (trailingChevron) {
        Icon(
          Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

@Composable
private fun MapMember(
  initials: String,
  name: String,
  meta: String,
  peer: Boolean,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    LooksAvatar(
      initials,
      size = 32.dp,
      tone = if (peer) LooksAvatarTone.Peer else LooksAvatarTone.Primary,
    )
    Column {
      Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
      Text(
        meta,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MapNavItem(label: String, icon: ImageVector, active: Boolean) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    ) {
      Icon(
        icon,
        contentDescription = label,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp).size(18.dp),
        tint = if (active) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      )
    }
    Text(
      label,
      style = MaterialTheme.typography.labelSmall,
      color = if (active) {
        MaterialTheme.colorScheme.primary
      } else {
        MaterialTheme.colorScheme.onSurfaceVariant
      },
    )
  }
}

@Composable
private fun DetailMemberRow(
  initials: String,
  name: String,
  sub: String,
  status: String,
  peer: Boolean,
) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    LooksAvatar(
      initials,
      size = 34.dp,
      tone = if (peer) LooksAvatarTone.Peer else LooksAvatarTone.Primary,
    )
    Column(Modifier.weight(1f)) {
      Text(name, style = MaterialTheme.typography.titleSmall)
      Text(
        sub,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      LooksLiveDot()
      Text(
        status,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.outline,
    )
  }
}

@Composable
private fun DetailPlaceRow(name: String, sub: String) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(LocalLooksExtendedColors.current.placeContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        Icons.Filled.Home,
        contentDescription = null,
        modifier = Modifier.size(15.dp),
        tint = LocalLooksExtendedColors.current.onPlaceContainer,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(name, style = MaterialTheme.typography.titleSmall)
      Text(
        sub,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.outline,
    )
  }
}

@Composable
private fun MapBackdrop(modifier: Modifier = Modifier) {
  Canvas(modifier) {
    val step = 96.dp.toPx()
    var x = 0f
    while (x < size.width) {
      drawLine(Color(0xFF1E2835), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
      x += step
    }
    var y = 0f
    while (y < size.height) {
      drawLine(Color(0xFF1E2835), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
      y += step
    }
    drawRoundRect(
      color = Color(0xFF163024),
      topLeft = Offset(size.width * 0.62f, size.height * 0.12f),
      size = Size(size.width * 0.28f, size.height * 0.22f),
      cornerRadius = CornerRadius(18.dp.toPx()),
    )
    drawLine(
      color = Color(0xFF15333F),
      start = Offset(-size.width * 0.2f, size.height * 0.78f),
      end = Offset(size.width * 1.2f, size.height * 0.58f),
      strokeWidth = 42.dp.toPx(),
    )
    drawLine(
      color = Color(0xFF2A3544),
      start = Offset(-size.width * 0.2f, size.height * 0.48f),
      end = Offset(size.width * 1.2f, size.height * 0.28f),
      strokeWidth = 24.dp.toPx(),
    )
  }
}
