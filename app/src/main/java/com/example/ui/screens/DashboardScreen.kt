package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.RemotePolicySnapshot
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
import com.example.model.BroadcastMessage
import com.example.model.DailyRouteState
import com.example.model.DailyStats
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.ui.components.ActiveTripLockCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.DailyTargetTelemetryCard
import com.example.ui.components.MasterPowerSwitchCard
import com.example.ui.components.PlatformModuleRow
import com.example.ui.components.TodayDistanceTelemetryCard
import com.example.ui.components.TripCompletionLockToggleRow
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PermissionStatusSnapshot

@Composable
fun DashboardScreen(
  masterEnabled: Boolean,
  status: AutomationStatus,
  filterConfig: RideFilterConfig,
  dailyStats: DailyStats,
  routeState: DailyRouteState,
  tripLockState: ActiveTripLockState,
  permissions: PermissionStatusSnapshot,
  lastError: String?,
  remotePolicy: RemotePolicySnapshot = RemotePolicySnapshot(sessionAuthorized = true),
  broadcasts: List<BroadcastMessage> = emptyList(),
  onToggleMaster: () -> Unit,
  onTogglePlatform: (PlatformType) -> Unit,
  onToggleTripCompletionLock: (Boolean) -> Unit,
  onToggleRouteTracking: (Boolean) -> Unit,
  onOpenRouteMap: () -> Unit,
  onUnlockTripManually: () -> Unit,
  onOpenPermissionPopup: () -> Unit,
  onResetDailyStats: () -> Unit,
  onSignOut: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var showBroadcastDialog by remember { mutableStateOf(false) }

  if (showBroadcastDialog) {
    AlertDialog(
      onDismissRequest = { showBroadcastDialog = false },
      containerColor = ObsidianCard,
      title = {
        Text(
          text = "ADMIN ANNOUNCEMENTS",
          style = MaterialTheme.typography.titleMedium,
          color = CyberCyan,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (broadcasts.isEmpty()) {
            Text(
              text = "No active announcements right now.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          } else {
            broadcasts.take(6).forEach { msg ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianCardElevated,
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = "${msg.priorityEnum().name} • ${msg.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyberCyan,
                  )
                  Text(text = msg.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBroadcastDialog = false }) {
          Text("CLOSE", color = NeonGreen)
        }
      },
    )
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("dashboard_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "RK AUTO ACCEPT 2.0",
          style =
            MaterialTheme.typography.displaySmall.copy(
              brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
              shadow = Shadow(color = NeonGreen.copy(alpha = 0.4f), blurRadius = 14f),
            ),
          modifier = Modifier.weight(1f).testTag("brand_title"),
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.testTag("version_badge"),
          ) {
            Box(
              modifier =
                Modifier.matchParentSize()
                  .blur(8.dp)
                  .background(
                    brush =
                      Brush.horizontalGradient(
                        colors =
                          listOf(
                            CyberCyan.copy(alpha = 0.42f),
                            NeonGreen.copy(alpha = 0.34f),
                          ),
                      ),
                    shape = RoundedCornerShape(10.dp),
                  ),
            )
            Surface(
              shape = RoundedCornerShape(9.dp),
              color = ObsidianCardElevated.copy(alpha = 0.44f),
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.38f)),
            ) {
              Text(
                text = "v2.0",
                style =
                  MaterialTheme.typography.labelMedium.copy(
                    shadow = Shadow(color = CyberCyan.copy(alpha = 0.8f), blurRadius = 22f),
                  ),
                color = CyberCyan.copy(alpha = 0.90f),
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
              )
            }
          }

          IconButton(
            onClick = onSignOut,
            modifier = Modifier.size(48.dp).testTag("btn_user_sign_out"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = "Sign out",
              tint = TextSecondary,
            )
          }
        }
      }
    }

    if (remotePolicy.broadcastsEnabled && broadcasts.isNotEmpty()) {
      item {
        val latest = broadcasts.first()
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .clickable { showBroadcastDialog = true }
              .testTag("user_broadcast_banner"),
          shape = RoundedCornerShape(14.dp),
          color = CyberCyan.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Campaign,
              contentDescription = "Admin announcement",
              tint = CyberCyan,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${latest.priorityEnum().name}: ${latest.title}",
                style = MaterialTheme.typography.titleSmall,
                color = CyberCyan,
              )
              Text(
                text = latest.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
          }
        }
      }
    }

    if (!remotePolicy.autoAcceptEnabled) {
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("remote_auto_accept_disabled_banner"),
          shape = RoundedCornerShape(12.dp),
          color = SignalAmber.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f)),
        ) {
          Text(
            text = "Auto-Accept is currently paused by remote administrator settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = SignalAmber,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }

    item {
      AnimatedVisibility(visible = !permissions.allCoreGranted || lastError != null) {
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onOpenPermissionPopup)
              .testTag("permission_warning_banner"),
          shape = RoundedCornerShape(14.dp),
          color = SignalAmber.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.WarningAmber,
              contentDescription = "Setup required",
              tint = SignalAmber.copy(alpha = 0.90f),
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = lastError ?: "Permissions Incomplete (${missingSummary(permissions)})",
              style = MaterialTheme.typography.titleSmall,
              color = SignalAmber,
              modifier = Modifier.weight(1f),
            )
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = "Open permission popup",
              tint = SignalAmber.copy(alpha = 0.90f),
            )
          }
        }
      }
    }

    item {
      MasterPowerSwitchCard(
        masterEnabled = masterEnabled,
        status = status,
        onToggle = onToggleMaster,
      )
    }

    item {
      AnimatedVisibility(visible = tripLockState.active) {
        ActiveTripLockCard(
          lockState = tripLockState,
          onUnlockTrip = onUnlockTripManually,
        )
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CyberSectionHeader(
          title = "TODAY'S EARNINGS",
          trailingBadge = "GOAL ₹${filterConfig.dailyEarningTargetInr.toInt()}",
        )
        DailyTargetTelemetryCard(
          stats = dailyStats,
          dailyTargetInr = filterConfig.dailyEarningTargetInr,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = onResetDailyStats,
            modifier = Modifier.testTag("reset_stats_button"),
          ) {
            Text("RESET DAY", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
          }
        }
      }
    }

    item {
      TodayDistanceTelemetryCard(
        routeState = routeState,
        onToggleTracking = onToggleRouteTracking,
        onOpenRouteMap = onOpenRouteMap,
      )
    }

    item {
      CyberSectionHeader(title = "RIDE APPS")
    }

    items(PlatformType.entries, key = { it.name }) { platform ->
      PlatformModuleRow(
        platform = platform,
        enabled = platform in filterConfig.enabledPlatforms,
        onToggle = { onTogglePlatform(platform) },
      )
    }

    item {
      TripCompletionLockToggleRow(
        enabled = filterConfig.tripCompletionLockEnabled,
        onToggle = onToggleTripCompletionLock,
      )
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

private fun missingSummary(perms: PermissionStatusSnapshot): String {
  val missing = mutableListOf<String>()
  if (!perms.accessibilityEnabled) missing += "Accessibility"
  if (!perms.overlayGranted) missing += "Overlay"
  if (!perms.notificationGranted) missing += "Notifications"
  return if (missing.isEmpty()) "All set" else missing.joinToString(", ")
}
