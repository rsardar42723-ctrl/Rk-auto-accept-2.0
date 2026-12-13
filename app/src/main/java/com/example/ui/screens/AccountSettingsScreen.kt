package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.CrashDiagnostics
import com.example.model.BroadcastMessage
import com.example.model.DailyRouteState
import com.example.model.DailyStats
import com.example.model.FeedbackCategory
import com.example.model.FeedbackRecord
import com.example.model.FeedbackStatus
import com.example.model.RideFilterConfig
import com.example.model.UiState
import com.example.model.UserRecord
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.PermissionStatusSnapshot
import java.text.SimpleDateFormat
import java.util.Locale

private data class HelpTopic(
  val id: String,
  val title: String,
  val steps: List<String>,
)

private val DRIVER_HELP_TOPICS =
  listOf(
    HelpTopic(
      id = "permissions",
      title = "Permissions Setup",
      steps =
        listOf(
          "1. Accessibility Service: Required to scan offer cards and tap Accept.",
          "2. Display Over Other Apps: Required for status & trip-lock badge.",
          "3. Location Access: Required only when GPS Route Tracking is ON.",
        ),
    ),
    HelpTopic(
      id = "platforms",
      title = "Supported Driver Apps",
      steps =
        listOf(
          "1. Porter Partner",
          "2. Rapido Captain",
          "3. Yatri Sathi",
        ),
    ),
    HelpTopic(
      id = "filters",
      title = "Ride Filter Rules",
      steps =
        listOf(
          "1. Min Fare sets the lowest ride amount accepted automatically.",
          "2. Max Pickup and Max Trip cap pickup and trip distances.",
          "3. Min Earning/km filters out low-rate trips.",
        ),
    ),
    HelpTopic(
      id = "account",
      title = "Account & OTP",
      steps =
        listOf(
          "1. Update your Phone Number anytime under My Profile.",
          "2. Support tickets show Admin replies live inside Feedback.",
          "3. Delete Account removes your cloud profile and signs out.",
        ),
    ),
  )

@Composable
fun AccountSettingsScreen(
  userProfile: UserRecord?,
  dailyStats: DailyStats,
  routeState: DailyRouteState,
  filterConfig: RideFilterConfig,
  permissions: PermissionStatusSnapshot,
  broadcasts: List<BroadcastMessage>,
  myFeedbackState: UiState<List<FeedbackRecord>>,
  isAccountBusy: Boolean,
  onUpdatePhone: (String) -> Unit,
  onToggleSoundAlert: (Boolean) -> Unit,
  onToggleTripCompletionLock: (Boolean) -> Unit,
  onToggleStopOnDailyTarget: (Boolean) -> Unit,
  onToggleRouteTracking: (Boolean) -> Unit,
  onOpenPermissionPopup: () -> Unit,
  onResetDailyStats: () -> Unit,
  onSubmitFeedback: (FeedbackCategory, String, String, () -> Unit) -> Unit,
  onDeleteFeedback: (String) -> Unit,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current

  var showEditContactDialog by rememberSaveable { mutableStateOf(false) }
  var editPhone by rememberSaveable { mutableStateOf("") }

  var showBroadcastsDialog by rememberSaveable { mutableStateOf(false) }
  var showDiagnosticsDialog by rememberSaveable { mutableStateOf(false) }
  var crashSummary by remember { mutableStateOf<String?>(null) }
  var showResetStatsDialog by rememberSaveable { mutableStateOf(false) }
  var showDeleteAccountDialog by rememberSaveable { mutableStateOf(false) }

  var selectedCategory by rememberSaveable { mutableStateOf(FeedbackCategory.FEEDBACK) }
  var feedbackSubject by rememberSaveable { mutableStateOf("") }
  var feedbackMessage by rememberSaveable { mutableStateOf("") }
  var expandedHelpId by rememberSaveable { mutableStateOf<String?>(null) }

  if (showEditContactDialog) {
    AlertDialog(
      onDismissRequest = { showEditContactDialog = false },
      containerColor = ObsidianCard,
      title = {
        Text("EDIT PHONE NUMBER", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
      },
      text = {
        OutlinedTextField(
          value = editPhone,
          onValueChange = { editPhone = it },
          label = { Text("Phone Number", style = MaterialTheme.typography.labelMedium) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          colors = accountInputColors(),
          modifier = Modifier.fillMaxWidth().testTag("edit_contact_phone_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onUpdatePhone(editPhone)
            showEditContactDialog = false
          },
          enabled = editPhone.trim().length in 6..24,
          colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
          modifier = Modifier.testTag("btn_save_contact"),
        ) {
          Text("SAVE", style = MaterialTheme.typography.labelMedium)
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditContactDialog = false }) {
          Text("CANCEL", color = TextSecondary)
        }
      },
    )
  }

  if (showDiagnosticsDialog) {
    AlertDialog(
      onDismissRequest = { showDiagnosticsDialog = false },
      containerColor = ObsidianCard,
      title = {
        Text("APP DIAGNOSTICS", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
      },
      text = {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = ObsidianCardElevated,
          border = BorderStroke(1.dp, TerminalDivider),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = crashSummary ?: "No crashes recorded.",
            style = MaterialTheme.typography.bodySmall,
            color = if (crashSummary == null) TextSecondary else SignalAmber,
            modifier = Modifier.padding(12.dp).testTag("diagnostics_summary_text"),
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { showDiagnosticsDialog = false }) {
          Text("CLOSE", color = NeonGreen)
        }
      },
      dismissButton = {
        if (crashSummary != null) {
          TextButton(
            onClick = {
              CrashDiagnostics.clear(context)
              crashSummary = null
            },
            modifier = Modifier.testTag("btn_clear_diagnostics"),
          ) {
            Text("CLEAR", color = AlertCrimson)
          }
        }
      },
    )
  }

  if (showBroadcastsDialog) {
    AlertDialog(
      onDismissRequest = { showBroadcastsDialog = false },
      containerColor = ObsidianCard,
      title = {
        Text("ANNOUNCEMENTS", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (broadcasts.isEmpty()) {
            Text("No active announcements.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
          } else {
            broadcasts.take(8).forEach { msg ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianCardElevated,
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = "${msg.priorityEnum().name} • ${msg.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyberCyan,
                  )
                  Text(text = msg.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBroadcastsDialog = false }) {
          Text("CLOSE", color = NeonGreen)
        }
      },
    )
  }

  if (showResetStatsDialog) {
    AlertDialog(
      onDismissRequest = { showResetStatsDialog = false },
      containerColor = ObsidianCard,
      title = { Text("RESET TODAY STATS", style = MaterialTheme.typography.titleMedium, color = SignalAmber) },
      text = { Text("Clear today's accepted rides and earnings counter?", style = MaterialTheme.typography.bodyMedium, color = TextPrimary) },
      confirmButton = {
        Button(
          onClick = {
            onResetDailyStats()
            showResetStatsDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = ObsidianVoid),
        ) {
          Text("RESET")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetStatsDialog = false }) {
          Text("CANCEL", color = TextSecondary)
        }
      },
    )
  }

  if (showDeleteAccountDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteAccountDialog = false },
      containerColor = ObsidianCard,
      title = { Text("DELETE ACCOUNT", style = MaterialTheme.typography.titleMedium, color = AlertCrimson) },
      text = {
        Text(
          text = "Remove your RK Auto Accept cloud profile and sign out of this device?",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteAccountDialog = false
            onDeleteAccount()
          },
          colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
          modifier = Modifier.testTag("confirm_delete_account_button"),
        ) {
          Text("DELETE")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteAccountDialog = false }) {
          Text("CANCEL", color = TextSecondary)
        }
      },
    )
  }

  val primaryContact = userProfile?.phone?.ifBlank { "Driver Account" } ?: "Driver Account"
  val initials =
    primaryContact
      .trim()
      .take(2)
      .uppercase(Locale.US)
      .ifBlank { "RK" }
  val memberSince =
    userProfile?.createdAt?.toDate()?.let { date ->
      SimpleDateFormat("dd MMM yyyy", Locale.US).format(date)
    } ?: "Active"

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("account_settings_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "ACCOUNT & SETTINGS",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = NeonGreen,
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = NeonGreenDim,
          border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.55f)),
        ) {
          Text(
            text = if (userProfile?.otpVerified == true) "VERIFIED" else "ACTIVE",
            style = MaterialTheme.typography.labelSmall,
            color = NeonGreen,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }

    // 1. User Profile Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_profile_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.45f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(48.dp)
                  .clip(CircleShape)
                  .background(NeonGreenDim),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NeonGreen,
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = primaryContact,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = memberSince,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
            OutlinedButton(
              onClick = {
                editPhone = userProfile?.phone.orEmpty()
                showEditContactDialog = true
              },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
              modifier = Modifier.height(48.dp).testTag("btn_edit_contact"),
            ) {
              Icon(Icons.Filled.Edit, contentDescription = "Edit phone", tint = CyberCyan, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("EDIT", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
            }
          }

          HorizontalDivider(color = TerminalDivider)

          ProfileDetailRow("Phone", userProfile?.phone?.ifBlank { "Not linked" } ?: "Not linked")
          ProfileDetailRow(
            "Account ID",
            userProfile?.userId?.take(12)?.ifBlank { "Local Session" } ?: "Local Session",
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(
              label = if (userProfile?.otpVerified == true) "OTP VERIFIED" else "SESSION ACTIVE",
              accent = NeonGreen,
            )
            StatusChip(
              label = if (permissions.allCoreGranted) "PERMISSIONS OK" else "SETUP PENDING",
              accent = if (permissions.allCoreGranted) CyberCyan else SignalAmber,
            )
          }
        }
      }
    }

    // 2. Today Telemetry Summary Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_telemetry_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SectionTitleRow(Icons.Filled.Person, "TODAY ACTIVITY", CyberCyan)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryMiniTile("Accepted", dailyStats.acceptedCount.toString(), NeonGreen, Modifier.weight(1f))
            TelemetryMiniTile("Ignored", dailyStats.ignoredCount.toString(), SignalAmber, Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryMiniTile("Earnings", "₹${dailyStats.earnedInr.toInt()}", CyberCyan, Modifier.weight(1f))
            TelemetryMiniTile(
              "Distance",
              String.format(Locale.US, "%.2f km", routeState.totalDistanceKm),
              NeonGreen,
              Modifier.weight(1f),
            )
          }
        }
      }
    }

    // 3. Settings & System Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_settings_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.4f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SectionTitleRow(Icons.Filled.Settings, "SETTINGS", CyberCyan)

          AccountSwitchRow(
            title = "Sound Alert",
            checked = filterConfig.soundAlertEnabled,
            onCheckedChange = onToggleSoundAlert,
            tag = "switch_sound_alert",
          )
          AccountSwitchRow(
            title = "Pause During Active Trip",
            checked = filterConfig.tripCompletionLockEnabled,
            onCheckedChange = onToggleTripCompletionLock,
            tag = "switch_trip_lock",
          )
          AccountSwitchRow(
            title = "Stop at Daily Goal",
            checked = filterConfig.stopOnDailyTarget,
            onCheckedChange = onToggleStopOnDailyTarget,
            tag = "switch_stop_daily_goal",
          )
          AccountSwitchRow(
            title = "GPS Route Tracking",
            checked = routeState.trackingEnabled,
            onCheckedChange = onToggleRouteTracking,
            tag = "switch_route_tracking",
          )

          HorizontalDivider(color = TerminalDivider)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onOpenPermissionPopup,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("btn_open_permissions"),
            ) {
              Icon(Icons.Filled.Security, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("PERMISSIONS", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
            }
            OutlinedButton(
              onClick = { showBroadcastsDialog = true },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.55f)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("btn_view_announcements"),
            ) {
              Icon(Icons.Filled.Campaign, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("NOTICES (${broadcasts.size})", style = MaterialTheme.typography.labelMedium, color = NeonGreen)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { showResetStatsDialog = true },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.55f)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("btn_account_reset_stats"),
            ) {
              Text("RESET STATS", style = MaterialTheme.typography.labelMedium, color = SignalAmber)
            }
            OutlinedButton(
              onClick = {
                crashSummary = CrashDiagnostics.getLastCrashSummary(context)
                showDiagnosticsDialog = true
              },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
              modifier = Modifier.weight(1f).height(48.dp).testTag("btn_view_diagnostics"),
            ) {
              Icon(Icons.Filled.BugReport, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("CRASH LOG", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
            }
          }
        }
      }
    }

    // 4. Feedback & Support Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_feedback_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SectionTitleRow(Icons.Filled.Feedback, "FEEDBACK & SUPPORT", NeonGreen)

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FeedbackCategory.entries.forEach { category ->
              FilterChip(
                selected = selectedCategory == category,
                onClick = { selectedCategory = category },
                label = { Text(category.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonGreenDim,
                    selectedLabelColor = NeonGreen,
                  ),
                modifier = Modifier.testTag("feedback_category_${category.name.lowercase()}"),
              )
            }
          }

          OutlinedTextField(
            value = feedbackSubject,
            onValueChange = { feedbackSubject = it },
            label = { Text("Subject", style = MaterialTheme.typography.labelMedium) },
            singleLine = true,
            colors = accountInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("feedback_subject_input"),
          )

          OutlinedTextField(
            value = feedbackMessage,
            onValueChange = { feedbackMessage = it },
            label = { Text("Message", style = MaterialTheme.typography.labelMedium) },
            minLines = 2,
            maxLines = 5,
            colors = accountInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("feedback_message_input"),
          )

          Button(
            onClick = {
              onSubmitFeedback(selectedCategory, feedbackSubject, feedbackMessage) {
                feedbackSubject = ""
                feedbackMessage = ""
              }
            },
            enabled = !isAccountBusy,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_submit_feedback"),
          ) {
            if (isAccountBusy) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ObsidianVoid)
            } else {
              Text("SUBMIT FEEDBACK", style = MaterialTheme.typography.titleSmall)
            }
          }

          when (myFeedbackState) {
            UiState.Loading -> {
              Box(modifier = Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CyberCyan)
              }
            }
            is UiState.Error -> Unit
            is UiState.Success -> {
              val tickets = myFeedbackState.data
              if (tickets.isNotEmpty()) {
                HorizontalDivider(color = TerminalDivider)
                Text("MY TICKETS (${tickets.size})", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                tickets.forEach { ticket ->
                  val statusColor =
                    when (ticket.statusEnum()) {
                      FeedbackStatus.OPEN -> SignalAmber
                      FeedbackStatus.REVIEWED -> CyberCyan
                      FeedbackStatus.RESOLVED -> NeonGreen
                    }
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianCardElevated,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(12.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = ticket.subject,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                          )
                          Text(
                            text = "${ticket.categoryEnum().label} • ${ticket.statusEnum().label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                          )
                        }
                        IconButton(
                          onClick = { onDeleteFeedback(ticket.id) },
                          modifier = Modifier.size(48.dp),
                        ) {
                          Icon(Icons.Filled.Delete, contentDescription = "Delete ticket", tint = AlertCrimson)
                        }
                      }
                      Text(text = ticket.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                      if (ticket.adminReply.isNotBlank()) {
                        Surface(
                          shape = RoundedCornerShape(8.dp),
                          color = CyberCyan.copy(alpha = 0.12f),
                          border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.4f)),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                              text = "Admin: ${ticket.adminReply}",
                              style = MaterialTheme.typography.bodySmall,
                              color = CyberCyan,
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 5. Help & Guide Card
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_help_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SectionTitleRow(Icons.AutoMirrored.Filled.HelpOutline, "HELP & GUIDE", CyberCyan)

          DRIVER_HELP_TOPICS.forEach { topic ->
            val expanded = expandedHelpId == topic.id
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = ObsidianCardElevated,
              border = BorderStroke(1.dp, if (expanded) CyberCyan.copy(alpha = 0.5f) else TerminalDivider),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { expandedHelpId = if (expanded) null else topic.id }
                  .testTag("help_topic_${topic.id}"),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(text = topic.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                  Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = topic.title,
                    tint = CyberCyan,
                  )
                }
                AnimatedVisibility(visible = expanded) {
                  Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    topic.steps.forEach { step ->
                      Text(text = step, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 6. Account Management Card (Log Out + Delete Account)
    item {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("account_management_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.4f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("ACCOUNT MANAGEMENT", style = MaterialTheme.typography.titleSmall, color = AlertCrimson)

          OutlinedButton(
            onClick = onSignOut,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_account_logout"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Log out", tint = TextPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("LOG OUT", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          }

          Button(
            onClick = { showDeleteAccountDialog = true },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_account_delete_account"),
          ) {
            Icon(Icons.Filled.DeleteForever, contentDescription = "Delete account", modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("DELETE ACCOUNT", style = MaterialTheme.typography.titleSmall)
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun SectionTitleRow(
  icon: ImageVector,
  title: String,
  accent: Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(8.dp))
    Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent)
  }
}

@Composable
private fun ProfileDetailRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun StatusChip(
  label: String,
  accent: Color,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = accent.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun TelemetryMiniTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = ObsidianCardElevated,
    border = BorderStroke(1.dp, TerminalDivider),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
    }
  }
}

@Composable
private fun AccountSwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().height(48.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = ObsidianVoid,
          checkedTrackColor = NeonGreen,
          uncheckedThumbColor = TextMuted,
          uncheckedTrackColor = ObsidianVoid,
        ),
    )
  }
}

@Composable
private fun accountInputColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonGreen,
    unfocusedBorderColor = TerminalDivider,
    focusedLabelColor = NeonGreen,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = NeonGreen,
  )
