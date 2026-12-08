package com.example.bluetoothapp

import android.content.Context
import androidx.core.content.edit
import java.util.Locale

object DeviceAlertProfileStore {

    private const val PREFS_NAME = "leftcheck_alert_profiles"
    private const val KEY_PREFIX = "level_"

    const val LEVEL_STANDARD = 1
    const val LEVEL_MODERATE = 2
    const val LEVEL_STRICT = 3

    private fun normalizeMac(mac: String): String = mac.trim().uppercase(Locale.US)

    fun getLevel(context: Context, macAddress: String): Int {
        if (macAddress.isBlank()) return LEVEL_STANDARD
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getInt(KEY_PREFIX + normalizeMac(macAddress), LEVEL_STANDARD)
        return raw.coerceIn(LEVEL_STANDARD, LEVEL_STRICT)
    }

    fun setLevel(context: Context, macAddress: String, level: Int) {
        if (macAddress.isBlank()) return
        val clamped = level.coerceIn(LEVEL_STANDARD, LEVEL_STRICT)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putInt(KEY_PREFIX + normalizeMac(macAddress), clamped)
        }
    }

    fun getAllLevels(context: Context): Map<String, Int> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, Int>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_PREFIX) && value is Int) {
                val mac = normalizeMac(key.removePrefix(KEY_PREFIX))
                if (mac.isNotEmpty()) {
                    result[mac] = value.coerceIn(LEVEL_STANDARD, LEVEL_STRICT)
                }
            }
        }
        return result
    }
}
