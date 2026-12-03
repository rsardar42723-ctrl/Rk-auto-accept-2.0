package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActiveTripLockState
import com.example.model.ActivityLogEntry
import com.example.model.AutomationStatus
import com.example.model.DailyStats
import com.example.model.LogOutcome
import com.example.model.PlatformType
import com.example.model.RideFilterConfig
import com.example.ui.components.ActiveTripLockCard
import com.example.ui.components.CyberSectionHeader
import com.example.ui.components.DailyTargetTelemetryCard
import com.example.ui.components.MasterPowerSwitchCard
import com.example.ui.components.PlatformModuleRow
import com.example.ui.components.TripCompletionLockToggleRow
import com.example.ui.theme.AlertCrimson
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
  masterEnabled: Boolean,
  status: AutomationStatus,
  filterConfig: RideFilterConfig,
  dailyStats: DailyStats,
  tripLockState: ActiveTripLockState,
  permissions: PermissionStatusSnapshot,
  activityLog: List<ActivityLogEntry>,
  lastError: String?,
  onToggleMaster: () -> Unit,
  onTogglePlatform: (PlatformType) -> Unit,
  onToggleTripCompletionLock: (Boolean) -> Unit,
  onUnlockTripManually: () -> Unit,
  onOpenPermissionPopup: () -> Unit,
  onResetDailyStats: () -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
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
        Column {
          Text(
            text = "RK AUTO ACCEPT 2.0",
            style =
              MaterialTheme.typography.displaySmall.copy(
                brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
                shadow = Shadow(color = NeonGreen.copy(alpha = 0.4f), blurRadius = 14f),
              ),
            modifier = Modifier.testTag("brand_title"),
          )
          Text(
            text = "DISPATCH KERNEL // UBER • PORTER",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = ObsidianCardElevated,
          border = BorderStroke(1.dp, TerminalDivider),
        ) {
          Text(
            text = "v2.0",
            style = MaterialTheme.typography.labelMedium,
            color = CyberCyan,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
              tint = SignalAmber,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = lastError ?: "Permissions Incomplete (${missingSummary(permissions)})",
                style = MaterialTheme.typography.titleSmall,
                color = SignalAmber,
              )
              Text(
                text = "Tap to open permission popup",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
            Icon(
              imageVector = Icons.Filled.Shield,
              contentDescription = "Open permission popup",
              tint = SignalAmber,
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
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CyberSectionHeader(
            title = "DAILY TELEMETRY",
            trailingBadge = "TARGET ₹${filterConfig.dailyEarningTargetInr.toInt()}",
          )
        }
        DailyTargetTelemetryCard(
          stats = dailyStats,
          dailyTargetInr = filterConfig.dailyEarningTargetInr,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              "Active Filters: ≥₹${filterConfig.minFareInr.toInt()} • ≤${filterConfig.maxPickupDistanceKm}km pickup • ≥₹${filterConfig.minEarningPerKmInr.toInt()}/km",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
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
      CyberSectionHeader(
        title = "PLATFORM MODULES",
        subtitle = "${filterConfig.enabledPlatforms.size} of ${PlatformType.entries.size} armed",
      )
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

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CyberSectionHeader(
          title = "TERMINAL ACTIVITY FEED",
          trailingBadge = "${activityLog.size} EVENTS",
        )
        if (activityLog.isNotEmpty()) {
          IconButton(
            onClick = onClearLogs,
            modifier = Modifier.testTag("clear_logs_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteSweep,
              contentDescription = "Clear telemetry log",
              tint = TextMuted,
            )
          }
        }
      }
    }

    if (activityLog.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianCard),
          border = BorderStroke(1.dp, TerminalDivider),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = "NO DISPATCH EVENTS RECORDED",
              style = MaterialTheme.typography.titleSmall,
              color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                "Arm the Master Switch to monitor incoming ride offers from Uber Driver and Porter Partner.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
        }
      }
    } else {
      items(activityLog, key = { it.id }) { entry ->
        ActivityLogCard(entry = entry)
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun ActivityLogCard(entry: ActivityLogEntry) {
  val accent =
    when (entry.outcome) {
      LogOutcome.ACCEPTED_VERIFIED -> NeonGreen
      LogOutcome.IGNORED_FILTER -> SignalAmber
      LogOutcome.IGNORED_DUPLICATE -> CyberCyan
      LogOutcome.UNVERIFIED_OR_EXPIRED -> AlertCrimson
      LogOutcome.SYSTEM_EVENT -> TextSecondary
    }
  val timeText = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(entry.timestampMs))

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = ObsidianCard,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            buildString {
              entry.platform?.let { append("${it.shortTag} • ") }
              append(entry.title)
            },
          style = MaterialTheme.typography.titleSmall,
          color = accent,
        )
        Text(text = timeText, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = entry.detail,
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )
    }
  }
}

private fun missingSummary(perms: PermissionStatusSnapshot): String {
  val missing = mutableListOf<String>()
  if (!perms.accessibilityEnabled) missing += "Accessibility"
  if (!perms.overlayGranted) missing += "Overlay"
  if (!perms.notificationGranted) missing += "Notifications"
  return if (missing.isEmpty()) "All set" else missing.joinToString(", ")
}
