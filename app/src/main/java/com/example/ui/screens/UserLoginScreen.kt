package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleSignInButton
import com.example.ui.LoginUiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenBorder
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary

@Composable
fun UserLoginScreen(
  state: LoginUiState,
  connectedGoogleEmail: String?,
  onGoogleSignInSuccess: () -> Unit,
  onGoogleSignInError: (String) -> Unit,
  onOpenAdminPortal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  var secretTapCount by remember { mutableIntStateOf(0) }
  var lastTapAtMs by remember { mutableLongStateOf(0L) }

  Box(
    modifier = modifier.fillMaxSize().padding(16.dp).testTag("user_login_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp).verticalScroll(scrollState),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "RK AUTO ACCEPT 2.0",
        style =
          MaterialTheme.typography.displaySmall.copy(
            brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
            shadow = Shadow(color = NeonGreen.copy(alpha = 0.4f), blurRadius = 14f),
          ),
        modifier =
          Modifier
            .pointerInput(Unit) {
              detectTapGestures(
                onTap = {
                  val now = System.currentTimeMillis()
                  secretTapCount = if (now - lastTapAtMs <= 1500L) secretTapCount + 1 else 1
                  lastTapAtMs = now
                  if (secretTapCount >= 5) {
                    secretTapCount = 0
                    onOpenAdminPortal()
                  }
                },
              )
            }
            .testTag("login_brand_title"),
      )

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.2.dp, NeonGreenBorder.copy(alpha = 0.65f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "DRIVER LOGIN",
            style = MaterialTheme.typography.titleSmall,
            color = CyberCyan,
          )

          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Email,
              contentDescription = null,
              tint = NeonGreen,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Sign in with your email to enter the app.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
          }

          if (connectedGoogleEmail.isNullOrBlank()) {
            GoogleSignInButton(
              label = "Sign in with Google",
              connectedEmail = null,
              onAuthSuccess = onGoogleSignInSuccess,
              onAuthError = onGoogleSignInError,
              testTag = "btn_google_sign_in",
            )
          } else {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = NeonGreenDim.copy(alpha = 0.4f),
              border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().testTag("google_connected_badge"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = "Google account connected",
                  tint = NeonGreen,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Email verified: $connectedGoogleEmail",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextPrimary,
                )
              }
            }
          }

          if (state.isBusy) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier.fillMaxWidth(),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = NeonGreen,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Entering app...",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
          }

          AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = AlertCrimson.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = state.errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AlertCrimson,
                modifier = Modifier.padding(12.dp).testTag("login_error_text"),
              )
            }
          }
        }
      }
    }
  }
}
