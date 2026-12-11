package com.example.bluetoothapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.MonitoredDevice
import com.example.bluetoothapp.PairedDeviceInfo
import com.example.bluetoothapp.R
import com.example.bluetoothapp.ui.theme.ComicElevatedSlate
import com.example.bluetoothapp.ui.theme.ComicEmerald
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInnerBevel
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicEmerald
import com.example.bluetoothapp.ui.theme.OnComicGold

@Composable
fun AddDeviceTab(
    pairedDevices: List<PairedDeviceInfo>,
    monitoredDevices: List<MonitoredDevice>,
    hasBluetoothPermission: Boolean,
    onRefreshClick: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    onToggleDeviceArmed: (PairedDeviceInfo, MonitoredDevice?, Boolean, String) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = if (onBackClick != null) 32.dp else 110.dp,
    ),
) {
    val savedByMac = remember(monitoredDevices) {
        monitoredDevices.associateBy { it.macAddress }
    }
    val connectedDevices = remember(pairedDevices) {
        pairedDevices.filter { it.isConnected }
    }
    val previouslyPairedDevices = remember(pairedDevices) {
        pairedDevices.filter { !it.isConnected }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "add_tab_header") {
            val backToHomeCd = stringResource(R.string.cd_back_to_home)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBackClick != null) {
                    ComicActionButton(
                        onClick = onBackClick,
                        containerColor = ComicElevatedSlate,
                        contentColor = ComicPaperWhite,
                        cornerRadius = 12.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                        modifier = Modifier.semantics {
                            contentDescription = backToHomeCd
                        },
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_action_back),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.add_device_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.add_device_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ComicSteelBlueGray,
                    )
                }
            }
        }

        if (!hasBluetoothPermission) {
            item(key = "bluetooth_permission_prompt") {
                RosterEmptyOrPermissionComicCard(
                    title = stringResource(R.string.nearby_permission_needed_title),
                    subtitle = stringResource(R.string.add_device_permission_subtitle),
                    actionLabel = stringResource(R.string.action_grant_permissions),
                    onActionClick = onRequestPermissionClick,
                )
            }
        } else if (pairedDevices.isEmpty()) {
            item(key = "no_paired_devices_card") {
                RosterEmptyOrPermissionComicCard(
                    title = stringResource(R.string.add_device_empty_title),
                    subtitle = stringResource(R.string.add_device_empty_subtitle),
                    actionLabel = stringResource(R.string.action_refresh),
                    onActionClick = onRefreshClick,
                )
            }
        } else {
            // Section 1: CONNECTED NOW
            item(key = "section_connected_now") {
                ComicRosterSectionHeader(
                    title = stringResource(R.string.section_connected_now),
                    count = connectedDevices.size,
                    isLiveConnectedSection = true,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (connectedDevices.isEmpty()) {
                item(key = "connected_now_empty_hint") {
                    ComicPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        innerBorderColor = ComicInnerBevel,
                    ) {
                        Text(
                            text = stringResource(R.string.add_device_no_connected_now),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicSteelBlueGray,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            } else {
                items(
                    items = connectedDevices,
                    key = { "connected_${it.macAddress}" },
                ) { device ->
                    val saved = savedByMac[device.macAddress]
                    val resolvedCategory = saved?.deviceType ?: inferGearCategory(device.name)
                    val isProtected = saved?.isMonitored == true

                    ComicRosterDeviceCard(
                        device = device,
                        categoryType = resolvedCategory,
                        isProtected = isProtected,
                        onToggleProtected = {
                            onToggleDeviceArmed(device, saved, !isProtected, resolvedCategory)
                        },
                    )
                }
            }

            // Section 2: PREVIOUSLY PAIRED
            item(key = "section_previously_paired") {
                ComicRosterSectionHeader(
                    title = stringResource(R.string.section_previously_paired),
                    count = previouslyPairedDevices.size,
                    isLiveConnectedSection = false,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            if (previouslyPairedDevices.isEmpty()) {
                item(key = "previously_paired_empty_hint") {
                    ComicPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        innerBorderColor = ComicInnerBevel,
                    ) {
                        Text(
                            text = stringResource(R.string.add_device_all_connected),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicSteelBlueGray,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            } else {
                items(
                    items = previouslyPairedDevices,
                    key = { "paired_${it.macAddress}" },
                ) { device ->
                    val saved = savedByMac[device.macAddress]
                    val resolvedCategory = saved?.deviceType ?: inferGearCategory(device.name)
                    val isProtected = saved?.isMonitored == true

                    ComicRosterDeviceCard(
                        device = device,
                        categoryType = resolvedCategory,
                        isProtected = isProtected,
                        onToggleProtected = {
                            onToggleDeviceArmed(device, saved, !isProtected, resolvedCategory)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicRosterSectionHeader(
    title: String,
    count: Int,
    isLiveConnectedSection: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isLiveConnectedSection) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(color = ComicEmerald, shape = CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isLiveConnectedSection) ComicPaperWhite else ComicSteelBlueGray,
            )
        }

        ComicBadgePill(
            text = count.toString(),
            containerColor = if (isLiveConnectedSection && count > 0) {
                ComicEmerald
            } else {
                ComicElevatedSlate
            },
            contentColor = if (isLiveConnectedSection && count > 0) {
                OnComicEmerald
            } else {
                ComicGold
            },
        )
    }
}

@Composable
private fun ComicRosterDeviceCard(
    device: PairedDeviceInfo,
    categoryType: String,
    isProtected: Boolean,
    onToggleProtected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComicGearIconBadge(
                deviceType = categoryType,
                isHighlightedGold = isProtected,
            )

            Spacer(modifier = Modifier.width(13.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (device.isConnected) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(color = ComicEmerald, shape = CircleShape),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.roster_status_connected),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.roster_status_previously_paired),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicSteelBlueGray,
                        )
                    }
                }
            }

            if (isProtected) {
                ComicActionButton(
                    onClick = onToggleProtected,
                    containerColor = ComicEmerald,
                    contentColor = OnComicEmerald,
                    cornerRadius = 50.dp,
                    shadowOffset = 3.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.roster_button_protected),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_check),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else {
                ComicActionButton(
                    onClick = onToggleProtected,
                    containerColor = ComicGold,
                    contentColor = OnComicGold,
                    cornerRadius = 50.dp,
                    shadowOffset = 3.dp,
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.roster_button_add),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun RosterEmptyOrPermissionComicCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
            )
            Spacer(modifier = Modifier.height(14.dp))
            ComicActionButton(
                onClick = onActionClick,
                containerColor = ComicGold,
                contentColor = OnComicGold,
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}
