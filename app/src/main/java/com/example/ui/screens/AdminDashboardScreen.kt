package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppConfig
import com.example.model.BroadcastMessage
import com.example.model.BroadcastPriority
import com.example.model.FeedbackRecord
import com.example.model.FeedbackStatus
import com.example.model.UiState
import com.example.model.UserRecord
import com.example.ui.AdminViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AdminTab(val label: String) {
  USERS("Users"),
  CONTROLS("Controls"),
  BROADCASTS("Broadcasts"),
  FEEDBACK("Feedback"),
}

@Composable
fun AdminDashboardScreen(
  viewModel: AdminViewModel,
  adminEmail: String,
  onLogoutAdmin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onLogoutAdmin)

  val usersUi by viewModel.usersState.collectAsStateWithLifecycle()
  val broadcastsUi by viewModel.broadcastsState.collectAsStateWithLifecycle()
  val configUi by viewModel.globalConfigState.collectAsStateWithLifecycle()
  val feedbackUi by viewModel.feedbackState.collectAsStateWithLifecycle()
  val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(AdminTab.USERS) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(feedback) {
    val msg = feedback ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearFeedback()
  }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("admin_dashboard_screen"),
    containerColor = Color.Transparent,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      Surface(
        color = ObsidianSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.25f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Filled.AdminPanelSettings,
              contentDescription = "Admin Dashboard",
              tint = CyberCyan,
              modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "RK ADMIN CONSOLE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CyberCyan,
              )
              Text(
                text = adminEmail.ifBlank { "Verified Admin" },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
            }
          }

          OutlinedButton(
            onClick = onLogoutAdmin,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.65f)),
            modifier = Modifier.height(48.dp).testTag("btn_admin_logout"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = "Exit Admin Dashboard",
              tint = AlertCrimson,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("EXIT", style = MaterialTheme.typography.labelMedium, color = AlertCrimson)
          }
        }
      }
    },
    bottomBar = {
      NavigationBar(containerColor = ObsidianSurface.copy(alpha = 0.96f)) {
        AdminTab.entries.forEach { tab ->
          val icon =
            when (tab) {
              AdminTab.USERS -> Icons.Filled.People
              AdminTab.CONTROLS -> Icons.Filled.Tune
              AdminTab.BROADCASTS -> Icons.Filled.Campaign
              AdminTab.FEEDBACK -> Icons.Filled.SupportAgent
            }
          NavigationBarItem(
            selected = currentTab == tab,
            onClick = { currentTab = tab },
            icon = { Icon(icon, contentDescription = tab.label) },
            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              NavigationBarItemDefaults.colors(
                selectedIconColor = CyberCyan,
                selectedTextColor = CyberCyan,
                indicatorColor = CyberCyan.copy(alpha = 0.18f),
                unselectedIconColor = TextMuted,
                unselectedTextColor = TextMuted,
              ),
            modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}"),
          )
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val contentModifier = Modifier.fillMaxSize().widthIn(max = 760.dp)
      when (currentTab) {
        AdminTab.USERS ->
          AdminUsersTab(
            usersUi = usersUi,
            onToggleBlocked = { viewModel.toggleUserBlocked(it) },
            onResetOtp = { viewModel.resetUserOtp(it) },
            onDeleteUser = { viewModel.deleteUser(it) },
            modifier = contentModifier,
          )

        AdminTab.CONTROLS ->
          AdminControlsTab(
            configUi = configUi,
            isMutating = isMutating,
            onSaveConfig = { autoAccept, routeTrack, broadcasts, maintenance, msg ->
              viewModel.saveGlobalAppConfig(autoAccept, routeTrack, broadcasts, maintenance, msg)
            },
            onUpdateSecretCode = { viewModel.updatePersonalSecretCode(it) },
            modifier = contentModifier,
          )

        AdminTab.BROADCASTS ->
          AdminBroadcastsTab(
            broadcastsUi = broadcastsUi,
            isMutating = isMutating,
            onPublish = { title, message, priority -> viewModel.publishBroadcast(title, message, priority) },
            onToggleActive = { viewModel.toggleBroadcastActive(it) },
            onDelete = { viewModel.deleteBroadcast(it) },
            modifier = contentModifier,
          )

        AdminTab.FEEDBACK ->
          AdminFeedbackTab(
            feedbackUi = feedbackUi,
            isMutating = isMutating,
            onReply = { feedbackId, status, reply ->
              viewModel.replyToFeedback(feedbackId, status, reply)
            },
            onDelete = { viewModel.deleteFeedback(it) },
            modifier = contentModifier,
          )
      }
    }
  }
}

@Composable
private fun AdminUsersTab(
  usersUi: UiState<List<UserRecord>>,
  onToggleBlocked: (UserRecord) -> Unit,
  onResetOtp: (UserRecord) -> Unit,
  onDeleteUser: (UserRecord) -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var userPendingDelete by remember { mutableStateOf<UserRecord?>(null) }

  userPendingDelete?.let { target ->
    val label = target.phone.ifBlank { target.email }.ifBlank { target.userId }
    AlertDialog(
      onDismissRequest = { userPendingDelete = null },
      containerColor = ObsidianCard,
      title = { Text("REMOVE USER", style = MaterialTheme.typography.titleMedium, color = AlertCrimson) },
      text = {
        Text(
          text = "Remove cloud profile for $label?",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteUser(target)
            userPendingDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = Color.White),
          modifier = Modifier.testTag("confirm_delete_user_button"),
        ) {
          Text("REMOVE")
        }
      },
      dismissButton = {
        TextButton(onClick = { userPendingDelete = null }) {
          Text("CANCEL", color = TextSecondary)
        }
      },
    )
  }

  LazyColumn(
    modifier = modifier.testTag("admin_users_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search by phone or email", style = MaterialTheme.typography.labelMedium) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CyberCyan) },
        singleLine = true,
        colors = adminInputColors(),
        modifier = Modifier.fillMaxWidth().testTag("admin_user_search_input"),
      )
    }

    when (usersUi) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CyberCyan)
          }
        }
      }
      is UiState.Error -> {
        item {
          AdminErrorCard(usersUi.message)
        }
      }
      is UiState.Success -> {
        val allUsers = usersUi.data
        val filtered =
          allUsers.filter { u ->
            searchQuery.isBlank() ||
              u.phone.contains(searchQuery.trim(), ignoreCase = true) ||
              u.email.contains(searchQuery.trim(), ignoreCase = true)
          }
        val blockedCount = allUsers.count { it.blocked }
        val activeCount = allUsers.size - blockedCount

        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AdminSummaryPill("TOTAL: ${allUsers.size}", CyberCyan, Modifier.weight(1f))
            AdminSummaryPill("ACTIVE: $activeCount", NeonGreen, Modifier.weight(1f))
            AdminSummaryPill("BLOCKED: $blockedCount", AlertCrimson, Modifier.weight(1f))
          }
        }

        if (filtered.isEmpty()) {
          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = ObsidianCard),
              border = BorderStroke(1.dp, TerminalDivider),
            ) {
              Text(
                text = "No matching registered users found.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(18.dp),
              )
            }
          }
        } else {
          items(filtered, key = { it.userId }) { user ->
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = ObsidianCard),
              border =
                BorderStroke(
                  1.dp,
                  if (user.blocked) AlertCrimson.copy(alpha = 0.6f) else TerminalDivider,
                ),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(
                        imageVector = if (user.blocked) Icons.Filled.Block else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (user.blocked) AlertCrimson else NeonGreen,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      val primaryContact = user.phone.ifBlank { user.email }.ifBlank { user.userId }
                      Text(
                        text = primaryContact,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                      )
                    }
                    if (user.phone.isNotBlank() && user.email.isNotBlank()) {
                      Text(
                        text = user.email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                      )
                    }
                    Text(
                      text =
                        "${if (user.otpVerified) "OTP Verified" else "OTP Pending"} • ${if (user.blocked) "BLOCKED" else "ACTIVE"} • UID ${user.userId.take(8)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (user.blocked) AlertCrimson else NeonGreen,
                    )
                  }

                  Spacer(modifier = Modifier.width(8.dp))

                  Button(
                    onClick = { onToggleBlocked(user) },
                    shape = RoundedCornerShape(10.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = if (user.blocked) NeonGreen else AlertCrimson,
                        contentColor = if (user.blocked) ObsidianVoid else Color.White,
                      ),
                    modifier = Modifier.height(48.dp).testTag("btn_toggle_block_${user.userId}"),
                  ) {
                    Text(
                      text = if (user.blocked) "UNBLOCK" else "BLOCK",
                      style = MaterialTheme.typography.labelMedium,
                    )
                  }
                }

                HorizontalDivider(color = TerminalDivider)

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = { onResetOtp(user) },
                    enabled = user.otpVerified,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_reset_otp_${user.userId}"),
                  ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("RESET OTP", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                  }

                  OutlinedButton(
                    onClick = { userPendingDelete = user },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_delete_user_${user.userId}"),
                  ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("REMOVE", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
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

@Composable
private fun AdminControlsTab(
  configUi: UiState<AppConfig>,
  isMutating: Boolean,
  onSaveConfig: (Boolean, Boolean, Boolean, Boolean, String) -> Unit,
  onUpdateSecretCode: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val currentConfig = (configUi as? UiState.Success)?.data ?: AppConfig()
  var autoAcceptEnabled by remember(currentConfig) { mutableStateOf(currentConfig.autoAcceptEnabled) }
  var routeTrackingEnabled by remember(currentConfig) { mutableStateOf(currentConfig.routeTrackingEnabled) }
  var broadcastsEnabled by remember(currentConfig) { mutableStateOf(currentConfig.broadcastsEnabled) }
  var maintenanceMode by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMode) }
  var maintenanceMessage by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMessage) }
  var newSecretCode by remember { mutableStateOf("") }
  var confirmSecretCode by remember { mutableStateOf("") }
  var revealSecret by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier.testTag("admin_controls_tab"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.5f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("REMOTE FEATURE & MAINTENANCE CONTROL", style = MaterialTheme.typography.titleSmall, color = CyberCyan)

          AdminSwitchRow(
            title = "Auto-Accept Engine",
            checked = autoAcceptEnabled,
            onCheckedChange = { autoAcceptEnabled = it },
            tag = "admin_toggle_auto_accept",
          )
          AdminSwitchRow(
            title = "GPS Route Tracking",
            checked = routeTrackingEnabled,
            onCheckedChange = { routeTrackingEnabled = it },
            tag = "admin_toggle_route_tracking",
          )
          AdminSwitchRow(
            title = "Broadcast Announcements",
            checked = broadcastsEnabled,
            onCheckedChange = { broadcastsEnabled = it },
            tag = "admin_toggle_broadcasts",
          )
          AdminSwitchRow(
            title = "Maintenance Mode",
            checked = maintenanceMode,
            onCheckedChange = { maintenanceMode = it },
            accent = SignalAmber,
            tag = "admin_toggle_maintenance_mode",
          )

          OutlinedTextField(
            value = maintenanceMessage,
            onValueChange = { maintenanceMessage = it },
            label = { Text("Maintenance Notice Message", style = MaterialTheme.typography.labelMedium) },
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("admin_maintenance_message_input"),
          )

          Button(
            onClick = {
              onSaveConfig(
                autoAcceptEnabled,
                routeTrackingEnabled,
                broadcastsEnabled,
                maintenanceMode,
                maintenanceMessage,
              )
            },
            enabled = !isMutating,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_save_app_config"),
          ) {
            Text("SAVE REMOTE CONTROLS", style = MaterialTheme.typography.titleSmall)
          }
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
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("PERSONAL ADMIN SECRET CODE", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
          OutlinedTextField(
            value = newSecretCode,
            onValueChange = { newSecretCode = it },
            label = { Text("New Personal Secret Code", style = MaterialTheme.typography.labelMedium) },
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
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("admin_rotate_secret_input"),
          )
          OutlinedTextField(
            value = confirmSecretCode,
            onValueChange = { confirmSecretCode = it },
            label = { Text("Confirm New Secret Code", style = MaterialTheme.typography.labelMedium) },
            singleLine = true,
            visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false),
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("admin_rotate_confirm_secret_input"),
          )
          OutlinedButton(
            onClick = {
              onUpdateSecretCode(newSecretCode)
              newSecretCode = ""
              confirmSecretCode = ""
            },
            enabled =
              !isMutating &&
                newSecretCode.trim().length >= 6 &&
                newSecretCode.trim() == confirmSecretCode.trim(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_update_admin_secret"),
          ) {
            Text("CHANGE ADMIN SECRET CODE", style = MaterialTheme.typography.titleSmall, color = CyberCyan)
          }
        }
      }
    }
  }
}

@Composable
private fun AdminBroadcastsTab(
  broadcastsUi: UiState<List<BroadcastMessage>>,
  isMutating: Boolean,
  onPublish: (String, String, BroadcastPriority) -> Unit,
  onToggleActive: (BroadcastMessage) -> Unit,
  onDelete: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var title by rememberSaveable { mutableStateOf("") }
  var message by rememberSaveable { mutableStateOf("") }
  var priority by rememberSaveable { mutableStateOf(BroadcastPriority.INFO) }

  LazyColumn(
    modifier = modifier.testTag("admin_broadcasts_tab"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("SEND BROADCAST NOTIFICATION", style = MaterialTheme.typography.titleSmall, color = NeonGreen)

          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Announcement Title", style = MaterialTheme.typography.labelMedium) },
            singleLine = true,
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("broadcast_title_input"),
          )

          OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text("Message to All Active Users", style = MaterialTheme.typography.labelMedium) },
            minLines = 3,
            maxLines = 5,
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("broadcast_message_input"),
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BroadcastPriority.entries.forEach { option ->
              FilterChip(
                selected = priority == option,
                onClick = { priority = option },
                label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonGreenDim,
                    selectedLabelColor = NeonGreen,
                  ),
              )
            }
          }

          Button(
            onClick = {
              onPublish(title, message, priority)
              if (title.isNotBlank() && message.isNotBlank()) {
                title = ""
                message = ""
              }
            },
            enabled = !isMutating,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_publish_broadcast"),
          ) {
            Text("PUBLISH TO ALL USERS", style = MaterialTheme.typography.titleSmall)
          }
        }
      }
    }

    when (broadcastsUi) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CyberCyan)
          }
        }
      }
      is UiState.Error -> {
        item { AdminErrorCard(broadcastsUi.message) }
      }
      is UiState.Success -> {
        items(broadcastsUi.data, key = { it.id }) { item ->
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
            border = BorderStroke(1.dp, if (item.active) CyberCyan.copy(alpha = 0.45f) else TerminalDivider),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${item.priorityEnum().name} • ${item.title}",
                  style = MaterialTheme.typography.titleSmall,
                  color = if (item.active) CyberCyan else TextMuted,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onDelete(item.id) }) {
                  Icon(Icons.Filled.Delete, contentDescription = "Delete broadcast", tint = AlertCrimson)
                }
              }
              Text(text = item.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val timeStr =
                  item.createdAt?.toDate()?.let { d ->
                    SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(d)
                  } ?: "Syncing..."
                Text(text = timeStr, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                OutlinedButton(
                  onClick = { onToggleActive(item) },
                  border = BorderStroke(1.dp, TerminalDivider),
                  modifier = Modifier.height(40.dp),
                ) {
                  Text(
                    text = if (item.active) "ARCHIVE" else "ACTIVATE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.active) SignalAmber else NeonGreen,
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

@Composable
private fun AdminFeedbackTab(
  feedbackUi: UiState<List<FeedbackRecord>>,
  isMutating: Boolean,
  onReply: (String, FeedbackStatus, String) -> Unit,
  onDelete: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var statusFilter by rememberSaveable { mutableStateOf<FeedbackStatus?>(null) }
  var editingTicket by remember { mutableStateOf<FeedbackRecord?>(null) }
  var replyText by remember { mutableStateOf("") }
  var selectedStatus by remember { mutableStateOf(FeedbackStatus.REVIEWED) }

  editingTicket?.let { ticket ->
    AlertDialog(
      onDismissRequest = { editingTicket = null },
      containerColor = ObsidianCard,
      title = {
        Text(
          text = ticket.subject,
          style = MaterialTheme.typography.titleMedium,
          color = CyberCyan,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = ticket.message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FeedbackStatus.entries.forEach { st ->
              FilterChip(
                selected = selectedStatus == st,
                onClick = { selectedStatus = st },
                label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NeonGreenDim,
                    selectedLabelColor = NeonGreen,
                  ),
              )
            }
          }
          OutlinedTextField(
            value = replyText,
            onValueChange = { replyText = it },
            label = { Text("Admin Reply", style = MaterialTheme.typography.labelMedium) },
            minLines = 2,
            maxLines = 4,
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth().testTag("admin_feedback_reply_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onReply(ticket.id, selectedStatus, replyText)
            editingTicket = null
          },
          enabled = !isMutating,
          colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
          modifier = Modifier.testTag("btn_save_feedback_reply"),
        ) {
          Text("SAVE REPLY")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingTicket = null }) {
          Text("CANCEL", color = TextSecondary)
        }
      },
    )
  }

  LazyColumn(
    modifier = modifier.testTag("admin_feedback_tab"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = statusFilter == null,
          onClick = { statusFilter = null },
          label = { Text("All", style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
              selectedLabelColor = CyberCyan,
            ),
        )
        FeedbackStatus.entries.forEach { st ->
          FilterChip(
            selected = statusFilter == st,
            onClick = { statusFilter = st },
            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                selectedLabelColor = CyberCyan,
              ),
          )
        }
      }
    }

    when (feedbackUi) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CyberCyan)
          }
        }
      }
      is UiState.Error -> {
        item { AdminErrorCard(feedbackUi.message) }
      }
      is UiState.Success -> {
        val all = feedbackUi.data
        val filtered = all.filter { statusFilter == null || it.statusEnum() == statusFilter }
        val openCount = all.count { it.statusEnum() == FeedbackStatus.OPEN }
        val resolvedCount = all.count { it.statusEnum() == FeedbackStatus.RESOLVED }

        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AdminSummaryPill("TOTAL: ${all.size}", CyberCyan, Modifier.weight(1f))
            AdminSummaryPill("OPEN: $openCount", SignalAmber, Modifier.weight(1f))
            AdminSummaryPill("RESOLVED: $resolvedCount", NeonGreen, Modifier.weight(1f))
          }
        }

        if (filtered.isEmpty()) {
          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = ObsidianCard),
              border = BorderStroke(1.dp, TerminalDivider),
            ) {
              Text(
                text = "No feedback tickets found.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
                modifier = Modifier.padding(18.dp),
              )
            }
          }
        } else {
          items(filtered, key = { it.id }) { ticket ->
            val statusColor =
              when (ticket.statusEnum()) {
                FeedbackStatus.OPEN -> SignalAmber
                FeedbackStatus.REVIEWED -> CyberCyan
                FeedbackStatus.RESOLVED -> NeonGreen
              }
            val contact = ticket.userPhone.ifBlank { ticket.userEmail }.ifBlank { ticket.userId.take(10) }

            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = ObsidianCard),
              border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                      text = "${ticket.categoryEnum().label} • ${ticket.statusEnum().label} • $contact",
                      style = MaterialTheme.typography.labelSmall,
                      color = statusColor,
                    )
                  }
                  IconButton(
                    onClick = { onDelete(ticket.id) },
                    modifier = Modifier.size(48.dp).testTag("btn_delete_feedback_${ticket.id}"),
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
                    Text(
                      text = "Reply: ${ticket.adminReply}",
                      style = MaterialTheme.typography.bodySmall,
                      color = CyberCyan,
                      modifier = Modifier.padding(8.dp),
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  val timeStr =
                    ticket.createdAt?.toDate()?.let { d ->
                      SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(d)
                    } ?: "Syncing..."
                  Text(text = timeStr, style = MaterialTheme.typography.labelSmall, color = TextMuted)

                  OutlinedButton(
                    onClick = {
                      editingTicket = ticket
                      replyText = ticket.adminReply
                      selectedStatus = ticket.statusEnum()
                    },
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.height(48.dp).testTag("btn_reply_feedback_${ticket.id}"),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("REPLY / STATUS", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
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

@Composable
private fun AdminSummaryPill(
  text: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = ObsidianCardElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun AdminSwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
  accent: Color = NeonGreen,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      modifier = Modifier.weight(1f),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = ObsidianVoid,
          checkedTrackColor = accent,
          uncheckedThumbColor = TextMuted,
          uncheckedTrackColor = ObsidianVoid,
        ),
    )
  }
}

@Composable
private fun AdminErrorCard(message: String) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = AlertCrimson.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.55f)),
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = AlertCrimson,
      modifier = Modifier.padding(14.dp),
    )
  }
}

@Composable
private fun adminInputColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyberCyan,
    unfocusedBorderColor = TerminalDivider,
    focusedLabelColor = CyberCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyberCyan,
  )
