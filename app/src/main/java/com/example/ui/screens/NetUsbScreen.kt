package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.LanProbeReport
import com.example.hardware.LocalNetworkSnapshot
import com.example.hardware.OnlineDiagnosticReport
import com.example.hardware.UsbPeripheralInfo
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun NetUsbScreen(
    developerMode: Boolean,
    networkSnapshot: LocalNetworkSnapshot,
    lanProbeReport: LanProbeReport?,
    isProbingLan: Boolean,
    onlinePresetTarget: String,
    onlineReport: OnlineDiagnosticReport?,
    isInspectingOnline: Boolean,
    usbHostSupported: Boolean,
    usbDevices: List<UsbPeripheralInfo>,
    onProbeLanHost: (String) -> Unit,
    onInspectOnlineHost: (String) -> Unit,
    onRefreshAll: () -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var targetIpInput by remember(networkSnapshot.gatewayAddress) {
        mutableStateOf(networkSnapshot.gatewayAddress)
    }
    var onlineHostInput by remember(onlinePresetTarget) {
        mutableStateOf(onlinePresetTarget)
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
                        text = if (developerMode) stringResource(R.string.net_title) else "Wi-Fi & USB",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedButton(
                        onClick = onRefreshAll,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("net_usb_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh")
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        icon = { Icon(Icons.Filled.Router, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("net_segment_lan")
                    ) {
                        Text(if (developerMode) "LAN" else "Wi-Fi")
                    }
                    SegmentedButton(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        icon = { Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("net_segment_online")
                    ) {
                        Text(if (developerMode) "Online Lab" else "Site Check")
                    }
                    SegmentedButton(
                        selected = selectedSection == 2,
                        onClick = { selectedSection = 2 },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        icon = { Icon(Icons.Filled.Usb, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("net_segment_usb")
                    ) {
                        Text("USB (${usbDevices.size})")
                    }
                }
            }

            when (selectedSection) {
                0 -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.net_lan_only_notice),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    item {
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (developerMode) "Active Network Interface" else "Your Connection",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    label = networkSnapshot.transportLabel.uppercase(),
                                    dotColor = if (networkSnapshot.isConnected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            if (developerMode) {
                                NetKeyValueRow("Interface", networkSnapshot.interfaceName)
                            }
                            NetKeyValueRow(
                                if (developerMode) "Local IPv4" else "Phone IP",
                                if (developerMode && networkSnapshot.subnetPrefix != null) "${networkSnapshot.ipv4Address}/${networkSnapshot.subnetPrefix}" else networkSnapshot.ipv4Address
                            )
                            NetKeyValueRow(if (developerMode) "Default Gateway" else "Router IP", networkSnapshot.gatewayAddress)
                            if (developerMode) {
                                NetKeyValueRow("Local IPv6", networkSnapshot.ipv6Address)
                                NetKeyValueRow("DNS Servers", networkSnapshot.dnsServers.joinToString(", ").ifEmpty { "None" })
                            }
                            if (networkSnapshot.downstreamKbps > 0) {
                                NetKeyValueRow(
                                    if (developerMode) "Link Capacity" else "Estimated Speed",
                                    "↓ ${networkSnapshot.downstreamKbps / 1000} Mbps  /  ↑ ${networkSnapshot.upstreamKbps / 1000} Mbps"
                                )
                            }
                        }
                    }

                    item {
                        GlassPanelCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = if (developerMode) "Private LAN Host Probe" else "Router Reachability Check",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (developerMode) {
                                    "Inspect reachability and standard service ports on your local router or home IoT device (RFC1918 private IPs only)."
                                } else {
                                    "Quickly test whether your home router or local device is responding on Wi-Fi."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = targetIpInput,
                                    onValueChange = { targetIpInput = it },
                                    label = { Text(if (developerMode) "Local IP (192.168.x.x / 10.x)" else "Router or Local IP") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("lan_probe_ip_input")
                                )
                                Button(
                                    onClick = { onProbeLanHost(targetIpInput) },
                                    enabled = !isProbingLan && targetIpInput.isNotBlank(),
                                    modifier = Modifier.testTag("lan_probe_run_button")
                                ) {
                                    if (isProbingLan) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (developerMode) "Probe" else "Test")
                                    }
                                }
                            }

                            if (lanProbeReport != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                if (lanProbeReport.blockedReason != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = lanProbeReport.blockedReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (developerMode) "Target ${lanProbeReport.targetIp}" else lanProbeReport.targetIp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        StatusPill(
                                            label = if (lanProbeReport.reachable) "ONLINE" else "NO RESPONSE",
                                            dotColor = if (lanProbeReport.reachable) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (developerMode) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            lanProbeReport.ports.forEach { port ->
                                                PortResultRow(port.port, port.serviceName, port.isOpen, port.latencyMs)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Online DNS, HTTPS/TLS & Port Diagnostics Lab
                    item {
                        GlassPanelCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = if (developerMode) "Transparent Online DNS & TLS Lab" else "Website Status & Security Check",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (developerMode) {
                                    "Resolve DNS records, inspect X.509 TLS certificates, check security headers, and probe standard web ports. Every request is logged in Privacy Audit."
                                } else {
                                    "Check if a website is online, how fast it responds, and whether its security certificate is valid."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = onlineHostInput,
                                    onValueChange = { onlineHostInput = it },
                                    label = { Text(if (developerMode) "Domain or Host (e.g. cloudflare.com)" else "Website (e.g. google.com)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("online_host_input")
                                )
                                Button(
                                    onClick = { onInspectOnlineHost(onlineHostInput) },
                                    enabled = !isInspectingOnline && onlineHostInput.isNotBlank(),
                                    modifier = Modifier.testTag("online_inspect_button")
                                ) {
                                    if (isInspectingOnline) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (developerMode) "Inspect" else "Check")
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val quickTargets = listOf("cloudflare.com", "google.com", "github.com", "1.1.1.1")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(quickTargets) { host ->
                                    FilterChip(
                                        selected = onlineHostInput.equals(host, ignoreCase = true),
                                        onClick = {
                                            onlineHostInput = host
                                            if (!isInspectingOnline) onInspectOnlineHost(host)
                                        },
                                        label = { Text(host, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    if (onlineReport != null) {
                        item {
                            if (onlineReport.errorMessage != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = onlineReport.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = onlineReport.host,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            StatusPill(
                                                label = if (developerMode) {
                                                    onlineReport.httpStatusCode?.let { "HTTP $it" } ?: "DNS OK"
                                                } else {
                                                    if (onlineReport.httpStatusCode != null) "ONLINE" else "REACHABLE"
                                                },
                                                dotColor = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        if (developerMode) {
                                            NetKeyValueRow("DNS Latency", "${onlineReport.dnsLatencyMs} ms")
                                            NetKeyValueRow("Resolved IPs", onlineReport.resolvedIps.take(3).joinToString(", "))
                                            onlineReport.httpLatencyMs?.let { NetKeyValueRow("HTTPS Latency", "$it ms") }
                                            onlineReport.tlsCipherSuite?.let { NetKeyValueRow("TLS Cipher", it.take(34)) }
                                            onlineReport.certExpires?.let { NetKeyValueRow("Cert Expires", it) }
                                            onlineReport.certIssuer?.let { NetKeyValueRow("Issuer", it.take(38)) }
                                        } else {
                                            val speedMs = onlineReport.httpLatencyMs ?: onlineReport.dnsLatencyMs
                                            NetKeyValueRow("Response Speed", "$speedMs ms")
                                            NetKeyValueRow("HTTPS Security", if (onlineReport.certExpires != null) "Verified" else "Standard")
                                            onlineReport.certExpires?.let { NetKeyValueRow("Certificate Valid Until", it) }
                                        }
                                    }

                                    if (developerMode && onlineReport.securityHeaders.isNotEmpty()) {
                                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "HTTP Security Headers",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            onlineReport.securityHeaders.forEach { (k, v) ->
                                                NetKeyValueRow(k, v.take(36))
                                            }
                                        }
                                    }

                                    if (developerMode) {
                                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "Web Service Port Reachability",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                onlineReport.portResults.forEach { port ->
                                                    PortResultRow(port.port, port.serviceName, port.isOpen, port.latencyMs)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item {
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.usb_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (usbHostSupported) {
                                            "USB Host Mode supported — inspects attached VID/PID & endpoints."
                                        } else {
                                            "USB Host API is not supported by this hardware."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (usbHostSupported) "HOST READY" else "UNSUPPORTED",
                                    dotColor = if (usbHostSupported) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (usbDevices.isEmpty()) {
                        item {
                            GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "No USB peripherals currently attached",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Connect a USB-C OTG serial adapter, SDR dongle, card reader, or flash drive, then tap Refresh to inspect its Vendor ID, Product ID, class, and endpoints.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(usbDevices, key = { it.deviceName }) { usb ->
                            GlassPanelCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            ) {
                                Text(
                                    text = usb.productName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = usb.manufacturerName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                NetKeyValueRow(if (developerMode) "USB Class" else "Device Type", usb.deviceClassLabel)
                                if (developerMode) {
                                    NetKeyValueRow("VID : PID", "${usb.vendorIdHex} : ${usb.productIdHex}")
                                    NetKeyValueRow("Bus Path", usb.deviceName)
                                    NetKeyValueRow("Topology", "${usb.interfaceCount} interfaces • ${usb.endpointCount} endpoints")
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
private fun PortResultRow(port: Int, service: String, isOpen: Boolean, latencyMs: Long) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TCP/$port  $service",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isOpen) "OPEN ($latencyMs ms)" else "CLOSED",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = if (isOpen) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NetKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
