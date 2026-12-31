package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.FirebaseSyncRepository
import com.example.data.RemoteControlStateHolder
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
import com.example.util.ConnectivityMonitor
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
  private lateinit var connectivityMonitor: ConnectivityMonitor
  private lateinit var remoteControl: RemoteControlStateHolder
  private var lastDiagnosticAtMs: Long = 0L

  private fun reportDiagnostic(message: String, force: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!force && now - lastDiagnosticAtMs < 1_200L) return
    lastDiagnosticAtMs = now
    repository.updateDiagnostic(message)
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = SettingsRepository.getInstance(applicationContext)
    connectivityMonitor = ConnectivityMonitor.getInstance(applicationContext)
    remoteControl = RemoteControlStateHolder.getInstance(applicationContext)
    if (repository.masterEnabled.value) {
      repository.updateStatus(
        when {
          !connectivityMonitor.isOnlineNow() -> AutomationStatus.ERROR
          !remoteControl.canRunAutoAcceptNow() -> AutomationStatus.STANDBY
          repository.isTripLockBlockingOffers() -> AutomationStatus.TRIP_LOCKED
          else -> AutomationStatus.ACTIVE_MONITORING
        },
        if (!connectivityMonitor.isOnlineNow()) "Internet connection required for automation." else null,
      )
      reportDiagnostic("Service connected • Waiting for ride app", force = true)
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    if (!::repository.isInitialized) {
      repository = SettingsRepository.getInstance(applicationContext)
    }
    if (!::connectivityMonitor.isInitialized) {
      connectivityMonitor = ConnectivityMonitor.getInstance(applicationContext)
    }
    if (!::remoteControl.isInitialized) {
      remoteControl = RemoteControlStateHolder.getInstance(applicationContext)
    }
    if (!repository.masterEnabled.value) return

    if (!connectivityMonitor.isOnlineNow()) {
      repository.updateStatus(AutomationStatus.ERROR, "Internet connection required. Turn on Mobile Data or Wi-Fi.")
      return
    }
    if (!remoteControl.canRunAutoAcceptNow()) {
      val policy = remoteControl.policy.value
      val signedIn = FirebaseSyncRepository.getAuthOrNull(applicationContext)?.currentUser != null
      if (policy.userBlocked || policy.maintenanceMode || !policy.autoAcceptEnabled || !signedIn) {
        repository.setMasterEnabled(false)
        repository.updateStatus(AutomationStatus.STANDBY, "Automation paused by access or remote feature control.")
        AutomationForegroundService.stop(this, "Paused by remote access or feature control.")
      } else {
        repository.updateStatus(AutomationStatus.STANDBY, "Waiting for session sync…")
        reportDiagnostic("Paused: waiting for account sync")
      }
      return
    }

    val config = repository.filterConfig.value

    if (repository.isTripLockBlockingOffers()) {
      val lockPlat = repository.tripLockState.value.platform?.shortTag ?: "RIDE"
      reportDiagnostic("Paused: $lockPlat Trip Lock active (tap Unlock)")
      checkForTripCompletion(event, config.enabledPlatforms)
      return
    }

    val eventPkg = event.packageName?.toString()?.takeIf { it.isNotBlank() }
    val eventHandler = PlatformHandlerRegistry.forPackageName(eventPkg)
    if (eventHandler != null && eventHandler.platform !in config.enabledPlatforms) {
      reportDiagnostic("${eventHandler.platform.shortTag}: toggle is OFF")
    }

    val match = scanWindowsForOffers(event, config.enabledPlatforms) ?: return
    val (handler, offer, matchedWindowId, matchedPkg) = match

    if (!duplicateGuard.tryAcquire(offer)) {
      return
    }

    serviceScope.launch {
      processDetectedOffer(handler, offer, matchedWindowId, matchedPkg)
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
    val candidates = collectCandidateRoots(event, targetPlatforms)
    for ((root, pkg) in candidates) {
      val handler = PlatformHandlerRegistry.forPackageName(pkg) ?: continue
      if (handler.platform !in targetPlatforms) continue
      val snapshot = captureSnapshot(root, depth = 0)
      if (handler.isTripCompletedOrIdle(snapshot)) {
        repository.unlockActiveTrip()
        return
      }
    }
  }

  private fun resolveNodePackageName(
    node: AccessibilityNodeInfo?,
    depth: Int = 0,
    fallbackPkg: String? = null,
  ): String? {
    if (node == null) return fallbackPkg
    val direct =
      try {
        node.packageName?.toString()?.takeIf { it.isNotBlank() }
      } catch (_: Throwable) {
        null
      }
    if (direct != null) return direct
    if (depth < 8) {
      val count =
        try {
          node.childCount.coerceAtMost(16)
        } catch (_: Throwable) {
          0
        }
      for (i in 0 until count) {
        val child =
          try {
            node.getChild(i)
          } catch (_: Throwable) {
            null
          }
        val childPkg = resolveNodePackageName(child, depth + 1, null)
        if (!childPkg.isNullOrBlank()) return childPkg
      }
    }
    return fallbackPkg?.takeIf { it.isNotBlank() }
  }

  private fun collectCandidateRoots(
    event: AccessibilityEvent?,
    platforms: Set<PlatformType>,
  ): List<Pair<AccessibilityNodeInfo, String>> {
    val candidateRoots = LinkedHashMap<Int, Pair<AccessibilityNodeInfo, String>>()

    fun addIfMatches(root: AccessibilityNodeInfo?, fallbackWindowId: Int, fallbackPkg: String? = null) {
      if (root == null) return
      val pkg = resolveNodePackageName(root, fallbackPkg = fallbackPkg) ?: return
      val handler = PlatformHandlerRegistry.forPackageName(pkg)
      if (handler != null && handler.platform in platforms) {
        val key = if (fallbackWindowId >= 0) fallbackWindowId else System.identityHashCode(root)
        candidateRoots.putIfAbsent(key, root to pkg)
      }
    }

    val eventPkg = event?.packageName?.toString()?.takeIf { it.isNotBlank() }
    val eventWindowId = event?.windowId ?: -1

    try {
      windows.forEach { window ->
        val fallbackPkg = if (window.id == eventWindowId) eventPkg else null
        addIfMatches(window.root, window.id, fallbackPkg)
      }
    } catch (_: Throwable) {
      // Fallback below
    }

    safeRootNode()?.let { activeRoot ->
      val activeWindowId =
        try {
          activeRoot.windowId
        } catch (_: Throwable) {
          -1
        }
      val fallbackPkg = if (activeWindowId == eventWindowId) eventPkg else null
      addIfMatches(activeRoot, activeWindowId, fallbackPkg)
    }

    if (event != null) {
      val eventHandler = PlatformHandlerRegistry.forPackageName(eventPkg)
      if (eventHandler != null && eventHandler.platform in platforms) {
        try {
          event.source?.let { src ->
            var top = src
            while (true) {
              val parent =
                try {
                  top.parent
                } catch (_: Throwable) {
                  null
                } ?: break
              top = parent
            }
            val topWindowId =
              try {
                top.windowId
              } catch (_: Throwable) {
                eventWindowId
              }
            addIfMatches(top, topWindowId, eventPkg)
          }
        } catch (_: Throwable) {
          // Ignore stale event source during rapid offer transitions
        }
      }
    }

    return candidateRoots.values.toList()
  }

  private data class DetectedWindowOffer(
    val handler: PlatformAutomationHandler,
    val offer: RideOffer,
    val windowId: Int,
    val packageName: String,
  )

  private fun scanWindowsForOffers(
    event: AccessibilityEvent?,
    enabledPlatforms: Set<PlatformType>,
  ): DetectedWindowOffer? {
    val candidateRoots = collectCandidateRoots(event, enabledPlatforms)

    for ((root, pkg) in candidateRoots) {
      val handler = PlatformHandlerRegistry.forPackageName(pkg) ?: continue
      if (handler.platform !in enabledPlatforms) continue

      val windowId =
        try {
          root.windowId
        } catch (_: Throwable) {
          event?.windowId ?: -1
        }
      val snapshot = captureSnapshot(root, depth = 0)
      val offer = handler.detectOffer(snapshot)
      if (offer != null) {
        return DetectedWindowOffer(handler, offer, windowId, pkg)
      }
      val sample =
        snapshot.allVisibleTexts()
          .take(4)
          .joinToString(", ")
          .take(64)
      if (sample.isNotBlank()) {
        reportDiagnostic("${handler.platform.shortTag} seen • no offer ($sample)")
      } else {
        reportDiagnostic("${handler.platform.shortTag} seen • empty screen tree")
      }
    }
    return null
  }

  private fun findMatchingPlatformRoots(
    platform: PlatformType,
    preferredWindowId: Int = -1,
    preferredPkg: String? = null,
  ): List<AccessibilityNodeInfo> {
    val matches = LinkedHashMap<Int, AccessibilityNodeInfo>()
    fun addIfMatches(root: AccessibilityNodeInfo?, windowId: Int) {
      if (root == null) return
      val fallbackPkg = if (preferredWindowId >= 0 && windowId == preferredWindowId) preferredPkg else null
      val pkg = resolveNodePackageName(root, fallbackPkg = fallbackPkg)
      val handler = PlatformHandlerRegistry.forPackageName(pkg)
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
      val activeWindowId =
        try {
          active.windowId
        } catch (_: Throwable) {
          -1
        }
      addIfMatches(active, activeWindowId)
    }
    return matches.values.toList()
  }

  private suspend fun processDetectedOffer(
    handler: PlatformAutomationHandler,
    offer: RideOffer,
    matchedWindowId: Int,
    matchedPkg: String,
  ) {
    try {
      val config = repository.filterConfig.value
      val stats = repository.dailyStats.value

      if (!repository.masterEnabled.value || repository.isTripLockBlockingOffers()) return
      if (!connectivityMonitor.isOnlineNow() || !remoteControl.canRunAutoAcceptNow()) {
        repository.updateStatus(AutomationStatus.ERROR, "Paused: active internet and authorized account required.")
        return
      }

      repository.updateStatus(AutomationStatus.EVALUATING_OFFER)
      val evaluation = filterEngine.evaluate(offer, config, stats)

      if (!evaluation.matched) {
        repository.recordIgnoredOffer()
        val reason = evaluation.failureReasons.firstOrNull() ?: "filter mismatch"
        reportDiagnostic("${offer.platform.shortTag}: skipped ($reason)", force = true)
        if (config.stopOnDailyTarget && stats.earnedInr >= config.dailyEarningTargetInr) {
          repository.setMasterEnabled(false)
          repository.updateStatus(AutomationStatus.TARGET_REACHED)
          AutomationForegroundService.stop(this, "Daily earning target ₹${config.dailyEarningTargetInr.toInt()} reached.")
        } else {
          repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        }
        return
      }
      reportDiagnostic("${offer.platform.shortTag}: matched ₹${offer.fareInr.toInt()} • accepting", force = true)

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
        val currentRoots = findMatchingPlatformRoots(handler.platform, matchedWindowId, matchedPkg)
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
          executeAcceptTarget(handler.platform, actionTarget, matchedWindowId, matchedPkg)
        }
      if (!dispatched) {
        duplicateGuard.releaseCooldown(offer)
        repository.updateStatus(AutomationStatus.ACTIVE_MONITORING)
        return
      }

      if (config.soundAlertEnabled) {
        SoundAlertPlayer.playMatchChime()
      }

      repository.updateStatus(AutomationStatus.VERIFYING_ACCEPTANCE)
      val verification = verifyResultingScreen(handler, offer, actionTarget, matchedWindowId, matchedPkg)
      when (verification) {
        is AcceptanceVerification.ConfirmedAccepted -> {
          reportDiagnostic("${offer.platform.shortTag}: ACCEPTED ₹${offer.fareInr.toInt()}", force = true)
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
        is AcceptanceVerification.OfferStillActive -> {
          reportDiagnostic("${offer.platform.shortTag}: tap tried, offer still open", force = true)
          duplicateGuard.releaseCooldown(offer)
        }
        is AcceptanceVerification.ExpiredOrTaken -> {
          reportDiagnostic("${offer.platform.shortTag}: expired/taken (${verification.reason})", force = true)
        }
        is AcceptanceVerification.UnknownScreen -> {
          reportDiagnostic("${offer.platform.shortTag}: screen closed (unconfirmed)", force = true)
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
    preferredWindowId: Int,
    preferredPkg: String,
  ): AcceptanceVerification {
    val delays = listOf(350L, 600L, 850L)
    var lastResult: AcceptanceVerification = AcceptanceVerification.UnknownScreen("No window available")
    for ((attemptIdx, waitMs) in delays.withIndex()) {
      delay(waitMs)
      val roots = findMatchingPlatformRoots(handler.platform, preferredWindowId, preferredPkg)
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
        if (result is AcceptanceVerification.OfferStillActive) {
          val rawTarget = handler.findAcceptAction(snapshot) ?: previousTarget
          val retryTarget =
            if (attemptIdx == 1 && rawTarget is AcceptActionTarget.SlideGesture) {
              rawTarget.copy(durationMs = maxOf(rawTarget.durationMs, 520L))
            } else {
              rawTarget
            }
          withContext(Dispatchers.Main.immediate) {
            if (attemptIdx == 0 && retryTarget is AcceptActionTarget.ClickNode) {
              val clicked = performNativeNodeClick(handler.platform, retryTarget, preferredWindowId, preferredPkg)
              if (!clicked) {
                executeAcceptTarget(handler.platform, retryTarget, preferredWindowId, preferredPkg)
              }
            } else if (attemptIdx == 1) {
              executeAcceptTarget(handler.platform, retryTarget, preferredWindowId, preferredPkg)
            }
          }
          break
        }
      }
    }
    return lastResult
  }

  private fun realScreenBounds(): Pair<Float, Float> {
    val wm = getSystemService(WindowManager::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
      val b = wm.maximumWindowMetrics.bounds
      return (b.width() - 1).coerceAtLeast(1).toFloat() to (b.height() - 1).coerceAtLeast(1).toFloat()
    }
    return try {
      val dm = DisplayMetrics()
      @Suppress("DEPRECATION")
      val display =
        getSystemService(android.hardware.display.DisplayManager::class.java)
          ?.getDisplay(Display.DEFAULT_DISPLAY)
      @Suppress("DEPRECATION")
      display?.getRealMetrics(dm)
      val w = if (dm.widthPixels > 0) dm.widthPixels else resources.displayMetrics.widthPixels
      val h = if (dm.heightPixels > 0) dm.heightPixels else resources.displayMetrics.heightPixels
      (w - 1).coerceAtLeast(1).toFloat() to (h - 1).coerceAtLeast(1).toFloat()
    } catch (_: Throwable) {
      (resources.displayMetrics.widthPixels - 1).coerceAtLeast(1).toFloat() to
        (resources.displayMetrics.heightPixels - 1).coerceAtLeast(1).toFloat()
    }
  }

  private fun executeAcceptTarget(
    platform: PlatformType,
    target: AcceptActionTarget,
    preferredWindowId: Int = -1,
    preferredPkg: String? = null,
  ): Boolean {
    val (maxX, maxY) = realScreenBounds()
    return when (target) {
      is AcceptActionTarget.ClickNode -> {
        val validBounds =
          target.bounds.width() > 4 &&
            target.bounds.height() > 4 &&
            target.bounds.centerX() > 0 &&
            target.bounds.centerY() > 0

        val tappedByGesture =
          if (validBounds) {
            val tapX = target.bounds.exactCenterX().coerceIn(1f, maxX)
            val tapY = target.bounds.exactCenterY().coerceIn(1f, maxY)
            performTapGesture(
              x = tapX,
              y = tapY,
              onCancelled = {
                reportDiagnostic("${platform.shortTag}: tap cancelled • retrying native click", force = true)
                performNativeNodeClick(platform, target, preferredWindowId, preferredPkg)
              },
            )
          } else {
            false
          }

        if (tappedByGesture) {
          true
        } else {
          performNativeNodeClick(platform, target, preferredWindowId, preferredPkg)
        }
      }
      is AcceptActionTarget.SlideGesture -> {
        try {
          val startX = target.startX.coerceIn(1f, maxX)
          val startY = target.startY.coerceIn(1f, maxY)
          val endX = target.endX.coerceIn(1f, maxX)
          val endY = target.endY.coerceIn(1f, maxY)
          val path =
            Path().apply {
              moveTo(startX, startY)
              lineTo(endX, endY)
            }
          val stroke = GestureDescription.StrokeDescription(path, 0L, target.durationMs.coerceAtLeast(100L))
          val gesture = GestureDescription.Builder().addStroke(stroke).build()
          val callback =
            object : GestureResultCallback() {
              override fun onCancelled(gestureDescription: GestureDescription?) {
                reportDiagnostic("${platform.shortTag}: swipe cancelled by Android", force = true)
              }
            }
          dispatchGesture(gesture, callback, null)
        } catch (_: Throwable) {
          reportDiagnostic("${platform.shortTag}: swipe dispatch failed", force = true)
          false
        }
      }
      is AcceptActionTarget.PendingDelayed -> false
    }
  }

  private fun performNativeNodeClick(
    platform: PlatformType,
    target: AcceptActionTarget.ClickNode,
    preferredWindowId: Int = -1,
    preferredPkg: String? = null,
  ): Boolean {
    return try {
      val roots = findMatchingPlatformRoots(platform, preferredWindowId, preferredPkg)
      val node =
        roots.firstNotNullOfOrNull { root ->
          findClickableNodeByBoundsOrText(root, target.bounds, target.label)
        }
      node != null && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    } catch (_: Throwable) {
      false
    }
  }

  private fun performTapGesture(
    x: Float,
    y: Float,
    onCancelled: (() -> Unit)? = null,
  ): Boolean {
    return try {
      val path = Path().apply { moveTo(x, y) }
      val stroke = GestureDescription.StrokeDescription(path, 0L, 75L)
      val gesture = GestureDescription.Builder().addStroke(stroke).build()
      val callback =
        if (onCancelled != null) {
          object : GestureResultCallback() {
            override fun onCancelled(gestureDescription: GestureDescription?) {
              onCancelled()
            }
          }
        } else {
          null
        }
      dispatchGesture(gesture, callback, null)
    } catch (_: Throwable) {
      false
    }
  }

  private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    if (node.isClickable) return node
    var currentParent =
      try {
        node.parent
      } catch (_: Throwable) {
        null
      }
    repeat(4) {
      if (currentParent != null) {
        val parentRect = Rect()
        try {
          currentParent.getBoundsInScreen(parentRect)
          val buttonSized = parentRect.isEmpty || parentRect.height() <= 460
          if (currentParent.isClickable && buttonSized) return currentParent
          currentParent = currentParent.parent
        } catch (_: Throwable) {
          return null
        }
      }
    }
    return null
  }

  private fun isMatchingAcceptLabel(label: String, targetLabel: String): Boolean {
    if (label.equals(targetLabel, ignoreCase = true)) return true
    val normLabel = label.lowercase()
    val normTarget = targetLabel.lowercase()
    val unsafe = listOf("reject", "decline", "cancel", "ignore", "skip", "dismiss", "close")
    if (unsafe.any { normLabel.contains(it) }) return false
    if (ACCEPT_WORD_REGEX.containsMatchIn(normTarget) && ACCEPT_WORD_REGEX.containsMatchIn(normLabel)) {
      return true
    }
    val indicTokens = listOf("स्वीकार", "एक्सेप्ट", "গ্রহণ", "স্বীকার")
    return indicTokens.any { normTarget.contains(it) && normLabel.contains(it) }
  }

  private fun findClickableNodeByBoundsOrText(
    node: AccessibilityNodeInfo,
    targetBounds: Rect,
    targetLabel: String,
  ): AccessibilityNodeInfo? {
    try {
      val rect = Rect()
      node.getBoundsInScreen(rect)
      val label = node.text?.toString()?.trim() ?: node.contentDescription?.toString()?.trim()
      val boundsMatch = !targetBounds.isEmpty && rect == targetBounds
      val labelMatch = !label.isNullOrEmpty() && isMatchingAcceptLabel(label, targetLabel)

      if (boundsMatch || labelMatch) {
        findClickableAncestor(node)?.let { return it }
      }
      val count = node.childCount
      for (i in 0 until count) {
        val child = node.getChild(i) ?: continue
        val match = findClickableNodeByBoundsOrText(child, targetBounds, targetLabel)
        if (match != null) return match
      }
    } catch (_: Throwable) {
      return null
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
    try {
      node.getBoundsInScreen(bounds)
    } catch (_: Throwable) {
      // Leave empty bounds on stale node
    }
    val children =
      if (depth < MAX_TREE_DEPTH) {
        val count =
          try {
            node.childCount
          } catch (_: Throwable) {
            0
          }
        (0 until count).mapNotNull { idx ->
          val child =
            try {
              node.getChild(idx)
            } catch (_: Throwable) {
              null
            }
          child?.let { captureSnapshot(it, depth + 1) }
        }
      } else {
        emptyList()
      }

    return try {
      val contentDesc =
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
          ?: (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            node.stateDescription?.toString()?.takeIf { it.isNotBlank() }
          } else {
            null
          })
          ?: (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            node.tooltipText?.toString()?.takeIf { it.isNotBlank() }
          } else {
            null
          })
          ?: node.actionList
            ?.firstOrNull { it.id == AccessibilityNodeInfo.ACTION_CLICK }
            ?.label
            ?.toString()
            ?.takeIf { it.isNotBlank() }
      UiNodeSnapshot(
        text = node.text?.toString(),
        contentDescription = contentDesc,
        viewIdResourceName = node.viewIdResourceName,
        className = node.className?.toString(),
        isClickable = node.isClickable,
        isEnabled = node.isEnabled,
        bounds = bounds,
        children = children,
      )
    } catch (_: Throwable) {
      UiNodeSnapshot(bounds = bounds, children = children)
    }
  }

  companion object {
    private const val MAX_TREE_DEPTH = 48
    private const val TRIP_UNLOCK_GRACE_MS = 3_500L
    private val ACCEPT_WORD_REGEX = Regex("\\baccept\\b")
  }
}
