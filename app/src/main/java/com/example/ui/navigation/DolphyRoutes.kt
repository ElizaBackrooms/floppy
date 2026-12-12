package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

object DolphyRoutes {
    const val ROUTE_HUB = "hub"
    const val ROUTE_ONLINE = "online"
    const val ROUTE_INFRARED = "infrared"
    const val ROUTE_RADIO = "radio"
    const val ROUTE_NET_USB = "net_usb"
    const val ROUTE_AUDIT = "audit"
}

enum class DolphyNavTab(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HUB(
        route = DolphyRoutes.ROUTE_HUB,
        labelRes = R.string.nav_hub,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_hub"
    ),
    ONLINE(
        route = DolphyRoutes.ROUTE_ONLINE,
        labelRes = R.string.nav_online,
        selectedIcon = Icons.Filled.CloudQueue,
        unselectedIcon = Icons.Outlined.CloudQueue,
        testTag = "nav_tab_online"
    ),
    INFRARED(
        route = DolphyRoutes.ROUTE_INFRARED,
        labelRes = R.string.nav_ir,
        selectedIcon = Icons.Filled.SettingsRemote,
        unselectedIcon = Icons.Outlined.SettingsRemote,
        testTag = "nav_tab_ir"
    ),
    RADIO(
        route = DolphyRoutes.ROUTE_RADIO,
        labelRes = R.string.nav_radio,
        selectedIcon = Icons.Filled.Nfc,
        unselectedIcon = Icons.Outlined.Nfc,
        testTag = "nav_tab_radio"
    ),
    NET_USB(
        route = DolphyRoutes.ROUTE_NET_USB,
        labelRes = R.string.nav_net,
        selectedIcon = Icons.Filled.Router,
        unselectedIcon = Icons.Outlined.Router,
        testTag = "nav_tab_net_usb"
    )
}
