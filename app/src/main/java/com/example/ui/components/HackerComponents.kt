package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ActiveTripLockState
import com.example.model.AutomationStatus
import com.example.model.DailyRouteState
import com.example.model.DailyStats
import com.example.model.PlatformType
import java.util.Locale
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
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
import kotlin.math.roundToInt

@Composable
fun CyberGridBackground(modifier: Modifier = Modifier) {
  val infiniteTransition = rememberInfiniteTransition(label = "cyber_scan")
  val scanProgress by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
      label = "scan_line",
    )

  Canvas(modifier = modifier.fillMaxSize()) {
    drawRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(ObsidianVoid, Color(0xFF07110B), ObsidianVoid),
        ),
    )

    val stepPx = 36.dp.toPx()
    val gridColor = NeonGreen.copy(alpha = 0.045f)
    var x = 0f
    while (x < size.width) {
      drawLine(gridColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 1f)
      x += stepPx
    }
    var y = 0f
    while (y < size.height) {
      drawLine(gridColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
      y += stepPx
    }

    val scanY = size.height * scanProgress
    drawRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(Color.Transparent, NeonGreen.copy(alpha = 0.07f), Color.Transparent),
          startY = scanY - 60f,
          endY = scanY + 60f,
        ),
    )
  }
}

@Composable
fun MasterPowerSwitchCard(
  masterEnabled: Boolean,
  status: AutomationStatus,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "master_pulse")
  val pulse by
    infiniteTransition.animateFloat(
      initialValue = 0.88f,
      targetValue = 1.06f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse_ring",
    )

  val accentColor by
    animateColorAsState(
      targetValue =
        when {
          !masterEnabled -> TextMuted
          status == AutomationStatus.TRIP_LOCKED -> CyberCyan
          status == AutomationStatus.PERMISSION_REQUIRED -> SignalAmber
          status == AutomationStatus.ERROR -> AlertCrimson
          else -> NeonGreen
        },
      animationSpec = tween(260),
      label = "master_accent",
    )

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
    border = BorderStroke(1.2.dp, accentColor.copy(alpha = if (masterEnabled) 0.7f else 0.3f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "MASTER AUTOMATION CORE",
          style = MaterialTheme.typography.titleSmall,
          color = TextSecondary,
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = accentColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
        ) {
          Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(144.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .testTag("master_power_toggle")
            .semantics {
              contentDescription =
                if (masterEnabled) "Master automation is ON. Tap to turn OFF."
                else "Master automation is OFF. Tap to turn ON."
            },
      ) {
        Box(
          modifier =
            Modifier.size(134.dp)
              .blur(12.dp)
              .background(
                brush =
                  Brush.radialGradient(
                    colors =
                      listOf(
                        accentColor.copy(alpha = if (masterEnabled) 0.36f else 0.12f),
                        Color.Transparent,
                      ),
                  ),
                shape = CircleShape,
              ),
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
          val radius = size.minDimension / 2f
          if (masterEnabled) {
            drawCircle(
              color = accentColor.copy(alpha = 0.14f),
              radius = radius * 0.94f * (pulse.coerceAtMost(1.0f)),
            )
            drawCircle(
              color = accentColor.copy(alpha = 0.45f),
              radius = radius * 0.84f,
              style = Stroke(width = 3.dp.toPx()),
            )
          } else {
            drawCircle(
              color = TerminalDivider,
              radius = radius * 0.84f,
              style = Stroke(width = 2.dp.toPx()),
            )
          }
          drawCircle(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    if (masterEnabled) accentColor.copy(alpha = 0.25f) else ObsidianCardElevated,
                    ObsidianVoid,
                  ),
              ),
            radius = radius * 0.72f,
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(contentAlignment = Alignment.Center) {
            Box(
              modifier =
                Modifier.size(54.dp)
                  .blur(10.dp)
                  .background(
                    brush =
                      Brush.radialGradient(
                        colors =
                          listOf(
                            accentColor.copy(alpha = if (masterEnabled) 0.55f else 0.20f),
                            Color.Transparent,
                          ),
                      ),
                    shape = CircleShape,
                  ),
            )
            Icon(
              imageVector = Icons.Filled.PowerSettingsNew,
              contentDescription = null,
              tint = accentColor.copy(alpha = 0.88f),
              modifier = Modifier.size(40.dp),
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = if (masterEnabled) "ON" else "OFF",
            style =
              MaterialTheme.typography.headlineSmall.copy(
                shadow =
                  if (masterEnabled) {
                    Shadow(color = accentColor.copy(alpha = 0.65f), blurRadius = 16f)
                  } else {
                    Shadow.None
                  },
              ),
            color = accentColor,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text =
          when {
            !masterEnabled -> "Tap core switch to arm accessibility monitor & floating RK badge"
            status == AutomationStatus.TRIP_LOCKED ->
              "1 ride accepted • Auto-accept paused until current trip finishes"
            else -> "Floating RK icon armed • Tap RK anytime to return here"
          },
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
  }
}

@Composable
fun ActiveTripLockCard(
  lockState: ActiveTripLockState,
  onUnlockTrip: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("active_trip_lock_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated),
    border = BorderStroke(1.2.dp, CyberCyan.copy(alpha = 0.7f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(30.dp)
                .blur(8.dp)
                .background(CyberCyan.copy(alpha = 0.35f), shape = CircleShape),
          )
          Icon(
            imageVector = Icons.Filled.LockClock,
            contentDescription = null,
            tint = CyberCyan.copy(alpha = 0.90f),
            modifier = Modifier.size(22.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "ACTIVE TRIP LOCKED",
          style =
            MaterialTheme.typography.titleSmall.copy(
              shadow = Shadow(color = CyberCyan.copy(alpha = 0.5f), blurRadius = 10f),
            ),
          color = CyberCyan,
        )
      }

      Text(
        text =
          buildString {
            append(lockState.platform?.displayName ?: "Driver App")
            if (lockState.fareInr > 0.0) append(" • ₹${lockState.fareInr.roundToInt()}")
            append(" in progress. New ride offers are paused until this trip finishes.")
          },
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )

      Button(
        onClick = onUnlockTrip,
        shape = RoundedCornerShape(12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = CyberCyan,
            contentColor = ObsidianVoid,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_unlock_trip"),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "TRIP FINISHED — RESUME AUTO ACCEPT",
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}

@Composable
fun TripCompletionLockToggleRow(
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .clickable { onToggle(!enabled) }
        .testTag("toggle_trip_completion_lock"),
    shape = RoundedCornerShape(14.dp),
    color = if (enabled) ObsidianCardElevated else ObsidianCard,
    border = BorderStroke(1.dp, if (enabled) CyberCyan.copy(alpha = 0.55f) else TerminalDivider),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(34.dp)) {
        Box(
          modifier =
            Modifier.size(30.dp)
              .blur(8.dp)
              .background(
                color = if (enabled) CyberCyan.copy(alpha = 0.32f) else TextMuted.copy(alpha = 0.14f),
                shape = CircleShape,
              ),
        )
        Icon(
          imageVector = Icons.Filled.LockClock,
          contentDescription = null,
          tint = if (enabled) CyberCyan.copy(alpha = 0.88f) else TextMuted.copy(alpha = 0.80f),
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Pause After 1 Accept (Trip Lock)",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
        )
        Text(
          text = "Holds in trip mode until trip finishes, then auto-resumes",
          style = MaterialTheme.typography.bodyMedium,
          color = TextMuted,
        )
      }
      Switch(
        checked = enabled,
        onCheckedChange = onToggle,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = ObsidianVoid,
            checkedTrackColor = CyberCyan,
            uncheckedThumbColor = TextMuted,
            uncheckedTrackColor = ObsidianVoid,
            uncheckedBorderColor = TerminalDivider,
          ),
      )
    }
  }
}

@Composable
fun DailyTargetTelemetryCard(
  stats: DailyStats,
  dailyTargetInr: Double,
  modifier: Modifier = Modifier,
) {
  val target = dailyTargetInr.coerceAtLeast(1.0)
  val rawProgress = (stats.earnedInr / target).toFloat().coerceIn(0f, 1f)
  val animatedProgress by
    animateFloatAsState(
      targetValue = rawProgress,
      animationSpec = spring(stiffness = 220f),
      label = "daily_progress",
    )

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
    border = BorderStroke(1.dp, NeonGreenBorder.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val strokeWidth = 8.dp.toPx()
          drawArc(
            color = TerminalDivider,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
          drawArc(
            color = NeonGreen,
            startAngle = -90f,
            sweepAngle = 360f * animatedProgress,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
        }
        Text(
          text = "${(animatedProgress * 100).roundToInt()}%",
          style = MaterialTheme.typography.titleSmall,
          color = NeonGreen,
        )
      }

      Spacer(modifier = Modifier.width(16.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "DAILY EARNING TARGET",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "₹${stats.earnedInr.roundToInt()} / ₹${dailyTargetInr.roundToInt()}",
          style =
            MaterialTheme.typography.headlineSmall.copy(
              shadow = Shadow(color = NeonGreen.copy(alpha = 0.35f), blurRadius = 10f),
            ),
          color = TextPrimary,
          modifier = Modifier.testTag("daily_earnings_text"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          MetricPill(
            label = "ACCEPTED",
            value = stats.acceptedCount.toString(),
            accent = NeonGreen,
            tag = "accepted_count_text",
          )
          MetricPill(
            label = "IGNORED",
            value = stats.ignoredCount.toString(),
            accent = CyberCyan,
            tag = "ignored_count_text",
          )
        }
      }
    }
  }
}

@Composable
private fun MetricPill(
  label: String,
  value: String,
  accent: Color,
  tag: String,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = ObsidianCardElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "$label: ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        color = accent,
        modifier = Modifier.testTag(tag),
      )
    }
  }
}

@Composable
fun PlatformModuleRow(
  platform: PlatformType,
  enabled: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val icon =
    when (platform) {
      PlatformType.UBER_DRIVER -> Icons.Filled.DirectionsCar
      PlatformType.PORTER_PARTNER -> Icons.Filled.LocalShipping
      PlatformType.RAPIDO_CAPTAIN -> Icons.Filled.TwoWheeler
      PlatformType.YATRI_SATHI -> Icons.Filled.LocalTaxi
      PlatformType.OLA_DRIVER -> Icons.Filled.LocalTaxi
    }
  val capabilityText =
    when (platform) {
      PlatformType.UBER_DRIVER -> "Standard Accept & Trip Radar Match • Verified Screen"
      PlatformType.PORTER_PARTNER -> "Accept Order & Swipe Slider • 2W / 3W / Mini Truck"
      PlatformType.RAPIDO_CAPTAIN -> "Accept & Slide to Accept • Bike / Auto / Cab / Parcel"
      PlatformType.YATRI_SATHI -> "Accept Ride & Slide • Auto / Cab / Kolkata Driver"
      PlatformType.OLA_DRIVER -> "Accept & Slide Booking • Mini / Sedan / Auto / Bike"
    }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onToggle)
        .testTag("platform_toggle_${platform.name.lowercase()}"),
    shape = RoundedCornerShape(14.dp),
    color = if (enabled) ObsidianCardElevated else ObsidianCard,
    border =
      BorderStroke(
        1.dp,
        if (enabled) NeonGreen.copy(alpha = 0.55f) else TerminalDivider,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
        Box(
          modifier =
            Modifier.size(42.dp)
              .blur(9.dp)
              .background(
                brush =
                  Brush.radialGradient(
                    colors =
                      listOf(
                        if (enabled) NeonGreen.copy(alpha = 0.38f) else TextMuted.copy(alpha = 0.14f),
                        Color.Transparent,
                      ),
                  ),
                shape = RoundedCornerShape(12.dp),
              ),
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (enabled) NeonGreenDim.copy(alpha = 0.45f) else ObsidianVoid.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, if (enabled) NeonGreen.copy(alpha = 0.35f) else TerminalDivider.copy(alpha = 0.5f)),
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = platform.displayName,
              tint = if (enabled) NeonGreen.copy(alpha = 0.88f) else TextMuted.copy(alpha = 0.80f),
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = platform.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (enabled) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (enabled) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = "Enabled",
              tint = NeonGreen.copy(alpha = 0.86f),
              modifier = Modifier.size(15.dp),
            )
          }
        }
        Text(
          text = capabilityText,
          style = MaterialTheme.typography.bodyMedium,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Switch(
        checked = enabled,
        onCheckedChange = { onToggle() },
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = ObsidianVoid,
            checkedTrackColor = NeonGreen,
            uncheckedThumbColor = TextMuted,
            uncheckedTrackColor = ObsidianVoid,
            uncheckedBorderColor = TerminalDivider,
          ),
      )
    }
  }
}

@Composable
fun CyberSectionHeader(
  title: String,
  subtitle: String? = null,
  trailingBadge: String? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp)) {
        Box(
          modifier =
            Modifier.size(22.dp)
              .blur(7.dp)
              .background(NeonGreen.copy(alpha = 0.35f), shape = CircleShape),
        )
        Icon(
          imageVector = Icons.Filled.Bolt,
          contentDescription = null,
          tint = NeonGreen.copy(alpha = 0.88f),
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Column {
        Text(
          text = title,
          style =
            MaterialTheme.typography.titleSmall.copy(
              shadow = Shadow(color = NeonGreen.copy(alpha = 0.25f), blurRadius = 8f),
            ),
          color = TextPrimary,
        )
        if (subtitle != null) {
          Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
      }
    }
    if (trailingBadge != null) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = NeonGreenDim,
        border = BorderStroke(1.dp, NeonGreenBorder),
      ) {
        Text(
          text = trailingBadge,
          style = MaterialTheme.typography.labelSmall,
          color = NeonGreen,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}

@Composable
fun TodayDistanceTelemetryCard(
  routeState: DailyRouteState,
  locationGranted: Boolean,
  onToggleTracking: (Boolean) -> Unit,
  onOpenRouteMap: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = if (routeState.trackingEnabled) NeonGreen else CyberCyan
  val kmText = String.format(Locale.US, "%.2f km", routeState.totalDistanceKm)

  Card(
    modifier = modifier.fillMaxWidth().testTag("dashboard_distance_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
    border = BorderStroke(1.dp, accent.copy(alpha = if (routeState.trackingEnabled) 0.55f else 0.35f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .blur(9.dp)
              .background(
                brush =
                  Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.38f), Color.Transparent),
                  ),
                shape = CircleShape,
              ),
        )
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ObsidianCardElevated.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
          modifier = Modifier.size(42.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Route,
              contentDescription = "Today's traveled distance",
              tint = accent.copy(alpha = 0.88f),
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "TODAY'S TRAVEL DISTANCE",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Text(
          text = kmText,
          style =
            MaterialTheme.typography.titleLarge.copy(
              shadow = Shadow(color = accent.copy(alpha = 0.45f), blurRadius = 12f),
            ),
          color = TextPrimary,
          modifier = Modifier.testTag("dashboard_total_km_text"),
        )
        Text(
          text =
            when {
              !locationGranted -> "GPS permission needed • Tap switch to allow"
              routeState.trackingEnabled -> "Live GPS active • ${routeState.points.size} route pts"
              else -> "Tracker paused • Turn ON anytime to record"
            },
          style = MaterialTheme.typography.labelSmall,
          color = if (routeState.trackingEnabled) NeonGreen else TextSecondary,
        )
      }

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Switch(
          checked = routeState.trackingEnabled,
          onCheckedChange = onToggleTracking,
          modifier = Modifier.testTag("toggle_dashboard_route_tracking"),
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = ObsidianVoid,
              checkedTrackColor = NeonGreen,
              uncheckedThumbColor = TextMuted,
              uncheckedTrackColor = ObsidianVoid,
              uncheckedBorderColor = TerminalDivider,
            ),
        )
        Surface(
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onOpenRouteMap)
              .testTag("btn_view_route_map"),
          shape = RoundedCornerShape(8.dp),
          color = CyberCyan.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f)),
        ) {
          Text(
            text = "MAP LINE",
            style = MaterialTheme.typography.labelSmall,
            color = CyberCyan,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }
  }
}
