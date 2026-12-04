package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.util.PermissionChecker
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpeechLanguage(val shortLabel: String, val bcp47Tag: String) {
  HINDI("HI", "hi-IN"),
  BENGALI("BN", "bn-IN"),
  ENGLISH("EN", "en-IN"),
}

enum class VoiceStatus(val label: String) {
  OFF("VOICE OFF"),
  LISTENING_SINGLE("LISTENING TO YOU..."),
  LISTENING_WAKE_WORD("HANDS-FREE \"RK\" ON"),
  AWAITING_COMMAND("RK LISTENING..."),
  SPEAKING("RK SPEAKING"),
  PERMISSION_REQUIRED("MIC PERMISSION NEEDED"),
  UNAVAILABLE("SPEECH SERVICE UNAVAILABLE"),
}

data class VoiceUiState(
  val enabled: Boolean = false,
  val singleTurnActive: Boolean = false,
  val language: SpeechLanguage = SpeechLanguage.HINDI,
  val status: VoiceStatus = VoiceStatus.OFF,
  val lastHeard: String? = null,
  val lastSpoken: String? = null,
  val awaitingFollowUp: Boolean = false,
)

class RkVoiceEngine(
  context: Context,
  private val onUtterance: (candidates: List<String>, awaitingFollowUp: Boolean) -> Unit,
) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())

  private val _state = MutableStateFlow(VoiceUiState())
  val state: StateFlow<VoiceUiState> = _state.asStateFlow()

  private var speechRecognizer: SpeechRecognizer? = null
  private var textToSpeech: TextToSpeech? = null
  private var ttsReady = false
  private var isForegroundActive = false
  private var isListening = false
  private var isSpeaking = false
  private var disableAfterSpeech = false
  private var destroyed = false
  private var followUpExpiresAtMs = 0L
  private var consecutiveErrors = 0

  private val restartRunnable = Runnable {
    if (!destroyed && isForegroundActive && !isSpeaking &&
      (_state.value.enabled || _state.value.singleTurnActive)
    ) {
      startListeningInternal()
    }
  }

  private val followUpTimeoutRunnable = Runnable {
    if (_state.value.awaitingFollowUp) {
      _state.value =
        _state.value.copy(
          awaitingFollowUp = false,
          singleTurnActive = false,
        )
      updateStatusLocked()
    }
  }

  private val ttsSafetyResumeRunnable = Runnable {
    if (isSpeaking) {
      isSpeaking = false
      if (disableAfterSpeech) {
        disableAfterSpeech = false
        setEnabled(false)
      } else {
        updateStatusLocked()
        if (_state.value.enabled) {
          scheduleRestart(1_200L)
        }
      }
    }
  }

  private fun ensureTtsInitialized() {
    if (textToSpeech != null || destroyed) return
    try {
      textToSpeech =
        TextToSpeech(appContext) { status ->
          mainHandler.post {
            if (destroyed) return@post
            if (status == TextToSpeech.SUCCESS) {
              val tts = textToSpeech
              if (tts != null) {
                applyTtsLocale(tts, _state.value.language.bcp47Tag)
                tts.setSpeechRate(1.0f)
                tts.setOnUtteranceProgressListener(
                  object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                      mainHandler.post {
                        isSpeaking = true
                        stopListeningInternal()
                        updateStatusLocked()
                      }
                    }

                    override fun onDone(utteranceId: String?) {
                      mainHandler.post {
                        mainHandler.removeCallbacks(ttsSafetyResumeRunnable)
                        isSpeaking = false
                        if (disableAfterSpeech) {
                          disableAfterSpeech = false
                          _state.value =
                            _state.value.copy(
                              enabled = false,
                              singleTurnActive = false,
                              awaitingFollowUp = false,
                              status = VoiceStatus.OFF,
                            )
                        } else {
                          updateStatusLocked()
                          if (_state.value.enabled && isForegroundActive) {
                            scheduleRestart(900L)
                          }
                        }
                      }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                      mainHandler.post {
                        mainHandler.removeCallbacks(ttsSafetyResumeRunnable)
                        isSpeaking = false
                        if (disableAfterSpeech) {
                          disableAfterSpeech = false
                          _state.value =
                            _state.value.copy(
                              enabled = false,
                              singleTurnActive = false,
                              awaitingFollowUp = false,
                              status = VoiceStatus.OFF,
                            )
                        } else {
                          updateStatusLocked()
                          if (_state.value.enabled && isForegroundActive) {
                            scheduleRestart(1_100L)
                          }
                        }
                      }
                    }
                  },
                )
                ttsReady = true
              }
            }
          }
        }
    } catch (_: Throwable) {
      ttsReady = false
    }
  }

  private fun applyTtsLocale(tts: TextToSpeech, bcp47: String) {
    try {
      val preferred = Locale.forLanguageTag(bcp47)
      val res = tts.setLanguage(preferred)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        val enIn = Locale.forLanguageTag("en-IN")
        val fallbackRes = tts.setLanguage(enIn)
        if (fallbackRes == TextToSpeech.LANG_MISSING_DATA ||
          fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
          tts.setLanguage(Locale.getDefault())
        }
      }
    } catch (_: Throwable) {
    }
  }

  private fun detectLocaleTagForSpeech(message: String): String {
    val hasDevanagari = message.any { it in '\u0900'..'\u097F' }
    if (hasDevanagari) return "hi-IN"
    val hasBengali = message.any { it in '\u0980'..'\u09FF' }
    if (hasBengali) return "bn-IN"
    return _state.value.language.bcp47Tag
  }

  fun setLanguage(language: SpeechLanguage) {
    mainHandler.post {
      if (destroyed) return@post
      _state.value = _state.value.copy(language = language)
      textToSpeech?.let { applyTtsLocale(it, language.bcp47Tag) }
      if (_state.value.enabled && isForegroundActive && !isSpeaking) {
        stopListeningInternal()
        scheduleRestart(450L)
      }
    }
  }

  fun setEnabled(enabled: Boolean) {
    mainHandler.post {
      if (destroyed) return@post
      consecutiveErrors = 0
      if (!enabled) {
        _state.value =
          _state.value.copy(
            enabled = false,
            singleTurnActive = false,
            awaitingFollowUp = false,
            status = VoiceStatus.OFF,
          )
        stopListeningInternal()
        try {
          textToSpeech?.stop()
        } catch (_: Throwable) {
        }
        isSpeaking = false
        return@post
      }

      if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
        _state.value =
          _state.value.copy(
            enabled = false,
            singleTurnActive = false,
            status = VoiceStatus.PERMISSION_REQUIRED,
          )
        return@post
      }

      ensureTtsInitialized()
      _state.value =
        _state.value.copy(
          enabled = true,
          singleTurnActive = false,
          status = VoiceStatus.LISTENING_WAKE_WORD,
        )
      if (isForegroundActive && !isSpeaking) {
        scheduleRestart(250L)
      }
    }
  }

  /**
   * Starts a single direct conversation turn ("Tap to Talk") so the driver can speak directly to RK
   * without continuous background mic polling or repeated system ON/OFF beeps.
   */
  fun startSingleTurnListening() {
    mainHandler.post {
      if (destroyed) return@post
      if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
        _state.value =
          _state.value.copy(
            singleTurnActive = false,
            status = VoiceStatus.PERMISSION_REQUIRED,
          )
        return@post
      }

      ensureTtsInitialized()
      consecutiveErrors = 0
      followUpExpiresAtMs = System.currentTimeMillis() + FOLLOW_UP_WINDOW_MS
      mainHandler.removeCallbacks(followUpTimeoutRunnable)
      mainHandler.postDelayed(followUpTimeoutRunnable, FOLLOW_UP_WINDOW_MS)

      try {
        textToSpeech?.stop()
      } catch (_: Throwable) {
      }
      isSpeaking = false
      stopListeningInternal()

      _state.value =
        _state.value.copy(
          singleTurnActive = true,
          awaitingFollowUp = true,
          status = VoiceStatus.LISTENING_SINGLE,
        )
      startListeningInternal()
    }
  }

  fun setForegroundActive(active: Boolean) {
    mainHandler.post {
      if (destroyed) return@post
      isForegroundActive = active
      if (!active) {
        _state.value = _state.value.copy(singleTurnActive = false)
        stopListeningInternal()
      } else if (_state.value.enabled) {
        if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
          _state.value =
            _state.value.copy(
              enabled = false,
              singleTurnActive = false,
              status = VoiceStatus.PERMISSION_REQUIRED,
            )
        } else if (!isSpeaking) {
          scheduleRestart(400L)
        }
      }
    }
  }

  fun speak(message: String, keepFollowUpWindow: Boolean = false) {
    speakInternal(message = message, keepFollowUpWindow = keepFollowUpWindow, disableOnFinish = false)
  }

  fun speakAndDisable(message: String) {
    speakInternal(message = message, keepFollowUpWindow = false, disableOnFinish = true)
  }

  private fun speakInternal(
    message: String,
    keepFollowUpWindow: Boolean,
    disableOnFinish: Boolean,
  ) {
    mainHandler.post {
      if (destroyed) return@post
      ensureTtsInitialized()
      disableAfterSpeech = disableOnFinish
      if (keepFollowUpWindow && _state.value.enabled) {
        followUpExpiresAtMs = System.currentTimeMillis() + FOLLOW_UP_WINDOW_MS
        mainHandler.removeCallbacks(followUpTimeoutRunnable)
        mainHandler.postDelayed(followUpTimeoutRunnable, FOLLOW_UP_WINDOW_MS)
      } else {
        followUpExpiresAtMs = 0L
        mainHandler.removeCallbacks(followUpTimeoutRunnable)
      }

      _state.value =
        _state.value.copy(
          lastSpoken = message,
          singleTurnActive = false,
          awaitingFollowUp = keepFollowUpWindow && _state.value.enabled,
          status = VoiceStatus.SPEAKING,
        )

      stopListeningInternal()
      if (ttsReady && textToSpeech != null) {
        textToSpeech?.let { applyTtsLocale(it, detectLocaleTagForSpeech(message)) }
        isSpeaking = true
        mainHandler.removeCallbacks(ttsSafetyResumeRunnable)
        mainHandler.postDelayed(ttsSafetyResumeRunnable, 12_000L)
        try {
          textToSpeech?.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "rk_utterance_${System.currentTimeMillis()}",
          )
        } catch (_: Throwable) {
          isSpeaking = false
          if (disableAfterSpeech) {
            disableAfterSpeech = false
            _state.value = _state.value.copy(enabled = false, singleTurnActive = false, awaitingFollowUp = false, status = VoiceStatus.OFF)
          } else {
            updateStatusLocked()
            if (_state.value.enabled) scheduleRestart(900L)
          }
        }
      } else {
        isSpeaking = false
        if (disableAfterSpeech) {
          disableAfterSpeech = false
          _state.value = _state.value.copy(enabled = false, singleTurnActive = false, awaitingFollowUp = false, status = VoiceStatus.OFF)
        } else {
          updateStatusLocked()
          if (_state.value.enabled) scheduleRestart(900L)
        }
      }
    }
  }

  fun recordHeardText(text: String) {
    _state.value = _state.value.copy(lastHeard = text)
  }

  fun destroy() {
    destroyed = true
    mainHandler.removeCallbacksAndMessages(null)
    stopListeningInternal()
    try {
      speechRecognizer?.destroy()
    } catch (_: Throwable) {
    }
    speechRecognizer = null
    try {
      textToSpeech?.stop()
      textToSpeech?.shutdown()
    } catch (_: Throwable) {
    }
    textToSpeech = null
  }

  private fun scheduleRestart(delayMs: Long) {
    mainHandler.removeCallbacks(restartRunnable)
    if (!destroyed && _state.value.enabled && isForegroundActive && !isSpeaking) {
      mainHandler.postDelayed(restartRunnable, delayMs)
    }
  }

  private fun updateStatusLocked() {
    val st = _state.value
    val nextStatus =
      when {
        isSpeaking -> VoiceStatus.SPEAKING
        st.singleTurnActive -> VoiceStatus.LISTENING_SINGLE
        !st.enabled -> VoiceStatus.OFF
        st.awaitingFollowUp -> VoiceStatus.AWAITING_COMMAND
        else -> VoiceStatus.LISTENING_WAKE_WORD
      }
    _state.value = st.copy(status = nextStatus)
  }

  private fun startListeningInternal() {
    val st = _state.value
    if (destroyed || isListening || isSpeaking || (!st.enabled && !st.singleTurnActive) || !isForegroundActive) {
      return
    }
    if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
      _state.value =
        _state.value.copy(
          enabled = false,
          singleTurnActive = false,
          status = VoiceStatus.PERMISSION_REQUIRED,
        )
      return
    }

    val available =
      try {
        SpeechRecognizer.isRecognitionAvailable(appContext)
      } catch (_: Throwable) {
        false
      }
    if (!available) {
      _state.value =
        _state.value.copy(
          enabled = false,
          singleTurnActive = false,
          status = VoiceStatus.UNAVAILABLE,
        )
      return
    }

    try {
      if (speechRecognizer == null) {
        speechRecognizer =
          SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(createRecognitionListener())
          }
      }

      val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, st.language.bcp47Tag)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, st.language.bcp47Tag)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 15_000L)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 6_000L)
        }

      isListening = true
      updateStatusLocked()
      speechRecognizer?.startListening(intent)
    } catch (_: Throwable) {
      isListening = false
      if (_state.value.singleTurnActive) {
        _state.value = _state.value.copy(singleTurnActive = false)
        updateStatusLocked()
      } else {
        scheduleRestart(1_800L)
      }
    }
  }

  private fun stopListeningInternal() {
    mainHandler.removeCallbacks(restartRunnable)
    if (isListening) {
      isListening = false
      try {
        speechRecognizer?.cancel()
      } catch (_: Throwable) {
      }
    }
  }

  private fun createRecognitionListener(): RecognitionListener {
    return object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {
        consecutiveErrors = 0
      }

      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}

      override fun onEndOfSpeech() {
        isListening = false
      }

      override fun onError(error: Int) {
        isListening = false
        val wasSingleTurn = _state.value.singleTurnActive
        if (wasSingleTurn) {
          _state.value = _state.value.copy(singleTurnActive = false, awaitingFollowUp = false)
          updateStatusLocked()
          if (!_state.value.enabled) return
        }
        if (destroyed || !_state.value.enabled || !isForegroundActive) return

        when (error) {
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
            _state.value =
              _state.value.copy(
                enabled = false,
                singleTurnActive = false,
                status = VoiceStatus.PERMISSION_REQUIRED,
              )
          }
          SpeechRecognizer.ERROR_NO_MATCH,
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
            // Calm cadence prevents rapid mic ON/OFF flickering in status bar
            scheduleRestart(1_400L)
          }
          SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
          SpeechRecognizer.ERROR_CLIENT -> {
            consecutiveErrors++
            try {
              speechRecognizer?.destroy()
            } catch (_: Throwable) {
            }
            speechRecognizer = null
            if (consecutiveErrors >= MAX_CONSECUTIVE_CLIENT_ERRORS) {
              consecutiveErrors = 0
              _state.value =
                _state.value.copy(
                  enabled = false,
                  singleTurnActive = false,
                  awaitingFollowUp = false,
                  status = VoiceStatus.OFF,
                )
            } else {
              scheduleRestart(1_800L)
            }
          }
          else -> {
            consecutiveErrors++
            if (consecutiveErrors >= MAX_CONSECUTIVE_CLIENT_ERRORS) {
              consecutiveErrors = 0
              _state.value =
                _state.value.copy(
                  enabled = false,
                  singleTurnActive = false,
                  awaitingFollowUp = false,
                  status = VoiceStatus.OFF,
                )
            } else {
              scheduleRestart(1_800L)
            }
          }
        }
      }

      override fun onResults(results: Bundle?) {
        isListening = false
        consecutiveErrors = 0
        val matches =
          results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() }
            ?: emptyList()
        val wasSingleTurn = _state.value.singleTurnActive
        val awaitingFollowUp =
          wasSingleTurn ||
            (_state.value.awaitingFollowUp && System.currentTimeMillis() <= followUpExpiresAtMs)

        if (wasSingleTurn) {
          _state.value = _state.value.copy(singleTurnActive = false)
          updateStatusLocked()
        }

        if (matches.isNotEmpty()) {
          onUtterance(matches, awaitingFollowUp)
        }
        if (!isSpeaking && _state.value.enabled && isForegroundActive) {
          scheduleRestart(1_100L)
        }
      }

      override fun onPartialResults(partialResults: Bundle?) {}
      override fun onEvent(eventType: Int, params: Bundle?) {}
    }
  }

  companion object {
    private const val FOLLOW_UP_WINDOW_MS = 15_000L
    private const val MAX_CONSECUTIVE_CLIENT_ERRORS = 4
  }
}
