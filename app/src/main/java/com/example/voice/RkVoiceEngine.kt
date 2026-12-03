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

enum class VoiceStatus(val label: String) {
  OFF("VOICE OFF"),
  LISTENING_WAKE_WORD("LISTENING FOR \"RK\""),
  AWAITING_COMMAND("RK LISTENING..."),
  SPEAKING("RK SPEAKING"),
  PERMISSION_REQUIRED("MIC PERMISSION NEEDED"),
  UNAVAILABLE("SPEECH SERVICE UNAVAILABLE"),
}

data class VoiceUiState(
  val enabled: Boolean = false,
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

  private val restartRunnable = Runnable {
    if (!destroyed && _state.value.enabled && isForegroundActive && !isSpeaking) {
      startListeningInternal()
    }
  }

  private val followUpTimeoutRunnable = Runnable {
    if (_state.value.awaitingFollowUp) {
      _state.value =
        _state.value.copy(
          awaitingFollowUp = false,
          status =
            if (_state.value.enabled && isForegroundActive) {
              VoiceStatus.LISTENING_WAKE_WORD
            } else {
              _state.value.status
            },
        )
    }
  }

  private val ttsSafetyResumeRunnable = Runnable {
    if (isSpeaking) {
      isSpeaking = false
      if (disableAfterSpeech) {
        disableAfterSpeech = false
        setEnabled(false)
      } else {
        scheduleRestart(300L)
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
                val indianLocale = Locale.forLanguageTag("en-IN")
                val langResult = tts.setLanguage(indianLocale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                  langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                  tts.setLanguage(Locale.getDefault())
                }
                tts.setSpeechRate(1.02f)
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
                            awaitingFollowUp = false,
                            status = VoiceStatus.OFF,
                          )
                      } else {
                        updateStatusLocked()
                        scheduleRestart(350L)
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
                            awaitingFollowUp = false,
                            status = VoiceStatus.OFF,
                          )
                      } else {
                        updateStatusLocked()
                        scheduleRestart(450L)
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

  fun setEnabled(enabled: Boolean) {
    mainHandler.post {
      if (destroyed) return@post
      if (!enabled) {
        _state.value =
          _state.value.copy(
            enabled = false,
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
            status = VoiceStatus.PERMISSION_REQUIRED,
          )
        return@post
      }

      ensureTtsInitialized()
      _state.value =
        _state.value.copy(
          enabled = true,
          status = VoiceStatus.LISTENING_WAKE_WORD,
        )
      if (isForegroundActive && !isSpeaking) {
        scheduleRestart(120L)
      }
    }
  }

  fun setForegroundActive(active: Boolean) {
    mainHandler.post {
      if (destroyed) return@post
      isForegroundActive = active
      if (!active) {
        stopListeningInternal()
      } else if (_state.value.enabled) {
        if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
          _state.value =
            _state.value.copy(
              enabled = false,
              status = VoiceStatus.PERMISSION_REQUIRED,
            )
        } else if (!isSpeaking) {
          scheduleRestart(200L)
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
      if (keepFollowUpWindow) {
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
          awaitingFollowUp = keepFollowUpWindow,
          status = VoiceStatus.SPEAKING,
        )

      stopListeningInternal()
      if (ttsReady && textToSpeech != null) {
        isSpeaking = true
        mainHandler.removeCallbacks(ttsSafetyResumeRunnable)
        mainHandler.postDelayed(ttsSafetyResumeRunnable, 6_500L)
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
            _state.value = _state.value.copy(enabled = false, awaitingFollowUp = false, status = VoiceStatus.OFF)
          } else {
            updateStatusLocked()
            scheduleRestart(400L)
          }
        }
      } else {
        isSpeaking = false
        if (disableAfterSpeech) {
          disableAfterSpeech = false
          _state.value = _state.value.copy(enabled = false, awaitingFollowUp = false, status = VoiceStatus.OFF)
        } else {
          updateStatusLocked()
          scheduleRestart(400L)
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
        !st.enabled -> VoiceStatus.OFF
        isSpeaking -> VoiceStatus.SPEAKING
        st.awaitingFollowUp -> VoiceStatus.AWAITING_COMMAND
        else -> VoiceStatus.LISTENING_WAKE_WORD
      }
    _state.value = st.copy(status = nextStatus)
  }

  private fun startListeningInternal() {
    if (destroyed || isListening || isSpeaking || !_state.value.enabled || !isForegroundActive) return
    if (!PermissionChecker.isMicrophonePermissionGranted(appContext)) {
      _state.value = _state.value.copy(enabled = false, status = VoiceStatus.PERMISSION_REQUIRED)
      return
    }

    val available =
      try {
        SpeechRecognizer.isRecognitionAvailable(appContext)
      } catch (_: Throwable) {
        false
      }
    if (!available) {
      _state.value = _state.value.copy(status = VoiceStatus.UNAVAILABLE)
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
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

      isListening = true
      updateStatusLocked()
      speechRecognizer?.startListening(intent)
    } catch (_: Throwable) {
      isListening = false
      scheduleRestart(1_200L)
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
      override fun onReadyForSpeech(params: Bundle?) {}
      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}

      override fun onEndOfSpeech() {
        isListening = false
      }

      override fun onError(error: Int) {
        isListening = false
        if (destroyed || !_state.value.enabled || !isForegroundActive) return
        when (error) {
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
            _state.value =
              _state.value.copy(enabled = false, status = VoiceStatus.PERMISSION_REQUIRED)
          }
          SpeechRecognizer.ERROR_NO_MATCH,
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
            scheduleRestart(300L)
          }
          SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
          SpeechRecognizer.ERROR_CLIENT -> {
            try {
              speechRecognizer?.destroy()
            } catch (_: Throwable) {
            }
            speechRecognizer = null
            scheduleRestart(750L)
          }
          else -> {
            scheduleRestart(1_100L)
          }
        }
      }

      override fun onResults(results: Bundle?) {
        isListening = false
        val matches =
          results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() }
            ?: emptyList()
        if (matches.isNotEmpty()) {
          val awaitingFollowUp =
            _state.value.awaitingFollowUp && System.currentTimeMillis() <= followUpExpiresAtMs
          onUtterance(matches, awaitingFollowUp)
        }
        if (!isSpeaking && _state.value.enabled && isForegroundActive) {
          scheduleRestart(350L)
        }
      }

      override fun onPartialResults(partialResults: Bundle?) {}
      override fun onEvent(eventType: Int, params: Bundle?) {}
    }
  }

  companion object {
    private const val FOLLOW_UP_WINDOW_MS = 10_000L
  }
}
