package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class UberDriverHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.UBER_DRIVER
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val offerCues =
    listOf(
      "accept",
      "confirm",
      "match",
      "trip radar",
      "saver",
      "cash payment",
      "pickup",
      "drop-off",
      "drop",
      "min",
      "away",
      "exclusive",
      "uber",
      "rs",
      "₹",
    )
  private val buttonLabels =
    listOf(
      "Accept",
      "Accept trip",
      "Accept Ride",
      "Tap to accept",
      "Accept delivery",
      "Confirm",
      "स्वीकार करें",
      "एक्सेप्ट",
    )
  private val matchLabels = listOf("Match", "Tap to match", "Confirm match")
  private val bookingKeywords =
    listOf("Trip Radar", "Saver", "UberGo", "Go Sedan", "Premier", "UberAuto", "Uber Moto", "Moto", "Auto", "Package", "Connect", "XL")
  private val activeRideCues =
    listOf(
      "picking up",
      "head to",
      "go to pickup",
      "navigate",
      "waybill",
      "cancel trip",
      "start uber",
      "start trip",
      "start ride",
      "notify rider",
      "call rider",
      "message rider",
      "contact rider",
      "end trip",
      "complete trip",
    )
  private val idleOrCompletedCues =
    listOf(
      "you're online",
      "finding trips",
      "finding rides",
      "looking for trips",
      "looking for rides",
      "trip completed",
      "trip summary",
      "rate rider",
      "rate your rider",
      "trip ended",
      "go online",
      "you're offline",
      "searching",
    )
  private val expiredCues =
    listOf(
      "no longer available",
      "another driver",
      "request expired",
      "match unsuccessful",
      "trip taken",
      "missed",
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
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Uber Trip")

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
      sliderLabels = emptyList(),
      matchLabels = matchLabels,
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
        AcceptanceVerification.ConfirmedAccepted("Uber active trip screen verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Uber offer dismissed without confirmed pickup state")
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
