package com.example.bluetoothapp

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DebugLog {
    private const val FILE_NAME = "leftcheck_debug.log"
    private const val MAX_FILE_SIZE = 200_000L
    private const val TRIM_TARGET_SIZE = 100_000

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(context: Context, tag: String, message: String) {
        Log.d(tag, message)
        try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists() && (file.length() > MAX_FILE_SIZE)) {
                val bytes = file.readBytes()
                if (bytes.size > TRIM_TARGET_SIZE) {
                    val trimmed = bytes.copyOfRange(bytes.size - TRIM_TARGET_SIZE, bytes.size)
                    file.writeBytes(trimmed)
                }
            }
            val timestamp = dateFormat.format(Date())
            file.appendText("$timestamp [$tag] $message\n")
        } catch (e: Exception) {
            Log.e("DebugLog", "Failed to write debug log", e)
        }
    }

    @Synchronized
    fun readAll(context: Context): String {
        return try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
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

    @Synchronized
    fun clear(context: Context) {
        try {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.e("DebugLog", "Failed to clear debug log", e)
        }
    }
}
