package com.prismforge.app.data

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only crash & native-fallback error logger writing strictly to `filesDir/last_error.txt`.
 * Zero network reporting, zero analytics. Allows users to copy the exact stack trace from
 * Settings without needing `adb logcat`.
 */
object CrashLogStore {

    private const val ERROR_FILE_NAME = "last_error.txt"
    @Volatile
    private var installed = false

    fun installUncaughtHandler(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                recordError(
                    context = appContext,
                    source = "UncaughtException (${thread.name})",
                    throwable = throwable
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordError(context: Context, source: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        recordMessage(context, "$source: ${throwable.javaClass.simpleName}: ${throwable.message}\n$sw")
    }

    fun recordMessage(context: Context, details: String) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val file = File(context.applicationContext.filesDir, ERROR_FILE_NAME)
            file.writeText("[$timestamp]\n${details.trim()}\n", Charsets.UTF_8)
        }
    }

    fun readLastError(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, ERROR_FILE_NAME)
        if (file.exists() && file.length() > 0L) file.readText(Charsets.UTF_8).trim() else null
    }.getOrNull()

    fun clearLastError(context: Context): Boolean = runCatching {
        val file = File(context.applicationContext.filesDir, ERROR_FILE_NAME)
        if (file.exists()) file.delete() else false
    }.getOrDefault(false)
}
