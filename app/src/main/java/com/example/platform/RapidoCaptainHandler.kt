package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class RapidoCaptainHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.RAPIDO_CAPTAIN
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val offerCues = listOf("accept", "slide to accept", "new order", "pickup", "captain", "drop")
  private val buttonLabels = listOf("Accept Ride", "Accept Order", "Accept")
  private val sliderLabels = listOf("Slide to Accept", "Swipe to Accept", "Slide right to accept")
  private val bookingKeywords = listOf("Bike", "Auto", "Cab", "Parcel", "Delivery", "Moto")
  private val activeRideCues =
    listOf(
      "on the way to pickup",
      "reached pickup",
      "start ride",
      "call customer",
      "customer otp",
      "navigate",
      "cancel ride",
      "arrived at pickup",
    )
  private val expiredCues =
    listOf(
      "order missed",
      "ride expired",
      "accepted by another",
      "no longer available",
      "cancelled by customer",
    )

  override fun detectOffer(root: UiNodeSnapshot): RideOffer? {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty()) return null

    // Must not already be on an active accepted trip screen
    if (PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null && findAcceptAction(root) == null) {
      return null
    }

    val hasOfferContext = PlatformParsingUtils.containsAnyCue(lines, offerCues) != null
    val action = findAcceptAction(root)
    if (!hasOfferContext && action == null) return null

    val fare = PlatformParsingUtils.extractFareInr(lines) ?: return null
    val (pickupKm, tripKm) = PlatformParsingUtils.extractPickupAndTripDistances(lines)
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Bike/Auto")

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

    val stillHasAccept = findAcceptAction(root) != null
    val activeEvidence = PlatformParsingUtils.containsAnyCue(lines, activeRideCues)

    return when {
      !stillHasAccept && activeEvidence != null ->
        AcceptanceVerification.ConfirmedAccepted("Rapido active trip detected: \"$activeEvidence\"")
      stillHasAccept -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Rapido offer closed without active trip confirmation")
    }
  }
}
