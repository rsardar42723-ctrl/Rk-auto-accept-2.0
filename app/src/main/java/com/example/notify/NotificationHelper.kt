package com.example.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.RideOffer
import kotlin.math.roundToInt

object NotificationHelper {
  const val CHANNEL_STATUS = "rk_automation_status"
  const val CHANNEL_ALERTS = "rk_ride_alerts"
  const val NOTIFICATION_ID_FOREGROUND = 1001
  const val NOTIFICATION_ID_ROUTE_TRACKING = 1002
  private const val NOTIFICATION_ID_RIDE_BASE = 2000
  private const val NOTIFICATION_ID_STATE = 3001
  private const val NOTIFICATION_ID_BROADCAST_BASE = 4000
  private const val NOTIFICATION_ID_OTP = 5001

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    val statusChannel =
      NotificationChannel(
        CHANNEL_STATUS,
        "Automation Status",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Persistent status while RK Auto Accept 2.0 is armed"
        setShowBadge(false)
      }

    val alertChannel =
      NotificationChannel(
        CHANNEL_ALERTS,
        "Ride & System Alerts",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Notifications when a ride is verified accepted or automation stops/fails"
      }

    manager.createNotificationChannel(statusChannel)
    manager.createNotificationChannel(alertChannel)
  }

  fun buildForegroundNotification(
    context: Context,
    accessibilityReady: Boolean,
    overlayReady: Boolean,
  ): Notification {
    ensureChannels(context)
    val contentIntent = mainActivityPendingIntent(context)
    val statusText =
      when {
        !accessibilityReady -> "Armed • Enable Accessibility Service to scan offers"
        !overlayReady -> "Armed • Overlay permission missing (floating RK hidden)"
        else -> "Armed • Monitoring selected ride apps"
      }

    return NotificationCompat.Builder(context, CHANNEL_STATUS)
      .setSmallIcon(R.drawable.ic_stat_rk)
      .setContentTitle("RK AUTO ACCEPT 2.0 • ACTIVE")
      .setContentText(statusText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(contentIntent)
      .build()
  }

  fun buildRouteTrackingNotification(
    context: Context,
    distanceKm: Double,
  ): Notification {
    ensureChannels(context)
    val contentIntent = mainActivityPendingIntent(context)
    val kmText = String.format(java.util.Locale.US, "%.2f km", distanceKm)
    return NotificationCompat.Builder(context, CHANNEL_STATUS)
      .setSmallIcon(R.drawable.ic_stat_rk)
      .setContentTitle("RK ROUTE TRACKER • $kmText TODAY")
      .setContentText("Recording GPS route line and daily distance")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(contentIntent)
      .build()
  }

  fun notifyRideAccepted(
    context: Context,
    offer: RideOffer,
    verificationNote: String,
    isSimulated: Boolean = false,
  ) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)

    val prefix = if (isSimulated) "[SIMULATED] " else ""
    val title = "${prefix}Ride Accepted • ${offer.platform.displayName}"
    val body =
      "₹${offer.fareInr.roundToInt()} (${offer.bookingType}) • $verificationNote"

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_rk)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(mainActivityPendingIntent(context))
        .build()

    safeNotify(context, NOTIFICATION_ID_RIDE_BASE + (System.currentTimeMillis() % 500).toInt(), notification)
  }

  fun notifyAutomationStoppedOrFailed(
    context: Context,
    title: String,
    reason: String,
  ) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_rk)
        .setContentTitle(title)
        .setContentText(reason)
        .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(mainActivityPendingIntent(context))
        .build()

    safeNotify(context, NOTIFICATION_ID_STATE, notification)
  }

  fun notifyAdminBroadcast(
    context: Context,
    title: String,
    message: String,
  ) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_rk)
        .setContentTitle("RK Broadcast • $title")
        .setContentText(message)
        .setStyle(NotificationCompat.BigTextStyle().bigText(message))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(mainActivityPendingIntent(context))
        .build()

    safeNotify(context, NOTIFICATION_ID_BROADCAST_BASE + (System.currentTimeMillis() % 400).toInt(), notification)
  }

  fun notifyOtpVerificationCode(
    context: Context,
    otpCode: String,
  ) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)

    val body = "Your RK Auto Accept 2.0 verification code is: $otpCode"
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_rk)
        .setContentTitle("Verification Code Ready")
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(mainActivityPendingIntent(context))
        .build()

    safeNotify(context, NOTIFICATION_ID_OTP, notification)
  }

  private fun mainActivityPendingIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    return PendingIntent.getActivity(context, 0, intent, flags)
  }

  private fun canPostNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  }

  private fun safeNotify(context: Context, id: Int, notification: Notification) {
    try {
      NotificationManagerCompat.from(context).notify(id, notification)
    } catch (_: SecurityException) {
      // Permission was revoked between check and notify
    } catch (_: Throwable) {
      // Never crash on notification subsystem errors
    }
  }
}
