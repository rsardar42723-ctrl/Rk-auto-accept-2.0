package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class OlaDriverHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.OLA_DRIVER
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val offerCues =
    listOf(
      "accept",
      "slide to accept",
      "swipe to accept",
      "drag to accept",
      "ola",
      "booking",
      "new booking",
      "add-on",
      "cash",
      "pickup",
      "drop",
      "away",
      "fare",
      "estimate",
      "rs",
      "₹",
    )
  private val buttonLabels =
    listOf("Accept", "Accept Ride", "Accept Booking", "Tap to Accept", "Click to Accept", "Confirm", "स्वीकार करें", "গ্রহণ করুন")
  private val sliderLabels =
    listOf("Slide to Accept", "Swipe to Accept", "Drag to Accept", "Slide Right to Accept", "Swipe right", "Slide right")
  private val bookingKeywords =
    listOf("Ola Auto", "Ola Bike", "Ola Mini", "Prime Sedan", "Prime SUV", "Prime Plus", "Mini", "Auto", "Bike", "Outstation", "Rental")
  private val activeRideCues =
    listOf(
      "start trip",
      "enter otp",
      "verify otp",
      "arrived",
      "reached pickup",
      "navigate",
      "go to pickup",
      "call customer",
      "drop location",
      "end trip",
      "complete trip",
      "collect cash",
      "bill details",
    )
  private val idleOrCompletedCues =
    listOf(
      "you are online",
      "you're online",
      "on duty",
      "go on duty",
      "searching for bookings",
      "waiting for bookings",
      "looking for rides",
      "trip completed",
      "ride completed",
      "rate customer",
      "go online",
    )
  private val expiredCues =
    listOf(
      "booking expired",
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

    val action = findAcceptAction(root)
    val hasOfferContext = PlatformParsingUtils.containsAnyCue(lines, offerCues) != null
    if (!hasOfferContext && action == null) return null

    val fare = PlatformParsingUtils.extractFareInr(lines) ?: return null
    val (pickupKm, tripKm) = PlatformParsingUtils.extractPickupAndTripDistances(lines)
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Ola Booking")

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
        AcceptanceVerification.ConfirmedAccepted("Ola active trip verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Ola screen closed without active trip confirmation")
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
