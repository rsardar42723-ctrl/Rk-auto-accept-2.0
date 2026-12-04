package com.example.voice

import com.example.ai.AppControlSnapshot
import java.util.Locale

sealed interface RkVoiceAction {
  data object WakeGreeting : RkVoiceAction
  data class SetMaster(val enabled: Boolean) : RkVoiceAction
  data class SetUber(val enabled: Boolean) : RkVoiceAction
  data class SetPorter(val enabled: Boolean) : RkVoiceAction
  data class SetRapido(val enabled: Boolean) : RkVoiceAction
  data class SetYatriSathi(val enabled: Boolean) : RkVoiceAction
  data class SetOla(val enabled: Boolean) : RkVoiceAction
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
      """(?<![\p{L}\p{N}\p{M}])(?:(?:hey|ok|hello|hi|oye|sun|suno|listen|bolo|bol)\s+)?(?:r\s*\.?\s*k|rk|arke|ar\s+k|আর\s*কে|आर\s*के)(?![\p{L}\p{N}\p{M}])[,.:!?]*""",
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

    val wordCount = stripped.split(Regex("\\s+")).filter { it.isNotBlank() }.size
    val turnOn = hasOnVerb(lower)
    val turnOff = hasOffVerb(lower)

    val action =
      when {
        hasAny(
          lower,
          listOf(
            "voice off",
            "mic off",
            "chup",
            "silent",
            "kotha bondho",
            "voice bondho",
            "voice bandho",
            "stop listening",
            "awaz band",
          ),
        ) -> RkVoiceAction.TurnVoiceOff

        hasAny(lower, listOf("uber", "उबर")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetUber(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("porter", "पोर्टर")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetPorter(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("rapido", "रैपिडो", "র‍্যাপিডো", "রেপিডো")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetRapido(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("yatri", "yatri sathi", "sathi", "यात्री", "যাত্রী")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetYatriSathi(enabled = turnOn && !turnOff)

        olaRegex.containsMatchIn(lower) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetOla(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("gps", "tracking", "location", "route")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetGpsTracking(enabled = turnOn && !turnOff)

        hasAny(lower, listOf("trip finish", "trip shesh", "trip end", "trip khatam", "unlock", "resume trip")) &&
          wordCount <= 6 -> RkVoiceAction.UnlockTrip

        hasAny(lower, listOf("master", "auto accept", "automation")) && (turnOn || turnOff) && wordCount <= 6 ->
          RkVoiceAction.SetMaster(enabled = turnOn && !turnOff)

        wordCount <= 5 && hasAny(lower, listOf("km", "kilometer", "kilometre", "distance", "chola", "kitna chala")) ->
          RkVoiceAction.ReadDistanceSummary

        wordCount <= 5 && hasAny(lower, listOf("taka", "earning", "income", "vara", "bhara", "kamaya", "kamai")) ->
          RkVoiceAction.ReadEarningsSummary

        wordCount <= 4 && hasAny(lower, listOf("status", "report", "summary", "ki obostha", "kya haal")) ->
          RkVoiceAction.ReadFullStatus

        wordCount <= 3 && turnOn && !turnOff ->
          RkVoiceAction.SetMaster(enabled = true)

        wordCount <= 3 && turnOff && !turnOn ->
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
        "Haan bolo, main RK sun raha hoon. Kuch bhi poochho ya Uber, Porter, GPS control bolo."
      is RkVoiceAction.SetMaster ->
        if (action.enabled) "Master auto accept ON kar diya hai."
        else "Master auto accept OFF kar diya hai."
      is RkVoiceAction.SetUber ->
        if (action.enabled) "Uber Driver auto accept ON kar diya hai."
        else "Uber Driver OFF kar diya hai."
      is RkVoiceAction.SetPorter ->
        if (action.enabled) "Porter Partner auto accept ON kar diya hai."
        else "Porter Partner OFF kar diya hai."
      is RkVoiceAction.SetRapido ->
        if (action.enabled) "Rapido Captain auto accept ON kar diya hai."
        else "Rapido Captain OFF kar diya hai."
      is RkVoiceAction.SetYatriSathi ->
        if (action.enabled) "Yatri Sathi auto accept ON kar diya hai."
        else "Yatri Sathi OFF kar diya hai."
      is RkVoiceAction.SetOla ->
        if (action.enabled) "Ola Driver auto accept ON kar diya hai."
        else "Ola Driver OFF kar diya hai."
      is RkVoiceAction.SetGpsTracking ->
        when {
          !action.enabled -> "GPS route tracking OFF kar diya hai."
          !locationGranted -> "GPS chalu karne ke liye pehle Location permission allow karo."
          else -> "All day GPS route tracking ON kar diya hai."
        }
      RkVoiceAction.UnlockTrip ->
        "Trip lock unlock kar diya hai. Ab dobara naye rides accept honge."
      RkVoiceAction.ReadDistanceSummary -> {
        val km = String.format(Locale.US, "%.1f", snapshot.todayDistanceKm)
        "Aaj total $km kilometer chala hai."
      }
      RkVoiceAction.ReadEarningsSummary -> {
        val rs = snapshot.todayEarnedInr.toInt()
        "Aaj ${snapshot.todayAcceptedCount} ride accept hui hai, total kamai $rs rupaye hai."
      }
      RkVoiceAction.ReadFullStatus -> {
        val km = String.format(Locale.US, "%.1f", snapshot.todayDistanceKm)
        val rs = snapshot.todayEarnedInr.toInt()
        val masterText = if (snapshot.masterEnabled) "ON" else "OFF"
        "Master $masterText hai. Aaj ${snapshot.todayAcceptedCount} ride, $rs rupaye aur $km kilometer hua hai."
      }
      RkVoiceAction.TurnVoiceOff ->
        "Thik hai, RK voice OFF kar raha hoon."
      is RkVoiceAction.GeneralQuery ->
        "Thik hai, RK dekh raha hai."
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
    setOf(
      "bolo",
      "suno",
      "shuno",
      "listen",
      "kothay",
      "acho",
      "bhai",
      "boss",
      "hi",
      "hello",
      "ji",
      "haan",
      "सुनो",
      "बोलो",
      "हाँ",
      "শোনো",
      "বলো",
    )

  private val onRegex =
    Regex("""\b(?:on|start|chalu|chalao|enable|activate|open|karo|shuru)\b""", RegexOption.IGNORE_CASE)
  private val offRegex =
    Regex("""\b(?:off|stop|band|bandh|bandho|bondho|disable|close|thama)\b""", RegexOption.IGNORE_CASE)
  private val olaRegex =
    Regex("""(?<![\p{L}\p{N}\p{M}])(?:ola|ओला|ওলা)(?![\p{L}\p{N}\p{M}])""", RegexOption.IGNORE_CASE)

  private val ON_VERBS = listOf("chalao", "chalu", "शुरू", "चालू")
  private val OFF_VERBS = listOf("bondho", "bandho", "thama", "बंद")
}
