package com.example.platform

import android.graphics.Rect
import com.example.model.AcceptActionTarget
import com.example.model.UiNodeSnapshot
import java.util.Locale

internal object PlatformParsingUtils {
  private val fareRegex =
    Regex("""(?:₹|rs\.?|inr)\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
  private val trailingFareRegex =
    Regex("""(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)\s*(?:₹|rs\.?|inr|rupees?)\b""", RegexOption.IGNORE_CASE)
  private val slashDashFareRegex =
    Regex("""(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)\s*/-""")
  private val bareAmountRegex =
    Regex("""^\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)\s*$""")
  private val fareLabelKeywords =
    listOf(
      "earning", "earn", "fare", "payout", "total", "price", "amount",
      "estimate", "est.", "trip pay", "order value", "cash", "bill", "you get", "approx",
    )
  private val minuteRegex =
    Regex("""\b\d+\s*mins?\b""", RegexOption.IGNORE_CASE)
  private val perKmSuffixRegex =
    Regex("""^\s*(?:/|per)\s*kms?\b""", RegexOption.IGNORE_CASE)
  private val kmRegex =
    Regex("""(\d+(?:[.,]\d{1,2})?)\s*kms?\b""", RegexOption.IGNORE_CASE)
  private val meterRegex =
    Regex("""(\d+(?:[.,]\d{1,2})?)\s*(?:mtrs?|meters?|m)\b(?!in\b|s\b)""", RegexOption.IGNORE_CASE)
  private val nonAcceptSafetyWords =
    listOf("decline", "reject", "cancel", "ignore", "skip", "dismiss", "close", "deny", "terms", "policy", "privacy")
  private val unsafeViewIdWords =
    listOf(
      "reject", "decline", "cancel", "ignore", "skip", "close", "dismiss",
      "deny", "pass", "terms", "policy", "privacy", "back", "help", "call", "chat", "map",
      "accepted", "history", "earned", "earning", "wallet", "stats", "header", "title", "count",
    )

  private fun normalizeForParsing(text: String): String {
    if (text.isEmpty()) return text
    val sb = StringBuilder(text.length)
    for (ch in text) {
      when {
        ch == '\u00A0' || ch == '\u2007' || ch == '\u202F' -> sb.append(' ')
        ch == '\u200B' || ch == '\u200C' || ch == '\u200D' || ch == '\uFEFF' -> Unit
        ch in '\u0966'..'\u096F' -> sb.append(('0'.code + (ch.code - 0x0966)).toChar()) // Devanagari
        ch in '\u09E6'..'\u09EF' -> sb.append(('0'.code + (ch.code - 0x09E6)).toChar()) // Bengali
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun extractFareInr(lines: List<String>): Double? {
    val normalizedLines = lines.map { normalizeForParsing(it) }
    val candidates = mutableListOf<Double>()
    val expanded = expandAdjacentTokens(normalizedLines)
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
      slashDashFareRegex.findAll(line).forEach { match ->
        val suffix = line.substring(match.range.last + 1)
        if (perKmSuffixRegex.containsMatchIn(suffix)) return@forEach
        val raw = match.groupValues[1].replace(",", "")
        raw.toDoubleOrNull()?.let { value ->
          if (value >= 10.0) candidates.add(value)
        }
      }
    }
    candidates.maxOrNull()?.let { return it }

    // Fallback when the ₹ symbol is rendered as an icon/ImageView instead of text
    return extractFareNearLabel(normalizedLines)
  }

  private fun extractFareNearLabel(lines: List<String>): Double? {
    val candidates = mutableListOf<Double>()
    for (i in lines.indices) {
      val lower = lines[i].lowercase(Locale.US)
      val hasFareLabel = fareLabelKeywords.any { lower.contains(it) }
      if (!hasFareLabel) continue

      val next = lines.getOrNull(i + 1)
      if (next != null && !containsUnitSuffix(next)) {
        bareAmountRegex.find(next)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.let { value ->
          if (value in 10.0..50000.0) candidates.add(value)
        }
      }
      val prev = lines.getOrNull(i - 1)
      if (prev != null && !containsUnitSuffix(prev)) {
        bareAmountRegex.find(prev)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.let { value ->
          if (value in 10.0..50000.0) candidates.add(value)
        }
      }
    }
    return candidates.maxOrNull()
  }

  private fun containsUnitSuffix(text: String): Boolean {
    val lower = text.lowercase(Locale.US)
    return lower.contains("km") ||
      lower.contains("min") ||
      lower.contains("sec") ||
      lower.contains("hr") ||
      lower.contains("%") ||
      lower.contains("+91")
  }

  fun extractDistanceKmFromText(text: String): Double? {
    kmRegex.find(text)?.let { match ->
      return match.groupValues[1].replace(",", ".").toDoubleOrNull()
    }
    meterRegex.find(text)?.let { match ->
      val meters = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
      return meters / 1000.0
    }
    return null
  }

  fun extractAllDistancesKm(lines: List<String>): List<Double> {
    val found = mutableListOf<Double>()
    for (line in lines) {
      val kmMatches = kmRegex.findAll(line).toList()
      kmMatches.forEach { match ->
        match.groupValues[1].replace(",", ".").toDoubleOrNull()?.let { found.add(it) }
      }
      if (kmMatches.isEmpty()) {
        meterRegex.findAll(line).forEach { match ->
          match.groupValues[1].replace(",", ".").toDoubleOrNull()?.let { found.add(it / 1000.0) }
        }
      }
    }
    if (found.isEmpty() && lines.size >= 2) {
      for (i in 0 until lines.size - 1) {
        val pair = "${lines[i]} ${lines[i + 1]}"
        kmRegex.findAll(pair).forEach { match ->
          match.groupValues[1].replace(",", ".").toDoubleOrNull()?.let { found.add(it) }
        }
      }
    }
    return found
  }

  fun extractPickupAndTripDistances(lines: List<String>): Pair<Double?, Double?> {
    val normalizedLines = lines.map { normalizeForParsing(it) }
    var pickupKm: Double? = null
    var tripKm: Double? = null

    val segments =
      normalizedLines.flatMap { line ->
        line.split('|', '•', '·', '\n', ',')
      }

    for (segment in segments) {
      val lower = segment.lowercase(Locale.US)
      val dist = extractDistanceKmFromText(segment) ?: continue
      when {
        isPickupKeyword(lower) -> if (pickupKm == null) pickupKm = dist
        isTripKeyword(lower) -> if (tripKm == null) tripKm = dist
      }
    }

    // Also pair adjacent nodes where label and distance are separate TextViews (e.g. "Pickup" then "1.4 km")
    if ((pickupKm == null || tripKm == null) && normalizedLines.size >= 2) {
      for (i in 0 until normalizedLines.size - 1) {
        val currentLower = normalizedLines[i].lowercase(Locale.US).trim()
        if (currentLower.length > 18 ||
          minuteRegex.containsMatchIn(currentLower) ||
          extractDistanceKmFromText(currentLower) != null
        ) {
          continue
        }
        val nextDist = extractDistanceKmFromText(normalizedLines[i + 1]) ?: continue
        when {
          isPickupKeyword(currentLower) && pickupKm == null -> pickupKm = nextDist
          isTripKeyword(currentLower) && tripKm == null -> tripKm = nextDist
        }
      }
    }

    if (pickupKm == null || tripKm == null) {
      val allDistances = extractAllDistancesKm(normalizedLines)
      val firstKmIndex = normalizedLines.indexOfFirst { extractDistanceKmFromText(it) != null }
      val hasEarlierMinuteOnlyLine =
        firstKmIndex > 0 &&
          normalizedLines
            .take(firstKmIndex)
            .any { minuteRegex.containsMatchIn(it) && extractDistanceKmFromText(it) == null }

      if (allDistances.size == 1 && hasEarlierMinuteOnlyLine && tripKm == null) {
        tripKm = allDistances.first()
      } else {
        if (pickupKm == null && allDistances.isNotEmpty()) {
          pickupKm = allDistances.first()
        }
        if (tripKm == null && allDistances.size >= 2) {
          tripKm = allDistances[1]
        }
      }
    }
    return pickupKm to tripKm
  }

  private fun isPickupKeyword(lower: String): Boolean {
    return lower.contains("pickup") ||
      lower.contains("pick up") ||
      lower.contains("pick-up") ||
      lower.contains("away") ||
      lower.contains("from you") ||
      lower.contains("to reach")
  }

  private fun isTripKeyword(lower: String): Boolean {
    return lower.contains("trip") ||
      lower.contains("drop") ||
      lower.contains("delivery") ||
      lower.contains("ride") ||
      lower.contains("est.") ||
      lower.contains("total distance") ||
      lower.contains("distance")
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
    acceptViewIdKeywords: List<String> = emptyList(),
  ): AcceptActionTarget? {
    val nodesWithAncestors = root.allNodesWithAncestors()

    // 1. Check Match buttons (e.g. Trip Radar)
    for ((node, ancestors) in nodesWithAncestors) {
      val label = nodeLabel(node) ?: continue
      if (matchLabels.any { label.equals(it, ignoreCase = true) || label.contains(it, ignoreCase = true) }) {
        val clickableAncestor = findButtonSizedClickableAncestor(node, ancestors)
        val effectiveNode = clickableAncestor ?: node
        if (!isEffectivelyEnabled(node, effectiveNode)) {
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
        if (label.isEmpty() || containsUnsafeWord(label)) continue
        val isSliderText = sliderLabels.any { label.contains(it, ignoreCase = true) }
        if (isSliderText) {
          val trackBounds = resolveSliderTrackBounds(node, ancestors)
          if (!node.isEnabled && !ancestors.any { it.isClickable && it.isEnabled }) {
            return AcceptActionTarget.PendingDelayed("Slider \"$label\" is not enabled yet")
          }
          return buildSlideGesture(trackBounds, label.ifBlank { "Slide to Accept" })
        }
      }
    }

    // 3. Check standard Accept buttons (supports TextView inside clickable container, Compose, Flutter, RN, countdown timers)
    for ((node, ancestors) in nodesWithAncestors) {
      val label = nodeLabel(node) ?: continue
      if (containsUnsafeWord(label)) continue
      if (label.contains("slide", ignoreCase = true) ||
        label.contains("swipe", ignoreCase = true) ||
        label.contains("drag", ignoreCase = true)
      ) {
        continue
      }
      val matches =
        buttonLabels.any { target ->
          label.equals(target, ignoreCase = true) ||
            Regex("""(?<![\p{L}\p{N}\p{M}])${Regex.escape(target)}(?![\p{L}\p{N}\p{M}])""", RegexOption.IGNORE_CASE)
              .containsMatchIn(label)
        }
      if (!matches) continue

      val clickableAncestor = findButtonSizedClickableAncestor(node, ancestors)
      val anyClickableAncestor = ancestors.lastOrNull { it.isClickable }
      val isButtonClass = node.className?.contains("Button", ignoreCase = true) == true
      val isShortActionLabel = label.length <= 24
      val hasTappableBounds = isShortActionLabel && !node.bounds.isEmpty && node.bounds.width() > 20 && node.bounds.height() > 20
      if (node.isClickable || isButtonClass || anyClickableAncestor != null || hasTappableBounds) {
        val isWrappedInSeekBar =
          sliderLabels.isNotEmpty() &&
            (node.className?.contains("SeekBar", ignoreCase = true) == true ||
              ancestors.takeLast(3).any { it.className?.contains("SeekBar", ignoreCase = true) == true })
        if (isWrappedInSeekBar) {
          val trackBounds = resolveSliderTrackBounds(node, ancestors)
          if (!trackBounds.isEmpty && trackBounds.width() >= 220 && trackBounds.height() in 36..420) {
            if (!node.isEnabled && !ancestors.any { it.isClickable && it.isEnabled }) {
              return AcceptActionTarget.PendingDelayed("Slider \"$label\" is not enabled yet")
            }
            return buildSlideGesture(trackBounds, label)
          }
        }
        val effectiveNode =
          when {
            node.isClickable -> node
            clickableAncestor != null -> clickableAncestor
            !node.bounds.isEmpty -> node
            else -> anyClickableAncestor ?: node
          }
        if (!isEffectivelyEnabled(node, effectiveNode)) {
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

    // 4. Fallback for icon-only / custom-drawn Accept buttons & sliders identified by resource view ID
    if (acceptViewIdKeywords.isNotEmpty()) {
      for ((node, ancestors) in nodesWithAncestors) {
        val rawId = node.viewIdResourceName?.lowercase(Locale.US) ?: continue
        val resName = rawId.substringAfterLast('/')
        if (unsafeViewIdWords.any { resName.contains(it) }) continue
        val label = nodeLabel(node)
        if (label != null && containsUnsafeWord(label)) continue
        val matchedId =
          resName == "accept" ||
            acceptViewIdKeywords.any { resName.contains(it) }
        if (!matchedId) continue

        val isSliderId =
          resName.contains("slide") ||
            resName.contains("swipe") ||
            resName.contains("drag") ||
            resName.contains("slider") ||
            node.className?.contains("SeekBar", ignoreCase = true) == true
        if (isSliderId && sliderLabels.isNotEmpty()) {
          val trackBounds = resolveSliderTrackBounds(node, ancestors)
          if (!trackBounds.isEmpty && trackBounds.width() >= 220 && trackBounds.height() in 36..420) {
            if (!node.isEnabled && !ancestors.any { it.isClickable && it.isEnabled }) {
              return AcceptActionTarget.PendingDelayed("Slider \"$resName\" is not enabled yet")
            }
            return buildSlideGesture(trackBounds, label ?: "Slide to Accept")
          }
        }

        val clickableAncestor = findButtonSizedClickableAncestor(node, ancestors)
        val effectiveNode =
          when {
            node.isClickable -> node
            clickableAncestor != null -> clickableAncestor
            else -> node
          }
        val targetBounds =
          if (!effectiveNode.bounds.isEmpty) effectiveNode.bounds else node.bounds
        if (targetBounds.isEmpty || targetBounds.width() < 40 || targetBounds.height() < 32) continue
        if (!isEffectivelyEnabled(node, effectiveNode)) {
          return AcceptActionTarget.PendingDelayed("Button \"$resName\" is temporarily disabled")
        }
        return AcceptActionTarget.ClickNode(
          bounds = Rect(targetBounds),
          label = label ?: "Accept",
          isMatchButton = false,
        )
      }
    }

    // 5. Fallback for unlabeled SeekBar sliders ONLY if sliderLabels is configured & SeekBar is a wide bottom bar
    if (sliderLabels.isNotEmpty()) {
      for ((node, ancestors) in nodesWithAncestors) {
        val isSeekBar = node.className?.contains("SeekBar", ignoreCase = true) == true
        if (!isSeekBar) continue
        val trackBounds = resolveSliderTrackBounds(node, ancestors)
        val isWideSliderBar = trackBounds.isEmpty || (trackBounds.width() >= 240 && trackBounds.height() in 40..420)
        if (!isWideSliderBar) continue
        if (!node.isEnabled) {
          return AcceptActionTarget.PendingDelayed("Slider SeekBar is not enabled yet")
        }
        return buildSlideGesture(trackBounds, nodeLabel(node) ?: "Slide to Accept")
      }
    }

    return null
  }

  private fun buildSlideGesture(trackBounds: Rect, label: String): AcceptActionTarget.SlideGesture {
    val width = (trackBounds.right - trackBounds.left).coerceAtLeast(240)
    val startX = trackBounds.left + width * 0.08f
    val endX = trackBounds.left + width * 0.94f
    val centerY = if (trackBounds.height() > 0) (trackBounds.top + trackBounds.bottom) / 2f else 1500f
    return AcceptActionTarget.SlideGesture(
      startX = startX.coerceAtLeast(1f),
      startY = centerY.coerceAtLeast(1f),
      endX = endX.coerceAtLeast(startX + 120f),
      endY = centerY.coerceAtLeast(1f),
      durationMs = 420L,
      label = label,
    )
  }

  private fun containsUnsafeWord(label: String): Boolean {
    return nonAcceptSafetyWords.any { label.contains(it, ignoreCase = true) }
  }

  private fun isEffectivelyEnabled(node: UiNodeSnapshot, effectiveNode: UiNodeSnapshot): Boolean {
    return effectiveNode.isEnabled && (node.isEnabled || effectiveNode !== node)
  }

  private fun findButtonSizedClickableAncestor(
    node: UiNodeSnapshot,
    ancestors: List<UiNodeSnapshot>,
  ): UiNodeSnapshot? {
    return ancestors.lastOrNull { anc ->
      anc.isClickable &&
        (anc.bounds.isEmpty ||
          node.bounds.isEmpty ||
          (anc.bounds.height() <= 460 &&
            anc.bounds.height() <= (node.bounds.height() * 6).coerceAtLeast(240)))
    }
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
          ancestor.bounds.height() in 40..420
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
