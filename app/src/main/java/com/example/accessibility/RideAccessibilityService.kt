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

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = SettingsRepository.getInstance(applicationContext)
    if (repository.masterEnabled.value) {
      repository.updateStatus(
        if (repository.isTripLockBlockingOffers()) AutomationStatus.TRIP_LOCKED else AutomationStatus.ACTIVE_MONITORING,
      )
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    if (!::repository.isInitialized) {
      repository = SettingsRepository.getInstance(applicationContext)
    }
    if (!repository.masterEnabled.value) return

    val config = repository.filterConfig.value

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
        return
      }
    }
  }

  private fun collectCandidateRoots(
    event: AccessibilityEvent,
    platforms: Set<PlatformType>,
  ): Collection<AccessibilityNodeInfo> {
    val candidateRoots = LinkedHashMap<Int, AccessibilityNodeInfo>()

    fun addIfMatches(root: AccessibilityNodeInfo?, fallbackWindowId: Int) {
      if (root == null) return
      val pkg = root.packageName?.toString()
      val handler = PlatformHandlerRegistry.forPackageName(pkg)
      if (handler != null && handler.platform in platforms) {
        val key = if (fallbackWindowId >= 0) fallbackWindowId else System.identityHashCode(root)
        candidateRoots.putIfAbsent(key, root)
      }
    }

    try {
      windows.forEach { window ->
        addIfMatches(window.root, window.id)
      }
    } catch (_: Throwable) {
      // Fallback below
    }

    safeRootNode()?.let { activeRoot ->
      addIfMatches(activeRoot, activeRoot.windowId)
    }

    val eventPkg = event.packageName?.toString()
    val eventHandler = PlatformHandlerRegistry.forPackageName(eventPkg)
    if (eventHandler != null && eventHandler.platform in platforms) {
      event.source?.let { src ->
        var top = src
        while (top.parent != null) {
          top = top.parent
        }
        addIfMatches(top, top.windowId)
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

      val snapshot = captureSnapshot(root, depth = 0)
      val offer = handler.detectOffer(snapshot)
      if (offer != null) {
        return handler to offer
      }
    }
    return null
  }

  private fun findMatchingPlatformRoots(platform: PlatformType): List<AccessibilityNodeInfo> {
    val matches = LinkedHashMap<Int, AccessibilityNodeInfo>()
    fun addIfMatches(root: AccessibilityNodeInfo?, windowId: Int) {
      if (root == null) return
      val handler = PlatformHandlerRegistry.forPackageName(root.packageName?.toString())
      if (handler?.platform == platform) {
        val key = if (windowId >= 0) windowId else System.identityHashCode(root)
        matches.putIfAbsent(key, root)
      }
    }
    try {
      for (window in windows) {
        addIfMatches(window.root, window.id)
      }
    } catch (_: Throwable) {
      // Fallback below
    }
    safeRootNode()?.let { active ->
      addIfMatches(active, active.windowId)
    }
    return matches.values.toList()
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
        val currentRoots = findMatchingPlatformRoots(handler.platform)
        if (currentRoots.isEmpty()) break
        var pendingCandidate: AcceptActionTarget.PendingDelayed? = null
        var readyCandidate: AcceptActionTarget? = null
        for (currentRoot in currentRoots) {
          val currentSnapshot = captureSnapshot(currentRoot, depth = 0)
          val candidate = handler.findAcceptAction(currentSnapshot)
          if (candidate is AcceptActionTarget.PendingDelayed) {
            pendingCandidate = candidate
          } else if (candidate != null) {
            readyCandidate = candidate
            break
          }
        }
        if (readyCandidate != null) {
          actionTarget = readyCandidate
          break
        }
        if (pendingCandidate != null) {
          delay(250L)
          continue
        }
        break
      }

      if (actionTarget == null || actionTarget is AcceptActionTarget.PendingDelayed) {
        duplicateGuard.releaseCooldown(offer)
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      val dispatched =
        withContext(Dispatchers.Main.immediate) {
          executeAcceptTarget(handler.platform, actionTarget)
        }
      if (!dispatched) {
        duplicateGuard.releaseCooldown(offer)
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      repository.updateStatus(AutomationStatus.VERIFYING_ACCEPTANCE)
      val verification = verifyResultingScreen(handler, offer, actionTarget)
      if (verification is AcceptanceVerification.ConfirmedAccepted) {
        repository.recordAcceptedRide(offer.fareInr)
        if (config.tripCompletionLockEnabled) {
          repository.lockActiveTrip(offer.platform, offer.fareInr)
        }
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
    previousTarget: AcceptActionTarget,
  ): AcceptanceVerification {
    val delays = listOf(750L, 900L, 1100L)
    var lastResult: AcceptanceVerification = AcceptanceVerification.UnknownScreen("No window available")
    var triedFallbackRetry = false
    for (waitMs in delays) {
      delay(waitMs)
      val roots = findMatchingPlatformRoots(handler.platform)
      if (roots.isEmpty()) continue
      for (root in roots) {
        val snapshot = captureSnapshot(root, depth = 0)
        val result = handler.verifyAcceptance(snapshot, offer)
        lastResult = result
        if (result is AcceptanceVerification.ConfirmedAccepted ||
          result is AcceptanceVerification.ExpiredOrTaken
        ) {
          return result
        }
        if (result is AcceptanceVerification.OfferStillActive && !triedFallbackRetry) {
          triedFallbackRetry = true
          withContext(Dispatchers.Main.immediate) {
            if (previousTarget is AcceptActionTarget.ClickNode) {
              val node =
                roots.firstNotNullOfOrNull { r ->
                  findClickableNodeByBoundsOrText(r, previousTarget.bounds, previousTarget.label)
                }
              node?.takeIf { it.isEnabled }?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
              executeAcceptTarget(handler.platform, previousTarget)
            }
          }
        }
      }
    }
    return lastResult
  }

  private fun executeAcceptTarget(platform: PlatformType, target: AcceptActionTarget): Boolean {
    return when (target) {
      is AcceptActionTarget.ClickNode -> {
        val cx = target.bounds.exactCenterX()
        val cy = target.bounds.exactCenterY()
        val validBounds =
          target.bounds.width() > 4 &&
            target.bounds.height() > 4 &&
            cx > 0f &&
            cy > 0f

        val tappedByGesture =
          if (validBounds) {
            performTapGesture(cx, cy)
          } else {
            false
          }

        if (tappedByGesture) {
          true
        } else {
          val roots = findMatchingPlatformRoots(platform)
          val node =
            roots.firstNotNullOfOrNull { root ->
              findClickableNodeByBoundsOrText(root, target.bounds, target.label)
            }
          node != null && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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

  companion object {
    private const val MAX_TREE_DEPTH = 48
    private const val TRIP_UNLOCK_GRACE_MS = 3_500L
  }
}
