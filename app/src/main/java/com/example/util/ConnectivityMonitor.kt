package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConnectivityMonitor private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val connectivityManager =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _isOnline.value = checkCurrentConnectivity()
      }

      override fun onCapabilitiesChanged(
        network: Network,
        networkCapabilities: NetworkCapabilities,
      ) {
        _isOnline.value = checkCurrentConnectivity()
      }

      override fun onLost(network: Network) {
        _isOnline.value = checkCurrentConnectivity()
      }

      override fun onUnavailable() {
        _isOnline.value = false
      }
    }

  init {
    try {
      val cm = connectivityManager
      if (cm != null) {
        val request =
          NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
      }
    } catch (_: Throwable) {
      // Ignore registration failure on restricted test contexts; refresh() still inspects actively
    }
  }

  fun refresh(): Boolean {
    val active = checkCurrentConnectivity()
    _isOnline.value = active
    return active
  }

  fun isOnlineNow(): Boolean = refresh()

  private fun checkCurrentConnectivity(): Boolean {
    val override = testConnectivityOverride
    if (override != null) return override

    val cm = connectivityManager ?: return false
    return try {
      val activeNetwork = cm.activeNetwork ?: return false
      val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
      val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      if (!hasInternet) return false
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val hasTransport =
          capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        validated || hasTransport
      } else {
        true
      }
    } catch (_: Throwable) {
      false
    }
  }

  companion object {
    @Volatile
    private var instance: ConnectivityMonitor? = null

    @Volatile
    var testConnectivityOverride: Boolean? = null

    fun getInstance(context: Context): ConnectivityMonitor {
      return instance ?: synchronized(this) {
        instance ?: ConnectivityMonitor(context.applicationContext).also { instance = it }
      }
    }
  }
}
