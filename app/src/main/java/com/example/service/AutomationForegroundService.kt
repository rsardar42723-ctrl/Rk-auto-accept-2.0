package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.SettingsRepository
import com.example.model.AutomationStatus
import com.example.model.LogOutcome
import com.example.notify.NotificationHelper
import com.example.util.PermissionChecker
import kotlin.math.abs

class AutomationForegroundService : Service() {

  private var windowManager: WindowManager? = null
  private var floatingRkView: View? = null
  private var layoutParams: WindowManager.LayoutParams? = null
  private var stoppedByUser = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stoppedByUser = true
        val reason = intent.getStringExtra(EXTRA_STOP_REASON) ?: "Master switch turned OFF."
        NotificationHelper.notifyAutomationStoppedOrFailed(
          context = this,
          title = "RK Auto Accept 2.0 Stopped",
          reason = reason,
        )
        removeFloatingOverlay()
        stopForegroundCompat()
        stopSelf()
        return START_NOT_STICKY
      }
      else -> {
        stoppedByUser = false
        startForegroundSafely()
        showFloatingOverlayIfPermitted()
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    removeFloatingOverlay()
    val repo = SettingsRepository.getInstance(this)
    if (!stoppedByUser && repo.masterEnabled.value) {
      repo.setMasterEnabled(false)
      repo.updateStatus(AutomationStatus.ERROR, "Background service terminated by system")
      repo.appendLog(
        platform = null,
        title = "Automation Interrupted",
        detail = "Service stopped unexpectedly. Check battery optimization settings.",
        outcome = LogOutcome.SYSTEM_EVENT,
      )
      NotificationHelper.notifyAutomationStoppedOrFailed(
        context = this,
        title = "RK Automation Stopped",
        reason = "Background service was stopped by the system. Disable battery restrictions for uninterrupted operation.",
      )
    }
    super.onDestroy()
  }

  private fun startForegroundSafely() {
    val perms = PermissionChecker.inspect(this)
    val notification =
      NotificationHelper.buildForegroundNotification(
        context = this,
        accessibilityReady = perms.accessibilityEnabled,
        overlayReady = perms.overlayGranted,
      )
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceCompat.startForeground(
          this,
          NotificationHelper.NOTIFICATION_ID_FOREGROUND,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      } else {
        ServiceCompat.startForeground(
          this,
          NotificationHelper.NOTIFICATION_ID_FOREGROUND,
          notification,
          0,
        )
      }
    } catch (_: Throwable) {
      // Fallback for edge cases where foreground start is restricted
      NotificationHelper.notifyAutomationStoppedOrFailed(
        context = this,
        title = "Automation Service Warning",
        reason = "Foreground service could not be elevated on this OS state.",
      )
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun showFloatingOverlayIfPermitted() {
    if (!PermissionChecker.isOverlayPermissionGranted(this)) {
      SettingsRepository.getInstance(this).appendLog(
        platform = null,
        title = "Overlay Permission Missing",
        detail = "Floating RK icon skipped because Display Over Other Apps is denied.",
        outcome = LogOutcome.SYSTEM_EVENT,
      )
      return
    }
    if (floatingRkView != null) return

    val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
    windowManager = wm

    val sizePx = dpToPx(56f)
    val overlayType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

    val params =
      WindowManager.LayoutParams(
        sizePx,
        sizePx,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dpToPx(20f)
        y = dpToPx(180f)
      }
    layoutParams = params

    val rkBadge = createFloatingRkView()
    var initialX = 0
    var initialY = 0
    var touchStartX = 0f
    var touchStartY = 0f
    var isDrag = false

    rkBadge.setOnTouchListener { _, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          initialX = params.x
          initialY = params.y
          touchStartX = event.rawX
          touchStartY = event.rawY
          isDrag = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = (event.rawX - touchStartX).toInt()
          val dy = (event.rawY - touchStartY).toInt()
          if (abs(dx) > 10 || abs(dy) > 10) {
            isDrag = true
            params.x = initialX + dx
            params.y = initialY + dy
            try {
              wm.updateViewLayout(rkBadge, params)
            } catch (_: Throwable) {
            }
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (!isDrag) {
            openMainAppDirectly()
          }
          true
        }
        else -> false
      }
    }

    try {
      wm.addView(rkBadge, params)
      floatingRkView = rkBadge
    } catch (_: Throwable) {
      floatingRkView = null
      NotificationHelper.notifyAutomationStoppedOrFailed(
        context = this,
        title = "Overlay Failed",
        reason = "Unable to attach floating RK icon. Re-grant Display Over Other Apps permission.",
      )
    }
  }

  private fun createFloatingRkView(): View {
    val badgeBackground =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#EA07110C"))
        setStroke(dpToPx(2.5f), Color.parseColor("#00FF66"))
      }

    return TextView(this).apply {
      text = "RK"
      gravity = Gravity.CENTER
      setTextColor(Color.parseColor("#00FF66"))
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      background = badgeBackground
      elevation = dpToPx(10f).toFloat()
      contentDescription = "RK Auto Accept floating button. Tap to open app."
    }
  }

  private fun openMainAppDirectly() {
    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        flags =
          Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    try {
      startActivity(launchIntent)
    } catch (_: Throwable) {
    }
  }

  private fun removeFloatingOverlay() {
    val view = floatingRkView ?: return
    try {
      windowManager?.removeViewImmediate(view)
    } catch (_: Throwable) {
      try {
        windowManager?.removeView(view)
      } catch (_: Throwable) {
      }
    } finally {
      floatingRkView = null
    }
  }

  private fun stopForegroundCompat() {
    try {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    } catch (_: Throwable) {
    }
  }

  private fun dpToPx(dp: Float): Int {
    return TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      dp,
      resources.displayMetrics,
    ).toInt()
  }

  companion object {
    const val ACTION_START = "com.rk.autoaccept.action.START_AUTOMATION"
    const val ACTION_STOP = "com.rk.autoaccept.action.STOP_AUTOMATION"
    const val EXTRA_STOP_REASON = "extra_stop_reason"

    fun start(context: Context) {
      val intent =
        Intent(context, AutomationForegroundService::class.java).apply {
          action = ACTION_START
        }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Throwable) {
      }
    }

    fun stop(context: Context, reason: String? = null) {
      val intent =
        Intent(context, AutomationForegroundService::class.java).apply {
          action = ACTION_STOP
          if (reason != null) putExtra(EXTRA_STOP_REASON, reason)
        }
      try {
        context.startService(intent)
      } catch (_: Throwable) {
      }
    }
  }
}
