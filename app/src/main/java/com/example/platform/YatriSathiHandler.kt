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
      "Accept Offer",
      "Click to Accept",
      "Tap to Accept",
      "Accept Now",
      "Yes, Accept",
      "Take Ride",
      "Confirm Ride",
      "Confirm Trip",
      "রাইড গ্রহণ করুন",
      "বুকিং গ্রহণ করুন",
      "রাইড নিন",
      "গ্রহণ করুন",
      "স্বীকার করুন",
      "এক্সেপ্ট",
      "स्वीकार करें",
      "एक्सेप्ट",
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
      "Swipe to accept offer",
      "Slide to accept offer",
      "Swipe to confirm",
      "Slide to confirm",
      "Swipe to take",
      "Slide to take",
      "Swipe right",
      "Slide right",
      "Drag right",
      "Swipe >>>",
      "Slide >>>",
      "Swipe >>",
      "Slide >>",
      "Swipe →",
      "Slide →",
      "গ্রহণ করতে স্লাইড",
      "स्वीकार करने के लिए स्वाइप",
    )
  private val acceptViewIdKeywords =
    listOf(
      "accept_btn",
      "btn_accept",
      "btnaccept",
      "acceptbtn",
      "accept_button",
      "button_accept",
      "acceptbutton",
      "accept_ride",
      "ride_accept",
      "acceptride",
      "accept_trip",
      "trip_accept",
      "accepttrip",
      "accept_offer",
      "offer_accept",
      "acceptoffer",
      "swipe_accept",
      "slide_accept",
      "swipeaccept",
      "slideaccept",
      "swipe_to_accept",
      "slide_to_accept",
      "slider_accept",
      "accept_slider",
      "accept_layout",
      "accept_container",
      "accept_timer",
      "accept_progress",
      "tv_accept",
      "rl_accept",
      "ll_accept",
      "fl_accept",
      "action_accept",
    )
  private val bookingKeywords =
    listOf(
      "AC Cab", "Non-AC Cab", "Non AC Cab", "Yellow Cab", "Cab", "Auto",
      "Mini", "Sedan", "XL", "Bike", "Electric", "EV", "Meter",
      "Hatchback", "Luxury", "Taxi", "Heritage", "Book Auto", "Yatri",
    )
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
