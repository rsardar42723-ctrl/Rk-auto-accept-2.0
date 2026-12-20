package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.ui.theme.NeonGreen
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UpdateInfo(
  val versionCode: Int,
  val versionName: String,
  val apkUrl: String,
  val notes: String,
)

object UpdateChecker {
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
      null
    } finally {
      connection?.disconnect()
    }
  }

  /** Downloads the APK inside the app. Returns the file, or null on failure. */
  suspend fun downloadApk(
    context: Context,
    apkUrl: String,
    onProgress: (Int) -> Unit,
  ): File? = withContext(Dispatchers.IO) {
    var url = apkUrl
    var connection: HttpURLConnection? = null
    try {
      var redirects = 0
      while (true) {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
          connectTimeout = 15000
          readTimeout = 30000
          instanceFollowRedirects = false
          setRequestProperty("Cache-Control", "no-cache")
        }
        val code = connection.responseCode
        if (code in listOf(301, 302, 303, 307, 308)) {
          val location = connection.getHeaderField("Location") ?: return@withContext null
          connection.disconnect()
          if (++redirects > 5) return@withContext null
          url = URL(URL(url), location).toString()
          continue
        }
        if (code != HttpURLConnection.HTTP_OK) return@withContext null
        break
      }
      val conn = connection ?: return@withContext null
      val total = conn.contentLengthLong
      val dir = File(context.cacheDir, "updates").apply { mkdirs() }
      val outFile = File(dir, "RK-Auto-Accept.apk")
      conn.inputStream.use { input ->
        outFile.outputStream().use { output ->
          val buffer = ByteArray(64 * 1024)
          var downloaded = 0L
          while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            downloaded += read
            if (total > 0) {
              val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
              withContext(Dispatchers.Main) { onProgress(pct) }
            }
          }
        }
      }
      if (outFile.length() < 1_000_000L) null else outFile
    } catch (e: Exception) {
      null
    } finally {
      connection?.disconnect()
    }
  }

  /** Opens the Android system installer for the downloaded APK. */
  fun installApk(context: Context, apkFile: File): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
      ) {
        // System requires the user to allow installs from this app once.
        context.startActivity(
          Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
          ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
      }
      val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
      )
      context.startActivity(
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      )
      true
    } catch (e: Exception) {
      false
    }
  }
}

/**
 * Silent auto-check on launch. If a newer version exists, tapping Update
 * downloads the APK inside the app (progress shown) and opens the system
 * installer. It never opens a browser or panel.
 */
@Composable
fun UpdateCheckHost(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
  var downloading by remember { mutableStateOf(false) }
  var progress by remember { mutableIntStateOf(0) }
  var errorText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    val latest = UpdateChecker.fetchLatest()
    if (latest != null && latest.versionCode > BuildConfig.VERSION_CODE && latest.apkUrl.isNotBlank()) {
      updateInfo = latest
    }
  }

  updateInfo?.let { info ->
    AlertDialog(
      onDismissRequest = { if (!downloading) updateInfo = null },
      title = { Text("Notun update ache!") },
      text = {
        Column {
          if (downloading) {
            Text("Download hochhe... $progress%")
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
              progress = { progress / 100f },
              modifier = Modifier.fillMaxWidth(),
              color = NeonGreen,
            )
          } else {
            Text(
              "Version ${info.versionName} esheche." +
                if (info.notes.isNotBlank()) "\n\n${info.notes}" else ""
            )
            errorText?.let {
              Spacer(modifier = Modifier.height(8.dp))
              Text(it)
            }
          }
        }
      },
      confirmButton = {
        if (!downloading) {
          TextButton(
            onClick = {
              downloading = true
              progress = 0
              errorText = null
              scope.launch {
                val file = UpdateChecker.downloadApk(context, info.apkUrl) { progress = it }
                downloading = false
                if (file == null) {
                  errorText = "Download hoyni. Internet check kore abar try korun."
                } else if (UpdateChecker.installApk(context, file)) {
                  updateInfo = null
                } else {
                  errorText = "Install allow kore abar Update chap din."
                }
              }
            }
          ) { Text("Update", color = NeonGreen) }
        }
      },
      dismissButton = {
        if (!downloading) {
          TextButton(onClick = { updateInfo = null }) { Text("Pore") }
        }
      },
    )
  }
}
