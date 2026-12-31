package com.example

import android.graphics.Rect
import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.PlatformType
import com.example.model.UiNodeSnapshot
import com.example.platform.PlatformHandlerRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun `porter slider uses wide parent track bounds when label text node is narrow`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)
    val porterTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "2 Wheeler"),
            UiNodeSnapshot(text = "₹210"),
            UiNodeSnapshot(text = "1.9 km away"),
            UiNodeSnapshot(
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(40, 1800, 1040, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "Swipe to Accept",
                    className = "android.widget.TextView",
                    isClickable = false,
                    bounds = Rect(360, 1840, 720, 1900),
                  ),
                ),
            ),
          ),
      )

    val offer = handler.detectOffer(porterTree)
    assertNotNull(offer)
    val action = handler.findAcceptAction(porterTree)
    assertTrue(action is AcceptActionTarget.SlideGesture)
    val slide = action as AcceptActionTarget.SlideGesture
    assertTrue((slide.endX - slide.startX) > 700f)
  }

  @Test
  fun `trip completion idle detection distinguishes active vs completed screens for porter, rapido, and yatri`() {
    val porter = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)
    val porterActive = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Order Accepted"), UiNodeSnapshot(text = "Navigate to Pickup")))
    val porterIdle = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Order completed"), UiNodeSnapshot(text = "Available for orders")))
    assertFalse(porter.isTripCompletedOrIdle(porterActive))
    assertTrue(porter.isTripCompletedOrIdle(porterIdle))

    val rapido = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)
    val rapidoActive = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Reached Pickup"), UiNodeSnapshot(text = "Start Ride")))
    val rapidoIdle = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "You are online"), UiNodeSnapshot(text = "Looking for orders")))
    assertFalse(rapido.isTripCompletedOrIdle(rapidoActive))
    assertTrue(rapido.isTripCompletedOrIdle(rapidoIdle))
  }

  @Test
  fun `rapido captain detects ride offer slide or accept button and verifies screen`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)

    val rapidoTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike"),
            UiNodeSnapshot(text = "₹145"),
            UiNodeSnapshot(text = "Pickup: 1.4 km away"),
            UiNodeSnapshot(text = "Drop: 8.5 km"),
            UiNodeSnapshot(
              text = "Slide to Accept",
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(60, 1780, 1020, 1920),
            ),
          ),
      )

    val offer = handler.detectOffer(rapidoTree)
    assertNotNull(offer)
    assertEquals(PlatformType.RAPIDO_CAPTAIN, offer!!.platform)
    assertEquals(145.0, offer.fareInr, 0.01)
    assertEquals("Bike", offer.bookingType)
    assertTrue(handler.findAcceptAction(rapidoTree) is AcceptActionTarget.SlideGesture)

    val rapidoButtonTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Parcel"),
            UiNodeSnapshot(text = "₹"),
            UiNodeSnapshot(text = "110"),
            UiNodeSnapshot(text = "1.1 km"),
            UiNodeSnapshot(text = "7.5 km"),
            UiNodeSnapshot(
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(60, 1780, 1020, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "Accept Order",
                    className = "android.widget.TextView",
                    isClickable = false,
                    bounds = Rect(360, 1830, 720, 1890),
                  ),
                ),
            ),
          ),
      )

    val buttonOffer = handler.detectOffer(rapidoButtonTree)
    assertNotNull(buttonOffer)
    assertEquals(110.0, buttonOffer!!.fareInr, 0.01)
    assertEquals("Parcel", buttonOffer.bookingType)
    assertTrue(handler.findAcceptAction(rapidoButtonTree) is AcceptActionTarget.ClickNode)

    val activeTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Reached Pickup"),
            UiNodeSnapshot(text = "Start Ride"),
          ),
      )
    assertTrue(handler.verifyAcceptance(activeTree, offer) is AcceptanceVerification.ConfirmedAccepted)
  }

  @Test
  fun `yatri sathi detects ride offer button or slide and verifies active and idle screens`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.YATRI_SATHI)

    val yatriTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Yatri Sathi • AC Cab"),
            UiNodeSnapshot(text = "₹230"),
            UiNodeSnapshot(text = "1.8 km away"),
            UiNodeSnapshot(text = "Drop 11.2 km"),
            UiNodeSnapshot(
              text = "Accept",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(100, 1760, 980, 1900),
            ),
          ),
      )

    val offer = handler.detectOffer(yatriTree)
    assertNotNull(offer)
    assertEquals(PlatformType.YATRI_SATHI, offer!!.platform)
    assertEquals("AC Cab", offer.bookingType)
    assertTrue(handler.findAcceptAction(yatriTree) is AcceptActionTarget.ClickNode)

    val activeTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Go to Pickup"),
            UiNodeSnapshot(text = "Enter OTP"),
          ),
      )
    assertTrue(handler.verifyAcceptance(activeTree, offer) is AcceptanceVerification.ConfirmedAccepted)

    val idleTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Trip completed"),
            UiNodeSnapshot(text = "Searching for rides"),
          ),
      )
    assertTrue(handler.isTripCompletedOrIdle(idleTree))
  }

  @Test
  fun `handlers do not falsely detect offers on earnings or wallet screens without accept action`() {
    val yatri = PlatformHandlerRegistry.forPlatform(PlatformType.YATRI_SATHI)
    val yatriEarningsScreen =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Yatri Sathi"),
            UiNodeSnapshot(text = "Today's Earnings"),
            UiNodeSnapshot(text = "₹640"),
            UiNodeSnapshot(text = "Fare summary"),
            UiNodeSnapshot(text = "Confirm", isClickable = true, bounds = Rect(100, 1800, 900, 1920)),
          ),
      )
    assertNull(yatri.detectOffer(yatriEarningsScreen))

    val rapido = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)
    val rapidoWalletScreen =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Rapido Wallet"),
            UiNodeSnapshot(text = "₹420"),
            UiNodeSnapshot(text = "Confirm", isClickable = true, bounds = Rect(100, 1800, 900, 1920)),
          ),
      )
    assertNull(rapido.detectOffer(rapidoWalletScreen))

    val porter = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)
    val porterEarningsScreen =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Today Orders"),
            UiNodeSnapshot(text = "₹890"),
          ),
      )
    assertNull(porter.detectOffer(porterEarningsScreen))
  }

  @Test
  fun `ola driver detects ride offer accept button`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.OLA_DRIVER)
    val tree = UiNodeSnapshot(children = listOf(
      UiNodeSnapshot(text = "Mini"),
      UiNodeSnapshot(text = "₹180"),
      UiNodeSnapshot(text = "Pickup: 1.2 km away"),
      UiNodeSnapshot(text = "Drop: 9.0 km"),
      UiNodeSnapshot(text = "Accept", className = "android.widget.Button", isClickable = true, bounds = Rect(60, 1780, 1020, 1920)),
    ))
    val offer = handler.detectOffer(tree)
    assertNotNull(offer)
    assertEquals(PlatformType.OLA_DRIVER, offer!!.platform)
    assertEquals(180.0, offer.fareInr, 0.01)
    assertTrue(handler.findAcceptAction(tree) is AcceptActionTarget.ClickNode)
  }

  @Test
  fun `registry claims porter, rapido, ola, and yatri packages while ignoring uber and passenger apps`() {
    assertEquals(
      PlatformType.PORTER_PARTNER,
      PlatformHandlerRegistry.forPackageName("com.theporter.android.driverapp")?.platform,
    )
    assertEquals(
      PlatformType.RAPIDO_CAPTAIN,
      PlatformHandlerRegistry.forPackageName("com.rapido.rider")?.platform,
    )
    assertEquals(
      PlatformType.RAPIDO_CAPTAIN,
      PlatformHandlerRegistry.forPackageName("com.rapido.captain")?.platform,
    )
    assertEquals(
      PlatformType.YATRI_SATHI,
      PlatformHandlerRegistry.forPackageName("in.juspay.jatrisaathidriver")?.platform,
    )
    assertEquals(
      PlatformType.YATRI_SATHI,
      PlatformHandlerRegistry.forPackageName("in.juspay.yatrisathipartner")?.platform,
    )
    assertNull(PlatformHandlerRegistry.forPackageName("com.ubercab.driver"))
    assertEquals(PlatformType.OLA_DRIVER, PlatformHandlerRegistry.forPackageName("com.olacabs.oladriver")?.platform)
    assertNull(PlatformHandlerRegistry.forPackageName("com.olacabs.customer"))
    assertNull(PlatformHandlerRegistry.forPackageName("com.rapido.passenger"))
    assertNull(PlatformHandlerRegistry.forPackageName("com.whatsapp"))
  }

  @Test
  fun `time-only pickup line avoids misclassifying trip km as pickup km`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.YATRI_SATHI)
    val tree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "AC Cab"),
            UiNodeSnapshot(text = "₹140"),
            UiNodeSnapshot(text = "2 mins away"),
            UiNodeSnapshot(text = "12 mins (9.6 km)"),
            UiNodeSnapshot(
              text = "Accept",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(90, 1850, 990, 1980),
            ),
          ),
      )

    val offer = handler.detectOffer(tree)
    assertNotNull(offer)
    assertNull(offer!!.pickupDistanceKm)
    assertEquals(9.6, offer.tripDistanceKm ?: 0.0, 0.01)

    val eval =
      com.example.engine.RideFilterEngine().evaluate(
        offer = offer,
        config =
          com.example.model.RideFilterConfig(
            maxPickupDistanceKm = 2.0,
            minEarningPerKmInr = 9.0,
          ),
        stats = com.example.model.DailyStats(dateKey = "2026-12-04"),
      )
    assertTrue(eval.matched)
  }

  @Test
  fun `rapido handles comma fares, countdown timer button, adjacent pickup drop nodes, and icon-only fare`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)

    val commaAndAdjacentTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike Boost"),
            UiNodeSnapshot(text = "₹1,250.50"),
            UiNodeSnapshot(text = "Pickup"),
            UiNodeSnapshot(text = "1.4 km"),
            UiNodeSnapshot(text = "Drop"),
            UiNodeSnapshot(text = "9.2 km"),
            UiNodeSnapshot(
              text = "Accept (12s)",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(80, 1800, 1000, 1940),
            ),
          ),
      )

    val offer = handler.detectOffer(commaAndAdjacentTree)
    assertNotNull(offer)
    assertEquals(1250.50, offer!!.fareInr, 0.01)
    assertEquals(1.4, offer.pickupDistanceKm ?: 0.0, 0.01)
    assertEquals(9.2, offer.tripDistanceKm ?: 0.0, 0.01)
    val action = handler.findAcceptAction(commaAndAdjacentTree)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals("Accept (12s)", (action as AcceptActionTarget.ClickNode).label)

    val iconOnlyFareTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Auto"),
            UiNodeSnapshot(text = "Earning"),
            UiNodeSnapshot(text = "185"),
            UiNodeSnapshot(text = "2.1 km away"),
            UiNodeSnapshot(
              viewIdResourceName = "com.rapido.rider:id/btn_accept",
              isClickable = true,
              bounds = Rect(90, 1820, 990, 1960),
            ),
          ),
      )

    val iconOffer = handler.detectOffer(iconOnlyFareTree)
    assertNotNull(iconOffer)
    assertEquals(185.0, iconOffer!!.fareInr, 0.01)
    assertTrue(handler.findAcceptAction(iconOnlyFareTree) is AcceptActionTarget.ClickNode)
  }

  @Test
  fun `rapido supports hindi and bengali accept labels and rejects bare reward claim screens`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)

    val hindiTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike"),
            UiNodeSnapshot(text = "₹160"),
            UiNodeSnapshot(text = "1.2 km"),
            UiNodeSnapshot(
              text = "स्वीकार करें",
              isClickable = true,
              bounds = Rect(100, 1800, 980, 1940),
            ),
          ),
      )
    assertNotNull(handler.detectOffer(hindiTree))

    val bengaliTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Auto"),
            UiNodeSnapshot(text = "₹210"),
            UiNodeSnapshot(text = "1.5 km"),
            UiNodeSnapshot(
              text = "গ্রহণ করুন",
              isClickable = true,
              bounds = Rect(100, 1800, 980, 1940),
            ),
          ),
      )
    assertNotNull(handler.detectOffer(bengaliTree))

    val rewardBanner =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Daily Incentive"),
            UiNodeSnapshot(text = "₹500"),
            UiNodeSnapshot(
              text = "Claim",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(100, 1800, 980, 1940),
            ),
          ),
      )
    assertNull(handler.detectOffer(rewardBanner))

    val instructionalBanner =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "₹350"),
            UiNodeSnapshot(
              text = "Accept 5 more orders today to earn bonus",
              isClickable = false,
              bounds = Rect(60, 400, 1020, 480),
            ),
          ),
      )
    assertNull(handler.detectOffer(instructionalBanner))
  }

  @Test
  fun `porter view-id slider and yatri bengali slider work while unsafe reject view-ids are ignored`() {
    val porter = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)
    val porterSliderIdTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Tata Ace"),
            UiNodeSnapshot(text = "₹2,450"),
            UiNodeSnapshot(text = "Pickup: 3.0 km"),
            UiNodeSnapshot(
              viewIdResourceName = "com.theporter.android.driverapp:id/swipe_accept",
              isClickable = true,
              bounds = Rect(60, 1800, 1020, 1960),
            ),
          ),
      )
    val porterOffer = porter.detectOffer(porterSliderIdTree)
    assertNotNull(porterOffer)
    assertEquals(2450.0, porterOffer!!.fareInr, 0.01)
    assertTrue(porter.findAcceptAction(porterSliderIdTree) is AcceptActionTarget.SlideGesture)

    val yatri = PlatformHandlerRegistry.forPlatform(PlatformType.YATRI_SATHI)
    val yatriBengaliSlider =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "AC Cab"),
            UiNodeSnapshot(text = "₹310"),
            UiNodeSnapshot(text = "Drop: 12.0 km"),
            UiNodeSnapshot(
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(60, 1780, 1020, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "গ্রহণ করতে স্লাইড করুন",
                    isClickable = false,
                    bounds = Rect(300, 1820, 780, 1900),
                  ),
                ),
            ),
          ),
      )
    assertNotNull(yatri.detectOffer(yatriBengaliSlider))
    assertTrue(yatri.findAcceptAction(yatriBengaliSlider) is AcceptActionTarget.SlideGesture)

    val unsafeRejectIdTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike"),
            UiNodeSnapshot(text = "₹180"),
            UiNodeSnapshot(
              viewIdResourceName = "com.rapido.rider:id/btn_reject_accept",
              isClickable = true,
              bounds = Rect(90, 1820, 990, 1960),
            ),
          ),
      )
    val rapido = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)
    assertNull(rapido.findAcceptAction(unsafeRejectIdTree))
    assertNull(rapido.detectOffer(unsafeRejectIdTree))
  }

  @Test
  fun `ola handles camelCase view-ids, slash-dash fares, arrow sliders, and rejects non-driver ola apps`() {
    val ola = PlatformHandlerRegistry.forPlatform(PlatformType.OLA_DRIVER)

    val camelIdTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Prime Sedan"),
            UiNodeSnapshot(text = "Est. 185/-"),
            UiNodeSnapshot(text = "1.3 km away"),
            UiNodeSnapshot(
              viewIdResourceName = "com.olacabs.oladriver:id/btnAccept",
              isClickable = true,
              bounds = Rect(80, 1800, 1000, 1940),
            ),
          ),
      )
    val camelOffer = ola.detectOffer(camelIdTree)
    assertNotNull(camelOffer)
    assertEquals(185.0, camelOffer!!.fareInr, 0.01)
    assertEquals("Prime Sedan", camelOffer.bookingType)
    assertTrue(ola.findAcceptAction(camelIdTree) is AcceptActionTarget.ClickNode)

    val arrowSliderTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Mini"),
            UiNodeSnapshot(text = "₹180 - ₹210"),
            UiNodeSnapshot(text = "Drop: 8.0 km"),
            UiNodeSnapshot(
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(60, 1780, 1020, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "Swipe →",
                    isClickable = false,
                    bounds = Rect(360, 1820, 720, 1900),
                  ),
                ),
            ),
          ),
      )
    assertNotNull(ola.detectOffer(arrowSliderTree))
    assertTrue(ola.findAcceptAction(arrowSliderTree) is AcceptActionTarget.SlideGesture)

    assertEquals(PlatformType.OLA_DRIVER, PlatformHandlerRegistry.forPackageName("com.olacabs.partner")?.platform)
    assertEquals(PlatformType.OLA_DRIVER, PlatformHandlerRegistry.forPackageName("com.ola.driver")?.platform)
    assertNull(PlatformHandlerRegistry.forPackageName("com.ola.electric"))
    assertNull(PlatformHandlerRegistry.forPackageName("com.olacabs.customer"))
  }

  @Test
  fun `rapido parses indic digits and nbsp fares, slides seekbar-wrapped accept, and ignores accepted stats`() {
    val rapido = PlatformHandlerRegistry.forPlatform(PlatformType.RAPIDO_CAPTAIN)

    val indicFareTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Bike"),
            UiNodeSnapshot(text = "₹१४५"),
            UiNodeSnapshot(text = "Pickup: १.२ km"),
            UiNodeSnapshot(
              className = "android.widget.SeekBar",
              isClickable = true,
              bounds = Rect(60, 1800, 1020, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "Accept",
                    isClickable = false,
                    bounds = Rect(360, 1830, 720, 1910),
                  ),
                ),
            ),
          ),
      )
    val indicOffer = rapido.detectOffer(indicFareTree)
    assertNotNull(indicOffer)
    assertEquals(145.0, indicOffer!!.fareInr, 0.01)
    assertEquals(1.2, indicOffer.pickupDistanceKm ?: 0.0, 0.01)
    assertTrue(rapido.findAcceptAction(indicFareTree) is AcceptActionTarget.SlideGesture)

    val nbspFareTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Auto"),
            UiNodeSnapshot(text = "₹\u00A0120"),
            UiNodeSnapshot(
              viewIdResourceName = "com.rapido.rider:id/accept",
              isClickable = true,
              bounds = Rect(80, 1800, 1000, 1940),
            ),
          ),
      )
    assertEquals(120.0, rapido.detectOffer(nbspFareTree)?.fareInr ?: 0.0, 0.01)

    val statViewTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "₹900"),
            UiNodeSnapshot(
              text = "12",
              viewIdResourceName = "com.rapido.rider:id/tv_rides_accepted",
              isClickable = true,
              bounds = Rect(80, 400, 500, 500),
            ),
          ),
      )
    assertNull(rapido.detectOffer(statViewTree))
  }
}
