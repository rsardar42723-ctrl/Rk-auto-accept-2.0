package com.example.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.RouteRepository
import com.example.notify.NotificationHelper
import com.example.util.PermissionChecker
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class RouteTrackingForegroundService : Service() {

  private lateinit var routeRepository: RouteRepository
  private var fusedClient: FusedLocationProviderClient? = null
  private var fusedCallback: LocationCallback? = null
  private var locationManager: LocationManager? = null
  private var legacyListener: LocationListener? = null
  private var lastNotificationKm = -1.0
  private var lastNotificationTimeMs = 0L

  override fun onCreate() {
    super.onCreate()
    routeRepository = RouteRepository.getInstance(applicationContext)
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopLocationUpdates()
        routeRepository.setTrackingEnabled(false)
        stopForegroundCompat()
        stopSelf()
        return START_NOT_STICKY
      }
      else -> {
        if (!PermissionChecker.isLocationPermissionGranted(this)) {
          routeRepository.setTrackingEnabled(false)
          stopForegroundCompat()
          stopSelf()
          return START_NOT_STICKY
        }
        startForegroundLocationSafely()
        startLocationUpdates()
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    stopLocationUpdates()
    super.onDestroy()
  }

  private fun startForegroundLocationSafely() {
    val notification =
      NotificationHelper.buildRouteTrackingNotification(
        context = this,
        distanceKm = routeRepository.routeState.value.totalDistanceKm,
      )
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceCompat.startForeground(
          this,
          NotificationHelper.NOTIFICATION_ID_ROUTE_TRACKING,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
      } else {
        ServiceCompat.startForeground(
          this,
          NotificationHelper.NOTIFICATION_ID_ROUTE_TRACKING,
          notification,
          0,
        )
      }
    } catch (_: Throwable) {
      stopLocationUpdates()
      routeRepository.setTrackingEnabled(false)
      stopSelf()
    }
  }

  @SuppressLint("MissingPermission")
  private fun startLocationUpdates() {
    if (!PermissionChecker.isLocationPermissionGranted(this)) return
    if (fusedCallback != null || legacyListener != null) return

    try {
      val client = LocationServices.getFusedLocationProviderClient(this)
      fusedClient = client
      val request =
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 4_000L)
          .setMinUpdateIntervalMillis(2_500L)
          .setMinUpdateDistanceMeters(8f)
          .build()

      val callback =
        object : LocationCallback() {
          override fun onLocationResult(result: LocationResult) {
            for (loc in result.locations) {
              handleNewLocation(loc)
            }
          }
        }
      fusedCallback = callback
      client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        .addOnFailureListener {
          fusedCallback = null
          startLegacyLocationFallback()
        }
    } catch (_: Throwable) {
      startLegacyLocationFallback()
    }
  }

  @SuppressLint("MissingPermission")
  private fun startLegacyLocationFallback() {
    if (!PermissionChecker.isLocationPermissionGranted(this)) return
    if (legacyListener != null) return
    val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
    locationManager = lm
    val listener =
      object : LocationListener {
        override fun onLocationChanged(location: Location) {
          handleNewLocation(location)
        }

        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
      }
    legacyListener = listener
    try {
      if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 4_000L, 8f, listener, Looper.getMainLooper())
      } else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
        lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5_000L, 12f, listener, Looper.getMainLooper())
      }
    } catch (_: Throwable) {
    }
  }

  private fun handleNewLocation(location: Location) {
    val speedMps = if (location.hasSpeed()) location.speed else null
    val recorded =
      routeRepository.recordLocationSample(
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = if (location.hasAccuracy()) location.accuracy else 20f,
        speedMps = speedMps,
        timestampMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
      )
    if (recorded) {
      maybeUpdateForegroundNotification()
    }
  }

  private fun maybeUpdateForegroundNotification() {
    val now = System.currentTimeMillis()
    val km = routeRepository.routeState.value.totalDistanceKm
    if ((km - lastNotificationKm) >= 0.1 || (now - lastNotificationTimeMs) >= 25_000L) {
      lastNotificationKm = km
      lastNotificationTimeMs = now
      val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      try {
        manager.notify(
          NotificationHelper.NOTIFICATION_ID_ROUTE_TRACKING,
          NotificationHelper.buildRouteTrackingNotification(this, km),
        )
      } catch (_: Throwable) {
      }
    }
  }

  private fun stopLocationUpdates() {
    fusedCallback?.let { cb ->
      try {
        fusedClient?.removeLocationUpdates(cb)
      } catch (_: Throwable) {
      }
    }
    fusedCallback = null
    legacyListener?.let { listener ->
      try {
        locationManager?.removeUpdates(listener)
      } catch (_: Throwable) {
      }
    }
    legacyListener = null
  }

  private fun stopForegroundCompat() {
    try {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    } catch (_: Throwable) {
    }
  }

  companion object {
    const val ACTION_START = "com.rk.autoaccept.action.START_ROUTE_TRACKING"
    const val ACTION_STOP = "com.rk.autoaccept.action.STOP_ROUTE_TRACKING"

    fun start(context: Context) {
      if (!PermissionChecker.isLocationPermissionGranted(context)) return
      val intent =
        Intent(context, RouteTrackingForegroundService::class.java).apply {
          action = ACTION_START
        }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Throwable) {
      }
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, RouteTrackingForegroundService::class.java).apply {
          action = ACTION_STOP
        }
      try {
        context.startService(intent)
      } catch (_: Throwable) {
      }
    }
  }
}
