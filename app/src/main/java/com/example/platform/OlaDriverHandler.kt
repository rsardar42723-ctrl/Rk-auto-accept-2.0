package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class OlaDriverHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.OLA_DRIVER
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val buttonLabels =
    listOf(
      "Accept",
      "Accept Ride",
      "Accept Trip",
      "Accept Booking",
      "Accept Request",
      "Accept Order",
      "Tap to Accept",
      "Click to Accept",
      "Accept & Go",
      "Accept Now",
      "Yes, Accept",
      "Confirm Ride",
      "Confirm Booking",
      "स्वीकार करें",
      "एक्सेप्ट",
      "গ্রহণ করুন",
      "স্বীকার করুন",
    )
  private val sliderLabels =
    listOf(
      "Slide to Accept",
      "Swipe to Accept",
      "Drag to Accept",
      "Slide Right to Accept",
      "Swipe right to accept",
      "Swipe right",
      "Slide right",
      "Drag right",
      "Swipe to accept trip",
      "Slide to accept ride",
      "Swipe to accept booking",
      "Slide to accept booking",
      "Swipe to confirm",
      "Slide to confirm",
      "Swipe >>>",
      "Slide >>>",
      "Swipe >>",
      "Slide >>",
      "Swipe →",
      "Slide →",
      "स्वीकार करने के लिए स्वाइप",
      "গ্রহণ করতে স্লাইড",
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
      "booking_accept",
      "accept_booking",
      "acceptbooking",
      "ride_accept",
      "accept_ride",
      "acceptride",
      "trip_accept",
      "accept_trip",
      "accepttrip",
      "swipe_accept",
      "slide_accept",
      "swipeaccept",
      "slideaccept",
      "swipe_to_accept",
      "slide_to_accept",
      "slider_accept",
      "accept_slider",
      "accept_progress",
      "accept_timer",
      "accept_container",
      "accept_layout",
      "rl_accept",
      "ll_accept",
      "fl_accept",
      "tv_accept",
      "action_accept",
      "confirm_booking",
      "btn_booking_accept",
    )
  private val bookingKeywords =
    listOf("Prime Plus", "Prime Sedan", "Prime", "Mini", "Micro", "Auto", "Bike", "Sedan", "SUV", "Lux", "Rental", "Outstation", "Intercity")
  private val activeRideCues =
    listOf(
      "arrived",
      "reached pickup",
      "start trip",
      "start ride",
      "enter otp",
      "enter pin",
      "verify otp",
      "navigate",
      "go to pickup",
      "call customer",
      "call rider",
      "end trip",
      "end ride",
      "complete trip",
      "collect cash",
      "collect payment",
    )
  private val idleOrCompletedCues =
    listOf(
      "you are online",
      "you're online",
      "go online",
      "looking for trips",
      "searching for trips",
      "waiting for trips",
      "trip completed",
      "ride completed",
      "rate customer",
      "on duty",
    )
  private val expiredCues =
    listOf(
      "missed",
      "expired",
      "taken by another",
      "already accepted",
      "no longer available",
      "cancelled",
      "booking cancelled",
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
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Ola Ride")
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
        AcceptanceVerification.ConfirmedAccepted("Ola active trip verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Ola screen closed without active trip confirmation")
    }
  }

  override fun isTripCompletedOrIdle(root: UiNodeSnapshot): Boolean {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty() || findAcceptAction(root) != null) return false
    if (PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null) return false
    return PlatformParsingUtils.containsAnyCue(lines, idleOrCompletedCues) != null
  }
}
