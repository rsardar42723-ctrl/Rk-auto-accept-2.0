package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.SettingsRepository
import com.example.engine.DuplicateOfferGuard
import com.example.engine.RideFilterEngine
import com.example.model.AcceptActionTarget
import com.example.model.AcceptanceVerification
import com.example.model.AutomationStatus
import com.example.model.LogOutcome
import com.example.model.PlatformType
import com.example.model.RideOffer
import com.example.model.UiNodeSnapshot
import com.example.notify.NotificationHelper
import com.example.notify.SoundAlertPlayer
import com.example.platform.PlatformAutomationHandler
import com.example.platform.PlatformHandlerRegistry
import com.example.service.AutomationForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RideAccessibilityService : AccessibilityService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val filterEngine = RideFilterEngine()
  private val duplicateGuard = DuplicateOfferGuard()

  private lateinit var repository: SettingsRepository
  private var lastLoggedForegroundPlatform: PlatformType? = null

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = SettingsRepository.getInstance(applicationContext)
    if (repository.masterEnabled.value) {
      repository.updateStatus(
        if (repository.isTripLockBlockingOffers()) AutomationStatus.TRIP_LOCKED else AutomationStatus.ACTIVE_MONITORING,
      )
    }
    repository.appendLog(
      platform = null,
      title = "Accessibility Engine Connected",
      detail = "Listening for Uber Driver & Porter Partner windows.",
      outcome = LogOutcome.SYSTEM_EVENT,
    )
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    if (!::repository.isInitialized) {
      repository = SettingsRepository.getInstance(applicationContext)
    }
    if (!repository.masterEnabled.value) return

    val config = repository.filterConfig.value

    // If locked inside an active trip, pause offer detection and watch for trip completion
    if (repository.isTripLockBlockingOffers()) {
      checkForTripCompletion(event, config.enabledPlatforms)
      return
    }

    val match = findActiveOfferAcrossWindows(event, config.enabledPlatforms) ?: return
    val (handler, offer) = match

    if (!duplicateGuard.tryAcquire(offer)) {
      return
    }

    serviceScope.launch {
      processDetectedOffer(handler, offer)
    }
  }

  override fun onInterrupt() {
    if (::repository.isInitialized) {
      repository.updateStatus(AutomationStatus.ERROR, "Accessibility service interrupted by system")
      NotificationHelper.notifyAutomationStoppedOrFailed(
        context = this,
        title = "Accessibility Interrupted",
        reason = "Android interrupted RK Auto Accept accessibility stream.",
      )
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun checkForTripCompletion(
    event: AccessibilityEvent,
    enabledPlatforms: Set<PlatformType>,
  ) {
    val lockState = repository.tripLockState.value
    if (!lockState.active) return
    // Grace window right after accepting so intermediate animations don't unlock immediately
    if (System.currentTimeMillis() - lockState.lockedAtMs < TRIP_UNLOCK_GRACE_MS) return

    val targetPlatforms = lockState.platform?.let { setOf(it) } ?: enabledPlatforms
    val roots = collectCandidateRoots(event, targetPlatforms)
    for (root in roots) {
      val pkg = root.packageName?.toString() ?: continue
      val handler = PlatformHandlerRegistry.forPackageName(pkg) ?: continue
      if (handler.platform !in targetPlatforms) continue
      val snapshot = captureSnapshot(root, depth = 0)
      if (handler.isTripCompletedOrIdle(snapshot)) {
        repository.unlockActiveTrip()
        repository.appendLog(
          platform = handler.platform,
          title = "Trip Completed — Resumed",
          detail = "${handler.platform.displayName} returned to online/idle screen. Auto-accept active.",
          outcome = LogOutcome.SYSTEM_EVENT,
        )
        return
      }
    }
  }

  private fun collectCandidateRoots(
    event: AccessibilityEvent,
    platforms: Set<PlatformType>,
  ): Collection<AccessibilityNodeInfo> {
    val candidateRoots = LinkedHashMap<Int, AccessibilityNodeInfo>()

    try {
      windows.forEach { window ->
        val root = window.root ?: return@forEach
        val pkg = root.packageName?.toString()
        val handler = PlatformHandlerRegistry.forPackageName(pkg)
        if (handler != null && handler.platform in platforms) {
          candidateRoots[window.id] = root
        }
      }
    } catch (_: Throwable) {
      // Fallback to event source / rootInActiveWindow on older OEM devices
    }

    safeRootNode()?.let { activeRoot ->
      val pkg = activeRoot.packageName?.toString()
      val handler = PlatformHandlerRegistry.forPackageName(pkg)
      if (handler != null && handler.platform in platforms) {
        candidateRoots.putIfAbsent(activeRoot.windowId, activeRoot)
      }
    }

    val eventPkg = event.packageName?.toString()
    val eventHandler = PlatformHandlerRegistry.forPackageName(eventPkg)
    if (eventHandler != null && eventHandler.platform in platforms) {
      event.source?.let { src ->
        var top = src
        while (top.parent != null) {
          top = top.parent
        }
        candidateRoots.putIfAbsent(top.windowId, top)
      }
    }

    return candidateRoots.values
  }

  private fun findActiveOfferAcrossWindows(
    event: AccessibilityEvent,
    enabledPlatforms: Set<PlatformType>,
  ): Pair<PlatformAutomationHandler, RideOffer>? {
    val candidateRoots = collectCandidateRoots(event, enabledPlatforms)

    for (root in candidateRoots) {
      val pkg = root.packageName?.toString() ?: continue
      val handler = PlatformHandlerRegistry.forPackageName(pkg) ?: continue
      if (handler.platform !in enabledPlatforms) continue

      if (lastLoggedForegroundPlatform != handler.platform) {
        lastLoggedForegroundPlatform = handler.platform
        repository.appendLog(
          platform = handler.platform,
          title = "Monitoring ${handler.platform.shortTag} Window",
          detail = "Detected active screen ($pkg).",
          outcome = LogOutcome.SYSTEM_EVENT,
        )
      }

      val snapshot = captureSnapshot(root, depth = 0)
      val offer = handler.detectOffer(snapshot)
      if (offer != null) {
        return handler to offer
      }
    }
    return null
  }

  private fun findMatchingPlatformRoot(platform: PlatformType): AccessibilityNodeInfo? {
    try {
      for (window in windows) {
        val root = window.root ?: continue
        val handler = PlatformHandlerRegistry.forPackageName(root.packageName?.toString())
        if (handler?.platform == platform) {
          return root
        }
      }
    } catch (_: Throwable) {
      // Fallback below
    }
    val active = safeRootNode()
    if (active != null &&
      PlatformHandlerRegistry.forPackageName(active.packageName?.toString())?.platform == platform
    ) {
      return active
    }
    return active
  }

  private suspend fun processDetectedOffer(
    handler: PlatformAutomationHandler,
    offer: RideOffer,
  ) {
    try {
      val config = repository.filterConfig.value
      val stats = repository.dailyStats.value

      if (!repository.masterEnabled.value || repository.isTripLockBlockingOffers()) return

      repository.updateStatus(AutomationStatus.EVALUATING_OFFER)
      val evaluation = filterEngine.evaluate(offer, config, stats)

      if (!evaluation.matched) {
        repository.recordIgnoredOffer()
        repository.appendLog(
          platform = offer.platform,
          title = "Offer Ignored (${offer.bookingType})",
          detail = "${evaluation.passSummary} • ${evaluation.failureReasons.joinToString("; ")}",
          outcome = LogOutcome.IGNORED_FILTER,
        )
        if (config.stopOnDailyTarget && stats.earnedInr >= config.dailyEarningTargetInr) {
          repository.setMasterEnabled(false)
          repository.updateStatus(AutomationStatus.TARGET_REACHED)
          AutomationForegroundService.stop(this, "Daily earning target ₹${config.dailyEarningTargetInr.toInt()} reached.")
        } else {
          repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        }
        return
      }

      if (config.soundAlertEnabled) {
        SoundAlertPlayer.playMatchChime()
      }

      if (config.acceptDelayMs > 0) {
        delay(config.acceptDelayMs)
      }

      if (!repository.masterEnabled.value) {
        repository.updateStatus(AutomationStatus.STANDBY)
        return
      }
      if (repository.isTripLockBlockingOffers()) {
        repository.updateStatus(AutomationStatus.TRIP_LOCKED)
        return
      }

      var actionTarget: AcceptActionTarget? = null
      for (attempt in 0..3) {
        val currentRoot = findMatchingPlatformRoot(handler.platform) ?: break
        val currentSnapshot = captureSnapshot(currentRoot, depth = 0)
        val candidate = handler.findAcceptAction(currentSnapshot)
        if (candidate is AcceptActionTarget.PendingDelayed) {
          delay(250L)
          continue
        }
        actionTarget = candidate
        break
      }

      if (actionTarget == null || actionTarget is AcceptActionTarget.PendingDelayed) {
        repository.appendLog(
          platform = offer.platform,
          title = "Accept Control Unavailable",
          detail = "Matched offer (${evaluation.passSummary}) disappeared or control label did not match.",
          outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
        )
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      val dispatched =
        withContext(Dispatchers.Main.immediate) {
          executeAcceptTarget(handler.platform, actionTarget)
        }
      if (!dispatched) {
        repository.appendLog(
          platform = offer.platform,
          title = "Action Dispatch Failed",
          detail = "Could not trigger ${actionTargetDescription(actionTarget)} on ${offer.platform.displayName}.",
          outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
        )
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      repository.updateStatus(AutomationStatus.VERIFYING_ACCEPTANCE)
      val verification = verifyResultingScreen(handler, offer)
      when (verification) {
        is AcceptanceVerification.ConfirmedAccepted -> {
          repository.recordAcceptedRide(offer.fareInr)
          val lockNote =
            if (config.tripCompletionLockEnabled) {
              repository.lockActiveTrip(offer.platform, offer.fareInr)
              " • Trip lock ON (paused until trip completes)"
            } else {
              ""
            }
          repository.appendLog(
            platform = offer.platform,
            title = "Ride Verified Accepted",
            detail = "${evaluation.passSummary} • ${verification.evidence}$lockNote",
            outcome = LogOutcome.ACCEPTED_VERIFIED,
          )
          NotificationHelper.notifyRideAccepted(
            context = this,
            offer = offer,
            verificationNote = verification.evidence,
            isSimulated = false,
          )
          val updatedStats = repository.dailyStats.value
          if (config.stopOnDailyTarget && updatedStats.earnedInr >= config.dailyEarningTargetInr) {
            repository.setMasterEnabled(false)
            repository.updateStatus(AutomationStatus.TARGET_REACHED)
            AutomationForegroundService.stop(
              this,
              "Daily earning target ₹${config.dailyEarningTargetInr.toInt()} reached!",
            )
            return
          }
        }
        is AcceptanceVerification.ExpiredOrTaken -> {
          repository.appendLog(
            platform = offer.platform,
            title = "Offer Not Won",
            detail = "${evaluation.passSummary} • ${verification.reason}",
            outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
          )
        }
        is AcceptanceVerification.OfferStillActive,
        is AcceptanceVerification.UnknownScreen -> {
          repository.appendLog(
            platform = offer.platform,
            title = "Acceptance Unverified",
            detail = "Did not confirm active trip screen; ride count not incremented.",
            outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
          )
        }
      }

      repository.updateStatus(
        when {
          !repository.masterEnabled.value -> AutomationStatus.STANDBY
          repository.isTripLockBlockingOffers() -> AutomationStatus.TRIP_LOCKED
          else -> AutomationStatus.ACTIVE_MONITORING
        },
      )
    } finally {
      duplicateGuard.releaseInFlight(offer)
    }
  }

  private suspend fun verifyResultingScreen(
    handler: PlatformAutomationHandler,
    offer: RideOffer,
  ): AcceptanceVerification {
    val delays = listOf(800L, 900L, 1100L)
    var lastResult: AcceptanceVerification = AcceptanceVerification.UnknownScreen("No window available")
    for (waitMs in delays) {
      delay(waitMs)
      val root = findMatchingPlatformRoot(handler.platform) ?: continue
      val snapshot = captureSnapshot(root, depth = 0)
      val result = handler.verifyAcceptance(snapshot, offer)
      lastResult = result
      if (result is AcceptanceVerification.ConfirmedAccepted ||
        result is AcceptanceVerification.ExpiredOrTaken
      ) {
        return result
      }
    }
    return lastResult
  }

  private fun executeAcceptTarget(platform: PlatformType, target: AcceptActionTarget): Boolean {
    return when (target) {
      is AcceptActionTarget.ClickNode -> {
        val root = findMatchingPlatformRoot(platform)
        val node = root?.let { findClickableNodeByBoundsOrText(it, target.bounds, target.label) }
        val clickedByNode =
          if (node != null && node.isEnabled) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
          } else {
            false
          }
        if (clickedByNode) {
          true
        } else {
          val cx = target.bounds.exactCenterX()
          val cy = target.bounds.exactCenterY()
          if (cx > 0f && cy > 0f) {
            performTapGesture(cx, cy)
          } else {
            false
          }
        }
      }
      is AcceptActionTarget.SlideGesture -> {
        val path =
          Path().apply {
            moveTo(target.startX, target.startY)
            lineTo(target.endX, target.endY)
          }
        val stroke = GestureDescription.StrokeDescription(path, 0L, target.durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
      }
      is AcceptActionTarget.PendingDelayed -> false
    }
  }

  private fun performTapGesture(x: Float, y: Float): Boolean {
    val path = Path().apply { moveTo(x, y) }
    val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    return dispatchGesture(gesture, null, null)
  }

  private fun findClickableNodeByBoundsOrText(
    node: AccessibilityNodeInfo,
    targetBounds: Rect,
    targetLabel: String,
  ): AccessibilityNodeInfo? {
    val rect = Rect()
    node.getBoundsInScreen(rect)
    val label = node.text?.toString()?.trim() ?: node.contentDescription?.toString()?.trim()
    val boundsMatch = !targetBounds.isEmpty && rect == targetBounds
    val labelMatch = !label.isNullOrEmpty() && label.equals(targetLabel, ignoreCase = true)

    if (boundsMatch && node.isClickable) {
      return node
    }
    if (labelMatch) {
      if (node.isClickable) return node
      var currentParent = node.parent
      repeat(4) {
        if (currentParent != null) {
          if (currentParent.isClickable) return currentParent
          currentParent = currentParent.parent
        }
      }
    }
    for (i in 0 until node.childCount) {
      val child = node.getChild(i) ?: continue
      val match = findClickableNodeByBoundsOrText(child, targetBounds, targetLabel)
      if (match != null) return match
    }
    return null
  }

  private fun safeRootNode(): AccessibilityNodeInfo? {
    return try {
      rootInActiveWindow
    } catch (_: Throwable) {
      null
    }
  }

  private fun captureSnapshot(node: AccessibilityNodeInfo, depth: Int): UiNodeSnapshot {
    val bounds = Rect()
    node.getBoundsInScreen(bounds)
    val children =
      if (depth < MAX_TREE_DEPTH) {
        (0 until node.childCount).mapNotNull { idx ->
          node.getChild(idx)?.let { child -> captureSnapshot(child, depth + 1) }
        }
      } else {
        emptyList()
      }

    return UiNodeSnapshot(
      text = node.text?.toString(),
      contentDescription = node.contentDescription?.toString(),
      viewIdResourceName = node.viewIdResourceName,
      className = node.className?.toString(),
      isClickable = node.isClickable,
      isEnabled = node.isEnabled,
      bounds = bounds,
      children = children,
    )
  }

  private fun actionTargetDescription(target: AcceptActionTarget): String {
    return when (target) {
      is AcceptActionTarget.ClickNode ->
        if (target.isMatchButton) "Match button (${target.label})" else "Button (${target.label})"
      is AcceptActionTarget.SlideGesture -> "Slider (${target.label})"
      is AcceptActionTarget.PendingDelayed -> target.reason
    }
  }

  companion object {
    private const val MAX_TREE_DEPTH = 24
    private const val TRIP_UNLOCK_GRACE_MS = 3_500L
  }
}
