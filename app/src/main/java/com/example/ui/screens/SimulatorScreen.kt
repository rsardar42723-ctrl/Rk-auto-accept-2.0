package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.SimulationScenario
import com.example.ui.components.CyberSectionHeader
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SimulatorScreen(
  scenarios: List<SimulationScenario>,
  lastReport: String?,
  onRunSimulation: (SimulationScenario) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      CyberSectionHeader(
        title = "SIMULATED OFFER LAB",
        subtitle = "Tests parser, filter math & post-action verification locally",
        trailingBadge = "SIMULATION ONLY",
      )
    }

    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SignalAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.45f)),
      ) {
        Text(
          text =
            "DISCLAIMER: Scenarios below use simulated accessibility node trees to verify filter logic, duplicate-click blocking, and acceptance verification. Live Rapido, Uber, and Porter automation requires testing with those real driver apps.",
          style = MaterialTheme.typography.bodyMedium,
          color = SignalAmber,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    if (lastReport != null) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("simulation_last_report"),
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated),
          border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text(
              text = "LATEST SIMULATION RESULT",
              style = MaterialTheme.typography.labelSmall,
              color = CyberCyan,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = lastReport, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
          }
        }
      }
    }

    items(scenarios, key = { it.id }) { scenario ->
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = scenario.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = scenario.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = { onRunSimulation(scenario) },
            modifier =
              Modifier.fillMaxWidth().height(48.dp).testTag("btn_sim_${scenario.id}"),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = NeonGreen,
                contentColor = ObsidianVoid,
              ),
          ) {
            Text("RUN SIMULATED OFFER", style = MaterialTheme.typography.titleSmall)
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}
