package com.example.platform

import android.graphics.Rect
import com.example.model.AcceptActionTarget
import com.example.model.UiNodeSnapshot
import java.util.Locale

internal object PlatformParsingUtils {
  private val fareRegex =
    Regex("""(?:₹|rs\.?|inr)\s*(\d+(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)
  private val kmRegex =
    Regex("""(\d+(?:\.\d{1,2})?)\s*km\b""", RegexOption.IGNORE_CASE)
  private val meterRegex =
    Regex("""(\d+(?:\.\d{1,2})?)\s*m\b""", RegexOption.IGNORE_CASE)

  fun extractFareInr(lines: List<String>): Double? {
    val candidates = mutableListOf<Double>()
    for (line in lines) {
      val lower = line.lowercase(Locale.US)
      // Avoid confusing per-km rate strings like "₹12/km" with total offer fare
      if (lower.contains("/km") || lower.contains("per km")) continue
      fareRegex.findAll(line).forEach { match ->
        val raw = match.groupValues[1].replace(",", "")
        raw.toDoubleOrNull()?.let { value ->
          if (value > 0.0) candidates.add(value)
        }
      }
    }
    return candidates.maxOrNull()
  }

  fun extractDistanceKmFromText(text: String): Double? {
    kmRegex.find(text)?.let { match ->
      return match.groupValues[1].toDoubleOrNull()
    }
    meterRegex.find(text)?.let { match ->
      val meters = match.groupValues[1].toDoubleOrNull() ?: return null
      return meters / 1000.0
    }
    return null
  }

  fun extractAllDistancesKm(lines: List<String>): List<Double> {
    val found = mutableListOf<Double>()
    for (line in lines) {
      kmRegex.findAll(line).forEach { match ->
        match.groupValues[1].toDoubleOrNull()?.let { found.add(it) }
      }
      if (!kmRegex.containsMatchIn(line)) {
        meterRegex.findAll(line).forEach { match ->
          match.groupValues[1].toDoubleOrNull()?.let { found.add(it / 1000.0) }
        }
      }
    }
    return found
  }

  fun extractPickupAndTripDistances(lines: List<String>): Pair<Double?, Double?> {
    var pickupKm: Double? = null
    var tripKm: Double? = null

    for (line in lines) {
      val lower = line.lowercase(Locale.US)
      val dist = extractDistanceKmFromText(line) ?: continue
      when {
        lower.contains("pickup") ||
          lower.contains("away") ||
          lower.contains("from you") ||
          lower.contains("to reach") -> {
          if (pickupKm == null) pickupKm = dist
        }
        lower.contains("trip") ||
          lower.contains("drop") ||
          lower.contains("delivery") ||
          lower.contains("ride") ||
          lower.contains("est.") ||
          lower.contains("distance") -> {
          if (tripKm == null) tripKm = dist
        }
      }
    }

    if (pickupKm == null || tripKm == null) {
      val allDistances = extractAllDistancesKm(lines)
      if (pickupKm == null && allDistances.isNotEmpty()) {
        pickupKm = allDistances.first()
      }
      if (tripKm == null && allDistances.size >= 2) {
        tripKm = allDistances[1]
      }
    }
    return pickupKm to tripKm
  }

  fun detectBookingType(lines: List<String>, candidates: List<String>, fallback: String): String {
    for (line in lines) {
      for (keyword in candidates) {
        if (line.contains(keyword, ignoreCase = true)) {
          return keyword
        }
      }
    }
    return fallback
  }

  fun findClickableOrSliderAction(
    root: UiNodeSnapshot,
    buttonLabels: List<String>,
    sliderLabels: List<String>,
    matchLabels: List<String> = emptyList(),
  ): AcceptActionTarget? {
    val nodes = root.allNodes()

    // 1. Check Match buttons (e.g. Uber Trip Radar)
    for (node in nodes) {
      val label = nodeLabel(node) ?: continue
      if (matchLabels.any { label.equals(it, ignoreCase = true) || label.contains(it, ignoreCase = true) }) {
        if (!node.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Match button \"$label\" is temporarily disabled")
        }
        return AcceptActionTarget.ClickNode(
          bounds = Rect(node.bounds),
          label = label,
          isMatchButton = true,
        )
      }
    }

    // 2. Check Slider controls (SeekBar or slide/swipe text)
    for (node in nodes) {
      val label = nodeLabel(node).orEmpty()
      val isSeekBar = node.className?.contains("SeekBar", ignoreCase = true) == true
      val isSliderText = sliderLabels.any { label.contains(it, ignoreCase = true) }
      if (isSeekBar || isSliderText) {
        if (!node.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Slider \"$label\" is not enabled yet")
        }
        val b = node.bounds
        val width = (b.right - b.left).coerceAtLeast(200)
        val startX = b.left + width * 0.12f
        val endX = b.left + width * 0.88f
        val centerY = if (b.height() > 0) (b.top + b.bottom) / 2f else 1500f
        return AcceptActionTarget.SlideGesture(
          startX = startX,
          startY = centerY,
          endX = endX,
          endY = centerY,
          durationMs = 340L,
          label = label.ifBlank { "Slide to Accept" },
        )
      }
    }

    // 3. Check standard Accept buttons
    for (node in nodes) {
      val label = nodeLabel(node) ?: continue
      val matches = buttonLabels.any { target ->
        label.equals(target, ignoreCase = true) ||
          (label.contains(target, ignoreCase = true) && !label.contains("slide", ignoreCase = true) && !label.contains("swipe", ignoreCase = true))
      }
      if (matches && (node.isClickable || node.className?.contains("Button", ignoreCase = true) == true)) {
        if (!node.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Button \"$label\" is temporarily disabled")
        }
        return AcceptActionTarget.ClickNode(
          bounds = Rect(node.bounds),
          label = label,
          isMatchButton = false,
        )
      }
    }

    return null
  }

  fun containsAnyCue(texts: List<String>, cues: List<String>): String? {
    for (text in texts) {
      for (cue in cues) {
        if (text.contains(cue, ignoreCase = true)) {
          return text
        }
      }
    }
    return null
  }

  private fun nodeLabel(node: UiNodeSnapshot): String? {
    return node.text?.trim()?.takeIf { it.isNotEmpty() }
      ?: node.contentDescription?.trim()?.takeIf { it.isNotEmpty() }
  }
}
