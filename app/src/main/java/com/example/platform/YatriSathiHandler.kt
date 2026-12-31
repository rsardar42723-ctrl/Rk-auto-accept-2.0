package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class YatriSathiHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.YATRI_SATHI
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val buttonLabels =
    listOf(
      "Accept",
      "Accept Ride",
      "Accept Trip",
      "Accept Request",
      "Click to Accept",
      "Tap to Accept",
      "Accept Now",
      "Confirm Ride",
      "গ্রহণ করুন",
      "স্বীকার করুন",
      "स्वीकार करें",
    )
  private val sliderLabels =
    listOf(
      "Slide to Accept",
      "Swipe to Accept",
      "Drag to Accept",
      "Slide right to accept",
      "Swipe right to accept",
      "Swipe to accept ride",
      "Slide to accept ride",
      "Swipe right",
      "Slide right",
      "Swipe >>>",
      "Slide >>>",
      "গ্রহণ করতে স্লাইড",
    )
  private val acceptViewIdKeywords =
    listOf(
      "accept_btn",
      "btn_accept",
      "accept_button",
      "button_accept",
      "accept_ride",
      "ride_accept",
      "swipe_accept",
      "slide_accept",
      "slider_accept",
      "accept_layout",
      "accept_container",
    )
  private val bookingKeywords =
    listOf("AC Cab", "Non-AC Cab", "Non AC Cab", "Auto", "Cab", "Mini", "Sedan", "XL", "Bike", "Heritage", "Book Auto")
  private val activeRideCues =
    listOf(
      "arrived at pickup",
      "go to pickup",
      "navigate",
      "start ride",
      "ride started",
      "ride accepted",
      "enter otp",
      "verify otp",
      "call customer",
      "end ride",
      "complete ride",
      "collect cash",
      "qr pay",
    )
  private val idleOrCompletedCues =
    listOf(
      "searching for rides",
      "looking for rides",
      "waiting for ride",
      "ready for rides",
      "you are online",
      "you're online",
      "you are offline",
      "ride completed",
      "trip completed",
      "trip summary",
      "rate your ride",
      "go online",
    )
  private val expiredCues =
    listOf(
      "ride expired",
      "missed",
      "another driver",
      "already accepted",
      "no longer available",
      "cancelled",
      "expired",
    )

  override fun detectOffer(root: UiNodeSnapshot): RideOffer? {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty()) return null

    val action = findAcceptAction(root) ?: return null
    if (PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null && action is AcceptActionTarget.PendingDelayed) {
      return null
    }

    val fare = PlatformParsingUtils.extractFareInr(lines) ?: return null
    val (pickupKm, tripKm) = PlatformParsingUtils.extractPickupAndTripDistances(lines)
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Yatri Ride")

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
      acceptViewIdKeywords = acceptViewIdKeywords,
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
        AcceptanceVerification.ConfirmedAccepted("Yatri Sathi active ride verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Yatri Sathi screen closed without active ride confirmation")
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
