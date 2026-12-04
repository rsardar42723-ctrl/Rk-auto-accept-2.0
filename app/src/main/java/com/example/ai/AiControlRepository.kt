package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.example.model.PlatformType
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class AppControlSnapshot(
  val masterEnabled: Boolean,
  val enabledPlatforms: Set<PlatformType>,
  val minFareInr: Double,
  val maxPickupDistanceKm: Double,
  val minEarningPerKmInr: Double,
  val dailyEarningTargetInr: Double,
  val tripLockEnabled: Boolean,
  val routeTrackingEnabled: Boolean,
  val todayEarnedInr: Double,
  val todayAcceptedCount: Int,
  val todayDistanceKm: Double,
)

data class AiControlActionPlan(
  val masterEnabled: Boolean? = null,
  val uberEnabled: Boolean? = null,
  val porterEnabled: Boolean? = null,
  val rapidoEnabled: Boolean? = null,
  val yatriSathiEnabled: Boolean? = null,
  val olaEnabled: Boolean? = null,
  val gpsTrackingEnabled: Boolean? = null,
  val tripLockEnabled: Boolean? = null,
  val unlockTrip: Boolean = false,
  val minFareInr: Double? = null,
  val maxPickupDistanceKm: Double? = null,
  val minEarningPerKmInr: Double? = null,
  val dailyEarningTargetInr: Double? = null,
) {
  fun hasAnyMutation(): Boolean {
    return masterEnabled != null ||
      uberEnabled != null ||
      porterEnabled != null ||
      rapidoEnabled != null ||
      yatriSathiEnabled != null ||
      olaEnabled != null ||
      gpsTrackingEnabled != null ||
      tripLockEnabled != null ||
      unlockTrip ||
      minFareInr != null ||
      maxPickupDistanceKm != null ||
      minEarningPerKmInr != null ||
      dailyEarningTargetInr != null
  }
}

sealed interface AiControlUiState {
  data object Idle : AiControlUiState

  data object Loading : AiControlUiState

  data class Success(
    val reply: String,
    val appliedActionsSummary: String? = null,
    val actionPlan: AiControlActionPlan? = null,
  ) : AiControlUiState

  data class Error(val message: String) : AiControlUiState
}

interface AiControlRepository {
  fun isConfigured(): Boolean

  suspend fun generateControlResponse(
    userCommand: String,
    snapshot: AppControlSnapshot,
  ): AiControlUiState
}

class GeminiApiControlRepository(
  private val apiKey: String = BuildConfig.GEMINI_API_KEY,
) : AiControlRepository {

  override fun isConfigured(): Boolean {
    val clean = apiKey.trim()
    return clean.isNotEmpty() && clean != PLACEHOLDER_KEY
  }

  override suspend fun generateControlResponse(
    userCommand: String,
    snapshot: AppControlSnapshot,
  ): AiControlUiState {
    val trimmedPrompt = userCommand.trim()
    if (trimmedPrompt.isEmpty()) {
      return AiControlUiState.Error("Please enter a command for RK.")
    }
    if (!isConfigured()) {
      return AiControlUiState.Error(
        "GEMINI_API_KEY is not set. Add your API key in the AI Studio Secrets panel and rebuild.",
      )
    }

    val cleanKey = apiKey.trim()
    val requestUserText = buildUserPayload(trimmedPrompt, snapshot)

    return try {
      try {
        withTimeout(PRIMARY_TIMEOUT_MS) {
          requestGeminiModel(
            modelName = PRIMARY_MODEL,
            thinkingLevel = "LOW",
            apiKey = cleanKey,
            userText = requestUserText,
          )
        }
      } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Primary model timed out, trying fallback $FALLBACK_MODEL", e)
        withTimeout(FALLBACK_TIMEOUT_MS) {
          requestGeminiModel(
            modelName = FALLBACK_MODEL,
            thinkingLevel = "MINIMAL",
            apiKey = cleanKey,
            userText = requestUserText,
          )
        }
      } catch (e: GeminiTransientException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Primary model transient failure (${e.statusCode}), trying fallback $FALLBACK_MODEL", e)
        withTimeout(FALLBACK_TIMEOUT_MS) {
          requestGeminiModel(
            modelName = FALLBACK_MODEL,
            thinkingLevel = "MINIMAL",
            apiKey = cleanKey,
            userText = requestUserText,
          )
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini request timed out after fallback", e)
      AiControlUiState.Error("RK timed out waiting for Gemini API. Please try again.")
    } catch (e: Exception) {
      Log.e(TAG, "Gemini API call failed", e)
      AiControlUiState.Error(e.message ?: "Gemini API request failed.")
    }
  }

  private suspend fun requestGeminiModel(
    modelName: String,
    thinkingLevel: String,
    apiKey: String,
    userText: String,
  ): AiControlUiState.Success =
    withContext(Dispatchers.IO) {
      val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
      val conn = (endpoint.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 25_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("x-goog-api-key", apiKey)
      }

      try {
        val bodyJson = buildRequestBody(userText = userText, thinkingLevel = thinkingLevel)
        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
          writer.write(bodyJson.toString())
          writer.flush()
        }

        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val responseBody =
          stream?.let { s ->
            BufferedReader(InputStreamReader(s, StandardCharsets.UTF_8)).use { it.readText() }
          }.orEmpty()

        if (status !in 200..299) {
          val errorMsg = extractApiErrorMessage(responseBody, status)
          if (status == 429 || status == 503 || status == 504 || status == 404 ||
            (status == 400 && responseBody.contains("thinking", ignoreCase = true))
          ) {
            throw GeminiTransientException(status, errorMsg)
          }
          throw IllegalStateException(errorMsg)
        }

        parseGeminiSuccess(responseBody)
      } finally {
        conn.disconnect()
      }
    }

  private fun buildUserPayload(userCommand: String, snapshot: AppControlSnapshot): String {
    val stateObj =
      JSONObject()
        .put("masterEnabled", snapshot.masterEnabled)
        .put("uberEnabled", PlatformType.UBER_DRIVER in snapshot.enabledPlatforms)
        .put("porterEnabled", PlatformType.PORTER_PARTNER in snapshot.enabledPlatforms)
        .put("rapidoEnabled", PlatformType.RAPIDO_CAPTAIN in snapshot.enabledPlatforms)
        .put("yatriSathiEnabled", PlatformType.YATRI_SATHI in snapshot.enabledPlatforms)
        .put("olaEnabled", PlatformType.OLA_DRIVER in snapshot.enabledPlatforms)
        .put("minFareInr", snapshot.minFareInr)
        .put("maxPickupDistanceKm", snapshot.maxPickupDistanceKm)
        .put("minEarningPerKmInr", snapshot.minEarningPerKmInr)
        .put("dailyEarningTargetInr", snapshot.dailyEarningTargetInr)
        .put("tripLockEnabled", snapshot.tripLockEnabled)
        .put("gpsTrackingEnabled", snapshot.routeTrackingEnabled)
        .put("todayEarnedInr", snapshot.todayEarnedInr)
        .put("todayAcceptedCount", snapshot.todayAcceptedCount)
        .put("todayDistanceKm", snapshot.todayDistanceKm)

    return "CURRENT_APP_STATE: $stateObj\nDRIVER_COMMAND: $userCommand"
  }

  private fun buildRequestBody(userText: String, thinkingLevel: String): JSONObject {
    val actionProperties =
      JSONObject()
        .put("masterEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("uberEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("porterEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("rapidoEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("yatriSathiEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("olaEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("gpsTrackingEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("tripLockEnabled", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("unlockTrip", JSONObject().put("type", "BOOLEAN").put("nullable", true))
        .put("minFareInr", JSONObject().put("type", "NUMBER").put("nullable", true))
        .put("maxPickupDistanceKm", JSONObject().put("type", "NUMBER").put("nullable", true))
        .put("minEarningPerKmInr", JSONObject().put("type", "NUMBER").put("nullable", true))
        .put("dailyEarningTargetInr", JSONObject().put("type", "NUMBER").put("nullable", true))

    val responseSchema =
      JSONObject()
        .put("type", "OBJECT")
        .put(
          "properties",
          JSONObject()
            .put(
              "reply",
              JSONObject()
                .put("type", "STRING")
                .put("description", "Short natural reply in driver's language (Banglish, Bengali, or English), ready to be read aloud."),
            )
            .put(
              "actions",
              JSONObject()
                .put("type", "OBJECT")
                .put("properties", actionProperties),
            ),
        )
        .put("required", JSONArray().put("reply").put("actions"))

    val generationConfig =
      JSONObject()
        .put("responseMimeType", "application/json")
        .put("responseSchema", responseSchema)
        .put("maxOutputTokens", 2048)
        .put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))

    return JSONObject()
      .put(
        "systemInstruction",
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT))),
      )
      .put(
        "contents",
        JSONArray().put(
          JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", userText))),
        ),
      )
      .put("generationConfig", generationConfig)
  }

  private fun parseGeminiSuccess(rawResponse: String): AiControlUiState.Success {
    val root = JSONObject(rawResponse)
    val candidates = root.optJSONArray("candidates") ?: throw IllegalStateException("Empty Gemini response.")
    if (candidates.length() == 0) {
      throw IllegalStateException("Gemini returned no candidates.")
    }
    val parts =
      candidates
        .getJSONObject(0)
        .optJSONObject("content")
        ?.optJSONArray("parts")
        ?: throw IllegalStateException("Gemini response contained no content parts.")

    val rawText =
      (0 until parts.length())
        .mapNotNull { i -> parts.optJSONObject(i)?.optString("text", "") }
        .joinToString("")
        .trim()

    if (rawText.isEmpty()) {
      throw IllegalStateException("Gemini returned empty response text.")
    }

    val payload = JSONObject(rawText)
    val reply = payload.optString("reply").trim().ifEmpty { "Thik ache, command check korechi." }
    val actionsJson = payload.optJSONObject("actions")

    val plan =
      if (actionsJson != null) {
        AiControlActionPlan(
          masterEnabled = actionsJson.optNullableBoolean("masterEnabled"),
          uberEnabled = actionsJson.optNullableBoolean("uberEnabled"),
          porterEnabled = actionsJson.optNullableBoolean("porterEnabled"),
          rapidoEnabled = actionsJson.optNullableBoolean("rapidoEnabled"),
          yatriSathiEnabled = actionsJson.optNullableBoolean("yatriSathiEnabled"),
          olaEnabled = actionsJson.optNullableBoolean("olaEnabled"),
          gpsTrackingEnabled = actionsJson.optNullableBoolean("gpsTrackingEnabled"),
          tripLockEnabled = actionsJson.optNullableBoolean("tripLockEnabled"),
          unlockTrip = actionsJson.optNullableBoolean("unlockTrip") == true,
          minFareInr = actionsJson.optNullableDouble("minFareInr"),
          maxPickupDistanceKm = actionsJson.optNullableDouble("maxPickupDistanceKm"),
          minEarningPerKmInr = actionsJson.optNullableDouble("minEarningPerKmInr"),
          dailyEarningTargetInr = actionsJson.optNullableDouble("dailyEarningTargetInr"),
        )
      } else {
        null
      }

    return AiControlUiState.Success(
      reply = reply,
      actionPlan = plan?.takeIf { it.hasAnyMutation() },
    )
  }

  private fun extractApiErrorMessage(body: String, status: Int): String {
    return try {
      val msg = JSONObject(body).optJSONObject("error")?.optString("message")?.trim()
      if (!msg.isNullOrEmpty()) "Gemini API ($status): $msg" else "Gemini API returned HTTP $status"
    } catch (_: Throwable) {
      "Gemini API returned HTTP $status"
    }
  }

  private fun JSONObject.optNullableBoolean(key: String): Boolean? {
    if (!has(key) || isNull(key)) return null
    return optBoolean(key)
  }

  private fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val value = optDouble(key, Double.NaN)
    return if (value.isNaN() || value < 0.0) null else value
  }

  private class GeminiTransientException(val statusCode: Int, message: String) : Exception(message)

  companion object {
    private const val TAG = "GeminiApiControlRepo"
    private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private const val SYSTEM_PROMPT =
      "You are RK, a friendly, helpful AI voice companion and co-driver inside the Android app 'RK Auto Accept 2.0' for Uber Driver, Porter Partner, Rapido Captain, Yatri Sathi, and Ola Driver drivers in India. " +
        "You fluently understand and speak Hindi, Bengali, Banglish, Hinglish, and English. " +
        "Given CURRENT_APP_STATE and DRIVER_COMMAND: " +
        "1) Answer ANY question the driver asks (casual conversation, jokes, city/weather tips, driving/earnings advice, general knowledge, or app status) in a warm, natural spoken 'reply' matching the driver's language (no markdown bullets, asterisks, or emojis so Text-to-Speech reads cleanly; 1-4 concise sentences). " +
        "2) Whenever the driver asks to change an app setting, populate the matching non-null fields inside 'actions' (masterEnabled, uberEnabled, porterEnabled, rapidoEnabled, yatriSathiEnabled, olaEnabled, gpsTrackingEnabled, tripLockEnabled, unlockTrip, minFareInr, maxPickupDistanceKm, minEarningPerKmInr, dailyEarningTargetInr). " +
        "Leave unchanged settings as null (and unlockTrip false)."
  }
}
