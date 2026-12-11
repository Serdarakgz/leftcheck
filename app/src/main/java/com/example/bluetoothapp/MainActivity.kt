package com.example.bluetoothapp

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.bluetoothapp.ui.AddDeviceTab
import com.example.bluetoothapp.ui.BrandHeader
import com.example.bluetoothapp.ui.CarChecklistDialog
import com.example.bluetoothapp.ui.ComicRayBackground
import com.example.bluetoothapp.ui.DebugLogsDialog
import com.example.bluetoothapp.ui.FloatingNavIsland
import com.example.bluetoothapp.ui.HomeTab
import com.example.bluetoothapp.ui.HowItWorksTab
import com.example.bluetoothapp.ui.LeftCheckTab
import com.example.bluetoothapp.ui.RadarTab
import com.example.bluetoothapp.ui.theme.BluetoothAppTheme
import java.util.Locale
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            BluetoothAppTheme {
                val context = LocalContext.current
                val dao = remember(context) {
                    AppDatabase.getInstance(context).monitoredDeviceDao()
                }
                val monitoredDevices by dao.observeAllDevices().collectAsState(initial = emptyList())
                val activeSessions by MonitoringStateHolder.activeSessions.collectAsState()

                var pairedDevices by remember { mutableStateOf<List<PairedDeviceInfo>>(emptyList()) }
                var hasBluetoothPermission by remember {
                    mutableStateOf(hasBluetoothConnectPermission(context))
                }
                var missingPermissions by remember {
                    mutableStateOf(buildMissingPermissions(context))
                }
                var isIgnoringBatteryOpt by remember {
                    mutableStateOf(isIgnoringBatteryOptimizations(context))
                }
                val alertLevels = remember {
                    mutableStateMapOf<String, Int>().apply {
                        putAll(DeviceAlertProfileStore.getAllLevels(context))
                    }
                }
                val coroutineScope = rememberCoroutineScope()

                val refreshDevices = {
                    hasBluetoothPermission = hasBluetoothConnectPermission(context)
                    missingPermissions = buildMissingPermissions(context)
                    isIgnoringBatteryOpt = isIgnoringBatteryOptimizations(context)
                    pairedDevices = PairedDevicesHelper.getPairedDevices(context)
                    alertLevels.clear()
                    alertLevels.putAll(DeviceAlertProfileStore.getAllLevels(context))
                    ActivityTransitionManager.registerTransitions(context)
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    Log.d(TAG, "Permission results: $results")
                    refreshDevices()
                }

                val requestMissingPermissions = {
                    val permissionsToRequest = buildMissingPermissions(context)
                    missingPermissions = permissionsToRequest
                    if (permissionsToRequest.isNotEmpty()) {
                        permissionLauncher.launch(permissionsToRequest.toTypedArray())
                    }
                }

                DisposableEffect(this@MainActivity) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            hasBluetoothPermission = hasBluetoothConnectPermission(context)
                            missingPermissions = buildMissingPermissions(context)
                            isIgnoringBatteryOpt = isIgnoringBatteryOptimizations(context)
                            pairedDevices = PairedDevicesHelper.getPairedDevices(context)
                            alertLevels.clear()
                            alertLevels.putAll(DeviceAlertProfileStore.getAllLevels(context))
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose {
                        lifecycle.removeObserver(observer)
                    }
                }

                LaunchedEffect(Unit) {
                    refreshDevices()
                    requestMissingPermissions()
                }

                LaunchedEffect(activeSessions.keys) {
                    pairedDevices = PairedDevicesHelper.getPairedDevices(context)
                }

                val hasAllRequiredPermissions = hasBluetoothPermission && missingPermissions.isEmpty()

                LeftCheckScreen(
                    pairedDevices = pairedDevices,
                    monitoredDevices = monitoredDevices,
                    activeSessions = activeSessions,
                    alertLevels = alertLevels,
                    hasBluetoothPermission = hasBluetoothPermission,
                    hasAllRequiredPermissions = hasAllRequiredPermissions,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOpt,
                    onRefreshClick = refreshDevices,
                    onRequestPermissionClick = requestMissingPermissions,
                    onOpenBatterySettingsClick = { openBatteryOptimizationSettings(context) },
                    onAlertLevelChange = { mac, level ->
                        val clamped = level.coerceIn(
                            DeviceAlertProfileStore.LEVEL_STANDARD,
                            DeviceAlertProfileStore.LEVEL_STRICT,
                        )
                        val normalizedMac = mac.trim().uppercase(Locale.US)
                        DeviceAlertProfileStore.setLevel(context, normalizedMac, clamped)
                        alertLevels[normalizedMac] = clamped
                        NotificationHelper.triggerHardwarePulseVibration(
                            context = context,
                            pulseCount = clamped,
                            ignoreSilentMode = true,
                        )
                    },
                    onUpsertDevice = { updatedDevice ->
                        if (!updatedDevice.isMonitored) {
                            StepMonitorService.cancelDeviceWatch(
                                this@MainActivity,
                                updatedDevice.macAddress,
                            )
                        }
                        coroutineScope.launch {
                            dao.upsertDevice(updatedDevice)
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val TAG = "MainActivity"

        private fun hasBluetoothConnectPermission(context: Context): Boolean {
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

        private fun buildMissingPermissions(context: Context): List<String> {
            return buildList {
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) &&
                    (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_CONNECT,
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
                    (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) &&
                    (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACTIVITY_RECOGNITION,
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
            }
        }

        private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            val powerManager = context.getSystemService(POWER_SERVICE) as? PowerManager
            return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        }

        private fun openBatteryOptimizationSettings(context: Context) {
            try {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open battery optimization settings", e)
            }
        }
    }
}

private data class ChecklistEditTarget(
    val macAddress: String,
    val displayName: String,
)

@Composable
fun LeftCheckScreen(
    pairedDevices: List<PairedDeviceInfo>,
    monitoredDevices: List<MonitoredDevice>,
    hasBluetoothPermission: Boolean,
    onRefreshClick: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    onUpsertDevice: (MonitoredDevice) -> Unit,
    modifier: Modifier = Modifier,
    activeSessions: Map<String, ActiveSessionUi> = emptyMap(),
    alertLevels: Map<String, Int> = emptyMap(),
    onAlertLevelChange: (String, Int) -> Unit = { _, _ -> },
    hasAllRequiredPermissions: Boolean = hasBluetoothPermission,
    isIgnoringBatteryOptimizations: Boolean = true,
    onOpenBatterySettingsClick: () -> Unit = {},
    initialTab: LeftCheckTab = LeftCheckTab.HOME,
    initialShowAddDevice: Boolean = false,
) {
    val armedCount = remember(monitoredDevices) {
        monitoredDevices.count { it.isMonitored }
    }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var showAddDeviceScreen by rememberSaveable { mutableStateOf(initialShowAddDevice) }
    var batteryTipDismissed by rememberSaveable { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var editingChecklistTarget by remember { mutableStateOf<ChecklistEditTarget?>(null) }

    BackHandler(enabled = showAddDeviceScreen) {
        showAddDeviceScreen = false
    }

    if (showLogsDialog) {
        DebugLogsDialog(onDismiss = { showLogsDialog = false })
    }

    val currentEditTarget = editingChecklistTarget
    if (currentEditTarget != null) {
        val currentSaved = monitoredDevices.firstOrNull {
            it.macAddress == currentEditTarget.macAddress
        }
        CarChecklistDialog(
            deviceName = currentEditTarget.displayName,
            initialChecklist = currentSaved?.customChecklist,
            onDismiss = { editingChecklistTarget = null },
            onSave = { normalizedChecklist ->
                onUpsertDevice(
                    MonitoredDevice(
                        macAddress = currentEditTarget.macAddress,
                        deviceName = currentSaved?.deviceName ?: currentEditTarget.displayName,
                        isMonitored = currentSaved?.isMonitored ?: true,
                        deviceType = currentSaved?.deviceType ?: "CAR",
                        customChecklist = normalizedChecklist,
                    ),
                )
                editingChecklistTarget = null
            },
        )
    }

    val safeBarInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    ComicRayBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ComposeColor.Transparent,
            contentWindowInsets = safeBarInsets,
            topBar = {
                BrandHeader()
            },
            bottomBar = {
                if (!showAddDeviceScreen) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FloatingNavIsland(
                            selectedTab = selectedTab,
                            armedCount = armedCount,
                            onSelectTab = { nextTab ->
                                if (nextTab == LeftCheckTab.RADAR) {
                                    onRefreshClick()
                                }
                                selectedTab = nextTab
                            },
                        )
                    }
                }
            },
        ) { innerPadding ->
            val layoutDirection = LocalLayoutDirection.current
            val screenContentPadding = PaddingValues(
                start = 16.dp + innerPadding.calculateStartPadding(layoutDirection),
                top = 12.dp,
                end = 16.dp + innerPadding.calculateEndPadding(layoutDirection),
                bottom = (if (showAddDeviceScreen) 24.dp else 16.dp) +
                    innerPadding.calculateBottomPadding(),
            )
            val bodyModifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .consumeWindowInsets(
                    PaddingValues(top = innerPadding.calculateTopPadding()),
                )
                .clipToBounds()

            if (showAddDeviceScreen) {
                AddDeviceTab(
                    pairedDevices = pairedDevices,
                    monitoredDevices = monitoredDevices,
                    hasBluetoothPermission = hasBluetoothPermission,
                    onRefreshClick = onRefreshClick,
                    onRequestPermissionClick = onRequestPermissionClick,
                    onBackClick = { showAddDeviceScreen = false },
                    onToggleDeviceArmed = { device, existing, shouldArm, resolvedCategory ->
                        onUpsertDevice(
                            MonitoredDevice(
                                macAddress = device.macAddress,
                                deviceName = device.name,
                                isMonitored = shouldArm,
                                deviceType = existing?.deviceType ?: resolvedCategory,
                                customChecklist = existing?.customChecklist,
                            ),
                        )
                    },
                    modifier = bodyModifier,
                    contentPadding = screenContentPadding,
                )
            } else {
                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(durationMillis = 200),
                    label = "tabCrossfade",
                    modifier = bodyModifier,
                ) { tab ->
                    when (tab) {
                        LeftCheckTab.HOME -> {
                            HomeTab(
                                pairedDevices = pairedDevices,
                                monitoredDevices = monitoredDevices,
                                activeSessions = activeSessions,
                                alertLevels = alertLevels,
                                onAlertLevelChange = onAlertLevelChange,
                                hasAllRequiredPermissions = hasAllRequiredPermissions,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                batteryTipDismissed = batteryTipDismissed,
                                onDismissBatteryTip = { batteryTipDismissed = true },
                                onRequestPermissionClick = onRequestPermissionClick,
                                onOpenBatterySettingsClick = onOpenBatterySettingsClick,
                                onNavigateToAddDevice = {
                                    onRefreshClick()
                                    showAddDeviceScreen = true
                                },
                                onDisarmDevice = { monitored ->
                                    onUpsertDevice(monitored.copy(isMonitored = false))
                                },
                                onSelectCategory = { monitored, newCategory ->
                                    onUpsertDevice(monitored.copy(deviceType = newCategory))
                                },
                                onEditCarChecklist = { monitored, displayName ->
                                    editingChecklistTarget = ChecklistEditTarget(
                                        macAddress = monitored.macAddress,
                                        displayName = displayName,
                                    )
                                },
                                onOpenLogsClick = { showLogsDialog = true },
                                onRefreshClick = onRefreshClick,
                                contentPadding = screenContentPadding,
                            )
                        }

                        LeftCheckTab.RADAR -> {
                            RadarTab(
                                pairedDevices = pairedDevices,
                                monitoredDevices = monitoredDevices,
                                hasBluetoothPermission = hasBluetoothPermission,
                                onRefreshClick = onRefreshClick,
                                onRequestPermissionClick = onRequestPermissionClick,
                                contentPadding = screenContentPadding,
                            )
                        }

                        LeftCheckTab.HOW_IT_WORKS -> {
                            HowItWorksTab(
                                contentPadding = screenContentPadding,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "Comic Gadget Home (360dp)")
@Composable
fun LeftCheckComicHomePreview() {
    BluetoothAppTheme {
        LeftCheckScreen(
            pairedDevices = listOf(
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    name = "Nothing Ear (a)",
                    isConnected = true,
                ),
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    name = "Subaru Outback Audio",
                    isConnected = false,
                ),
            ),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear (a)",
                    isMonitored = true,
                    deviceType = "EARBUDS",
                ),
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    deviceName = "Subaru Outback Audio",
                    isMonitored = true,
                    deviceType = "CAR",
                ),
            ),
            alertLevels = mapOf(
                "AA:BB:CC:DD:EE:01" to 2,
                "AA:BB:CC:DD:EE:02" to 3,
            ),
            hasBluetoothPermission = true,
            hasAllRequiredPermissions = true,
            isIgnoringBatteryOptimizations = true,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onUpsertDevice = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "Comic Gadget Radar (360dp)")
@Composable
fun LeftCheckComicRadarPreview() {
    BluetoothAppTheme {
        LeftCheckScreen(
            pairedDevices = listOf(
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    name = "Nothing Ear (a)",
                    isConnected = true,
                ),
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:03",
                    name = "Galaxy Watch 7",
                    isConnected = false,
                ),
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    name = "Subaru Outback Audio",
                    isConnected = true,
                ),
            ),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear (a)",
                    isMonitored = true,
                    deviceType = "EARBUDS",
                ),
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    deviceName = "Subaru Outback Audio",
                    isMonitored = true,
                    deviceType = "CAR",
                ),
            ),
            hasBluetoothPermission = true,
            hasAllRequiredPermissions = true,
            isIgnoringBatteryOptimizations = true,
            initialTab = LeftCheckTab.RADAR,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onUpsertDevice = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "Comic Gadget Add Device (360dp)")
@Composable
fun LeftCheckComicAddDevicePreview() {
    BluetoothAppTheme {
        LeftCheckScreen(
            pairedDevices = listOf(
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    name = "Nothing Ear (a)",
                    isConnected = true,
                ),
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:03",
                    name = "Galaxy Watch 7",
                    isConnected = true,
                ),
                PairedDeviceInfo(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    name = "Subaru Outback Audio",
                    isConnected = false,
                ),
            ),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear (a)",
                    isMonitored = true,
                    deviceType = "EARBUDS",
                ),
            ),
            hasBluetoothPermission = true,
            hasAllRequiredPermissions = true,
            isIgnoringBatteryOptimizations = true,
            initialShowAddDevice = true,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onUpsertDevice = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "Comic Gadget How It Works (360dp)")
@Composable
fun LeftCheckComicHowItWorksPreview() {
    BluetoothAppTheme {
        LeftCheckScreen(
            pairedDevices = emptyList(),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear (a)",
                    isMonitored = true,
                    deviceType = "EARBUDS",
                ),
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:02",
                    deviceName = "Subaru Outback Audio",
                    isMonitored = true,
                    deviceType = "CAR",
                ),
            ),
            hasBluetoothPermission = true,
            hasAllRequiredPermissions = true,
            isIgnoringBatteryOptimizations = true,
            initialTab = LeftCheckTab.HOW_IT_WORKS,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onUpsertDevice = {},
        )
    }
}
