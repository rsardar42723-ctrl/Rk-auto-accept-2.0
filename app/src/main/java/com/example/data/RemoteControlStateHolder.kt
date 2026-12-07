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

  private val _policy = MutableStateFlow(RemotePolicySnapshot())
  val policy: StateFlow<RemotePolicySnapshot> = _policy.asStateFlow()

  private val _adminSessionVerified = MutableStateFlow(false)
  val adminSessionVerified: StateFlow<Boolean> = _adminSessionVerified.asStateFlow()

  fun updatePolicy(
    sessionAuthorized: Boolean = _policy.value.sessionAuthorized,
    userBlocked: Boolean = _policy.value.userBlocked,
    maintenanceMode: Boolean = _policy.value.maintenanceMode,
    maintenanceMessage: String = _policy.value.maintenanceMessage,
    autoAcceptEnabled: Boolean = _policy.value.autoAcceptEnabled,
    routeTrackingEnabled: Boolean = _policy.value.routeTrackingEnabled,
    broadcastsEnabled: Boolean = _policy.value.broadcastsEnabled,
  ) {
    _policy.value =
      RemotePolicySnapshot(
        sessionAuthorized = sessionAuthorized,
        userBlocked = userBlocked,
        maintenanceMode = maintenanceMode,
        maintenanceMessage = maintenanceMessage,
        autoAcceptEnabled = autoAcceptEnabled,
        routeTrackingEnabled = routeTrackingEnabled,
        broadcastsEnabled = broadcastsEnabled,
      )
  }

  fun setAdminSessionVerified(verified: Boolean) {
    _adminSessionVerified.value = verified
  }

  fun isAdminSessionVerifiedNow(): Boolean = _adminSessionVerified.value

  fun clearSession() {
    _adminSessionVerified.value = false
    _policy.value = RemotePolicySnapshot(sessionAuthorized = false)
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

    @Volatile
    private var instance: RemoteControlStateHolder? = null

    fun getInstance(context: Context): RemoteControlStateHolder {
      return instance ?: synchronized(this) {
        instance ?: RemoteControlStateHolder(context.applicationContext).also { instance = it }
      }
    }
  }
}
