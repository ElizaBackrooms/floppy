package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CompanionState
import com.example.hardware.BleHardwareState
import com.example.hardware.HardwareStatusSnapshot
import com.example.hardware.NfcHardwareState
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.HardwareMetricChip
import com.example.ui.components.StatusPill
import com.example.ui.navigation.DolphyRoutes
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HubScreen(
    isSignedIn: Boolean,
    companionState: CompanionState,
    hardwareStatus: HardwareStatusSnapshot,
    irCount: Int,
    nfcCount: Int,
    bleBookmarkCount: Int,
    companionToast: String?,
    onChirpCompanion: () -> Unit,
    onRefreshHardware: () -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onToggleDeveloperMode: (Boolean) -> Unit,
    onNavigate: (String) -> Unit
) {
    val devMode = companionState.developerMode
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8F1DF),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_floppy_cream_logo_1797059556599),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onRefreshHardware,
                            modifier = Modifier.testTag("hub_refresh_hardware_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh hardware status",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onToggleTheme(!companionState.darkTheme) },
                            modifier = Modifier.testTag("hub_theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (companionState.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.hub_toggle_theme),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Simple vs Developer Mode Switcher
            item {
                GlassPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !devMode,
                            onClick = { onToggleDeveloperMode(false) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("hub_mode_simple_button")
                        ) {
                            Text("Simple Mode")
                        }
                        SegmentedButton(
                            selected = devMode,
                            onClick = { onToggleDeveloperMode(true) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Code,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("hub_mode_dev_button")
                        ) {
                            Text("Dev Mode")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (devMode) {
                            "Dev Mode: Raw hex dumps, IR waveforms, GATT UUIDs, ports & USB descriptors."
                        } else {
                            "Simple Mode: Clean everyday remotes, tag saving, nearby scan & connection checks."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Dolphin Companion Hero Card
            item {
                DolphinCompanionHeroCard(
                    companionState = companionState,
                    toastMessage = companionToast,
                    onChirp = onChirpCompanion
                )
            }

            // Clean Online Transparency & Connection Audit Strip
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable { onNavigate(DolphyRoutes.ROUTE_AUDIT) }
                        .testTag("hub_privacy_audit_card"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSignedIn) {
                                    "Audited Online • Zero Hidden Links"
                                } else {
                                    "Local Mode Active • Zero Cloud Sync"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = if (isSignedIn) {
                                    "Cloud Vault synced under your Google account. Tap for Live Connection Log & Sign Out."
                                } else {
                                    "All local hardware tools ready without an account. Tap for Audit Log or Google Sign-In."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.hub_audit_action),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            // Protocol Deck 2x2 Quick Launch Grid
            item {
                Text(
                    text = if (devMode) stringResource(R.string.hub_quick_launch) else "Everyday Tools",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProtocolDeckTile(
                            title = if (devMode) "Online Hub" else "Cloud & Packs",
                            subtitle = if (devMode) "Packs & Cloud Sync" else "Backups & presets",
                            accent = MaterialTheme.colorScheme.tertiary,
                            icon = Icons.Filled.Waves,
                            onClick = { onNavigate(DolphyRoutes.ROUTE_ONLINE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deck_tile_online")
                        )
                        ProtocolDeckTile(
                            title = if (devMode) "Infrared" else "TV Remote",
                            subtitle = if (devMode) "$irCount signals" else "$irCount buttons ready",
                            accent = MaterialTheme.colorScheme.secondary,
                            icon = Icons.Filled.SettingsRemote,
                            onClick = { onNavigate(DolphyRoutes.ROUTE_INFRARED) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deck_tile_ir")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProtocolDeckTile(
                            title = if (devMode) "NFC, BLE & HID" else "Tags & Bluetooth",
                            subtitle = if (devMode) "$nfcCount tags • $bleBookmarkCount BLE" else "NFC, scan & remote",
                            accent = MaterialTheme.colorScheme.primary,
                            icon = Icons.Filled.Nfc,
                            onClick = { onNavigate(DolphyRoutes.ROUTE_RADIO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deck_tile_radio")
                        )
                        ProtocolDeckTile(
                            title = if (devMode) "LAN, Web & USB" else "Wi-Fi & USB",
                            subtitle = if (devMode) hardwareStatus.networkSnapshot.transportLabel else "Check connection",
                            accent = MaterialTheme.colorScheme.primary,
                            icon = Icons.Filled.Router,
                            onClick = { onNavigate(DolphyRoutes.ROUTE_NET_USB) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deck_tile_net_usb")
                        )
                    }
                }
            }

            // Live Hardware Readiness Matrix
            item {
                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (devMode) stringResource(R.string.hub_hardware_matrix) else "Phone Features",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (devMode) "LIVE PROBE" else "STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HardwareMetricChip(
                                icon = Icons.Filled.SettingsRemote,
                                label = if (devMode) "IR Emitter" else "IR Blaster",
                                value = if (hardwareStatus.irInfo.hasEmitter) "Ready" else "Not Present",
                                active = hardwareStatus.irInfo.hasEmitter,
                                modifier = Modifier.weight(1f)
                            )
                            HardwareMetricChip(
                                icon = Icons.Filled.Nfc,
                                label = if (devMode) "NFC Reader" else "NFC",
                                value = when (hardwareStatus.nfcState) {
                                    NfcHardwareState.ACTIVE -> "Ready"
                                    NfcHardwareState.DISABLED -> "Turned Off"
                                    NfcHardwareState.UNSUPPORTED -> "Not Present"
                                },
                                active = hardwareStatus.nfcState == NfcHardwareState.ACTIVE,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HardwareMetricChip(
                                icon = Icons.AutoMirrored.Filled.BluetoothSearching,
                                label = if (devMode) "Bluetooth LE" else "Bluetooth",
                                value = when (hardwareStatus.bleState) {
                                    BleHardwareState.READY -> "Ready"
                                    BleHardwareState.DISABLED -> "Turned Off"
                                    BleHardwareState.UNSUPPORTED -> "Not Present"
                                },
                                active = hardwareStatus.bleState == BleHardwareState.READY,
                                modifier = Modifier.weight(1f)
                            )
                            HardwareMetricChip(
                                icon = Icons.Filled.Usb,
                                label = if (devMode) "USB OTG" else "USB Devices",
                                value = if (hardwareStatus.usbHostSupported) {
                                    "${hardwareStatus.attachedUsbCount} connected"
                                } else "Unsupported",
                                active = hardwareStatus.usbHostSupported,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Activity Telemetry (shown in Dev Mode)
            if (devMode) {
                item {
                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (isSignedIn) "Activity Counters (Synced)" else "Activity Counters (Local)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CounterColumn("IR Sent", companionState.irTransmits)
                            CounterColumn("NFC Reads", companionState.nfcReads)
                            CounterColumn("BLE Scans", companionState.bleScans)
                            CounterColumn("Net Probes", companionState.lanProbes)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DolphinCompanionHeroCard(
    companionState: CompanionState,
    toastMessage: String?,
    onChirp: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onChirp)
            .testTag("dolphin_companion_card"),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color(0xFFFAF5EA),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_floppy_cream_banner_1797059556448),
                contentDescription = stringResource(R.string.cd_dolphin_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Soft warm cream scrim on the left for crisp espresso typography readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xF5FAF5EA),
                                Color(0xD9FAF5EA),
                                Color(0x10FAF5EA)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = "LVL ${companionState.level} • ${companionState.rankTitle.uppercase()}",
                        dotColor = Color(0xFF1E6B6B),
                        containerColor = Color(0xE6EDE2CE)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xE6FFFDF8),
                        border = BorderStroke(1.dp, Color(0xFFC5B194))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Waves,
                                contentDescription = null,
                                tint = Color(0xFFC85A17),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Tap to Chirp",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF231C16)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth(0.64f)) {
                    Text(
                        text = companionState.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFF231C16),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = toastMessage ?: companionState.moodQuote,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF635648),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(modifier = Modifier.fillMaxWidth(0.66f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "SONAR XP",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF635648)
                        )
                        Text(
                            text = "${companionState.xp % 100} / 100 XP",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1E6B6B)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { companionState.levelProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = Color(0xFF1E6B6B),
                        trackColor = Color(0xFFD6C4A8),
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtocolDeckTile(
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPanelCard(
        modifier = modifier,
        accentBorder = accent.copy(alpha = 0.4f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CounterColumn(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
