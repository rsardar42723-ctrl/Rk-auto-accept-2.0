package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.RideFilterConfig
import com.example.ui.components.CyberSectionHeader
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToLong

@Composable
fun FiltersScreen(
  currentConfig: RideFilterConfig,
  onSaveConfig: (RideFilterConfig) -> Unit,
  onShowFeedback: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  var minFareText by remember { mutableStateOf(formatClean(currentConfig.minFareInr)) }
  var maxPickupText by remember { mutableStateOf(formatClean(currentConfig.maxPickupDistanceKm)) }
  var minPerKmText by remember { mutableStateOf(formatClean(currentConfig.minEarningPerKmInr)) }
  var maxTripText by remember { mutableStateOf(formatClean(currentConfig.maxTripDistanceKm)) }
  var dailyTargetText by remember { mutableStateOf(formatClean(currentConfig.dailyEarningTargetInr)) }
  var acceptDelaySlider by remember { mutableFloatStateOf(currentConfig.acceptDelayMs.toFloat()) }
  var soundEnabled by remember { mutableStateOf(currentConfig.soundAlertEnabled) }
  var stopOnTarget by remember { mutableStateOf(currentConfig.stopOnDailyTarget) }

  LaunchedEffect(currentConfig) {
    minFareText = formatClean(currentConfig.minFareInr)
    maxPickupText = formatClean(currentConfig.maxPickupDistanceKm)
    minPerKmText = formatClean(currentConfig.minEarningPerKmInr)
    maxTripText = formatClean(currentConfig.maxTripDistanceKm)
    dailyTargetText = formatClean(currentConfig.dailyEarningTargetInr)
    acceptDelaySlider = currentConfig.acceptDelayMs.toFloat()
    soundEnabled = currentConfig.soundAlertEnabled
    stopOnTarget = currentConfig.stopOnDailyTarget
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      CyberSectionHeader(
        title = "RIDE FILTER MATRIX",
        subtitle = "Saved permanently via SharedPreferences",
        trailingBadge = "PERSISTENT",
      )
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, NeonGreenBorder.copy(alpha = 0.5f)),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          FilterNumericField(
            label = "Minimum Fare (₹)",
            value = minFareText,
            onValueChange = { minFareText = it },
            supportingText = "Default: ₹50",
            tag = "input_min_fare",
          )
          FilterNumericField(
            label = "Maximum Pickup Distance (km)",
            value = maxPickupText,
            onValueChange = { maxPickupText = it },
            supportingText = "Default: 5 km",
            tag = "input_max_pickup",
          )
          FilterNumericField(
            label = "Minimum Earning per km (₹/km)",
            value = minPerKmText,
            onValueChange = { minPerKmText = it },
            supportingText = "Default: ₹10/km",
            tag = "input_min_per_km",
          )
          FilterNumericField(
            label = "Maximum Trip Distance (km)",
            value = maxTripText,
            onValueChange = { maxTripText = it },
            supportingText = "Default: 30 km",
            tag = "input_max_trip",
          )
          FilterNumericField(
            label = "Daily Earning Target (₹)",
            value = dailyTargetText,
            onValueChange = { dailyTargetText = it },
            supportingText = "Default: ₹1000",
            tag = "input_daily_target",
          )
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "ACTION DELAY BEFORE ACCEPT",
              style = MaterialTheme.typography.titleSmall,
              color = TextPrimary,
            )
            Text(
              text = "${acceptDelaySlider.roundToLong()} ms",
              style = MaterialTheme.typography.titleSmall,
              color = CyberCyan,
              modifier = Modifier.testTag("accept_delay_value"),
            )
          }
          Slider(
            value = acceptDelaySlider,
            onValueChange = { acceptDelaySlider = it },
            valueRange = 200f..2500f,
            steps = 22,
            colors =
              SliderDefaults.colors(
                thumbColor = NeonGreen,
                activeTrackColor = NeonGreen,
                inactiveTrackColor = TerminalDivider,
              ),
            modifier = Modifier.testTag("accept_delay_slider"),
          )
          Text(
            text = "Prevents instantaneous robotic taps and gives delayed buttons time to enable.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Sound Alert on Matching Offer",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text = "Play cyber chime when an offer passes all filters",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
              )
            }
            Switch(
              checked = soundEnabled,
              onCheckedChange = { soundEnabled = it },
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = ObsidianVoid,
                  checkedTrackColor = NeonGreen,
                ),
              modifier = Modifier.testTag("toggle_sound_alert"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Auto-Stop at Daily Target",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text = "Pause automation automatically once ₹ target is achieved",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
              )
            }
            Switch(
              checked = stopOnTarget,
              onCheckedChange = { stopOnTarget = it },
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = ObsidianVoid,
                  checkedTrackColor = NeonGreen,
                ),
              modifier = Modifier.testTag("toggle_stop_on_target"),
            )
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = {
            val defaults =
              RideFilterConfig(enabledPlatforms = currentConfig.enabledPlatforms)
            onSaveConfig(defaults)
            onShowFeedback("Restored default ride filter values")
          },
          modifier = Modifier.weight(1f).height(52.dp).testTag("reset_defaults_button"),
          border = BorderStroke(1.dp, TerminalDivider),
        ) {
          Text("DEFAULTS", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
        }

        Button(
          onClick = {
            val minFare = minFareText.toDoubleOrNull()?.coerceAtLeast(0.0)
            val maxPickup = maxPickupText.toDoubleOrNull()?.coerceAtLeast(0.1)
            val minPerKm = minPerKmText.toDoubleOrNull()?.coerceAtLeast(0.0)
            val maxTrip = maxTripText.toDoubleOrNull()?.coerceAtLeast(0.5)
            val dailyTarget = dailyTargetText.toDoubleOrNull()?.coerceAtLeast(50.0)

            if (minFare == null ||
              maxPickup == null ||
              minPerKm == null ||
              maxTrip == null ||
              dailyTarget == null
            ) {
              onShowFeedback("Enter valid positive numbers for all filter fields")
              return@Button
            }

            onSaveConfig(
              currentConfig.copy(
                minFareInr = minFare,
                maxPickupDistanceKm = maxPickup,
                minEarningPerKmInr = minPerKm,
                maxTripDistanceKm = maxTrip,
                dailyEarningTargetInr = dailyTarget,
                acceptDelayMs = acceptDelaySlider.roundToLong(),
                soundAlertEnabled = soundEnabled,
                stopOnDailyTarget = stopOnTarget,
              ),
            )
            onShowFeedback("Filter settings saved permanently")
          },
          modifier = Modifier.weight(1.4f).height(52.dp).testTag("save_filters_button"),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = NeonGreen,
              contentColor = ObsidianVoid,
            ),
        ) {
          Text("SAVE FILTERS", style = MaterialTheme.typography.titleSmall)
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun FilterNumericField(
  label: String,
  value: String,
  onValueChange: (String) -> Unit,
  supportingText: String,
  tag: String,
) {
  OutlinedTextField(
    value = value,
    onValueChange = { raw ->
      if (raw.isEmpty() || raw.matches(Regex("""^\d*\.?\d{0,2}$"""))) {
        onValueChange(raw)
      }
    },
    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
    supportingText = { Text(supportingText, style = MaterialTheme.typography.labelSmall, color = TextMuted) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NeonGreen,
        unfocusedBorderColor = TerminalDivider,
        focusedLabelColor = NeonGreen,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = NeonGreen,
      ),
    modifier = Modifier.fillMaxWidth().testTag(tag),
  )
}

private fun formatClean(value: Double): String {
  return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}
