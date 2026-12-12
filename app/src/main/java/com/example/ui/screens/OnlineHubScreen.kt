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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.data.local.IrSignalEntity
import com.example.data.remote.CloudUiState
import com.example.data.remote.CloudVaultItem
import com.example.data.remote.CommunityPack
import com.example.ui.components.GlassPanelCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun OnlineHubScreen(
    isSignedIn: Boolean,
    currentUserId: String?,
    localIrSignals: List<IrSignalEntity>,
    communityPacksState: CloudUiState<List<CommunityPack>>,
    cloudVaultState: CloudUiState<List<CloudVaultItem>>,
    cloudNotice: String?,
    onDismissNotice: () -> Unit,
    onImportCommunityPack: (CommunityPack) -> Unit,
    onPublishCommunityPack: (String, String, String, String, String, Int, String) -> Unit,
    onDeleteCommunityPack: (String) -> Unit,
    onSyncLocalVaultToCloud: () -> Unit,
    onRestoreCloudItem: (CloudVaultItem) -> Unit,
    onDeleteCloudVaultItem: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var selectedSection by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showPublishDialog by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Online Signal Hub",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Data-only community packs & private Cloud Vault sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (isSignedIn) "CLOUD LIVE" else "LOCAL MODE",
                        dotColor = if (isSignedIn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (!isSignedIn) {
                item {
                    GlassPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Sign in to unlock Cloud Hub",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "You're currently using Floppy in Local Mode. All local tools (IR Remote, NFC, BLE, Bluetooth HID, LAN/Web Lab & USB OTG) work without signing in. Sign in with Google to back up your private Cloud Vault and import or publish Community Signal Packs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (signInError != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = signInError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                signInError = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = { isSigningIn = false },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        signInError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            enabled = !isSigningIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("online_google_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Signing in...")
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Google")
                            }
                        }
                    }
                }
            } else {
                if (cloudNotice != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cloudNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissNotice,
                                    modifier = Modifier.testTag("cloud_notice_dismiss_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss notice",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedSection == 0,
                            onClick = { selectedSection = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            icon = { Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("online_segment_community")
                        ) {
                            Text("Community Packs")
                        }
                        SegmentedButton(
                            selected = selectedSection == 1,
                            onClick = { selectedSection = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            icon = { Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("online_segment_vault")
                        ) {
                            Text("My Cloud Vault")
                        }
                    }
                }

                if (selectedSection == 0) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Filter packs by TV, NEC, DNS, protocol...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("community_search_input")
                        )
                    }

                when (communityPacksState) {
                    is CloudUiState.Loading -> {
                        item {
                            GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Text("Loading verified community signal packs...")
                                }
                            }
                        }
                    }
                    is CloudUiState.Error -> {
                        item {
                            GlassPanelCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorder = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = "Could not load community packs",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = communityPacksState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is CloudUiState.Success -> {
                        val filtered = communityPacksState.data.filter { pack ->
                            searchQuery.isBlank() ||
                                pack.title.contains(searchQuery, ignoreCase = true) ||
                                pack.protocol.contains(searchQuery, ignoreCase = true) ||
                                pack.category.contains(searchQuery, ignoreCase = true) ||
                                pack.description.contains(searchQuery, ignoreCase = true)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Hub,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "No community packs published yet",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Tap + to publish the first safe, declarative IR signal or online diagnostic preset for the community!",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(filtered, key = { it.id }) { pack ->
                                CommunityPackCard(
                                    pack = pack,
                                    isAuthor = pack.authorId == currentUserId,
                                    onImport = { onImportCommunityPack(pack) },
                                    onDelete = { onDeleteCommunityPack(pack.id) }
                                )
                            }
                        }
                    }
                }
            } else {
                // Personal Cloud Vault Sync Section
                item {
                    GlassPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Private Cloud Backup",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Push your custom local IR signals, NFC tags, and BLE bookmarks securely to your private Firestore vault.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = onSyncLocalVaultToCloud,
                                modifier = Modifier.testTag("cloud_sync_local_button")
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync Up")
                            }
                        }
                    }
                }

                when (cloudVaultState) {
                    is CloudUiState.Loading -> {
                        item {
                            GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Text("Syncing your private Cloud Vault...")
                                }
                            }
                        }
                    }
                    is CloudUiState.Error -> {
                        item {
                            GlassPanelCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorder = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = cloudVaultState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    is CloudUiState.Success -> {
                        val itemsList = cloudVaultState.data
                        if (itemsList.isEmpty()) {
                            item {
                                GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Your Cloud Vault is empty",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Add custom IR signals, scan NFC tags, or bookmark BLE peripherals, then tap Sync Up to keep them backed up across devices.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(itemsList, key = { it.id }) { item ->
                                CloudVaultItemCard(
                                    item = item,
                                    onRestore = { onRestoreCloudItem(item) },
                                    onDelete = { onDeleteCloudVaultItem(item.id) }
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        if (isSignedIn && selectedSection == 0) {
            FloatingActionButton(
                onClick = { showPublishDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("community_publish_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Publish Community Pack")
            }
        }
    }

    if (isSignedIn && showPublishDialog) {
        PublishCommunityPackDialog(
            localIrSignals = localIrSignals,
            onDismiss = { showPublishDialog = false },
            onPublish = { title, desc, packType, category, protocol, freq, payload ->
                onPublishCommunityPack(title, desc, packType, category, protocol, freq, payload)
                showPublishDialog = false
            }
        )
    }
}

@Composable
private fun CommunityPackCard(
    pack: CommunityPack,
    isAuthor: Boolean,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    GlassPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_pack_card_${pack.id}"),
        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pack.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "by ${pack.authorName} • ${pack.category} • ${pack.protocol}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = pack.packType.replace("_", " "),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = pack.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (pack.frequencyHz > 0) "${pack.frequencyHz / 1000} kHz • ${pack.importCount} imports" else "${pack.importCount} imports",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isAuthor) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Button(
                    onClick = onImport,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }
        }
    }
}

@Composable
private fun CloudVaultItemCard(
    item: CloudVaultItem,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    GlassPanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloud_vault_card_${item.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${item.itemType.replace("_", " ")} • ${item.subtitle} • ${item.protocol}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedButton(
                onClick = onRestore,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Restore", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PublishCommunityPackDialog(
    localIrSignals: List<IrSignalEntity>,
    onDismiss: () -> Unit,
    onPublish: (String, String, String, String, String, Int, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var packType by remember { mutableStateOf("IR_SIGNAL") }
    var category by remember { mutableStateOf("TV") }
    var protocol by remember { mutableStateOf("NEC") }
    var frequencyText by remember { mutableStateOf("38000") }
    var payloadData by remember { mutableStateOf("9000,4500,562,562,562,1687,562,562,562,40000") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val types = listOf("IR_SIGNAL" to "IR Signal", "NET_PRESET" to "Net Target")
    val irCategories = listOf("TV", "Projector", "Lighting", "Audio", "Custom")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish Declarative Pack") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    types.forEach { (key, label) ->
                        FilterChip(
                            selected = packType == key,
                            onClick = {
                                packType = key
                                if (key == "NET_PRESET") {
                                    category = "Network"
                                    protocol = "HTTPS"
                                    frequencyText = "0"
                                    payloadData = "cloudflare.com"
                                } else {
                                    category = "TV"
                                    protocol = "NEC"
                                    frequencyText = "38000"
                                    payloadData = "9000,4500,562,562,562,1687,562,562,562,40000"
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                if (packType == "IR_SIGNAL") {
                    if (localIrSignals.isNotEmpty()) {
                        Text(
                            text = "Quick-fill from saved IR signal:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(localIrSignals.take(12), key = { it.id }) { sig ->
                                FilterChip(
                                    selected = payloadData == sig.patternCsv,
                                    onClick = {
                                        title = "${sig.remoteName} ${sig.buttonLabel}".take(60)
                                        description = "Declarative ${sig.protocol} IR code (${sig.frequencyHz / 1000} kHz) for ${sig.remoteName}."
                                        category = sig.category.ifBlank { "TV" }
                                        protocol = sig.protocol.ifBlank { "RAW" }
                                        frequencyText = sig.frequencyHz.toString()
                                        payloadData = sig.patternCsv
                                        errorText = null
                                    },
                                    label = { Text("${sig.remoteName.take(10)} • ${sig.buttonLabel}", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(irCategories) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Title (3–60 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("publish_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(240) },
                    label = { Text("Description (3–240 chars)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("publish_desc_input")
                )
                OutlinedTextField(
                    value = protocol,
                    onValueChange = { protocol = it.take(40) },
                    label = { Text("Protocol (NEC / Pronto / HTTPS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = payloadData,
                    onValueChange = { payloadData = it.take(4096) },
                    label = { Text(if (packType == "IR_SIGNAL") "Raw µs CSV or Pronto Hex" else "Host / Domain (e.g. cloudflare.com)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("publish_payload_input")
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
                    if (title.trim().length < 3 || description.trim().length < 3 || payloadData.trim().isEmpty()) {
                        errorText = "Provide a title (3+ chars), description (3+ chars), and valid data payload."
                    } else {
                        val freq = frequencyText.toIntOrNull() ?: 0
                        val resolvedCategory = if (packType == "NET_PRESET") "Network" else category
                        onPublish(title, description, packType, resolvedCategory, protocol, freq, payloadData)
                    }
                },
                modifier = Modifier.testTag("publish_confirm_button")
            ) {
                Text("Publish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
