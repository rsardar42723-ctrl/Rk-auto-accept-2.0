package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleSignInButton
import com.example.ui.LoginUiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenBorder
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun UserLoginScreen(
  state: LoginUiState,
  connectedGoogleEmail: String?,
  onPhoneChanged: (String) -> Unit,
  onEmailChanged: (String) -> Unit,
  onOtpChanged: (String) -> Unit,
  onGoogleSignInSuccess: () -> Unit,
  onGoogleSignInError: (String) -> Unit,
  onSendOtp: () -> Unit,
  onVerifyOtp: () -> Unit,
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
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
      }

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

          // 1. Phone Number FIRST at top (optional if Email is entered)
          OutlinedTextField(
            value = state.phone,
            onValueChange = onPhoneChanged,
            label = { Text("Phone Number", style = MaterialTheme.typography.labelMedium) },
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Phone, contentDescription = null, tint = NeonGreen)
            },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
              ),
            colors = loginFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("login_phone_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth().testTag("login_or_divider"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(modifier = Modifier.weight(1f).height(1.dp).background(TerminalDivider))
            Text(
              text = "OR",
              style = MaterialTheme.typography.labelSmall,
              color = CyberCyan,
            )
            Box(modifier = Modifier.weight(1f).height(1.dp).background(TerminalDivider))
          }

          // 2. Email Address SECOND (optional if Phone is entered)
          OutlinedTextField(
            value = state.email,
            onValueChange = onEmailChanged,
            label = { Text("Email Address", style = MaterialTheme.typography.labelMedium) },
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Email, contentDescription = null, tint = CyberCyan)
            },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
              ),
            colors = loginFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("login_email_input"),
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
                  text = "Google verified: $connectedGoogleEmail",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextPrimary,
                )
              }
            }
          }

          OutlinedButton(
            onClick = onSendOtp,
            enabled = !state.isBusy,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_send_otp"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = null,
              tint = CyberCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (state.otpSent) "RESEND OTP CODE" else "SEND OTP CODE",
              style = MaterialTheme.typography.titleSmall,
              color = CyberCyan,
            )
          }

          AnimatedVisibility(visible = !state.issuedOtpNotice.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = ObsidianCardElevated,
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().testTag("login_otp_notice_banner"),
            ) {
              Text(
                text = state.issuedOtpNotice.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = CyberCyan,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          // 3. OTP Input (FULL standard alphanumeric keyboard, NEVER numeric-only)
          OutlinedTextField(
            value = state.otpCode,
            onValueChange = onOtpChanged,
            label = { Text("OTP", style = MaterialTheme.typography.labelMedium) },
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Key, contentDescription = null, tint = NeonGreen)
            },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Text,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { onVerifyOtp() }),
            colors = loginFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("login_otp_input"),
          )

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

          Button(
            onClick = onVerifyOtp,
            enabled = !state.isBusy,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = NeonGreen,
                contentColor = ObsidianVoid,
              ),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("btn_verify_otp"),
          ) {
            if (state.isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ObsidianVoid,
                strokeWidth = 2.dp,
              )
            } else {
              Text("VERIFY & ENTER APP", style = MaterialTheme.typography.titleSmall)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun loginFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonGreen,
    unfocusedBorderColor = TerminalDivider,
    focusedLabelColor = NeonGreen,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = NeonGreen,
  )
