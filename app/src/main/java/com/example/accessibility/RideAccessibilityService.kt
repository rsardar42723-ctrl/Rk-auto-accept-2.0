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

class RideAccessibilityService : AccessibilityService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val filterEngine = RideFilterEngine()
  private val duplicateGuard = DuplicateOfferGuard()

  private lateinit var repository: SettingsRepository

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = SettingsRepository.getInstance(applicationContext)
    if (repository.masterEnabled.value) {
      repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
    }
    repository.appendLog(
      platform = null,
      title = "Accessibility Engine Connected",
      detail = "Listening for Rapido Captain, Uber Driver & Porter Partner windows.",
      outcome = LogOutcome.SYSTEM_EVENT,
    )
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    if (!::repository.isInitialized) {
      repository = SettingsRepository.getInstance(applicationContext)
    }
    if (!repository.masterEnabled.value) return

    val pkg = event.packageName?.toString() ?: return
    val handler = PlatformHandlerRegistry.forPackageName(pkg) ?: return
    val config = repository.filterConfig.value
    if (handler.platform !in config.enabledPlatforms) return

    val rootNode = safeRootNode() ?: return
    val snapshot = captureSnapshot(rootNode, depth = 0)
    val offer = handler.detectOffer(snapshot) ?: return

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

  private suspend fun processDetectedOffer(
    handler: PlatformAutomationHandler,
    offer: RideOffer,
  ) {
    try {
      val config = repository.filterConfig.value
      val stats = repository.dailyStats.value

      if (!repository.masterEnabled.value) return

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

      // Resolve accept action with bounded retry for delayed/animating buttons or sliders
      var actionTarget: AcceptActionTarget? = null
      for (attempt in 0..3) {
        val currentRoot = safeRootNode() ?: break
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
          detail = "Matched offer (${evaluation.passSummary}) disappeared or stayed disabled.",
          outcome = LogOutcome.UNVERIFIED_OR_EXPIRED,
        )
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      val dispatched = executeAcceptTarget(actionTarget)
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

      // Strictly verify the resulting screen before reporting acceptance
      repository.updateStatus(AutomationStatus.VERIFYING_ACCEPTANCE)
      val verification = verifyResultingScreen(handler, offer)
      when (verification) {
        is AcceptanceVerification.ConfirmedAccepted -> {
          repository.recordAcceptedRide(offer.fareInr)
          repository.appendLog(
            platform = offer.platform,
            title = "Ride Verified Accepted",
            detail = "${evaluation.passSummary} • ${verification.evidence}",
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
        if (repository.masterEnabled.value) AutomationStatus.ACTIVE_MONITORING else AutomationStatus.STANDBY,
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
      val root = safeRootNode() ?: continue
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

  private fun executeAcceptTarget(target: AcceptActionTarget): Boolean {
    return when (target) {
      is AcceptActionTarget.ClickNode -> {
        val root = safeRootNode() ?: return false
        val node = findNodeByBoundsOrText(root, target.bounds, target.label)
        if (node != null && node.isClickable && node.isEnabled) {
          node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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
    val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    return dispatchGesture(gesture, null, null)
  }

  private fun findNodeByBoundsOrText(
    node: AccessibilityNodeInfo,
    targetBounds: Rect,
    targetLabel: String,
  ): AccessibilityNodeInfo? {
    val rect = Rect()
    node.getBoundsInScreen(rect)
    val label = node.text?.toString()?.trim() ?: node.contentDescription?.toString()?.trim()
    if (node.isClickable && (rect == targetBounds || label.equals(targetLabel, ignoreCase = true))) {
      return node
    }
    for (i in 0 until node.childCount) {
      val child = node.getChild(i) ?: continue
      val match = findNodeByBoundsOrText(child, targetBounds, targetLabel)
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
  }
}
