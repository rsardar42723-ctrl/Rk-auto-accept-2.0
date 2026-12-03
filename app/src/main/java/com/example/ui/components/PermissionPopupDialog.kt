package com.example.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenBorder
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PermissionChecker
import com.example.util.PermissionStatusSnapshot

@Composable
fun PermissionPopupDialog(
  permissions: PermissionStatusSnapshot,
  onRequestNotificationPermission: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  onRequestMicPermission: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  BackHandler(onBack = onDismiss)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(ObsidianVoid.copy(alpha = 0.80f))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .clickable(
          indication = null,
          interactionSource = remember { MutableInteractionSource() },
          onClick = onDismiss,
        )
        .padding(horizontal = 18.dp, vertical = 20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 460.dp)
          .clickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = {},
          )
          .testTag("permission_popup_dialog"),
      shape = RoundedCornerShape(20.dp),
      color = ObsidianCard,
      border = BorderStroke(1.2.dp, NeonGreenBorder),
      tonalElevation = 8.dp,
    ) {
      Column(
        modifier =
          Modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = NeonGreenDim,
            border = BorderStroke(1.dp, NeonGreenBorder),
          ) {
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = null,
              tint = NeonGreen,
              modifier = Modifier.padding(8.dp).size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "PERMISSIONS REQUIRED",
              style = MaterialTheme.typography.titleMedium,
              color = NeonGreen,
            )
            Text(
              text = "Grant access for ride auto-accept",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("popup_close_icon"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close permission popup",
              tint = TextMuted,
            )
          }
        }

        PopupPermissionRow(
          icon = Icons.Filled.AccessibilityNew,
          title = "Accessibility Service",
          subtitle = "Installed Apps -> RK Auto Accept 2.0 -> ON",
          granted = permissions.accessibilityEnabled,
          buttonLabel = if (permissions.accessibilityEnabled) "READY" else "ALLOW",
          tag = "popup_btn_accessibility",
          onClick = { PermissionChecker.openAccessibilitySettings(context) },
        )

        PopupPermissionRow(
          icon = Icons.Filled.Layers,
          title = "Display Over Other Apps",
          subtitle = "Floating RK icon over driver apps",
          granted = permissions.overlayGranted,
          buttonLabel = if (permissions.overlayGranted) "READY" else "ALLOW",
          tag = "popup_btn_overlay",
          onClick = { PermissionChecker.openOverlaySettings(context) },
        )

        val needsRuntimeNotification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        PopupPermissionRow(
          icon = Icons.Filled.NotificationsActive,
          title = "Notifications",
          subtitle = "Ride accepted & status alerts",
          granted = permissions.notificationGranted,
          buttonLabel = if (permissions.notificationGranted) "READY" else "ALLOW",
          tag = "popup_btn_notifications",
          onClick = {
            if (!permissions.notificationGranted && needsRuntimeNotification) {
              onRequestNotificationPermission()
            } else {
              PermissionChecker.openAppNotificationSettings(context)
            }
          },
        )

        PopupPermissionRow(
          icon = Icons.Filled.BatteryChargingFull,
          title = "Battery Unrestricted",
          subtitle = "Keeps background automation alive",
          granted = permissions.batteryOptimizationIgnored,
          buttonLabel = if (permissions.batteryOptimizationIgnored) "READY" else "SET",
          tag = "popup_btn_battery",
          onClick = { PermissionChecker.openBatteryOptimizationSettings(context) },
        )

        PopupPermissionRow(
          icon = Icons.Filled.MyLocation,
          title = "Location (GPS Route)",
          subtitle = "Optional • Track daily km & route line",
          granted = permissions.locationGranted,
          buttonLabel = if (permissions.locationGranted) "READY" else "ALLOW",
          tag = "popup_btn_location",
          onClick = onRequestLocationPermission,
        )

        PopupPermissionRow(
          icon = Icons.Filled.Mic,
          title = "Microphone (RK Voice)",
          subtitle = "Optional • Wake word 'RK' while app is open",
          granted = permissions.microphoneGranted,
          buttonLabel = if (permissions.microphoneGranted) "READY" else "ALLOW",
          tag = "popup_btn_mic",
          onClick = onRequestMicPermission,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.height(48.dp).testTag("popup_dismiss_button"),
          ) {
            Text(
              text = if (permissions.allCoreGranted) "DONE" else "LATER",
              style = MaterialTheme.typography.titleSmall,
              color = if (permissions.allCoreGranted) NeonGreen else TextMuted,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PopupPermissionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  granted: Boolean,
  buttonLabel: String,
  tag: String,
  onClick: () -> Unit,
) {
  val accent = if (granted) NeonGreen else SignalAmber
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = ObsidianCardElevated,
    border = BorderStroke(1.dp, if (granted) NeonGreen.copy(alpha = 0.45f) else TerminalDivider),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          Spacer(modifier = Modifier.width(6.dp))
          Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = if (granted) "Granted" else "Pending",
            tint = accent,
            modifier = Modifier.size(14.dp),
          )
        }
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      }
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = onClick,
        enabled = !granted,
        shape = RoundedCornerShape(10.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = NeonGreen,
            contentColor = ObsidianVoid,
            disabledContainerColor = NeonGreenDim,
            disabledContentColor = NeonGreen,
          ),
        modifier = Modifier.height(48.dp).testTag(tag),
      ) {
        Text(text = buttonLabel, style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}
