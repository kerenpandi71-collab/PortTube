package com.kerenpandi.porttube

import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppErrorLog {
    private const val PREFS = "porttube_error_logs"
    private const val KEY = "entries"
    private const val MAX_CHARS = 120_000

    @Synchronized
    fun record(context: Context, source: String, message: String, throwable: Throwable? = null) {
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            val detail = if (throwable != null) {
                StringWriter().also { writer -> throwable.printStackTrace(PrintWriter(writer)) }.toString()
            } else ""
            val entry = "[$stamp] $source\n$message" + if (detail.isNotBlank()) "\n$detail" else ""
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getString(KEY, "").orEmpty()
            val combined = if (previous.isEmpty()) entry else previous + "\n\n" + entry
            prefs.edit().putString(KEY, combined.takeLast(MAX_CHARS)).apply()
        } catch (_: Exception) {
            // Logging must never crash the app.
        }
    }

    fun read(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "").orEmpty()

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
