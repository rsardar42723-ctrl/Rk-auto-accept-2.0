package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notify.NotificationHelper
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.PermissionPopupDialog
import com.example.ui.screens.AiControlScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FiltersScreen
import com.example.ui.screens.RouteMapScreen
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RkAutoAcceptTheme
import com.example.ui.theme.TextMuted
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    NotificationHelper.ensureChannels(this)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      RkAutoAcceptTheme {
        RkAutoAcceptApp()
      }
    }
  }
}

@Composable
fun RkAutoAcceptApp(viewModel: MainViewModel = viewModel()) {
  val masterEnabled by viewModel.masterEnabled.collectAsStateWithLifecycle()
  val automationStatus by viewModel.automationStatus.collectAsStateWithLifecycle()
  val filterConfig by viewModel.filterConfig.collectAsStateWithLifecycle()
  val dailyStats by viewModel.dailyStats.collectAsStateWithLifecycle()
  val routeState by viewModel.routeState.collectAsStateWithLifecycle()
  val tripLockState by viewModel.tripLockState.collectAsStateWithLifecycle()
  val permissions by viewModel.permissions.collectAsStateWithLifecycle()
  val lastError by viewModel.lastError.collectAsStateWithLifecycle()
  val aiEnabled by viewModel.aiEnabled.collectAsStateWithLifecycle()
  val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
  val voiceState by viewModel.voiceUiState.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
  var showPermissionPopup by rememberSaveable { mutableStateOf(false) }
  var autoPopupHandledThisSession by rememberSaveable { mutableStateOf(false) }
  var pendingEnableTracking by rememberSaveable { mutableStateOf(false) }
  var pendingEnableVoice by rememberSaveable { mutableStateOf(false) }
  var pendingSingleTalk by rememberSaveable { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val notificationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshPermissions()
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Notifications enabled" else "Notification permission denied",
        )
      }
    }

  val locationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val granted =
        results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      viewModel.refreshPermissions()
      if (granted && pendingEnableTracking) {
        viewModel.setRouteTrackingEnabled(true)
      }
      pendingEnableTracking = false
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Location GPS ready" else "Location permission denied",
        )
      }
    }

  val requestLocationAndEnableTracking: (Boolean) -> Unit = { autoEnableAfterGrant ->
    pendingEnableTracking = autoEnableAfterGrant
    locationLauncher.launch(
      arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ),
    )
  }

  val handleToggleRouteTracking: (Boolean) -> Unit = { wantEnabled ->
    if (wantEnabled) {
      val started = viewModel.setRouteTrackingEnabled(true)
      if (!started) {
        requestLocationAndEnableTracking(true)
      }
    } else {
      pendingEnableTracking = false
      viewModel.setRouteTrackingEnabled(false)
    }
  }

  val micLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshPermissions()
      if (granted && pendingEnableVoice) {
        viewModel.setVoiceEnabled(true)
      } else if (granted && pendingSingleTalk) {
        viewModel.startVoiceTalkTurn()
      }
      pendingEnableVoice = false
      pendingSingleTalk = false
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Mic ready — tap TALK TO RK anytime" else "Microphone permission denied",
        )
      }
    }

  val handleToggleVoice: (Boolean) -> Unit = { wantEnabled ->
    pendingSingleTalk = false
    if (wantEnabled) {
      val started = viewModel.setVoiceEnabled(true)
      if (!started) {
        pendingEnableVoice = true
        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
      }
    } else {
      pendingEnableVoice = false
      viewModel.setVoiceEnabled(false)
    }
  }

  val handleTalkToRk: () -> Unit = {
    pendingEnableVoice = false
    val started = viewModel.startVoiceTalkTurn()
    if (!started) {
      pendingSingleTalk = true
      micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.refreshPermissions()
    if (!permissions.allCoreGranted && !autoPopupHandledThisSession) {
      showPermissionPopup = true
      autoPopupHandledThisSession = true
    }
  }

  LaunchedEffect(permissions.allCoreGranted) {
    if (permissions.allCoreGranted) {
      showPermissionPopup = false
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          viewModel.refreshPermissions()
          viewModel.onAppForegroundChanged(true)
        }
        Lifecycle.Event.ON_PAUSE -> {
          viewModel.onAppForegroundChanged(false)
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      viewModel.onAppForegroundChanged(false)
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val tabIcon = { tab: AppTab ->
    when (tab) {
      AppTab.DASHBOARD -> Icons.Filled.Dashboard
      AppTab.ROUTE_MAP -> Icons.Filled.Route
      AppTab.FILTERS -> Icons.Filled.Tune
      AppTab.AI_CONTROL -> Icons.Filled.AutoAwesome
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 640.dp

    CyberGridBackground()

    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = ObsidianSurface.copy(alpha = 0.96f),
            windowInsets = WindowInsets.navigationBars,
          ) {
            AppTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = currentTab == tab,
                onClick = { currentTab = tab },
                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = NeonGreen,
                    selectedTextColor = NeonGreen,
                    indicatorColor = NeonGreenDim,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            containerColor = ObsidianSurface.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxHeight(),
          ) {
            AppTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = currentTab == tab,
                onClick = { currentTab = tab },
                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = NeonGreen,
                    selectedTextColor = NeonGreen,
                    indicatorColor = NeonGreenDim,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        }

        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val contentModifier = Modifier.widthIn(max = 760.dp)
          when (currentTab) {
            AppTab.DASHBOARD ->
              DashboardScreen(
                masterEnabled = masterEnabled,
                status = automationStatus,
                filterConfig = filterConfig,
                dailyStats = dailyStats,
                routeState = routeState,
                tripLockState = tripLockState,
                permissions = permissions,
                voiceState = voiceState,
                lastError = lastError,
                onToggleMaster = {
                  val turningOn = !masterEnabled
                  viewModel.setMasterEnabled(turningOn)
                  if (turningOn && !permissions.allCoreGranted) {
                    showPermissionPopup = true
                  }
                },
                onToggleVoice = { handleToggleVoice(!voiceState.enabled) },
                onTogglePlatform = { viewModel.togglePlatform(it) },
                onToggleTripCompletionLock = { viewModel.setTripCompletionLockEnabled(it) },
                onToggleRouteTracking = handleToggleRouteTracking,
                onOpenRouteMap = { currentTab = AppTab.ROUTE_MAP },
                onUnlockTripManually = { viewModel.unlockTripManually() },
                onOpenPermissionPopup = { showPermissionPopup = true },
                onResetDailyStats = { viewModel.resetDailyStats() },
                modifier = contentModifier,
              )

            AppTab.ROUTE_MAP ->
              RouteMapScreen(
                routeState = routeState,
                locationGranted = permissions.locationGranted,
                onToggleTracking = handleToggleRouteTracking,
                onRequestLocationPermission = { requestLocationAndEnableTracking(true) },
                onResetRoute = {
                  viewModel.resetTodayRoute()
                  scope.launch { snackbarHostState.showSnackbar("Today's route reset to 0.00 km") }
                },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )

            AppTab.FILTERS ->
              FiltersScreen(
                currentConfig = filterConfig,
                onSaveConfig = { viewModel.saveFilterConfig(it) },
                onShowFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )

            AppTab.AI_CONTROL ->
              AiControlScreen(
                aiEnabled = aiEnabled,
                aiApiConfigured = viewModel.isAiApiConfigured(),
                uiState = aiUiState,
                voiceState = voiceState,
                microphoneGranted = permissions.microphoneGranted,
                onToggleAiEnabled = { viewModel.setAiEnabled(it) },
                onToggleVoice = handleToggleVoice,
                onTalkToRk = handleTalkToRk,
                onSelectVoiceLanguage = { viewModel.setVoiceLanguage(it) },
                onTestVoiceGreeting = { viewModel.speakTestGreeting() },
                onRequestMicPermission = {
                  pendingEnableVoice = true
                  micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onSendCommand = { viewModel.sendAiCommand(it) },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )
          }
        }
      }
    }

    if (showPermissionPopup) {
      PermissionPopupDialog(
        permissions = permissions,
        onRequestNotificationPermission = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            viewModel.markNotificationsPrompted()
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        },
        onRequestLocationPermission = { requestLocationAndEnableTracking(false) },
        onRequestMicPermission = {
          pendingEnableVoice = false
          micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        onDismiss = { showPermissionPopup = false },
      )
    }
  }
}
