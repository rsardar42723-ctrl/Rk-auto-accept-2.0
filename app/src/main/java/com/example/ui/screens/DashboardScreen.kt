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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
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
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.util.PermissionStatusSnapshot
import com.example.voice.VoiceStatus
import com.example.voice.VoiceUiState

@Composable
fun DashboardScreen(
  masterEnabled: Boolean,
  status: AutomationStatus,
  filterConfig: RideFilterConfig,
  dailyStats: DailyStats,
  routeState: DailyRouteState,
  tripLockState: ActiveTripLockState,
  permissions: PermissionStatusSnapshot,
  voiceState: VoiceUiState,
  lastError: String?,
  onToggleMaster: () -> Unit,
  onToggleVoice: () -> Unit,
  onTogglePlatform: (PlatformType) -> Unit,
  onToggleTripCompletionLock: (Boolean) -> Unit,
  onToggleRouteTracking: (Boolean) -> Unit,
  onOpenRouteMap: () -> Unit,
  onUnlockTripManually: () -> Unit,
  onOpenPermissionPopup: () -> Unit,
  onResetDailyStats: () -> Unit,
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
        Column(modifier = Modifier.weight(1f)) {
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
            text = "UBER • PORTER • RAPIDO • YATRI • OLA",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val voiceActive = voiceState.enabled || voiceState.singleTurnActive
          val chipAccent =
            when (voiceState.status) {
              VoiceStatus.LISTENING_SINGLE,
              VoiceStatus.AWAITING_COMMAND,
              VoiceStatus.SPEAKING -> NeonGreen
              VoiceStatus.LISTENING_WAKE_WORD -> CyberCyan
              VoiceStatus.PERMISSION_REQUIRED,
              VoiceStatus.UNAVAILABLE -> SignalAmber
              VoiceStatus.OFF -> TextMuted
            }
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleVoice)
                .testTag("voice_status_chip"),
          ) {
            if (voiceActive) {
              Box(
                modifier =
                  Modifier.matchParentSize()
                    .blur(8.dp)
                    .background(
                      brush =
                        Brush.horizontalGradient(
                          colors =
                            listOf(
                              chipAccent.copy(alpha = 0.42f),
                              NeonGreen.copy(alpha = 0.28f),
                            ),
                        ),
                      shape = RoundedCornerShape(10.dp),
                    ),
              )
            }
            Surface(
              shape = RoundedCornerShape(9.dp),
              color = ObsidianCardElevated.copy(alpha = 0.56f),
              border = BorderStroke(1.dp, chipAccent.copy(alpha = if (voiceActive) 0.55f else 0.35f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = if (voiceActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                  contentDescription = if (voiceActive) "RK Voice ON" else "RK Voice OFF",
                  tint = chipAccent,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text =
                    when (voiceState.status) {
                      VoiceStatus.SPEAKING -> "RK"
                      VoiceStatus.LISTENING_SINGLE -> "TALK"
                      VoiceStatus.AWAITING_COMMAND -> "GO"
                      VoiceStatus.LISTENING_WAKE_WORD -> "RK"
                      VoiceStatus.PERMISSION_REQUIRED -> "MIC"
                      VoiceStatus.UNAVAILABLE -> "N/A"
                      VoiceStatus.OFF -> "MIC"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = chipAccent,
                )
              }
            }
          }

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
          title = "DAILY TELEMETRY",
          trailingBadge = "TARGET ₹${filterConfig.dailyEarningTargetInr.toInt()}",
        )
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
      TodayDistanceTelemetryCard(
        routeState = routeState,
        locationGranted = permissions.locationGranted,
        onToggleTracking = onToggleRouteTracking,
        onOpenRouteMap = onOpenRouteMap,
      )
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
