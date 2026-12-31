package com.example.model

import android.graphics.Rect
import kotlin.math.roundToInt

enum class PlatformType(
  val displayName: String,
  val shortTag: String,
  val packageNames: Set<String>,
) {
  PORTER_PARTNER(
    displayName = "Porter Partner",
    shortTag = "PORTER",
    packageNames =
      setOf(
        "com.theporter.android.driverapp",
        "com.porter.driver",
        "com.porter.partner",
        "in.porter.partner",
        "com.theporter.partner",
        "com.porter.pilot",
      ),
  ),
  RAPIDO_CAPTAIN(
    displayName = "Rapido Captain",
    shortTag = "RAPIDO",
    packageNames =
      setOf(
        "com.rapido.rider",
        "com.rapido.rider.beta",
        "in.rapido.rider",
        "com.rapido.captain",
        "com.rapido.captain.beta",
        "in.rapido.captain",
        "com.rapido.driver",
        "com.rapido.partner",
      ),
  ),
  OLA_DRIVER(
    displayName = "Ola Driver",
    shortTag = "OLA",
    packageNames =
      setOf(
        "com.olacabs.oladriver",
        "com.olacabs.oladriver.beta",
        "com.olacabs.driver",
        "com.olacabs.partner",
        "com.olacabs.operator",
        "in.olacabs.oladriver",
        "in.olacabs.driver",
        "com.ola.driver",
        "com.ola.partner",
      ),
  ),
  YATRI_SATHI(
    displayName = "Yatri Sathi",
    shortTag = "YATRI",
    packageNames =
      setOf(
        "in.juspay.jatrisaathidriver",
        "in.juspay.jatrisaathipartner",
        "in.juspay.yatrisathipartner",
        "in.juspay.yatrisathidriver",
        "in.juspay.nammayatripartner",
        "in.yatrisathi.driver",
        "com.yatrisathi.driver",
      ),
  );

  companion object {
    fun fromPackageName(packageName: String?): PlatformType? {
      if (packageName.isNullOrBlank()) return null
      val normalized = packageName.trim().lowercase(java.util.Locale.US)
      entries.firstOrNull { normalized in it.packageNames }?.let { return it }

      // Fallback matching for cloned/regional driver APKs while strictly avoiding passenger apps
      if (normalized.contains("passenger") || normalized.contains("customer")) return null
      return when {
        normalized.contains("porter") &&
          (normalized.contains("driver") || normalized.contains("partner") || normalized.contains("pilot")) ->
          PORTER_PARTNER
        (normalized.contains("olacabs") || normalized.startsWith("com.ola.") || normalized.startsWith("in.ola.")) &&
          !normalized.contains("electric") &&
          !normalized.contains("money") &&
          (normalized.contains("driver") || normalized.contains("partner") || normalized.contains("operator")) ->
          OLA_DRIVER
        normalized.contains("rapido") &&
          (normalized.contains("rider") ||
            normalized.contains("captain") ||
            normalized.contains("driver") ||
            normalized.contains("partner")) ->
          RAPIDO_CAPTAIN
        (normalized.contains("jatrisaathi") ||
          normalized.contains("yatrisathi") ||
          normalized.contains("nammayatri")) &&
          (normalized.contains("driver") || normalized.contains("partner")) -> YATRI_SATHI
        else -> null
      }
    }
  }
}

data class RideFilterConfig(
  val minFareInr: Double = DEFAULT_MIN_FARE_INR,
  val maxPickupDistanceKm: Double = DEFAULT_MAX_PICKUP_KM,
  val minEarningPerKmInr: Double = DEFAULT_MIN_EARNING_PER_KM_INR,
  val maxTripDistanceKm: Double = DEFAULT_MAX_TRIP_KM,
  val dailyEarningTargetInr: Double = DEFAULT_DAILY_TARGET_INR,
  val acceptDelayMs: Long = DEFAULT_ACCEPT_DELAY_MS,
  val soundAlertEnabled: Boolean = true,
  val stopOnDailyTarget: Boolean = false,
  val tripCompletionLockEnabled: Boolean = true,
  val enabledPlatforms: Set<PlatformType> = PlatformType.entries.toSet(),
) {
  companion object {
    const val DEFAULT_MIN_FARE_INR = 50.0
    const val DEFAULT_MAX_PICKUP_KM = 5.0
    const val DEFAULT_MIN_EARNING_PER_KM_INR = 10.0
    const val DEFAULT_MAX_TRIP_KM = 30.0
    const val DEFAULT_DAILY_TARGET_INR = 1000.0
    const val DEFAULT_ACCEPT_DELAY_MS = 650L
  }
}

data class DailyStats(
  val dateKey: String,
  val acceptedCount: Int = 0,
  val ignoredCount: Int = 0,
  val earnedInr: Double = 0.0,
)

data class ActiveTripLockState(
  val active: Boolean = false,
  val platform: PlatformType? = null,
  val fareInr: Double = 0.0,
  val lockedAtMs: Long = 0L,
)

enum class AutomationStatus(val label: String) {
  STANDBY("STANDBY"),
  ACTIVE_MONITORING("ACTIVE • MONITORING"),
  EVALUATING_OFFER("EVALUATING OFFER"),
  VERIFYING_ACCEPTANCE("VERIFYING SCREEN"),
  TRIP_LOCKED("IN TRIP • PAUSED"),
  PERMISSION_REQUIRED("PERMISSION REQUIRED"),
  TARGET_REACHED("DAILY TARGET REACHED"),
  ERROR("AUTOMATION ERROR"),
}

data class RideOffer(
  val platform: PlatformType,
  val fareInr: Double,
  val pickupDistanceKm: Double?,
  val tripDistanceKm: Double?,
  val bookingType: String,
  val rawSummary: String,
  val detectedAtMs: Long = System.currentTimeMillis(),
) {
  val earningPerKm: Double?
    get() =
      if (tripDistanceKm != null && tripDistanceKm > 0.0) {
        fareInr / tripDistanceKm
      } else {
        null
      }

  fun fingerprint(): String {
    val fareBucket = (fareInr * 10).roundToInt()
    val pickupBucket = pickupDistanceKm?.let { (it * 10).roundToInt() } ?: -1
    val tripBucket = tripDistanceKm?.let { (it * 10).roundToInt() } ?: -1
    return "${platform.name}|$fareBucket|$pickupBucket|$tripBucket|${bookingType.lowercase()}"
  }
}

data class FilterEvaluationResult(
  val matched: Boolean,
  val earningPerKm: Double?,
  val failureReasons: List<String>,
  val passSummary: String,
)

data class UiNodeSnapshot(
  val text: String? = null,
  val contentDescription: String? = null,
  val viewIdResourceName: String? = null,
  val className: String? = null,
  val isClickable: Boolean = false,
  val isEnabled: Boolean = true,
  val bounds: Rect = Rect(),
  val children: List<UiNodeSnapshot> = emptyList(),
) {
  fun allNodes(): List<UiNodeSnapshot> {
    val result = ArrayList<UiNodeSnapshot>()
    collect(this, result)
    return result
  }

  fun allNodesWithAncestors(): List<Pair<UiNodeSnapshot, List<UiNodeSnapshot>>> {
    val result = ArrayList<Pair<UiNodeSnapshot, List<UiNodeSnapshot>>>()
    collectWithAncestors(this, emptyList(), result)
    return result
  }

  fun allVisibleTexts(): List<String> {
    return allNodes()
      .flatMap { listOfNotNull(it.text?.trim(), it.contentDescription?.trim()) }
      .filter { it.isNotEmpty() }
  }

  private fun collect(node: UiNodeSnapshot, out: MutableList<UiNodeSnapshot>) {
    out.add(node)
    for (child in node.children) {
      collect(child, out)
    }
  }

  private fun collectWithAncestors(
    node: UiNodeSnapshot,
    ancestors: List<UiNodeSnapshot>,
    out: MutableList<Pair<UiNodeSnapshot, List<UiNodeSnapshot>>>,
  ) {
    out.add(node to ancestors)
    val nextAncestors = ancestors + node
    for (child in node.children) {
      collectWithAncestors(child, nextAncestors, out)
    }
  }
}

sealed interface AcceptActionTarget {
  data class ClickNode(
    val bounds: Rect,
    val label: String,
    val isMatchButton: Boolean = false,
  ) : AcceptActionTarget

  data class SlideGesture(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long,
    val label: String,
  ) : AcceptActionTarget

  data class PendingDelayed(val reason: String) : AcceptActionTarget
}

sealed interface AcceptanceVerification {
  data class ConfirmedAccepted(val evidence: String) : AcceptanceVerification
  data object OfferStillActive : AcceptanceVerification
  data class ExpiredOrTaken(val reason: String) : AcceptanceVerification
  data class UnknownScreen(val detail: String) : AcceptanceVerification
}
