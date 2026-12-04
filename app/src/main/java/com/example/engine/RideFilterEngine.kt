package com.example.engine

import com.example.model.DailyStats
import com.example.model.FilterEvaluationResult
import com.example.model.RideFilterConfig
import com.example.model.RideOffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

class RideFilterEngine {

  fun evaluate(
    offer: RideOffer,
    config: RideFilterConfig,
    stats: DailyStats,
  ): FilterEvaluationResult {
    val failures = mutableListOf<String>()

    if (offer.platform !in config.enabledPlatforms) {
      failures += "${offer.platform.displayName} disabled"
    }

    if (config.stopOnDailyTarget && stats.earnedInr >= config.dailyEarningTargetInr) {
      failures += "Daily target ₹${config.dailyEarningTargetInr.roundToInt()} reached"
    }

    if (offer.fareInr < config.minFareInr) {
      failures += "Fare ₹${formatNum(offer.fareInr)} < min ₹${formatNum(config.minFareInr)}"
    }

    val pickupKm = offer.pickupDistanceKm
    if (pickupKm != null && pickupKm > config.maxPickupDistanceKm) {
      failures += "Pickup ${formatNum(pickupKm)} km > max ${formatNum(config.maxPickupDistanceKm)} km"
    }

    val tripKm = offer.tripDistanceKm
    val earningPerKm = offer.earningPerKm
    if (tripKm != null && tripKm > 0.0) {
      if (tripKm > config.maxTripDistanceKm) {
        failures += "Trip ${formatNum(tripKm)} km > max ${formatNum(config.maxTripDistanceKm)} km"
      }
      if (earningPerKm == null || earningPerKm < config.minEarningPerKmInr) {
        val rateText = earningPerKm?.let { "₹${formatNum(it)}/km" } ?: "N/A"
        failures += "Rate $rateText < min ₹${formatNum(config.minEarningPerKmInr)}/km"
      }
    }

    val summary = buildString {
      append("₹${formatNum(offer.fareInr)}")
      pickupKm?.let { append(" • Pickup ${formatNum(it)} km") }
      tripKm?.let { append(" • Trip ${formatNum(it)} km") }
      earningPerKm?.let { append(" • ₹${formatNum(it)}/km") }
    }

    return FilterEvaluationResult(
      matched = failures.isEmpty(),
      earningPerKm = earningPerKm,
      failureReasons = failures,
      passSummary = summary,
    )
  }

  private fun formatNum(value: Double): String {
    return if (value % 1.0 == 0.0) {
      value.roundToInt().toString()
    } else {
      String.format(java.util.Locale.US, "%.1f", value)
    }
  }
}

class DuplicateOfferGuard(
  private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
  private val recentFingerprints = ConcurrentHashMap<String, Long>()

  @Volatile
  private var inFlightFingerprint: String? = null

  fun tryAcquire(offer: RideOffer): Boolean {
    val now = clockMs()
    pruneExpired(now)
    val fp = offer.fingerprint()
    if (inFlightFingerprint == fp) {
      return false
    }
    val previousTime = recentFingerprints[fp]
    if (previousTime != null && (now - previousTime) < cooldownMs) {
      return false
    }
    inFlightFingerprint = fp
    recentFingerprints[fp] = now
    return true
  }

  fun releaseInFlight(offer: RideOffer) {
    if (inFlightFingerprint == offer.fingerprint()) {
      inFlightFingerprint = null
    }
  }

  fun releaseCooldown(offer: RideOffer) {
    val fp = offer.fingerprint()
    if (inFlightFingerprint == fp) {
      inFlightFingerprint = null
    }
    recentFingerprints.remove(fp)
  }

  fun reset() {
    inFlightFingerprint = null
    recentFingerprints.clear()
  }

  private fun pruneExpired(now: Long) {
    val iterator = recentFingerprints.entries.iterator()
    while (iterator.hasNext()) {
      val entry = iterator.next()
      if (now - entry.value >= cooldownMs) {
        iterator.remove()
      }
    }
  }

  companion object {
    const val DEFAULT_COOLDOWN_MS = 15_000L
  }
}
