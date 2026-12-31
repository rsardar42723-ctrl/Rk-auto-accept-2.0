package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.RouteRepository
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
        platform = PlatformType.RAPIDO_CAPTAIN,
        fareInr = 120.0,
        pickupDistanceKm = 2.0,
        tripDistanceKm = 8.0,
        bookingType = "Bike",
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

    val timeOnlyYatriOffer =
      RideOffer(
        platform = PlatformType.YATRI_SATHI,
        fareInr = 160.0,
        pickupDistanceKm = 1.4,
        tripDistanceKm = null,
        bookingType = "AC Cab",
        rawSummary = "4 mins (1.4 km) away | 18 mins",
      )
    assertTrue(filterEngine.evaluate(timeOnlyYatriOffer, config, stats).matched)
  }

  @Test
  fun `duplicate guard blocks repeat offers within cooldown`() {
    var fakeClock = 1000L
    val guard = DuplicateOfferGuard(cooldownMs = 15_000L, clockMs = { fakeClock })
    val offer =
      RideOffer(
        platform = PlatformType.YATRI_SATHI,
        fareInr = 210.0,
        pickupDistanceKm = 1.5,
        tripDistanceKm = 12.0,
        bookingType = "AC Cab",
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
        enabledPlatforms = setOf(PlatformType.YATRI_SATHI, PlatformType.PORTER_PARTNER),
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

    repo.lockActiveTrip(PlatformType.YATRI_SATHI, 220.0)
    assertTrue(repo.isTripLockBlockingOffers())
    assertEquals(AutomationStatus.TRIP_LOCKED, repo.automationStatus.value)
    assertEquals(PlatformType.YATRI_SATHI, repo.tripLockState.value.platform)

    repo.unlockActiveTrip()
    assertFalse(repo.isTripLockBlockingOffers())
    assertEquals(AutomationStatus.ACTIVE_MONITORING, repo.automationStatus.value)
  }

  @Test
  fun `route repository tracks daily distance, filters GPS jitter, toggles cleanly, and resets on new day`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var day = "2026-12-03"
    val routeRepo = RouteRepository(context, dateProvider = { day })
    routeRepo.resetTodayRoute()
    routeRepo.setTrackingEnabled(true)
    assertTrue(routeRepo.routeState.value.trackingEnabled)

    // Initial anchor in Kolkata
    assertTrue(routeRepo.recordLocationSample(22.5726, 88.3639, 10f, 5.0f, timestampMs = 1_000L))
    // Inaccurate fix (>45m) must be ignored
    assertFalse(routeRepo.recordLocationSample(22.5800, 88.3700, 95f, 2.0f, timestampMs = 6_000L))
    // Tiny GPS drift (<10m) must be ignored
    assertFalse(routeRepo.recordLocationSample(22.57262, 88.36392, 8f, 0.2f, timestampMs = 11_000L))
    // Valid ~1.11km move north (~0.01 deg latitude)
    assertTrue(routeRepo.recordLocationSample(22.5826, 88.3639, 8f, 8.0f, timestampMs = 130_000L))

    val stateAfterMove = routeRepo.routeState.value
    assertEquals(2, stateAfterMove.points.size)
    assertTrue(stateAfterMove.totalDistanceKm in 1.05..1.18)

    // Can toggle OFF anytime while keeping today's recorded km intact
    routeRepo.setTrackingEnabled(false)
    assertFalse(routeRepo.routeState.value.trackingEnabled)
    assertTrue(routeRepo.routeState.value.totalDistanceKm > 1.0)

    // Resets automatically when a new day starts (zero history carryover)
    day = "2026-12-04"
    val nextDayRepo = RouteRepository(context, dateProvider = { day })
    assertEquals(0.0, nextDayRepo.routeState.value.totalDistanceKm, 0.001)
    assertTrue(nextDayRepo.routeState.value.points.isEmpty())
  }

  @Test
  fun `duplicate guard releases cooldown when dispatch is skipped`() {
    var fakeClock = 1000L
    val guard = DuplicateOfferGuard(cooldownMs = 15_000L, clockMs = { fakeClock })
    val offer =
      RideOffer(
        platform = PlatformType.RAPIDO_CAPTAIN,
        fareInr = 140.0,
        pickupDistanceKm = 1.2,
        tripDistanceKm = 7.0,
        bookingType = "Bike",
        rawSummary = "Rapido test",
      )

    assertTrue(guard.tryAcquire(offer))
    guard.releaseCooldown(offer)
    fakeClock += 100L
    assertTrue(guard.tryAcquire(offer))
  }

  @Test
  fun `upgrading from legacy platform prefs keeps valid platforms and drops removed ones cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .clear()
      .putStringSet("enabled_platforms", setOf(PlatformType.PORTER_PARTNER.name, "UBER_DRIVER", "OLA_DRIVER"))
      .putBoolean("trip_lock_active", true)
      .putString("trip_lock_platform", "UBER_DRIVER")
      .commit()

    val upgradedRepo = SettingsRepository(context)
    val enabled = upgradedRepo.filterConfig.value.enabledPlatforms
    assertEquals(4, enabled.size)
    assertTrue(PlatformType.PORTER_PARTNER in enabled)
    assertTrue(PlatformType.RAPIDO_CAPTAIN in enabled)
    assertTrue(PlatformType.OLA_DRIVER in enabled)
    assertTrue(PlatformType.YATRI_SATHI in enabled)
    assertFalse(upgradedRepo.isTripLockBlockingOffers())
  }
}
