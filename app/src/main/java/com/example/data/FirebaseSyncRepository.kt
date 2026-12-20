package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.model.AdminRecord
import com.example.model.AppConfig
import com.example.model.BroadcastMessage
import com.example.model.BroadcastPriority
import com.example.model.FeedbackCategory
import com.example.model.FeedbackRecord
import com.example.model.FeedbackStatus
import com.example.model.OtpChallengeRecord
import com.example.model.UserRecord
import com.example.util.SecurityHashUtil
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed class AdminSecretCheckResult {
  data object Verified : AdminSecretCheckResult()
  data object NeedsInitialSetup : AdminSecretCheckResult()
  data class Denied(val reason: String) : AdminSecretCheckResult()
}

class FirebaseSyncRepository(
  private val db: FirebaseFirestore?,
  private val auth: FirebaseAuth?,
) {
  constructor(context: Context) : this(
    db = createFirestoreOrNull(context),
    auth = getAuthOrNull(context),
  )

  fun isFirebaseReady(): Boolean = db != null && auth != null

  private fun requireDb(): FirebaseFirestore {
    return db ?: throw IllegalStateException("Firebase google-services.json configuration missing in APK.")
  }

  private fun requireUserId(): String {
    val firebaseAuth = auth
      ?: throw IllegalStateException("Firebase google-services.json configuration missing in APK.")
    return firebaseAuth.currentUser?.uid?.takeIf { it.isNotBlank() }
      ?: throw IllegalStateException("Please verify Google account first.")
  }

  private fun isValidId(id: String): Boolean {
    return id.isNotBlank() && id.length <= 128 && id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
  }

  private fun unwrapFirestoreFailure(error: Throwable, operationType: OperationType, path: String, expectedUid: String?): Nothing {
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val exceptionToLog = firestoreError ?: (error as? Exception)
    if (exceptionToLog != null && (expectedUid == null || auth?.currentUser?.uid == expectedUid)) {
      handleFirestoreError(exceptionToLog, operationType, path)
    }
    throw (firestoreError ?: error)
  }

  fun observeCurrentUser(uid: String): Flow<UserRecord?> = flow {
    val firestore = db
    if (firestore == null || uid.isBlank() || !isValidId(uid)) {
      emit(null)
      return@flow
    }
    val path = "users/$uid"
    emitAll(
      firestore.collection("users").document(uid)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else snapshot.toObject(UserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.GET, path, uid) },
    )
  }

  fun observeGlobalConfig(uid: String): Flow<AppConfig> = flow {
    val firestore = db
    if (firestore == null || uid.isBlank()) {
      emit(AppConfig())
      return@flow
    }
    val path = "app_config/global"
    emitAll(
      firestore.collection("app_config").document("global")
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) AppConfig()
          else snapshot.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: AppConfig()
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.GET, path, uid) },
    )
  }

  fun observeActiveBroadcasts(uid: String): Flow<List<BroadcastMessage>> = flow {
    val firestore = db
    if (firestore == null || uid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "broadcasts"
    emitAll(
      firestore.collection("broadcasts")
        .whereEqualTo("active", true)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(BroadcastMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.LIST, path, uid) },
    )
  }

  fun observeAllUsersForAdmin(adminUid: String): Flow<List<UserRecord>> = flow {
    val firestore = db
    if (firestore == null || adminUid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "users"
    emitAll(
      firestore.collection("users")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(UserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid) },
    )
  }

  fun observeAllBroadcastsForAdmin(adminUid: String): Flow<List<BroadcastMessage>> = flow {
    val firestore = db
    if (firestore == null || adminUid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "broadcasts"
    emitAll(
      firestore.collection("broadcasts")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(BroadcastMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid) },
    )
  }

  fun observeMyFeedback(uid: String): Flow<List<FeedbackRecord>> = flow {
    val firestore = db
    if (firestore == null || uid.isBlank() || !isValidId(uid)) {
      emit(emptyList())
      return@flow
    }
    val path = "feedback"
    emitAll(
      firestore.collection("feedback")
        .whereEqualTo("userId", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(FeedbackRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.LIST, path, uid) },
    )
  }

  fun observeAllFeedbackForAdmin(adminUid: String): Flow<List<FeedbackRecord>> = flow {
    val firestore = db
    if (firestore == null || adminUid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "feedback"
    emitAll(
      firestore.collection("feedback")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(FeedbackRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error -> unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid) },
    )
  }

  suspend fun upsertUserContactAndIssueOtp(
    phone: String,
    email: String = "",
    codeHash: String,
    expiresAtMs: Long,
  ): Result<Unit> {
    val cleanPhone = phone.trim()
    val cleanEmail = email.trim()
    var path = "users"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      require(isValidId(uid)) { "Invalid user identifier." }
      require(cleanPhone.length in 6..24) {
        "Enter a valid phone number (6 to 24 digits)."
      }
      val validEmail = cleanEmail.isEmpty() || (cleanEmail.length in 3..120 && cleanEmail.contains("@"))
      require(validEmail) { "Enter a valid email address." }
      require(codeHash.length in 32..128) { "Invalid verification hash." }

      val userRef = firestore.collection("users").document(uid)
      path = userRef.path
      val existingUser = userRef.get().await()
      if (!existingUser.exists()) {
        val createUserPayload =
          mapOf(
            "userId" to uid,
            "phone" to cleanPhone,
            "email" to cleanEmail,
            "otpVerified" to false,
            "blocked" to false,
            "lastActiveOnline" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.set(createUserPayload).await()
      } else {
        val updateUserPayload =
          mapOf(
            "phone" to cleanPhone,
            "email" to cleanEmail,
            "lastActiveOnline" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        userRef.update(updateUserPayload).await()
      }

      val challengeRef = userRef.collection("private").document("otp_challenge")
      path = challengeRef.path
      val existingChallenge = challengeRef.get().await()
      if (!existingChallenge.exists()) {
        val createChallengePayload =
          mapOf(
            "userId" to uid,
            "codeHash" to codeHash,
            "phone" to cleanPhone,
            "email" to cleanEmail,
            "expiresAtMs" to expiresAtMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        challengeRef.set(createChallengePayload).await()
      } else {
        val updateChallengePayload =
          mapOf(
            "codeHash" to codeHash,
            "phone" to cleanPhone,
            "email" to cleanEmail,
            "expiresAtMs" to expiresAtMs,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        challengeRef.update(updateChallengePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun verifyOtpChallenge(
    enteredOtp: String,
    phone: String,
    email: String,
  ): Result<Boolean> {
    val trimmedOtp = enteredOtp.trim()
    if (trimmedOtp.isEmpty()) {
      return Result.success(false)
    }
    var path = "users"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      val userRef = firestore.collection("users").document(uid)
      val challengeRef = userRef.collection("private").document("otp_challenge")
      path = challengeRef.path
      val challengeSnap = challengeRef.get().await()
      if (!challengeSnap.exists()) {
        return Result.success(false)
      }
      val challenge =
        challengeSnap.toObject(OtpChallengeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: return Result.success(false)

      if (System.currentTimeMillis() > challenge.expiresAtMs) {
        return Result.success(false)
      }

      val expectedHash = challenge.codeHash
      val candidateHash = SecurityHashUtil.sha256Hex(trimmedOtp)
      val valid = SecurityHashUtil.constantTimeEquals(candidateHash, expectedHash)
      if (!valid) {
        return Result.success(false)
      }

      val trimmedPhone = phone.trim()
      val trimmedEmail = email.trim()
      val cleanPhone = if (trimmedPhone.length in 6..24) trimmedPhone else challenge.phone
      val cleanEmail = if (trimmedEmail.isNotEmpty()) trimmedEmail else challenge.email
      path = userRef.path
      userRef.update(
        mapOf(
          "phone" to cleanPhone,
          "email" to cleanEmail,
          "otpVerified" to true,
          "lastActiveOnline" to true,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()

      Result.success(true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }


  // Email-only login profile upsert. Creates users/{uid} on first Google
  // (email) sign-in; on later logins refreshes email/verified flags without
  // touching phone or blocked status.
  suspend fun ensureEmailUserProfile(): Result<Unit> {
    var path = "users"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      val email = auth?.currentUser?.email?.trim().orEmpty().take(120)
      require(email.length >= 3 && email.contains("@")) { "Email address missing from Google sign-in." }
      val userRef = firestore.collection("users").document(uid)
      path = userRef.path
      val existingUser = userRef.get().await()
      if (!existingUser.exists()) {
        userRef.set(
          mapOf(
            "userId" to uid,
            "phone" to "",
            "email" to email,
            "otpVerified" to true,
            "blocked" to false,
            "lastActiveOnline" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      } else {
        userRef.update(
          mapOf(
            "email" to email,
            "otpVerified" to true,
            "lastActiveOnline" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun resetOtpVerificationOnSignOut(): Result<Unit> {
    val firestore = db ?: return Result.success(Unit)
    val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
    val userRef = firestore.collection("users").document(uid)
    return try {
      val snap = userRef.get().await()
      if (snap.exists()) {
        userRef.update(
          mapOf(
            "otpVerified" to false,
            "lastActiveOnline" to false,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, userRef.path)
      Result.failure(e)
    }
  }

  suspend fun verifyAdminSecretCode(enteredCode: String): Result<AdminSecretCheckResult> {
    val firestore = db
    val currentUser = auth?.currentUser
    if (firestore == null || auth == null) {
      return Result.success(AdminSecretCheckResult.Denied("Firebase configuration missing in APK."))
    }
    if (currentUser == null || currentUser.uid.isBlank()) {
      return Result.success(AdminSecretCheckResult.Denied("Please sign in with the Admin Google account first."))
    }
    val uid = currentUser.uid
    val email = currentUser.email?.trim().orEmpty()
    val isBootstrappedOwner =
      email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && currentUser.isEmailVerified

    val adminDocRef = firestore.collection("admins").document(uid)
    return try {
      val adminSnap =
        try {
          adminDocRef.get().await()
        } catch (e: FirebaseFirestoreException) {
          if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && !isBootstrappedOwner) {
            return Result.success(
              AdminSecretCheckResult.Denied("Signed-in account is not authorized as Admin."),
            )
          }
          throw e
        }

      if (!adminSnap.exists() && !isBootstrappedOwner) {
        return Result.success(
          AdminSecretCheckResult.Denied("Signed-in account ($email) is not authorized for Admin access."),
        )
      }

      val adminRecord =
        if (adminSnap.exists()) {
          adminSnap.toObject(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
          null
        }

      val rawEnvSecret = BuildConfig.ADMIN_SECRET_CODE.trim()
      val envSecret =
        if (rawEnvSecret == "UNCONFIGURED_PLACEHOLDER" || rawEnvSecret.isEmpty()) "" else rawEnvSecret
      val trimmedInput = enteredCode.trim()

      val hasStoredHash = adminRecord != null &&
        adminRecord.secretSalt.length >= 16 &&
        adminRecord.secretHash.length >= 64

      if (!hasStoredHash && envSecret.isEmpty()) {
        return Result.success(AdminSecretCheckResult.NeedsInitialSetup)
      }

      if (trimmedInput.isEmpty()) {
        return Result.success(AdminSecretCheckResult.Denied("Invalid Admin Secret Code"))
      }

      val matchesFirestoreHash =
        hasStoredHash &&
          SecurityHashUtil.constantTimeEquals(
            SecurityHashUtil.hashSecretWithSalt(trimmedInput, adminRecord.secretSalt),
            adminRecord.secretHash,
          )

      val matchesBuildConfigSecret =
        envSecret.isNotEmpty() && SecurityHashUtil.constantTimeEquals(trimmedInput, envSecret)

      val isAuthorized =
        if (hasStoredHash) {
          matchesFirestoreHash
        } else {
          matchesBuildConfigSecret
        }

      if (isAuthorized) {
        Result.success(AdminSecretCheckResult.Verified)
      } else {
        Result.success(AdminSecretCheckResult.Denied("Invalid Admin Secret Code"))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, adminDocRef.path)
      Result.failure(e)
    }
  }

  suspend fun saveAdminSecretCode(newSecretCode: String): Result<Unit> {
    val cleanCode = newSecretCode.trim()
    var path = "admins"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      val email = auth?.currentUser?.email?.trim().orEmpty()
      require(cleanCode.length >= 6) { "Personal Admin Secret Code must be at least 6 characters." }
      require(email.length in 3..120) { "Verified Admin email is required." }

      val salt = SecurityHashUtil.generateSaltHex(16)
      val hash = SecurityHashUtil.hashSecretWithSalt(cleanCode, salt)
      val docRef = firestore.collection("admins").document(uid)
      path = docRef.path

      val existing = docRef.get().await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "adminUid" to uid,
            "email" to email,
            "secretSalt" to salt,
            "secretHash" to hash,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      } else {
        docRef.update(
          mapOf(
            "secretSalt" to salt,
            "secretHash" to hash,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun setUserBlocked(targetUid: String, blocked: Boolean): Result<Unit> {
    var path = "users/$targetUid"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(targetUid)) { "Invalid target user ID." }
      val docRef = firestore.collection("users").document(targetUid)
      path = docRef.path
      docRef.update(
        mapOf(
          "blocked" to blocked,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateGlobalAppConfig(
    autoAcceptEnabled: Boolean,
    routeTrackingEnabled: Boolean,
    broadcastsEnabled: Boolean,
    maintenanceMode: Boolean,
    maintenanceMessage: String,
  ): Result<Unit> {
    val cleanMsg = maintenanceMessage.trim().take(300)
    var path = "app_config/global"
    return try {
      val firestore = requireDb()
      val adminUid = requireUserId()
      val docRef = firestore.collection("app_config").document("global")
      path = docRef.path
      val payload =
        mapOf(
          "autoAcceptEnabled" to autoAcceptEnabled,
          "routeTrackingEnabled" to routeTrackingEnabled,
          "broadcastsEnabled" to broadcastsEnabled,
          "maintenanceMode" to maintenanceMode,
          "maintenanceMessage" to cleanMsg,
          "updatedBy" to adminUid,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      val snap = docRef.get().await()
      if (!snap.exists()) {
        docRef.set(payload).await()
      } else {
        docRef.update(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun publishBroadcast(
    title: String,
    message: String,
    priority: BroadcastPriority,
  ): Result<Unit> {
    val cleanTitle = title.trim()
    val cleanMessage = message.trim()
    var path = "broadcasts"
    return try {
      val firestore = requireDb()
      val adminUid = requireUserId()
      require(cleanTitle.length in 1..100) { "Broadcast title must be 1 to 100 characters." }
      require(cleanMessage.length in 1..1000) { "Broadcast message must be 1 to 1000 characters." }

      val docRef = firestore.collection("broadcasts").document()
      path = docRef.path
      val payload =
        mapOf(
          "title" to cleanTitle,
          "message" to cleanMessage,
          "priority" to priority.name,
          "active" to true,
          "senderUid" to adminUid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleBroadcastActive(broadcastId: String, active: Boolean): Result<Unit> {
    var path = "broadcasts/$broadcastId"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(broadcastId)) { "Invalid broadcast ID." }
      val docRef = firestore.collection("broadcasts").document(broadcastId)
      path = docRef.path
      docRef.update(
        mapOf(
          "active" to active,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateUserContact(phone: String, email: String = ""): Result<Unit> {
    val cleanPhone = phone.trim()
    val cleanEmail = email.trim()
    var path = "users"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      require(isValidId(uid)) { "Invalid user identifier." }
      require(cleanPhone.length in 6..24) { "Phone number must be between 6 and 24 digits." }
      val validEmail = cleanEmail.isEmpty() || (cleanEmail.length in 3..120 && cleanEmail.contains("@"))
      require(validEmail) { "Enter a valid email address." }
      val userRef = firestore.collection("users").document(uid)
      path = userRef.path
      userRef.update(
        mapOf(
          "phone" to cleanPhone,
          "email" to cleanEmail,
          "lastActiveOnline" to true,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteOwnUserAccount(): Result<Unit> {
    var path = "users"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      require(isValidId(uid)) { "Invalid user identifier." }
      val userRef = firestore.collection("users").document(uid)
      val challengeRef = userRef.collection("private").document("otp_challenge")
      path = challengeRef.path
      runCatching { challengeRef.delete().await() }
      path = userRef.path
      userRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun submitFeedback(
    userPhone: String,
    userEmail: String,
    category: FeedbackCategory,
    subject: String,
    message: String,
  ): Result<Unit> {
    val cleanSubject = subject.trim()
    val cleanMessage = message.trim()
    val cleanPhone = userPhone.trim().take(24)
    val cleanEmail = userEmail.trim().take(120)
    var path = "feedback"
    return try {
      val firestore = requireDb()
      val uid = requireUserId()
      require(isValidId(uid)) { "Invalid user identifier." }
      require(cleanSubject.length in 1..100) { "Subject must be 1 to 100 characters." }
      require(cleanMessage.length in 1..1000) { "Message must be 1 to 1000 characters." }

      val docRef = firestore.collection("feedback").document()
      path = docRef.path
      docRef.set(
        mapOf(
          "userId" to uid,
          "userPhone" to cleanPhone,
          "userEmail" to cleanEmail,
          "category" to category.name,
          "subject" to cleanSubject,
          "message" to cleanMessage,
          "status" to FeedbackStatus.OPEN.name,
          "adminReply" to "",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun replyToFeedback(
    feedbackId: String,
    status: FeedbackStatus,
    adminReply: String,
  ): Result<Unit> {
    val cleanReply = adminReply.trim().take(1000)
    var path = "feedback/$feedbackId"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(feedbackId)) { "Invalid feedback ID." }
      val docRef = firestore.collection("feedback").document(feedbackId)
      path = docRef.path
      docRef.update(
        mapOf(
          "status" to status.name,
          "adminReply" to cleanReply,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteFeedback(feedbackId: String): Result<Unit> {
    var path = "feedback/$feedbackId"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(feedbackId)) { "Invalid feedback ID." }
      val docRef = firestore.collection("feedback").document(feedbackId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun resetUserOtpVerification(targetUid: String): Result<Unit> {
    var path = "users/$targetUid"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(targetUid)) { "Invalid target user ID." }
      val docRef = firestore.collection("users").document(targetUid)
      path = docRef.path
      docRef.update(
        mapOf(
          "otpVerified" to false,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteUserRecord(targetUid: String): Result<Unit> {
    var path = "users/$targetUid"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(targetUid)) { "Invalid target user ID." }
      val docRef = firestore.collection("users").document(targetUid)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteBroadcast(broadcastId: String): Result<Unit> {
    var path = "broadcasts/$broadcastId"
    return try {
      val firestore = requireDb()
      requireUserId()
      require(isValidId(broadcastId)) { "Invalid broadcast ID." }
      val docRef = firestore.collection("broadcasts").document(broadcastId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  companion object {
    const val BOOTSTRAP_ADMIN_EMAIL = "rahulking2759@gmail.com"

    fun ensureFirebaseInitialized(context: Context): Boolean {
      val appCtx = context.applicationContext
      if (FirebaseApp.getApps(appCtx).isNotEmpty()) return true
      return runCatching { FirebaseApp.initializeApp(appCtx) != null }.getOrDefault(false)
    }

    fun getAuthOrNull(context: Context): FirebaseAuth? {
      if (!ensureFirebaseInitialized(context)) return null
      return runCatching { Firebase.auth }.getOrNull()
    }

    fun createFirestoreOrNull(context: Context): FirebaseFirestore? {
      val appCtx = context.applicationContext
      if (!ensureFirebaseInitialized(appCtx)) return null
      return runCatching {
        FirebaseFirestore.getInstance(
          appCtx.getString(R.string.firestore_database_id),
        )
      }.getOrNull()
    }
  }
}
