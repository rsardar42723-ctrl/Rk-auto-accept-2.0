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
  fun `uber detects split fare tokens and non-clickable text inside clickable container`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)
    val uberTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "UberAuto"),
            UiNodeSnapshot(text = "₹"),
            UiNodeSnapshot(text = "185"),
            UiNodeSnapshot(text = "4 mins (1.2 km) away"),
            UiNodeSnapshot(text = "14 mins"),
            UiNodeSnapshot(
              className = "android.widget.FrameLayout",
              isClickable = true,
              bounds = Rect(60, 1780, 1020, 1940),
              children =
                listOf(
                  UiNodeSnapshot(
                    text = "Accept",
                    className = "android.widget.TextView",
                    isClickable = false,
                    bounds = Rect(420, 1830, 660, 1890),
                  ),
                ),
            ),
          ),
      )

    val offer = handler.detectOffer(uberTree)
    assertNotNull(offer)
    assertEquals(185.0, offer!!.fareInr, 0.01)
    assertEquals(1.2, offer.pickupDistanceKm ?: 0.0, 0.01)

    val action = handler.findAcceptAction(uberTree)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals(Rect(60, 1780, 1020, 1940), (action as AcceptActionTarget.ClickNode).bounds)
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
  fun `trip completion idle detection distinguishes active vs completed screens for uber and porter`() {
    val uber = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)
    val uberActive = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Picking up Rahul"), UiNodeSnapshot(text = "Navigate")))
    val uberIdle = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "You're online"), UiNodeSnapshot(text = "Finding trips")))
    val uberRateRider = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Trip completed"), UiNodeSnapshot(text = "Rate your rider")))
    assertFalse(uber.isTripCompletedOrIdle(uberActive))
    assertTrue(uber.isTripCompletedOrIdle(uberIdle))
    assertTrue(uber.isTripCompletedOrIdle(uberRateRider))

    val porter = PlatformHandlerRegistry.forPlatform(PlatformType.PORTER_PARTNER)
    val porterActive = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Order Accepted"), UiNodeSnapshot(text = "Navigate to Pickup")))
    val porterIdle = UiNodeSnapshot(children = listOf(UiNodeSnapshot(text = "Order completed"), UiNodeSnapshot(text = "Available for orders")))
    assertFalse(porter.isTripCompletedOrIdle(porterActive))
    assertTrue(porter.isTripCompletedOrIdle(porterIdle))
  }

  @Test
  fun `rapido captain detects ride offer slide or accept and verifies screen`() {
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

    val activeTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Reached Pickup"),
            UiNodeSnapshot(text = "Start Ride"),
          ),
      )
    assertTrue(handler.verifyAcceptance(activeTree, offer) is AcceptanceVerification.ConfirmedAccepted)

    val idleTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "You are online"),
            UiNodeSnapshot(text = "Looking for orders"),
          ),
      )
    assertTrue(handler.isTripCompletedOrIdle(idleTree))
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
  fun `ola driver detects booking offer button or slide and verifies active and idle screens`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.OLA_DRIVER)

    val olaTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Prime Sedan"),
            UiNodeSnapshot(text = "₹320"),
            UiNodeSnapshot(text = "Pickup: 1.6 km away"),
            UiNodeSnapshot(text = "Drop: 14.0 km"),
            UiNodeSnapshot(
              text = "Accept Booking",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(90, 1780, 990, 1920),
            ),
          ),
      )

    val offer = handler.detectOffer(olaTree)
    assertNotNull(offer)
    assertEquals(PlatformType.OLA_DRIVER, offer!!.platform)
    assertEquals("Prime Sedan", offer.bookingType)
    assertTrue(handler.findAcceptAction(olaTree) is AcceptActionTarget.ClickNode)

    val activeTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Reached Pickup"),
            UiNodeSnapshot(text = "Start Trip"),
          ),
      )
    assertTrue(handler.verifyAcceptance(activeTree, offer) is AcceptanceVerification.ConfirmedAccepted)

    val idleTree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "On Duty"),
            UiNodeSnapshot(text = "Trip completed"),
          ),
      )
    assertTrue(handler.isTripCompletedOrIdle(idleTree))
  }

  @Test
  fun `uber ignores unrelated SeekBar when Accept button is present and parses combined per-km fare`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)
    val treeWithSeekBarAndAccept =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "UberGo"),
            UiNodeSnapshot(text = "₹145 (₹15/km)"),
            UiNodeSnapshot(text = "1.4 km away • 9.6 km trip"),
            UiNodeSnapshot(
              className = "android.widget.SeekBar",
              bounds = Rect(100, 1400, 980, 1450),
            ),
            UiNodeSnapshot(
              text = "Accept",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(80, 1780, 1000, 1920),
            ),
          ),
      )

    val offer = handler.detectOffer(treeWithSeekBarAndAccept)
    assertNotNull(offer)
    assertEquals(145.0, offer!!.fareInr, 0.01)
    assertEquals(1.4, offer.pickupDistanceKm ?: 0.0, 0.01)
    assertEquals(9.6, offer.tripDistanceKm ?: 0.0, 0.01)

    val action = handler.findAcceptAction(treeWithSeekBarAndAccept)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals("Accept", (action as AcceptActionTarget.ClickNode).label)
  }

  @Test
  fun `registry claims all official play store driver packages while ignoring unrelated apps`() {
    assertEquals(
      PlatformType.UBER_DRIVER,
      PlatformHandlerRegistry.forPackageName("com.ubercab.driver")?.platform,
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
    assertEquals(
      PlatformType.OLA_DRIVER,
      PlatformHandlerRegistry.forPackageName("com.olacabs.oladriver")?.platform,
    )
    assertEquals(
      PlatformType.OLA_DRIVER,
      PlatformHandlerRegistry.forPackageName("com.olacabs.driver")?.platform,
    )
    assertNull(PlatformHandlerRegistry.forPackageName("com.olacabs.customer"))
    assertNull(PlatformHandlerRegistry.forPackageName("com.rapido.passenger"))
    assertNull(PlatformHandlerRegistry.forPackageName("com.whatsapp"))
  }

  @Test
  fun `ola handler parses floating bike overlay popup and targets ACCEPT button instead of card container`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.OLA_DRIVER)

    val olaOverlayPopup =
      UiNodeSnapshot(
        className = "android.widget.FrameLayout",
        isClickable = true,
        bounds = Rect(40, 120, 1040, 1480), // whole popup overlay card blocks background taps
        children =
          listOf(
            UiNodeSnapshot(text = "Bike • Cash"),
            UiNodeSnapshot(text = "₹107"),
            UiNodeSnapshot(text = "/ ₹10/km"),
            UiNodeSnapshot(text = "inc. ₹10 Add-on"),
            UiNodeSnapshot(text = "1.8 km · 9 min"),
            UiNodeSnapshot(text = "Bhowanipore, Institute of Post Graduate Medical Education"),
            UiNodeSnapshot(text = "10.2 km · 35 mins"),
            UiNodeSnapshot(text = "Santoshpur, Kankhuli"),
            UiNodeSnapshot(text = "Near Bidhangarh Kali Mandir"),
            UiNodeSnapshot(
              text = "ACCEPT",
              className = "android.widget.TextView",
              isClickable = false,
              bounds = Rect(320, 1260, 940, 1380),
            ),
            UiNodeSnapshot(
              text = "View >",
              className = "android.widget.TextView",
              isClickable = true,
              bounds = Rect(720, 1410, 960, 1470),
            ),
          ),
      )

    val offer = handler.detectOffer(olaOverlayPopup)
    assertNotNull(offer)
    assertEquals(PlatformType.OLA_DRIVER, offer!!.platform)
    assertEquals(107.0, offer.fareInr, 0.01)
    assertEquals(1.8, offer.pickupDistanceKm ?: 0.0, 0.01)
    assertEquals(10.2, offer.tripDistanceKm ?: 0.0, 0.01)
    assertEquals("Bike", offer.bookingType)

    val action = handler.findAcceptAction(olaOverlayPopup)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals(Rect(320, 1260, 940, 1380), (action as AcceptActionTarget.ClickNode).bounds)
  }

  @Test
  fun `uber handler parses saver floating overlay popup with confirm button and passes default filter`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)

    val uberOverlayPopup =
      UiNodeSnapshot(
        className = "android.widget.FrameLayout",
        isClickable = true,
        bounds = Rect(40, 1000, 1040, 2060),
        children =
          listOf(
            UiNodeSnapshot(text = "Saver ~ 0% commission"),
            UiNodeSnapshot(text = "₹87.29"),
            UiNodeSnapshot(text = "Cash payment"),
            UiNodeSnapshot(text = "4.77"),
            UiNodeSnapshot(text = "2 min (0.2 km)"),
            UiNodeSnapshot(text = "Middleton Row, Opp Petercat hotel, Park Street area, Kolkata, 700071"),
            UiNodeSnapshot(text = "24 mins (9.6 km)"),
            UiNodeSnapshot(text = "243 GT Road, N, Liluah, Howrah, 711204"),
            UiNodeSnapshot(
              text = "Confirm",
              className = "android.widget.Button",
              isClickable = true,
              bounds = Rect(90, 1850, 990, 1980),
            ),
          ),
      )

    val offer = handler.detectOffer(uberOverlayPopup)
    assertNotNull(offer)
    assertEquals(PlatformType.UBER_DRIVER, offer!!.platform)
    assertEquals(87.29, offer.fareInr, 0.01)
    assertEquals(0.2, offer.pickupDistanceKm ?: 0.0, 0.01)
    assertEquals(9.6, offer.tripDistanceKm ?: 0.0, 0.01)
    assertEquals("Saver", offer.bookingType)

    val action = handler.findAcceptAction(uberOverlayPopup)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals(Rect(90, 1850, 990, 1980), (action as AcceptActionTarget.ClickNode).bounds)

    val eval =
      com.example.engine.RideFilterEngine().evaluate(
        offer = offer,
        config = com.example.model.RideFilterConfig(),
        stats = com.example.model.DailyStats(dateKey = "2026-12-04"),
      )
    assertTrue(eval.matched)
  }

  @Test
  fun `skips invisible ghost Confirm button and avoids misclassifying trip km as pickup km`() {
    val handler = PlatformHandlerRegistry.forPlatform(PlatformType.UBER_DRIVER)
    val tree =
      UiNodeSnapshot(
        children =
          listOf(
            UiNodeSnapshot(text = "Saver"),
            UiNodeSnapshot(text = "₹95"),
            UiNodeSnapshot(text = "2 mins away"),
            UiNodeSnapshot(text = "24 mins (9.6 km)"),
            UiNodeSnapshot(
              text = "Confirm",
              className = "android.widget.Button",
              isClickable = true,
              isVisibleToUser = false,
              bounds = Rect(0, 0, 100, 100),
            ),
            UiNodeSnapshot(
              text = "Confirm",
              className = "android.widget.Button",
              isClickable = true,
              isVisibleToUser = true,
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

    val action = handler.findAcceptAction(tree)
    assertTrue(action is AcceptActionTarget.ClickNode)
    assertEquals(Rect(90, 1850, 990, 1980), (action as AcceptActionTarget.ClickNode).bounds)
  }
}
