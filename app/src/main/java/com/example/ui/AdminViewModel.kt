package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirebaseSyncRepository
import com.example.data.RemoteControlStateHolder
import com.example.model.AppConfig
import com.example.model.BroadcastMessage
import com.example.model.BroadcastPriority
import com.example.model.FeedbackRecord
import com.example.model.FeedbackStatus
import com.example.model.UiState
import com.example.model.UserRecord
import com.example.util.ConnectivityMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
  private val adminUid: String,
  private val connectivityMonitor: ConnectivityMonitor,
  private val syncRepository: FirebaseSyncRepository,
  private val remoteControl: RemoteControlStateHolder,
) : ViewModel() {

  val usersState: StateFlow<UiState<List<UserRecord>>> =
    remoteControl.adminSessionVerified
      .flatMapLatest { verified ->
        if (!verified) {
          flowOf(UiState.Error("Admin Secret Code required."))
        } else {
          syncRepository.observeAllUsersForAdmin(adminUid)
            .asUiState("Failed to load registered users")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val broadcastsState: StateFlow<UiState<List<BroadcastMessage>>> =
    remoteControl.adminSessionVerified
      .flatMapLatest { verified ->
        if (!verified) {
          flowOf(UiState.Error("Admin Secret Code required."))
        } else {
          syncRepository.observeAllBroadcastsForAdmin(adminUid)
            .asUiState("Failed to load broadcasts")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val globalConfigState: StateFlow<UiState<AppConfig>> =
    remoteControl.adminSessionVerified
      .flatMapLatest { verified ->
        if (!verified) {
          flowOf(UiState.Error("Admin Secret Code required."))
        } else {
          syncRepository.observeGlobalConfig(adminUid)
            .asUiState("Failed to load app controls")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val feedbackState: StateFlow<UiState<List<FeedbackRecord>>> =
    remoteControl.adminSessionVerified
      .flatMapLatest { verified ->
        if (!verified) {
          flowOf(UiState.Error("Admin Secret Code required."))
        } else {
          syncRepository.observeAllFeedbackForAdmin(adminUid)
            .asUiState("Failed to load feedback tickets")
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  private val _feedbackMessage = MutableStateFlow<String?>(null)
  val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

  private val _isMutating = MutableStateFlow(false)
  val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

  fun clearFeedback() {
    _feedbackMessage.value = null
  }

  private fun requireAdminAuthorized(): Boolean {
    if (!remoteControl.isAdminSessionVerifiedNow()) {
      _feedbackMessage.value = "Admin Secret Code verification required."
      return false
    }
    return true
  }

  fun toggleUserBlocked(user: UserRecord) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required to update user access."
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      val nextBlocked = !user.blocked
      val contactLabel = user.phone.ifBlank { user.email }.ifBlank { user.userId }
      syncRepository.setUserBlocked(user.userId, nextBlocked).fold(
        onSuccess = {
          _feedbackMessage.value =
            if (nextBlocked) "Blocked $contactLabel" else "Unblocked $contactLabel"
        },
        onFailure = { e ->
          _feedbackMessage.value = e.localizedMessage ?: "Failed to update block status."
        },
      )
      _isMutating.value = false
    }
  }

  fun resetUserOtp(user: UserRecord) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    val label = user.phone.ifBlank { user.email }.ifBlank { user.userId }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.resetUserOtpVerification(user.userId).fold(
        onSuccess = { _feedbackMessage.value = "Reset OTP status for $label" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to reset OTP status." },
      )
      _isMutating.value = false
    }
  }

  fun deleteUser(user: UserRecord) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    val label = user.phone.ifBlank { user.email }.ifBlank { user.userId }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.deleteUserRecord(user.userId).fold(
        onSuccess = { _feedbackMessage.value = "Removed user $label" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to remove user." },
      )
      _isMutating.value = false
    }
  }

  fun replyToFeedback(
    feedbackId: String,
    status: FeedbackStatus,
    adminReply: String,
  ) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.replyToFeedback(feedbackId, status, adminReply).fold(
        onSuccess = { _feedbackMessage.value = "Feedback updated (${status.label})" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to update feedback." },
      )
      _isMutating.value = false
    }
  }

  fun deleteFeedback(feedbackId: String) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      syncRepository.deleteFeedback(feedbackId).fold(
        onSuccess = { _feedbackMessage.value = "Feedback deleted" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to delete feedback." },
      )
    }
  }

  fun saveGlobalAppConfig(
    autoAcceptEnabled: Boolean,
    routeTrackingEnabled: Boolean,
    broadcastsEnabled: Boolean,
    maintenanceMode: Boolean,
    maintenanceMessage: String,
  ) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required to save app controls."
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.updateGlobalAppConfig(
        autoAcceptEnabled = autoAcceptEnabled,
        routeTrackingEnabled = routeTrackingEnabled,
        broadcastsEnabled = broadcastsEnabled,
        maintenanceMode = maintenanceMode,
        maintenanceMessage = maintenanceMessage,
      ).fold(
        onSuccess = { _feedbackMessage.value = "Remote app controls updated live" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to save controls." },
      )
      _isMutating.value = false
    }
  }

  fun publishBroadcast(
    title: String,
    message: String,
    priority: BroadcastPriority,
  ) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required to send broadcasts."
      return
    }
    if (title.trim().isEmpty() || message.trim().isEmpty()) {
      _feedbackMessage.value = "Enter both a broadcast title and message."
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.publishBroadcast(title, message, priority).fold(
        onSuccess = { _feedbackMessage.value = "Broadcast published to all active users" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to publish broadcast." },
      )
      _isMutating.value = false
    }
  }

  fun toggleBroadcastActive(broadcast: BroadcastMessage) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      syncRepository.toggleBroadcastActive(broadcast.id, !broadcast.active).fold(
        onSuccess = {
          _feedbackMessage.value =
            if (!broadcast.active) "Broadcast activated" else "Broadcast archived"
        },
        onFailure = { e ->
          _feedbackMessage.value = e.localizedMessage ?: "Failed to update broadcast."
        },
      )
    }
  }

  fun deleteBroadcast(broadcastId: String) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    viewModelScope.launch {
      syncRepository.deleteBroadcast(broadcastId).fold(
        onSuccess = { _feedbackMessage.value = "Broadcast deleted" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to delete broadcast." },
      )
    }
  }

  fun updatePersonalSecretCode(newSecret: String) {
    if (!requireAdminAuthorized()) return
    if (!connectivityMonitor.isOnlineNow()) {
      _feedbackMessage.value = "Internet connection required."
      return
    }
    if (newSecret.trim().length < 6) {
      _feedbackMessage.value = "Personal Admin Secret Code must be at least 6 characters."
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      syncRepository.saveAdminSecretCode(newSecret).fold(
        onSuccess = { _feedbackMessage.value = "Personal Admin Secret Code updated securely" },
        onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Failed to update secret code." },
      )
      _isMutating.value = false
    }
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
    fun factory(context: Context, adminUid: String): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        val appCtx = context.applicationContext
        AdminViewModel(
          adminUid = adminUid,
          connectivityMonitor = ConnectivityMonitor.getInstance(appCtx),
          syncRepository = FirebaseSyncRepository(appCtx),
          remoteControl = RemoteControlStateHolder.getInstance(appCtx),
        )
      }
    }
  }
}
