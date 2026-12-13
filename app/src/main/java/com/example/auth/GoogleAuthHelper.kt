package com.example.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.TextPrimary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object GoogleAuthHelper {

  private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

  @Suppress("DEPRECATION")
  private fun getSigningSha1(context: Context): String {
    return try {
      val pm = context.packageManager
      val pkg = context.packageName
      val sigBytes =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
          val signingInfo = info.signingInfo
          val certs =
            if (signingInfo?.hasMultipleSigners() == true) {
              signingInfo.apkContentsSigners
            } else {
              signingInfo?.signingCertificateHistory
            }
          certs?.firstOrNull()?.toByteArray()
        } else {
          val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
          info.signatures?.firstOrNull()?.toByteArray()
        } ?: return "unknown"
      val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
      digest.joinToString(":") { byte -> "%02X".format(byte) }
    } catch (_: Exception) {
      "unknown"
    }
  }

  @SuppressLint("DiscouragedApi")
  private fun resolveDefaultWebClientId(context: Context): String {
    return try {
      val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
      if (resId == 0) "" else context.getString(resId).trim()
    } catch (_: Exception) {
      ""
    }
  }

  fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
  ) {
    val auth = runCatching { Firebase.auth }.getOrNull()
    if (auth?.currentUser != null) {
      onAuthSuccess()
      return
    }
    val activity = context.findActivity()
    if (activity == null) {
      onUnauthenticated()
      return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isEmpty()) {
      onUnauthenticated()
      return
    }
    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request =
      GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          onAuthSuccess()
        } else {
          onUnauthenticated()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        onUnauthenticated()
      }
    }
  }

  fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
  ) {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId.isEmpty()) {
      onAuthError("Google Sign-In configuration missing: google-services.json not found")
      return
    }
    val activity = context.findActivity()
    if (activity == null) {
      onAuthError("Unable to launch sign-in sheet from current context")
      return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          onAuthSuccess()
        } else {
          onAuthError("Unexpected credential type")
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        onAuthCancelled()
        val detail = e.message?.takeIf { it.isNotBlank() } ?: "cancelled or rejected"
        onAuthError("Google Sign-In failed ($detail). APK SHA-1: ${getSigningSha1(context)}")
      } catch (e: CancellationException) {
        throw e
      } catch (e: NoCredentialException) {
        Log.w("Auth", "No Google credential available: ${e.message}", e)
        onAuthError("No Google account found on this device. Add a Google account in Settings.")
      } catch (e: GetCredentialProviderConfigurationException) {
        Log.e("Auth", "Google Credential provider unavailable: ${e.message}", e)
        onAuthError("Google Play Services sign-in is unavailable on this device.")
      } catch (e: Exception) {
        Log.e("Auth", "Google Sign-In failed", e)
        val msg = e.localizedMessage ?: "Sign in failed"
        onAuthError("$msg (APK SHA-1: ${getSigningSha1(context)})")
      }
    }
  }

  fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    beforeFirebaseSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {},
  ) {
    scope.launch {
      withContext(NonCancellable) {
        try {
          beforeFirebaseSignOut()
        } catch (e: Exception) {
          Log.w("Auth", "Pre-signout cleanup warning: ${e.message}")
        }
        try {
          credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
          Log.w("Auth", "Failed to clear credential state: ${e.message}")
        } finally {
          runCatching { Firebase.auth.signOut() }
          onSignOutComplete()
        }
      }
    }
  }
}

@Composable
fun GoogleSignInButton(
  label: String = "Sign in with Google",
  connectedEmail: String? = null,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  modifier: Modifier = Modifier,
  testTag: String = "btn_google_sign_in",
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }

  OutlinedButton(
    onClick = {
      isLoading = true
      GoogleAuthHelper.onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          isLoading = false
          onAuthSuccess()
        },
        onAuthError = { msg ->
          isLoading = false
          onAuthError(msg)
        },
        scope = scope,
        onAuthCancelled = { isLoading = false },
      )
    },
    enabled = !isLoading,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor = ObsidianCardElevated,
        contentColor = TextPrimary,
      ),
    modifier = modifier.fillMaxWidth().height(50.dp).testTag(testTag),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        color = CyberCyan,
        strokeWidth = 2.dp,
      )
    } else {
      Icon(
        imageVector = Icons.Filled.AccountCircle,
        contentDescription = null,
        tint = CyberCyan,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (!connectedEmail.isNullOrBlank()) "$label ($connectedEmail)" else label,
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
      )
    }
  }
}
