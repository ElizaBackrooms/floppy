package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.BleBookmarkEntity
import com.example.data.local.NfcTagEntity
import com.example.hardware.BleDeviceItem
import com.example.hardware.BleHardwareState
import com.example.hardware.BleHidEngine
import com.example.hardware.GattInspectionState
import com.example.hardware.HidRemoteState
import com.example.hardware.NfcHardwareState
import com.example.hardware.ScannedNfcTag
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun RadioScreen(
    developerMode: Boolean,
    nfcHardwareState: NfcHardwareState,
    latestScannedTag: ScannedNfcTag?,
    nfcNotice: String?,
    savedNfcTags: List<NfcTagEntity>,
    onSaveScannedTag: (String, String, String) -> Unit,
    onDeleteNfcTag: (Long) -> Unit,
    bleHardwareState: BleHardwareState,
    bleIsScanning: Boolean,
    bleDevices: List<BleDeviceItem>,
    bleScanError: String?,
    bleGattState: GattInspectionState,
    bleBookmarks: List<BleBookmarkEntity>,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onInspectBleGatt: (BleDeviceItem) -> Unit,
    onCloseBleGatt: () -> Unit,
    onToggleBleBookmark: (BleDeviceItem, Boolean) -> Unit,
    onDeleteBleBookmark: (String) -> Unit,
    hidState: HidRemoteState,
    onRegisterHid: () -> Unit,
    onConnectHidHost: (String) -> Unit,
    onDisconnectHidHost: () -> Unit,
    onSendHidKey: (Byte, String) -> Unit,
    onSendHidMedia: (Byte, String) -> Unit
) {
    var selectedSegment by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                SegmentedButton(
                    selected = selectedSegment == 0,
                    onClick = { selectedSegment = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    icon = { Icon(Icons.Filled.Nfc, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("radio_segment_nfc")
                ) {
                    Text(if (developerMode) "NFC" else "Tags")
                }
                SegmentedButton(
                    selected = selectedSegment == 1,
                    onClick = { selectedSegment = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    icon = { Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("radio_segment_ble")
                ) {
                    Text(if (developerMode) "BLE" else "Nearby")
                }
                SegmentedButton(
                    selected = selectedSegment == 2,
                    onClick = { selectedSegment = 2 },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    icon = { Icon(Icons.Filled.Gamepad, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("radio_segment_hid")
                ) {
                    Text(if (developerMode) "BT HID" else "Remote")
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSegment) {
                0 -> NfcScreen(
                    developerMode = developerMode,
                    nfcHardwareState = nfcHardwareState,
                    latestScannedTag = latestScannedTag,
                    nfcNotice = nfcNotice,
                    savedTags = savedNfcTags,
                    onSaveScannedTag = onSaveScannedTag,
                    onDeleteTag = onDeleteNfcTag
                )
                1 -> BleScreen(
                    developerMode = developerMode,
                    bleHardwareState = bleHardwareState,
                    isScanning = bleIsScanning,
                    devices = bleDevices,
                    scanError = bleScanError,
                    gattState = bleGattState,
                    bookmarks = bleBookmarks,
                    onStartScan = onStartBleScan,
                    onStopScan = onStopBleScan,
                    onInspectGatt = onInspectBleGatt,
                    onCloseGatt = onCloseBleGatt,
                    onToggleBookmark = onToggleBleBookmark,
                    onDeleteBookmark = onDeleteBleBookmark
                )
                else -> BleHidRemotePanel(
                    developerMode = developerMode,
                    hidState = hidState,
                    onRegisterHid = onRegisterHid,
                    onConnectHost = onConnectHidHost,
                    onDisconnectHost = onDisconnectHidHost,
                    onSendKey = onSendHidKey,
                    onSendMedia = onSendHidMedia
                )
            }
        }
    }
}

@Composable
private fun BleHidRemotePanel(
    developerMode: Boolean,
    hidState: HidRemoteState,
    onRegisterHid: () -> Unit,
    onConnectHost: (String) -> Unit,
    onDisconnectHost: () -> Unit,
    onSendKey: (Byte, String) -> Unit,
    onSendMedia: (Byte, String) -> Unit
) {
    val context = LocalContext.current
    val btPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Manifest.permission.BLUETOOTH_CONNECT
    } else {
        null
    }
    var hasConnectPermission by remember {
        mutableStateOf(
            btPermission == null ||
                ContextCompat.checkSelfPermission(context, btPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, btPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasConnectPermission = btPermission == null ||
                    ContextCompat.checkSelfPermission(context, btPermission) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasConnectPermission = granted
        if (granted) onRegisterHid()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (developerMode) "Bluetooth HID Remote" else "Wireless Media Remote",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (developerMode) {
                                "Legitimate user-paired wireless media & presentation remote"
                            } else {
                                "Control volume, playback, and slides on your paired laptop or TV."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = when {
                            hidState.connectedHostName != null -> "CONNECTED"
                            hidState.isRegistered -> "PROFILE READY"
                            else -> "STANDBY"
                        },
                        dotColor = when {
                            hidState.connectedHostName != null -> MaterialTheme.colorScheme.tertiary
                            hidState.isRegistered -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.secondary
                        }
                    )
                }
            }

            item {
                GlassPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = hidState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!hasConnectPermission && btPermission != null) {
                            Button(
                                onClick = { permissionLauncher.launch(btPermission) },
                                modifier = Modifier.testTag("hid_grant_permission_button")
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Grant Bluetooth Connect")
                            }
                        } else if (!hidState.isRegistered) {
                            Button(
                                onClick = onRegisterHid,
                                enabled = hidState.isSupported,
                                modifier = Modifier.testTag("hid_register_button")
                            ) {
                                Icon(Icons.Filled.BluetoothConnected, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Enable HID Remote")
                            }
                        } else if (hidState.connectedHostName != null) {
                            Button(
                                onClick = onDisconnectHost,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("hid_disconnect_button")
                            ) {
                                Text("Disconnect ${hidState.connectedHostName}")
                            }
                        }
                    }
                }
            }

            // Media & Navigation Keypad
            item {
                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Media & Slide Controls",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HidControlButton("Prev", Icons.Filled.SkipPrevious, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_PREV, "Previous Track")
                        }
                        HidControlButton("Play/Pause", Icons.Filled.PlayArrow, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_PLAY_PAUSE, "Play/Pause")
                        }
                        HidControlButton("Next", Icons.Filled.SkipNext, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_NEXT, "Next Track")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HidControlButton("Vol -", Icons.AutoMirrored.Filled.VolumeDown, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_VOL_DOWN, "Volume Down")
                        }
                        HidControlButton("Mute", Icons.AutoMirrored.Filled.VolumeOff, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_MUTE, "Mute")
                        }
                        HidControlButton("Vol +", Icons.AutoMirrored.Filled.VolumeUp, Modifier.weight(1f)) {
                            onSendMedia(BleHidEngine.MEDIA_VOL_UP, "Volume Up")
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Presentation / TV D-Pad",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HidControlButton("Left", Icons.AutoMirrored.Filled.KeyboardArrowLeft, Modifier.weight(1f)) {
                            onSendKey(BleHidEngine.KEY_LEFT, "Left Arrow")
                        }
                        HidControlButton("Up", Icons.Filled.KeyboardArrowUp, Modifier.weight(1f)) {
                            onSendKey(BleHidEngine.KEY_UP, "Up Arrow")
                        }
                        HidControlButton("Down", Icons.Filled.KeyboardArrowDown, Modifier.weight(1f)) {
                            onSendKey(BleHidEngine.KEY_DOWN, "Down Arrow")
                        }
                        HidControlButton("Right", Icons.AutoMirrored.Filled.KeyboardArrowRight, Modifier.weight(1f)) {
                            onSendKey(BleHidEngine.KEY_RIGHT, "Right Arrow")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendKey(BleHidEngine.KEY_ESC, "Escape") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Esc") }
                        OutlinedButton(
                            onClick = { onSendKey(BleHidEngine.KEY_SPACE, "Space") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Space") }
                        Button(
                            onClick = { onSendKey(BleHidEngine.KEY_ENTER, "Enter") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Enter") }
                    }
                }
            }

            // Paired Bluetooth Hosts List
            item {
                Text(
                    text = "Paired Bluetooth Hosts (${hidState.bondedHosts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (hidState.bondedHosts.isEmpty()) {
                item {
                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No paired devices found",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pair your PC, Mac, or smart TV in Android Bluetooth Settings first. Floppy only connects to hosts you explicitly pair and tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(hidState.bondedHosts, key = { it.address }) { host ->
                    val isCurrent = hidState.connectedHostAddress == host.address
                    GlassPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = if (isCurrent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = host.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (developerMode) {
                                    Text(
                                        text = host.address,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (isCurrent) {
                                StatusPill(label = "ACTIVE", dotColor = MaterialTheme.colorScheme.tertiary)
                            } else {
                                OutlinedButton(onClick = { onConnectHost(host.address) }) {
                                    Text("Connect")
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
private fun HidControlButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
