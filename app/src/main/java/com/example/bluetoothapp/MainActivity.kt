package com.example.bluetoothapp

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.bluetoothapp.ui.theme.BluetoothAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BluetoothAppTheme {
                val context = LocalContext.current
                val dao = remember(context) {
                    AppDatabase.getInstance(context).monitoredDeviceDao()
                }
                val monitoredDevices by dao.observeAllDevices().collectAsState(initial = emptyList())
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
                val coroutineScope = rememberCoroutineScope()

                val refreshDevices = {
                    hasBluetoothPermission = hasBluetoothConnectPermission(context)
                    missingPermissions = buildMissingPermissions(context)
                    isIgnoringBatteryOpt = isIgnoringBatteryOptimizations(context)
                    pairedDevices = PairedDevicesHelper.getPairedDevices(context)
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

                val hasAllRequiredPermissions = hasBluetoothPermission && missingPermissions.isEmpty()

                LeftCheckScreen(
                    pairedDevices = pairedDevices,
                    monitoredDevices = monitoredDevices,
                    hasBluetoothPermission = hasBluetoothPermission,
                    hasAllRequiredPermissions = hasAllRequiredPermissions,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOpt,
                    onRefreshClick = refreshDevices,
                    onRequestPermissionClick = requestMissingPermissions,
                    onOpenBatterySettingsClick = { openBatteryOptimizationSettings(context) },
                    onToggleMonitored = { device, existing, isChecked ->
                        coroutineScope.launch {
                            dao.upsertDevice(
                                MonitoredDevice(
                                    macAddress = device.macAddress,
                                    deviceName = device.name,
                                    isMonitored = isChecked,
                                    deviceType = existing?.deviceType ?: DEFAULT_DEVICE_TYPE,
                                    customChecklist = existing?.customChecklist,
                                ),
                            )
                        }
                    },
                    onSelectDeviceType = { device, existing, newType ->
                        coroutineScope.launch {
                            dao.upsertDevice(
                                MonitoredDevice(
                                    macAddress = device.macAddress,
                                    deviceName = device.name,
                                    isMonitored = existing?.isMonitored ?: false,
                                    deviceType = newType,
                                    customChecklist = existing?.customChecklist,
                                ),
                            )
                        }
                    },
                    onSaveCustomChecklist = { device, existing, newChecklist ->
                        coroutineScope.launch {
                            dao.upsertDevice(
                                MonitoredDevice(
                                    macAddress = device.macAddress,
                                    deviceName = device.name,
                                    isMonitored = existing?.isMonitored ?: true,
                                    deviceType = existing?.deviceType ?: "CAR",
                                    customChecklist = newChecklist,
                                ),
                            )
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val DEFAULT_DEVICE_TYPE = "EARBUDS"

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

private const val DEFAULT_CAR_CHECKLIST =
    "Check wallet, bag, and phone charger before leaving your car."
private const val MAX_CAR_CHECKLIST_LENGTH = 200

private val DEVICE_TYPE_OPTIONS = listOf(
    "EARBUDS" to "Earbuds",
    "WATCH" to "Watch",
    "CAR" to "Car",
    "OTHER" to "Other",
)

private fun deviceTypeDisplayLabel(deviceType: String): String {
    return DEVICE_TYPE_OPTIONS.firstOrNull { it.first == deviceType }?.second ?: "Earbuds"
}

private fun policySummaryForType(deviceType: String): String {
    return when (deviceType) {
        "EARBUDS" -> "Silent check at 20 steps • Urgent alert at 100 steps"
        "WATCH" -> "Silent check at 25 steps • Urgent alert at 100 steps"
        "CAR" -> "Exit checklist alert at 10 steps after disconnect"
        "OTHER" -> "Silent check at 20 steps • Urgent alert at 100 steps"
        else -> "Silent check at 20 steps • Urgent alert at 100 steps"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeftCheckScreen(
    pairedDevices: List<PairedDeviceInfo>,
    monitoredDevices: List<MonitoredDevice>,
    hasBluetoothPermission: Boolean,
    onRefreshClick: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    onToggleMonitored: (PairedDeviceInfo, MonitoredDevice?, Boolean) -> Unit,
    onSelectDeviceType: (PairedDeviceInfo, MonitoredDevice?, String) -> Unit,
    modifier: Modifier = Modifier,
    hasAllRequiredPermissions: Boolean = hasBluetoothPermission,
    isIgnoringBatteryOptimizations: Boolean = true,
    onOpenBatterySettingsClick: () -> Unit = {},
    onSaveCustomChecklist: (PairedDeviceInfo, MonitoredDevice?, String?) -> Unit = { _, _, _ -> },
) {
    val activeSessions by MonitoringStateHolder.activeSessions.collectAsState()
    val savedByMac = remember(monitoredDevices) {
        monitoredDevices.associateBy { it.macAddress }
    }
    val protectedCount = remember(monitoredDevices) {
        monitoredDevices.count { it.isMonitored }
    }
    var batteryTipDismissed by rememberSaveable { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var editingChecklistDevice by remember { mutableStateOf<PairedDeviceInfo?>(null) }

    if (showLogsDialog) {
        DebugLogsDialog(onDismiss = { showLogsDialog = false })
    }

    val checklistTargetDevice = editingChecklistDevice
    if (checklistTargetDevice != null) {
        val existingSaved = savedByMac[checklistTargetDevice.macAddress]
        CarChecklistDialog(
            deviceName = checklistTargetDevice.name,
            initialChecklist = existingSaved?.customChecklist,
            onDismiss = { editingChecklistDevice = null },
            onSave = { normalizedChecklist ->
                onSaveCustomChecklist(checklistTargetDevice, existingSaved, normalizedChecklist)
                editingChecklistDevice = null
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = "LeftCheck") },
                actions = {
                    TextButton(onClick = { showLogsDialog = true }) {
                        Text(text = "Logs")
                    }
                    TextButton(onClick = onRefreshClick) {
                        Text(text = "Refresh")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero_status_card") {
                HeroStatusCard(
                    hasAllRequiredPermissions = hasAllRequiredPermissions,
                    activeSessions = activeSessions,
                    protectedCount = protectedCount,
                )
            }

            if (!hasAllRequiredPermissions) {
                item(key = "missing_permissions_card") {
                    MissingPermissionsGuidanceCard(
                        onGrantPermissionsClick = onRequestPermissionClick,
                    )
                }
            } else if (!isIgnoringBatteryOptimizations && !batteryTipDismissed) {
                item(key = "battery_optimization_tip_card") {
                    BatteryOptimizationTipCard(
                        onOpenBatterySettingsClick = onOpenBatterySettingsClick,
                        onDismissClick = { batteryTipDismissed = true },
                    )
                }
            }

            if (!hasBluetoothPermission || pairedDevices.isEmpty()) {
                item(key = "empty_devices_card") {
                    EmptyDevicesCard(
                        hasBluetoothPermission = hasBluetoothPermission,
                        onRequestPermissionClick = onRequestPermissionClick,
                        onRefreshClick = onRefreshClick,
                    )
                }
            } else {
                items(
                    items = pairedDevices,
                    key = { it.macAddress },
                ) { device ->
                    val savedDevice = savedByMac[device.macAddress]
                    PairedDeviceCard(
                        device = device,
                        isMonitored = savedDevice?.isMonitored ?: false,
                        isActivelyWatching = activeSessions.containsKey(device.macAddress),
                        selectedType = savedDevice?.deviceType ?: "EARBUDS",
                        customChecklist = savedDevice?.customChecklist,
                        onToggleMonitored = { isChecked ->
                            onToggleMonitored(device, savedDevice, isChecked)
                        },
                        onSelectDeviceType = { newType ->
                            onSelectDeviceType(device, savedDevice, newType)
                        },
                        onEditChecklistClick = {
                            editingChecklistDevice = device
                        },
                    )
                }
            }
        }
    }
}

private enum class HeroProtectionState {
    MISSING_PERMISSIONS,
    ACTIVE_WATCH,
    SHIELD_READY,
}

@Composable
private fun HeroStatusCard(
    hasAllRequiredPermissions: Boolean,
    activeSessions: Map<String, ActiveSessionUi>,
    protectedCount: Int,
    modifier: Modifier = Modifier,
) {
    val heroState = when {
        !hasAllRequiredPermissions -> HeroProtectionState.MISSING_PERMISSIONS
        activeSessions.isNotEmpty() -> HeroProtectionState.ACTIVE_WATCH
        else -> HeroProtectionState.SHIELD_READY
    }

    val targetContainerColor = when (heroState) {
        HeroProtectionState.MISSING_PERMISSIONS -> MaterialTheme.colorScheme.errorContainer
        HeroProtectionState.ACTIVE_WATCH -> MaterialTheme.colorScheme.secondaryContainer
        HeroProtectionState.SHIELD_READY -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val targetContentColor = when (heroState) {
        HeroProtectionState.MISSING_PERMISSIONS -> MaterialTheme.colorScheme.onErrorContainer
        HeroProtectionState.ACTIVE_WATCH -> MaterialTheme.colorScheme.onSecondaryContainer
        HeroProtectionState.SHIELD_READY -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = 350),
        label = "heroContainerColor",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(durationMillis = 350),
        label = "heroContentColor",
    )

    val titleText = when (heroState) {
        HeroProtectionState.MISSING_PERMISSIONS -> "Protection Incomplete"
        HeroProtectionState.ACTIVE_WATCH -> "Active Watch"
        HeroProtectionState.SHIELD_READY -> {
            val deviceWord = if (protectedCount == 1) "device" else "devices"
            "Shield Ready • $protectedCount $deviceWord armed"
        }
    }

    val subtitleText = when (heroState) {
        HeroProtectionState.MISSING_PERMISSIONS ->
            "Required permissions are missing for background disconnect monitoring."
        HeroProtectionState.ACTIVE_WATCH -> {
            val activeNames = activeSessions.values.joinToString(", ") { it.deviceName }
            "Monitoring $activeNames — counting steps after disconnect"
        }
        HeroProtectionState.SHIELD_READY -> {
            if (protectedCount > 0) {
                "Standing by for accidental Bluetooth disconnects."
            } else {
                "Enable monitoring on any paired Bluetooth device below to arm alerts."
            }
        }
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (heroState) {
                    HeroProtectionState.MISSING_PERMISSIONS -> {
                        ShieldStatusBadge(
                            accentColor = contentColor,
                            isWarning = true,
                        )
                    }
                    HeroProtectionState.ACTIVE_WATCH -> {
                        RadarPulseBadge(pulseColor = contentColor)
                    }
                    HeroProtectionState.SHIELD_READY -> {
                        ShieldStatusBadge(
                            accentColor = contentColor,
                            isWarning = false,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (heroState == HeroProtectionState.SHIELD_READY) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ) {
                    Text(
                        text = "Zero GPS • 100% Offline",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RadarPulseBadge(
    pulseColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "radarPulse")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radarWave",
    )
    Canvas(modifier = modifier.size(44.dp)) {
        val maxRadius = size.minDimension / 2f
        val secondWave = (progress + 0.5f) % 1f
        drawCircle(
            color = pulseColor.copy(alpha = (1f - progress) * 0.55f),
            radius = maxRadius * (0.25f + (0.75f * progress)),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = pulseColor.copy(alpha = (1f - secondWave) * 0.55f),
            radius = maxRadius * (0.25f + (0.75f * secondWave)),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = pulseColor,
            radius = maxRadius * 0.24f,
        )
    }
}

@Composable
private fun ShieldStatusBadge(
    accentColor: Color,
    isWarning: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(44.dp)) {
        val w = size.width
        val h = size.height
        val shieldPath = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.84f, h * 0.25f)
            lineTo(w * 0.84f, h * 0.53f)
            cubicTo(w * 0.84f, h * 0.73f, w * 0.69f, h * 0.85f, w * 0.50f, h * 0.91f)
            cubicTo(w * 0.31f, h * 0.85f, w * 0.16f, h * 0.73f, w * 0.16f, h * 0.53f)
            lineTo(w * 0.16f, h * 0.25f)
            close()
        }
        drawPath(
            path = shieldPath,
            color = accentColor,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        if (isWarning) {
            drawLine(
                color = accentColor,
                start = Offset(w * 0.50f, h * 0.34f),
                end = Offset(w * 0.50f, h * 0.56f),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = accentColor,
                radius = 1.8.dp.toPx(),
                center = Offset(w * 0.50f, h * 0.68f),
            )
        } else {
            val checkPath = Path().apply {
                moveTo(w * 0.34f, h * 0.52f)
                lineTo(w * 0.46f, h * 0.64f)
                lineTo(w * 0.68f, h * 0.40f)
            }
            drawPath(
                path = checkPath,
                color = accentColor,
                style = Stroke(
                    width = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
private fun MissingPermissionsGuidanceCard(
    onGrantPermissionsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = "Permissions Needed for Background Watch",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Allow Nearby Devices, Physical Activity (step counting), and Notifications so LeftCheck can detect disconnects and alert you offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(onClick = onGrantPermissionsClick) {
                Text(text = "Grant Permissions")
            }
        }
    }
}

@Composable
private fun BatteryOptimizationTipCard(
    onOpenBatterySettingsClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "Background Reliability Tip: Works in Optimize mode on most devices, though some phones may require Unrestricted battery access for instant disconnect detection.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp),
                )
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier
                        .size(36.dp)
                        .semantics { contentDescription = "Dismiss battery tip" },
                ) {
                    val iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val stroke = 1.8.dp.toPx()
                        drawLine(
                            color = iconColor,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = iconColor,
                            start = Offset(size.width, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenBatterySettingsClick) {
                Text(text = "Battery Settings")
            }
        }
    }
}

@Composable
private fun PairedDeviceCard(
    device: PairedDeviceInfo,
    isMonitored: Boolean,
    isActivelyWatching: Boolean,
    selectedType: String,
    customChecklist: String?,
    onToggleMonitored: (Boolean) -> Unit,
    onSelectDeviceType: (String) -> Unit,
    onEditChecklistClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeContainerColor by animateColorAsState(
        targetValue = when {
            isActivelyWatching -> MaterialTheme.colorScheme.secondaryContainer
            isMonitored -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        label = "deviceBadgeContainer",
    )
    val badgeIconTint by animateColorAsState(
        targetValue = when {
            isActivelyWatching -> MaterialTheme.colorScheme.onSecondaryContainer
            isMonitored -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "deviceBadgeTint",
    )

    val statusSubtitle = when {
        isActivelyWatching -> "Actively watching steps"
        isMonitored -> "Armed • ${deviceTypeDisplayLabel(selectedType)}"
        else -> "Off"
    }

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = badgeContainerColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        DeviceCategoryIcon(
                            deviceType = selectedType,
                            tint = badgeIconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isActivelyWatching) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ) {
                                Text(
                                    text = "WATCHING",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isActivelyWatching) FontWeight.Medium else FontWeight.Normal,
                        color = if (isActivelyWatching) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Switch(
                    checked = isMonitored,
                    onCheckedChange = onToggleMonitored,
                )
            }

            AnimatedVisibility(visible = isMonitored) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DEVICE_TYPE_OPTIONS.forEach { (typeKey, typeLabel) ->
                            FilterChip(
                                selected = selectedType == typeKey,
                                onClick = { onSelectDeviceType(typeKey) },
                                label = { Text(text = typeLabel) },
                                leadingIcon = {
                                    DeviceCategoryIcon(
                                        deviceType = typeKey,
                                        tint = LocalContentColor.current,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = policySummaryForType(selectedType),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (selectedType == "CAR") {
                        Spacer(modifier = Modifier.height(10.dp))
                        val activeChecklistText = customChecklist?.takeIf { it.isNotBlank() }
                            ?: DEFAULT_CAR_CHECKLIST

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Exit Checklist",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = activeChecklistText,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                TextButton(onClick = onEditChecklistClick) {
                                    Text(text = "Edit Checklist")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarChecklistDialog(
    deviceName: String,
    initialChecklist: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    var checklistInput by rememberSaveable(deviceName, initialChecklist) {
        mutableStateOf(
            initialChecklist?.takeIf { it.isNotBlank() } ?: DEFAULT_CAR_CHECKLIST,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Car Exit Checklist") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Shown 10 steps after disconnecting from $deviceName.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = checklistInput,
                    onValueChange = { updated ->
                        if (updated.length <= MAX_CAR_CHECKLIST_LENGTH) {
                            checklistInput = updated
                        }
                    },
                    label = { Text(text = "Checklist reminder") },
                    minLines = 3,
                    maxLines = 6,
                    supportingText = {
                        Text(text = "${checklistInput.length} / $MAX_CAR_CHECKLIST_LENGTH")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = checklistInput.trim()
                    val valueToPersist = trimmed.takeIf {
                        it.isNotBlank() && (it != DEFAULT_CAR_CHECKLIST)
                    }
                    onSave(valueToPersist)
                },
            ) {
                Text(text = "Save")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { checklistInput = DEFAULT_CAR_CHECKLIST },
                ) {
                    Text(text = "Reset Default")
                }
                TextButton(onClick = onDismiss) {
                    Text(text = "Cancel")
                }
            }
        },
    )
}

@Composable
private fun EmptyDevicesCard(
    hasBluetoothPermission: Boolean,
    onRequestPermissionClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = if (hasBluetoothPermission) {
                    "No paired Bluetooth devices found"
                } else {
                    "Bluetooth permission required"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (hasBluetoothPermission) {
                    "Pair your earbuds, watch, or car in Android Bluetooth settings, then tap Refresh."
                } else {
                    "Allow Nearby devices permission so LeftCheck can list your paired Bluetooth devices."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = if (hasBluetoothPermission) onRefreshClick else onRequestPermissionClick,
            ) {
                Text(
                    text = if (hasBluetoothPermission) "Refresh" else "Grant Permission",
                )
            }
        }
    }
}

@Composable
private fun DebugLogsDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var logText by remember { mutableStateOf(DebugLog.readAll(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Debug Logs") },
        text = {
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(scrollState),
            ) {
                Text(
                    text = logText,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Close")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("LeftCheck Debug Logs", logText)
                        clipboard.setPrimaryClip(clip)
                    },
                ) {
                    Text(text = "Copy")
                }
                TextButton(
                    onClick = {
                        DebugLog.clear(context)
                        logText = DebugLog.readAll(context)
                    },
                ) {
                    Text(text = "Clear")
                }
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
fun LeftCheckScreenPreview() {
    BluetoothAppTheme {
        LeftCheckScreen(
            pairedDevices = listOf(
                PairedDeviceInfo(macAddress = "AA:BB:CC:DD:EE:01", name = "Nothing Ear"),
                PairedDeviceInfo(macAddress = "AA:BB:CC:DD:EE:02", name = "Subaru Outback Audio"),
                PairedDeviceInfo(macAddress = "AA:BB:CC:DD:EE:03", name = "Galaxy Watch"),
            ),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear",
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
            isIgnoringBatteryOptimizations = false,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onOpenBatterySettingsClick = {},
            onToggleMonitored = { _, _, _ -> },
            onSelectDeviceType = { _, _, _ -> },
            onSaveCustomChecklist = { _, _, _ -> },
        )
    }
}
