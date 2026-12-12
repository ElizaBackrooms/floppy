package com.example.hardware

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class LocalNetworkSnapshot(
    val transportLabel: String,
    val interfaceName: String,
    val ipv4Address: String,
    val subnetPrefix: Int?,
    val gatewayAddress: String,
    val ipv6Address: String,
    val dnsServers: List<String>,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val isConnected: Boolean
)

data class PortProbeResult(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean,
    val latencyMs: Long
)

data class LanProbeReport(
    val targetIp: String,
    val reachable: Boolean,
    val icmpLatencyMs: Long?,
    val ports: List<PortProbeResult>,
    val blockedReason: String? = null
)

data class UsbPeripheralInfo(
    val deviceName: String,
    val productName: String,
    val manufacturerName: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val deviceClassLabel: String,
    val interfaceCount: Int,
    val endpointCount: Int
)

/**
 * Strictly local LAN network inspector and USB OTG peripheral analyzer.
 * Hard-blocks all public/external IPs so the app can NEVER connect remotely.
 */
class NetworkUsbEngine(private val context: Context) {

    fun inspectLocalNetwork(): LocalNetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val linkProps = cm?.getLinkProperties(activeNetwork)

        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Local Link"
        }

        val linkAddresses = linkProps?.linkAddresses.orEmpty()
        val ipv4Link = linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
        val ipv6Link = linkAddresses.firstOrNull { it.address is Inet6Address && !it.address.isLoopbackAddress }

        var ipv4 = ipv4Link?.address?.hostAddress
        val prefix = ipv4Link?.prefixLength
        if (ipv4 == null) {
            ipv4 = findFallbackIpv4() ?: "Not assigned"
        }

        val gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: deriveGatewayGuess(ipv4)

        val dns = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()

        return LocalNetworkSnapshot(
            transportLabel = transport,
            interfaceName = linkProps?.interfaceName ?: "wlan0",
            ipv4Address = ipv4,
            subnetPrefix = prefix,
            gatewayAddress = gateway,
            ipv6Address = ipv6Link?.address?.hostAddress?.substringBefore('%') ?: "None",
            dnsServers = dns,
            downstreamKbps = caps?.linkDownstreamBandwidthKbps ?: 0,
            upstreamKbps = caps?.linkUpstreamBandwidthKbps ?: 0,
            isConnected = activeNetwork != null
        )
    }

    /**
     * Strictly allows ONLY RFC1918 private LAN addresses or loopback.
     * Any public IP or external hostname is blocked before a socket is ever created.
     */
    fun isStrictPrivateLanIpv4(input: String): Boolean {
        val parts = input.trim().split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 10 -> true                         // 10.0.0.0/8
            a == 172 && b in 16..31 -> true         // 172.16.0.0/12
            a == 192 && b == 168 -> true            // 192.168.0.0/16
            a == 127 -> true                        // 127.0.0.0/8 loopback
            else -> false
        }
    }

    suspend fun probeLocalHost(rawTargetIp: String): LanProbeReport = withContext(Dispatchers.IO) {
        val ip = rawTargetIp.trim()
        if (!isStrictPrivateLanIpv4(ip)) {
            return@withContext LanProbeReport(
                targetIp = ip,
                reachable = false,
                icmpLatencyMs = null,
                ports = emptyList(),
                blockedReason = "Blocked by Local-Only Guard: Only private RFC1918 LAN IPs (10.x, 172.16-31.x, 192.168.x, 127.x) are permitted."
            )
        }

        val startPing = System.currentTimeMillis()
        val icmpReachable = runCatching {
            InetAddress.getByName(ip).isReachable(900)
        }.getOrDefault(false)
        val icmpLatency = if (icmpReachable) (System.currentTimeMillis() - startPing).coerceAtLeast(1) else null

        val localPorts = listOf(
            22 to "SSH",
            53 to "DNS",
            80 to "HTTP",
            443 to "HTTPS",
            1883 to "MQTT",
            5353 to "mDNS",
            8080 to "HTTP-Alt",
            8443 to "HTTPS-Alt"
        )

        val portResults = coroutineScope {
            localPorts.map { (port, label) ->
                async {
                    val t0 = System.currentTimeMillis()
                    val isOpen = try {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress(ip, port), 350)
                            true
                        }
                    } catch (_: Exception) {
                        false
                    }
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1)
                    PortProbeResult(port, label, isOpen, elapsed)
                }
            }.awaitAll()
        }

        LanProbeReport(
            targetIp = ip,
            reachable = icmpReachable || portResults.any { it.isOpen },
            icmpLatencyMs = icmpLatency,
            ports = portResults
        )
    }

    fun inspectUsbBus(): List<UsbPeripheralInfo> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        val devices: Collection<UsbDevice> = runCatching { usbManager.deviceList.values }.getOrDefault(emptyList())
        return devices.map { device ->
            var endpoints = 0
            for (i in 0 until device.interfaceCount) {
                endpoints += device.getInterface(i).endpointCount
            }
            UsbPeripheralInfo(
                deviceName = device.deviceName,
                productName = device.productName?.takeIf { it.isNotBlank() } ?: "USB Device",
                manufacturerName = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "Unknown Vendor",
                vendorIdHex = String.format("0x%04X", device.vendorId),
                productIdHex = String.format("0x%04X", device.productId),
                deviceClassLabel = usbClassToName(device.deviceClass),
                interfaceCount = device.interfaceCount,
                endpointCount = endpoints
            )
        }
    }

    private fun findFallbackIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    private fun deriveGatewayGuess(ipv4: String): String {
        val parts = ipv4.split(".")
        return if (parts.size == 4 && isStrictPrivateLanIpv4(ipv4)) {
            "${parts[0]}.${parts[1]}.${parts[2]}.1"
        } else {
            "192.168.1.1"
        }
    }

    private fun usbClassToName(usbClass: Int): String = when (usbClass) {
        UsbConstants.USB_CLASS_AUDIO -> "Audio"
        UsbConstants.USB_CLASS_COMM -> "CDC / Serial"
        UsbConstants.USB_CLASS_HID -> "HID (Keyboard/Mouse)"
        UsbConstants.USB_CLASS_MASS_STORAGE -> "Mass Storage"
        UsbConstants.USB_CLASS_HUB -> "USB Hub"
        UsbConstants.USB_CLASS_VIDEO -> "Video"
        UsbConstants.USB_CLASS_WIRELESS_CONTROLLER -> "Wireless Adapter"
        UsbConstants.USB_CLASS_VENDOR_SPEC -> "Vendor Specific"
        UsbConstants.USB_CLASS_PER_INTERFACE -> "Composite Interface"
        else -> "Class 0x${String.format("%02X", usbClass)}"
    }
}
