package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class RapidoCaptainHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.RAPIDO_CAPTAIN
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val buttonLabels =
    listOf(
      "Accept",
      "Accept Ride",
      "Accept Order",
      "Accept Request",
      "Accept Trip",
      "Tap to Accept",
      "Click to Accept",
      "Accept & Go",
      "Accept Now",
      "Claim Order",
      "Claim Ride",
      "Grab Order",
      "Grab Ride",
      "Take Order",
      "Take Ride",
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
      "Swipe to accept order",
      "Slide to accept order",
      "Swipe to accept ride",
      "Slide to accept ride",
      "Slide to go",
      "Swipe to go",
      "Swipe to take",
      "Slide to take",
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
      "accept_order",
      "order_accept",
      "acceptorder",
      "accept_ride",
      "ride_accept",
      "acceptride",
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
      "iv_accept",
      "ll_accept",
      "fl_accept",
      "rl_accept",
      "tv_accept",
      "accept_container",
      "accept_layout",
      "accept_timer",
      "accept_progress",
      "action_accept",
      "accept_action",
    )
  private val bookingKeywords =
    listOf(
      "Bike Lite", "Bike Boost", "Bike Taxi", "Bike", "Auto Pet", "Auto",
      "Cab Economy", "Cab Premium", "Cab AC", "Cab", "Parcel", "Delivery",
      "Flash", "Metro", "Pink", "Scooter", "Captain",
    )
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
      "order accepted",
      "ride accepted",
      "on the way",
    )
  private val idleOrCompletedCues =
    listOf(
      "you are online",
      "you're online",
      "you are on duty",
      "you are offline",
      "looking for orders",
      "searching for rides",
      "waiting for orders",
      "waiting for ride",
      "looking for rides",
      "ride completed",
      "trip completed",
      "order completed",
      "order summary",
      "rate customer",
      "on duty",
      "duty on",
      "go online",
      "no orders",
    )
  private val expiredCues =
    listOf(
      "missed",
      "expired",
      "taken by another",
      "already accepted",
      "no longer available",
      "cancelled",
      "order lost",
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
