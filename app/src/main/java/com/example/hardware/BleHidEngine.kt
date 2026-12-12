package com.example.hardware

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors

data class BondedHostInfo(
    val name: String,
    val address: String
)

data class HidRemoteState(
    val isSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
    val isRegistered: Boolean = false,
    val connectedHostName: String? = null,
    val connectedHostAddress: String? = null,
    val bondedHosts: List<BondedHostInfo> = emptyList(),
    val statusMessage: String = "Select a paired host to connect as a standard Bluetooth HID media remote."
)

/**
 * Legitimate, user-paired Bluetooth HID Media & Navigation Remote using Android's
 * official BluetoothHidDevice profile (API 28+). Requires explicit OS pairing and user host selection.
 */
class BleHidEngine(private val context: Context) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val executor = Executors.newSingleThreadExecutor()

    private val _hidState = MutableStateFlow(HidRemoteState())
    val hidState: StateFlow<HidRemoteState> = _hidState.asStateFlow()

    @Volatile private var hidDevice: BluetoothHidDevice? = null
    @Volatile private var connectedDevice: BluetoothDevice? = null
    @Volatile private var pendingHostAddress: String? = null
    @Volatile private var isRegistering: Boolean = false

    @SuppressLint("MissingPermission")
    fun refreshBondedHosts() {
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            _hidState.value = _hidState.value.copy(
                bondedHosts = emptyList(),
                statusMessage = "Enable Bluetooth and pair your PC/TV in Android Settings to use HID Remote."
            )
            return
        }
        val hosts = runCatching {
            bt.bondedDevices?.map { dev ->
                BondedHostInfo(
                    name = dev.name?.takeIf { it.isNotBlank() } ?: "Paired Device",
                    address = dev.address
                )
            }?.sortedBy { it.name }.orEmpty()
        }.getOrDefault(emptyList())

        _hidState.value = _hidState.value.copy(bondedHosts = hosts)
    }

    @SuppressLint("MissingPermission")
    fun registerHidProfile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _hidState.update {
                it.copy(
                    isSupported = false,
                    statusMessage = "Bluetooth HID Device API requires Android 9 (API 28) or higher."
                )
            }
            return
        }
        val bt = adapter ?: return
        refreshBondedHosts()
        if (hidDevice != null && _hidState.value.isRegistered) {
            pendingHostAddress?.let { addr ->
                pendingHostAddress = null
                connectHost(addr)
            }
            return
        }
        if (isRegistering) return
        isRegistering = true
        try {
            bt.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HID_DEVICE) {
                        val hid = proxy as BluetoothHidDevice
                        hidDevice = hid
                        val sdp = BluetoothHidDeviceAppSdpSettings(
                            "Floppy Remote",
                            "Standard Media & Navigation HID Remote",
                            "Floppy",
                            BluetoothHidDevice.SUBCLASS1_COMBO,
                            HID_REPORT_DESCRIPTOR
                        )
                        hid.registerApp(sdp, null, null, executor, object : BluetoothHidDevice.Callback() {
                            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                                isRegistering = false
                                _hidState.update {
                                    it.copy(
                                        isRegistered = registered,
                                        statusMessage = if (registered) {
                                            "HID Remote profile registered. Tap a paired host below to connect."
                                        } else {
                                            "HID Remote profile unregistered."
                                        }
                                    )
                                }
                                if (registered) {
                                    val target = pendingHostAddress
                                    if (target != null) {
                                        pendingHostAddress = null
                                        connectHost(target)
                                    }
                                }
                            }

                            override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
                                when (state) {
                                    BluetoothProfile.STATE_CONNECTED -> {
                                        connectedDevice = device
                                        _hidState.update {
                                            it.copy(
                                                connectedHostName = device?.name ?: "Host",
                                                connectedHostAddress = device?.address,
                                                statusMessage = "Connected to ${device?.name ?: device?.address}"
                                            )
                                        }
                                    }
                                    BluetoothProfile.STATE_CONNECTING -> {
                                        _hidState.update {
                                            it.copy(
                                                statusMessage = "Connecting to ${device?.name ?: "host"}..."
                                            )
                                        }
                                    }
                                    BluetoothProfile.STATE_DISCONNECTED -> {
                                        connectedDevice = null
                                        _hidState.update {
                                            it.copy(
                                                connectedHostName = null,
                                                connectedHostAddress = null,
                                                statusMessage = "Disconnected from host."
                                            )
                                        }
                                    }
                                }
                            }
                        })
                    }
                }

                override fun onServiceDisconnected(profile: Int) {
                    isRegistering = false
                    hidDevice = null
                    connectedDevice = null
                    _hidState.update {
                        it.copy(
                            isRegistered = false,
                            connectedHostName = null,
                            connectedHostAddress = null,
                            statusMessage = "Bluetooth HID service disconnected."
                        )
                    }
                }
            }, BluetoothProfile.HID_DEVICE)
        } catch (se: SecurityException) {
            isRegistering = false
            _hidState.update {
                it.copy(
                    statusMessage = "Grant Bluetooth Connect permission to enable HID Remote."
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectHost(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val bt = adapter ?: return
        val hid = hidDevice
        if (hid == null || !_hidState.value.isRegistered) {
            pendingHostAddress = address
            _hidState.update { it.copy(statusMessage = "Registering HID profile before connecting...") }
            registerHidProfile()
            return
        }
        runCatching {
            val device = bt.getRemoteDevice(address)
            hid.connect(device)
        }.onFailure { err ->
            _hidState.update {
                it.copy(
                    statusMessage = "Could not connect to host: ${err.localizedMessage ?: "error"}"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectHost() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val dev = connectedDevice ?: return
        runCatching { hidDevice?.disconnect(dev) }
    }

    /**
     * Sends a single standard USB HID Keyboard key press + release (Report ID 1).
     */
    @SuppressLint("MissingPermission")
    fun sendKey(hidUsageCode: Byte, label: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val hid = hidDevice ?: return false
        val dev = connectedDevice ?: run {
            _hidState.value = _hidState.value.copy(statusMessage = "Connect to a paired host first before sending '$label'.")
            return false
        }
        return runCatching {
            val down = byteArrayOf(0x00, 0x00, hidUsageCode, 0x00, 0x00, 0x00, 0x00, 0x00)
            val up = ByteArray(8)
            hid.sendReport(dev, 1, down)
            hid.sendReport(dev, 1, up)
            _hidState.value = _hidState.value.copy(statusMessage = "Sent HID key: $label")
            true
        }.getOrElse {
            _hidState.value = _hidState.value.copy(statusMessage = "Send failed: ${it.localizedMessage}")
            false
        }
    }

    /**
     * Sends a standard USB HID Consumer Control media bitmask (Report ID 2).
     */
    @SuppressLint("MissingPermission")
    fun sendMediaControl(bitMask: Byte, label: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val hid = hidDevice ?: return false
        val dev = connectedDevice ?: run {
            _hidState.value = _hidState.value.copy(statusMessage = "Connect to a paired host first before sending '$label'.")
            return false
        }
        return runCatching {
            hid.sendReport(dev, 2, byteArrayOf(bitMask))
            hid.sendReport(dev, 2, byteArrayOf(0x00))
            _hidState.value = _hidState.value.copy(statusMessage = "Sent Media control: $label")
            true
        }.getOrElse {
            _hidState.value = _hidState.value.copy(statusMessage = "Media command failed: ${it.localizedMessage}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun shutdown() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                connectedDevice?.let { hidDevice?.disconnect(it) }
                hidDevice?.unregisterApp()
                hidDevice?.let { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
            }
        }
        hidDevice = null
        connectedDevice = null
        pendingHostAddress = null
        isRegistering = false
        runCatching { executor.shutdownNow() }
    }

    companion object {
        // Standard USB HID Usage IDs (Keyboard)
        const val KEY_ENTER: Byte = 0x28
        const val KEY_ESC: Byte = 0x29
        const val KEY_SPACE: Byte = 0x2C
        const val KEY_RIGHT: Byte = 0x4F
        const val KEY_LEFT: Byte = 0x50
        const val KEY_DOWN: Byte = 0x51
        const val KEY_UP: Byte = 0x52

        // Consumer Control bitmasks (Report ID 2)
        const val MEDIA_PLAY_PAUSE: Byte = 0x01
        const val MEDIA_NEXT: Byte = 0x02
        const val MEDIA_PREV: Byte = 0x04
        const val MEDIA_VOL_UP: Byte = 0x08
        const val MEDIA_VOL_DOWN: Byte = 0x10
        const val MEDIA_MUTE: Byte = 0x20

        // Standard USB HID Report Descriptor: Report ID 1 = Keyboard, Report ID 2 = Consumer Media
        private val HID_REPORT_DESCRIPTOR = byteArrayOf(
            // Keyboard (Report ID 1)
            0x05, 0x01,       // Usage Page (Generic Desktop)
            0x09, 0x06,       // Usage (Keyboard)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), 0x01, // Report ID (1)
            0x05, 0x07,       // Usage Page (Key Codes)
            0x19, 0xE0.toByte(), // Usage Min (224)
            0x29, 0xE7.toByte(), // Usage Max (231)
            0x15, 0x00,       // Logical Min (0)
            0x25, 0x01,       // Logical Max (1)
            0x75, 0x01,       // Report Size (1)
            0x95.toByte(), 0x08, // Report Count (8)
            0x81.toByte(), 0x02, // Input (Data, Var, Abs)
            0x95.toByte(), 0x01, // Report Count (1)
            0x75, 0x08,       // Report Size (8)
            0x81.toByte(), 0x01, // Input (Const)
            0x95.toByte(), 0x06, // Report Count (6)
            0x75, 0x08,       // Report Size (8)
            0x15, 0x00,       // Logical Min (0)
            0x25, 0x65,       // Logical Max (101)
            0x05, 0x07,       // Usage Page (Key Codes)
            0x19, 0x00,       // Usage Min (0)
            0x29, 0x65,       // Usage Max (101)
            0x81.toByte(), 0x00, // Input (Data, Array)
            0xC0.toByte(),    // End Collection
            // Consumer Media Controls (Report ID 2)
            0x05, 0x0C,       // Usage Page (Consumer)
            0x09, 0x01,       // Usage (Consumer Control)
            0xA1.toByte(), 0x01, // Collection (Application)
            0x85.toByte(), 0x02, // Report ID (2)
            0x15, 0x00,       // Logical Min (0)
            0x25, 0x01,       // Logical Max (1)
            0x75, 0x01,       // Report Size (1)
            0x95.toByte(), 0x06, // Report Count (6)
            0x09, 0xCD.toByte(), // Usage (Play/Pause)
            0x09, 0xB5.toByte(), // Usage (Scan Next Track)
            0x09, 0xB6.toByte(), // Usage (Scan Previous Track)
            0x09, 0xE9.toByte(), // Usage (Volume Increment)
            0x09, 0xEA.toByte(), // Usage (Volume Decrement)
            0x09, 0xE2.toByte(), // Usage (Mute)
            0x81.toByte(), 0x02, // Input (Data, Var, Abs)
            0x95.toByte(), 0x02, // Padding 2 bits
            0x81.toByte(), 0x01, // Input (Const)
            0xC0.toByte()     // End Collection
        )
    }
}
