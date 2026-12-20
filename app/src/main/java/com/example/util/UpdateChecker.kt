package com.example.util

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.NeonGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
  val versionCode: Int,
  val versionName: String,
  val apkUrl: String,
  val notes: String,
)

object UpdateChecker {
  // Public version file in the GitHub repo. Edit update.json on main to publish an update.
  private const val UPDATE_JSON_URL =
    "https://raw.githubusercontent.com/rsardar42723-ctrl/Rk-auto-accept-2.0/main/update.json"

  suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
      connection = (URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 8000
        requestMethod = "GET"
        setRequestProperty("Cache-Control", "no-cache")
      }
      if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
      val body = connection.inputStream.bufferedReader().use { it.readText() }
      val json = JSONObject(body)
      UpdateInfo(
        versionCode = json.optInt("versionCode", 0),
        versionName = json.optString("versionName", ""),
        apkUrl = json.optString("apkUrl", ""),
        notes = json.optString("notes", ""),
      )
    } catch (e: Exception) {
      null // Offline / bad JSON: silently skip, never crash the app.
    } finally {
      connection?.disconnect()
    }
  }
}

/**
 * Auto-checks for an update on launch and shows a visible "Check Update" button.
 * If a newer version exists, shows a dialog whose Update button opens the
 * download panel / APK link. Installing over the old app keeps data (same signature).
 */
@Composable
fun UpdateCheckHost(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var checking by remember { mutableStateOf(false) }

  fun check(manual: Boolean) {
    if (checking) return
    checking = true
    scope.launch {
      val latest = UpdateChecker.fetchLatest()
      checking = false
      when {
        latest != null && latest.versionCode > BuildConfig.VERSION_CODE && latest.apkUrl.isNotBlank() ->
          updateInfo = latest
        manual && latest == null ->
          statusMessage = "Update check kora gelo na. Internet check kore abar try korun."
        manual ->
          statusMessage = "Apnar app latest version-e ache (${BuildConfig.VERSION_NAME})."
      }
    }
  }

  LaunchedEffect(Unit) { check(manual = false) }

  TextButton(
    onClick = { check(manual = true) },
    modifier = modifier.padding(end = 8.dp, bottom = 84.dp),
  ) {
    Text(
      text = if (checking) "Checking..." else "⟳ Check Update",
      color = NeonGreen,
    )
  }

  updateInfo?.let { info ->
    AlertDialog(
      onDismissRequest = { updateInfo = null },
      title = { Text("Notun update ache!") },
      text = {
        Text(
          "Version ${info.versionName} esheche (apnar version ${BuildConfig.VERSION_NAME})." +
            if (info.notes.isNotBlank()) "\n\n${info.notes}" else "" +
            "\n\nUpdate button-e chap dile download page khulbe. Purono app delete korte hobe na, upor-ei install hobe."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            try {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
            } catch (e: Exception) {
              statusMessage = "Download page khola gelo na."
            }
            updateInfo = null
          }
        ) { Text("Update", color = NeonGreen) }
      },
      dismissButton = {
        TextButton(onClick = { updateInfo = null }) { Text("Pore") }
      },
    )
  }

  statusMessage?.let { msg ->
    AlertDialog(
      onDismissRequest = { statusMessage = null },
      title = { Text("App Update") },
      text = { Text(msg) },
      confirmButton = {
        TextButton(onClick = { statusMessage = null }) { Text("OK", color = NeonGreen) }
      },
    )
  }
}
