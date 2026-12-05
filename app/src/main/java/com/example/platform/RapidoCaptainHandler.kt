package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class RapidoCaptainHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.RAPIDO_CAPTAIN
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val offerCues =
    listOf(
      "accept",
      "slide",
      "swipe",
      "pickup",
      "drop",
      "earning",
      "rapido",
      "ride request",
      "order",
      "away",
      "min",
      "km",
      "cash",
      "rs",
      "₹",
    )
  private val buttonLabels =
    listOf(
      "Accept",
      "Accept Ride",
      "Accept Order",
      "Accept Request",
      "Tap to Accept",
      "Click to Accept",
      "Accept & Go",
      "स्वीकार करें",
      "গ্রহণ করুন",
    )
  private val sliderLabels =
    listOf(
      "Slide to Accept",
      "Swipe to Accept",
      "Drag to Accept",
      "Slide Right to Accept",
      "Swipe right",
      "Slide right",
      "Swipe to accept order",
      "Slide to accept ride",
    )
  private val bookingKeywords =
    listOf("Bike Lite", "Bike Boost", "Bike", "Auto Pet", "Auto", "Cab Economy", "Cab Premium", "Cab", "Parcel", "Delivery", "Flash", "Metro", "Pink", "Scooter")
  private val activeRideCues =
    listOf(
      "reached pickup",
      "arrived",
      "start ride",
      "enter pin",
      "enter otp",
      "verify pin",
      "verify otp",
      "navigate",
      "go to pickup",
      "call customer",
      "drop location",
      "end ride",
      "complete ride",
      "collect cash",
    )
  private val idleOrCompletedCues =
    listOf(
      "you are online",
      "you're online",
      "looking for orders",
      "searching for rides",
      "waiting for orders",
      "ride completed",
      "trip completed",
      "order completed",
      "rate customer",
      "on duty",
      "duty on",
      "go online",
    )
  private val expiredCues =
    listOf(
      "missed",
      "expired",
      "taken by another",
      "already accepted",
      "no longer available",
      "cancelled",
    )

  override fun detectOffer(root: UiNodeSnapshot): RideOffer? {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty()) return null

    if (PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null && findAcceptAction(root) == null) {
      return null
    }

    val action = findAcceptAction(root) ?: return null
    val fare = PlatformParsingUtils.extractFareInr(lines) ?: return null
    val (pickupKm, tripKm) = PlatformParsingUtils.extractPickupAndTripDistances(lines)
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Rapido Ride")

    return RideOffer(
      platform = platform,
      fareInr = fare,
      pickupDistanceKm = pickupKm,
      tripDistanceKm = tripKm,
      bookingType = bookingType,
      rawSummary = lines.take(6).joinToString(" | "),
    )
  }

  override fun findAcceptAction(root: UiNodeSnapshot): AcceptActionTarget? {
    return PlatformParsingUtils.findClickableOrSliderAction(
      root = root,
      buttonLabels = buttonLabels,
      sliderLabels = sliderLabels,
    )
  }

  override fun verifyAcceptance(root: UiNodeSnapshot, previousOffer: RideOffer): AcceptanceVerification {
    val lines = root.allVisibleTexts()
    PlatformParsingUtils.containsAnyCue(lines, expiredCues)?.let { reason ->
      return AcceptanceVerification.ExpiredOrTaken(reason)
    }

    val stillHasAction = findAcceptAction(root) != null
    val activeEvidence = PlatformParsingUtils.containsAnyCue(lines, activeRideCues)

    return when {
      !stillHasAction && activeEvidence != null ->
        AcceptanceVerification.ConfirmedAccepted("Rapido active ride verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Rapido screen closed without active ride confirmation")
    }
  }

  override fun isTripCompletedOrIdle(root: UiNodeSnapshot): Boolean {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty() || findAcceptAction(root) != null) return false
    val hasActiveRide = PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null
    if (hasActiveRide) return false
    return PlatformParsingUtils.containsAnyCue(lines, idleOrCompletedCues) != null
  }
}
