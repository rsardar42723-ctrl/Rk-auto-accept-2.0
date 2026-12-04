package com.example.platform

import android.graphics.Rect
import com.example.model.AcceptActionTarget
import com.example.model.UiNodeSnapshot
import java.util.Locale

internal object PlatformParsingUtils {
  private val fareRegex =
    Regex("""(?:₹|rs\.?|inr)\s*(\d+(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)
  private val trailingFareRegex =
    Regex("""(\d+(?:[.,]\d{1,2})?)\s*(?:₹|rs\.?|inr)\b""", RegexOption.IGNORE_CASE)
  private val perKmSuffixRegex =
    Regex("""^\s*(?:/|per)\s*km\b""", RegexOption.IGNORE_CASE)
  private val kmRegex =
    Regex("""(\d+(?:\.\d{1,2})?)\s*km\b""", RegexOption.IGNORE_CASE)
  private val meterRegex =
    Regex("""(\d+(?:\.\d{1,2})?)\s*m\b""", RegexOption.IGNORE_CASE)

  fun extractFareInr(lines: List<String>): Double? {
    val candidates = mutableListOf<Double>()
    val expanded = expandAdjacentTokens(lines)
    for (line in expanded) {
      fareRegex.findAll(line).forEach { match ->
        val suffix = line.substring(match.range.last + 1)
        if (perKmSuffixRegex.containsMatchIn(suffix)) return@forEach
        val raw = match.groupValues[1].replace(",", "")
        raw.toDoubleOrNull()?.let { value ->
          if (value > 0.0) candidates.add(value)
        }
      }
      trailingFareRegex.findAll(line).forEach { match ->
        val suffix = line.substring(match.range.last + 1)
        if (perKmSuffixRegex.containsMatchIn(suffix)) return@forEach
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
    for (line in expandAdjacentTokens(lines)) {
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

    val segments =
      expandAdjacentTokens(lines).flatMap { line ->
        line.split('|', '•', '\n', ',')
      }

    for (segment in segments) {
      val lower = segment.lowercase(Locale.US)
      val dist = extractDistanceKmFromText(segment) ?: continue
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
    val nodesWithAncestors = root.allNodesWithAncestors()

    // 1. Check Match buttons (e.g. Uber Trip Radar)
    for ((node, ancestors) in nodesWithAncestors) {
      val label = nodeLabel(node) ?: continue
      if (matchLabels.any { label.equals(it, ignoreCase = true) || label.contains(it, ignoreCase = true) }) {
        val clickableAncestor = ancestors.lastOrNull { it.isClickable }
        val effectiveNode = clickableAncestor ?: node
        if (!node.isEnabled || !effectiveNode.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Match button \"$label\" is temporarily disabled")
        }
        val targetBounds =
          if (!effectiveNode.bounds.isEmpty) effectiveNode.bounds else node.bounds
        return AcceptActionTarget.ClickNode(
          bounds = Rect(targetBounds),
          label = label,
          isMatchButton = true,
        )
      }
    }

    // 2. Check explicit text-labeled slider tracks first (e.g. "Swipe to Accept" / "Slide to Accept")
    if (sliderLabels.isNotEmpty()) {
      for ((node, ancestors) in nodesWithAncestors) {
        val label = nodeLabel(node).orEmpty()
        val isSliderText = sliderLabels.any { label.contains(it, ignoreCase = true) }
        if (isSliderText) {
          if (!node.isEnabled) {
            return AcceptActionTarget.PendingDelayed("Slider \"$label\" is not enabled yet")
          }
          val trackBounds = resolveSliderTrackBounds(node, ancestors)
          val width = (trackBounds.right - trackBounds.left).coerceAtLeast(240)
          val startX = trackBounds.left + width * 0.12f
          val endX = trackBounds.left + width * 0.90f
          val centerY = if (trackBounds.height() > 0) (trackBounds.top + trackBounds.bottom) / 2f else 1500f
          return AcceptActionTarget.SlideGesture(
            startX = startX,
            startY = centerY,
            endX = endX,
            endY = centerY,
            durationMs = 360L,
            label = label.ifBlank { "Slide to Accept" },
          )
        }
      }
    }

    // 3. Check standard Accept buttons (supports TextView inside clickable container, Compose, Flutter, RN)
    for ((node, ancestors) in nodesWithAncestors) {
      val label = nodeLabel(node) ?: continue
      val matches =
        !label.contains("slide", ignoreCase = true) &&
          !label.contains("swipe", ignoreCase = true) &&
          !label.contains("drag", ignoreCase = true) &&
          !label.contains("decline", ignoreCase = true) &&
          !label.contains("reject", ignoreCase = true) &&
          !label.contains("cancel", ignoreCase = true) &&
          !label.contains("ignore", ignoreCase = true) &&
          buttonLabels.any { target ->
            label.equals(target, ignoreCase = true) ||
              Regex("""(?<![\p{L}\p{N}])${Regex.escape(target)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
                .containsMatchIn(label)
          }
      if (!matches) continue

      val clickableAncestor = ancestors.lastOrNull { it.isClickable }
      val isButtonClass = node.className?.contains("Button", ignoreCase = true) == true
      val hasTappableBounds = !node.bounds.isEmpty && node.bounds.width() > 20 && node.bounds.height() > 20
      if (node.isClickable || isButtonClass || clickableAncestor != null || hasTappableBounds) {
        val effectiveNode = clickableAncestor ?: node
        if (!node.isEnabled || !effectiveNode.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Button \"$label\" is temporarily disabled")
        }
        val targetBounds =
          if (!effectiveNode.bounds.isEmpty) effectiveNode.bounds else node.bounds
        return AcceptActionTarget.ClickNode(
          bounds = Rect(targetBounds),
          label = label,
          isMatchButton = false,
        )
      }
    }

    // 4. Fallback for unlabeled SeekBar sliders ONLY if sliderLabels is configured & SeekBar is a wide bottom bar
    if (sliderLabels.isNotEmpty()) {
      for ((node, ancestors) in nodesWithAncestors) {
        val isSeekBar = node.className?.contains("SeekBar", ignoreCase = true) == true
        if (!isSeekBar) continue
        val trackBounds = resolveSliderTrackBounds(node, ancestors)
        val isWideSliderBar = trackBounds.isEmpty || (trackBounds.width() >= 240 && trackBounds.height() in 40..320)
        if (!isWideSliderBar) continue
        if (!node.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Slider SeekBar is not enabled yet")
        }
        val width = (trackBounds.right - trackBounds.left).coerceAtLeast(240)
        val startX = trackBounds.left + width * 0.12f
        val endX = trackBounds.left + width * 0.90f
        val centerY = if (trackBounds.height() > 0) (trackBounds.top + trackBounds.bottom) / 2f else 1500f
        return AcceptActionTarget.SlideGesture(
          startX = startX,
          startY = centerY,
          endX = endX,
          endY = centerY,
          durationMs = 360L,
          label = nodeLabel(node) ?: "Slide to Accept",
        )
      }
    }

    return null
  }

  private fun resolveSliderTrackBounds(
    node: UiNodeSnapshot,
    ancestors: List<UiNodeSnapshot>,
  ): Rect {
    // Prefer the direct SeekBar / wide slider track container over a narrow inner label TextView
    val wideAncestor =
      ancestors.lastOrNull { ancestor ->
        !ancestor.bounds.isEmpty &&
          ancestor.bounds.width() >= (node.bounds.width().coerceAtLeast(1) + 120) &&
          ancestor.bounds.height() in 40..320
      }
    return when {
      node.className?.contains("SeekBar", ignoreCase = true) == true && !node.bounds.isEmpty -> node.bounds
      wideAncestor != null -> wideAncestor.bounds
      else -> node.bounds
    }
  }

  private fun expandAdjacentTokens(lines: List<String>): List<String> {
    if (lines.size < 2) return lines
    val out = ArrayList<String>(lines.size * 2)
    out.addAll(lines)
    for (i in 0 until lines.size - 1) {
      out.add("${lines[i]} ${lines[i + 1]}")
    }
    return out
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
