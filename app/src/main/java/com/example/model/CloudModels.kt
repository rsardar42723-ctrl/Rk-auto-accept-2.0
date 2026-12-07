package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserRecord(
  val userId: String = "",
  val phone: String = "",
  val email: String = "",
  val otpVerified: Boolean = false,
  val blocked: Boolean = false,
  val lastActiveOnline: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class OtpChallengeRecord(
  val userId: String = "",
  val codeHash: String = "",
  val phone: String = "",
  val email: String = "",
  val expiresAtMs: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
  val adminUid: String = "",
  val email: String = "",
  val secretSalt: String = "",
  val secretHash: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
  val autoAcceptEnabled: Boolean = true,
  val routeTrackingEnabled: Boolean = true,
  val broadcastsEnabled: Boolean = true,
  val maintenanceMode: Boolean = false,
  val maintenanceMessage: String = "",
  val updatedBy: String = "",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class BroadcastPriority(val label: String) {
  INFO("Info"),
  ALERT("Alert"),
  URGENT("Urgent"),
  ;

  companion object {
    fun safeFrom(raw: String?): BroadcastPriority {
      return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
  }
}

@Keep
@IgnoreExtraProperties
data class BroadcastMessage(
  @DocumentId val id: String = "",
  val title: String = "",
  val message: String = "",
  val priority: String = BroadcastPriority.INFO.name,
  val active: Boolean = true,
  val senderUid: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun priorityEnum(): BroadcastPriority = BroadcastPriority.safeFrom(priority)
}

enum class FeedbackCategory(val label: String) {
  FEEDBACK("Feedback"),
  BUG("Bug"),
  SUPPORT("Help"),
  ;

  companion object {
    fun safeFrom(raw: String?): FeedbackCategory {
      return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FEEDBACK
    }
  }
}

enum class FeedbackStatus(val label: String) {
  OPEN("Open"),
  REVIEWED("Reviewed"),
  RESOLVED("Resolved"),
  ;

  companion object {
    fun safeFrom(raw: String?): FeedbackStatus {
      return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
  }
}

@Keep
@IgnoreExtraProperties
data class FeedbackRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val userPhone: String = "",
  val userEmail: String = "",
  val category: String = FeedbackCategory.FEEDBACK.name,
  val subject: String = "",
  val message: String = "",
  val status: String = FeedbackStatus.OPEN.name,
  val adminReply: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun categoryEnum(): FeedbackCategory = FeedbackCategory.safeFrom(category)

  fun statusEnum(): FeedbackStatus = FeedbackStatus.safeFrom(status)
}

sealed class UiState<out T> {
  data object Loading : UiState<Nothing>()
  data class Success<T>(val data: T) : UiState<T>()
  data class Error(val message: String) : UiState<Nothing>()
}
