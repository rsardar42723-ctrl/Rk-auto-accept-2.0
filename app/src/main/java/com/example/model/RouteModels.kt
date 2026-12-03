package com.example.model

data class RoutePoint(
  val latitude: Double,
  val longitude: Double,
  val timestampMs: Long,
)

data class DailyRouteState(
  val dateKey: String,
  val trackingEnabled: Boolean = false,
  val totalDistanceKm: Double = 0.0,
  val points: List<RoutePoint> = emptyList(),
  val lastUpdatedMs: Long? = null,
  val currentSpeedKmh: Double = 0.0,
)
