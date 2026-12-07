package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BlockedUserScreen(
  phone: String,
  email: String,
  onRetryStatus: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().padding(20.dp).testTag("blocked_user_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = ObsidianCard),
      border = BorderStroke(1.2.dp, AlertCrimson.copy(alpha = 0.7f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
          Box(
            modifier =
              Modifier.size(64.dp)
                .blur(12.dp)
                .background(AlertCrimson.copy(alpha = 0.35f), shape = CircleShape),
          )
          Icon(
            imageVector = Icons.Filled.Block,
            contentDescription = "Account blocked",
            tint = AlertCrimson,
            modifier = Modifier.size(38.dp),
          )
        }

        Text(
          text = "ACCOUNT BLOCKED",
          style = MaterialTheme.typography.headlineSmall,
          color = AlertCrimson,
          textAlign = TextAlign.Center,
        )

        val accountLabel = listOf(phone, email).filter { it.isNotBlank() }.joinToString(" / ")
        if (accountLabel.isNotBlank()) {
          Text(
            text = accountLabel,
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
          )
        }

        Button(
          onClick = onRetryStatus,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_blocked_refresh"),
        ) {
          Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("CHECK STATUS AGAIN", style = MaterialTheme.typography.titleSmall)
        }

        OutlinedButton(
          onClick = onSignOut,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, TerminalDivider),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_blocked_sign_out"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("SIGN OUT", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
      }
    }
  }
}

@Composable
fun MaintenanceScreen(
  message: String,
  onRetryStatus: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().padding(20.dp).testTag("maintenance_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = ObsidianCard),
      border = BorderStroke(1.2.dp, SignalAmber.copy(alpha = 0.7f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
          Box(
            modifier =
              Modifier.size(64.dp)
                .blur(12.dp)
                .background(SignalAmber.copy(alpha = 0.35f), shape = CircleShape),
          )
          Icon(
            imageVector = Icons.Filled.BuildCircle,
            contentDescription = "Maintenance mode active",
            tint = SignalAmber,
            modifier = Modifier.size(38.dp),
          )
        }

        Text(
          text = "MAINTENANCE MODE",
          style = MaterialTheme.typography.headlineSmall,
          color = SignalAmber,
          textAlign = TextAlign.Center,
        )

        if (message.isNotBlank()) {
          Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
          )
        }

        Button(
          onClick = onRetryStatus,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = ObsidianVoid),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_maintenance_refresh"),
        ) {
          Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("REFRESH", style = MaterialTheme.typography.titleSmall)
        }

        OutlinedButton(
          onClick = onSignOut,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, TerminalDivider),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_maintenance_sign_out"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("SIGN OUT", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
      }
    }
  }
}
