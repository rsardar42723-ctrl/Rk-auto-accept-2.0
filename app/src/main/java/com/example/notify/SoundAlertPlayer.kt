package com.example.notify

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SoundAlertPlayer {
  private val scope = CoroutineScope(Dispatchers.Default)

  fun playMatchChime() {
    scope.launch {
      var generator: ToneGenerator? = null
      try {
        generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
        generator.startTone(ToneGenerator.TONE_PROP_ACK, 120)
        delay(150)
        generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
        delay(220)
      } catch (_: Throwable) {
        // Safely ignore on headless/muted devices
      } finally {
        try {
          generator?.release()
        } catch (_: Throwable) {
        }
      }
    }
  }
}
