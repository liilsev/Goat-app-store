package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.notifications.UpdateNotifier
import java.io.PrintWriter
import java.io.StringWriter

class GoatStoreApp : Application() {
    override fun onCreate() {
        super.onCreate()
        UpdateNotifier.ensureChannels(this)
        installCrashCaptureHandler()
    }

    private fun installCrashCaptureHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val prefs = getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
                prefs.edit()
                    .putString(KEY_PENDING_TITLE, "${throwable.javaClass.simpleName}: ${throwable.message ?: "Fatal error"}".take(140))
                    .putString(KEY_PENDING_TRACE, sw.toString().take(4000))
                    .apply()
            } catch (e: Exception) {
                Log.e("GoatStoreApp", "Failed to buffer crash report", e)
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    companion object {
        const val PREFS_CRASH = "goat_pending_crash"
        const val KEY_PENDING_TITLE = "pending_title"
        const val KEY_PENDING_TRACE = "pending_trace"

        fun consumePendingCrash(context: Context): Pair<String, String>? {
            val prefs = context.getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_PENDING_TITLE, null) ?: return null
            val trace = prefs.getString(KEY_PENDING_TRACE, null) ?: ""
            prefs.edit().remove(KEY_PENDING_TITLE).remove(KEY_PENDING_TRACE).apply()
            return title to trace
        }
    }
}
