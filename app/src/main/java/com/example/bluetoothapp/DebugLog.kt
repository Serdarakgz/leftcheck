package com.example.bluetoothapp

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object DebugLog {
    private const val FILE_NAME = "leftcheck_debug.log"
    private const val MAX_FILE_SIZE = 200_000L
    private const val TRIM_TARGET_SIZE = 100_000

    private val fileLock = Any()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val logExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LeftCheckDebugLog").apply { isDaemon = true }
    }

    private fun isDebuggable(context: Context): Boolean {
        return (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    fun log(context: Context, tag: String, message: String) {
        if (!isDebuggable(context)) return

        Log.d(tag, message)
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        logExecutor.execute {
            synchronized(fileLock) {
                try {
                    val file = File(appContext.filesDir, FILE_NAME)
                    if (file.exists() && (file.length() > MAX_FILE_SIZE)) {
                        val bytes = file.readBytes()
                        if (bytes.size > TRIM_TARGET_SIZE) {
                            val trimmed = bytes.copyOfRange(bytes.size - TRIM_TARGET_SIZE, bytes.size)
                            file.writeBytes(trimmed)
                        }
                    }
                    val timestamp = dateFormat.format(Date(nowMs))
                    file.appendText("$timestamp [$tag] $message\n")
                } catch (e: Exception) {
                    Log.e("DebugLog", "Failed to write debug log", e)
                }
            }
        }
    }

    fun readAll(context: Context): String {
        val appContext = context.applicationContext
        return synchronized(fileLock) {
            try {
                val file = File(appContext.filesDir, FILE_NAME)
                if (file.exists() && (file.length() > 0)) {
                    val text = file.readText()
                    text.ifBlank { "No logs recorded yet." }
                } else {
                    "No logs recorded yet."
                }
            } catch (_: Exception) {
                "No logs recorded yet."
            }
        }
    }

    fun clear(context: Context) {
        val appContext = context.applicationContext
        synchronized(fileLock) {
            try {
                val file = File(appContext.filesDir, FILE_NAME)
                if (file.exists()) {
                    file.delete()
                }
            } catch (e: Exception) {
                Log.e("DebugLog", "Failed to clear debug log", e)
            }
        }
    }
}
