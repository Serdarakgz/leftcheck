package com.example.bluetoothapp

import android.app.Service
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat

class StepMonitorService : Service(), SensorEventListener {

    private data class MonitoringSession(
        val deviceName: String,
        val config: AlertThresholdConfig,
        val customChecklist: String?,
        val startedAtElapsedMs: Long,
        var initialSteps: Long? = null,
        var tier1Shown: Boolean = false,
        var tier1TriggeredAtSteps: Long? = null,
        var isAcknowledged: Boolean = false,
        var acknowledgedAtSteps: Long? = null,
    )

    private val sessions = mutableMapOf<String, MonitoringSession>()
    private var sensorManager: SensorManager? = null
    private var isSensorRegistered = false
    private var lastKnownTotalSteps: Long? = null

    private val handler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = object : Runnable {
        override fun run() {
            cleanupExpiredSessions()
            if (sessions.isNotEmpty()) {
                handler.postDelayed(this, TIMEOUT_CHECK_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING -> {
                try {
                    startForeground(
                        NotificationHelper.SERVICE_NOTIFICATION_ID,
                        NotificationHelper.buildServiceNotification(
                            this,
                            sessions.size.coerceAtLeast(1),
                        ),
                    )
                } catch (e: SecurityException) {
                    Log.e(TAG, "Failed to start foreground service due to SecurityException", e)
                    stopSelf()
                    return START_NOT_STICKY
                }
                handleStartMonitoring(intent)
            }
            ACTION_ACKNOWLEDGE_WITH_ME -> handleAcknowledgeWithMe(intent)
            ACTION_DEVICE_RECONNECTED -> handleDeviceReconnected(intent)
            else -> {
                if (sessions.isEmpty()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartMonitoring(intent: Intent) {
        val macAddress = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (macAddress.isNullOrBlank()) {
            if (sessions.isEmpty()) stopSelf()
            return
        }

        val deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME) ?: "Unknown device"
        val deviceType = intent.getStringExtra(EXTRA_DEVICE_TYPE) ?: "EARBUDS"
        val customChecklist = intent.getStringExtra(EXTRA_CUSTOM_CHECKLIST)
        val config = DeviceAlertPolicy.forDeviceType(deviceType)

        sessions[macAddress] = MonitoringSession(
            deviceName = deviceName,
            config = config,
            customChecklist = customChecklist,
            startedAtElapsedMs = SystemClock.elapsedRealtime(),
        )

        updateForegroundNotification()

        if (!ensureStepCounterRegistered()) {
            Log.w(TAG, "Step counter sensor unavailable; triggering immediate fallback alert for $deviceName")
            if (config.isSingleTierChecklist) {
                NotificationHelper.showTier2UrgentNotification(
                    context = this,
                    macAddress = macAddress,
                    deviceName = deviceName,
                    contentText = customChecklist
                        ?: "Check wallet, bag, and phone charger before leaving your car.",
                )
            } else {
                NotificationHelper.showTier1SilentNotification(
                    context = this,
                    macAddress = macAddress,
                    deviceName = deviceName,
                )
            }
            sessions.remove(macAddress)
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
            return
        }

        scheduleTimeoutCheck()
    }

    private fun handleAcknowledgeWithMe(intent: Intent) {
        val macAddress = intent.getStringExtra(EXTRA_MAC_ADDRESS) ?: return
        val session = sessions[macAddress] ?: return

        session.isAcknowledged = true
        session.acknowledgedAtSteps = lastKnownTotalSteps
        Log.d(TAG, "Session acknowledged with 'With Me': $macAddress at steps=$lastKnownTotalSteps")
    }

    private fun handleDeviceReconnected(intent: Intent) {
        val macAddress = intent.getStringExtra(EXTRA_MAC_ADDRESS) ?: return
        val removed = sessions.remove(macAddress)
        NotificationManagerCompat.from(this).cancel(NotificationHelper.notificationIdFor(macAddress))

        if (removed != null) {
            Log.d(TAG, "Device reconnected; stopped monitoring $macAddress")
        }

        if (sessions.isEmpty()) {
            stopSelf()
        } else {
            updateForegroundNotification()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if ((event.sensor.type != Sensor.TYPE_STEP_COUNTER) || event.values.isEmpty()) return

        val totalSteps = event.values[0].toLong()
        lastKnownTotalSteps = totalSteps

        val completedMacs = mutableListOf<String>()

        for ((macAddress, session) in sessions) {
            if (session.initialSteps == null) {
                session.initialSteps = totalSteps
            }
            if (session.isAcknowledged && (session.acknowledgedAtSteps == null)) {
                session.acknowledgedAtSteps = totalSteps
            }

            val initialSteps = session.initialSteps ?: totalSteps
            val delta = (totalSteps - initialSteps).coerceAtLeast(0L)

            if (session.config.isSingleTierChecklist) {
                if (delta >= session.config.tier1Steps) {
                    NotificationHelper.showTier2UrgentNotification(
                        context = this,
                        macAddress = macAddress,
                        deviceName = session.deviceName,
                        contentText = session.customChecklist
                            ?: "Check wallet, bag, and phone charger before leaving your car.",
                    )
                    completedMacs.add(macAddress)
                }
            } else {
                if (!session.tier1Shown && (delta >= session.config.tier1Steps)) {
                    NotificationHelper.showTier1SilentNotification(
                        context = this,
                        macAddress = macAddress,
                        deviceName = session.deviceName,
                    )
                    session.tier1Shown = true
                    session.tier1TriggeredAtSteps = totalSteps
                } else if (session.tier1Shown) {
                    if (session.isAcknowledged) {
                        val ackBase = session.acknowledgedAtSteps
                            ?: session.tier1TriggeredAtSteps
                            ?: totalSteps
                        val ackDelta = (totalSteps - ackBase).coerceAtLeast(0L)
                        if (ackDelta >= session.config.acknowledgedStepOffset) {
                            NotificationHelper.showTier2UrgentNotification(
                                context = this,
                                macAddress = macAddress,
                                deviceName = session.deviceName,
                                contentText = "${session.deviceName} is still disconnected after walking further.",
                            )
                            completedMacs.add(macAddress)
                        }
                    } else {
                        val tier1Base = session.tier1TriggeredAtSteps ?: totalSteps
                        val unackDelta = (totalSteps - tier1Base).coerceAtLeast(0L)
                        if (unackDelta >= session.config.unacknowledgedStepOffset) {
                            NotificationHelper.showTier2UrgentNotification(
                                context = this,
                                macAddress = macAddress,
                                deviceName = session.deviceName,
                                contentText = "${session.deviceName} is still disconnected. Did you leave it behind?",
                            )
                            completedMacs.add(macAddress)
                        }
                    }
                }
            }
        }

        if (completedMacs.isNotEmpty()) {
            completedMacs.forEach { sessions.remove(it) }
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required.
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(timeoutRunnable)
        if (isSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isSensorRegistered = false
        }
        super.onDestroy()
    }

    private fun ensureStepCounterRegistered(): Boolean {
        if (isSensorRegistered) return true

        val manager = sensorManager ?: (getSystemService(SENSOR_SERVICE) as? SensorManager)
            .also { sensorManager = it }
        val stepCounter = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false

        val registered = manager.registerListener(
            this,
            stepCounter,
            SensorManager.SENSOR_DELAY_NORMAL,
        )
        isSensorRegistered = registered
        return registered
    }

    private fun updateForegroundNotification() {
        startForeground(
            NotificationHelper.SERVICE_NOTIFICATION_ID,
            NotificationHelper.buildServiceNotification(this, sessions.size),
        )
    }

    private fun scheduleTimeoutCheck() {
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, TIMEOUT_CHECK_INTERVAL_MS)
    }

    private fun cleanupExpiredSessions() {
        val now = SystemClock.elapsedRealtime()
        val expiredMacs = sessions.entries
            .asSequence()
            .filter { (_, session) -> (now - session.startedAtElapsedMs) >= TIMEOUT_MS }
            .map { (mac, _) -> mac }
            .toList()

        if (expiredMacs.isNotEmpty()) {
            expiredMacs.forEach { mac ->
                sessions.remove(mac)
                Log.d(TAG, "Monitoring session timed out for $mac")
            }
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
        }
    }

    companion object {
        const val ACTION_START_MONITORING = "com.example.bluetoothapp.ACTION_START_MONITORING"
        const val ACTION_ACKNOWLEDGE_WITH_ME = "com.example.bluetoothapp.ACTION_ACKNOWLEDGE_WITH_ME"
        const val ACTION_DEVICE_RECONNECTED = "com.example.bluetoothapp.ACTION_DEVICE_RECONNECTED"

        const val EXTRA_MAC_ADDRESS = "extra_mac_address"
        const val EXTRA_DEVICE_NAME = "extra_device_name"
        const val EXTRA_DEVICE_TYPE = "extra_device_type"
        const val EXTRA_CUSTOM_CHECKLIST = "extra_custom_checklist"

        const val TIMEOUT_MS = 60 * 60 * 1000L
        private const val TIMEOUT_CHECK_INTERVAL_MS = 60_000L
        private const val TAG = "StepMonitorService"
    }
}
