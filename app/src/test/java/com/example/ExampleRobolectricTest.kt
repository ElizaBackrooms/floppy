package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanionPreferences
import com.example.data.local.CompanionState
import com.example.hardware.BleDeviceItem
import com.example.hardware.BleHardwareState
import com.example.hardware.GattInspectionState
import com.example.hardware.HardwareStatusSnapshot
import com.example.hardware.IrHardwareInfo
import com.example.hardware.LocalNetworkSnapshot
import com.example.hardware.NetworkUsbEngine
import com.example.hardware.NfcHardwareState
import com.example.ui.screens.BleScreen
import com.example.ui.screens.HubScreen
import com.example.ui.theme.DolphyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleHardwareStatus(): HardwareStatusSnapshot = HardwareStatusSnapshot(
        irInfo = IrHardwareInfo(hasEmitter = true, frequencyRangesLabel = "30–56 kHz"),
        nfcState = NfcHardwareState.ACTIVE,
        bleState = BleHardwareState.READY,
        usbHostSupported = true,
        attachedUsbCount = 0,
        networkSnapshot = LocalNetworkSnapshot(
            transportLabel = "Wi-Fi",
            interfaceName = "wlan0",
            ipv4Address = "192.168.1.24",
            subnetPrefix = 24,
            gatewayAddress = "192.168.1.1",
            ipv6Address = "fe80::1",
            dnsServers = listOf("192.168.1.1"),
            downstreamKbps = 150_000,
            upstreamKbps = 40_000,
            isConnected = true
        )
    )

    @Test
    fun `app name resource matches Floppy`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Floppy", appName)
    }

    @Test
    fun `network usb engine enforces strict RFC1918 private LAN guard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = NetworkUsbEngine(context)

        assertTrue(engine.isStrictPrivateLanIpv4("192.168.1.1"))
        assertTrue(engine.isStrictPrivateLanIpv4("10.0.0.42"))
        assertTrue(engine.isStrictPrivateLanIpv4("172.16.5.9"))
        assertTrue(engine.isStrictPrivateLanIpv4("172.31.255.254"))
        assertTrue(engine.isStrictPrivateLanIpv4("127.0.0.1"))

        assertFalse(engine.isStrictPrivateLanIpv4("8.8.8.8"))
        assertFalse(engine.isStrictPrivateLanIpv4("1.1.1.1"))
        assertFalse(engine.isStrictPrivateLanIpv4("172.32.0.1"))
        assertFalse(engine.isStrictPrivateLanIpv4("172.15.255.254"))
        assertFalse(engine.isStrictPrivateLanIpv4("cloudflare.com"))
        assertFalse(engine.isStrictPrivateLanIpv4("999.168.1.1"))
    }

    @Test
    fun `companion preferences default to warm cream simple mode and persist toggles`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CompanionPreferences(context)

        val initial = prefs.companionState.first()
        assertFalse(initial.darkTheme)
        assertFalse(initial.developerMode)

        prefs.setDeveloperMode(true)
        prefs.setDarkTheme(true)

        val updated = prefs.companionState.first()
        assertTrue(updated.developerMode)
        assertTrue(updated.darkTheme)
    }

    @Test
    fun `hub screen switches cleanly between Simple Mode and Dev Mode`() {
        var devMode by mutableStateOf(false)

        composeTestRule.setContent {
            DolphyTheme(darkTheme = false) {
                HubScreen(
                    isSignedIn = false,
                    companionState = CompanionState(developerMode = devMode),
                    hardwareStatus = sampleHardwareStatus(),
                    irCount = 12,
                    nfcCount = 2,
                    bleBookmarkCount = 1,
                    companionToast = null,
                    onChirpCompanion = {},
                    onRefreshHardware = {},
                    onToggleTheme = {},
                    onToggleDeveloperMode = { devMode = it },
                    onNavigate = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Local Mode Active • Zero Cloud Sync").assertIsDisplayed()
        composeTestRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("TV Remote"))
        composeTestRule.onNodeWithText("TV Remote").assertIsDisplayed()

        composeTestRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToIndex(0)
        composeTestRule.onNodeWithTag("hub_mode_dev_button").performClick()

        composeTestRule.waitForIdle()
        assertTrue(devMode)
        composeTestRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("Infrared"))
        composeTestRule.onNodeWithText("Infrared").assertIsDisplayed()

        composeTestRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToIndex(0)
        composeTestRule.onNodeWithTag("hub_mode_simple_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(devMode)
        composeTestRule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("TV Remote"))
        composeTestRule.onNodeWithText("TV Remote").assertIsDisplayed()
    }

    @Test
    fun `ble screen closes active GATT inspector when switching to Simple Mode`() {
        var devMode by mutableStateOf(true)
        var gattClosedCount = 0
        val device = BleDeviceItem(
            address = "AA:BB:CC:DD:EE:FF",
            name = "Test Beacon",
            rssi = -54,
            manufacturer = "Nordic Semi",
            isConnectable = true,
            serviceUuids = listOf("Battery Service"),
            txPower = -4,
            lastSeenMs = 1_000L
        )
        var gattState by mutableStateOf(
            GattInspectionState(
                targetDevice = device,
                status = "Connected",
                isConnecting = false,
                isConnected = true
            )
        )

        composeTestRule.setContent {
            DolphyTheme(darkTheme = false) {
                BleScreen(
                    developerMode = devMode,
                    bleHardwareState = BleHardwareState.READY,
                    isScanning = false,
                    devices = listOf(device),
                    scanError = null,
                    gattState = gattState,
                    bookmarks = emptyList(),
                    onStartScan = {},
                    onStopScan = {},
                    onInspectGatt = {},
                    onCloseGatt = {
                        gattClosedCount++
                        gattState = GattInspectionState()
                    },
                    onToggleBookmark = { _, _ -> },
                    onDeleteBookmark = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(0, gattClosedCount)

        devMode = false
        composeTestRule.waitForIdle()

        assertEquals(1, gattClosedCount)
    }
}
