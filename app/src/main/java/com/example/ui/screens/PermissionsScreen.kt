package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.CyberSectionHeader
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot

@Composable
fun PermissionsScreen(
  permissions: PermissionStatusSnapshot,
  onRequestNotificationPermission: () -> Unit,
  onRefreshPermissions: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CyberSectionHeader(
          title = "SYSTEM PERMISSIONS",
          subtitle = "Android 7.0 – 15+ compatibility",
        )
      }
    }

    item {
      PermissionCard(
        icon = Icons.Filled.AccessibilityNew,
        title = "1. Accessibility Service",
        granted = permissions.accessibilityEnabled,
        description =
          "Required to read visible fare, pickup distance, trip distance, and tap/slide Accept inside Rapido Captain, Uber Driver, and Porter Partner.",
        instructions =
          "Steps: Open Accessibility Settings -> Installed / Downloaded Apps -> Select 'RK Auto Accept 2.0' -> Toggle ON.",
        actionLabel = if (permissions.accessibilityEnabled) "OPEN SETTINGS" else "ENABLE ACCESSIBILITY",
        onAction = { PermissionChecker.openAccessibilitySettings(context) },
        tag = "btn_perm_accessibility",
      )
    }

    item {
      PermissionCard(
        icon = Icons.Filled.Layers,
        title = "2. Display Over Other Apps",
        granted = permissions.overlayGranted,
        description =
          "Required on Android 8+ / 12+ to display the floating 'RK' badge over driver apps while Master Automation is ON.",
        instructions =
          "Steps: Tap below -> Find 'RK Auto Accept 2.0' -> Allow display over other apps.",
        actionLabel = if (permissions.overlayGranted) "MANAGE OVERLAY" else "GRANT OVERLAY",
        onAction = { PermissionChecker.openOverlaySettings(context) },
        tag = "btn_perm_overlay",
      )
    }

    item {
      val needsRuntimePrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
      PermissionCard(
        icon = Icons.Filled.NotificationsActive,
        title = "3. Notifications (Android 13+)",
        granted = permissions.notificationGranted,
        description =
          "Shows persistent Armed status, verified Ride Accepted confirmations, and alerts if automation stops or fails.",
        instructions =
          if (needsRuntimePrompt) {
            "Android 13+ requires runtime notification permission. If previously denied, open App Notification Settings."
          } else {
            "Notifications are enabled automatically on Android 12 and below."
          },
        actionLabel =
          if (permissions.notificationGranted) "NOTIFICATION SETTINGS" else "ALLOW NOTIFICATIONS",
        onAction = {
          if (!permissions.notificationGranted && needsRuntimePrompt) {
            onRequestNotificationPermission()
          } else {
            PermissionChecker.openAppNotificationSettings(context)
          }
        },
        tag = "btn_perm_notifications",
      )
    }

    item {
      PermissionCard(
        icon = Icons.Filled.BatteryChargingFull,
        title = "4. Battery Optimization Exemption",
        granted = permissions.batteryOptimizationIgnored,
        description =
          "Recommended on Android 12+ (MIUI, OneUI, ColorOS, Pixel) so background foreground service & overlay are not killed.",
        instructions =
          "Steps: Open Battery Settings -> Search 'RK Auto Accept 2.0' -> Select 'Unrestricted' / 'Don't optimize'.",
        actionLabel = "BATTERY SETTINGS",
        onAction = { PermissionChecker.openBatteryOptimizationSettings(context) },
        tag = "btn_perm_battery",
      )
    }

    item {
      OutlinedButton(
        onClick = onRefreshPermissions,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_refresh_permissions"),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
      ) {
        Text("RE-SCAN PERMISSION STATUS", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text(
            text = "TRANSPARENCY & COMPATIBILITY NOTES",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "• Uses only public Android AccessibilityService APIs (no root, no hidden APIs).\n" +
                "• Android 12+ Restricted Settings: If Accessibility toggle is greyed out after sideloading APK, open App Info -> 3-dot menu -> Allow restricted settings.\n" +
                "• Real Rapido Captain, Uber Driver, and Porter Partner UIs can change across app updates and must be tested directly on your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun PermissionCard(
  icon: ImageVector,
  title: String,
  granted: Boolean,
  description: String,
  instructions: String,
  actionLabel: String,
  onAction: () -> Unit,
  tag: String,
) {
  val statusColor = if (granted) NeonGreen else SignalAmber
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = if (granted) NeonGreenDim else SignalAmber.copy(alpha = 0.14f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
              contentDescription = if (granted) "Granted" else "Pending",
              tint = statusColor,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (granted) "READY" else "REQUIRED",
              style = MaterialTheme.typography.labelSmall,
              color = statusColor,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      Spacer(modifier = Modifier.height(6.dp))
      Text(text = instructions, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      Spacer(modifier = Modifier.height(12.dp))

      Button(
        onClick = onAction,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag(tag),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (granted) ObsidianVoid else NeonGreen,
            contentColor = if (granted) NeonGreen else ObsidianVoid,
          ),
        border = if (granted) BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f)) else null,
      ) {
        Text(text = actionLabel, style = MaterialTheme.typography.titleSmall)
      }
    }
  }
}
