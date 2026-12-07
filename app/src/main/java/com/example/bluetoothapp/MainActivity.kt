package com.example.bluetoothapp

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
                val coroutineScope = rememberCoroutineScope()

                val refreshDevices = {
                    hasBluetoothPermission = hasBluetoothConnectPermission(context)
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
                    if (permissionsToRequest.isNotEmpty()) {
                        permissionLauncher.launch(permissionsToRequest.toTypedArray())
                    }
                }

                LaunchedEffect(Unit) {
                    refreshDevices()
                    requestMissingPermissions()
                }

                LeftCheckScreen(
                    pairedDevices = pairedDevices,
                    monitoredDevices = monitoredDevices,
                    hasBluetoothPermission = hasBluetoothPermission,
                    onRefreshClick = refreshDevices,
                    onRequestPermissionClick = requestMissingPermissions,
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
    }
}

private val DEVICE_TYPE_OPTIONS = listOf(
    "EARBUDS" to "Earbuds",
    "WATCH" to "Watch",
    "CAR" to "Car",
    "OTHER" to "Other",
)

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
) {
    val savedByMac = remember(monitoredDevices) {
        monitoredDevices.associateBy { it.macAddress }
    }
    val protectedCount = remember(monitoredDevices) {
        monitoredDevices.count { it.isMonitored }
    }
    var showLogsDialog by remember { mutableStateOf(false) }

    if (showLogsDialog) {
        DebugLogsDialog(onDismiss = { showLogsDialog = false })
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
            item {
                ProtectionSummaryCard(protectedCount = protectedCount)
            }

            if (!hasBluetoothPermission || pairedDevices.isEmpty()) {
                item {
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
                        selectedType = savedDevice?.deviceType ?: "EARBUDS",
                        onToggleMonitored = { isChecked ->
                            onToggleMonitored(device, savedDevice, isChecked)
                        },
                        onSelectDeviceType = { newType ->
                            onSelectDeviceType(device, savedDevice, newType)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtectionSummaryCard(
    protectedCount: Int,
    modifier: Modifier = Modifier,
) {
    val countLabel = if (protectedCount == 1) {
        "1 device protected"
    } else {
        "$protectedCount devices protected"
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = countLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Select paired Bluetooth devices to monitor for accidental disconnects.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PairedDeviceCard(
    device: PairedDeviceInfo,
    isMonitored: Boolean,
    selectedType: String,
    onToggleMonitored: (Boolean) -> Unit,
    onSelectDeviceType: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isMonitored) "Monitoring enabled" else "Not monitored",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isMonitored,
                    onCheckedChange = onToggleMonitored,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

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
                    )
                }
            }
        }
    }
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
                PairedDeviceInfo(macAddress = "AA:BB:CC:DD:EE:02", name = "Galaxy Watch"),
            ),
            monitoredDevices = listOf(
                MonitoredDevice(
                    macAddress = "AA:BB:CC:DD:EE:01",
                    deviceName = "Nothing Ear",
                    isMonitored = true,
                    deviceType = "EARBUDS",
                ),
            ),
            hasBluetoothPermission = true,
            onRefreshClick = {},
            onRequestPermissionClick = {},
            onToggleMonitored = { _, _, _ -> },
            onSelectDeviceType = { _, _, _ -> },
        )
    }
}
