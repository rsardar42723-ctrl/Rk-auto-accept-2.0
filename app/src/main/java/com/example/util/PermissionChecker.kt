package com.example.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.accessibility.RideAccessibilityService

data class PermissionStatusSnapshot(
  val accessibilityEnabled: Boolean,
  val overlayGranted: Boolean,
  val notificationGranted: Boolean,
  val batteryOptimizationIgnored: Boolean,
  val locationGranted: Boolean = false,
  val microphoneGranted: Boolean = false,
) {
  val allCoreGranted: Boolean
    get() = accessibilityEnabled && overlayGranted && notificationGranted
}

object PermissionChecker {

  fun inspect(context: Context): PermissionStatusSnapshot {
    return PermissionStatusSnapshot(
      accessibilityEnabled = isAccessibilityServiceEnabled(context),
      overlayGranted = isOverlayPermissionGranted(context),
      notificationGranted = isNotificationPermissionGranted(context),
      batteryOptimizationIgnored = isBatteryOptimizationIgnored(context),
      locationGranted = isLocationPermissionGranted(context),
      microphoneGranted = isMicrophonePermissionGranted(context),
    )
  }

  fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return try {
      val enabledServices =
        Settings.Secure.getString(
          context.contentResolver,
          Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

      val expected = ComponentName(context, RideAccessibilityService::class.java)
      enabledServices.split(':').any { raw ->
        val parsed = ComponentName.unflattenFromString(raw.trim())
        parsed == expected
      }
    } catch (_: Throwable) {
      false
    }
  }

  fun isOverlayPermissionGranted(context: Context): Boolean {
    return try {
      Settings.canDrawOverlays(context)
    } catch (_: Throwable) {
      false
    }
  }

  fun isNotificationPermissionGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun isLocationPermissionGranted(context: Context): Boolean {
    val fine =
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  fun isMicrophonePermissionGranted(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun isBatteryOptimizationIgnored(context: Context): Boolean {
    return try {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
      pm.isIgnoringBatteryOptimizations(context.packageName)
    } catch (_: Throwable) {
      false
    }
  }

  fun openAccessibilitySettings(context: Context) {
    launchSettingsIntent(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
  }

  fun openOverlaySettings(context: Context) {
    val intent =
      Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      )
    launchSettingsIntent(context, intent) {
      launchSettingsIntent(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    }
  }

  fun openBatteryOptimizationSettings(context: Context) {
    launchSettingsIntent(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
  }

  fun openAppDetailsSettings(context: Context) {
    val intent =
      Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
      )
    launchSettingsIntent(context, intent)
  }

  fun openAppNotificationSettings(context: Context) {
    val intent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.parse("package:${context.packageName}"),
        )
      }
    launchSettingsIntent(context, intent)
  }

  private fun launchSettingsIntent(
    context: Context,
    intent: Intent,
    fallback: (() -> Unit)? = null,
  ) {
    try {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    } catch (_: Throwable) {
      fallback?.invoke()
    }
  }
}
