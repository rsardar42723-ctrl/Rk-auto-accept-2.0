package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.example.data.SettingsRepository
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
import com.example.model.DailyStats
import com.example.model.LogOutcome
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.service.AutomationForegroundService
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTab(val label: String) {
  DASHBOARD("Dashboard"),
  FILTERS("Filters"),
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext: Context = application.applicationContext
  private val repository = SettingsRepository.getInstance(appContext)

  val filterConfig: StateFlow<RideFilterConfig> = repository.filterConfig
  val dailyStats: StateFlow<DailyStats> = repository.dailyStats
  val masterEnabled: StateFlow<Boolean> = repository.masterEnabled
  val automationStatus: StateFlow<AutomationStatus> = repository.automationStatus
  val tripLockState: StateFlow<ActiveTripLockState> = repository.tripLockState
  val activityLog = repository.activityLog
  val lastError: StateFlow<String?> = repository.lastError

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
  }

  fun hasPromptedNotifications(): Boolean = repository.hasPromptedNotifications()

  fun markNotificationsPrompted() {
    repository.markNotificationsPrompted()
  }

  fun setMasterEnabled(enabled: Boolean) {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms

    if (enabled) {
      repository.setMasterEnabled(true)
      AutomationForegroundService.start(appContext)
      if (!perms.accessibilityEnabled) {
        repository.updateStatus(
          AutomationStatus.PERMISSION_REQUIRED,
          "Master armed with overlay; enable Accessibility Service to read ride offers.",
        )
        repository.appendLog(
          platform = null,
          title = "Master Switch Armed (Setup Incomplete)",
          detail = "Accessibility Service is disabled. Use the permission popup to enable it.",
          outcome = LogOutcome.SYSTEM_EVENT,
        )
      } else {
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING, null)
        repository.appendLog(
          platform = null,
          title = "Master Automation ON",
          detail = "Monitoring ${repository.filterConfig.value.enabledPlatforms.joinToString { it.shortTag }}.",
          outcome = LogOutcome.SYSTEM_EVENT,
        )
      }
    } else {
      repository.setMasterEnabled(false)
      repository.updateStatus(AutomationStatus.STANDBY, null)
      AutomationForegroundService.stop(appContext, "Master switch turned OFF by driver.")
      repository.appendLog(
        platform = null,
        title = "Master Automation OFF",
        detail = "Automation paused and floating RK icon removed.",
        outcome = LogOutcome.SYSTEM_EVENT,
      )
    }
  }

  fun togglePlatform(platform: PlatformType) {
    repository.togglePlatform(platform)
  }

  fun setTripCompletionLockEnabled(enabled: Boolean) {
    repository.setTripCompletionLockEnabled(enabled)
    repository.appendLog(
      platform = null,
      title = if (enabled) "Trip Completion Lock ON" else "Trip Completion Lock OFF",
      detail =
        if (enabled) {
          "Auto-accept will pause after 1 ride until the trip ends."
        } else {
          "Auto-accept will stay armed continuously."
        },
      outcome = LogOutcome.SYSTEM_EVENT,
    )
  }

  fun unlockTripManually() {
    val platform = repository.tripLockState.value.platform
    repository.unlockActiveTrip()
    repository.appendLog(
      platform = platform,
      title = "Trip Marked Complete — Resumed",
      detail = "Trip lock cleared by driver. Auto-accept resumed.",
      outcome = LogOutcome.SYSTEM_EVENT,
    )
  }

  fun saveFilterConfig(config: RideFilterConfig) {
    repository.saveFilterConfig(config)
    repository.appendLog(
      platform = null,
      title = "Filter Matrix Saved",
      detail =
        "Min ₹${config.minFareInr.toInt()} • MaxPickup ${config.maxPickupDistanceKm}km • Min ₹${config.minEarningPerKmInr.toInt()}/km • MaxTrip ${config.maxTripDistanceKm}km",
      outcome = LogOutcome.SYSTEM_EVENT,
    )
  }

  fun resetDailyStats() {
    repository.resetDailyStats()
  }

  fun clearLogs() {
    repository.clearLogs()
  }
}
