package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun NoInternetScreen(
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  Box(
    modifier = modifier.fillMaxSize().padding(20.dp).testTag("no_internet_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = ObsidianCard),
      border = BorderStroke(1.2.dp, AlertCrimson.copy(alpha = 0.65f)),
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
            imageVector = Icons.Filled.WifiOff,
            contentDescription = "No internet connection",
            tint = AlertCrimson,
            modifier = Modifier.size(38.dp),
          )
        }

        Text(
          text = "INTERNET REQUIRED",
          style = MaterialTheme.typography.headlineSmall,
          color = AlertCrimson,
          textAlign = TextAlign.Center,
        )

        Text(
          text = "Turn on Mobile Data or Wi-Fi.",
          style = MaterialTheme.typography.bodyLarge,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Button(
          onClick = onRetry,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = NeonGreen,
              contentColor = ObsidianVoid,
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_retry_connection"),
        ) {
          Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("RETRY CONNECTION", style = MaterialTheme.typography.titleSmall)
        }

        OutlinedButton(
          onClick = {
            runCatching {
              context.startActivity(
                Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
              )
            }
          },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, TerminalDivider),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_open_network_settings"),
        ) {
          Icon(imageVector = Icons.Filled.Settings, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("OPEN WI-FI / DATA SETTINGS", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
      }
    }
  }
}
