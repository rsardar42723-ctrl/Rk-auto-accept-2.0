package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
import com.example.model.DailyStats
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(
  context: Context,
  private val dateProvider: () -> String = { currentDayKey() },
) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _filterConfig = MutableStateFlow(loadFilterConfig())
  val filterConfig: StateFlow<RideFilterConfig> = _filterConfig.asStateFlow()

  private val _dailyStats = MutableStateFlow(loadDailyStats())
  val dailyStats: StateFlow<DailyStats> = _dailyStats.asStateFlow()

  private val _masterEnabled = MutableStateFlow(prefs.getBoolean(KEY_MASTER_ENABLED, false))
  val masterEnabled: StateFlow<Boolean> = _masterEnabled.asStateFlow()

  private val _tripLockState = MutableStateFlow(loadTripLockState())
  val tripLockState: StateFlow<ActiveTripLockState> = _tripLockState.asStateFlow()

  private val _automationStatus =
    MutableStateFlow(
      when {
        !_masterEnabled.value -> AutomationStatus.STANDBY
        _filterConfig.value.tripCompletionLockEnabled && _tripLockState.value.active ->
          AutomationStatus.TRIP_LOCKED
        else -> AutomationStatus.ACTIVE_MONITORING
      },
    )
  val automationStatus: StateFlow<AutomationStatus> = _automationStatus.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private val _lastDiagnostic = MutableStateFlow<String?>(null)
  val lastDiagnostic: StateFlow<String?> = _lastDiagnostic.asStateFlow()

  private fun loadFilterConfig(): RideFilterConfig {
    val allPlatformNames = PlatformType.entries.map { it.name }.toSet()
    val rawPlatforms =
      prefs.getStringSet(
        KEY_ENABLED_PLATFORMS,
        allPlatformNames,
      )?.toSet() ?: allPlatformNames
    val knownPlatforms =
      if (prefs.contains(KEY_KNOWN_PLATFORMS)) {
        prefs.getStringSet(KEY_KNOWN_PLATFORMS, emptySet())?.toSet() ?: emptySet()
      } else {
        // Legacy install upgrading without KEY_KNOWN_PLATFORMS: only treat saved enabled set as previously known
        rawPlatforms
      }

    val newlyAddedNames = allPlatformNames - knownPlatforms
    val mergedNames = rawPlatforms + newlyAddedNames
    if (newlyAddedNames.isNotEmpty() || !prefs.contains(KEY_KNOWN_PLATFORMS)) {
      prefs.edit()
        .putStringSet(KEY_ENABLED_PLATFORMS, mergedNames)
        .putStringSet(KEY_KNOWN_PLATFORMS, allPlatformNames)
        .apply()
    }

    val platforms =
      mergedNames.mapNotNull { name ->
        runCatching { PlatformType.valueOf(name) }.getOrNull()
      }.toSet()

    return RideFilterConfig(
      minFareInr = prefs.getFloat(KEY_MIN_FARE, RideFilterConfig.DEFAULT_MIN_FARE_INR.toFloat()).toDouble(),
      maxPickupDistanceKm =
        prefs.getFloat(KEY_MAX_PICKUP_KM, RideFilterConfig.DEFAULT_MAX_PICKUP_KM.toFloat()).toDouble(),
      minEarningPerKmInr =
        prefs.getFloat(KEY_MIN_EARNING_PER_KM, RideFilterConfig.DEFAULT_MIN_EARNING_PER_KM_INR.toFloat()).toDouble(),
      maxTripDistanceKm =
        prefs.getFloat(KEY_MAX_TRIP_KM, RideFilterConfig.DEFAULT_MAX_TRIP_KM.toFloat()).toDouble(),
      dailyEarningTargetInr =
        prefs.getFloat(KEY_DAILY_TARGET, RideFilterConfig.DEFAULT_DAILY_TARGET_INR.toFloat()).toDouble(),
      acceptDelayMs = prefs.getLong(KEY_ACCEPT_DELAY_MS, RideFilterConfig.DEFAULT_ACCEPT_DELAY_MS),
      soundAlertEnabled = prefs.getBoolean(KEY_SOUND_ALERT, true),
      stopOnDailyTarget = prefs.getBoolean(KEY_STOP_ON_TARGET, false),
      tripCompletionLockEnabled = prefs.getBoolean(KEY_TRIP_LOCK_ENABLED, true),
      enabledPlatforms = platforms,
    )
  }

  private fun loadTripLockState(): ActiveTripLockState {
    val active = prefs.getBoolean(KEY_TRIP_LOCK_ACTIVE, false)
    if (!active) return ActiveTripLockState()
    val platform =
      prefs.getString(KEY_TRIP_LOCK_PLATFORM, null)?.let { name ->
        runCatching { PlatformType.valueOf(name) }.getOrNull()
      } ?: return ActiveTripLockState()
    val fare = prefs.getFloat(KEY_TRIP_LOCK_FARE, 0f).toDouble()
    val lockedAtMs = prefs.getLong(KEY_TRIP_LOCK_AT, 0L)
    return ActiveTripLockState(
      active = true,
      platform = platform,
      fareInr = fare,
      lockedAtMs = lockedAtMs,
    )
  }

  private fun loadDailyStats(): DailyStats {
    val today = dateProvider()
    val savedDate = prefs.getString(KEY_STATS_DATE, today)
    if (savedDate != today) {
      prefs.edit()
        .putString(KEY_STATS_DATE, today)
        .putInt(KEY_ACCEPTED_COUNT, 0)
        .putInt(KEY_IGNORED_COUNT, 0)
        .putFloat(KEY_EARNED_INR, 0f)
        .apply()
      return DailyStats(dateKey = today, acceptedCount = 0, ignoredCount = 0, earnedInr = 0.0)
    }
    return DailyStats(
      dateKey = today,
      acceptedCount = prefs.getInt(KEY_ACCEPTED_COUNT, 0),
      ignoredCount = prefs.getInt(KEY_IGNORED_COUNT, 0),
      earnedInr = prefs.getFloat(KEY_EARNED_INR, 0f).toDouble(),
    )
  }

  fun saveFilterConfig(config: RideFilterConfig) {
    prefs.edit()
      .putFloat(KEY_MIN_FARE, config.minFareInr.toFloat())
      .putFloat(KEY_MAX_PICKUP_KM, config.maxPickupDistanceKm.toFloat())
      .putFloat(KEY_MIN_EARNING_PER_KM, config.minEarningPerKmInr.toFloat())
      .putFloat(KEY_MAX_TRIP_KM, config.maxTripDistanceKm.toFloat())
      .putFloat(KEY_DAILY_TARGET, config.dailyEarningTargetInr.toFloat())
      .putLong(KEY_ACCEPT_DELAY_MS, config.acceptDelayMs)
      .putBoolean(KEY_SOUND_ALERT, config.soundAlertEnabled)
      .putBoolean(KEY_STOP_ON_TARGET, config.stopOnDailyTarget)
      .putBoolean(KEY_TRIP_LOCK_ENABLED, config.tripCompletionLockEnabled)
      .putStringSet(KEY_ENABLED_PLATFORMS, config.enabledPlatforms.map { it.name }.toSet())
      .putStringSet(KEY_KNOWN_PLATFORMS, PlatformType.entries.map { it.name }.toSet())
      .apply()
    _filterConfig.value = config
    if (!config.tripCompletionLockEnabled && _tripLockState.value.active) {
      unlockActiveTrip()
    }
  }

  fun togglePlatform(platform: PlatformType) {
    val current = _filterConfig.value
    val nextPlatforms =
      if (platform in current.enabledPlatforms) {
        current.enabledPlatforms - platform
      } else {
        current.enabledPlatforms + platform
      }
    saveFilterConfig(current.copy(enabledPlatforms = nextPlatforms))
  }

  fun setTripCompletionLockEnabled(enabled: Boolean) {
    val current = _filterConfig.value
    saveFilterConfig(current.copy(tripCompletionLockEnabled = enabled))
  }

  fun lockActiveTrip(platform: PlatformType, fareInr: Double) {
    if (!_filterConfig.value.tripCompletionLockEnabled) return
    val state =
      ActiveTripLockState(
        active = true,
        platform = platform,
        fareInr = fareInr,
        lockedAtMs = System.currentTimeMillis(),
      )
    prefs.edit()
      .putBoolean(KEY_TRIP_LOCK_ACTIVE, true)
      .putString(KEY_TRIP_LOCK_PLATFORM, platform.name)
      .putFloat(KEY_TRIP_LOCK_FARE, fareInr.toFloat())
      .putLong(KEY_TRIP_LOCK_AT, state.lockedAtMs)
      .apply()
    _tripLockState.value = state
    if (_masterEnabled.value) {
      _automationStatus.value = AutomationStatus.TRIP_LOCKED
    }
  }

  fun unlockActiveTrip() {
    prefs.edit()
      .putBoolean(KEY_TRIP_LOCK_ACTIVE, false)
      .remove(KEY_TRIP_LOCK_PLATFORM)
      .remove(KEY_TRIP_LOCK_FARE)
      .remove(KEY_TRIP_LOCK_AT)
      .apply()
    _tripLockState.value = ActiveTripLockState()
    if (_masterEnabled.value && _automationStatus.value == AutomationStatus.TRIP_LOCKED) {
      _automationStatus.value = AutomationStatus.ACTIVE_MONITORING
    }
  }

  fun isTripLockBlockingOffers(): Boolean {
    return _filterConfig.value.tripCompletionLockEnabled && _tripLockState.value.active
  }

  fun setMasterEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
    _masterEnabled.value = enabled
    if (!enabled) {
      unlockActiveTrip()
      _automationStatus.value = AutomationStatus.STANDBY
      _lastDiagnostic.value = null
    } else if (_automationStatus.value == AutomationStatus.STANDBY) {
      _automationStatus.value =
        if (isTripLockBlockingOffers()) AutomationStatus.TRIP_LOCKED else AutomationStatus.ACTIVE_MONITORING
    }
  }

  fun updateStatus(status: AutomationStatus, errorMessage: String? = null) {
    _automationStatus.value = status
    _lastError.value = errorMessage
  }

  fun updateDiagnostic(message: String?) {
    _lastDiagnostic.value = message
  }

  fun recordAcceptedRide(fareInr: Double) {
    val refreshed = ensureTodayStats()
    val updated =
      refreshed.copy(
        acceptedCount = refreshed.acceptedCount + 1,
        earnedInr = refreshed.earnedInr + fareInr,
      )
    persistStats(updated)
  }

  fun recordIgnoredOffer() {
    val refreshed = ensureTodayStats()
    val updated = refreshed.copy(ignoredCount = refreshed.ignoredCount + 1)
    persistStats(updated)
  }

  fun resetDailyStats() {
    val fresh = DailyStats(dateKey = dateProvider(), acceptedCount = 0, ignoredCount = 0, earnedInr = 0.0)
    persistStats(fresh)
  }

  fun hasPromptedNotifications(): Boolean = prefs.getBoolean(KEY_NOTIF_PROMPTED, false)

  fun markNotificationsPrompted() {
    prefs.edit().putBoolean(KEY_NOTIF_PROMPTED, true).apply()
  }

  private fun ensureTodayStats(): DailyStats {
    val today = dateProvider()
    val current = _dailyStats.value
    return if (current.dateKey != today) {
      DailyStats(dateKey = today, acceptedCount = 0, ignoredCount = 0, earnedInr = 0.0)
    } else {
      current
    }
  }

  private fun persistStats(stats: DailyStats) {
    prefs.edit()
      .putString(KEY_STATS_DATE, stats.dateKey)
      .putInt(KEY_ACCEPTED_COUNT, stats.acceptedCount)
      .putInt(KEY_IGNORED_COUNT, stats.ignoredCount)
      .putFloat(KEY_EARNED_INR, stats.earnedInr.toFloat())
      .apply()
    _dailyStats.value = stats
  }

  companion object {
    const val PREFS_NAME = "rk_auto_accept_prefs"
    private const val KEY_MIN_FARE = "min_fare_inr"
    private const val KEY_MAX_PICKUP_KM = "max_pickup_km"
    private const val KEY_MIN_EARNING_PER_KM = "min_earning_per_km_inr"
    private const val KEY_MAX_TRIP_KM = "max_trip_km"
    private const val KEY_DAILY_TARGET = "daily_earning_target_inr"
    private const val KEY_ACCEPT_DELAY_MS = "accept_delay_ms"
    private const val KEY_SOUND_ALERT = "sound_alert_enabled"
    private const val KEY_STOP_ON_TARGET = "stop_on_daily_target"
    private const val KEY_TRIP_LOCK_ENABLED = "trip_lock_enabled"
    private const val KEY_TRIP_LOCK_ACTIVE = "trip_lock_active"
    private const val KEY_TRIP_LOCK_PLATFORM = "trip_lock_platform"
    private const val KEY_TRIP_LOCK_FARE = "trip_lock_fare"
    private const val KEY_TRIP_LOCK_AT = "trip_lock_at_ms"
    private const val KEY_ENABLED_PLATFORMS = "enabled_platforms"
    private const val KEY_KNOWN_PLATFORMS = "known_platforms"
    private const val KEY_MASTER_ENABLED = "master_enabled"
    private const val KEY_STATS_DATE = "stats_date"
    private const val KEY_ACCEPTED_COUNT = "accepted_count"
    private const val KEY_IGNORED_COUNT = "ignored_count"
    private const val KEY_EARNED_INR = "earned_inr"
    private const val KEY_NOTIF_PROMPTED = "notif_prompted"

    @Volatile private var instance: SettingsRepository? = null

    fun getInstance(context: Context): SettingsRepository {
      return instance ?: synchronized(this) {
        instance ?: SettingsRepository(context.applicationContext).also { instance = it }
      }
    }

    fun currentDayKey(): String {
      return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
  }
}
