package com.looks.app.ui.shell

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.auth.AuthUiState
import com.looks.app.auth.AuthUser
import com.looks.app.data.CircleMember
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import com.looks.app.data.DeviceRepository
import com.looks.app.data.LiveLocation
import com.looks.app.data.Place
import com.looks.app.ui.alerts.AlertsScreen
import com.looks.app.ui.alerts.AlertsViewModel
import com.looks.app.ui.circles.CirclesScreen
import com.looks.app.ui.circles.CirclesViewModel
import com.looks.app.ui.history.HistoryScreen
import com.looks.app.ui.member.MemberDetailScreen
import com.looks.app.ui.place.PlaceEditScreen
import com.looks.app.ui.settings.SettingsScreen
import com.looks.app.ui.settings.SettingsViewModel
import com.looks.app.ui.theme.LooksThemeMode

private enum class MainTab(val label: String, val icon: ImageVector) {
  Map("Map", Icons.Filled.Place),
  Circles("Circles", Icons.Filled.Person),
  Alerts("Alerts", Icons.Filled.Notifications),
  Settings("Settings", Icons.Filled.Settings),
}

private data class PlaceEditorRequest(
  val circleId: String,
  val lat: Double,
  val lng: Double,
  val initial: Place? = null,
)

private data class MemberDetailRequest(
  val circle: CircleSummary,
  val memberUid: String,
  val displayName: String,
  val role: String,
  val initialLocation: LiveLocation?,
)

@Composable
fun MainShell(
  user: AuthUser,
  authState: AuthUiState,
  themeMode: LooksThemeMode,
  settings: SettingsViewModel,
  onSignOut: () -> Unit,
  onGoogleToken: (String) -> Unit,
  onGoogleError: (String) -> Unit,
  onResendVerification: () -> Unit,
  onClearMessages: () -> Unit,
  modifier: Modifier = Modifier,
  mapViewModel: MapTabViewModel = viewModel(key = "map-tab-${user.uid}") { MapTabViewModel() },
) {
  var selectedTabName by rememberSaveable { mutableStateOf(MainTab.Map.name) }
  val selectedTab = MainTab.valueOf(selectedTabName)
  var historyCircle by remember { mutableStateOf<CircleSummary?>(null) }
  var circleDetailVisible by remember { mutableStateOf(false) }
  var placeEditor by remember { mutableStateOf<PlaceEditorRequest?>(null) }
  var selectedMember by remember { mutableStateOf<MemberDetailRequest?>(null) }
  val context = LocalContext.current
  val showNavLabels = LocalDensity.current.fontScale < 1.5f
  val mapState by mapViewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(user.uid) {
    runCatching { DeviceRepository(context.applicationContext).register() }
  }

  BackHandler(enabled = historyCircle != null) {
    historyCircle = null
  }

  placeEditor?.let { request ->
    PlaceEditScreen(
      circleId = request.circleId,
      lat = request.lat,
      lng = request.lng,
      initial = request.initial,
      onBack = { placeEditor = null },
      onSaved = { placeEditor = null },
    )
    return
  }

  historyCircle?.let { circle ->
    HistoryScreen(
      circleId = circle.id,
      circleName = circle.name,
      onBack = { historyCircle = null },
    )
    return
  }

  selectedMember?.let { request ->
    MemberDetailScreen(
      circle = request.circle,
      memberUid = request.memberUid,
      displayName = request.displayName,
      role = request.role,
      initialLocation = request.initialLocation,
      onBack = { selectedMember = null },
      onHistory = { historyCircle = request.circle },
      onRemoved = { selectedMember = null },
    )
    return
  }

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    bottomBar = {
      if (!circleDetailVisible) {
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
          tonalElevation = 0.dp,
        ) {
          MainTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            NavigationBarItem(
              selected = selected,
              onClick = {
                selectedTabName = tab.name
                if (tab != MainTab.Circles) circleDetailVisible = false
              },
              icon = { Icon(tab.icon, contentDescription = tab.label) },
              label = if (showNavLabels) {
                { Text(tab.label) }
              } else {
                null
              },
              colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .then(
          if (circleDetailVisible && selectedTab == MainTab.Circles) {
            Modifier.navigationBarsPadding()
          } else {
            Modifier
          },
        ),
    ) {
      when (selectedTab) {
        MainTab.Map -> MapTab(
          viewModel = mapViewModel,
          onOpenCircles = { selectedTabName = MainTab.Circles.name },
          onOpenMember = { circle, member ->
            selectedMember = MemberDetailRequest(
              circle = circle,
              memberUid = member.uid,
              displayName = member.displayName,
              role = member.role,
              initialLocation = member.location,
            )
          },
        )
        MainTab.Circles -> CirclesScreen(
          onBack = {},
          onOpenMap = { circle ->
            mapViewModel.select(circle)
            circleDetailVisible = false
            selectedTabName = MainTab.Map.name
          },
          onOpenHistory = { circle -> historyCircle = circle },
          onEditPlace = { circle, place ->
            placeEditor = PlaceEditorRequest(circle.id, place.lat, place.lng, place)
          },
          onOpenMember = { circle, member ->
            selectedMember = MemberDetailRequest(
              circle = circle,
              memberUid = member.uid,
              displayName = member.displayName,
              role = member.role,
              initialLocation = null,
            )
          },
          showBack = false,
          onDetailVisibilityChanged = { circleDetailVisible = it },
          viewModel = viewModel(key = "circles-${user.uid}") {
            CirclesViewModel(CirclesRepository())
          },
        )
        MainTab.Alerts -> AlertsScreen(
          circles = mapState.circles,
          onAddPlace = { circle ->
            val location = lastKnownLocation(context)
            if (location == null) {
              Toast.makeText(
                context,
                "Waiting for your location. Open the map and try again.",
                Toast.LENGTH_LONG,
              ).show()
            } else {
              placeEditor = PlaceEditorRequest(circle.id, location.first, location.second)
            }
          },
          onOpenCircles = { selectedTabName = MainTab.Circles.name },
          viewModel = viewModel(key = "alerts-${user.uid}") { AlertsViewModel() },
        )
        MainTab.Settings -> SettingsScreen(
          user = user,
          state = authState,
          themeMode = themeMode,
          onThemeModeChange = settings::setThemeMode,
          onSignOut = {
            onClearMessages()
            onSignOut()
          },
          onGoogleToken = onGoogleToken,
          onGoogleError = onGoogleError,
          onResendVerification = onResendVerification,
        )
      }
    }
  }
}

@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: android.content.Context): Pair<Double, Double>? {
  val fine = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_FINE_LOCATION,
  ) == PackageManager.PERMISSION_GRANTED
  val coarse = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_COARSE_LOCATION,
  ) == PackageManager.PERMISSION_GRANTED
  if (!fine && !coarse) return null

  val manager = context.getSystemService(LocationManager::class.java) ?: return null
  return listOf(
    LocationManager.GPS_PROVIDER,
    LocationManager.NETWORK_PROVIDER,
    LocationManager.PASSIVE_PROVIDER,
  ).firstNotNullOfOrNull { provider ->
    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
  }?.let { it.latitude to it.longitude }
}
