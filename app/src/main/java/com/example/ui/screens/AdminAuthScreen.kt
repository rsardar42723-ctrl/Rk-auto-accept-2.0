package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleSignInButton
import com.example.ui.AdminAuthUiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AdminAuthScreen(
  state: AdminAuthUiState,
  connectedAdminEmail: String?,
  onGoogleSignInSuccess: () -> Unit,
  onGoogleSignInError: (String) -> Unit,
  onSecretChanged: (String) -> Unit,
  onNewSecretChanged: (String) -> Unit,
  onConfirmSecretChanged: (String) -> Unit,
  onVerifySecret: () -> Unit,
  onSaveInitialSecret: () -> Unit,
  onEnterResetSecret: () -> Unit,
  onCancelResetSecret: () -> Unit,
  onBackToLogin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBackToLogin)
  var revealSecret by remember { mutableStateOf(false) }

  Box(
    modifier = modifier.fillMaxSize().padding(16.dp).testTag("admin_auth_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.2.dp, CyberCyan.copy(alpha = 0.65f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .blur(8.dp)
                    .background(CyberCyan.copy(alpha = 0.35f), shape = CircleShape),
              )
              Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = "Admin Portal",
                tint = CyberCyan,
                modifier = Modifier.size(26.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "ADMIN DASHBOARD GATE",
              style = MaterialTheme.typography.titleLarge,
              color = CyberCyan,
            )
          }

          GoogleSignInButton(
            label = if (connectedAdminEmail.isNullOrBlank()) "Sign in with Admin Google" else "Admin Google Account",
            connectedEmail = connectedAdminEmail,
            onAuthSuccess = onGoogleSignInSuccess,
            onAuthError = onGoogleSignInError,
            testTag = "admin_google_sign_in_btn",
          )

          if (!state.needsInitialSetup && !state.isResettingSecret) {
            OutlinedTextField(
              value = state.secretInput,
              onValueChange = onSecretChanged,
              label = { Text("Personal Admin Secret Code", style = MaterialTheme.typography.labelMedium) },
              leadingIcon = {
                Icon(imageVector = Icons.Filled.Lock, contentDescription = null, tint = CyberCyan)
              },
              trailingIcon = {
                IconButton(onClick = { revealSecret = !revealSecret }) {
                  Icon(
                    imageVector = if (revealSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (revealSecret) "Hide secret code" else "Show secret code",
                    tint = TextSecondary,
                  )
                }
              },
              singleLine = true,
              visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
              colors = adminFieldColors(),
              modifier = Modifier.fillMaxWidth().testTag("admin_secret_input"),
            )

            Button(
              onClick = onVerifySecret,
              enabled = !state.isBusy,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_verify_admin_secret"),
            ) {
              if (state.isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ObsidianVoid, strokeWidth = 2.dp)
              } else {
                Text("UNLOCK ADMIN DASHBOARD", style = MaterialTheme.typography.titleSmall)
              }
            }

            TextButton(
              onClick = onEnterResetSecret,
              enabled = !state.isBusy,
              modifier = Modifier.fillMaxWidth().testTag("btn_enter_reset_secret"),
            ) {
              Text(
                text = "Reset Secret Code",
                style = MaterialTheme.typography.labelMedium,
                color = SignalAmber,
              )
            }
          } else {
            Text(
              text = if (state.isResettingSecret) "RESET SECRET CODE" else "CREATE SECRET CODE",
              style = MaterialTheme.typography.titleSmall,
              color = SignalAmber,
            )

            OutlinedTextField(
              value = state.newSecretInput,
              onValueChange = onNewSecretChanged,
              label = { Text("New Personal Admin Secret Code", style = MaterialTheme.typography.labelMedium) },
              trailingIcon = {
                IconButton(onClick = { revealSecret = !revealSecret }) {
                  Icon(
                    imageVector = if (revealSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (revealSecret) "Hide secret code" else "Show secret code",
                    tint = TextSecondary,
                  )
                }
              },
              singleLine = true,
              visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
              colors = adminFieldColors(),
              modifier = Modifier.fillMaxWidth().testTag("admin_new_secret_input"),
            )

            OutlinedTextField(
              value = state.confirmNewSecretInput,
              onValueChange = onConfirmSecretChanged,
              label = { Text("Confirm New Secret Code", style = MaterialTheme.typography.labelMedium) },
              singleLine = true,
              visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
              colors = adminFieldColors(),
              modifier = Modifier.fillMaxWidth().testTag("admin_confirm_secret_input"),
            )

            Button(
              onClick = onSaveInitialSecret,
              enabled = !state.isBusy,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_save_initial_admin_secret"),
            ) {
              Text("SAVE NEW SECRET & OPEN ADMIN", style = MaterialTheme.typography.titleSmall)
            }

            if (state.isResettingSecret) {
              TextButton(
                onClick = onCancelResetSecret,
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("btn_cancel_reset_secret"),
              ) {
                Text("Cancel Secret Code Reset", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
              }
            }
          }

          AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = AlertCrimson.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = state.errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AlertCrimson,
                modifier = Modifier.padding(12.dp).testTag("admin_auth_error_text"),
              )
            }
          }

          OutlinedButton(
            onClick = onBackToLogin,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, TerminalDivider),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_back_from_admin_auth"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = null,
              tint = TextPrimary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("BACK TO USER LOGIN", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          }
        }
      }
    }
  }
}

@Composable
private fun adminFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberCyan,
    unfocusedBorderColor = TerminalDivider,
    focusedLabelColor = CyberCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyberCyan,
  )
