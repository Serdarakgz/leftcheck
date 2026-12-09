package com.example.bluetoothapp

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ActiveSessionUi(
    val macAddress: String,
    val deviceName: String,
    val startedAtElapsedMs: Long,
)

object MonitoringStateHolder {
    private val _activeSessions = MutableStateFlow<Map<String, ActiveSessionUi>>(emptyMap())
    val activeSessions: StateFlow<Map<String, ActiveSessionUi>> = _activeSessions.asStateFlow()

    fun updateSessions(sessions: Map<String, ActiveSessionUi>) {
        _activeSessions.value = sessions.toMap()
    }

    fun removeSession(macAddress: String) {
        val normalized = macAddress.trim().uppercase(Locale.US)
        _activeSessions.update { current ->
            current.filterKeys { it.trim().uppercase(Locale.US) != normalized }
        }
    }

    fun clear() {
        _activeSessions.value = emptyMap()
    }
}
