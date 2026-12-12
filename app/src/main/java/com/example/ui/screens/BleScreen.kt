package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.BleBookmarkEntity
import com.example.hardware.BleDeviceItem
import com.example.hardware.BleHardwareState
import com.example.hardware.GattInspectionState
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.RssiSignalMeter
import com.example.ui.components.SonarRadarIndicator
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

private enum class BleFilterTab(val label: String) {
    ALL("All"),
    NAMED("Named"),
    CONNECTABLE("Connectable"),
    BOOKMARKS("Bookmarks")
}

@Composable
fun BleScreen(
    developerMode: Boolean,
    bleHardwareState: BleHardwareState,
    isScanning: Boolean,
    devices: List<BleDeviceItem>,
    scanError: String?,
    gattState: GattInspectionState,
    bookmarks: List<BleBookmarkEntity>,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onInspectGatt: (BleDeviceItem) -> Unit,
    onCloseGatt: () -> Unit,
    onToggleBookmark: (BleDeviceItem, Boolean) -> Unit,
    onDeleteBookmark: (String) -> Unit
) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, requiredPermissions) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = requiredPermissions.all {
                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermission = result.values.all { it }
        if (hasPermission) {
            onStartScan()
        }
    }

    LaunchedEffect(developerMode, gattState.targetDevice) {
        if (!developerMode && gattState.targetDevice != null) {
            onCloseGatt()
        }
    }

    // If GATT Inspector sub-screen is active in Dev Mode, handle system Back and show GATT details
    if (developerMode && gattState.targetDevice != null) {
        BackHandler(onBack = onCloseGatt)
        BleGattInspectorView(
            gattState = gattState,
            onBack = onCloseGatt
        )
        return
    }

    var selectedFilter by remember { mutableStateOf(BleFilterTab.ALL) }
    val bookmarkSet = remember(bookmarks) { bookmarks.map { it.address }.toSet() }

    val filteredDevices = remember(devices, selectedFilter) {
        when (selectedFilter) {
            BleFilterTab.ALL -> devices
            BleFilterTab.NAMED -> devices.filter { it.name != "Unnamed Peripheral" }
            BleFilterTab.CONNECTABLE -> devices.filter { it.isConnectable }
            BleFilterTab.BOOKMARKS -> emptyList()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (developerMode) stringResource(R.string.ble_title) else "Nearby Bluetooth",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    StatusPill(
                        label = when {
                            isScanning -> "SCANNING"
                            bleHardwareState == BleHardwareState.READY -> "READY"
                            bleHardwareState == BleHardwareState.DISABLED -> "BT OFF"
                            else -> "NO BT HW"
                        },
                        dotColor = when {
                            isScanning -> MaterialTheme.colorScheme.primary
                            bleHardwareState == BleHardwareState.READY -> MaterialTheme.colorScheme.tertiary
                            bleHardwareState == BleHardwareState.DISABLED -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            // Scanner Control Header Card
            item {
                GlassPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SonarRadarIndicator(
                            active = isScanning,
                            color = MaterialTheme.colorScheme.tertiary,
                            icon = Icons.AutoMirrored.Filled.BluetoothSearching
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isScanning) {
                                    if (developerMode) "Listening for BLE advertisements..." else "Looking for nearby devices..."
                                } else {
                                    if (developerMode) "Passive BLE & GATT Inspector" else "Nearby Device Finder"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasPermission) {
                                    if (developerMode) {
                                        "${devices.size} peripherals discovered • Read-only inspection"
                                    } else {
                                        "${devices.size} Bluetooth devices found nearby"
                                    }
                                } else {
                                    "Allow Bluetooth scanning to find headphones, watches, and smart gadgets nearby."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (scanError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = scanError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!hasPermission) {
                            Button(
                                onClick = { permissionLauncher.launch(requiredPermissions) },
                                modifier = Modifier.testTag("ble_grant_permission_button")
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.ble_grant_permission))
                            }
                        } else if (isScanning) {
                            Button(
                                onClick = onStopScan,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("ble_stop_scan_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.ble_scan_stop))
                            }
                        } else {
                            Button(
                                onClick = onStartScan,
                                modifier = Modifier.testTag("ble_start_scan_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.ble_scan_start))
                            }
                        }
                    }
                }
            }

            // Filter Chips (horizontally scrollable so chips never clip on compact screens)
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(BleFilterTab.entries) { tab ->
                        val countLabel = when (tab) {
                            BleFilterTab.ALL -> "${tab.label} (${devices.size})"
                            BleFilterTab.BOOKMARKS -> "${tab.label} (${bookmarks.size})"
                            else -> tab.label
                        }
                        FilterChip(
                            selected = selectedFilter == tab,
                            onClick = { selectedFilter = tab },
                            label = { Text(countLabel, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("ble_filter_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            if (selectedFilter == BleFilterTab.BOOKMARKS) {
                if (bookmarks.isEmpty()) {
                    item {
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No bookmarked BLE peripherals",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Scan nearby devices and tap the bookmark icon to save peripherals to your local Room database.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(bookmarks, key = { it.address }) { bm ->
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (developerMode) "${bm.address}  •  ${bm.manufacturer}" else bm.manufacturer,
                                        fontFamily = if (developerMode) JetBrainsMonoFontFamily else null,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (developerMode && bm.servicesSummary.isNotBlank()) {
                                        Text(
                                            text = bm.servicesSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteBookmark(bm.address) }) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (filteredDevices.isEmpty()) {
                item {
                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (isScanning) "Searching nearby airspace..." else "Ready to scan nearby BLE beacons",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap Start Scan to discover Bluetooth Low Energy sensors, wearables, audio gear, and IoT beacons with SIG vendor lookup and live GATT service discovery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredDevices, key = { it.address }) { device ->
                    val isBookmarked = bookmarkSet.contains(device.address)
                    BleDeviceCard(
                        developerMode = developerMode,
                        device = device,
                        isBookmarked = isBookmarked,
                        onInspectGatt = { onInspectGatt(device) },
                        onToggleBookmark = { onToggleBookmark(device, isBookmarked) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BleDeviceCard(
    developerMode: Boolean,
    device: BleDeviceItem,
    isBookmarked: Boolean,
    onInspectGatt: () -> Unit,
    onToggleBookmark: () -> Unit
) {
    GlassPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_device_card_${device.address}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (developerMode) {
                    Text(
                        text = device.address,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            RssiSignalMeter(rssi = device.rssi)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = device.manufacturer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (developerMode && device.txPower != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Text(
                            text = "TX ${device.txPower} dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = stringResource(R.string.cd_bookmark),
                        tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (developerMode && device.isConnectable) {
                    OutlinedButton(
                        onClick = onInspectGatt,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(stringResource(R.string.ble_gatt_inspect), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (developerMode && device.serviceUuids.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Advertised: ${device.serviceUuids.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BleGattInspectorView(
    gattState: GattInspectionState,
    onBack: () -> Unit
) {
    val target = gattState.targetDevice ?: return
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("ble_gatt_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${target.address} • ${target.manufacturer}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.BluetoothConnected,
                        contentDescription = null,
                        tint = if (gattState.isConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (gattState.isConnecting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        }
                        Text(
                            text = gattState.status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            items(gattState.services, key = { it.uuid }) { svc ->
                GlassPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = svc.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = svc.uuid,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        svc.characteristics.forEach { ch ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = ch.uuid,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ch.properties.forEach { prop ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = prop,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
