package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.IrMacroEntity
import com.example.data.local.IrSignalEntity
import com.example.hardware.IrHardwareInfo
import com.example.hardware.IrTransmitResult
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.IrWaveformCanvas
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.PowerSweepState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfraredScreen(
    developerMode: Boolean,
    irHardwareInfo: IrHardwareInfo,
    signals: List<IrSignalEntity>,
    macros: List<IrMacroEntity>,
    lastResult: IrTransmitResult?,
    sweepState: PowerSweepState,
    onTransmitSignal: (IrSignalEntity) -> Unit,
    onStartPowerSweep: () -> Unit,
    onStopPowerSweep: () -> Unit,
    onSaveCustomSignal: (String, String, String, String, Int, String) -> String?,
    onDeleteCustomSignal: (Long) -> Unit,
    onSaveMacro: (String, String, List<Long>, Int) -> Unit,
    onRunMacro: (IrMacroEntity) -> Unit,
    onDeleteMacro: (Long) -> Unit
) {
    val remoteNames = remember(signals) {
        signals.map { it.remoteName }.distinct()
    }
    var selectedRemote by remember { mutableStateOf("") }
    var pendingRemoteSelection by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(remoteNames, pendingRemoteSelection) {
        val pending = pendingRemoteSelection
        if (pending != null && pending in remoteNames) {
            selectedRemote = pending
            pendingRemoteSelection = null
        } else if (selectedRemote.isEmpty() || (remoteNames.isNotEmpty() && selectedRemote !in remoteNames)) {
            selectedRemote = remoteNames.firstOrNull() ?: "Samsung TV"
        }
    }

    var showAddSignalDialog by remember { mutableStateOf(false) }
    var showAddMacroDialog by remember { mutableStateOf(false) }

    val currentRemoteSignals = remember(signals, selectedRemote) {
        signals.filter { it.remoteName == selectedRemote }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Hardware Status
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (developerMode) stringResource(R.string.ir_title) else "TV & Device Remote",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (developerMode) {
                                irHardwareInfo.frequencyRangesLabel
                            } else {
                                "Pick a device below and tap any button to control it."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (irHardwareInfo.hasEmitter) "IR READY" else "PREVIEW MODE",
                        dotColor = if (irHardwareInfo.hasEmitter) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                    )
                }
            }

            // Live Waveform Oscilloscope Card (Dev Mode) or Simple Status Pill (Simple Mode)
            if (developerMode) {
                item {
                    GlassPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = stringResource(R.string.ir_waveform_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (lastResult != null) {
                            IrWaveformCanvas(
                                pattern = lastResult.pattern,
                                frequencyHz = lastResult.frequencyHz
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = lastResult.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lastResult.transmittedHardware) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                }
                            )
                        } else {
                            Text(
                                text = "Tap any remote button below to transmit via Android ConsumerIrManager and inspect its microsecond carrier waveform.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (lastResult != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = lastResult.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Universal Power Sweep Card
            item {
                GlassPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ir_power_sweep),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (sweepState.isRunning) {
                                    "Sending ${sweepState.currentLabel} (${sweepState.currentIndex}/${sweepState.totalCount})"
                                } else {
                                    "Cycles through all saved TV, Projector & LED Power codes."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        if (sweepState.isRunning) {
                            Button(
                                onClick = onStopPowerSweep,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.testTag("ir_stop_sweep_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop")
                            }
                        } else {
                            Button(
                                onClick = onStartPowerSweep,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("ir_power_sweep_button")
                            ) {
                                Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sweep")
                            }
                        }
                    }
                    if (sweepState.isRunning && sweepState.totalCount > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { sweepState.currentIndex.toFloat() / sweepState.totalCount.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.secondary,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            // Remote Selector Chips
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(remoteNames) { name ->
                        FilterChip(
                            selected = selectedRemote == name,
                            onClick = { selectedRemote = name },
                            label = { Text(name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.SettingsRemote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("ir_remote_chip_${name.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            // Tactile Remote Keypad Panel
            item {
                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedRemote,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (developerMode) {
                            val proto = currentRemoteSignals.firstOrNull()?.protocol ?: "RAW"
                            val khz = (currentRemoteSignals.firstOrNull()?.frequencyHz ?: 38000) / 1000
                            Text(
                                text = "$proto • $khz kHz",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        maxItemsInEachRow = 3
                    ) {
                        currentRemoteSignals.forEach { signal ->
                            val isPower = signal.buttonLabel.equals("Power", ignoreCase = true)
                            val tileBg = if (isPower) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            val tileFg = if (isPower) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onTransmitSignal(signal) }
                                    .testTag("ir_button_${signal.buttonLabel.lowercase().replace(" ", "_")}"),
                                shape = RoundedCornerShape(14.dp),
                                color = tileBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPower) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isPower) {
                                            Icon(
                                                imageVector = Icons.Filled.PowerSettingsNew,
                                                contentDescription = stringResource(R.string.cd_transmit),
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = signal.buttonLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = tileFg,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = if (!signal.isBuiltIn) Modifier.weight(1f) else Modifier
                                        )
                                        if (!signal.isBuiltIn) {
                                            IconButton(
                                                onClick = { onDeleteCustomSignal(signal.id) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("ir_delete_custom_${signal.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_delete),
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Safe Declarative IR Macros Section (clean alternative to dynamic scripts)
            item {
                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (developerMode) "Safe IR Macros" else "Quick Routines",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (developerMode) {
                                    "Declarative multi-button sequences stored locally (zero code execution)."
                                } else {
                                    "Combine multiple remote buttons into a single 1-tap shortcut."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddMacroDialog = true },
                            modifier = Modifier.testTag("ir_new_macro_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New")
                        }
                    }
                    if (macros.isEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No routines yet — chain buttons like Power + Source + Vol + into one tap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            macros.forEach { macro ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = macro.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (developerMode) "${macro.description} • ${macro.delayMs} ms gap" else macro.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onRunMacro(macro) }) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Run macro",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteMacro(macro.id) }) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB to add custom RAW / Pronto Hex IR signal (Dev Mode)
        if (developerMode) {
            FloatingActionButton(
                onClick = { showAddSignalDialog = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("ir_add_custom_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.ir_custom_signal)
                )
            }
        }
    }

    if (developerMode && showAddSignalDialog) {
        AddCustomIrDialog(
            onDismiss = { showAddSignalDialog = false },
            onSave = { remote, cat, btn, proto, freq, raw ->
                val error = onSaveCustomSignal(remote, cat, btn, proto, freq, raw)
                if (error == null) {
                    val target = remote.trim().ifEmpty { "Custom Remote" }
                    pendingRemoteSelection = target
                    selectedRemote = target
                    showAddSignalDialog = false
                }
                error
            }
        )
    }

    if (showAddMacroDialog) {
        AddIrMacroDialog(
            availableSignals = signals,
            onDismiss = { showAddMacroDialog = false },
            onSave = { name, desc, ids ->
                onSaveMacro(name, desc, ids, 380)
                showAddMacroDialog = false
            }
        )
    }
}

@Composable
private fun AddCustomIrDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Int, String) -> String?
) {
    var remoteName by remember { mutableStateOf("Custom Remote") }
    var buttonLabel by remember { mutableStateOf("Power") }
    var frequencyText by remember { mutableStateOf("38000") }
    var patternInput by remember { mutableStateOf("9000,4500,560,560,560,1690,560,560,560,40000") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ir_custom_signal)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = remoteName,
                    onValueChange = { remoteName = it },
                    label = { Text("Remote Group Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ir_dialog_remote_input")
                )
                OutlinedTextField(
                    value = buttonLabel,
                    onValueChange = { buttonLabel = it },
                    label = { Text("Button Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ir_dialog_button_input")
                )
                OutlinedTextField(
                    value = frequencyText,
                    onValueChange = { frequencyText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Carrier Frequency (Hz)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = patternInput,
                    onValueChange = { patternInput = it },
                    label = { Text("Raw µs CSV or Pronto Hex (0000 ...)") },
                    minLines = 3,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("ir_dialog_pattern_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val freq = frequencyText.toIntOrNull() ?: 38000
                    errorText = onSave(remoteName, "Custom", buttonLabel, "RAW", freq, patternInput)
                },
                modifier = Modifier.testTag("ir_dialog_save_button")
            ) {
                Text("Save Signal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddIrMacroDialog(
    availableSignals: List<IrSignalEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, List<Long>) -> Unit
) {
    var name by remember { mutableStateOf("Movie Night") }
    val selectedIds = remember { mutableStateListOf<Long>() }
    val remotes = remember(availableSignals) { listOf("All") + availableSignals.map { it.remoteName }.distinct() }
    var filterRemote by remember { mutableStateOf("All") }
    val visibleSignals = remember(availableSignals, filterRemote) {
        if (filterRemote == "All") availableSignals else availableSignals.filter { it.remoteName == filterRemote }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Safe IR Macro") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Macro Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(remotes) { remote ->
                        FilterChip(
                            selected = filterRemote == remote,
                            onClick = { filterRemote = remote },
                            label = { Text(remote, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(
                    text = "Tap signals in order (${selectedIds.size} selected):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier.height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleSignals, key = { it.id }) { sig ->
                        val isPicked = selectedIds.contains(sig.id)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (isPicked) selectedIds.remove(sig.id) else selectedIds.add(sig.id)
                                },
                            color = if (isPicked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${sig.remoteName} • ${sig.buttonLabel}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (isPicked) {
                                    Text(
                                        text = "#${selectedIds.indexOf(sig.id) + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val desc = "${selectedIds.size} local IR steps"
                    onSave(name, desc, selectedIds.toList())
                },
                enabled = selectedIds.isNotEmpty()
            ) {
                Text("Save Macro")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
