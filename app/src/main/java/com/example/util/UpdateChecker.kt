package com.example.util

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.ui.theme.NeonGreen
import kotlinx.coroutines.Dispatchers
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
 * Silent auto-check on launch. Nothing is visible unless a newer version
 * exists in update.json; only then the update dialog appears.
 */
@Composable
fun UpdateCheckHost(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

  LaunchedEffect(Unit) {
    val latest = UpdateChecker.fetchLatest()
    if (latest != null && latest.versionCode > BuildConfig.VERSION_CODE && latest.apkUrl.isNotBlank()) {
      updateInfo = latest
    }
  }

  updateInfo?.let { info ->
    AlertDialog(
      onDismissRequest = { updateInfo = null },
      title = { Text("Notun update ache!") },
      text = {
        Text(
          "Version ${info.versionName} esheche." +
            if (info.notes.isNotBlank()) "\n\n${info.notes}" else ""
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            try {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
            } catch (_: Exception) {}
            updateInfo = null
          }
        ) { Text("Update", color = NeonGreen) }
      },
      dismissButton = {
        TextButton(onClick = { updateInfo = null }) { Text("Pore") }
      },
    )
  }
}
