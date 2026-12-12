package com.example.hardware

import android.content.Context
import android.content.pm.PackageManager

data class HardwareStatusSnapshot(
    val irInfo: IrHardwareInfo,
    val nfcState: NfcHardwareState,
    val bleState: BleHardwareState,
    val usbHostSupported: Boolean,
    val attachedUsbCount: Int,
    val networkSnapshot: LocalNetworkSnapshot
)

class HardwareProbe(
    private val context: Context,
    private val irEngine: IrEngine,
    private val nfcEngine: NfcEngine,
    private val bleEngine: BleEngine,
    private val networkUsbEngine: NetworkUsbEngine
) {
    fun captureSnapshot(): HardwareStatusSnapshot {
        val usbSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        return HardwareStatusSnapshot(
            irInfo = irEngine.probeHardware(),
            nfcState = nfcEngine.probeState(),
            bleState = bleEngine.probeState(),
            usbHostSupported = usbSupported,
            attachedUsbCount = networkUsbEngine.inspectUsbBus().size,
            networkSnapshot = networkUsbEngine.inspectLocalNetwork()
        )
    }
}
