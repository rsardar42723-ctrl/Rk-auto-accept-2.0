package com.example.voice

import com.example.ai.AppControlSnapshot
import java.util.Locale

sealed interface RkVoiceAction {
  data object WakeGreeting : RkVoiceAction
  data class SetMaster(val enabled: Boolean) : RkVoiceAction
  data class SetUber(val enabled: Boolean) : RkVoiceAction
  data class SetPorter(val enabled: Boolean) : RkVoiceAction
  data class SetGpsTracking(val enabled: Boolean) : RkVoiceAction
  data object UnlockTrip : RkVoiceAction
  data object ReadDistanceSummary : RkVoiceAction
  data object ReadEarningsSummary : RkVoiceAction
  data object ReadFullStatus : RkVoiceAction
  data object TurnVoiceOff : RkVoiceAction
  data class GeneralQuery(val rawCommand: String) : RkVoiceAction
}

data class ParsedVoiceIntent(
  val wakeWordDetected: Boolean,
  val action: RkVoiceAction,
  val cleanedCommand: String,
)

object RkVoiceCommandParser {
  private val wakeRegex =
    Regex(
      """(?<![\p{L}\p{N}])(?:(?:hey|ok|hello|hi|oye|sun|suno|listen)\s+)?(?:r\s*\.?\s*k|rk|arke|ar\s+k|আর\s*কে)(?![\p{L}\p{N}])[,.:!?]*""",
      RegexOption.IGNORE_CASE,
    )

  fun parse(
    spokenText: String,
    awaitingFollowUp: Boolean = false,
  ): ParsedVoiceIntent? {
    val normalized = spokenText.trim()
    if (normalized.isEmpty()) return null

    val hasWakeWord = wakeRegex.containsMatchIn(normalized)
    if (!hasWakeWord && !awaitingFollowUp) {
      return null
    }

    val stripped =
      if (hasWakeWord) {
        wakeRegex.replace(normalized, " ").replace(Regex("\\s+"), " ").trim()
      } else {
        normalized
      }

    val lower = stripped.lowercase(Locale.US)
    if (lower.isEmpty() || lower in GREETING_ONLY_FILLERS) {
      return ParsedVoiceIntent(
        wakeWordDetected = true,
        action = RkVoiceAction.WakeGreeting,
        cleanedCommand = stripped,
      )
    }

    val turnOn = hasOnVerb(lower)
    val turnOff = hasOffVerb(lower)

    val action =
      when {
        hasAny(lower, listOf("voice off", "mic off", "chup", "silent", "kotha bondho", "voice bondho", "voice bandho", "stop listening")) ->
          RkVoiceAction.TurnVoiceOff

        hasAny(lower, listOf("uber")) && (turnOn || turnOff) ->
          RkVoiceAction.SetUber(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("porter")) && (turnOn || turnOff) ->
          RkVoiceAction.SetPorter(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("gps", "tracking", "location", "map", "route")) && (turnOn || turnOff) ->
          RkVoiceAction.SetGpsTracking(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("trip finish", "trip shesh", "trip end", "unlock", "resume trip")) ->
          RkVoiceAction.UnlockTrip

        hasAny(lower, listOf("master", "auto accept", "automation")) && (turnOn || turnOff) ->
          RkVoiceAction.SetMaster(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("km", "kilometer", "kilometre", "distance", "chola", "map", "route")) ->
          RkVoiceAction.ReadDistanceSummary

        hasAny(lower, listOf("taka", "earning", "income", "vara", "bhara", "ride", "accepted")) ->
          RkVoiceAction.ReadEarningsSummary

        hasAny(lower, listOf("status", "report", "summary", "ki obostha", "details")) ->
          RkVoiceAction.ReadFullStatus

        turnOn && !turnOff ->
          RkVoiceAction.SetMaster(enabled = true)

        turnOff && !turnOn ->
          RkVoiceAction.SetMaster(enabled = false)

        else -> RkVoiceAction.GeneralQuery(stripped)
      }

    return ParsedVoiceIntent(
      wakeWordDetected = hasWakeWord,
      action = action,
      cleanedCommand = stripped,
    )
  }

  fun buildSpokenReply(
    action: RkVoiceAction,
    snapshot: AppControlSnapshot,
    locationGranted: Boolean = true,
  ): String {
    return when (action) {
      RkVoiceAction.WakeGreeting ->
        "Haan bolo, ami RK shunchi. Uber, Porter, GPS ba aajker hisab niye bolo."
      is RkVoiceAction.SetMaster ->
        if (action.enabled) "Master auto accept ON kore diyechi."
        else "Master auto accept OFF kore diyechi."
      is RkVoiceAction.SetUber ->
        if (action.enabled) "Uber Driver auto accept ON kore diyechi."
        else "Uber Driver OFF kore diyechi."
      is RkVoiceAction.SetPorter ->
        if (action.enabled) "Porter Partner auto accept ON kore diyechi."
        else "Porter Partner OFF kore diyechi."
      is RkVoiceAction.SetGpsTracking ->
        when {
          !action.enabled -> "GPS route tracking OFF kore diyechi."
          !locationGranted -> "GPS chalu korte age Location permission allow koro."
          else -> "All day GPS route tracking ON kore diyechi."
        }
      RkVoiceAction.UnlockTrip ->
        "Trip lock unlock kore diyechi. Ekhon abar notun vara accept korbe."
      RkVoiceAction.ReadDistanceSummary -> {
        val km = String.format(Locale.US, "%.1f", snapshot.todayDistanceKm)
        "Aaj total $km kilometer chola hoyeche."
      }
      RkVoiceAction.ReadEarningsSummary -> {
        val rs = snapshot.todayEarnedInr.toInt()
        "Aaj ${snapshot.todayAcceptedCount} ta ride accept hoyeche, total earning $rs taka."
      }
      RkVoiceAction.ReadFullStatus -> {
        val km = String.format(Locale.US, "%.1f", snapshot.todayDistanceKm)
        val rs = snapshot.todayEarnedInr.toInt()
        val masterText = if (snapshot.masterEnabled) "ON" else "OFF"
        "Master $masterText ache. Aaj ${snapshot.todayAcceptedCount} ta ride, $rs taka, ar $km kilometer chola hoyeche."
      }
      RkVoiceAction.TurnVoiceOff ->
        "Thik ache, RK voice OFF korchi."
      is RkVoiceAction.GeneralQuery ->
        "Thik ache, RK check korche."
    }
  }

  private fun hasAny(text: String, keywords: List<String>): Boolean {
    return keywords.any { kw -> text.contains(kw) }
  }

  private fun hasOnVerb(text: String): Boolean {
    return onRegex.containsMatchIn(text) || hasAny(text, ON_VERBS)
  }

  private fun hasOffVerb(text: String): Boolean {
    return offRegex.containsMatchIn(text) || hasAny(text, OFF_VERBS)
  }

  private val GREETING_ONLY_FILLERS =
    setOf("bolo", "suno", "shuno", "listen", "kothay", "acho", "bhai", "boss", "hi", "hello", "ji")

  private val onRegex = Regex("""\b(?:on|start|chalu|chalao|enable|activate|open)\b""", RegexOption.IGNORE_CASE)
  private val offRegex = Regex("""\b(?:off|stop|bandho|bondho|disable|close|thama)\b""", RegexOption.IGNORE_CASE)

  private val ON_VERBS = listOf("chalao", "chalu")
  private val OFF_VERBS = listOf("bondho", "bandho", "thama")
}
