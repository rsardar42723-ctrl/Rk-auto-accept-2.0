package com.example.util

import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashDiagnostics {
  private const val PREFS_NAME = "rk_crash_diagnostics"
  private const val KEY_LAST_CRASH_TIME = "last_crash_time"
  private const val KEY_LAST_CRASH_SUMMARY = "last_crash_summary"

  @Volatile
  private var installed = false

  fun install(context: Context) {
    if (installed) return
    synchronized(this) {
      if (installed) return
      val appContext = context.applicationContext
      val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching { recordCrash(appContext, thread.name, throwable) }
        previousHandler?.uncaughtException(thread, throwable)
      }
      installed = true
    }
  }

  fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
    val sw = StringWriter()
    throwable.printStackTrace(PrintWriter(sw))
    val trace = sw.toString().take(1800)
    val timestamp = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
    val summary = "[$timestamp | $threadName] ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}\n$trace"
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_LAST_CRASH_TIME, timestamp)
      .putString(KEY_LAST_CRASH_SUMMARY, summary)
      .commit()
  }

  fun getLastCrashSummary(context: Context): String? {
    return context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_LAST_CRASH_SUMMARY, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun clear(context: Context) {
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_LAST_CRASH_TIME)
      .remove(KEY_LAST_CRASH_SUMMARY)
      .apply()
  }
}
