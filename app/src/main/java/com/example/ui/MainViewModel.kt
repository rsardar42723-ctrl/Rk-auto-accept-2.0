package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Rect
import androidx.lifecycle.AndroidViewModel
import com.example.data.SettingsRepository
import com.example.engine.DuplicateOfferGuard
import com.example.engine.RideFilterEngine
import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.AutomationStatus
import com.example.model.DailyStats
import com.example.model.LogOutcome
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.model.UiNodeSnapshot
import com.example.notify.NotificationHelper
import com.example.notify.SoundAlertPlayer
import com.example.platform.PlatformHandlerRegistry
import com.example.service.AutomationForegroundService
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTab(val label: String) {
  DASHBOARD("Dashboard"),
  FILTERS("Filters"),
  PERMISSIONS("Permissions"),
  SIMULATOR("Sim Lab"),
}

data class SimulationScenario(
  val id: String,
  val title: String,
  val subtitle: String,
  val platform: PlatformType,
  val offerTree: UiNodeSnapshot,
  val postActionTree: UiNodeSnapshot,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext: Context = application.applicationContext
  private val repository = SettingsRepository.getInstance(appContext)
  private val filterEngine = RideFilterEngine()
  private val simDuplicateGuard = DuplicateOfferGuard(cooldownMs = 5_000L)

  val filterConfig: StateFlow<RideFilterConfig> = repository.filterConfig
  val dailyStats: StateFlow<DailyStats> = repository.dailyStats
  val masterEnabled: StateFlow<Boolean> = repository.masterEnabled
  val automationStatus: StateFlow<AutomationStatus> = repository.automationStatus
  val activityLog = repository.activityLog
  val lastError: StateFlow<String?> = repository.lastError

  private val _permissions = MutableStateFlow(PermissionChecker.inspect(appContext))
  val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

  private val _lastSimulationReport = MutableStateFlow<String?>(null)
  val lastSimulationReport: StateFlow<String?> = _lastSimulationReport.asStateFlow()

  fun refreshPermissions() {
    val snapshot = PermissionChecker.inspect(appContext)
    _permissions.value = snapshot
    if (repository.masterEnabled.value && !snapshot.accessibilityEnabled) {
      repository.updateStatus(
        AutomationStatus.PERMISSION_REQUIRED,
        "Accessibility Service is OFF. Enable it in Permissions tab to scan driver apps.",
      )
    } else if (repository.masterEnabled.value &&
      repository.automationStatus.value == AutomationStatus.PERMISSION_REQUIRED
    ) {
      repository.updateStatus(AutomationStatus.ACTIVE_MONITORING, null)
    }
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
          detail = "Accessibility Service is disabled. Open Permissions tab to complete setup.",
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

  fun runSimulation(scenario: SimulationScenario) {
    val handler = PlatformHandlerRegistry.forPlatform(scenario.platform)
    val config = repository.filterConfig.value
    val stats = repository.dailyStats.value

    val offer = handler.detectOffer(scenario.offerTree)
    if (offer == null) {
      val msg = "[SIMULATED] Parser did not detect an offer card in ${scenario.title}."
      _lastSimulationReport.value = msg
      repository.appendLog(
        platform = scenario.platform,
        title = "Simulation Parse Failed",
        detail = msg,
        outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
        isSimulated = true,
      )
      return
    }

    val evaluation = filterEngine.evaluate(offer, config, stats)
    if (!evaluation.matched) {
      repository.recordIgnoredOffer()
      val msg = "[SIMULATED] Ignored ${offer.platform.displayName}: ${evaluation.failureReasons.joinToString("; ")}"
      _lastSimulationReport.value = msg
      repository.appendLog(
        platform = offer.platform,
        title = "Sim Offer Ignored",
        detail = "${evaluation.passSummary} • ${evaluation.failureReasons.joinToString("; ")}",
        outcome = LogOutcome.IGNORED_FILTER,
        isSimulated = true,
      )
      return
    }

    if (!simDuplicateGuard.tryAcquire(offer)) {
      val msg = "[SIMULATED] Duplicate click blocked by 5s simulation cooldown (${offer.fingerprint()})."
      _lastSimulationReport.value = msg
      repository.appendLog(
        platform = offer.platform,
        title = "Duplicate Click Prevented",
        detail = msg,
        outcome = LogOutcome.IGNORED_DUPLICATE,
        isSimulated = true,
      )
      return
    }

    try {
      val action = handler.findAcceptAction(scenario.offerTree)
      val actionLabel =
        when (action) {
          is AcceptActionTarget.ClickNode ->
            if (action.isMatchButton) "Tapped Match (${action.label})" else "Clicked (${action.label})"
          is AcceptActionTarget.SlideGesture -> "Dispatched Slide (${action.label})"
          is AcceptActionTarget.PendingDelayed -> "Action delayed: ${action.reason}"
          null -> "No accept control found"
        }

      if (action == null || action is AcceptActionTarget.PendingDelayed) {
        val msg = "[SIMULATED] Matched filters (${evaluation.passSummary}), but $actionLabel."
        _lastSimulationReport.value = msg
        repository.appendLog(
          platform = offer.platform,
          title = "Sim Control Missing",
          detail = msg,
          outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
          isSimulated = true,
        )
        return
      }

      if (config.soundAlertEnabled) {
        SoundAlertPlayer.playMatchChime()
      }

      val verification = handler.verifyAcceptance(scenario.postActionTree, offer)
      when (verification) {
        is AcceptanceVerification.ConfirmedAccepted -> {
          repository.recordAcceptedRide(offer.fareInr)
          val msg =
            "[SIMULATED] $actionLabel -> VERIFIED ACCEPTED (${verification.evidence}). ${evaluation.passSummary}"
          _lastSimulationReport.value = msg
          repository.appendLog(
            platform = offer.platform,
            title = "Sim Ride Verified Accepted",
            detail = "$actionLabel • ${evaluation.passSummary}",
            outcome = LogOutcome.ACCEPTED_VERIFIED,
            isSimulated = true,
          )
          NotificationHelper.notifyRideAccepted(
            context = appContext,
            offer = offer,
            verificationNote = verification.evidence,
            isSimulated = true,
          )
        }
        is AcceptanceVerification.ExpiredOrTaken -> {
          val msg =
            "[SIMULATED] $actionLabel -> NOT ACCEPTED (${verification.reason}). Ride counter NOT incremented."
          _lastSimulationReport.value = msg
          repository.appendLog(
            platform = offer.platform,
            title = "Sim Offer Taken/Expired",
            detail = "$actionLabel • ${verification.reason}",
            outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
            isSimulated = true,
          )
        }
        is AcceptanceVerification.OfferStillActive,
        is AcceptanceVerification.UnknownScreen -> {
          val msg =
            "[SIMULATED] $actionLabel -> Screen unverified; ride NOT counted as accepted."
          _lastSimulationReport.value = msg
          repository.appendLog(
            platform = offer.platform,
            title = "Sim Verification Unconfirmed",
            detail = msg,
            outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
            isSimulated = true,
          )
        }
      }
    } finally {
      simDuplicateGuard.releaseInFlight(offer)
    }
  }

  fun builtInSimulationScenarios(): List<SimulationScenario> =
    listOf(
      SimulationScenario(
        id = "rapido_slide_pass",
        title = "Rapido Captain • High-Yield Slide",
        subtitle = "₹145 • 1.8 km pickup • 8.5 km trip • Slide to Accept -> Verified",
        platform = PlatformType.RAPIDO_CAPTAIN,
        offerTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "New Bike Order"),
                UiNodeSnapshot(text = "₹145"),
                UiNodeSnapshot(text = "Pickup: 1.8 km away"),
                UiNodeSnapshot(text = "Drop: 8.5 km"),
                UiNodeSnapshot(
                  text = "Slide to Accept",
                  className = "android.widget.SeekBar",
                  bounds = Rect(80, 1750, 1000, 1900),
                ),
              ),
          ),
        postActionTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "On the way to pickup"),
                UiNodeSnapshot(text = "Customer OTP: 4821"),
                UiNodeSnapshot(text = "Navigate", isClickable = true),
              ),
          ),
      ),
      SimulationScenario(
        id = "uber_match_win",
        title = "Uber Driver • Trip Radar Match (Won)",
        subtitle = "₹240 • 2.2 km pickup • 14.0 km trip • Match button -> Verified",
        platform = PlatformType.UBER_DRIVER,
        offerTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Trip Radar • UberGo"),
                UiNodeSnapshot(text = "₹240.00"),
                UiNodeSnapshot(text = "2.2 km away (6 min)"),
                UiNodeSnapshot(text = "14.0 km trip"),
                UiNodeSnapshot(
                  text = "Match",
                  className = "android.widget.Button",
                  isClickable = true,
                  bounds = Rect(120, 1780, 960, 1920),
                ),
              ),
          ),
        postActionTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Picking up Rahul"),
                UiNodeSnapshot(text = "Head to MG Road"),
                UiNodeSnapshot(text = "Navigate", isClickable = true),
              ),
          ),
      ),
      SimulationScenario(
        id = "uber_match_taken",
        title = "Uber Driver • Trip Radar (Taken)",
        subtitle = "₹190 • 1.5 km pickup • 10 km trip -> Another driver matched (No false count)",
        platform = PlatformType.UBER_DRIVER,
        offerTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Trip Radar • Premier"),
                UiNodeSnapshot(text = "₹190"),
                UiNodeSnapshot(text = "Pickup 1.5 km"),
                UiNodeSnapshot(text = "Trip 10.0 km"),
                UiNodeSnapshot(
                  text = "Match",
                  className = "android.widget.Button",
                  isClickable = true,
                  bounds = Rect(120, 1780, 960, 1920),
                ),
              ),
          ),
        postActionTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Trip no longer available"),
                UiNodeSnapshot(text = "Accepted by another driver"),
              ),
          ),
      ),
      SimulationScenario(
        id = "porter_swipe_pass",
        title = "Porter Partner • 3-Wheeler Order",
        subtitle = "₹320 • 2.4 km pickup • 12.0 km trip • Swipe to Accept -> Verified",
        platform = PlatformType.PORTER_PARTNER,
        offerTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "3 Wheeler Order"),
                UiNodeSnapshot(text = "₹320"),
                UiNodeSnapshot(text = "2.4 km to pickup"),
                UiNodeSnapshot(text = "Drop distance: 12.0 km"),
                UiNodeSnapshot(
                  text = "Swipe to Accept",
                  className = "android.widget.SeekBar",
                  bounds = Rect(90, 1800, 990, 1940),
                ),
              ),
          ),
        postActionTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Order Accepted"),
                UiNodeSnapshot(text = "Navigate to Pickup", isClickable = true),
                UiNodeSnapshot(text = "Customer Details"),
              ),
          ),
      ),
      SimulationScenario(
        id = "rapido_low_fare_reject",
        title = "Rapido Captain • Low Fare Filter Test",
        subtitle = "₹35 • 6.5 km pickup • 4.0 km trip -> Blocked by filter engine",
        platform = PlatformType.RAPIDO_CAPTAIN,
        offerTree =
          UiNodeSnapshot(
            children =
              listOf(
                UiNodeSnapshot(text = "Bike Order"),
                UiNodeSnapshot(text = "₹35"),
                UiNodeSnapshot(text = "Pickup 6.5 km away"),
                UiNodeSnapshot(text = "Drop 4.0 km"),
                UiNodeSnapshot(
                  text = "Accept",
                  className = "android.widget.Button",
                  isClickable = true,
                  bounds = Rect(100, 1800, 980, 1930),
                ),
              ),
          ),
        postActionTree = UiNodeSnapshot(),
      ),
    )
}
