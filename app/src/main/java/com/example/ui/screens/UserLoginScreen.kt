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
import androidx.compose.foundation.layout.height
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
import com.example.ui.components.BrandHeader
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

  Box(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp).testTag("user_login_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp).verticalScroll(scrollState),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      BrandHeader(onSecretTap = onOpenAdminPortal, testTag = "login_brand_title")

      Spacer(modifier = Modifier.height(20.dp))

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

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.2.dp, NeonGreenBorder.copy(alpha = 0.45f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "GUIDELINES",
            style = MaterialTheme.typography.titleMedium,
            color = NeonGreen,
          )
          listOf(
            "1. Sign in with your Google account.",
            "2. Allow Accessibility permission.",
            "3. Turn on your ride apps.",
            "4. Keep the app running in the background.",
            "5. Accept rides safely and follow traffic rules.",
          ).forEach { line ->
            Text(
              text = line,
              style = MaterialTheme.typography.bodyLarge,
              color = TextPrimary,
            )
          }
        }
      }
    }
  }
}
