package com.looks.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.ui.circle.CircleManageScreen
import com.looks.app.ui.circle.CircleSetupScreen
import com.looks.app.ui.components.LooksLogo
import com.looks.app.ui.history.HistoryScreen
import com.looks.app.ui.home.HomeScreen
import com.looks.app.ui.map.MapScreen
import com.looks.app.ui.onboarding.IdentityScreen
import com.looks.app.ui.onboarding.PermissionsScreen
import com.looks.app.ui.onboarding.WelcomeScreen
import com.looks.app.ui.places.PlaceEditorScreen
import com.looks.app.ui.places.PlacesScreen
import com.looks.app.ui.settings.SettingsScreen
import com.looks.app.ui.theme.LooksTheme

@Composable
fun LooksApp(viewModel: MainViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.retryRealtimeIfNeeded()
    }

    val useDarkTheme = when (themeMode) {
        com.looks.app.ui.theme.ThemeMode.System -> isSystemInDarkTheme()
        com.looks.app.ui.theme.ThemeMode.Light -> false
        com.looks.app.ui.theme.ThemeMode.Dark -> true
    }

    LooksTheme(darkTheme = useDarkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when (state.stage) {
                AppStage.Loading -> LoadingScreen()
                AppStage.Welcome -> WelcomeScreen(
                    state = state,
                    onGetStarted = viewModel::onGetStarted,
                )
                AppStage.Identity -> IdentityScreen(
                    state = state,
                    onSave = viewModel::saveProfile,
                )
                AppStage.Permissions -> PermissionsScreen(
                    state = state,
                    onContinue = viewModel::onPermissionsContinue,
                    onRefresh = viewModel::refreshPermissions,
                )
                AppStage.Home -> HomeScreen(
                    state = state,
                    onSettings = viewModel::openSettings,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onCreateCircle = viewModel::openCircleSetup,
                    onJoinCircle = viewModel::openCircleSetup,
                    onManageCircle = viewModel::openCircleManage,
                    onStartTracking = viewModel::startTracking,
                    onStopTracking = viewModel::stopTracking,
                    onReconnect = viewModel::retryRealtime,
                    onOpenMap = viewModel::openMap,
                    onOpenHistory = { viewModel.openHistory() },
                    onOpenPlaces = viewModel::openPlaces,
                )
                AppStage.Map -> MapScreen(
                    state = state,
                    darkTheme = useDarkTheme,
                    onBack = viewModel::closeMap,
                    onSelectMember = viewModel::selectMember,
                    onClearSelection = viewModel::clearSelection,
                    onToggleLiveWatch = viewModel::toggleLiveWatch,
                    onToggleLiveCircle = viewModel::toggleLiveCircle,
                    onStopAllWatches = viewModel::stopAllLiveWatches,
                    onOpenHistory = viewModel::openHistory,
                    onRing = viewModel::ringMember,
                    onLocateNow = viewModel::locateMember,
                )
                AppStage.History -> HistoryScreen(
                    state = state,
                    darkTheme = useDarkTheme,
                    onBack = viewModel::closeHistory,
                    onSelectMember = viewModel::selectHistoryMember,
                    onSelectDay = viewModel::selectHistoryDay,
                    onSelectPoint = viewModel::selectHistoryPoint,
                    onSelectSegment = viewModel::selectHistorySegment,
                    onTogglePlayback = viewModel::toggleHistoryPlayback,
                    onSetPlaybackIndex = viewModel::setHistoryPlaybackIndex,
                    onSetPlaybackSpeed = viewModel::setHistoryPlaybackSpeed,
                    onDeleteMyHistory = viewModel::deleteMyHistory,
                )
                AppStage.Places -> PlacesScreen(
                    state = state,
                    onBack = viewModel::closePlaces,
                    onAdd = { viewModel.openPlaceEditor() },
                    onEdit = { place -> viewModel.openPlaceEditor(place.id) },
                    onDelete = viewModel::deletePlace,
                    onTest = viewModel::testPlace,
                )
                AppStage.PlaceEditor -> PlaceEditorScreen(
                    state = state,
                    darkTheme = useDarkTheme,
                    onBack = viewModel::closePlaceEditor,
                    onSave = viewModel::savePlace,
                )
                AppStage.CircleSetup -> CircleSetupScreen(
                    state = state,
                    onCreate = viewModel::createCircle,
                    onJoin = viewModel::joinCircle,
                    onBack = viewModel::back,
                )
                AppStage.CircleManage -> CircleManageScreen(
                    state = state,
                    onCreateInvite = viewModel::createInvite,
                    onRemoveMember = viewModel::removeMember,
                    onLeave = viewModel::leaveCircle,
                    onRefresh = viewModel::refreshCircle,
                    onBack = viewModel::back,
                )
                AppStage.Settings -> SettingsScreen(
                    state = state,
                    themeMode = themeMode,
                    onThemeChange = viewModel::setThemeMode,
                    onBack = viewModel::back,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onRetentionChange = viewModel::saveHistoryRetention,
                )
                AppStage.Error -> ErrorScreen(
                    message = state.error ?: "Something went wrong.",
                    onRetry = viewModel::retry,
                )
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LooksLogo(size = 64.dp)
        Text(
            text = "Looks",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ErrorScreen(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LooksLogo(size = 56.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.height(18.dp))
        Text(
            text = "Couldn't load Looks",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) {
            Text("Retry")
        }
    }
}
