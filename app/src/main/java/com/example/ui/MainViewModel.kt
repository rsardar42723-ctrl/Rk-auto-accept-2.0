package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.example.data.RemoteControlStateHolder
import com.example.data.RouteRepository
import com.example.data.SettingsRepository
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
import com.example.model.DailyRouteState
import com.example.model.DailyStats
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.service.AutomationForegroundService
import com.example.service.RouteTrackingForegroundService
import com.example.util.ConnectivityMonitor
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTab(val label: String) {
  DASHBOARD("Dashboard"),
  ROUTE_MAP("Map"),
  FILTERS("Filters"),
  ACCOUNT("Account"),
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext: Context = application.applicationContext
  private val repository = SettingsRepository.getInstance(appContext)
  private val routeRepository = RouteRepository.getInstance(appContext)
  private val connectivityMonitor = ConnectivityMonitor.getInstance(appContext)
  private val remoteControl = RemoteControlStateHolder.getInstance(appContext)

  val filterConfig: StateFlow<RideFilterConfig> = repository.filterConfig
  val dailyStats: StateFlow<DailyStats> = repository.dailyStats
  val masterEnabled: StateFlow<Boolean> = repository.masterEnabled
  val automationStatus: StateFlow<AutomationStatus> = repository.automationStatus
  val tripLockState: StateFlow<ActiveTripLockState> = repository.tripLockState
  val lastError: StateFlow<String?> = repository.lastError
  val lastDiagnostic: StateFlow<String?> = repository.lastDiagnostic
  val routeState: StateFlow<DailyRouteState> = routeRepository.routeState

  private val _permissions = MutableStateFlow(PermissionChecker.inspect(appContext))
  val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

  fun refreshPermissions() {
    val snapshot = PermissionChecker.inspect(appContext)
    _permissions.value = snapshot
    if (repository.masterEnabled.value && !snapshot.accessibilityEnabled) {
      repository.updateStatus(
        AutomationStatus.PERMISSION_REQUIRED,
        "Accessibility Service is OFF. Enable it to scan driver apps.",
      )
    } else if (repository.masterEnabled.value &&
      repository.automationStatus.value == AutomationStatus.PERMISSION_REQUIRED
    ) {
      repository.updateStatus(
        if (repository.isTripLockBlockingOffers()) AutomationStatus.TRIP_LOCKED else AutomationStatus.ACTIVE_MONITORING,
        null,
      )
    }

    if (routeRepository.routeState.value.trackingEnabled) {
      if (snapshot.locationGranted &&
        connectivityMonitor.isOnlineNow() &&
        remoteControl.canRunRouteTrackingNow()
      ) {
        RouteTrackingForegroundService.start(appContext)
      } else {
        routeRepository.setTrackingEnabled(false)
        RouteTrackingForegroundService.stop(appContext)
      }
    }
  }

  fun hasPromptedNotifications(): Boolean = repository.hasPromptedNotifications()

  fun markNotificationsPrompted() {
    repository.markNotificationsPrompted()
  }

  fun setMasterEnabled(enabled: Boolean) {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms

    if (enabled) {
      if (!connectivityMonitor.isOnlineNow()) {
        repository.setMasterEnabled(false)
        repository.updateStatus(AutomationStatus.ERROR, "Turn on Mobile Data or Wi-Fi to run Auto Accept.")
        return
      }
      if (remoteControl.policy.value.sessionAuthorized && !remoteControl.canRunAutoAcceptNow()) {
        repository.setMasterEnabled(false)
        repository.updateStatus(AutomationStatus.STANDBY, "Auto Accept is paused by remote admin controls.")
        return
      }
      repository.setMasterEnabled(true)
      AutomationForegroundService.start(appContext)
      if (!perms.accessibilityEnabled) {
        repository.updateStatus(
          AutomationStatus.PERMISSION_REQUIRED,
          "Master armed with overlay; enable Accessibility Service to read ride offers.",
        )
      } else {
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING, null)
      }
    } else {
      repository.setMasterEnabled(false)
      repository.updateStatus(AutomationStatus.STANDBY, null)
      AutomationForegroundService.stop(appContext, "Master switch turned OFF by driver.")
    }
  }

  fun setRouteTrackingEnabled(enabled: Boolean): Boolean {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms
    if (enabled) {
      if (!connectivityMonitor.isOnlineNow() ||
        (remoteControl.policy.value.sessionAuthorized && !remoteControl.canRunRouteTrackingNow())
      ) {
        routeRepository.setTrackingEnabled(false)
        return false
      }
      if (!perms.locationGranted) {
        routeRepository.setTrackingEnabled(false)
        return false
      }
      routeRepository.setTrackingEnabled(true)
      RouteTrackingForegroundService.start(appContext)
      return true
    } else {
      routeRepository.setTrackingEnabled(false)
      RouteTrackingForegroundService.stop(appContext)
      return true
    }
  }

  fun resetTodayRoute() {
    routeRepository.resetTodayRoute()
  }

  fun togglePlatform(platform: PlatformType) {
    repository.togglePlatform(platform)
  }

  fun setTripCompletionLockEnabled(enabled: Boolean) {
    repository.setTripCompletionLockEnabled(enabled)
  }

  fun unlockTripManually() {
    repository.unlockActiveTrip()
  }

  fun saveFilterConfig(config: RideFilterConfig) {
    repository.saveFilterConfig(config)
  }

  fun setSoundAlertEnabled(enabled: Boolean) {
    repository.saveFilterConfig(repository.filterConfig.value.copy(soundAlertEnabled = enabled))
  }

  fun setStopOnDailyTarget(enabled: Boolean) {
    repository.saveFilterConfig(repository.filterConfig.value.copy(stopOnDailyTarget = enabled))
  }

  fun resetDailyStats() {
    repository.resetDailyStats()
  }
}
