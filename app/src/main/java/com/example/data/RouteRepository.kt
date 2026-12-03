package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.DailyRouteState
import com.example.model.RoutePoint
import java.io.File
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RouteRepository(
  context: Context,
  private val dateProvider: () -> String = { SettingsRepository.currentDayKey() },
) {
  private val appContext = context.applicationContext
  private val prefs: SharedPreferences =
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val pointsFile = File(appContext.filesDir, ROUTE_FILE_NAME)
  private val stateLock = Any()

  private val _routeState = MutableStateFlow(loadTodayRouteState())
  val routeState: StateFlow<DailyRouteState> = _routeState.asStateFlow()

  private var lastDistancePoint: RoutePoint? = _routeState.value.points.lastOrNull()

  private fun loadTodayRouteState(): DailyRouteState {
    val today = dateProvider()
    val savedDate = prefs.getString(KEY_ROUTE_DATE, today)
    val enabled = prefs.getBoolean(KEY_TRACKING_ENABLED, false)

    if (savedDate != today) {
      clearPointsFileSync()
      prefs.edit()
        .putString(KEY_ROUTE_DATE, today)
        .putFloat(KEY_TOTAL_DISTANCE_KM, 0f)
        .remove(KEY_LAST_UPDATED_MS)
        .apply()
      return DailyRouteState(
        dateKey = today,
        trackingEnabled = enabled,
        totalDistanceKm = 0.0,
        points = emptyList(),
      )
    }

    val totalKm = prefs.getFloat(KEY_TOTAL_DISTANCE_KM, 0f).toDouble().coerceAtLeast(0.0)
    val lastUpdated = prefs.getLong(KEY_LAST_UPDATED_MS, 0L).takeIf { it > 0L }
    val points = readPointsFromFile(today)
    return DailyRouteState(
      dateKey = today,
      trackingEnabled = enabled,
      totalDistanceKm = totalKm,
      points = points,
      lastUpdatedMs = lastUpdated,
    )
  }

  fun setTrackingEnabled(enabled: Boolean) {
    synchronized(stateLock) {
      ensureTodayLocked()
      prefs.edit().putBoolean(KEY_TRACKING_ENABLED, enabled).apply()
      val current = _routeState.value
      _routeState.value =
        current.copy(
          trackingEnabled = enabled,
          currentSpeedKmh = if (enabled) current.currentSpeedKmh else 0.0,
        )
    }
  }

  fun resetTodayRoute() {
    synchronized(stateLock) {
      val today = dateProvider()
      lastDistancePoint = null
      prefs.edit()
        .putString(KEY_ROUTE_DATE, today)
        .putFloat(KEY_TOTAL_DISTANCE_KM, 0f)
        .remove(KEY_LAST_UPDATED_MS)
        .apply()
      _routeState.value =
        _routeState.value.copy(
          dateKey = today,
          totalDistanceKm = 0.0,
          points = emptyList(),
          lastUpdatedMs = null,
          currentSpeedKmh = 0.0,
        )
      ioScope.launch { clearPointsFileSync() }
    }
  }

  fun recordLocationSample(
    latitude: Double,
    longitude: Double,
    accuracyMeters: Float,
    speedMps: Float?,
    timestampMs: Long = System.currentTimeMillis(),
  ): Boolean {
    if (latitude.isNaN() || longitude.isNaN()) return false
    if (accuracyMeters > MAX_ACCURACY_METERS) return false

    synchronized(stateLock) {
      ensureTodayLocked()
      val current = _routeState.value
      val candidate = RoutePoint(latitude = latitude, longitude = longitude, timestampMs = timestampMs)
      val previousForDistance = lastDistancePoint

      if (previousForDistance == null) {
        lastDistancePoint = candidate
        val nextPoints = listOf(candidate)
        persistSummaryLocked(current.dateKey, 0.0, timestampMs)
        _routeState.value =
          current.copy(
            points = nextPoints,
            lastUpdatedMs = timestampMs,
            currentSpeedKmh = (speedMps?.toDouble()?.coerceAtLeast(0.0) ?: 0.0) * 3.6,
          )
        ioScope.launch { writePointsFileSync(current.dateKey, nextPoints) }
        return true
      }

      val dtSec = ((timestampMs - previousForDistance.timestampMs).coerceAtLeast(500L)) / 1000.0
      val deltaMeters =
        haversineMeters(
          previousForDistance.latitude,
          previousForDistance.longitude,
          latitude,
          longitude,
        )

      val impliedSpeedMps = deltaMeters / dtSec
      if (impliedSpeedMps > MAX_PLAUSIBLE_SPEED_MPS) {
        return false
      }

      // Suppress GPS stationary drift while waiting at a stand or traffic light
      val reportedSpeed = speedMps?.toDouble()?.coerceAtLeast(0.0)
      if (deltaMeters < MIN_DISTANCE_STEP_METERS) {
        return false
      }
      if (reportedSpeed != null && reportedSpeed < MIN_MOVING_SPEED_MPS && deltaMeters < 18.0) {
        return false
      }

      val newTotalKm = current.totalDistanceKm + (deltaMeters / 1000.0)
      lastDistancePoint = candidate

      val existingPoints = current.points
      val lastStored = existingPoints.lastOrNull()
      val shouldStorePoint =
        lastStored == null ||
          haversineMeters(lastStored.latitude, lastStored.longitude, latitude, longitude) >=
          MIN_POLYLINE_POINT_SPACING_METERS

      val updatedPoints =
        if (shouldStorePoint) {
          downsampleIfNeeded(existingPoints + candidate)
        } else {
          existingPoints
        }

      val speedKmh =
        ((reportedSpeed ?: impliedSpeedMps).coerceIn(0.0, 42.0)) * 3.6

      persistSummaryLocked(current.dateKey, newTotalKm, timestampMs)
      _routeState.value =
        current.copy(
          totalDistanceKm = newTotalKm,
          points = updatedPoints,
          lastUpdatedMs = timestampMs,
          currentSpeedKmh = speedKmh,
        )

      if (shouldStorePoint) {
        ioScope.launch { writePointsFileSync(current.dateKey, updatedPoints) }
      }
      return true
    }
  }

  private fun ensureTodayLocked() {
    val today = dateProvider()
    val current = _routeState.value
    if (current.dateKey != today) {
      lastDistancePoint = null
      prefs.edit()
        .putString(KEY_ROUTE_DATE, today)
        .putFloat(KEY_TOTAL_DISTANCE_KM, 0f)
        .remove(KEY_LAST_UPDATED_MS)
        .apply()
      _routeState.value =
        DailyRouteState(
          dateKey = today,
          trackingEnabled = current.trackingEnabled,
          totalDistanceKm = 0.0,
          points = emptyList(),
        )
      ioScope.launch { clearPointsFileSync() }
    }
  }

  private fun persistSummaryLocked(dateKey: String, totalDistanceKm: Double, timestampMs: Long) {
    prefs.edit()
      .putString(KEY_ROUTE_DATE, dateKey)
      .putFloat(KEY_TOTAL_DISTANCE_KM, totalDistanceKm.toFloat())
      .putLong(KEY_LAST_UPDATED_MS, timestampMs)
      .apply()
  }

  private fun downsampleIfNeeded(points: List<RoutePoint>): List<RoutePoint> {
    if (points.size <= MAX_STORED_POINTS) return points
    val reduced = ArrayList<RoutePoint>(points.size / 2 + 2)
    for (i in points.indices) {
      if (i == 0 || i == points.lastIndex || i % 2 == 0) {
        reduced.add(points[i])
      }
    }
    return reduced
  }

  private fun readPointsFromFile(expectedDate: String): List<RoutePoint> {
    return try {
      if (!pointsFile.exists()) return emptyList()
      val lines = pointsFile.readLines()
      if (lines.isEmpty()) return emptyList()
      if (lines.firstOrNull()?.trim() != expectedDate) {
        clearPointsFileSync()
        return emptyList()
      }
      lines.drop(1).mapNotNull { line ->
        val parts = line.split(',')
        if (parts.size != 3) return@mapNotNull null
        val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
        val lng = parts[1].toDoubleOrNull() ?: return@mapNotNull null
        val ts = parts[2].toLongOrNull() ?: return@mapNotNull null
        RoutePoint(lat, lng, ts)
      }
    } catch (_: Throwable) {
      emptyList()
    }
  }

  private fun writePointsFileSync(dateKey: String, points: List<RoutePoint>) {
    try {
      val content = buildString(points.size * 32 + 16) {
        append(dateKey).append('\n')
        for (pt in points) {
          append(pt.latitude).append(',').append(pt.longitude).append(',').append(pt.timestampMs).append('\n')
        }
      }
      pointsFile.writeText(content)
    } catch (_: Throwable) {
    }
  }

  private fun clearPointsFileSync() {
    try {
      if (pointsFile.exists()) {
        pointsFile.delete()
      }
    } catch (_: Throwable) {
    }
  }

  companion object {
    const val PREFS_NAME = "rk_route_tracker_prefs"
    private const val ROUTE_FILE_NAME = "daily_route_today.dat"
    private const val KEY_ROUTE_DATE = "route_date_key"
    private const val KEY_TRACKING_ENABLED = "route_tracking_enabled"
    private const val KEY_TOTAL_DISTANCE_KM = "route_total_distance_km"
    private const val KEY_LAST_UPDATED_MS = "route_last_updated_ms"

    private const val MAX_ACCURACY_METERS = 45f
    private const val MIN_DISTANCE_STEP_METERS = 10.0
    private const val MIN_POLYLINE_POINT_SPACING_METERS = 18.0
    private const val MIN_MOVING_SPEED_MPS = 0.7
    private const val MAX_PLAUSIBLE_SPEED_MPS = 50.0
    private const val MAX_STORED_POINTS = 4000

    @Volatile private var instance: RouteRepository? = null

    fun getInstance(context: Context): RouteRepository {
      return instance ?: synchronized(this) {
        instance ?: RouteRepository(context.applicationContext).also { instance = it }
      }
    }

    fun haversineMeters(
      lat1: Double,
      lon1: Double,
      lat2: Double,
      lon2: Double,
    ): Double {
      val earthRadiusMeters = 6_371_000.0
      val dLat = Math.toRadians(lat2 - lat1)
      val dLon = Math.toRadians(lon2 - lon1)
      val rLat1 = Math.toRadians(lat1)
      val rLat2 = Math.toRadians(lat2)
      val a = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
      val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
      return earthRadiusMeters * c
    }
  }
}
