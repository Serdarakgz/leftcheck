package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.util.isEmpty
import androidx.core.util.size
import java.util.Collections
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RadarStatus {
    IDLE,
    SEARCHING,
    LIVE_SIGNAL,
    CONNECTED_NO_RSSI,
    NO_SIGNAL,
    PERMISSION_REQUIRED,
    BLUETOOTH_DISABLED,
}

enum class ProximityZone {
    NONE,
    COLD,
    WARM,
    HOT,
    RIGHT_HERE,
}

enum class SignalTrend {
    NONE,
    GETTING_CLOSER,
    MOVING_AWAY,
    STEADY,
}

data class RadarReadingState(
    val status: RadarStatus = RadarStatus.IDLE,
    val proximityPercent: Int = 0,
    val peakPercent: Int = 0,
    val smoothedRssiDbm: Int? = null,
    val zone: ProximityZone = ProximityZone.NONE,
    val trend: SignalTrend = SignalTrend.NONE,
    val isTargetConnected: Boolean = false,
    val sourceLabel: String = "",
)

class SignalRadarEngine {

    private data class TimestampedPercentSample(
        val elapsedRealtimeMs: Long,
        val proximityPercent: Int,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(RadarReadingState())
    val state: StateFlow<RadarReadingState> = _state.asStateFlow()

    private var sessionJob: Job? = null
    private var gattPollJob: Job? = null
    private var gattFallbackJob: Job? = null
    private var gattRetryJob: Job? = null

    private var engineAppContext: Context? = null
    private var engineAdapter: BluetoothAdapter? = null

    private var bluetoothGatt: BluetoothGatt? = null
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var activeScanCallback: ScanCallback? = null

    private var targetMac: String = ""
    private var targetName: String = ""
    private var targetNameProfile: NormalizedNameProfile = NormalizedNameProfile.EMPTY
    private var targetMacBytesForward: ByteArray? = null
    private var targetMacBytesReversed: ByteArray? = null
    private var targetOuiPrefix: String = ""
    private var otherBondedMacs: Set<String> = emptySet()

    private val ouiFallbackLock = Any()
    private var hasHighConfidenceBleMatch: Boolean = false
    private var lockedOuiFallbackAddress: String? = null
    private var bestOuiCandidateAddress: String? = null
    private var bestOuiCandidateRssi: Int = Int.MIN_VALUE

    private var isTargetConnected: Boolean = false
    private var loggedFirstSample: Boolean = false
    private var gattRetryUsed: Boolean = false
    private val unmatchedDiagnosticAddresses: MutableSet<String> =
        Collections.synchronizedSet(HashSet())

    private val rssiWindow = ArrayDeque<Int>(RSSI_WINDOW_SIZE)
    private val trendHistory = ArrayDeque<TimestampedPercentSample>()
    private var smoothedRssi: Float? = null
    private var currentZone: ProximityZone = ProximityZone.NONE
    private var trackingStartedElapsedMs: Long = 0L
    private var lastSampleElapsedMs: Long = 0L
    private var isBleScanRunning: Boolean = false

    fun startTracking(
        context: Context,
        macAddress: String,
        deviceName: String,
        isConnected: Boolean,
    ) {
        stop()

        val appContext = context.applicationContext
        val bluetoothManager =
            appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter

        targetMac = macAddress.trim().uppercase(Locale.US)
        targetName = deviceName.trim()
        targetNameProfile = buildNormalizedNameProfile(targetName)
        val forwardBytes = parseMacBytes(targetMac)
        targetMacBytesForward = forwardBytes
        targetMacBytesReversed = forwardBytes?.reversedArray()
        targetOuiPrefix = extractOuiPrefix(targetMac)
        otherBondedMacs = emptySet()
        resetOuiFallbackState()
        isTargetConnected = isConnected
        loggedFirstSample = false
        gattRetryUsed = false
        unmatchedDiagnosticAddresses.clear()
        engineAppContext = appContext
        engineAdapter = adapter

        if ((adapter == null) || !adapter.isEnabled) {
            DebugLog.log(appContext, TAG, "startTracking($targetName): Bluetooth disabled")
            _state.value = RadarReadingState(
                status = RadarStatus.BLUETOOTH_DISABLED,
                isTargetConnected = isConnected,
            )
            return
        }

        if (!isConnected) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!hasBluetoothScanPermission(appContext)) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "startTracking($targetName): disconnected & BLUETOOTH_SCAN not granted",
                    )
                    _state.value = RadarReadingState(
                        status = RadarStatus.PERMISSION_REQUIRED,
                        isTargetConnected = false,
                    )
                    return
                }
            } else {
                // Strictly Zero-GPS on Android 11 and below: never request Location or start BLE scan.
                _state.value = RadarReadingState(
                    status = RadarStatus.NO_SIGNAL,
                    isTargetConnected = false,
                    sourceLabel = SOURCE_ANDROID_11_ZERO_GPS,
                )
                return
            }
        }

        otherBondedMacs = snapshotOtherBondedMacs(
            appContext = appContext,
            adapter = adapter,
            excludedTargetMac = targetMac,
        )

        trackingStartedElapsedMs = SystemClock.elapsedRealtime()
        lastSampleElapsedMs = 0L
        rssiWindow.clear()
        trendHistory.clear()
        smoothedRssi = null
        currentZone = ProximityZone.NONE
        isBleScanRunning = false

        _state.value = RadarReadingState(
            status = RadarStatus.SEARCHING,
            isTargetConnected = isConnected,
        )

        logStartTrackingDiagnostics(
            appContext = appContext,
            bluetoothManager = bluetoothManager,
            adapter = adapter,
            isConnected = isConnected,
        )

        val currentSessionJob = scope.launch {
            if (isConnected) {
                // BLE-first: passive advertisement scan never touches the active audio link.
                // GATT (TRANSPORT_LE) is only opened as a conditional fallback.
                val scanStarted = tryStartBleScanFallback(appContext, adapter)
                if (scanStarted) {
                    scheduleGattFallback(appContext, adapter)
                } else {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "BLE scan unavailable for $targetName -> starting GATT RSSI engine immediately",
                    )
                    startConnectedGattEngine(
                        appContext = appContext,
                        adapter = adapter,
                        normalizedMac = targetMac,
                    )
                }
            } else {
                tryStartBleScanFallback(appContext, adapter)
            }

            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                evaluateWatchdogTick(appContext)
            }
        }
        sessionJob = currentSessionJob
    }

    fun resetPeak() {
        val current = _state.value
        val resetValue = if (current.status == RadarStatus.LIVE_SIGNAL) {
            current.proximityPercent
        } else {
            0
        }
        _state.value = current.copy(peakPercent = resetValue)
    }

    /**
     * Live connection sync: updates the connected flag in place without wiping the peak
     * or restarting the BLE scan. Starts a fresh session only if none is running.
     */
    fun updateConnectionState(
        context: Context,
        isConnected: Boolean,
    ) {
        if (targetMac.isEmpty()) return
        if (isConnected == isTargetConnected) return

        val appContext = context.applicationContext
        if (sessionJob?.isActive != true) {
            DebugLog.log(
                appContext,
                TAG,
                "updateConnectionState($targetName, connected=$isConnected): no active session -> startTracking",
            )
            startTracking(appContext, targetMac, targetName, isConnected)
            return
        }

        isTargetConnected = isConnected
        _state.value = _state.value.copy(isTargetConnected = isConnected)
        DebugLog.log(
            appContext,
            TAG,
            "updateConnectionState($targetName): connected=$isConnected (peak preserved)",
        )

        val adapter = engineAdapter ?: return
        if (!isConnected) {
            gattFallbackJob?.cancel()
            gattFallbackJob = null
            closeActiveGatt()
            tryStartBleScanFallback(appContext, adapter)
        } else {
            gattRetryUsed = false
            val scanRunning = tryStartBleScanFallback(appContext, adapter)
            if (!scanRunning) {
                if (bluetoothGatt == null) {
                    startConnectedGattEngine(
                        appContext = appContext,
                        adapter = adapter,
                        normalizedMac = targetMac,
                    )
                }
            } else if (!hasFreshSample()) {
                scheduleGattFallback(appContext, adapter)
            }
        }
    }

    private fun hasFreshSample(): Boolean {
        return (lastSampleElapsedMs > 0L) &&
            ((SystemClock.elapsedRealtime() - lastSampleElapsedMs) <= STALE_SIGNAL_MS)
    }

    private fun scheduleGattFallback(
        appContext: Context,
        adapter: BluetoothAdapter,
    ) {
        gattFallbackJob?.cancel()
        if (bluetoothGatt != null) return
        gattFallbackJob = scope.launch {
            delay(GATT_FALLBACK_DELAY_MS)
            if ((sessionJob?.isActive == true) &&
                isTargetConnected &&
                !hasFreshSample() &&
                (bluetoothGatt == null)
            ) {
                DebugLog.log(
                    appContext,
                    TAG,
                    "No BLE advertisement from $targetName after ${GATT_FALLBACK_DELAY_MS}ms -> GATT RSSI fallback",
                )
                startConnectedGattEngine(
                    appContext = appContext,
                    adapter = adapter,
                    normalizedMac = targetMac,
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        gattRetryJob?.cancel()
        gattRetryJob = null

        gattPollJob?.cancel()
        gattPollJob = null

        gattFallbackJob?.cancel()
        gattFallbackJob = null

        sessionJob?.cancel()
        sessionJob = null

        val callback = activeScanCallback
        val scanner = bluetoothLeScanner
        activeScanCallback = null
        bluetoothLeScanner = null
        isBleScanRunning = false
        if ((scanner != null) && (callback != null)) {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
                // Safe cleanup if Bluetooth turned off or permission changed.
            }
        }

        val gatt = bluetoothGatt
        bluetoothGatt = null
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {
                // Ignore disconnect errors on teardown.
            }
            try {
                gatt.close()
            } catch (_: Exception) {
                // Ignore close errors on teardown.
            }
        }

        gattRetryUsed = false
        unmatchedDiagnosticAddresses.clear()
        targetNameProfile = NormalizedNameProfile.EMPTY
        targetMacBytesForward = null
        targetMacBytesReversed = null
        targetOuiPrefix = ""
        otherBondedMacs = emptySet()
        resetOuiFallbackState()
        rssiWindow.clear()
        trendHistory.clear()
        smoothedRssi = null
        currentZone = ProximityZone.NONE
        lastSampleElapsedMs = 0L
        trackingStartedElapsedMs = 0L
        _state.value = RadarReadingState()
    }

    private fun resetOuiFallbackState() {
        synchronized(ouiFallbackLock) {
            hasHighConfidenceBleMatch = false
            lockedOuiFallbackAddress = null
            bestOuiCandidateAddress = null
            bestOuiCandidateRssi = Int.MIN_VALUE
        }
    }

    @SuppressLint("MissingPermission")
    private fun snapshotOtherBondedMacs(
        appContext: Context,
        adapter: BluetoothAdapter,
        excludedTargetMac: String,
    ): Set<String> {
        if (!hasBluetoothConnectPermission(appContext)) return emptySet()
        val bonded = try {
            adapter.bondedDevices
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        } ?: return emptySet()
        if (bonded.isEmpty()) return emptySet()
        val result = HashSet<String>(bonded.size)
        for (device in bonded) {
            val addr = safeUpperAddress(device)
            if (!addr.isNullOrEmpty() && (addr != excludedTargetMac)) {
                result.add(addr)
            }
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private fun findMatchingConnectedGattDevice(
        appContext: Context,
        normalizedTargetMac: String,
        nameProfile: NormalizedNameProfile,
    ): Pair<BluetoothDevice, String>? {
        if (!hasBluetoothConnectPermission(appContext)) return null
        val bluetoothManager =
            appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                ?: return null
        val connectedGattDevices = try {
            bluetoothManager.getConnectedDevices(BluetoothProfile.GATT)
        } catch (e: SecurityException) {
            DebugLog.log(appContext, TAG, "getConnectedDevices(GATT) SecurityException: ${e.message}")
            emptyList()
        } catch (e: Exception) {
            DebugLog.log(appContext, TAG, "getConnectedDevices(GATT) Exception: ${e.message}")
            emptyList()
        }
        if (connectedGattDevices.isEmpty()) return null

        for (device in connectedGattDevices) {
            val addr = safeUpperAddress(device)
            if (!addr.isNullOrEmpty() && (addr == normalizedTargetMac)) {
                return device to "exact-mac($addr)"
            }
        }
        for (device in connectedGattDevices) {
            val addr = safeUpperAddress(device)
            if (isNearDualModeMac(addr, normalizedTargetMac)) {
                return device to "near-mac($addr)"
            }
        }
        for (device in connectedGattDevices) {
            val devName = safeDeviceName(appContext, device)
            if (matchesNameProfile(nameProfile, devName)) {
                return device to "name($devName @ ${safeUpperAddress(device)})"
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun startConnectedGattEngine(
        appContext: Context,
        adapter: BluetoothAdapter,
        normalizedMac: String,
        isRetryAttempt: Boolean = false,
        preferDirectMac: Boolean = false,
    ): Boolean {
        if (!hasBluetoothConnectPermission(appContext)) return false
        if (!BluetoothAdapter.checkBluetoothAddress(normalizedMac)) return false

        return try {
            val connectedMatch = if (!preferDirectMac) {
                findMatchingConnectedGattDevice(
                    appContext = appContext,
                    normalizedTargetMac = normalizedMac,
                    nameProfile = targetNameProfile,
                )
            } else {
                null
            }

            val remoteDevice = connectedMatch?.first ?: adapter.getRemoteDevice(normalizedMac)
            val dialedAddress = safeUpperAddress(remoteDevice) ?: normalizedMac
            val usedAlternateGattDevice =
                (connectedMatch != null) && !dialedAddress.equals(normalizedMac, ignoreCase = true)

            if (connectedMatch != null) {
                DebugLog.log(
                    appContext,
                    TAG,
                    "GATT dialing connected GATT device first for $targetName via ${connectedMatch.second} (retry=$isRetryAttempt)",
                )
            } else {
                DebugLog.log(
                    appContext,
                    TAG,
                    "GATT dialing target MAC $dialedAddress for $targetName (retry=$isRetryAttempt)",
                )
            }

            var hasReceivedGattSample = false

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(
                    gatt: BluetoothGatt,
                    status: Int,
                    newState: Int,
                ) {
                    scope.launch {
                        if (gatt !== bluetoothGatt) {
                            try {
                                gatt.close()
                            } catch (_: Exception) {
                            }
                            return@launch
                        }

                        if ((status == BluetoothGatt.GATT_SUCCESS) &&
                            (newState == BluetoothProfile.STATE_CONNECTED)
                        ) {
                            DebugLog.log(
                                appContext,
                                TAG,
                                "GATT connected ($targetName, addr=$dialedAddress, TRANSPORT_LE) -> polling RSSI every ${GATT_RSSI_POLL_MS}ms",
                            )
                            startGattRssiPolling(appContext, gatt)
                        } else if ((status != BluetoothGatt.GATT_SUCCESS) ||
                            (newState == BluetoothProfile.STATE_DISCONNECTED)
                        ) {
                            val shouldScheduleRetry = (status != BluetoothGatt.GATT_SUCCESS) &&
                                !hasReceivedGattSample &&
                                !isRetryAttempt &&
                                !gattRetryUsed &&
                                (sessionJob?.isActive == true) &&
                                isTargetConnected &&
                                !hasFreshSample()

                            closeActiveGatt()
                            tryStartBleScanFallback(appContext, adapter)

                            if (shouldScheduleRetry) {
                                gattRetryUsed = true
                                DebugLog.log(
                                    appContext,
                                    TAG,
                                    "GATT transient error ($targetName, addr=$dialedAddress, status=$status) -> scheduling 1 retry in ${GATT_RETRY_DELAY_MS}ms (preferDirectTarget=$usedAlternateGattDevice)",
                                )
                                gattRetryJob = scope.launch {
                                    delay(GATT_RETRY_DELAY_MS)
                                    if ((sessionJob?.isActive == true) &&
                                        isTargetConnected &&
                                        !hasFreshSample() &&
                                        (bluetoothGatt == null)
                                    ) {
                                        startConnectedGattEngine(
                                            appContext = appContext,
                                            adapter = adapter,
                                            normalizedMac = targetMac,
                                            isRetryAttempt = true,
                                            preferDirectMac = usedAlternateGattDevice,
                                        )
                                    }
                                }
                            } else {
                                DebugLog.log(
                                    appContext,
                                    TAG,
                                    "GATT disconnected ($targetName, addr=$dialedAddress, status=$status) -> falling back to BLE scan",
                                )
                            }
                        }
                    }
                }

                override fun onReadRemoteRssi(
                    gatt: BluetoothGatt,
                    rssi: Int,
                    status: Int,
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        hasReceivedGattSample = true
                        scope.launch {
                            if (gatt === bluetoothGatt) {
                                onRawRssiSample(
                                    appContext = appContext,
                                    rssi = rssi,
                                    source = "GATT",
                                    matchDetail = "gatt:$dialedAddress",
                                )
                            }
                        }
                    }
                }
            }

            bluetoothGatt = remoteDevice.connectGatt(
                appContext,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE,
            )
            bluetoothGatt != null
        } catch (e: SecurityException) {
            DebugLog.log(appContext, TAG, "GATT SecurityException: ${e.message}")
            false
        } catch (e: Exception) {
            DebugLog.log(appContext, TAG, "GATT Exception: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGattRssiPolling(
        appContext: Context,
        gatt: BluetoothGatt,
    ) {
        gattPollJob?.cancel()
        if (sessionJob?.isActive != true) return
        gattPollJob = scope.launch {
            while (isActive && (gatt === bluetoothGatt)) {
                if (!hasBluetoothConnectPermission(appContext)) break
                val requested = try {
                    gatt.readRemoteRssi()
                } catch (_: SecurityException) {
                    false
                } catch (_: Exception) {
                    false
                }
                if (!requested && (lastSampleElapsedMs == 0L)) {
                    DebugLog.log(appContext, TAG, "gatt.readRemoteRssi() returned false")
                    closeActiveGatt()
                    break
                }
                delay(GATT_RSSI_POLL_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGatt() {
        gattRetryJob?.cancel()
        gattRetryJob = null
        gattPollJob?.cancel()
        gattPollJob = null
        val gatt = bluetoothGatt
        bluetoothGatt = null
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {
            }
            try {
                gatt.close()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryStartBleScanFallback(
        appContext: Context,
        adapter: BluetoothAdapter,
    ): Boolean {
        if (isBleScanRunning) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!hasBluetoothScanPermission(appContext)) return false
        if (!adapter.isEnabled) return false

        val scanner = try {
            adapter.bluetoothLeScanner
        } catch (_: Exception) {
            null
        } ?: return false

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleIncomingScanResult(appContext, result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (item in results) {
                    handleIncomingScanResult(appContext, item)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                scope.launch {
                    DebugLog.log(appContext, TAG, "BLE scan failed errorCode=$errorCode")
                    isBleScanRunning = false
                    if ((sessionJob?.isActive == true) && isTargetConnected && (bluetoothGatt == null)) {
                        gattFallbackJob?.cancel()
                        gattFallbackJob = null
                        DebugLog.log(appContext, TAG, "BLE scan failed while connected -> GATT RSSI engine now")
                        startConnectedGattEngine(
                            appContext = appContext,
                            adapter = adapter,
                            normalizedMac = targetMac,
                        )
                    }
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setReportDelay(0L)
            .build()

        try {
            scanner.startScan(null, settings, callback)
            bluetoothLeScanner = scanner
            activeScanCallback = callback
            isBleScanRunning = true
            DebugLog.log(appContext, TAG, "BLE aggressive low-latency scan started for $targetName")
        } catch (e: SecurityException) {
            DebugLog.log(appContext, TAG, "BLE scan SecurityException: ${e.message}")
            isBleScanRunning = false
        } catch (e: Exception) {
            DebugLog.log(appContext, TAG, "BLE scan Exception: ${e.message}")
            isBleScanRunning = false
        }
        return isBleScanRunning
    }

    @SuppressLint("MissingPermission")
    private fun handleIncomingScanResult(
        appContext: Context,
        result: ScanResult,
    ) {
        val device = result.device ?: return
        val resultAddress = safeUpperAddress(device)
        val scanRecord = result.scanRecord

        // Priority 1: Exact MAC match
        val exactAddressMatch = !resultAddress.isNullOrEmpty() && (resultAddress == targetMac)

        // Priority 2: Embedded 6-byte Classic MAC (forward or little-endian reversed) in BLE payload
        val embeddedMacMatch = !exactAddressMatch &&
            hasEmbeddedTargetMac(
                scanRecord = scanRecord,
                forwardMac = targetMacBytesForward,
                reversedMac = targetMacBytesReversed,
            )

        // Priority 3: Conservative near-MAC match (Classic MAC ± 1..2)
        val nearAddressMatch =
            !exactAddressMatch && !embeddedMacMatch && isNearDualModeMac(resultAddress, targetMac)

        var scanRecordName: String? = null
        var deviceNameResolved = false
        var cachedSafeDeviceName: String? = null

        fun resolveDeviceName(): String? {
            if (!deviceNameResolved) {
                deviceNameResolved = true
                cachedSafeDeviceName = safeDeviceName(appContext, device)
            }
            return cachedSafeDeviceName
        }

        // Priority 4: Normalized token-based name match
        var matchedByName: String? = null
        if (!exactAddressMatch &&
            !embeddedMacMatch &&
            !nearAddressMatch &&
            targetNameProfile.normalized.isNotEmpty()
        ) {
            scanRecordName = scanRecord?.deviceName?.trim()
            if (matchesNameProfile(targetNameProfile, scanRecordName)) {
                matchedByName = scanRecordName
            } else {
                val fallbackName = resolveDeviceName()
                if (!fallbackName.equals(scanRecordName, ignoreCase = true) &&
                    matchesNameProfile(targetNameProfile, fallbackName)
                ) {
                    matchedByName = fallbackName
                }
            }
        }

        val isHighConfidenceMatch =
            exactAddressMatch || embeddedMacMatch || nearAddressMatch || (matchedByName != null)

        if (isHighConfidenceMatch) {
            val rssi = result.rssi
            val matchDetail = when {
                exactAddressMatch -> "exact-mac($resultAddress)"
                embeddedMacMatch -> "embedded-mac($resultAddress)"
                nearAddressMatch -> "near-mac($resultAddress)"
                else -> "name($matchedByName @ $resultAddress)"
            }
            val switchedFromOuiLock: Boolean
            synchronized(ouiFallbackLock) {
                switchedFromOuiLock =
                    !hasHighConfidenceBleMatch && (lockedOuiFallbackAddress != null)
                hasHighConfidenceBleMatch = true
                lockedOuiFallbackAddress = null
                bestOuiCandidateAddress = null
                bestOuiCandidateRssi = Int.MIN_VALUE
            }
            scope.launch {
                if (sessionJob?.isActive == true) {
                    if (switchedFromOuiLock) {
                        rssiWindow.clear()
                        smoothedRssi = null
                        loggedFirstSample = false
                    }
                    onRawRssiSample(
                        appContext = appContext,
                        rssi = rssi,
                        source = "BLE",
                        matchDetail = matchDetail,
                    )
                }
            }
            return
        }

        // Priority 5: Guarded 3-byte OUI-prefix fallback for unnamed dual-mode TWS earbuds
        val recordName = scanRecordName ?: scanRecord?.deviceName?.trim()
        val resolvedName = resolveDeviceName()
        val rssi = result.rssi
        if (!resultAddress.isNullOrEmpty() &&
            targetOuiPrefix.isNotEmpty() &&
            resultAddress.startsWith(targetOuiPrefix) &&
            (resultAddress != targetMac) &&
            (resultAddress !in otherBondedMacs) &&
            recordName.isNullOrBlank() &&
            resolvedName.isNullOrBlank() &&
            (rssi in -110..0)
        ) {
            var matchedLockedOui = false
            val sessionElapsedMs = SystemClock.elapsedRealtime() - trackingStartedElapsedMs
            synchronized(ouiFallbackLock) {
                if (!hasHighConfidenceBleMatch) {
                    if ((lockedOuiFallbackAddress == null) && (rssi > bestOuiCandidateRssi)) {
                        bestOuiCandidateRssi = rssi
                        bestOuiCandidateAddress = resultAddress
                    }
                    if ((sessionElapsedMs >= OUI_FALLBACK_HOLD_MS) &&
                        (lockedOuiFallbackAddress == null)
                    ) {
                        lockedOuiFallbackAddress = bestOuiCandidateAddress
                    }
                    if ((lockedOuiFallbackAddress != null) &&
                        (resultAddress == lockedOuiFallbackAddress)
                    ) {
                        matchedLockedOui = true
                    }
                }
            }

            if (matchedLockedOui) {
                val matchDetail = "oui-fallback($resultAddress)"
                scope.launch {
                    if (sessionJob?.isActive == true) {
                        onRawRssiSample(
                            appContext = appContext,
                            rssi = rssi,
                            source = "BLE",
                            matchDetail = matchDetail,
                        )
                    }
                }
                return
            }
        }

        if ((rssi >= UNMATCHED_DIAG_MIN_RSSI_DBM) &&
            !resultAddress.isNullOrEmpty() &&
            isDebuggable(appContext)
        ) {
            logUnmatchedStrongBlePacket(
                appContext = appContext,
                result = result,
                resultAddress = resultAddress,
                scanRecordName = recordName,
                resolvedDeviceName = resolvedName,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun logStartTrackingDiagnostics(
        appContext: Context,
        bluetoothManager: BluetoothManager?,
        adapter: BluetoothAdapter,
        isConnected: Boolean,
    ) {
        if (!isDebuggable(appContext)) return

        val hasConnectPerm = hasBluetoothConnectPermission(appContext)
        val hasScanPerm = hasBluetoothScanPermission(appContext)

        val deviceTypeLabel = if (!hasConnectPerm) {
            "NO_CONNECT_PERM"
        } else if (!BluetoothAdapter.checkBluetoothAddress(targetMac)) {
            "INVALID_MAC"
        } else {
            try {
                when (val rawType = adapter.getRemoteDevice(targetMac).type) {
                    BluetoothDevice.DEVICE_TYPE_CLASSIC -> "CLASSIC"
                    BluetoothDevice.DEVICE_TYPE_LE -> "LE"
                    BluetoothDevice.DEVICE_TYPE_DUAL -> "DUAL"
                    BluetoothDevice.DEVICE_TYPE_UNKNOWN -> "UNKNOWN"
                    else -> "UNKNOWN($rawType)"
                }
            } catch (e: Exception) {
                "ERROR(${e.javaClass.simpleName})"
            }
        }

        val connectedGattSummary = if (!hasConnectPerm || (bluetoothManager == null)) {
            "unavailable"
        } else {
            try {
                val gattDevices = bluetoothManager.getConnectedDevices(BluetoothProfile.GATT)
                if (gattDevices.isEmpty()) {
                    "none"
                } else {
                    gattDevices.joinToString("; ") { dev ->
                        val name = safeDeviceName(appContext, dev) ?: "<unnamed>"
                        val addr = safeUpperAddress(dev) ?: "<no-addr>"
                        "$name ($addr)"
                    }
                }
            } catch (e: Exception) {
                "error(${e.javaClass.simpleName})"
            }
        }

        DebugLog.log(
            appContext,
            TAG,
            "startTracking($targetName, mac=$targetMac, type=$deviceTypeLabel, connected=$isConnected, " +
                "hasScanPerm=$hasScanPerm, connectedGatt=[$connectedGattSummary])",
        )
    }

    private fun logUnmatchedStrongBlePacket(
        appContext: Context,
        result: ScanResult,
        resultAddress: String,
        scanRecordName: String?,
        resolvedDeviceName: String?,
    ) {
        val packetIndex: Int
        synchronized(unmatchedDiagnosticAddresses) {
            if (unmatchedDiagnosticAddresses.size >= MAX_UNMATCHED_DIAG_PACKETS) return
            if (!unmatchedDiagnosticAddresses.add(resultAddress)) return
            packetIndex = unmatchedDiagnosticAddresses.size
        }

        val scanRecord = result.scanRecord
        val uuidsSummary = scanRecord?.serviceUuids
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(",") { it.uuid.toString() }
            ?: "none"

        val mfgData = scanRecord?.manufacturerSpecificData
        val mfgSummary = if ((mfgData == null) || mfgData.isEmpty()) {
            "none"
        } else {
            buildString {
                for (i in 0 until mfgData.size) {
                    if (i > 0) append(",")
                    val companyId = mfgData.keyAt(i)
                    val payload = mfgData.valueAt(i)
                    val byteLen = payload?.size ?: 0
                    append(
                        String.format(
                            Locale.US,
                            "0x%04X(%db):%s",
                            companyId,
                            byteLen,
                            formatHexBytes(payload),
                        ),
                    )
                }
            }
        }

        val serviceDataMap = scanRecord?.serviceData
        val serviceDataSummary = if (serviceDataMap.isNullOrEmpty()) {
            "none"
        } else {
            serviceDataMap.entries.joinToString(",") { (parcelUuid, payload) ->
                val byteLen = payload?.size ?: 0
                "${parcelUuid.uuid}(${byteLen}b):${formatHexBytes(payload)}"
            }
        }

        DebugLog.log(
            appContext,
            TAG,
            "Unmatched strong BLE [$packetIndex/$MAX_UNMATCHED_DIAG_PACKETS]: " +
                "addr=$resultAddress, rssi=${result.rssi}, " +
                "recordName=${scanRecordName ?: "null"}, " +
                "deviceName=${resolvedDeviceName ?: "null"}, " +
                "uuids=[$uuidsSummary], mfg=[$mfgSummary], svcData=[$serviceDataSummary]",
        )
    }

    private fun onRawRssiSample(
        appContext: Context,
        rssi: Int,
        source: String,
        matchDetail: String? = null,
    ) {
        if ((rssi > 0) || (rssi < -110)) return

        val nowElapsedMs = SystemClock.elapsedRealtime()
        lastSampleElapsedMs = nowElapsedMs

        if (source == "BLE") {
            // BLE advertisements are flowing: GATT fallback and any active/pending GATT are not needed.
            gattFallbackJob?.cancel()
            gattFallbackJob = null
            gattRetryJob?.cancel()
            gattRetryJob = null
            if (bluetoothGatt != null) {
                closeActiveGatt()
            }
        }

        // 3-sample rolling median deque (computed immediately from sample 1+)
        if (rssiWindow.size >= RSSI_WINDOW_SIZE) {
            rssiWindow.removeFirst()
        }
        rssiWindow.addLast(rssi)

        val medianRssi: Float = when (rssiWindow.size) {
            1 -> rssiWindow.first().toFloat()
            2 -> (rssiWindow[0] + rssiWindow[1]) / 2f
            else -> {
                val a = rssiWindow[0]
                val b = rssiWindow[1]
                val c = rssiWindow[2]
                maxOf(minOf(a, b), minOf(maxOf(a, b), c)).toFloat()
            }
        }

        // Asymmetric EMA: fast rise (0.58f), damped fall (0.20f) to absorb transient body/multipath fades
        val prevSmoothed = smoothedRssi
        val nextSmoothed = if (prevSmoothed == null) {
            medianRssi
        } else {
            val alpha = if (medianRssi > prevSmoothed) EMA_ALPHA_RISE else EMA_ALPHA_FALL
            (alpha * medianRssi) + ((1f - alpha) * prevSmoothed)
        }
        smoothedRssi = nextSmoothed

        val smoothedDbm = nextSmoothed.roundToInt()
        val rawPercent = ((nextSmoothed - MIN_RSSI_DBM) / (MAX_RSSI_DBM - MIN_RSSI_DBM)) * 100f
        val clampedPercent = rawPercent.roundToInt().coerceIn(0, 100)

        currentZone = resolveZoneWithHysteresis(
            previousZone = currentZone,
            percent = clampedPercent,
        )
        val resolvedTrend = updateAndEvaluateTrend(
            nowElapsedMs = nowElapsedMs,
            percent = clampedPercent,
        )
        val updatedPeak = maxOf(_state.value.peakPercent, clampedPercent)

        if (!loggedFirstSample) {
            loggedFirstSample = true
            val detailSuffix = if (!matchDetail.isNullOrEmpty()) " [$matchDetail]" else ""
            DebugLog.log(
                appContext,
                TAG,
                "First LIVE_SIGNAL sample for $targetName via $source$detailSuffix: rssi=$rssi dBm -> $clampedPercent% ($currentZone)",
            )
        }

        _state.value = RadarReadingState(
            status = RadarStatus.LIVE_SIGNAL,
            proximityPercent = clampedPercent,
            peakPercent = updatedPeak,
            smoothedRssiDbm = smoothedDbm,
            zone = currentZone,
            trend = resolvedTrend,
            isTargetConnected = isTargetConnected,
            sourceLabel = source,
        )
    }

    private fun resolveZoneWithHysteresis(
        previousZone: ProximityZone,
        percent: Int,
    ): ProximityZone {
        return when (previousZone) {
            ProximityZone.RIGHT_HERE -> when {
                percent >= DOWN_FROM_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= DOWN_FROM_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.HOT -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= DOWN_FROM_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.WARM -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= UP_TO_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.COLD, ProximityZone.NONE -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= UP_TO_HOT_MIN -> ProximityZone.HOT
                percent >= UP_TO_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }
        }
    }

    private fun updateAndEvaluateTrend(
        nowElapsedMs: Long,
        percent: Int,
    ): SignalTrend {
        trendHistory.addLast(
            TimestampedPercentSample(
                elapsedRealtimeMs = nowElapsedMs,
                proximityPercent = percent,
            ),
        )
        val pruneCutoffMs = nowElapsedMs - TREND_HISTORY_SPAN_MS
        while (trendHistory.isNotEmpty() && (trendHistory.first().elapsedRealtimeMs < pruneCutoffMs)) {
            trendHistory.removeFirst()
        }

        val recentStartMs = nowElapsedMs - TREND_RECENT_WINDOW_MS
        val priorStartMs = nowElapsedMs - TREND_PRIOR_WINDOW_START_MS

        var recentSum = 0f
        var recentCount = 0
        var priorSum = 0f
        var priorCount = 0

        for (sample in trendHistory) {
            when {
                sample.elapsedRealtimeMs >= recentStartMs -> {
                    recentSum += sample.proximityPercent
                    recentCount++
                }
                sample.elapsedRealtimeMs >= priorStartMs -> {
                    priorSum += sample.proximityPercent
                    priorCount++
                }
            }
        }

        if ((recentCount == 0) || (priorCount == 0)) {
            return SignalTrend.STEADY
        }

        val recentAvg = recentSum / recentCount.toFloat()
        val priorAvg = priorSum / priorCount.toFloat()
        val diff = recentAvg - priorAvg

        return when {
            diff >= TREND_DIFF_THRESHOLD -> SignalTrend.GETTING_CLOSER
            diff <= -TREND_DIFF_THRESHOLD -> SignalTrend.MOVING_AWAY
            else -> SignalTrend.STEADY
        }
    }

    private fun evaluateWatchdogTick(appContext: Context) {
        val bluetoothManager =
            appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager?.adapter?.isEnabled != true) {
            currentZone = ProximityZone.NONE
            trendHistory.clear()
            _state.value = _state.value.copy(
                status = RadarStatus.BLUETOOTH_DISABLED,
                proximityPercent = 0,
                smoothedRssiDbm = null,
                zone = ProximityZone.NONE,
                trend = SignalTrend.NONE,
            )
            return
        }

        val now = SystemClock.elapsedRealtime()
        val current = _state.value

        if (lastSampleElapsedMs > 0L) {
            val silenceMs = now - lastSampleElapsedMs
            when {
                silenceMs >= NO_SIGNAL_TIMEOUT_MS -> {
                    val terminalStatus = if (isTargetConnected) {
                        RadarStatus.CONNECTED_NO_RSSI
                    } else {
                        RadarStatus.NO_SIGNAL
                    }
                    if (current.status != terminalStatus) {
                        DebugLog.log(
                            appContext,
                            TAG,
                            "Watchdog timeout ($targetName): transitioning to $terminalStatus after ${silenceMs}ms silence",
                        )
                    }
                    currentZone = ProximityZone.NONE
                    trendHistory.clear()
                    _state.value = current.copy(
                        status = terminalStatus,
                        proximityPercent = 0,
                        smoothedRssiDbm = null,
                        zone = ProximityZone.NONE,
                        trend = SignalTrend.NONE,
                    )
                }

                silenceMs > STALE_SIGNAL_MS -> {
                    currentZone = ProximityZone.NONE
                    trendHistory.clear()
                    _state.value = current.copy(
                        status = RadarStatus.SEARCHING,
                        proximityPercent = 0,
                        smoothedRssiDbm = null,
                        zone = ProximityZone.NONE,
                        trend = SignalTrend.NONE,
                    )
                }
            }
        } else {
            val elapsedMs = now - trackingStartedElapsedMs
            if (isTargetConnected &&
                !isBleScanRunning &&
                (gattRetryJob?.isActive != true) &&
                (elapsedMs >= CONNECTED_NO_SCAN_TIMEOUT_MS)
            ) {
                if (current.status != RadarStatus.CONNECTED_NO_RSSI) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "Watchdog ($targetName): GATT yielded no RSSI & BLE scan not running -> CONNECTED_NO_RSSI",
                    )
                }
                currentZone = ProximityZone.NONE
                _state.value = current.copy(
                    status = RadarStatus.CONNECTED_NO_RSSI,
                    proximityPercent = 0,
                    zone = ProximityZone.NONE,
                    trend = SignalTrend.NONE,
                )
            } else if (elapsedMs >= NO_SIGNAL_TIMEOUT_MS) {
                val terminalStatus = if (isTargetConnected) {
                    RadarStatus.CONNECTED_NO_RSSI
                } else {
                    RadarStatus.NO_SIGNAL
                }
                if (current.status != terminalStatus) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "Watchdog ($targetName): no samples after ${elapsedMs}ms -> $terminalStatus",
                    )
                }
                currentZone = ProximityZone.NONE
                _state.value = current.copy(
                    status = terminalStatus,
                    proximityPercent = 0,
                    zone = ProximityZone.NONE,
                    trend = SignalTrend.NONE,
                )
            }
        }
    }

    internal data class NormalizedNameProfile(
        val normalized: String,
        val tokens: List<String>,
        val meaningfulTokens: Set<String>,
        val brandTokens: Set<String>,
        val modelTokensWithDigits: List<String>,
    ) {
        companion object {
            val EMPTY = NormalizedNameProfile(
                normalized = "",
                tokens = emptyList(),
                meaningfulTokens = emptySet(),
                brandTokens = emptySet(),
                modelTokensWithDigits = emptyList(),
            )
        }
    }

    companion object {
        private const val TAG = "SignalRadar"
        const val SOURCE_ANDROID_11_ZERO_GPS = "ANDROID_11_ZERO_GPS"

        // 3-sample median + asymmetric EMA
        private const val RSSI_WINDOW_SIZE = 3
        private const val EMA_ALPHA_RISE = 0.58f
        private const val EMA_ALPHA_FALL = 0.20f
        private const val MIN_RSSI_DBM = -94f
        private const val MAX_RSSI_DBM = -44f

        // Upward zone thresholds (1..35 COLD, 36..70 WARM, 71..89 HOT, 90..100 RIGHT_HERE)
        private const val UP_TO_WARM_MIN = 36
        private const val UP_TO_HOT_MIN = 71
        private const val UP_TO_RIGHT_HERE_MIN = 90

        // Downward hysteresis thresholds (7-point margin before dropping a zone)
        private const val DOWN_FROM_RIGHT_HERE_MIN = 83
        private const val DOWN_FROM_HOT_MIN = 64
        private const val DOWN_FROM_WARM_MIN = 29

        // Direction trend windows
        private const val TREND_HISTORY_SPAN_MS = 2_400L
        private const val TREND_RECENT_WINDOW_MS = 1_000L
        private const val TREND_PRIOR_WINDOW_START_MS = 2_200L
        private const val TREND_DIFF_THRESHOLD = 4.5f

        // Low-latency GATT polling & watchdog timings
        private const val GATT_RSSI_POLL_MS = 180L
        // BLE-first: open GATT only if no BLE advertisement arrives within this window
        private const val GATT_FALLBACK_DELAY_MS = 3_500L
        private const val GATT_RETRY_DELAY_MS = 600L
        // Wait briefly for exact/embedded/near-MAC/name matches before locking onto an OUI candidate
        private const val OUI_FALLBACK_HOLD_MS = 1_200L
        private const val WATCHDOG_INTERVAL_MS = 500L
        private const val STALE_SIGNAL_MS = 4_000L
        private const val CONNECTED_NO_SCAN_TIMEOUT_MS = 8_500L
        private const val NO_SIGNAL_TIMEOUT_MS = 15_000L

        // Debug-only nearby BLE diagnostics cap
        private const val MAX_UNMATCHED_DIAG_PACKETS = 10
        private const val UNMATCHED_DIAG_MIN_RSSI_DBM = -65
        private const val MAX_DIAG_HEX_BYTES = 24

        private val MAC_ADDRESS_REGEX = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")
        private val GENERIC_NAME_STOPWORDS = setOf(
            "pro",
            "buds",
            "earbuds",
            "headset",
            "audio",
            "bt",
            "le",
            "ble",
            "tws",
            "mini",
            "air",
            "plus",
            "max",
        )

        private fun isDebuggable(context: Context): Boolean {
            return (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }

        private fun safeUpperAddress(device: BluetoothDevice?): String? {
            if (device == null) return null
            return try {
                device.address?.trim()?.uppercase(Locale.US)
            } catch (_: Exception) {
                null
            }
        }

        @SuppressLint("MissingPermission")
        private fun safeDeviceName(context: Context, device: BluetoothDevice?): String? {
            if ((device == null) || !hasBluetoothConnectPermission(context)) return null
            return try {
                device.name?.trim()?.takeIf { it.isNotEmpty() }
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }

        private fun tokenizeNormalizedName(rawName: String?): List<String> {
            if (rawName.isNullOrBlank()) return emptyList()
            val tokens = ArrayList<String>(4)
            val sb = StringBuilder(rawName.length)
            for (ch in rawName) {
                if (ch.isLetterOrDigit()) {
                    sb.append(ch)
                } else if (sb.isNotEmpty()) {
                    tokens.add(sb.toString().lowercase(Locale.ROOT))
                    sb.setLength(0)
                }
            }
            if (sb.isNotEmpty()) {
                tokens.add(sb.toString().lowercase(Locale.ROOT))
            }
            return tokens
        }

        private fun buildNormalizedNameProfile(rawName: String?): NormalizedNameProfile {
            val tokens = tokenizeNormalizedName(rawName)
            if (tokens.isEmpty()) return NormalizedNameProfile.EMPTY
            val normalized = tokens.joinToString(" ")
            val meaningful = LinkedHashSet<String>()
            val brands = LinkedHashSet<String>()
            val modelsWithDigits = ArrayList<String>(2)
            for (token in tokens) {
                if ((token.length >= 2) && (token !in GENERIC_NAME_STOPWORDS)) {
                    meaningful.add(token)
                    if (token.none { it.isDigit() }) {
                        brands.add(token)
                    }
                }
                if ((token.length >= 2) && token.any { it.isDigit() } && (token !in GENERIC_NAME_STOPWORDS)) {
                    modelsWithDigits.add(token)
                }
            }
            return NormalizedNameProfile(
                normalized = normalized,
                tokens = tokens,
                meaningfulTokens = meaningful,
                brandTokens = brands,
                modelTokensWithDigits = modelsWithDigits,
            )
        }

        private fun matchesNameProfile(
            target: NormalizedNameProfile,
            rawCandidateName: String?,
        ): Boolean {
            if (target.normalized.isEmpty() || rawCandidateName.isNullOrBlank()) return false
            val candidate = buildNormalizedNameProfile(rawCandidateName)
            if (candidate.normalized.isEmpty()) return false

            // a) Exact normalized match
            if (target.normalized == candidate.normalized) return true

            // b) Both length >= 4 and one contains the other (guarding against single generic stopwords)
            if ((target.normalized.length >= 4) &&
                (candidate.normalized.length >= 4) &&
                target.meaningfulTokens.isNotEmpty() &&
                candidate.meaningfulTokens.isNotEmpty() &&
                (candidate.normalized.contains(target.normalized) ||
                    target.normalized.contains(candidate.normalized))
            ) {
                return true
            }

            // c) At least 2 shared meaningful tokens
            var sharedMeaningfulCount = 0
            for (token in target.meaningfulTokens) {
                if (token in candidate.meaningfulTokens) {
                    sharedMeaningfulCount++
                    if (sharedMeaningfulCount >= 2) return true
                }
            }

            // d) Distinctive model token with digits alongside brand token
            val hasSharedBrand = target.brandTokens.any { it in candidate.brandTokens }
            if (hasSharedBrand &&
                target.modelTokensWithDigits.isNotEmpty() &&
                candidate.modelTokensWithDigits.isNotEmpty()
            ) {
                val modelMatches = target.modelTokensWithDigits.any { tModel ->
                    candidate.modelTokensWithDigits.any { cModel -> modelTokensMatch(tModel, cModel) }
                }
                if (modelMatches) return true
            }

            if (matchesCompoundBrandAndModel(
                    brands = target.brandTokens,
                    models = target.modelTokensWithDigits,
                    otherTokens = candidate.tokens,
                ) ||
                matchesCompoundBrandAndModel(
                    brands = candidate.brandTokens,
                    models = candidate.modelTokensWithDigits,
                    otherTokens = target.tokens,
                )
            ) {
                return true
            }

            return false
        }

        private fun modelTokensMatch(m1: String, m2: String): Boolean {
            if (m1 == m2) return true
            if ((m2.length > m1.length) && m2.startsWith(m1)) {
                if (m2.removePrefix(m1) in GENERIC_NAME_STOPWORDS) return true
            }
            if ((m1.length > m2.length) && m1.startsWith(m2)) {
                if (m1.removePrefix(m2) in GENERIC_NAME_STOPWORDS) return true
            }
            return false
        }

        private fun matchesCompoundBrandAndModel(
            brands: Set<String>,
            models: List<String>,
            otherTokens: List<String>,
        ): Boolean {
            if (brands.isEmpty() || models.isEmpty()) return false
            for (compound in otherTokens) {
                if ((compound.length < 4) || compound.none { it.isDigit() }) continue
                for (brand in brands) {
                    if ((compound.length > brand.length) && compound.startsWith(brand)) {
                        val remainder = compound.removePrefix(brand)
                        if (models.any { model -> modelTokensMatch(model, remainder) }) {
                            return true
                        }
                    }
                }
            }
            return false
        }

        internal fun isNearDualModeMac(macA: String?, macB: String?): Boolean {
            if (macA.isNullOrBlank() || macB.isNullOrBlank()) return false
            val a = macA.trim().uppercase(Locale.US)
            val b = macB.trim().uppercase(Locale.US)
            if ((a.length != 17) || (b.length != 17) || (a == b)) return false
            if (!MAC_ADDRESS_REGEX.matches(a) || !MAC_ADDRESS_REGEX.matches(b)) return false
            if (!a.regionMatches(0, b, 0, 15)) return false
            val lastA = a.substring(15, 17).toIntOrNull(16) ?: return false
            val lastB = b.substring(15, 17).toIntOrNull(16) ?: return false
            return abs(lastA - lastB) in 1..2
        }

        private fun parseMacBytes(normalizedMac: String?): ByteArray? {
            if (normalizedMac.isNullOrBlank() || (normalizedMac.length != 17)) return null
            if (!MAC_ADDRESS_REGEX.matches(normalizedMac)) return null
            val bytes = ByteArray(6)
            for (i in 0 until 6) {
                val offset = i * 3
                val value = normalizedMac.substring(offset, offset + 2).toIntOrNull(16)
                    ?: return null
                bytes[i] = value.toByte()
            }
            return bytes
        }

        private fun extractOuiPrefix(normalizedMac: String?): String {
            if (normalizedMac.isNullOrBlank() || (normalizedMac.length != 17)) return ""
            if (!MAC_ADDRESS_REGEX.matches(normalizedMac)) return ""
            return normalizedMac.substring(0, 9)
        }

        private fun hasEmbeddedTargetMac(
            scanRecord: ScanRecord?,
            forwardMac: ByteArray?,
            reversedMac: ByteArray?,
        ): Boolean {
            if ((scanRecord == null) || (forwardMac == null) || (reversedMac == null)) return false

            val mfgData = scanRecord.manufacturerSpecificData
            if ((mfgData != null) && !mfgData.isEmpty()) {
                for (i in 0 until mfgData.size) {
                    val payload = mfgData.valueAt(i)
                    if (containsSubArray(payload, forwardMac) ||
                        containsSubArray(payload, reversedMac)
                    ) {
                        return true
                    }
                }
            }

            val serviceData = scanRecord.serviceData
            if (!serviceData.isNullOrEmpty()) {
                for (payload in serviceData.values) {
                    if (containsSubArray(payload, forwardMac) ||
                        containsSubArray(payload, reversedMac)
                    ) {
                        return true
                    }
                }
            }

            val rawBytes = scanRecord.bytes
            return containsSubArray(rawBytes, forwardMac) ||
                containsSubArray(rawBytes, reversedMac)
        }

        private fun containsSubArray(haystack: ByteArray?, needle: ByteArray): Boolean {
            if ((haystack == null) || needle.isEmpty() || (haystack.size < needle.size)) {
                return false
            }
            val first = needle[0]
            val maxStart = haystack.size - needle.size
            outer@ for (i in 0..maxStart) {
                if (haystack[i] != first) continue
                for (j in 1 until needle.size) {
                    if (haystack[i + j] != needle[j]) continue@outer
                }
                return true
            }
            return false
        }

        private fun formatHexBytes(bytes: ByteArray?, maxBytes: Int = MAX_DIAG_HEX_BYTES): String {
            if ((bytes == null) || bytes.isEmpty()) return "empty"
            val limit = minOf(bytes.size, maxBytes)
            return buildString((limit * 2) + 2) {
                for (i in 0 until limit) {
                    append(String.format(Locale.US, "%02X", bytes[i].toInt() and 0xFF))
                }
                if (bytes.size > maxBytes) {
                    append("…")
                }
            }
        }

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH,
                ) == PackageManager.PERMISSION_GRANTED
            }
        }

        fun hasBluetoothScanPermission(context: Context): Boolean {
            return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) &&
                (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_SCAN,
                ) == PackageManager.PERMISSION_GRANTED)
        }
    }
}
