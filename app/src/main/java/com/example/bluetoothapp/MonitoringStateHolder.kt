package com.example.bluetoothapp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    fun clear() {
        _activeSessions.value = emptyMap()
    }
}
