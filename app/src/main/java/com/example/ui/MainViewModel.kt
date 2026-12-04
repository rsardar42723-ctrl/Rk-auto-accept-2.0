package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiControlActionPlan
import com.example.ai.AiControlRepository
import com.example.ai.AiControlUiState
import com.example.ai.AppControlSnapshot
import com.example.ai.GeminiApiControlRepository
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
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot
import com.example.voice.RkVoiceAction
import com.example.voice.RkVoiceCommandParser
import com.example.voice.RkVoiceEngine
import com.example.voice.SpeechLanguage
import com.example.voice.VoiceUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
  DASHBOARD("Dashboard"),
  ROUTE_MAP("Map"),
  FILTERS("Filters"),
  AI_CONTROL("RK"),
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext: Context = application.applicationContext
  private val repository = SettingsRepository.getInstance(appContext)
  private val routeRepository = RouteRepository.getInstance(appContext)
  private val aiControlRepository: AiControlRepository = GeminiApiControlRepository()

  val filterConfig: StateFlow<RideFilterConfig> = repository.filterConfig
  val dailyStats: StateFlow<DailyStats> = repository.dailyStats
  val masterEnabled: StateFlow<Boolean> = repository.masterEnabled
  val automationStatus: StateFlow<AutomationStatus> = repository.automationStatus
  val tripLockState: StateFlow<ActiveTripLockState> = repository.tripLockState
  val lastError: StateFlow<String?> = repository.lastError
  val routeState: StateFlow<DailyRouteState> = routeRepository.routeState

  private val _permissions = MutableStateFlow(PermissionChecker.inspect(appContext))
  val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

  private val _aiEnabled = MutableStateFlow(true)
  val aiEnabled: StateFlow<Boolean> = _aiEnabled.asStateFlow()

  private val _aiUiState = MutableStateFlow<AiControlUiState>(AiControlUiState.Idle)
  val aiUiState: StateFlow<AiControlUiState> = _aiUiState.asStateFlow()

  private val voiceEngine =
    RkVoiceEngine(appContext) { candidates, awaitingFollowUp ->
      handleVoiceUtterance(candidates, awaitingFollowUp)
    }
  val voiceUiState: StateFlow<VoiceUiState> = voiceEngine.state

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
      if (snapshot.locationGranted) {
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

  fun setAiEnabled(enabled: Boolean) {
    _aiEnabled.value = enabled
    if (!enabled) {
      _aiUiState.value = AiControlUiState.Idle
    }
  }

  fun isAiApiConfigured(): Boolean = aiControlRepository.isConfigured()

  fun sendAiCommand(prompt: String, speakReply: Boolean = false) {
    if (!_aiEnabled.value) return
    _aiUiState.value = AiControlUiState.Loading
    val snapshot = buildControlSnapshot()
    viewModelScope.launch {
      when (val result = aiControlRepository.generateControlResponse(prompt, snapshot)) {
        is AiControlUiState.Success -> {
          val summary = result.actionPlan?.let { applyAiActionPlan(it) }
          _aiUiState.value = result.copy(appliedActionsSummary = summary)
          if (speakReply) {
            voiceEngine.speak(result.reply, keepFollowUpWindow = voiceUiState.value.enabled)
          }
        }
        is AiControlUiState.Error -> {
          _aiUiState.value = result
          if (speakReply) {
            voiceEngine.speak(
              if (aiControlRepository.isConfigured()) {
                "API error hua hai, screen par details dekho."
              } else {
                "Gemini API key abhi set nahi hai. AI Studio Secrets mein key add karo."
              },
              keepFollowUpWindow = false,
            )
          }
        }
        else -> _aiUiState.value = result
      }
    }
  }

  private fun applyAiActionPlan(plan: AiControlActionPlan): String? {
    val applied = mutableListOf<String>()
    plan.masterEnabled?.let {
      setMasterEnabled(it)
      applied += if (it) "Master ON" else "Master OFF"
    }
    plan.uberEnabled?.let {
      setPlatformEnabled(PlatformType.UBER_DRIVER, it)
      applied += if (it) "Uber ON" else "Uber OFF"
    }
    plan.porterEnabled?.let {
      setPlatformEnabled(PlatformType.PORTER_PARTNER, it)
      applied += if (it) "Porter ON" else "Porter OFF"
    }
    plan.rapidoEnabled?.let {
      setPlatformEnabled(PlatformType.RAPIDO_CAPTAIN, it)
      applied += if (it) "Rapido ON" else "Rapido OFF"
    }
    plan.yatriSathiEnabled?.let {
      setPlatformEnabled(PlatformType.YATRI_SATHI, it)
      applied += if (it) "Yatri Sathi ON" else "Yatri Sathi OFF"
    }
    plan.olaEnabled?.let {
      setPlatformEnabled(PlatformType.OLA_DRIVER, it)
      applied += if (it) "Ola ON" else "Ola OFF"
    }
    plan.gpsTrackingEnabled?.let { wantOn ->
      val ok = setRouteTrackingEnabled(wantOn)
      applied +=
        when {
          !wantOn -> "GPS OFF"
          ok -> "GPS ON"
          else -> "GPS needs Location permission"
        }
    }
    plan.tripLockEnabled?.let {
      setTripCompletionLockEnabled(it)
      applied += if (it) "Trip Lock ON" else "Trip Lock OFF"
    }
    if (plan.unlockTrip) {
      unlockTripManually()
      applied += "Trip Unlocked"
    }

    val currentConfig = repository.filterConfig.value
    val nextMinFare = plan.minFareInr ?: currentConfig.minFareInr
    val nextPickup = plan.maxPickupDistanceKm ?: currentConfig.maxPickupDistanceKm
    val nextPerKm = plan.minEarningPerKmInr ?: currentConfig.minEarningPerKmInr
    val nextTarget = plan.dailyEarningTargetInr ?: currentConfig.dailyEarningTargetInr
    if (nextMinFare != currentConfig.minFareInr ||
      nextPickup != currentConfig.maxPickupDistanceKm ||
      nextPerKm != currentConfig.minEarningPerKmInr ||
      nextTarget != currentConfig.dailyEarningTargetInr
    ) {
      repository.saveFilterConfig(
        currentConfig.copy(
          minFareInr = nextMinFare,
          maxPickupDistanceKm = nextPickup,
          minEarningPerKmInr = nextPerKm,
          dailyEarningTargetInr = nextTarget,
        ),
      )
      if (plan.minFareInr != null) applied += "Min Fare ₹${nextMinFare.toInt()}"
      if (plan.maxPickupDistanceKm != null) applied += "Pickup ≤${nextPickup}km"
      if (plan.minEarningPerKmInr != null) applied += "Min ₹${nextPerKm.toInt()}/km"
      if (plan.dailyEarningTargetInr != null) applied += "Target ₹${nextTarget.toInt()}"
    }

    return if (applied.isEmpty()) null else "Applied: ${applied.joinToString(" • ")}"
  }

  fun setVoiceLanguage(language: SpeechLanguage) {
    voiceEngine.setLanguage(language)
  }

  fun startVoiceTalkTurn(): Boolean {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms
    if (!perms.microphoneGranted) {
      voiceEngine.startSingleTurnListening()
      return false
    }
    voiceEngine.startSingleTurnListening()
    return true
  }

  fun setVoiceEnabled(enabled: Boolean): Boolean {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms
    if (enabled && !perms.microphoneGranted) {
      voiceEngine.setEnabled(true)
      return false
    }
    voiceEngine.setEnabled(enabled)
    return true
  }

  fun onAppForegroundChanged(foreground: Boolean) {
    voiceEngine.setForegroundActive(foreground)
  }

  fun speakTestGreeting() {
    val perms = PermissionChecker.inspect(appContext)
    _permissions.value = perms
    val reply =
      RkVoiceCommandParser.buildSpokenReply(
        action = RkVoiceAction.WakeGreeting,
        snapshot = buildControlSnapshot(),
        locationGranted = perms.locationGranted,
      )
    voiceEngine.speak(reply, keepFollowUpWindow = perms.microphoneGranted && voiceUiState.value.enabled)
  }

  private fun handleVoiceUtterance(
    candidates: List<String>,
    awaitingFollowUp: Boolean,
  ) {
    var matchedText: String? = null
    val parsedIntent =
      candidates.firstNotNullOfOrNull { candidate ->
        RkVoiceCommandParser.parse(candidate, awaitingFollowUp)?.also { matchedText = candidate }
      }
    if (parsedIntent == null || matchedText == null) return

    voiceEngine.recordHeardText(matchedText)
    when (val action = parsedIntent.action) {
      RkVoiceAction.WakeGreeting -> Unit
      is RkVoiceAction.SetMaster -> setMasterEnabled(action.enabled)
      is RkVoiceAction.SetUber -> setPlatformEnabled(PlatformType.UBER_DRIVER, action.enabled)
      is RkVoiceAction.SetPorter -> setPlatformEnabled(PlatformType.PORTER_PARTNER, action.enabled)
      is RkVoiceAction.SetRapido -> setPlatformEnabled(PlatformType.RAPIDO_CAPTAIN, action.enabled)
      is RkVoiceAction.SetYatriSathi -> setPlatformEnabled(PlatformType.YATRI_SATHI, action.enabled)
      is RkVoiceAction.SetOla -> setPlatformEnabled(PlatformType.OLA_DRIVER, action.enabled)
      is RkVoiceAction.SetGpsTracking -> setRouteTrackingEnabled(action.enabled)
      RkVoiceAction.UnlockTrip -> unlockTripManually()
      RkVoiceAction.ReadDistanceSummary,
      RkVoiceAction.ReadEarningsSummary,
      RkVoiceAction.ReadFullStatus,
      RkVoiceAction.TurnVoiceOff -> Unit
      is RkVoiceAction.GeneralQuery -> {
        if (_aiEnabled.value) {
          sendAiCommand(action.rawCommand, speakReply = true)
          return
        }
      }
    }

    val snapshot = buildControlSnapshot()
    val reply =
      RkVoiceCommandParser.buildSpokenReply(
        action = parsedIntent.action,
        snapshot = snapshot,
        locationGranted = _permissions.value.locationGranted,
      )
    if (parsedIntent.action is RkVoiceAction.TurnVoiceOff) {
      voiceEngine.speakAndDisable(reply)
    } else {
      voiceEngine.speak(
        message = reply,
        keepFollowUpWindow = voiceUiState.value.enabled,
      )
    }
  }

  private fun setPlatformEnabled(platform: PlatformType, enabled: Boolean) {
    val isCurrentlyEnabled = platform in repository.filterConfig.value.enabledPlatforms
    if (isCurrentlyEnabled != enabled) {
      repository.togglePlatform(platform)
    }
  }

  private fun buildControlSnapshot(): AppControlSnapshot {
    val config = repository.filterConfig.value
    val stats = repository.dailyStats.value
    val route = routeRepository.routeState.value
    return AppControlSnapshot(
      masterEnabled = repository.masterEnabled.value,
      enabledPlatforms = config.enabledPlatforms,
      minFareInr = config.minFareInr,
      maxPickupDistanceKm = config.maxPickupDistanceKm,
      minEarningPerKmInr = config.minEarningPerKmInr,
      dailyEarningTargetInr = config.dailyEarningTargetInr,
      tripLockEnabled = config.tripCompletionLockEnabled,
      routeTrackingEnabled = route.trackingEnabled,
      todayEarnedInr = stats.earnedInr,
      todayAcceptedCount = stats.acceptedCount,
      todayDistanceKm = route.totalDistanceKm,
    )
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

  fun resetDailyStats() {
    repository.resetDailyStats()
  }

  override fun onCleared() {
    voiceEngine.destroy()
    super.onCleared()
  }
}
