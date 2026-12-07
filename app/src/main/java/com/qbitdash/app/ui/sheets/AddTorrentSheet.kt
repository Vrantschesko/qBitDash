package com.qbitdash.app.ui.sheets

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.CategoryInfo
import com.qbitdash.app.ui.PendingIncomingTorrent
import com.qbitdash.app.ui.screens.SettingSwitchItem
import com.qbitdash.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTorrentSheet(
    initialData: PendingIncomingTorrent,
    settings: AppSettings,
    categories: Map<String, CategoryInfo>,
    availableTags: Set<String>,
    onDismiss: () -> Unit,
    onSubmit: (AddTorrentRequest) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var urlsText by rememberSaveable { mutableStateOf(initialData.magnetOrUrl) }
    val attachedFiles = remember {
        mutableStateListOf<Pair<String, ByteArray>>().apply { addAll(initialData.torrentFiles) }
    }

    val initialCategory = if (settings.rememberLastUsedCategory && categories.containsKey(settings.lastUsedCategory)) {
        settings.lastUsedCategory
    } else ""

    var selectedCategory by rememberSaveable { mutableStateOf(initialCategory) }
    var savePath by rememberSaveable {
        mutableStateOf(
            settings.defaultSavePathOverride.ifBlank {
                categories[initialCategory]?.savePath ?: ""
            }
        )
    }
    var renameText by rememberSaveable { mutableStateOf("") }
    var startPaused by rememberSaveable { mutableStateOf(settings.defaultAddStartPaused) }
    var showAdvanced by rememberSaveable { mutableStateOf(settings.autoExpandAddTorrentAdvanced) }

    var sequential by rememberSaveable { mutableStateOf(settings.defaultAddSequential) }
    var firstLastPrio by rememberSaveable { mutableStateOf(settings.defaultAddFirstLastPiecePrio) }
    var skipHashCheck by rememberSaveable { mutableStateOf(settings.defaultAddSkipHashCheck) }
    var autoTmm by rememberSaveable { mutableStateOf(settings.defaultAddAutoTmm) }
    var contentLayout by rememberSaveable { mutableStateOf(settings.defaultAddContentLayout) }
    var dlLimitKiB by rememberSaveable { mutableStateOf("") }
    var upLimitKiB by rememberSaveable { mutableStateOf("") }
    var ratioLimitStr by rememberSaveable { mutableStateOf("") }
    var seedingMinsStr by rememberSaveable { mutableStateOf("") }
    var customTagInput by rememberSaveable { mutableStateOf("") }
    val chosenTags = remember { mutableStateListOf<String>() }

    // Detect clipboard magnet if input is initially empty
    var detectedClipboardMagnet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (urlsText.isBlank() && settings.autoDetectClipboardMagnet) {
            val clipText = clipboard.getText()?.text
            val found = FormatUtils.extractMagnetOrTorrentUrlsFromText(clipText)
            if (found.isNotEmpty()) {
                detectedClipboardMagnet = found.joinToString("\n")
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            runCatching {
                var name = "selected.torrent"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) name = c.getString(idx) ?: name
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) attachedFiles.add(name to bytes)
            }
        }
    }

    val parsedMagnetPreview = remember(urlsText) {
        urlsText.lineSequence().map { it.trim() }.firstNotNullOfOrNull { FormatUtils.parseMagnetUri(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Add Torrent to PC",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Target: ${settings.activeServer?.name ?: "PC"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            detectedClipboardMagnet?.let { clipMagnet ->
                if (urlsText.isBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Magnet link found on clipboard!", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                val parsed = FormatUtils.parseMagnetUri(clipMagnet)
                                Text(
                                    text = parsed?.displayName ?: clipMagnet.take(56) + "…",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                            Button(onClick = { urlsText = clipMagnet }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Paste")
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = urlsText,
                onValueChange = { urlsText = it },
                label = { Text("Magnet Link(s) or .torrent HTTP URL(s)") },
                placeholder = { Text("magnet:?xt=urn:btih:... (one per line)") },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val clip = clipboard.getText()?.text?.trim()
                        if (!clip.isNullOrEmpty()) {
                            urlsText = if (urlsText.isBlank()) clip else "$urlsText\n$clip"
                        }
                    }
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Clipboard")
                }
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("application/x-bittorrent", "application/octet-stream", "*/*")) }
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pick .torrent File")
                }
            }

            if (attachedFiles.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    attachedFiles.forEachIndexed { idx, (name, bytes) ->
                        InputChip(
                            selected = true,
                            onClick = { attachedFiles.removeAt(idx) },
                            label = { Text("$name (${FormatUtils.formatBytes(bytes.size.toLong())}) ✕") }
                        )
                    }
                }
            }

            parsedMagnetPreview?.let { info ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = info.displayName ?: "Magnet URI Detected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "InfoHash: ${info.infoHash ?: "v2/hybrid"}  •  ${info.trackers.size} tracker(s) embedded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Category Selection
            if (categories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedCategory.isEmpty(),
                            onClick = { selectedCategory = "" },
                            label = { Text("Uncategorized") }
                        )
                        categories.values.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat.name,
                                onClick = {
                                    selectedCategory = cat.name
                                    if (cat.savePath.isNotBlank() && !autoTmm) {
                                        savePath = cat.savePath
                                    }
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = savePath,
                onValueChange = { savePath = it },
                enabled = !autoTmm,
                label = { Text("Save Path on PC (Leave blank for PC default)") },
                placeholder = { Text("D:\\Downloads\\Torrents") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            SettingSwitchItem(
                title = "Add in Paused State",
                subtitle = "Inspect files and skip unwanted ones before downloading starts",
                checked = startPaused,
                onCheckedChange = { startPaused = it }
            )

            // Expandable Advanced Options
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Advanced Torrent Options", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Rename, sequential, tags, piece priority, speed/share caps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showAdvanced = !showAdvanced }) {
                            Icon(if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                        }
                    }

                    AnimatedVisibility(visible = showAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                            HorizontalDivider()
                            OutlinedTextField(
                                value = renameText,
                                onValueChange = { renameText = it },
                                label = { Text("Custom Torrent Display Name (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SettingSwitchItem(
                                title = "Automatic Torrent Management (Auto TMM)",
                                subtitle = "Let qBittorrent manage folder placement by Category",
                                checked = autoTmm,
                                onCheckedChange = { autoTmm = it }
                            )
                            SettingSwitchItem(
                                title = "Sequential Download",
                                subtitle = "Download pieces in order (ideal for streaming video)",
                                checked = sequential,
                                onCheckedChange = { sequential = it }
                            )
                            SettingSwitchItem(
                                title = "Download First & Last Pieces First",
                                subtitle = "Allows media players on PC to preview files immediately",
                                checked = firstLastPrio,
                                onCheckedChange = { firstLastPrio = it }
                            )
                            SettingSwitchItem(
                                title = "Skip Hash Check",
                                subtitle = "Start seeding immediately if files already exist in Save Path",
                                checked = skipHashCheck,
                                onCheckedChange = { skipHashCheck = it }
                            )

                            Text("Content Layout", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Original" to "Original", "Subfolder" to "Create Subfolder", "NoSubfolder" to "No Subfolder").forEach { (key, label) ->
                                    FilterChip(
                                        selected = contentLayout == key,
                                        onClick = { contentLayout = key },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            // Tags picker + creator
                            Text("Tags", style = MaterialTheme.typography.labelLarge)
                            if (availableTags.isNotEmpty() || chosenTags.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    (availableTags + chosenTags).distinct().forEach { tag ->
                                        val isPicked = chosenTags.contains(tag)
                                        FilterChip(
                                            selected = isPicked,
                                            onClick = { if (isPicked) chosenTags.remove(tag) else chosenTags.add(tag) },
                                            label = { Text("#$tag") }
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = customTagInput,
                                    onValueChange = { customTagInput = it },
                                    label = { Text("Add New Tag") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                AssistChip(
                                    onClick = {
                                        val clean = customTagInput.trim().removePrefix("#")
                                        if (clean.isNotEmpty() && !chosenTags.contains(clean)) {
                                            chosenTags.add(clean)
                                            customTagInput = ""
                                        }
                                    },
                                    label = { Text("+ Add") }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = dlLimitKiB,
                                    onValueChange = { dlLimitKiB = it.filter(Char::isDigit) },
                                    label = { Text("DL Limit (KiB/s)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = upLimitKiB,
                                    onValueChange = { upLimitKiB = it.filter(Char::isDigit) },
                                    label = { Text("UL Limit (KiB/s)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = ratioLimitStr,
                                    onValueChange = { ratioLimitStr = it },
                                    label = { Text("Max Ratio (e.g. 2.0)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = seedingMinsStr,
                                    onValueChange = { seedingMinsStr = it.filter(Char::isDigit) },
                                    label = { Text("Seed Limit (mins)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            val canSubmit = urlsText.isNotBlank() || attachedFiles.isNotEmpty()
            Button(
                onClick = {
                    onSubmit(
                        AddTorrentRequest(
                            urls = urlsText.trim(),
                            torrentFiles = attachedFiles.toList(),
                            savePath = savePath.trim(),
                            category = selectedCategory,
                            tags = chosenTags.toList(),
                            rename = renameText.trim(),
                            startPaused = startPaused,
                            skipChecking = skipHashCheck,
                            autoTmm = if (autoTmm) true else null,
                            sequentialDownload = sequential,
                            firstLastPiecePrio = firstLastPrio,
                            contentLayout = contentLayout,
                            dlLimitBytesPerSec = (dlLimitKiB.toLongOrNull() ?: 0L) * 1024L,
                            upLimitBytesPerSec = (upLimitKiB.toLongOrNull() ?: 0L) * 1024L,
                            ratioLimit = ratioLimitStr.toDoubleOrNull(),
                            seedingTimeLimitMinutes = seedingMinsStr.toIntOrNull()
                        )
                    )
                },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (startPaused) "Send to PC (Paused)" else "Start Download on PC")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
