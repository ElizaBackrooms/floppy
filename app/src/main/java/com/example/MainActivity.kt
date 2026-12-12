package com.example

import android.app.Application
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.ui.navigation.DolphyNavTab
import com.example.ui.navigation.DolphyRoutes
import com.example.ui.screens.AuditScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.InfraredScreen
import com.example.ui.screens.NetUsbScreen
import com.example.ui.screens.OnlineHubScreen
import com.example.ui.screens.RadioScreen
import com.example.ui.theme.DolphyTheme
import com.example.viewmodel.DolphyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class MainActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val _nfcTags = MutableSharedFlow<Tag>(extraBufferCapacity = 4)
    private val _resumeSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 2)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        handleIncomingNfcIntent(intent)

        setContent {
            val auth = Firebase.auth
            val currentUser by auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = auth.currentUser)
            var useLocalMode by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(currentUser) {
                if (currentUser != null) {
                    useLocalMode = false
                }
            }

            val user = currentUser
            if (user == null && !useLocalMode) {
                DolphyTheme(darkTheme = false) {
                    AuthScreen(
                        onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ },
                        onContinueLocally = { useLocalMode = true }
                    )
                }
            } else {
                val sessionKey = user?.uid ?: "local_session"
                key(sessionKey) {
                    val app = applicationContext as Application
                    val displayName = user?.displayName?.takeIf { it.isNotBlank() } ?: "Explorer"
                    val viewModel: DolphyViewModel = viewModel(
                        key = sessionKey,
                        factory = DolphyViewModel.factory(
                            application = app,
                            currentUserId = user?.uid,
                            currentUserDisplayName = displayName
                        )
                    )
                    val companionState by viewModel.companionState.collectAsStateWithLifecycle()
                    DolphyTheme(darkTheme = companionState.darkTheme) {
                        DolphyAuthenticatedApp(
                            viewModel = viewModel,
                            isSignedIn = user != null,
                            accountDisplayName = displayName,
                            accountEmail = user?.email,
                            nfcTagsFlow = _nfcTags.asSharedFlow(),
                            resumeSignalsFlow = _resumeSignals.asSharedFlow(),
                            onExitToAuth = { useLocalMode = false }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        _resumeSignals.tryEmit(Unit)
        enableNfcReaderMode()
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableReaderMode(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingNfcIntent(intent)
    }

    private fun enableNfcReaderMode() {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        runCatching {
            adapter.enableReaderMode(
                this,
                { tag -> _nfcTags.tryEmit(tag) },
                flags,
                null
            )
        }
    }

    private fun handleIncomingNfcIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED
        ) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            if (tag != null) {
                _nfcTags.tryEmit(tag)
            }
        }
    }
}

@Composable
private fun DolphyAuthenticatedApp(
    viewModel: DolphyViewModel,
    isSignedIn: Boolean,
    accountDisplayName: String,
    accountEmail: String?,
    nfcTagsFlow: SharedFlow<Tag>,
    resumeSignalsFlow: SharedFlow<Unit>,
    onExitToAuth: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(nfcTagsFlow) {
        nfcTagsFlow.collect { tag -> viewModel.onNfcTagDiscovered(tag) }
    }
    LaunchedEffect(resumeSignalsFlow) {
        resumeSignalsFlow.collect { viewModel.refreshHardwareStatus() }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: DolphyRoutes.ROUTE_HUB

    val companionState by viewModel.companionState.collectAsStateWithLifecycle()
    val hardwareStatus by viewModel.hardwareStatus.collectAsStateWithLifecycle()
    val irSignals by viewModel.irSignals.collectAsStateWithLifecycle()
    val irMacros by viewModel.irMacros.collectAsStateWithLifecycle()
    val lastIrResult by viewModel.lastIrResult.collectAsStateWithLifecycle()
    val sweepState by viewModel.sweepState.collectAsStateWithLifecycle()
    val nfcTags by viewModel.nfcTags.collectAsStateWithLifecycle()
    val latestScannedTag by viewModel.latestScannedTag.collectAsStateWithLifecycle()
    val nfcNotice by viewModel.nfcNotice.collectAsStateWithLifecycle()
    val bleIsScanning by viewModel.bleIsScanning.collectAsStateWithLifecycle()
    val bleDevices by viewModel.bleDevices.collectAsStateWithLifecycle()
    val bleScanError by viewModel.bleScanError.collectAsStateWithLifecycle()
    val bleGattState by viewModel.bleGattState.collectAsStateWithLifecycle()
    val bleBookmarks by viewModel.bleBookmarks.collectAsStateWithLifecycle()
    val hidState by viewModel.hidRemoteState.collectAsStateWithLifecycle()
    val usbDevices by viewModel.usbDevices.collectAsStateWithLifecycle()
    val lanProbeReport by viewModel.lanProbeReport.collectAsStateWithLifecycle()
    val isProbingLan by viewModel.isProbingLan.collectAsStateWithLifecycle()
    val onlinePresetTarget by viewModel.onlinePresetTarget.collectAsStateWithLifecycle()
    val onlineReport by viewModel.onlineReport.collectAsStateWithLifecycle()
    val isInspectingOnline by viewModel.isInspectingOnline.collectAsStateWithLifecycle()
    val outboundLog by viewModel.outboundConnectionLog.collectAsStateWithLifecycle()
    val communityPacksState by viewModel.communityPacksState.collectAsStateWithLifecycle()
    val cloudVaultState by viewModel.cloudVaultState.collectAsStateWithLifecycle()
    val cloudNotice by viewModel.cloudNotice.collectAsStateWithLifecycle()
    val companionToast by viewModel.companionToast.collectAsStateWithLifecycle()

    val navigateToTab: (String) -> Unit = { route ->
        if (route == DolphyRoutes.ROUTE_AUDIT) {
            navController.navigate(DolphyRoutes.ROUTE_AUDIT) {
                launchSingleTop = true
            }
        } else {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val showChrome = currentRoute != DolphyRoutes.ROUTE_AUDIT

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        DolphyNavTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        DolphyNavTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = DolphyRoutes.ROUTE_HUB
                    ) {
                        composable(DolphyRoutes.ROUTE_HUB) {
                            HubScreen(
                                isSignedIn = isSignedIn,
                                companionState = companionState,
                                hardwareStatus = hardwareStatus,
                                irCount = irSignals.size,
                                nfcCount = nfcTags.size,
                                bleBookmarkCount = bleBookmarks.size,
                                companionToast = companionToast,
                                onChirpCompanion = viewModel::chirpCompanion,
                                onRefreshHardware = viewModel::refreshHardwareStatus,
                                onToggleTheme = viewModel::toggleDarkTheme,
                                onToggleDeveloperMode = viewModel::toggleDeveloperMode,
                                onNavigate = navigateToTab
                            )
                        }
                        composable(DolphyRoutes.ROUTE_ONLINE) {
                            OnlineHubScreen(
                                isSignedIn = isSignedIn,
                                currentUserId = viewModel.currentUserId,
                                localIrSignals = irSignals,
                                communityPacksState = communityPacksState,
                                cloudVaultState = cloudVaultState,
                                cloudNotice = cloudNotice,
                                onDismissNotice = viewModel::dismissCloudNotice,
                                onImportCommunityPack = viewModel::importCommunityPack,
                                onPublishCommunityPack = viewModel::publishCommunityPack,
                                onDeleteCommunityPack = viewModel::deleteCommunityPack,
                                onSyncLocalVaultToCloud = viewModel::syncLocalVaultToCloud,
                                onRestoreCloudItem = viewModel::restoreCloudItemToLocal,
                                onDeleteCloudVaultItem = viewModel::deleteCloudVaultItem
                            )
                        }
                        composable(DolphyRoutes.ROUTE_INFRARED) {
                            InfraredScreen(
                                developerMode = companionState.developerMode,
                                irHardwareInfo = hardwareStatus.irInfo,
                                signals = irSignals,
                                macros = irMacros,
                                lastResult = lastIrResult,
                                sweepState = sweepState,
                                onTransmitSignal = viewModel::transmitIrSignal,
                                onStartPowerSweep = viewModel::startUniversalPowerSweep,
                                onStopPowerSweep = viewModel::stopUniversalPowerSweep,
                                onSaveCustomSignal = viewModel::saveCustomIrSignal,
                                onDeleteCustomSignal = viewModel::deleteCustomIrSignal,
                                onSaveMacro = viewModel::saveIrMacro,
                                onRunMacro = viewModel::runIrMacro,
                                onDeleteMacro = viewModel::deleteIrMacro
                            )
                        }
                        composable(DolphyRoutes.ROUTE_RADIO) {
                            RadioScreen(
                                developerMode = companionState.developerMode,
                                nfcHardwareState = hardwareStatus.nfcState,
                                latestScannedTag = latestScannedTag,
                                nfcNotice = nfcNotice,
                                savedNfcTags = nfcTags,
                                onSaveScannedTag = viewModel::saveScannedTagToVault,
                                onDeleteNfcTag = viewModel::deleteNfcTag,
                                bleHardwareState = hardwareStatus.bleState,
                                bleIsScanning = bleIsScanning,
                                bleDevices = bleDevices,
                                bleScanError = bleScanError,
                                bleGattState = bleGattState,
                                bleBookmarks = bleBookmarks,
                                onStartBleScan = viewModel::startBleScan,
                                onStopBleScan = viewModel::stopBleScan,
                                onInspectBleGatt = viewModel::inspectBleGatt,
                                onCloseBleGatt = viewModel::closeBleGatt,
                                onToggleBleBookmark = viewModel::toggleBleBookmark,
                                onDeleteBleBookmark = viewModel::deleteBleBookmark,
                                hidState = hidState,
                                onRegisterHid = viewModel::registerHidRemote,
                                onConnectHidHost = viewModel::connectHidHost,
                                onDisconnectHidHost = viewModel::disconnectHidHost,
                                onSendHidKey = viewModel::sendHidKey,
                                onSendHidMedia = viewModel::sendHidMedia
                            )
                        }
                        composable(DolphyRoutes.ROUTE_NET_USB) {
                            NetUsbScreen(
                                developerMode = companionState.developerMode,
                                networkSnapshot = hardwareStatus.networkSnapshot,
                                lanProbeReport = lanProbeReport,
                                isProbingLan = isProbingLan,
                                onlinePresetTarget = onlinePresetTarget,
                                onlineReport = onlineReport,
                                isInspectingOnline = isInspectingOnline,
                                usbHostSupported = hardwareStatus.usbHostSupported,
                                usbDevices = usbDevices,
                                onProbeLanHost = viewModel::probeLocalLanHost,
                                onInspectOnlineHost = viewModel::inspectOnlineHost,
                                onRefreshAll = viewModel::refreshHardwareStatus
                            )
                        }
                        composable(DolphyRoutes.ROUTE_AUDIT) {
                            AuditScreen(
                                isSignedIn = isSignedIn,
                                accountDisplayName = accountDisplayName,
                                accountEmail = accountEmail,
                                companionState = companionState,
                                outboundLog = outboundLog,
                                onClearOutboundLog = viewModel::clearOutboundLog,
                                onUpdateCompanionName = viewModel::updateCompanionName,
                                onToggleDarkTheme = viewModel::toggleDarkTheme,
                                onToggleDeveloperMode = viewModel::toggleDeveloperMode,
                                onSignOut = {
                                    onExitToAuth()
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
