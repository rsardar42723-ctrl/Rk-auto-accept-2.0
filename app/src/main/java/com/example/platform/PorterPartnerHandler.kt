package com.example.platform

import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot

class PorterPartnerHandler : PlatformAutomationHandler {
  override val platform: PlatformType = PlatformType.PORTER_PARTNER
  override val supportedPackageNames: Set<String> = platform.packageNames

  private val buttonLabels =
    listOf(
      "Accept Order",
      "Accept Booking",
      "Accept Trip",
      "Accept Delivery",
      "Accept",
      "Accept & Start",
      "Accept Now",
      "Tap to Accept",
      "Take Order",
      "स्वीकार करें",
      "গ্রহণ করুন",
      "স্বীকার করুন",
    )
  private val sliderLabels =
    listOf(
      "Swipe to Accept",
      "Slide to Accept",
      "Swipe right to accept",
      "Slide right to accept",
      "Swipe to accept order",
      "Slide to accept order",
      "Swipe to accept booking",
      "Drag to Accept",
      "Swipe right",
      "Slide right",
      "Swipe >>>",
      "Slide >>>",
    )
  private val acceptViewIdKeywords =
    listOf(
      "accept_btn",
      "btn_accept",
      "accept_button",
      "button_accept",
      "accept_order",
      "order_accept",
      "swipe_accept",
      "slide_accept",
      "slider_accept",
      "accept_layout",
      "accept_container",
    )
  private val bookingKeywords =
    listOf("2 Wheeler", "3 Wheeler", "Mini Truck", "Tata Ace", "Pickup 8ft", "Eeco", "Champion", "Bolero", "Truck")
  private val activeRideCues =
    listOf(
      "reached pickup",
      "arrived at pickup",
      "navigate to pickup",
      "navigate",
      "customer details",
      "pickup details",
      "drop details",
      "start trip",
      "order accepted",
      "booking accepted",
      "verify otp",
      "enter otp",
      "loading",
      "call sender",
      "call receiver",
      "unloading",
      "collect cash",
    )
  private val idleOrCompletedCues =
    listOf(
      "available for orders",
      "searching for orders",
      "waiting for orders",
      "looking for orders",
      "order completed",
      "trip completed",
      "trip ended",
      "delivered",
      "on duty",
      "duty on",
      "you are online",
      "you're online",
      "you are offline",
      "no active orders",
      "go online",
    )
  private val expiredCues =
    listOf(
      "order expired",
      "already accepted",
      "order missed",
      "no longer available",
      "cancelled",
      "expired",
      "missed",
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
    val bookingType = PlatformParsingUtils.detectBookingType(lines, bookingKeywords, fallback = "Delivery")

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
        AcceptanceVerification.ConfirmedAccepted("Porter active order verified: \"$activeEvidence\"")
      stillHasAction -> AcceptanceVerification.OfferStillActive
      else -> AcceptanceVerification.UnknownScreen("Porter screen closed without active order confirmation")
    }
  }

  override fun isTripCompletedOrIdle(root: UiNodeSnapshot): Boolean {
    val lines = root.allVisibleTexts()
    if (lines.isEmpty() || findAcceptAction(root) != null) return false
    val hasActiveOrder = PlatformParsingUtils.containsAnyCue(lines, activeRideCues) != null
    if (hasActiveOrder) return false
    return PlatformParsingUtils.containsAnyCue(lines, idleOrCompletedCues) != null
  }
}
