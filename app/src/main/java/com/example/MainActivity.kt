package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.GoogleAuthHelper
import com.example.data.RemotePolicySnapshot
import com.example.model.BroadcastMessage
import com.example.model.FeedbackCategory
import com.example.model.FeedbackRecord
import com.example.model.UiState
import com.example.model.UserRecord
import com.example.notify.NotificationHelper
import com.example.ui.AdminViewModel
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.SessionViewModel
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.PermissionPopupDialog
import com.example.ui.screens.AccountSettingsScreen
import com.example.ui.screens.AdminAuthScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.BlockedUserScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FiltersScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.NoInternetScreen
import com.example.ui.screens.RouteMapScreen
import com.example.ui.screens.UserLoginScreen
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenDim
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RkAutoAcceptTheme
import com.example.ui.theme.TextMuted
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
val crashButton = Button(this)
crashButton.text = "Test Crash"
crashButton.setOnClickListener {
   throw RuntimeException("Test Crash") // Force a crash
}

addContentView(crashButton, ViewGroup.LayoutParams(
       ViewGroup.LayoutParams.MATCH_PARENT,
       ViewGroup.LayoutParams.WRAP_CONTENT))
    NotificationHelper.ensureChannels(this)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      RkAutoAcceptTheme {
        RkAutoAcceptApp()
      }
    }
  }
}

@Composable
fun RkAutoAcceptApp() {
  val context = LocalContext.current
  val sessionViewModel: SessionViewModel =
    viewModel(factory = remember(context) { SessionViewModel.factory(context) })

  val isOnline by sessionViewModel.isOnline.collectAsStateWithLifecycle()
  val currentUser by sessionViewModel.currentUser.collectAsStateWithLifecycle()
  val userProfileUi by sessionViewModel.userProfileState.collectAsStateWithLifecycle()
  val globalConfigUi by sessionViewModel.globalConfigState.collectAsStateWithLifecycle()
  val broadcastsUi by sessionViewModel.activeBroadcastsState.collectAsStateWithLifecycle()
  val myFeedbackUi by sessionViewModel.myFeedbackState.collectAsStateWithLifecycle()
  val accountFeedbackMessage by sessionViewModel.accountFeedbackMessage.collectAsStateWithLifecycle()
  val isAccountBusy by sessionViewModel.isAccountBusy.collectAsStateWithLifecycle()
  val loginState by sessionViewModel.loginState.collectAsStateWithLifecycle()
  val adminAuthState by sessionViewModel.adminAuthState.collectAsStateWithLifecycle()
  val policySnapshot by sessionViewModel.policySnapshot.collectAsStateWithLifecycle()
  val adminSessionVerified by sessionViewModel.adminSessionVerified.collectAsStateWithLifecycle()

  val credentialManager = remember(context) { CredentialManager.create(context) }
  val scope = rememberCoroutineScope()

  LaunchedEffect(isOnline) {
    if (isOnline && currentUser == null) {
      GoogleAuthHelper.attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = { sessionViewModel.onGoogleSignInSuccess() },
        onUnauthenticated = {},
        scope = scope,
      )
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    CyberGridBackground()

    when {
      // 1. Mandatory Internet Connection Gate
      !isOnline -> {
        NoInternetScreen(
          onRetry = { sessionViewModel.refreshConnectivity() },
        )
      }

      // 2. Separate Dedicated Admin Dashboard (after Admin Secret Code + Auth verified)
      adminAuthState.isVerifiedAdminSession && adminSessionVerified && currentUser != null -> {
        val adminUid = currentUser!!.uid
        key("admin_$adminUid") {
          val adminViewModel: AdminViewModel =
            viewModel(
              key = "admin_$adminUid",
              factory = remember(context, adminUid) { AdminViewModel.factory(context, adminUid) },
            )
          AdminDashboardScreen(
            viewModel = adminViewModel,
            adminEmail = currentUser?.email.orEmpty(),
            onLogoutAdmin = { sessionViewModel.logoutAdminDashboard(credentialManager) },
          )
        }
      }

      // 3. Admin Secret Code Verification Gate (separate from Normal User UI)
      adminAuthState.inAdminFlow -> {
        AdminAuthScreen(
          state = adminAuthState,
          connectedAdminEmail = currentUser?.email,
          onGoogleSignInSuccess = { sessionViewModel.onGoogleSignInSuccess() },
          onGoogleSignInError = { msg -> sessionViewModel.onGoogleSignInError(msg) },
          onSecretChanged = { sessionViewModel.onAdminSecretInputChanged(it) },
          onNewSecretChanged = { sessionViewModel.onAdminNewSecretChanged(it) },
          onConfirmSecretChanged = { sessionViewModel.onAdminConfirmSecretChanged(it) },
          onVerifySecret = { sessionViewModel.verifyAdminSecretCode() },
          onSaveInitialSecret = { sessionViewModel.saveInitialAdminSecretAndEnter() },
          onEnterResetSecret = { sessionViewModel.enterResetSecretMode() },
          onCancelResetSecret = { sessionViewModel.cancelResetSecretMode() },
          onBackToLogin = { sessionViewModel.closeAdminPortal() },
        )
      }

      // 4. Signed-in user profile loading
      currentUser != null && userProfileUi is UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = NeonGreen)
        }
      }

      // 5. Open Self-Signup / User Login Gate (Phone first, Email second, Alphanumeric OTP)
      currentUser == null ||
        (userProfileUi as? UiState.Success)?.data == null ||
        !((userProfileUi as? UiState.Success)?.data?.otpVerified ?: false) -> {
        val profileSyncError = (userProfileUi as? UiState.Error)?.message
        UserLoginScreen(
          state =
            if (loginState.errorMessage.isNullOrBlank() && !profileSyncError.isNullOrBlank()) {
              loginState.copy(errorMessage = profileSyncError)
            } else {
              loginState
            },
          connectedGoogleEmail = currentUser?.email,
          onPhoneChanged = { sessionViewModel.onPhoneChanged(it) },
          onEmailChanged = { sessionViewModel.onEmailChanged(it) },
          onOtpChanged = { sessionViewModel.onOtpChanged(it) },
          onGoogleSignInSuccess = { sessionViewModel.onGoogleSignInSuccess() },
          onGoogleSignInError = { msg -> sessionViewModel.onGoogleSignInError(msg) },
          onSendOtp = { sessionViewModel.sendVerificationOtp() },
          onVerifyOtp = { sessionViewModel.verifyOtpAndSignIn() },
          onOpenAdminPortal = { sessionViewModel.openAdminPortal() },
        )
      }

      // 6. Remote Block Enforcement
      ((userProfileUi as? UiState.Success)?.data?.blocked == true) -> {
        val blockedUser = (userProfileUi as UiState.Success).data!!
        BlockedUserScreen(
          phone = blockedUser.phone,
          email = blockedUser.email,
          onRetryStatus = { sessionViewModel.refreshConnectivity() },
          onSignOut = { sessionViewModel.signOutUser(credentialManager) },
        )
      }

      // 7. Remote Maintenance Mode Enforcement
      ((globalConfigUi as? UiState.Success)?.data?.maintenanceMode == true) -> {
        val maintenanceMsg = (globalConfigUi as? UiState.Success)?.data?.maintenanceMessage.orEmpty()
        MaintenanceScreen(
          message = maintenanceMsg,
          onRetryStatus = { sessionViewModel.refreshConnectivity() },
          onSignOut = { sessionViewModel.signOutUser(credentialManager) },
        )
      }

      // 8. Authenticated, OTP-Verified, Non-Blocked Normal User Experience
      else -> {
        val uid = currentUser!!.uid
        val broadcasts = (broadcastsUi as? UiState.Success<List<BroadcastMessage>>)?.data.orEmpty()
        val userProfile = (userProfileUi as? UiState.Success<UserRecord?>)?.data
        key(uid) {
          val mainViewModel: MainViewModel = viewModel(key = uid)
          RkNormalUserContent(
            viewModel = mainViewModel,
            remotePolicy = policySnapshot,
            broadcasts = broadcasts,
            userProfile = userProfile,
            googleEmail = currentUser?.email.orEmpty(),
            myFeedbackState = myFeedbackUi,
            accountFeedbackMessage = accountFeedbackMessage,
            isAccountBusy = isAccountBusy,
            onUpdateContact = { phone, email -> sessionViewModel.updateAccountContact(phone, email) },
            onSubmitFeedback = { cat, sub, msg, onDone ->
              sessionViewModel.submitUserFeedback(cat, sub, msg, onDone)
            },
            onDeleteFeedback = { id -> sessionViewModel.deleteOwnFeedback(id) },
            onClearAccountFeedback = { sessionViewModel.clearAccountFeedbackMessage() },
            onDeleteAccount = { sessionViewModel.deleteOwnAccount(credentialManager) },
            onSignOut = { sessionViewModel.signOutUser(credentialManager) },
          )
        }
      }
    }
  }
}

@Composable
fun RkNormalUserContent(
  viewModel: MainViewModel,
  remotePolicy: RemotePolicySnapshot = RemotePolicySnapshot(sessionAuthorized = true),
  broadcasts: List<BroadcastMessage> = emptyList(),
  userProfile: UserRecord? = null,
  googleEmail: String = "",
  myFeedbackState: UiState<List<FeedbackRecord>> = UiState.Success(emptyList()),
  accountFeedbackMessage: String? = null,
  isAccountBusy: Boolean = false,
  onUpdateContact: (String, String) -> Unit = { _, _ -> },
  onSubmitFeedback: (FeedbackCategory, String, String, () -> Unit) -> Unit = { _, _, _, _ -> },
  onDeleteFeedback: (String) -> Unit = {},
  onClearAccountFeedback: () -> Unit = {},
  onDeleteAccount: () -> Unit = {},
  onSignOut: () -> Unit = {},
) {
  val masterEnabled by viewModel.masterEnabled.collectAsStateWithLifecycle()
  val automationStatus by viewModel.automationStatus.collectAsStateWithLifecycle()
  val filterConfig by viewModel.filterConfig.collectAsStateWithLifecycle()
  val dailyStats by viewModel.dailyStats.collectAsStateWithLifecycle()
  val routeState by viewModel.routeState.collectAsStateWithLifecycle()
  val tripLockState by viewModel.tripLockState.collectAsStateWithLifecycle()
  val permissions by viewModel.permissions.collectAsStateWithLifecycle()
  val lastError by viewModel.lastError.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
  var showPermissionPopup by rememberSaveable { mutableStateOf(false) }
  var autoPopupHandledThisSession by rememberSaveable { mutableStateOf(false) }
  var pendingEnableTracking by rememberSaveable { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val notificationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshPermissions()
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Notifications enabled" else "Notification permission denied",
        )
      }
    }

  val locationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val granted =
        results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      viewModel.refreshPermissions()
      if (granted && pendingEnableTracking) {
        viewModel.setRouteTrackingEnabled(true)
      }
      pendingEnableTracking = false
      scope.launch {
        snackbarHostState.showSnackbar(
          if (granted) "Location GPS ready" else "Location permission denied",
        )
      }
    }

  val requestLocationAndEnableTracking: (Boolean) -> Unit = { autoEnableAfterGrant ->
    pendingEnableTracking = autoEnableAfterGrant
    locationLauncher.launch(
      arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ),
    )
  }

  val handleToggleRouteTracking: (Boolean) -> Unit = { wantEnabled ->
    if (wantEnabled) {
      if (!remotePolicy.routeTrackingEnabled) {
        scope.launch { snackbarHostState.showSnackbar("Route tracking is currently disabled by admin.") }
      } else {
        val started = viewModel.setRouteTrackingEnabled(true)
        if (!started) {
          requestLocationAndEnableTracking(true)
        }
      }
    } else {
      pendingEnableTracking = false
      viewModel.setRouteTrackingEnabled(false)
    }
  }

  LaunchedEffect(Unit) {
    viewModel.refreshPermissions()
    if (!permissions.allCoreGranted && !autoPopupHandledThisSession) {
      showPermissionPopup = true
      autoPopupHandledThisSession = true
    }
  }

  LaunchedEffect(permissions.allCoreGranted) {
    if (permissions.allCoreGranted) {
      showPermissionPopup = false
    }
  }

  LaunchedEffect(accountFeedbackMessage) {
    val msg = accountFeedbackMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    onClearAccountFeedback()
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val tabIcon = { tab: AppTab ->
    when (tab) {
      AppTab.DASHBOARD -> Icons.Filled.Dashboard
      AppTab.ROUTE_MAP -> Icons.Filled.Route
      AppTab.FILTERS -> Icons.Filled.Tune
      AppTab.ACCOUNT -> Icons.Filled.ManageAccounts
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 640.dp

    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = ObsidianSurface.copy(alpha = 0.96f),
            windowInsets = WindowInsets.navigationBars,
          ) {
            AppTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = currentTab == tab,
                onClick = { currentTab = tab },
                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = NeonGreen,
                    selectedTextColor = NeonGreen,
                    indicatorColor = NeonGreenDim,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            containerColor = ObsidianSurface.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxHeight(),
          ) {
            AppTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = currentTab == tab,
                onClick = { currentTab = tab },
                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = NeonGreen,
                    selectedTextColor = NeonGreen,
                    indicatorColor = NeonGreenDim,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                  ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        }

        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val contentModifier = Modifier.widthIn(max = 760.dp)
          when (currentTab) {
            AppTab.DASHBOARD ->
              DashboardScreen(
                masterEnabled = masterEnabled,
                status = automationStatus,
                filterConfig = filterConfig,
                dailyStats = dailyStats,
                routeState = routeState,
                tripLockState = tripLockState,
                permissions = permissions,
                lastError = lastError,
                remotePolicy = remotePolicy,
                broadcasts = broadcasts,
                onToggleMaster = {
                  val turningOn = !masterEnabled
                  if (turningOn && !remotePolicy.autoAcceptEnabled) {
                    scope.launch { snackbarHostState.showSnackbar("Auto-Accept is disabled by admin settings.") }
                  } else {
                    viewModel.setMasterEnabled(turningOn)
                    if (turningOn && !permissions.allCoreGranted) {
                      showPermissionPopup = true
                    }
                  }
                },
                onTogglePlatform = { viewModel.togglePlatform(it) },
                onToggleTripCompletionLock = { viewModel.setTripCompletionLockEnabled(it) },
                onToggleRouteTracking = handleToggleRouteTracking,
                onOpenRouteMap = { currentTab = AppTab.ROUTE_MAP },
                onUnlockTripManually = { viewModel.unlockTripManually() },
                onOpenPermissionPopup = { showPermissionPopup = true },
                onResetDailyStats = { viewModel.resetDailyStats() },
                onSignOut = onSignOut,
                modifier = contentModifier,
              )

            AppTab.ROUTE_MAP ->
              RouteMapScreen(
                routeState = routeState,
                locationGranted = permissions.locationGranted,
                onToggleTracking = handleToggleRouteTracking,
                onRequestLocationPermission = { requestLocationAndEnableTracking(true) },
                onResetRoute = {
                  viewModel.resetTodayRoute()
                  scope.launch { snackbarHostState.showSnackbar("Today's route reset to 0.00 km") }
                },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )

            AppTab.FILTERS ->
              FiltersScreen(
                currentConfig = filterConfig,
                onSaveConfig = { viewModel.saveFilterConfig(it) },
                onShowFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )

            AppTab.ACCOUNT ->
              AccountSettingsScreen(
                userProfile = userProfile,
                googleEmail = googleEmail,
                dailyStats = dailyStats,
                routeState = routeState,
                filterConfig = filterConfig,
                permissions = permissions,
                broadcasts = broadcasts,
                myFeedbackState = myFeedbackState,
                isAccountBusy = isAccountBusy,
                onUpdateContact = onUpdateContact,
                onToggleSoundAlert = { viewModel.setSoundAlertEnabled(it) },
                onToggleTripCompletionLock = { viewModel.setTripCompletionLockEnabled(it) },
                onToggleStopOnDailyTarget = { viewModel.setStopOnDailyTarget(it) },
                onToggleRouteTracking = handleToggleRouteTracking,
                onOpenPermissionPopup = { showPermissionPopup = true },
                onResetDailyStats = { viewModel.resetDailyStats() },
                onSubmitFeedback = onSubmitFeedback,
                onDeleteFeedback = onDeleteFeedback,
                onSignOut = onSignOut,
                onDeleteAccount = onDeleteAccount,
                onNavigateBack = { currentTab = AppTab.DASHBOARD },
                modifier = contentModifier,
              )
          }
        }
      }
    }

    if (showPermissionPopup) {
      PermissionPopupDialog(
        permissions = permissions,
        onRequestNotificationPermission = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            viewModel.markNotificationsPrompted()
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        },
        onRequestLocationPermission = { requestLocationAndEnableTracking(false) },
        onDismiss = { showPermissionPopup = false },
      )
    }
  }
}
