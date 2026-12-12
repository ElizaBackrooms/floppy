package com.example.viewmodel

import android.app.Application
import android.nfc.Tag
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.DolphyRepository
import com.example.data.local.BleBookmarkEntity
import com.example.data.local.CompanionPreferences
import com.example.data.local.CompanionState
import com.example.data.local.DolphyDatabase
import com.example.data.local.IrMacroEntity
import com.example.data.local.IrSignalEntity
import com.example.data.local.NfcTagEntity
import com.example.data.remote.CloudUiState
import com.example.data.remote.CloudUserProfile
import com.example.data.remote.CloudVaultItem
import com.example.data.remote.CloudVaultRepository
import com.example.data.remote.CommunityPack
import com.example.hardware.BleDeviceItem
import com.example.hardware.BleEngine
import com.example.hardware.BleHidEngine
import com.example.hardware.GattInspectionState
import com.example.hardware.HardwareProbe
import com.example.hardware.HardwareStatusSnapshot
import com.example.hardware.HidRemoteState
import com.example.hardware.IrEngine
import com.example.hardware.IrTransmitResult
import com.example.hardware.LanProbeReport
import com.example.hardware.NetworkUsbEngine
import com.example.hardware.NfcEngine
import com.example.hardware.OnlineDiagnosticReport
import com.example.hardware.OnlineNetEngine
import com.example.hardware.OutboundConnectionEntry
import com.example.hardware.ScannedNfcTag
import com.example.hardware.UsbPeripheralInfo
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PowerSweepState(
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String = ""
)

class DolphyViewModel(
    val currentUserId: String?,
    val currentUserDisplayName: String,
    private val repository: DolphyRepository,
    private val cloudRepository: CloudVaultRepository,
    private val preferences: CompanionPreferences,
    private val irEngine: IrEngine,
    private val nfcEngine: NfcEngine,
    private val bleEngine: BleEngine,
    private val bleHidEngine: BleHidEngine,
    private val networkUsbEngine: NetworkUsbEngine,
    private val onlineNetEngine: OnlineNetEngine,
    private val hardwareProbe: HardwareProbe
) : ViewModel() {

    val isSignedIn: Boolean
        get() = !currentUserId.isNullOrBlank()

    val companionState: StateFlow<CompanionState> = preferences.companionState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CompanionState())

    val irSignals: StateFlow<List<IrSignalEntity>> = repository.irSignals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val irMacros: StateFlow<List<IrMacroEntity>> = repository.irMacros
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val nfcTags: StateFlow<List<NfcTagEntity>> = repository.nfcTags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bleBookmarks: StateFlow<List<BleBookmarkEntity>> = repository.bleBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Cloud Firestore Streams — strictly gated behind authenticated non-blank UID
    val cloudProfileState: StateFlow<CloudUiState<CloudUserProfile?>> =
        if (currentUserId.isNullOrBlank()) {
            flowOf<CloudUiState<CloudUserProfile?>>(CloudUiState.Success(null))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Success(null))
        } else {
            cloudRepository.observeUserProfile(currentUserId)
                .map<CloudUserProfile?, CloudUiState<CloudUserProfile?>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing cloud profile", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to sync profile"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    val cloudVaultState: StateFlow<CloudUiState<List<CloudVaultItem>>> =
        if (currentUserId.isNullOrBlank()) {
            flowOf<CloudUiState<List<CloudVaultItem>>>(CloudUiState.Success(emptyList()))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Success(emptyList()))
        } else {
            cloudRepository.observeVaultItems(currentUserId)
                .map<List<CloudVaultItem>, CloudUiState<List<CloudVaultItem>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing cloud vault", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load Cloud Vault"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    val communityPacksState: StateFlow<CloudUiState<List<CommunityPack>>> =
        if (currentUserId.isNullOrBlank()) {
            flowOf<CloudUiState<List<CommunityPack>>>(CloudUiState.Success(emptyList()))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Success(emptyList()))
        } else {
            cloudRepository.observeCommunityPacks(currentUserId)
                .map<List<CommunityPack>, CloudUiState<List<CommunityPack>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing community packs", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load Community Packs"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    private val _hardwareStatus = MutableStateFlow(hardwareProbe.captureSnapshot())
    val hardwareStatus: StateFlow<HardwareStatusSnapshot> = _hardwareStatus.asStateFlow()

    // Infrared Studio State
    private val _lastIrResult = MutableStateFlow<IrTransmitResult?>(null)
    val lastIrResult: StateFlow<IrTransmitResult?> = _lastIrResult.asStateFlow()

    private val _sweepState = MutableStateFlow(PowerSweepState())
    val sweepState: StateFlow<PowerSweepState> = _sweepState.asStateFlow()
    private var sweepJob: Job? = null

    // NFC Inspector State
    private val _latestScannedTag = MutableStateFlow<ScannedNfcTag?>(null)
    val latestScannedTag: StateFlow<ScannedNfcTag?> = _latestScannedTag.asStateFlow()

    private val _nfcNotice = MutableStateFlow<String?>(null)
    val nfcNotice: StateFlow<String?> = _nfcNotice.asStateFlow()

    // BLE & HID Remote State
    val bleIsScanning: StateFlow<Boolean> = bleEngine.isScanning
    val bleDevices: StateFlow<List<BleDeviceItem>> = bleEngine.devices
    val bleScanError: StateFlow<String?> = bleEngine.scanError
    val bleGattState: StateFlow<GattInspectionState> = bleEngine.gattState
    val hidRemoteState: StateFlow<HidRemoteState> = bleHidEngine.hidState

    // Network (LAN + Online) & USB Lab State
    private val _usbDevices = MutableStateFlow<List<UsbPeripheralInfo>>(emptyList())
    val usbDevices: StateFlow<List<UsbPeripheralInfo>> = _usbDevices.asStateFlow()

    private val _lanProbeReport = MutableStateFlow<LanProbeReport?>(null)
    val lanProbeReport: StateFlow<LanProbeReport?> = _lanProbeReport.asStateFlow()

    private val _isProbingLan = MutableStateFlow(false)
    val isProbingLan: StateFlow<Boolean> = _isProbingLan.asStateFlow()

    private val _onlineReport = MutableStateFlow<OnlineDiagnosticReport?>(null)
    val onlineReport: StateFlow<OnlineDiagnosticReport?> = _onlineReport.asStateFlow()

    private val _isInspectingOnline = MutableStateFlow(false)
    val isInspectingOnline: StateFlow<Boolean> = _isInspectingOnline.asStateFlow()

    private val _onlinePresetTarget = MutableStateFlow("cloudflare.com")
    val onlinePresetTarget: StateFlow<String> = _onlinePresetTarget.asStateFlow()

    val outboundConnectionLog: StateFlow<List<OutboundConnectionEntry>> = onlineNetEngine.connectionLog

    // Feedback Toasts
    private val _companionToast = MutableStateFlow<String?>(null)
    val companionToast: StateFlow<String?> = _companionToast.asStateFlow()
    private var chirpToastJob: Job? = null
    private var hydratedFromCloud = false

    private val _cloudNotice = MutableStateFlow<String?>(null)
    val cloudNotice: StateFlow<String?> = _cloudNotice.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureBuiltInIrSignalsSeeded()
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                val local = preferences.companionState.first()
                cloudRepository.ensureUserProfile(
                    userId = uid,
                    companionName = local.name,
                    xp = local.xp.toLong(),
                    irTransmits = local.irTransmits.toLong(),
                    nfcReads = local.nfcReads.toLong(),
                    bleScans = local.bleScans.toLong(),
                    netProbes = local.lanProbes.toLong(),
                    darkTheme = local.darkTheme
                )
            }
        }
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                cloudProfileState.collect { state ->
                    if (!hydratedFromCloud && state is CloudUiState.Success && state.data != null) {
                        hydratedFromCloud = true
                        val remote = state.data
                        preferences.hydrateFromCloud(
                            companionName = remote.companionName,
                            xp = remote.xp.toInt(),
                            irTransmits = remote.irTransmits.toInt(),
                            nfcReads = remote.nfcReads.toInt(),
                            bleScans = remote.bleScans.toInt(),
                            lanProbes = remote.netProbes.toInt(),
                            darkTheme = remote.darkTheme
                        )
                    }
                }
            }
        }
        refreshHardwareStatus()
    }

    fun dismissCloudNotice() {
        _cloudNotice.value = null
    }

    fun refreshHardwareStatus() {
        _hardwareStatus.value = hardwareProbe.captureSnapshot()
        _usbDevices.value = networkUsbEngine.inspectUsbBus()
        bleHidEngine.refreshBondedHosts()
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkTheme(enabled)
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                cloudRepository.updateUserProfile(uid, darkTheme = enabled)
            }
        }
    }

    fun toggleDeveloperMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDeveloperMode(enabled)
        }
    }

    fun updateCompanionName(name: String) {
        viewModelScope.launch {
            preferences.setCompanionName(name)
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                cloudRepository.updateUserProfile(uid, companionName = name)
            }
        }
    }

    fun chirpCompanion() {
        chirpToastJob?.cancel()
        chirpToastJob = viewModelScope.launch {
            preferences.chirpCompanion()
            val updated = preferences.companionState.first()
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                cloudRepository.updateUserProfile(uid, xp = updated.xp.toLong())
                _companionToast.value = "Chirp! +3 XP — Synced to your Cloud Profile."
            } else {
                _companionToast.value = "Chirp! +3 XP — Stored locally on this device."
            }
            delay(2200)
            _companionToast.value = null
        }
    }

    private fun syncCountersToCloud() {
        val uid = currentUserId
        if (uid.isNullOrBlank()) return
        viewModelScope.launch {
            val state = preferences.companionState.first()
            cloudRepository.updateUserProfile(
                userId = uid,
                xp = state.xp.toLong(),
                irTransmits = state.irTransmits.toLong(),
                nfcReads = state.nfcReads.toLong(),
                bleScans = state.bleScans.toLong(),
                netProbes = state.lanProbes.toLong()
            )
        }
    }

    // --- Cloud Vault & Community Pack Actions ---

    fun publishCommunityPack(
        title: String,
        description: String,
        packType: String,
        category: String,
        protocol: String,
        frequencyHz: Int,
        payloadData: String
    ) {
        if (!isSignedIn) {
            _cloudNotice.value = "Sign in with Google to publish Community Packs."
            return
        }
        viewModelScope.launch {
            val result = cloudRepository.publishCommunityPack(
                authorName = currentUserDisplayName,
                title = title,
                description = description,
                packType = packType,
                category = category,
                protocol = protocol,
                frequencyHz = frequencyHz,
                payloadData = payloadData
            )
            _cloudNotice.value = if (result.isSuccess) {
                "Published \"$title\" to Community Packs!"
            } else {
                "Publish failed: ${result.exceptionOrNull()?.localizedMessage ?: "check fields"}"
            }
        }
    }

    fun importCommunityPack(pack: CommunityPack) {
        viewModelScope.launch {
            when (pack.packType) {
                "IR_SIGNAL", "IR_MACRO" -> {
                    val err = saveCustomIrSignal(
                        remoteName = "Community: ${pack.category}",
                        category = pack.category,
                        buttonLabel = pack.title.take(24),
                        protocol = pack.protocol,
                        frequencyHz = pack.frequencyHz.toInt().coerceAtLeast(38000),
                        rawOrProntoInput = pack.payloadData
                    )
                    if (err != null) {
                        _cloudNotice.value = "Import error: $err"
                        return@launch
                    }
                    cloudRepository.incrementCommunityPackImport(pack.id)
                    _cloudNotice.value = "Imported \"${pack.title}\" into your Infrared Studio!"
                }
                "NET_PRESET" -> {
                    _onlinePresetTarget.value = pack.payloadData.trim()
                    cloudRepository.incrementCommunityPackImport(pack.id)
                    _cloudNotice.value = "Loaded \"${pack.payloadData.trim()}\" into Online Web Lab!"
                }
            }
        }
    }

    fun deleteCommunityPack(packId: String) {
        viewModelScope.launch {
            val result = cloudRepository.deleteCommunityPack(packId)
            _cloudNotice.value = if (result.isSuccess) {
                "Deleted your community pack."
            } else {
                "Delete failed: ${result.exceptionOrNull()?.localizedMessage ?: "error"}"
            }
        }
    }

    fun syncLocalVaultToCloud() {
        if (!isSignedIn) {
            _cloudNotice.value = "Sign in with Google to sync your private Cloud Vault."
            return
        }
        viewModelScope.launch {
            val existingCloud = (cloudVaultState.value as? CloudUiState.Success)?.data.orEmpty()
            val existingKeys = existingCloud.mapTo(HashSet()) { item ->
                "${item.itemType}|${item.title}|${item.subtitle}|${item.payload}"
            }

            var synced = 0
            var skipped = 0

            val customIr = irSignals.value.filter { !it.isBuiltIn }
            customIr.forEach { sig ->
                val key = "IR_SIGNAL|${sig.buttonLabel}|${sig.remoteName}|${sig.patternCsv}"
                if (existingKeys.add(key)) {
                    val res = cloudRepository.saveVaultItem(
                        itemType = "IR_SIGNAL",
                        title = sig.buttonLabel,
                        subtitle = sig.remoteName,
                        category = sig.category,
                        protocol = sig.protocol,
                        frequencyHz = sig.frequencyHz,
                        payload = sig.patternCsv
                    )
                    if (res.isSuccess) synced++
                } else {
                    skipped++
                }
            }
            nfcTags.value.forEach { tag ->
                val payload = tag.rawHexDump.ifEmpty { tag.uidHex }
                val key = "NFC_TAG|${tag.label}|${tag.uidHex}|$payload"
                if (existingKeys.add(key)) {
                    val res = cloudRepository.saveVaultItem(
                        itemType = "NFC_TAG",
                        title = tag.label,
                        subtitle = tag.uidHex,
                        category = tag.category,
                        protocol = tag.techList.ifEmpty { "NFC" },
                        frequencyHz = 0,
                        payload = payload,
                        notes = tag.notes
                    )
                    if (res.isSuccess) synced++
                } else {
                    skipped++
                }
            }
            bleBookmarks.value.forEach { bm ->
                val payload = bm.servicesSummary.ifEmpty { bm.address }
                val key = "BLE_BOOKMARK|${bm.name}|${bm.address}|$payload"
                if (existingKeys.add(key)) {
                    val res = cloudRepository.saveVaultItem(
                        itemType = "BLE_BOOKMARK",
                        title = bm.name,
                        subtitle = bm.address,
                        category = bm.manufacturer,
                        protocol = "BLE",
                        frequencyHz = 0,
                        payload = payload,
                        notes = bm.notes
                    )
                    if (res.isSuccess) synced++
                } else {
                    skipped++
                }
            }
            _cloudNotice.value = when {
                synced > 0 && skipped > 0 -> "Synced $synced new item(s) to Cloud Vault ($skipped already backed up)."
                synced > 0 -> "Synced $synced new item(s) to your private Cloud Vault!"
                skipped > 0 -> "All $skipped local item(s) are already backed up in your Cloud Vault."
                else -> "Add a custom IR signal, scan an NFC tag, or bookmark a BLE device first to sync."
            }
        }
    }

    fun restoreCloudItemToLocal(item: CloudVaultItem) {
        viewModelScope.launch {
            when (item.itemType) {
                "IR_SIGNAL" -> {
                    val targetRemote = item.subtitle.ifEmpty { "Cloud Remote" }
                    val alreadyLocal = irSignals.value.any {
                        !it.isBuiltIn && it.remoteName == targetRemote && it.buttonLabel == item.title && it.patternCsv == item.payload
                    }
                    if (alreadyLocal) {
                        _cloudNotice.value = "IR signal \"${item.title}\" is already in your local Infrared Studio."
                        return@launch
                    }
                    repository.saveIrSignal(
                        IrSignalEntity(
                            remoteName = targetRemote,
                            category = item.category,
                            buttonLabel = item.title,
                            protocol = item.protocol,
                            frequencyHz = item.frequencyHz.toInt().coerceAtLeast(38000),
                            patternCsv = item.payload,
                            isBuiltIn = false
                        )
                    )
                    _cloudNotice.value = "Restored IR signal \"${item.title}\" to Infrared Studio."
                }
                "NFC_TAG" -> {
                    val uid = item.subtitle.ifEmpty { "UNKNOWN" }
                    val alreadyLocal = nfcTags.value.any { it.uidHex == uid && it.label == item.title }
                    if (alreadyLocal) {
                        _cloudNotice.value = "NFC tag \"${item.title}\" is already in your local vault."
                        return@launch
                    }
                    repository.saveNfcTag(
                        NfcTagEntity(
                            label = item.title,
                            category = item.category,
                            uidHex = uid,
                            techList = item.protocol,
                            atqaHex = "Cloud",
                            sakHex = "Cloud",
                            ndefSummary = item.notes ?: "",
                            rawHexDump = item.payload,
                            notes = item.notes ?: ""
                        )
                    )
                    _cloudNotice.value = "Restored NFC tag \"${item.title}\" to local vault."
                }
                "BLE_BOOKMARK" -> {
                    repository.saveBleBookmark(
                        BleBookmarkEntity(
                            address = item.subtitle.ifEmpty { item.id },
                            name = item.title,
                            manufacturer = item.category,
                            lastRssi = -65,
                            servicesSummary = item.payload,
                            notes = item.notes ?: ""
                        )
                    )
                    _cloudNotice.value = "Restored BLE bookmark \"${item.title}\" locally."
                }
            }
        }
    }

    fun deleteCloudVaultItem(itemId: String) {
        viewModelScope.launch {
            val res = cloudRepository.deleteVaultItem(itemId)
            if (res.isFailure) {
                _cloudNotice.value = "Delete failed: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    // --- Infrared Actions ---

    fun transmitIrSignal(signal: IrSignalEntity) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val pattern = IrEngine.parsePatternCsv(signal.patternCsv)
                irEngine.transmit(
                    frequencyHz = signal.frequencyHz,
                    pattern = pattern,
                    label = "${signal.remoteName} • ${signal.buttonLabel}"
                )
            }
            _lastIrResult.value = result
            preferences.recordIrTransmit()
            syncCountersToCloud()
        }
    }

    fun startUniversalPowerSweep() {
        val powerSignals = irSignals.value.filter { it.buttonLabel.equals("Power", ignoreCase = true) }
        if (powerSignals.isEmpty()) return
        sweepJob?.cancel()
        sweepJob = viewModelScope.launch {
            _sweepState.value = PowerSweepState(
                isRunning = true,
                currentIndex = 0,
                totalCount = powerSignals.size,
                currentLabel = powerSignals.first().remoteName
            )
            powerSignals.forEachIndexed { idx, sig ->
                _sweepState.value = PowerSweepState(
                    isRunning = true,
                    currentIndex = idx + 1,
                    totalCount = powerSignals.size,
                    currentLabel = "${sig.remoteName} (${sig.protocol})"
                )
                val result = withContext(Dispatchers.IO) {
                    val pattern = IrEngine.parsePatternCsv(sig.patternCsv)
                    irEngine.transmit(
                        sig.frequencyHz,
                        pattern,
                        "Sweep: ${sig.remoteName} Power"
                    )
                }
                _lastIrResult.value = result
                delay(420)
            }
            preferences.recordIrTransmit(xpDelta = 15)
            syncCountersToCloud()
            _sweepState.value = PowerSweepState(isRunning = false)
        }
    }

    fun stopUniversalPowerSweep() {
        sweepJob?.cancel()
        _sweepState.value = PowerSweepState(isRunning = false)
    }

    fun saveCustomIrSignal(
        remoteName: String,
        category: String,
        buttonLabel: String,
        protocol: String,
        frequencyHz: Int,
        rawOrProntoInput: String
    ): String? {
        val trimmed = rawOrProntoInput.trim()
        val (resolvedFreq, pattern) = if (trimmed.startsWith("0000", ignoreCase = true)) {
            val parsed = IrEngine.parseProntoHex(trimmed)
                ?: return "Invalid Pronto Hex format (expected space-separated 4-digit hex starting with 0000)."
            parsed.first to parsed.second
        } else {
            val parsed = IrEngine.parsePatternCsv(trimmed)
            if (parsed.size < 4) {
                return "Provide at least 4 positive microsecond durations (e.g. 9000,4500,560,560) or Pronto Hex."
            }
            frequencyHz.coerceIn(20000, 60000) to parsed
        }

        viewModelScope.launch {
            repository.saveIrSignal(
                IrSignalEntity(
                    remoteName = remoteName.trim().ifEmpty { "Custom Remote" },
                    category = category.trim().ifEmpty { "Custom" },
                    buttonLabel = buttonLabel.trim().ifEmpty { "Signal" },
                    protocol = if (trimmed.startsWith("0000", ignoreCase = true)) "Pronto" else protocol.ifEmpty { "RAW" },
                    frequencyHz = resolvedFreq,
                    patternCsv = IrEngine.formatPatternCsv(pattern),
                    isBuiltIn = false
                )
            )
            preferences.recordIrTransmit(xpDelta = 12)
            syncCountersToCloud()
        }
        return null
    }

    fun deleteCustomIrSignal(id: Long) {
        viewModelScope.launch { repository.deleteCustomIrSignal(id) }
    }

    fun saveIrMacro(name: String, description: String, signalIds: List<Long>, delayMs: Int) {
        if (signalIds.isEmpty()) return
        viewModelScope.launch {
            repository.saveIrMacro(
                IrMacroEntity(
                    name = name.trim().ifEmpty { "IR Macro" },
                    description = description.trim().ifEmpty { "${signalIds.size}-step sequence" },
                    signalIdsCsv = signalIds.joinToString(","),
                    delayMs = delayMs.coerceIn(150, 3000)
                )
            )
        }
    }

    fun runIrMacro(macro: IrMacroEntity) {
        val ids = macro.signalIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
        val map = irSignals.value.associateBy { it.id }
        val steps = ids.mapNotNull { map[it] }
        if (steps.isEmpty()) return
        sweepJob?.cancel()
        sweepJob = viewModelScope.launch {
            _sweepState.value = PowerSweepState(
                isRunning = true,
                currentIndex = 0,
                totalCount = steps.size,
                currentLabel = macro.name
            )
            steps.forEachIndexed { idx, sig ->
                _sweepState.value = PowerSweepState(
                    isRunning = true,
                    currentIndex = idx + 1,
                    totalCount = steps.size,
                    currentLabel = "${macro.name}: ${sig.buttonLabel}"
                )
                val result = withContext(Dispatchers.IO) {
                    val pattern = IrEngine.parsePatternCsv(sig.patternCsv)
                    irEngine.transmit(sig.frequencyHz, pattern, "${macro.name} • ${sig.buttonLabel}")
                }
                _lastIrResult.value = result
                delay(macro.delayMs.toLong())
            }
            preferences.recordIrTransmit(xpDelta = 12)
            syncCountersToCloud()
            _sweepState.value = PowerSweepState(isRunning = false)
        }
    }

    fun deleteIrMacro(id: Long) {
        viewModelScope.launch { repository.deleteIrMacro(id) }
    }

    // --- NFC Actions ---

    fun onNfcTagDiscovered(tag: Tag) {
        viewModelScope.launch {
            val parsed = nfcEngine.parseTag(tag)
            _latestScannedTag.value = parsed
            _nfcNotice.value = "Captured tag UID ${parsed.uidHex}"
            preferences.recordNfcRead()
            syncCountersToCloud()
        }
    }

    fun saveScannedTagToVault(label: String, category: String, notes: String) {
        val scanned = _latestScannedTag.value ?: return
        viewModelScope.launch {
            val cleanLabel = label.trim().ifEmpty { "NFC Tag ${scanned.uidHex.take(8)}" }
            val cleanCat = category.trim().ifEmpty { "Smart Tag" }
            repository.saveNfcTag(
                NfcTagEntity(
                    label = cleanLabel,
                    category = cleanCat,
                    uidHex = scanned.uidHex,
                    techList = scanned.techList.joinToString(", "),
                    atqaHex = scanned.atqaHex,
                    sakHex = scanned.sakHex,
                    ndefSummary = scanned.ndefRecords.joinToString("\n"),
                    rawHexDump = scanned.rawHexDump,
                    notes = notes.trim()
                )
            )
            if (isSignedIn) {
                cloudRepository.saveVaultItem(
                    itemType = "NFC_TAG",
                    title = cleanLabel,
                    subtitle = scanned.uidHex,
                    category = cleanCat,
                    protocol = scanned.techList.joinToString(", ").ifEmpty { "NFC" },
                    frequencyHz = 0,
                    payload = scanned.rawHexDump.ifEmpty { scanned.uidHex },
                    notes = notes.trim()
                )
                _nfcNotice.value = "Saved locally and synced to your Cloud Vault."
            } else {
                _nfcNotice.value = "Saved to your local NFC vault."
            }
        }
    }

    fun deleteNfcTag(id: Long) {
        viewModelScope.launch { repository.deleteNfcTag(id) }
    }

    // --- BLE & HID Actions ---

    fun startBleScan() {
        val started = bleEngine.startScan()
        if (started) {
            viewModelScope.launch {
                preferences.recordBleScan()
                syncCountersToCloud()
            }
        }
        refreshHardwareStatus()
    }

    fun stopBleScan() = bleEngine.stopScan()

    fun inspectBleGatt(device: BleDeviceItem) = bleEngine.inspectGatt(device)

    fun closeBleGatt() = bleEngine.disconnectGatt()

    fun toggleBleBookmark(device: BleDeviceItem, alreadySaved: Boolean) {
        viewModelScope.launch {
            if (alreadySaved) {
                repository.deleteBleBookmark(device.address)
            } else {
                repository.saveBleBookmark(
                    BleBookmarkEntity(
                        address = device.address,
                        name = device.name,
                        manufacturer = device.manufacturer,
                        lastRssi = device.rssi,
                        servicesSummary = device.serviceUuids.joinToString(", ").ifEmpty { "No advertised UUIDs" }
                    )
                )
            }
        }
    }

    fun deleteBleBookmark(address: String) {
        viewModelScope.launch { repository.deleteBleBookmark(address) }
    }

    fun registerHidRemote() = bleHidEngine.registerHidProfile()

    fun connectHidHost(address: String) = bleHidEngine.connectHost(address)

    fun disconnectHidHost() = bleHidEngine.disconnectHost()

    fun sendHidKey(usageCode: Byte, label: String) {
        bleHidEngine.sendKey(usageCode, label)
    }

    fun sendHidMedia(bitMask: Byte, label: String) {
        bleHidEngine.sendMediaControl(bitMask, label)
    }

    // --- LAN, Online Web Lab & USB Actions ---

    fun probeLocalLanHost(ip: String) {
        viewModelScope.launch {
            _isProbingLan.value = true
            val report = networkUsbEngine.probeLocalHost(ip)
            _lanProbeReport.value = report
            _isProbingLan.value = false
            if (report.blockedReason == null) {
                preferences.recordLanProbe()
                syncCountersToCloud()
            }
        }
    }

    fun inspectOnlineHost(hostInput: String) {
        viewModelScope.launch {
            _isInspectingOnline.value = true
            _onlinePresetTarget.value = hostInput.trim()
            val report = onlineNetEngine.inspectOnlineTarget(hostInput)
            _onlineReport.value = report
            _isInspectingOnline.value = false
            if (report.errorMessage == null) {
                preferences.recordLanProbe(xpDelta = 12)
                syncCountersToCloud()
            }
        }
    }

    fun clearOutboundLog() = onlineNetEngine.clearLog()

    override fun onCleared() {
        super.onCleared()
        sweepJob?.cancel()
        chirpToastJob?.cancel()
        bleEngine.stopScan()
        bleEngine.disconnectGatt()
        bleHidEngine.shutdown()
    }

    companion object {
        private const val TAG = "DolphyViewModel"

        fun factory(
            application: Application,
            currentUserId: String?,
            currentUserDisplayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val databaseId = application.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val localDb = DolphyDatabase.getInstance(application)
                val irEngine = IrEngine(application)
                val nfcEngine = NfcEngine(application)
                val bleEngine = BleEngine(application)
                val bleHidEngine = BleHidEngine(application)
                val networkUsbEngine = NetworkUsbEngine(application)
                val onlineNetEngine = OnlineNetEngine()
                val hardwareProbe = HardwareProbe(application, irEngine, nfcEngine, bleEngine, networkUsbEngine)
                DolphyViewModel(
                    currentUserId = currentUserId,
                    currentUserDisplayName = currentUserDisplayName,
                    repository = DolphyRepository(localDb.dolphyDao()),
                    cloudRepository = CloudVaultRepository(firestore),
                    preferences = CompanionPreferences(application),
                    irEngine = irEngine,
                    nfcEngine = nfcEngine,
                    bleEngine = bleEngine,
                    bleHidEngine = bleHidEngine,
                    networkUsbEngine = networkUsbEngine,
                    onlineNetEngine = onlineNetEngine,
                    hardwareProbe = hardwareProbe
                )
            }
        }
    }
}
