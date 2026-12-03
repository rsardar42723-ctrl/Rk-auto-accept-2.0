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
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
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
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FiltersScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SimulatorScreen
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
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
  val permissions by viewModel.permissions.collectAsStateWithLifecycle()
  val activityLog by viewModel.activityLog.collectAsStateWithLifecycle()
  val lastError by viewModel.lastError.collectAsStateWithLifecycle()
  val lastSimReport by viewModel.lastSimulationReport.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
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

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val tabIcon = { tab: AppTab ->
    when (tab) {
      AppTab.DASHBOARD -> Icons.Filled.Dashboard
      AppTab.FILTERS -> Icons.Filled.Tune
      AppTab.PERMISSIONS -> Icons.Filled.Security
      AppTab.SIMULATOR -> Icons.Filled.Science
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
                permissions = permissions,
                activityLog = activityLog,
                lastError = lastError,
                onToggleMaster = { viewModel.setMasterEnabled(!masterEnabled) },
                onTogglePlatform = { viewModel.togglePlatform(it) },
                onOpenPermissions = { currentTab = AppTab.PERMISSIONS },
                onOpenSimulator = { currentTab = AppTab.SIMULATOR },
                onResetDailyStats = { viewModel.resetDailyStats() },
                onClearLogs = { viewModel.clearLogs() },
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

            AppTab.PERMISSIONS ->
              PermissionsScreen(
                permissions = permissions,
                onRequestNotificationPermission = {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  }
                },
                onRefreshPermissions = {
                  viewModel.refreshPermissions()
                  scope.launch { snackbarHostState.showSnackbar("Permission status refreshed") }
                },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )

            AppTab.SIMULATOR ->
              SimulatorScreen(
                scenarios = viewModel.builtInSimulationScenarios(),
                lastReport = lastSimReport,
                onRunSimulation = { viewModel.runSimulation(it) },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )
          }
        }
      }
    }
  }
}
