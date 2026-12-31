package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RemotePolicySnapshot(
  val sessionAuthorized: Boolean = false,
  val userBlocked: Boolean = false,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  val autoAcceptEnabled: Boolean = true,
  val routeTrackingEnabled: Boolean = true,
  val broadcastsEnabled: Boolean = true,
) {
  val canRunAutoAccept: Boolean
    get() = sessionAuthorized && !userBlocked && !maintenanceMode && autoAcceptEnabled

  val canRunRouteTracking: Boolean
    get() = sessionAuthorized && !userBlocked && !maintenanceMode && routeTrackingEnabled
}

class RemoteControlStateHolder private constructor(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _policy = MutableStateFlow(loadPersistedPolicy(context.applicationContext))
  val policy: StateFlow<RemotePolicySnapshot> = _policy.asStateFlow()

  private val _adminSessionVerified = MutableStateFlow(false)
  val adminSessionVerified: StateFlow<Boolean> = _adminSessionVerified.asStateFlow()

  private fun loadPersistedPolicy(context: Context): RemotePolicySnapshot {
    val persistedAuthorized = prefs.getBoolean(KEY_SESSION_AUTHORIZED, false)
    val signedIn = FirebaseSyncRepository.getAuthOrNull(context)?.currentUser != null
    if (!persistedAuthorized || !signedIn) {
      return RemotePolicySnapshot()
    }
    return RemotePolicySnapshot(
      sessionAuthorized = true,
      userBlocked = prefs.getBoolean(KEY_USER_BLOCKED, false),
      maintenanceMode = prefs.getBoolean(KEY_MAINTENANCE_MODE, false),
      maintenanceMessage = prefs.getString(KEY_MAINTENANCE_MESSAGE, "") ?: "",
      autoAcceptEnabled = prefs.getBoolean(KEY_AUTO_ACCEPT_ENABLED, true),
      routeTrackingEnabled = prefs.getBoolean(KEY_ROUTE_TRACKING_ENABLED, true),
      broadcastsEnabled = prefs.getBoolean(KEY_BROADCASTS_ENABLED, true),
    )
  }

  fun updatePolicy(
    sessionAuthorized: Boolean = _policy.value.sessionAuthorized,
    userBlocked: Boolean = _policy.value.userBlocked,
    maintenanceMode: Boolean = _policy.value.maintenanceMode,
    maintenanceMessage: String = _policy.value.maintenanceMessage,
    autoAcceptEnabled: Boolean = _policy.value.autoAcceptEnabled,
    routeTrackingEnabled: Boolean = _policy.value.routeTrackingEnabled,
    broadcastsEnabled: Boolean = _policy.value.broadcastsEnabled,
  ) {
    val updated =
      RemotePolicySnapshot(
        sessionAuthorized = sessionAuthorized,
        userBlocked = userBlocked,
        maintenanceMode = maintenanceMode,
        maintenanceMessage = maintenanceMessage,
        autoAcceptEnabled = autoAcceptEnabled,
        routeTrackingEnabled = routeTrackingEnabled,
        broadcastsEnabled = broadcastsEnabled,
      )
    _policy.value = updated
    prefs.edit()
      .putBoolean(KEY_SESSION_AUTHORIZED, updated.sessionAuthorized)
      .putBoolean(KEY_USER_BLOCKED, updated.userBlocked)
      .putBoolean(KEY_MAINTENANCE_MODE, updated.maintenanceMode)
      .putString(KEY_MAINTENANCE_MESSAGE, updated.maintenanceMessage)
      .putBoolean(KEY_AUTO_ACCEPT_ENABLED, updated.autoAcceptEnabled)
      .putBoolean(KEY_ROUTE_TRACKING_ENABLED, updated.routeTrackingEnabled)
      .putBoolean(KEY_BROADCASTS_ENABLED, updated.broadcastsEnabled)
      .apply()
  }

  fun setAdminSessionVerified(verified: Boolean) {
    _adminSessionVerified.value = verified
  }

  fun isAdminSessionVerifiedNow(): Boolean = _adminSessionVerified.value

  fun clearSession() {
    _adminSessionVerified.value = false
    _policy.value = RemotePolicySnapshot(sessionAuthorized = false)
    prefs.edit()
      .remove(KEY_SESSION_AUTHORIZED)
      .remove(KEY_USER_BLOCKED)
      .remove(KEY_MAINTENANCE_MODE)
      .remove(KEY_MAINTENANCE_MESSAGE)
      .remove(KEY_AUTO_ACCEPT_ENABLED)
      .remove(KEY_ROUTE_TRACKING_ENABLED)
      .remove(KEY_BROADCASTS_ENABLED)
      .apply()
  }

  fun canRunAutoAcceptNow(): Boolean = _policy.value.canRunAutoAccept

  fun canRunRouteTrackingNow(): Boolean = _policy.value.canRunRouteTracking

  fun getLastSeenBroadcastId(): String? = prefs.getString(KEY_LAST_BROADCAST_ID, null)

  fun setLastSeenBroadcastId(id: String) {
    prefs.edit().putString(KEY_LAST_BROADCAST_ID, id).apply()
  }

  companion object {
    private const val PREFS_NAME = "rk_remote_policy_prefs"
    private const val KEY_LAST_BROADCAST_ID = "last_seen_broadcast_id"
    private const val KEY_SESSION_AUTHORIZED = "session_authorized"
    private const val KEY_USER_BLOCKED = "user_blocked"
    private const val KEY_MAINTENANCE_MODE = "maintenance_mode"
    private const val KEY_MAINTENANCE_MESSAGE = "maintenance_message"
    private const val KEY_AUTO_ACCEPT_ENABLED = "auto_accept_enabled"
    private const val KEY_ROUTE_TRACKING_ENABLED = "route_tracking_enabled"
    private const val KEY_BROADCASTS_ENABLED = "broadcasts_enabled"

    @Volatile
    private var instance: RemoteControlStateHolder? = null

    fun getInstance(context: Context): RemoteControlStateHolder {
      return instance ?: synchronized(this) {
        instance ?: RemoteControlStateHolder(context.applicationContext).also { instance = it }
      }
    }
  }
}
