package com.example

import com.example.ai.AppControlSnapshot
import com.example.ai.GeminiApiControlRepository
import com.example.model.PlatformType
import com.example.voice.RkVoiceAction
import com.example.voice.RkVoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RkVoiceCommandParserTest {

  private val sampleSnapshot =
    AppControlSnapshot(
      masterEnabled = true,
      enabledPlatforms = setOf(PlatformType.UBER_DRIVER, PlatformType.PORTER_PARTNER),
      minFareInr = 120.0,
      maxPickupDistanceKm = 3.5,
      minEarningPerKmInr = 12.0,
      dailyEarningTargetInr = 1500.0,
      tripLockEnabled = true,
      routeTrackingEnabled = true,
      todayEarnedInr = 950.0,
      todayAcceptedCount = 6,
      todayDistanceKm = 42.4,
    )

  @Test
  fun `ignores speech without wake word unless follow up window is active`() {
    assertNull(RkVoiceCommandParser.parse("Uber on kor", awaitingFollowUp = false))

    val followUp = RkVoiceCommandParser.parse("Uber on kor", awaitingFollowUp = true)
    assertNotNull(followUp)
    assertEquals(RkVoiceAction.SetUber(true), followUp?.action)
  }

  @Test
  fun `recognizes RK wake word variants and greetings`() {
    val plain = RkVoiceCommandParser.parse("RK")
    assertEquals(RkVoiceAction.WakeGreeting, plain?.action)

    val dotted = RkVoiceCommandParser.parse("Hey R.K.")
    assertEquals(RkVoiceAction.WakeGreeting, dotted?.action)

    val phonetic = RkVoiceCommandParser.parse("Arke suno")
    assertEquals(RkVoiceAction.WakeGreeting, phonetic?.action)

    val bengali = RkVoiceCommandParser.parse("আর কে শোনো")
    assertNotNull(bengali)

    val hindi = RkVoiceCommandParser.parse("आर के सुनो")
    assertEquals(RkVoiceAction.WakeGreeting, hindi?.action)
  }

  @Test
  fun `parses uber porter master gps unlock and off commands cleanly`() {
    assertEquals(
      RkVoiceAction.SetUber(true),
      RkVoiceCommandParser.parse("RK Uber on kor")?.action,
    )
    assertEquals(
      RkVoiceAction.SetUber(false),
      RkVoiceCommandParser.parse("RK Uber bondho kor")?.action,
    )
    assertEquals(
      RkVoiceAction.SetPorter(true),
      RkVoiceCommandParser.parse("Hey R K Porter start koro")?.action,
    )
    assertEquals(
      RkVoiceAction.SetPorter(false),
      RkVoiceCommandParser.parse("RK Porter off")?.action,
    )
    assertEquals(
      RkVoiceAction.SetRapido(true),
      RkVoiceCommandParser.parse("RK Rapido on kor")?.action,
    )
    assertEquals(
      RkVoiceAction.SetYatriSathi(false),
      RkVoiceCommandParser.parse("RK Yatri Sathi off karo")?.action,
    )
    assertEquals(
      RkVoiceAction.SetOla(true),
      RkVoiceCommandParser.parse("RK Ola on kor")?.action,
    )
    assertEquals(
      RkVoiceAction.SetOla(false),
      RkVoiceCommandParser.parse("RK Ola bondho kor")?.action,
    )
    assertEquals(
      RkVoiceAction.SetGpsTracking(false),
      RkVoiceCommandParser.parse("RK GPS tracking off koro")?.action,
    )
    assertEquals(
      RkVoiceAction.SetMaster(false),
      RkVoiceCommandParser.parse("RK bondho koro")?.action,
    )
    assertEquals(
      RkVoiceAction.UnlockTrip,
      RkVoiceCommandParser.parse("RK trip finish unlock")?.action,
    )
    assertEquals(
      RkVoiceAction.TurnVoiceOff,
      RkVoiceCommandParser.parse("RK voice bondho kor")?.action,
    )
  }

  @Test
  fun `parses km earning status summaries and routes open ended talk to Gemini`() {
    assertEquals(
      RkVoiceAction.ReadDistanceSummary,
      RkVoiceCommandParser.parse("RK aaj kitna chala")?.action,
    )
    assertEquals(
      RkVoiceAction.ReadEarningsSummary,
      RkVoiceCommandParser.parse("RK aaj koto taka")?.action,
    )
    assertEquals(
      RkVoiceAction.ReadFullStatus,
      RkVoiceCommandParser.parse("RK status bolo")?.action,
    )
    val general = RkVoiceCommandParser.parse("RK aajker target 2000 kore de")
    assertEquals(RkVoiceAction.GeneralQuery("aajker target 2000 kore de"), general?.action)

    val conversation = RkVoiceCommandParser.parse("RK aaj mere saath baat karo aur ek joke sunao")
    assertEquals(
      RkVoiceAction.GeneralQuery("aaj mere saath baat karo aur ek joke sunao"),
      conversation?.action,
    )
  }

  @Test
  fun `builds natural spoken replies and checks API key config guard`() {
    val kmReply = RkVoiceCommandParser.buildSpokenReply(RkVoiceAction.ReadDistanceSummary, sampleSnapshot)
    assertTrue(kmReply.contains("42.4 kilometer"))

    val gpsDeniedReply =
      RkVoiceCommandParser.buildSpokenReply(
        RkVoiceAction.SetGpsTracking(true),
        sampleSnapshot,
        locationGranted = false,
      )
    assertTrue(gpsDeniedReply.contains("Location permission"))

    assertFalse(GeminiApiControlRepository("MY_GEMINI_API_KEY").isConfigured())
    assertFalse(GeminiApiControlRepository("").isConfigured())
    assertTrue(GeminiApiControlRepository("test-key-value").isConfigured())
  }
}
