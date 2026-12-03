package com.example

import android.graphics.Rect
import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.UiNodeSnapshot
import com.example.platform.PlatformHandlerRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformModulesTest {

  @Test
  fun `rapido handler detects slide offer handles delayed button and verifies screen`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)

    val slideOfferTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike Order"),
            UiNodeSnapshot(text = "₹135"),
            UiNodeSnapshot(text = "Pickup: 1.4 km away"),
            UiNodeSnapshot(text = "Drop: 7.5 km"),
            UiNodeSnapshot(
              text = "Slide to Accept",
              className = "android.widget.SeekBar",
              bounds = Rect(100, 1700, 980, 1850),
            ),
          ),
      )

    val offer = handler.detectOffer(slideOfferTree)
    assertNotNull(offer)
    assertEquals(135.0, offer!!.fareInr, 0.01)
    assertEquals(1.4, offer.pickupDistanceKm ?: 0.0, 0.01)
    assertEquals(7.5, offer.tripDistanceKm ?: 0.0, 0.01)

    val action = handler.findAcceptAction(slideOfferTree)
    assertTrue(action is AcceptActionTarget.SlideGesture)

    val delayedTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "₹135"),
            UiNodeSnapshot(
              text = "Accept Ride",
              className = "android.widget.Button",
              isClickable = true,
              isEnabled = false,
            ),
          ),
      )
    assertTrue(handler.findAcceptAction(delayedTree) is AcceptActionTarget.PendingDelayed)

    val verifiedTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "On the way to pickup"),
            UiNodeSnapshot(text = "Customer OTP: 1234"),
          ),
      )
    assertTrue(
      handler.verifyAcceptance(verifiedTree, offer) is AcceptanceVerification.ConfirmedAccepted,
    )
  }

  @Test
  fun `uber handler detects trip radar match and rejects taken offer without false positive`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)

    val matchTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Trip Radar • UberGo"),
            UiNodeSnapshot(text = "₹260"),
            UiNodeSnapshot(text = "2.1 km away"),
            UiNodeSnapshot(text = "15.0 km trip"),
            UiNodeSnapshot(
              text = "Match",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(120, 1800, 960, 1920),
            ),
          ),
      )

    val offer = handler.detectOffer(matchTree)
    assertNotNull(offer)
    val action = handler.findAcceptAction(matchTree)
    assertTrue(action is AcceptActionTarget.ClickNode && action.isMatchButton)

    val takenTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Trip no longer available"),
            UiNodeSnapshot(text = "Matched with another driver"),
          ),
      )
    assertTrue(
      handler.verifyAcceptance(takenTree, offer!!) is AcceptanceVerification.ExpiredOrTaken,
    )
  }

  @Test
  fun `porter handler detects order swipe and confirms accepted screen`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)

    val porterTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Mini Truck"),
            UiNodeSnapshot(text = "₹450"),
            UiNodeSnapshot(text = "Pickup: 2.5 km"),
            UiNodeSnapshot(text = "Drop: 18.0 km"),
            UiNodeSnapshot(
              text = "Swipe to Accept",
              className = "android.widget.SeekBar",
              bounds = Rect(80, 1750, 1000, 1880),
            ),
          ),
      )

    val offer = handler.detectOffer(porterTree)
    assertNotNull(offer)
    assertEquals("Mini Truck", offer!!.bookingType)
    assertTrue(handler.findAcceptAction(porterTree) is AcceptActionTarget.SlideGesture)

    val activeOrderTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Order Accepted"),
            UiNodeSnapshot(text = "Navigate to Pickup"),
          ),
      )
    assertTrue(
      handler.verifyAcceptance(activeOrderTree, offer) is AcceptanceVerification.ConfirmedAccepted,
    )
  }

  @Test
  fun `ola package is not claimed or handled`() {
    assertNull(PlatformHandlerRegistry.forPackageName("com.olacabs.driver"))
  }
}
