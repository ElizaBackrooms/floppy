package com.example.hardware

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import androidx.core.util.isEmpty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class BleDeviceItem(
    val address: String,
    val name: String,
    val rssi: Int,
    val manufacturer: String,
    val isConnectable: Boolean,
    val serviceUuids: List<String>,
    val txPower: Int?,
    val lastSeenMs: Long
)

data class GattCharacteristicInfo(
    val uuid: String,
    val name: String,
    val properties: List<String>
)

data class GattServiceInfo(
    val uuid: String,
    val name: String,
    val isPrimary: Boolean,
    val characteristics: List<GattCharacteristicInfo>
)

data class GattInspectionState(
    val targetDevice: BleDeviceItem? = null,
    val status: String = "Disconnected",
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val services: List<GattServiceInfo> = emptyList()
)

enum class BleHardwareState {
    READY,
    DISABLED,
    UNSUPPORTED
}

/**
 * Real Android Bluetooth Low Energy passive scanner and read-only GATT service explorer.
 */
class BleEngine(private val context: Context) {
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _devices = MutableStateFlow<List<BleDeviceItem>>(emptyList())
    val devices: StateFlow<List<BleDeviceItem>> = _devices.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _gattState = MutableStateFlow(GattInspectionState())
    val gattState: StateFlow<GattInspectionState> = _gattState.asStateFlow()

    private val deviceMap = LinkedHashMap<String, BleDeviceItem>()
    private var activeGatt: BluetoothGatt? = null

    fun probeState(): BleHardwareState {
        val bt = adapter ?: return BleHardwareState.UNSUPPORTED
        return if (bt.isEnabled) BleHardwareState.READY else BleHardwareState.DISABLED
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val record = result.scanRecord
            val advertisedName = record?.deviceName?.takeIf { it.isNotBlank() }
                ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Unnamed Peripheral"

            val manufacturer = resolveManufacturer(record?.manufacturerSpecificData)
            val uuids = record?.serviceUuids?.map { resolveServiceName(it.uuid.toString()) } ?: emptyList()
            val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                result.isConnectable
            } else {
                true
            }
            val txPower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.txPower != ScanResult.TX_POWER_NOT_PRESENT) {
                result.txPower
            } else {
                record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }
            }

            synchronized(deviceMap) {
                deviceMap[address] = BleDeviceItem(
                    address = address,
                    name = advertisedName,
                    rssi = result.rssi,
                    manufacturer = manufacturer,
                    isConnectable = connectable,
                    serviceUuids = uuids,
                    txPower = txPower,
                    lastSeenMs = System.currentTimeMillis()
                )
                _devices.value = deviceMap.values.sortedByDescending { it.rssi }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _scanError.value = "BLE scan failed (code $errorCode)"
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Boolean {
        val bt = adapter
        if (bt == null) {
            _scanError.value = "Bluetooth LE hardware is not available on this device."
            return false
        }
        if (!bt.isEnabled) {
            _scanError.value = "Bluetooth is turned off. Enable Bluetooth to scan nearby BLE peripherals."
            return false
        }
        val scanner = bt.bluetoothLeScanner
        if (scanner == null) {
            _scanError.value = "BluetoothLeScanner unavailable."
            return false
        }
        _scanError.value = null
        synchronized(deviceMap) {
            deviceMap.clear()
            _devices.value = emptyList()
        }
        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, scanCallback)
            _isScanning.value = true
            true
        } catch (se: SecurityException) {
            _isScanning.value = false
            _scanError.value = "Bluetooth scan permission required."
            false
        } catch (e: Exception) {
            _isScanning.value = false
            _scanError.value = "Scan error: ${e.localizedMessage ?: "unknown"}"
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        runCatching {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun inspectGatt(item: BleDeviceItem) {
        disconnectGatt()
        stopScan()
        val bt = adapter ?: return
        _gattState.value = GattInspectionState(
            targetDevice = item,
            status = "Connecting to ${item.name}...",
            isConnecting = true,
            isConnected = false,
            services = emptyList()
        )
        try {
            val remote = bt.getRemoteDevice(item.address)
            activeGatt = remote.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        _gattState.update {
                            it.copy(
                                status = "Connected — discovering GATT services...",
                                isConnecting = true,
                                isConnected = true
                            )
                        }
                        if (!gatt.discoverServices()) {
                            _gattState.update {
                                it.copy(
                                    status = "Could not start service discovery",
                                    isConnecting = false
                                )
                            }
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                        runCatching { gatt.close() }
                        if (activeGatt === gatt) {
                            activeGatt = null
                        }
                        _gattState.update {
                            it.copy(
                                status = if (status == BluetoothGatt.GATT_SUCCESS) "Disconnected" else "Disconnected (GATT status $status)",
                                isConnecting = false,
                                isConnected = false
                            )
                        }
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        val mapped = gatt.services.map { svc ->
                            val svcUuid = svc.uuid.toString().uppercase(Locale.US)
                            GattServiceInfo(
                                uuid = svcUuid,
                                name = resolveServiceName(svcUuid),
                                isPrimary = svc.type == android.bluetooth.BluetoothGattService.SERVICE_TYPE_PRIMARY,
                                characteristics = svc.characteristics.map { ch ->
                                    val chUuid = ch.uuid.toString().uppercase(Locale.US)
                                    GattCharacteristicInfo(
                                        uuid = chUuid,
                                        name = resolveCharacteristicName(chUuid),
                                        properties = parseCharProperties(ch.properties)
                                    )
                                }
                            )
                        }
                        _gattState.update {
                            it.copy(
                                status = "Discovered ${mapped.size} GATT services",
                                isConnecting = false,
                                isConnected = true,
                                services = mapped
                            )
                        }
                    } else {
                        _gattState.update {
                            it.copy(
                                status = "Service discovery failed ($status)",
                                isConnecting = false
                            )
                        }
                    }
                }
            })
        } catch (se: SecurityException) {
            _gattState.update {
                it.copy(
                    status = "Bluetooth Connect permission required",
                    isConnecting = false,
                    isConnected = false
                )
            }
        } catch (e: Exception) {
            _gattState.update {
                it.copy(
                    status = "GATT connection failed: ${e.localizedMessage ?: "error"}",
                    isConnecting = false,
                    isConnected = false
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectGatt() {
        runCatching {
            activeGatt?.disconnect()
            activeGatt?.close()
        }
        activeGatt = null
        _gattState.value = GattInspectionState()
    }

    private fun parseCharProperties(props: Int): List<String> = buildList {
        if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) add("READ")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) add("WRITE")
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) add("WRITE_NR")
        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) add("NOTIFY")
        if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) add("INDICATE")
    }.ifEmpty { listOf("CUSTOM") }

    private fun resolveManufacturer(data: android.util.SparseArray<ByteArray>?): String {
        if (data == null || data.isEmpty()) return "Generic BLE"
        val companyId = data.keyAt(0)
        return COMPANY_IDS[companyId] ?: String.format("Vendor 0x%04X", companyId)
    }

    companion object {
        private val COMPANY_IDS = mapOf(
            0x004C to "Apple",
            0x0006 to "Microsoft",
            0x00E0 to "Google",
            0x0075 to "Samsung",
            0x012D to "Sony",
            0x0059 to "Nordic Semi",
            0x02E5 to "Espressif",
            0x0087 to "Garmin",
            0x067C to "Tile",
            0x009E to "Bose",
            0x038F to "Xiaomi",
            0x01B5 to "Fitbit",
            0x000F to "Broadcom",
            0x000A to "Qualcomm",
            0x000D to "Texas Instruments",
            0x0157 to "Anhui Huami",
            0x093E to "Flipper Devices"
        )

        fun resolveServiceName(uuid: String): String {
            val short16 = extractShortUuid(uuid)
            return when (short16) {
                "1800" -> "Generic Access"
                "1801" -> "Generic Attribute"
                "180A" -> "Device Information"
                "180F" -> "Battery Service"
                "180D" -> "Heart Rate"
                "1809" -> "Health Thermometer"
                "1812" -> "HID Service"
                "181A" -> "Environmental Sensing"
                "FEAA" -> "Eddystone Beacon"
                "FE9F" -> "Google Fast Pair"
                "FD6F" -> "Exposure Notification"
                else -> if (uuid.startsWith("6E400001", ignoreCase = true)) {
                    "Nordic UART Service"
                } else {
                    "Service 0x$short16"
                }
            }
        }

        private fun resolveCharacteristicName(uuid: String): String {
            val short16 = extractShortUuid(uuid)
            return when (short16) {
                "2A00" -> "Device Name"
                "2A01" -> "Appearance"
                "2A19" -> "Battery Level"
                "2A24" -> "Model Number"
                "2A26" -> "Firmware Revision"
                "2A29" -> "Manufacturer Name"
                "2A37" -> "Heart Rate Measurement"
                else -> "Char 0x$short16"
            }
        }

        private fun extractShortUuid(uuid: String): String {
            val clean = uuid.uppercase(Locale.US)
            return if (clean.length >= 8 && clean.endsWith("-0000-1000-8000-00805F9B34FB")) {
                clean.substring(4, 8)
            } else {
                clean.take(8)
            }
        }
    }
}
