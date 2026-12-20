package com.example.ui

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.data.AdminSecretCheckResult
import com.example.data.FirebaseSyncRepository
import com.example.data.RemoteControlStateHolder
import com.example.data.RemotePolicySnapshot
import com.example.data.SettingsRepository
import com.example.model.AppConfig
import com.example.model.BroadcastMessage
import com.example.model.FeedbackCategory
import com.example.model.FeedbackRecord
import com.example.model.UiState
import com.example.model.UserRecord
import com.example.notify.NotificationHelper
import com.example.service.AutomationForegroundService
import com.example.service.RouteTrackingForegroundService
import com.example.util.ConnectivityMonitor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

data class LoginUiState(
  val phone: String = "",
  val otpCode: String = "",
  val otpSent: Boolean = false,
  val issuedOtpNotice: String? = null,
  val isBusy: Boolean = false,
  val errorMessage: String? = null,
)

data class AdminAuthUiState(
  val inAdminFlow: Boolean = false,
  val secretInput: String = "",
  val newSecretInput: String = "",
  val confirmNewSecretInput: String = "",
  val needsInitialSetup: Boolean = false,
  val isResettingSecret: Boolean = false,
  val canResetSecret: Boolean = false,
  val isVerifiedAdminSession: Boolean = false,
  val isBusy: Boolean = false,
  val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModel(
  private val appContext: Context,
  private val connectivityMonitor: ConnectivityMonitor,
  private val syncRepository: FirebaseSyncRepository,
  private val remoteControl: RemoteControlStateHolder,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val auth = FirebaseSyncRepository.getAuthOrNull(appContext)
  val isFirebaseReady: Boolean = syncRepository.isFirebaseReady()

  val isOnline: StateFlow<Boolean> = connectivityMonitor.isOnline
  val policySnapshot: StateFlow<RemotePolicySnapshot> = remoteControl.policy
  val adminSessionVerified: StateFlow<Boolean> = remoteControl.adminSessionVerified

  private val _currentUser = MutableStateFlow<FirebaseUser?>(auth?.currentUser)
  val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

  private var phoneVerificationId: String? = null
  private var phoneResendToken: PhoneAuthProvider.ForceResendingToken? = null
  private var pendingSmsPhone: String = ""

  private val _loginState = MutableStateFlow(LoginUiState())
  val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

  private val _adminAuthState = MutableStateFlow(AdminAuthUiState())
  val adminAuthState: StateFlow<AdminAuthUiState> = _adminAuthState.asStateFlow()

  private val _latestUnseenBroadcast = MutableStateFlow<BroadcastMessage?>(null)
  val latestUnseenBroadcast: StateFlow<BroadcastMessage?> = _latestUnseenBroadcast.asStateFlow()

  private val _accountFeedbackMessage = MutableStateFlow<String?>(null)
  val accountFeedbackMessage: StateFlow<String?> = _accountFeedbackMessage.asStateFlow()

  private val _isAccountBusy = MutableStateFlow(false)
  val isAccountBusy: StateFlow<Boolean> = _isAccountBusy.asStateFlow()

  private fun isBootstrappedOwner(user: FirebaseUser?): Boolean {
    return user?.email?.trim().equals(FirebaseSyncRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) &&
      user?.isEmailVerified == true
  }

  private val authListener =
    FirebaseAuth.AuthStateListener { firebaseAuth ->
      val user = firebaseAuth.currentUser
      _currentUser.value = user
      _adminAuthState.value = _adminAuthState.value.copy(canResetSecret = isBootstrappedOwner(user))
      if (user == null) {
        _adminAuthState.value = AdminAuthUiState()
        remoteControl.clearSession()
      }
    }

  val userProfileState: StateFlow<UiState<UserRecord?>> =
    combine(isOnline, _currentUser) { online, user -> online to user?.uid }
      .flatMapLatest { (online, uid) ->
        if (!online || uid.isNullOrBlank()) {
          flowOf(UiState.Success(null))
        } else {
          syncRepository.observeCurrentUser(uid).asUiState("Failed to sync user status")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val globalConfigState: StateFlow<UiState<AppConfig>> =
    combine(isOnline, _currentUser) { online, user -> online to user?.uid }
      .flatMapLatest { (online, uid) ->
        if (!online || uid.isNullOrBlank()) {
          flowOf(UiState.Success(AppConfig()))
        } else {
          syncRepository.observeGlobalConfig(uid).asUiState("Failed to sync app settings")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(AppConfig()))

  val activeBroadcastsState: StateFlow<UiState<List<BroadcastMessage>>> =
    combine(isOnline, _currentUser, userProfileState) { online, user, profileState ->
      val profile = (profileState as? UiState.Success)?.data
      Triple(online, user?.uid, profile?.otpVerified == true && !profile.blocked)
    }.flatMapLatest { (online, uid, activeAuthorized) ->
      if (!online || uid.isNullOrBlank() || !activeAuthorized) {
        flowOf(UiState.Success(emptyList()))
      } else {
        syncRepository.observeActiveBroadcasts(uid).asUiState("Failed to load announcements")
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

  val myFeedbackState: StateFlow<UiState<List<FeedbackRecord>>> =
    combine(isOnline, _currentUser, userProfileState) { online, user, profileState ->
      val profile = (profileState as? UiState.Success)?.data
      Triple(online, user?.uid, profile?.otpVerified == true && !profile.blocked)
    }.flatMapLatest { (online, uid, activeAuthorized) ->
      if (!online || uid.isNullOrBlank() || !activeAuthorized) {
        flowOf(UiState.Success(emptyList()))
      } else {
        syncRepository.observeMyFeedback(uid).asUiState("Failed to load feedback history")
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

  init {
    auth?.addAuthStateListener(authListener)

    viewModelScope.launch {
      combine(
        isOnline,
        _currentUser,
        userProfileState,
        globalConfigState,
      ) { online, user, profileUi, configUi ->
        val profile = (profileUi as? UiState.Success)?.data
        val config = (configUi as? UiState.Success)?.data ?: AppConfig()
        val authorized =
          online &&
            user != null &&
            profile != null &&
            profile.otpVerified &&
            !profile.blocked &&
            !config.maintenanceMode
        RemotePolicySnapshot(
          sessionAuthorized = authorized,
          userBlocked = profile?.blocked == true,
          maintenanceMode = config.maintenanceMode,
          maintenanceMessage = config.maintenanceMessage,
          autoAcceptEnabled = config.autoAcceptEnabled,
          routeTrackingEnabled = config.routeTrackingEnabled,
          broadcastsEnabled = config.broadcastsEnabled,
        )
      }.collect { nextPolicy ->
        remoteControl.updatePolicy(
          sessionAuthorized = nextPolicy.sessionAuthorized,
          userBlocked = nextPolicy.userBlocked,
          maintenanceMode = nextPolicy.maintenanceMode,
          maintenanceMessage = nextPolicy.maintenanceMessage,
          autoAcceptEnabled = nextPolicy.autoAcceptEnabled,
          routeTrackingEnabled = nextPolicy.routeTrackingEnabled,
          broadcastsEnabled = nextPolicy.broadcastsEnabled,
        )

        if (!isOnline.value || !nextPolicy.canRunAutoAccept) {
          if (settingsRepository.masterEnabled.value) {
            settingsRepository.setMasterEnabled(false)
            AutomationForegroundService.stop(
              appContext,
              when {
                !isOnline.value -> "Internet connection required."
                nextPolicy.userBlocked -> "Account blocked by admin."
                nextPolicy.maintenanceMode -> "App is in maintenance mode."
                else -> "Auto-accept temporarily disabled by admin."
              },
            )
          }
        }
        if (!isOnline.value || !nextPolicy.canRunRouteTracking) {
          RouteTrackingForegroundService.stop(appContext)
        }
      }
    }

    viewModelScope.launch {
      combine(activeBroadcastsState, policySnapshot) { broadcastsUi, policy ->
        val list = (broadcastsUi as? UiState.Success)?.data.orEmpty()
        list to policy
      }.collect { (broadcasts, policy) ->
        if (!policy.sessionAuthorized || !policy.broadcastsEnabled) return@collect
        val newest = broadcasts.firstOrNull() ?: return@collect
        if (newest.id.isNotBlank() && newest.id != remoteControl.getLastSeenBroadcastId()) {
          remoteControl.setLastSeenBroadcastId(newest.id)
          _latestUnseenBroadcast.value = newest
          NotificationHelper.notifyAdminBroadcast(appContext, newest.title, newest.message)
        }
      }
    }
  }

  override fun onCleared() {
    auth?.removeAuthStateListener(authListener)
    super.onCleared()
  }

  fun refreshConnectivity(): Boolean {
    return connectivityMonitor.refresh()
  }

  fun onPhoneChanged(value: String) {
    _loginState.value = _loginState.value.copy(phone = value, errorMessage = null)
  }

  fun onOtpChanged(value: String) {
    _loginState.value = _loginState.value.copy(otpCode = value, errorMessage = null)
  }

  fun onGoogleSignInSuccess() {
    val user = auth?.currentUser
    _currentUser.value = user
    _loginState.value = _loginState.value.copy(errorMessage = null)
    _adminAuthState.value =
      _adminAuthState.value.copy(
        canResetSecret = isBootstrappedOwner(user),
        errorMessage = null,
      )
  }

  fun onGoogleSignInError(message: String) {
    if (_adminAuthState.value.inAdminFlow) {
      _adminAuthState.value = _adminAuthState.value.copy(errorMessage = message)
    } else {
      _loginState.value = _loginState.value.copy(errorMessage = message)
    }
  }

  private fun normalizePhone(raw: String): String? {
    val cleaned = raw.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
    if (cleaned.startsWith("+")) {
      val digits = cleaned.drop(1)
      return if (digits.length in 8..15 && digits.all { it.isDigit() }) "+$digits" else null
    }
    val digits = cleaned.filter { it.isDigit() }
    return when {
      digits.length == 10 -> "+91$digits"
      digits.length == 12 && digits.startsWith("91") -> "+$digits"
      digits.length == 11 && digits.startsWith("0") -> "+91${digits.drop(1)}"
      else -> null
    }
  }

  fun sendVerificationOtp(activity: Activity) {
    if (!connectivityMonitor.isOnlineNow()) {
      _loginState.value = _loginState.value.copy(errorMessage = "Internet connection required. Turn on Mobile Data or Wi-Fi.")
      return
    }
    val firebaseAuth = auth
    if (!isFirebaseReady || firebaseAuth == null) {
      _loginState.value = _loginState.value.copy(errorMessage = "Firebase configuration missing in APK (add google-services.json).")
      return
    }
    val phone = normalizePhone(_loginState.value.phone)
    if (phone == null) {
      _loginState.value = _loginState.value.copy(errorMessage = "Enter a valid 10-digit mobile number.")
      return
    }
    pendingSmsPhone = phone
    _loginState.value = _loginState.value.copy(isBusy = true, errorMessage = null, issuedOtpNotice = null)
    val callbacks =
      object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
          signInWithPhoneCredential(credential)
        }

        override fun onVerificationFailed(e: FirebaseException) {
          val msg = e.localizedMessage.orEmpty()
          val friendly =
            when {
              msg.contains("operation-not-allowed", ignoreCase = true) ||
                msg.contains("not enabled", ignoreCase = true) ->
                "Phone sign-in is not enabled. In Firebase Console: Authentication > Sign-in method > Phone > Enable (Blaze billing plan required for SMS)."
              msg.contains("invalid", ignoreCase = true) ->
                "Invalid phone number. Check the number and try again."
              msg.contains("quota", ignoreCase = true) ->
                "SMS quota exceeded. Please try again later."
              else -> msg.ifBlank { "Failed to send SMS OTP. Please try again." }
            }
          _loginState.value = _loginState.value.copy(isBusy = false, errorMessage = friendly)
        }

        override fun onCodeSent(
          verificationId: String,
          token: PhoneAuthProvider.ForceResendingToken,
        ) {
          phoneVerificationId = verificationId
          phoneResendToken = token
          _loginState.value =
            _loginState.value.copy(
              isBusy = false,
              otpSent = true,
              issuedOtpNotice = "SMS OTP sent to $phone. Enter the code from your SMS inbox.",
              errorMessage = null,
            )
        }
      }
    val optionsBuilder =
      PhoneAuthOptions.newBuilder(firebaseAuth)
        .setPhoneNumber(phone)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
    phoneResendToken?.let { optionsBuilder.setForceResendingToken(it) }
    PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
  }

  private fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
    val firebaseAuth = auth ?: return
    viewModelScope.launch {
      _loginState.value = _loginState.value.copy(isBusy = true, errorMessage = null)
      try {
        firebaseAuth.signInWithCredential(credential).await()
        _currentUser.value = firebaseAuth.currentUser
        val phone = pendingSmsPhone.ifBlank { normalizePhone(_loginState.value.phone).orEmpty() }
        val markResult = syncRepository.markOtpVerified(phone)
        _loginState.value =
          _loginState.value.copy(
            isBusy = false,
            otpCode = "",
            issuedOtpNotice = null,
            errorMessage =
              markResult.exceptionOrNull()?.let {
                "SMS verified, but profile sync failed: ${it.localizedMessage ?: "please reopen the app."}"
              },
          )
      } catch (e: FirebaseAuthInvalidCredentialsException) {
        _loginState.value = _loginState.value.copy(isBusy = false, errorMessage = "Invalid OTP. Check the SMS code and try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _loginState.value =
          _loginState.value.copy(
            isBusy = false,
            errorMessage = e.localizedMessage ?: "OTP verification failed. Please try again.",
          )
      }
    }
  }

  fun verifyOtpAndSignIn() {
    if (!connectivityMonitor.isOnlineNow()) {
      _loginState.value = _loginState.value.copy(errorMessage = "Internet connection required. Turn on Mobile Data or Wi-Fi.")
      return
    }
    val state = _loginState.value
    val enteredOtp = state.otpCode.trim()
    val verificationId = phoneVerificationId
    if (enteredOtp.isEmpty() || !state.otpSent || verificationId.isNullOrBlank()) {
      _loginState.value = state.copy(errorMessage = "First tap SEND OTP CODE, then enter the SMS code.")
      return
    }
    val credential = PhoneAuthProvider.getCredential(verificationId, enteredOtp)
    signInWithPhoneCredential(credential)
  }

  fun openAdminPortal() {
    remoteControl.setAdminSessionVerified(false)
    _adminAuthState.value =
      AdminAuthUiState(
        inAdminFlow = true,
        canResetSecret = isBootstrappedOwner(auth?.currentUser),
        isVerifiedAdminSession = false,
      )
  }

  fun closeAdminPortal() {
    remoteControl.setAdminSessionVerified(false)
    _adminAuthState.value = AdminAuthUiState(inAdminFlow = false)
  }

  fun enterResetSecretMode() {
    val user = auth?.currentUser
    if (!isBootstrappedOwner(user)) {
      _adminAuthState.value =
        _adminAuthState.value.copy(
          errorMessage = "Sign in with the verified Admin Google account (${FirebaseSyncRepository.BOOTSTRAP_ADMIN_EMAIL}) to change the secret code.",
        )
      return
    }
    _adminAuthState.value =
      _adminAuthState.value.copy(
        isResettingSecret = true,
        newSecretInput = "",
        confirmNewSecretInput = "",
        errorMessage = null,
      )
  }

  fun cancelResetSecretMode() {
    _adminAuthState.value =
      _adminAuthState.value.copy(
        isResettingSecret = false,
        needsInitialSetup = false,
        newSecretInput = "",
        confirmNewSecretInput = "",
        errorMessage = null,
      )
  }

  fun onAdminSecretInputChanged(value: String) {
    _adminAuthState.value = _adminAuthState.value.copy(secretInput = value, errorMessage = null)
  }

  fun onAdminNewSecretChanged(value: String) {
    _adminAuthState.value = _adminAuthState.value.copy(newSecretInput = value, errorMessage = null)
  }

  fun onAdminConfirmSecretChanged(value: String) {
    _adminAuthState.value = _adminAuthState.value.copy(confirmNewSecretInput = value, errorMessage = null)
  }

  fun verifyAdminSecretCode() {
    if (!connectivityMonitor.isOnlineNow()) {
      _adminAuthState.value = _adminAuthState.value.copy(errorMessage = "Internet connection required.")
      return
    }
    val entered = _adminAuthState.value.secretInput.trim()
    viewModelScope.launch {
      _adminAuthState.value = _adminAuthState.value.copy(isBusy = true, errorMessage = null)
      val result = syncRepository.verifyAdminSecretCode(entered)
      result.fold(
        onSuccess = { check ->
          when (check) {
            AdminSecretCheckResult.Verified -> {
              remoteControl.setAdminSessionVerified(true)
              _adminAuthState.value =
                AdminAuthUiState(
                  inAdminFlow = false,
                  isVerifiedAdminSession = true,
                )
            }
            AdminSecretCheckResult.NeedsInitialSetup -> {
              remoteControl.setAdminSessionVerified(false)
              _adminAuthState.value =
                _adminAuthState.value.copy(
                  isBusy = false,
                  needsInitialSetup = true,
                  newSecretInput = entered,
                  errorMessage = null,
                )
            }
            is AdminSecretCheckResult.Denied -> {
              remoteControl.setAdminSessionVerified(false)
              _adminAuthState.value =
                _adminAuthState.value.copy(
                  isBusy = false,
                  errorMessage = check.reason,
                )
            }
          }
        },
        onFailure = { error ->
          remoteControl.setAdminSessionVerified(false)
          _adminAuthState.value =
            _adminAuthState.value.copy(
              isBusy = false,
              errorMessage = error.localizedMessage ?: "Failed to verify Admin Secret Code.",
            )
        },
      )
    }
  }

  fun saveInitialAdminSecretAndEnter() {
    if (!connectivityMonitor.isOnlineNow()) {
      _adminAuthState.value = _adminAuthState.value.copy(errorMessage = "Internet connection required.")
      return
    }
    val newSecret = _adminAuthState.value.newSecretInput.trim()
    val confirmSecret = _adminAuthState.value.confirmNewSecretInput.trim()
    if (newSecret.length < 6) {
      _adminAuthState.value = _adminAuthState.value.copy(errorMessage = "Secret code must be at least 6 characters.")
      return
    }
    if (newSecret != confirmSecret) {
      _adminAuthState.value = _adminAuthState.value.copy(errorMessage = "Secret codes do not match.")
      return
    }
    viewModelScope.launch {
      _adminAuthState.value = _adminAuthState.value.copy(isBusy = true, errorMessage = null)
      syncRepository.saveAdminSecretCode(newSecret).fold(
        onSuccess = {
          remoteControl.setAdminSessionVerified(true)
          _adminAuthState.value =
            AdminAuthUiState(
              inAdminFlow = false,
              isVerifiedAdminSession = true,
            )
        },
        onFailure = { err ->
          remoteControl.setAdminSessionVerified(false)
          _adminAuthState.value =
            _adminAuthState.value.copy(
              isBusy = false,
              errorMessage = err.localizedMessage ?: "Could not save Admin Secret Code.",
            )
        },
      )
    }
  }

  fun signOutUser(credentialManager: CredentialManager) {
    settingsRepository.setMasterEnabled(false)
    AutomationForegroundService.stop(appContext, "Signed out")
    RouteTrackingForegroundService.stop(appContext)
    remoteControl.clearSession()
    _loginState.value = LoginUiState()
    GoogleAuthHelper.signOut(
      credentialManager = credentialManager,
      scope = viewModelScope,
      beforeFirebaseSignOut = { syncRepository.resetOtpVerificationOnSignOut() },
      onSignOutComplete = { _currentUser.value = null },
    )
  }

  fun logoutAdminDashboard(credentialManager: CredentialManager) {
    _adminAuthState.value = AdminAuthUiState(inAdminFlow = false, isVerifiedAdminSession = false)
    remoteControl.clearSession()
    GoogleAuthHelper.signOut(
      credentialManager = credentialManager,
      scope = viewModelScope,
      beforeFirebaseSignOut = {},
      onSignOutComplete = { _currentUser.value = null },
    )
  }

  fun clearAccountFeedbackMessage() {
    _accountFeedbackMessage.value = null
  }

  fun updateAccountPhone(phone: String) {
    if (!connectivityMonitor.isOnlineNow()) {
      _accountFeedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      _isAccountBusy.value = true
      syncRepository.updateUserContact(phone = phone, email = "").fold(
        onSuccess = { _accountFeedbackMessage.value = "Phone number updated" },
        onFailure = { e -> _accountFeedbackMessage.value = e.localizedMessage ?: "Failed to update phone number." },
      )
      _isAccountBusy.value = false
    }
  }

  fun submitUserFeedback(
    category: FeedbackCategory,
    subject: String,
    message: String,
    onSubmitted: () -> Unit = {},
  ) {
    if (!connectivityMonitor.isOnlineNow()) {
      _accountFeedbackMessage.value = "Internet connection required."
      return
    }
    if (subject.trim().isEmpty() || message.trim().isEmpty()) {
      _accountFeedbackMessage.value = "Enter both subject and message."
      return
    }
    val profile = (userProfileState.value as? UiState.Success)?.data
    val phone = profile?.phone.orEmpty()
    viewModelScope.launch {
      _isAccountBusy.value = true
      syncRepository.submitFeedback(phone, "", category, subject, message).fold(
        onSuccess = {
          _accountFeedbackMessage.value = "Feedback sent to support"
          onSubmitted()
        },
        onFailure = { e ->
          _accountFeedbackMessage.value = e.localizedMessage ?: "Failed to send feedback."
        },
      )
      _isAccountBusy.value = false
    }
  }

  fun deleteOwnFeedback(feedbackId: String) {
    if (!connectivityMonitor.isOnlineNow()) {
      _accountFeedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      syncRepository.deleteFeedback(feedbackId).fold(
        onSuccess = { _accountFeedbackMessage.value = "Ticket deleted" },
        onFailure = { e -> _accountFeedbackMessage.value = e.localizedMessage ?: "Failed to delete ticket." },
      )
    }
  }

  fun deleteOwnAccount(credentialManager: CredentialManager) {
    if (!connectivityMonitor.isOnlineNow()) {
      _accountFeedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      _isAccountBusy.value = true
      syncRepository.deleteOwnUserAccount().fold(
        onSuccess = {
          _isAccountBusy.value = false
          settingsRepository.setMasterEnabled(false)
          AutomationForegroundService.stop(appContext, "Account deleted")
          RouteTrackingForegroundService.stop(appContext)
          remoteControl.clearSession()
          _loginState.value = LoginUiState()
          GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            scope = viewModelScope,
            beforeFirebaseSignOut = {},
            onSignOutComplete = { _currentUser.value = null },
          )
        },
        onFailure = { e ->
          _isAccountBusy.value = false
          _accountFeedbackMessage.value = e.localizedMessage ?: "Failed to delete account."
        },
      )
    }
  }

  fun dismissBroadcastBanner() {
    _latestUnseenBroadcast.value = null
  }

  private fun <T> Flow<T>.asUiState(fallbackMessage: String): Flow<UiState<T>> {
    return this
      .map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(UiState.Error(rootError.message ?: fallbackMessage))
      }
  }

  companion object {
    fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val appCtx = context.applicationContext
        SessionViewModel(
          appContext = appCtx,
          connectivityMonitor = ConnectivityMonitor.getInstance(appCtx),
          syncRepository = FirebaseSyncRepository(appCtx),
          remoteControl = RemoteControlStateHolder.getInstance(appCtx),
          settingsRepository = SettingsRepository.getInstance(appCtx),
        )
      }
    }
  }
}
