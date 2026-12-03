package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsRepository
import com.example.engine.DuplicateOfferGuard
import com.example.engine.RideFilterEngine
import com.example.model.AutomationStatus
import com.example.model.DailyStats
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.model.RideOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FilterAndRepositoryTest {

  private val filterEngine = RideFilterEngine()

  @Test
  fun `filter engine accepts matching offer and rejects violations`() {
    val config = RideFilterConfig()
    val stats = DailyStats(dateKey = "2026-12-03")

    val validOffer =
      RideOffer(
        platform = PlatformType.UBER_DRIVER,
        fareInr = 120.0,
        pickupDistanceKm = 2.0,
        tripDistanceKm = 8.0,
        bookingType = "UberGo",
        rawSummary = "Valid",
      )
    val pass = filterEngine.evaluate(validOffer, config, stats)
    assertTrue(pass.matched)
    assertEquals(15.0, pass.earningPerKm ?: 0.0, 0.01)

    val lowFare = validOffer.copy(fareInr = 40.0)
    assertFalse(filterEngine.evaluate(lowFare, config, stats).matched)

    val farPickup = validOffer.copy(pickupDistanceKm = 6.2)
    assertFalse(filterEngine.evaluate(farPickup, config, stats).matched)

    val longTrip = validOffer.copy(fareInr = 350.0, tripDistanceKm = 32.0)
    assertFalse(filterEngine.evaluate(longTrip, config, stats).matched)

    val lowRatePerKm = validOffer.copy(fareInr = 90.0, tripDistanceKm = 12.0)
    assertFalse(filterEngine.evaluate(lowRatePerKm, config, stats).matched)

    val disabledPlatformConfig = config.copy(enabledPlatforms = setOf(PlatformType.PORTER_PARTNER))
    assertFalse(filterEngine.evaluate(validOffer, disabledPlatformConfig, stats).matched)

    val timeOnlyUberOffer =
      RideOffer(
        platform = PlatformType.UBER_DRIVER,
        fareInr = 160.0,
        pickupDistanceKm = 1.4,
        tripDistanceKm = null,
        bookingType = "UberGo",
        rawSummary = "4 mins (1.4 km) away | 18 mins",
      )
    assertTrue(filterEngine.evaluate(timeOnlyUberOffer, config, stats).matched)
  }

  @Test
  fun `duplicate guard blocks repeat offers within cooldown`() {
    var fakeClock = 1000L
    val guard = DuplicateOfferGuard(cooldownMs = 15_000L, clockMs = { fakeClock })
    val offer =
      RideOffer(
        platform = PlatformType.UBER_DRIVER,
        fareInr = 210.0,
        pickupDistanceKm = 1.5,
        tripDistanceKm = 12.0,
        bookingType = "UberGo",
        rawSummary = "Test",
      )

    assertTrue(guard.tryAcquire(offer))
    assertFalse(guard.tryAcquire(offer))
    guard.releaseInFlight(offer)

    fakeClock += 5_000L
    assertFalse(guard.tryAcquire(offer))

    fakeClock += 12_000L
    assertTrue(guard.tryAcquire(offer))
  }

  @Test
  fun `settings repository persists filter changes and resets stats on new day`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var day = "2026-12-03"
    val repo1 = SettingsRepository(context, dateProvider = { day })
    val custom =
      RideFilterConfig(
        minFareInr = 80.0,
        maxPickupDistanceKm = 3.5,
        minEarningPerKmInr = 14.0,
        maxTripDistanceKm = 22.0,
        dailyEarningTargetInr = 1500.0,
        acceptDelayMs = 900L,
        soundAlertEnabled = false,
        stopOnDailyTarget = true,
        tripCompletionLockEnabled = true,
        enabledPlatforms = setOf(PlatformType.UBER_DRIVER, PlatformType.PORTER_PARTNER),
      )
    repo1.saveFilterConfig(custom)
    repo1.recordAcceptedRide(180.0)

    val repo2 = SettingsRepository(context, dateProvider = { day })
    assertEquals(80.0, repo2.filterConfig.value.minFareInr, 0.01)
    assertEquals(1500.0, repo2.filterConfig.value.dailyEarningTargetInr, 0.01)
    assertEquals(1, repo2.dailyStats.value.acceptedCount)
    assertEquals(180.0, repo2.dailyStats.value.earnedInr, 0.01)

    day = "2026-12-04"
    val repoNextDay = SettingsRepository(context, dateProvider = { day })
    assertEquals(0, repoNextDay.dailyStats.value.acceptedCount)
    assertEquals(0.0, repoNextDay.dailyStats.value.earnedInr, 0.01)
  }

  @Test
  fun `trip completion lock pauses after one accept until unlocked`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = SettingsRepository(context)
    repo.setMasterEnabled(true)
    repo.setTripCompletionLockEnabled(true)
    assertFalse(repo.isTripLockBlockingOffers())

    repo.lockActiveTrip(PlatformType.UBER_DRIVER, 220.0)
    assertTrue(repo.isTripLockBlockingOffers())
    assertEquals(AutomationStatus.TRIP_LOCKED, repo.automationStatus.value)
    assertEquals(PlatformType.UBER_DRIVER, repo.tripLockState.value.platform)

    repo.unlockActiveTrip()
    assertFalse(repo.isTripLockBlockingOffers())
    assertEquals(AutomationStatus.ACTIVE_MONITORING, repo.automationStatus.value)
  }
}
