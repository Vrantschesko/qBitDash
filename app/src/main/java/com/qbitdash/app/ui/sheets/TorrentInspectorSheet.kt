package com.qbitdash.app.ui.sheets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.PeerSortOption
import com.qbitdash.app.data.QbitRepository
import com.qbitdash.app.model.CategoryInfo
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.ui.InspectorState
import com.qbitdash.app.ui.screens.SettingSwitchItem
import com.qbitdash.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentInspectorSheet(
    torrent: TorrentItem,
    inspectorState: InspectorState,
    settings: AppSettings,
    categories: Map<String, CategoryInfo>,
    availableTags: Set<String>,
    repo: QbitRepository,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelectedTabChanged: (Int) -> Unit = {},
    onRunAction: (String, suspend () -> Unit) -> Unit,
    onSetFilePriority: (List<Int>, Int) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(selectedTab) {
        onSelectedTabChanged(selectedTab)
    }

    // Dialog states
    var showRenameDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showLimitsDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddTrackerDialog by remember { mutableStateOf(false) }
    var showAddPeerDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = torrent.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${torrent.humanStateLabel()} • ${FormatUtils.formatProgressPercent(torrent.progress, settings.showExactProgressDecimals)} • ↓ ${FormatUtils.formatSpeed(torrent.dlspeed, settings)} • ↑ ${FormatUtils.formatSpeed(torrent.upspeed, settings)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh details")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                listOf(
                    "Overview",
                    "Files (${inspectorState.files.size})",
                    "Trackers (${inspectorState.trackers.size})",
                    "Peers (${inspectorState.peers.size})",
                    "Pieces & Info"
                ).forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            if (inspectorState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    0 -> OverviewTabContent(
                        torrent = torrent,
                        settings = settings,
                        categories = categories,
                        availableTags = availableTags,
                        onPauseResume = {
                            if (torrent.isPausedOrStopped) {
                                onRunAction("Resumed torrent") { repo.resume(listOf(torrent.hash)) }
                            } else {
                                onRunAction("Paused torrent") { repo.pause(listOf(torrent.hash)) }
                            }
                        },
                        onForceStart = {
                            onRunAction("Toggled Force Start") { repo.setForceStart(listOf(torrent.hash), !torrent.forceStart) }
                        },
                        onRecheck = { onRunAction("Started Force Recheck") { repo.recheck(listOf(torrent.hash)) } },
                        onReannounce = { onRunAction("Reannounced to trackers") { repo.reannounce(listOf(torrent.hash)) } },
                        onQueueAction = { act -> onRunAction("Updated queue priority") { repo.queueAction(listOf(torrent.hash), act) } },
                        onOpenRename = { showRenameDialog = true },
                        onOpenMove = { showMoveDialog = true },
                        onOpenLimits = { showLimitsDialog = true },
                        onOpenDelete = { showDeleteDialog = true },
                        onCopyMagnet = {
                            val mag = torrent.magnetUri.ifBlank { "magnet:?xt=urn:btih:${torrent.hash}&dn=${torrent.name}" }
                            clipboard.setText(AnnotatedString(mag))
                            onRunAction("Copied Magnet link") { }
                        },
                        onCopyHash = {
                            clipboard.setText(AnnotatedString(torrent.hash))
                            onRunAction("Copied InfoHash") { }
                        },
                        onToggleSequential = { onRunAction("Toggled Sequential Download") { repo.toggleSequential(listOf(torrent.hash)) } },
                        onToggleFirstLast = { onRunAction("Toggled First/Last Piece Priority") { repo.toggleFirstLastPiece(listOf(torrent.hash)) } },
                        onToggleSuperSeed = { onRunAction("Updated Super Seeding") { repo.setSuperSeeding(listOf(torrent.hash), !torrent.superSeeding) } },
                        onToggleAutoTmm = { onRunAction("Updated Auto TMM") { repo.setAutoTmm(listOf(torrent.hash), !torrent.autoTmm) } },
                        onSetCategory = { cat -> onRunAction("Set category") { repo.setCategory(listOf(torrent.hash), cat) } },
                        onToggleTag = { tag ->
                            if (torrent.tags.contains(tag)) {
                                onRunAction("Removed tag #$tag") { repo.removeTags(listOf(torrent.hash), listOf(tag)) }
                            } else {
                                onRunAction("Added tag #$tag") { repo.addTags(listOf(torrent.hash), listOf(tag)) }
                            }
                        }
                    )

                    1 -> FilesTabContent(
                        files = inspectorState.files,
                        useBinary = settings.useBinaryUnits,
                        onSetPriority = onSetFilePriority
                    )

                    2 -> TrackersTabContent(
                        trackers = inspectorState.trackers,
                        onAddTrackerClick = { showAddTrackerDialog = true },
                        onRemoveTracker = { url ->
                            onRunAction("Removed tracker") {
                                repo.removeTrackers(torrent.hash, listOf(url))
                                onRefresh()
                            }
                        }
                    )

                    3 -> PeersTabContent(
                        peers = inspectorState.peers,
                        settings = settings,
                        onUpdateSettings = onUpdateSettings,
                        onAddPeerClick = { showAddPeerDialog = true },
                        onBanPeer = { peerKey ->
                            onRunAction("Banned peer $peerKey") {
                                repo.banPeers(listOf(peerKey))
                                onRefresh()
                            }
                        }
                    )

                    4 -> PiecesAndInfoTabContent(
                        torrent = torrent,
                        inspector = inspectorState,
                        useBinary = settings.useBinaryUnits
                    )
                }
            }
        }
    }

    // Rename Dialog
    if (showRenameDialog) {
        var newName by remember { mutableStateOf(torrent.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Torrent") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Torrent Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showRenameDialog = false
                    onRunAction("Renamed torrent") { repo.renameTorrent(torrent.hash, newName.trim()) }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    // Move Location Dialog
    if (showMoveDialog) {
        var newPath by remember { mutableStateOf(torrent.savePath) }
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Move Files on PC") },
            text = {
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("Destination Folder on PC") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showMoveDialog = false
                    onRunAction("Moving torrent to $newPath") { repo.moveTorrent(listOf(torrent.hash), newPath.trim()) }
                }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = { showMoveDialog = false }) { Text("Cancel") } }
        )
    }

    // Per-torrent Speed & Share Limits Dialog
    if (showLimitsDialog) {
        var dlKiB by remember { mutableStateOf(if (torrent.dlLimit > 0) (torrent.dlLimit / 1024L).toString() else "0") }
        var upKiB by remember { mutableStateOf(if (torrent.upLimit > 0) (torrent.upLimit / 1024L).toString() else "0") }
        var ratioStr by remember { mutableStateOf(torrent.ratioLimit.toString()) }
        var seedMinStr by remember { mutableStateOf(torrent.seedingTimeLimit.toString()) }
        AlertDialog(
            onDismissRequest = { showLimitsDialog = false },
            title = { Text("Torrent Speed & Share Limits") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Use 0 for unlimited speed; -2 for global share limit; -1 for unlimited seeding.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = dlKiB,
                        onValueChange = { dlKiB = it.filter(Char::isDigit) },
                        label = { Text("Download Limit (KiB/s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = upKiB,
                        onValueChange = { upKiB = it.filter(Char::isDigit) },
                        label = { Text("Upload Limit (KiB/s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = ratioStr,
                        onValueChange = { ratioStr = it },
                        label = { Text("Ratio Limit (-2 Global, -1 None)") }
                    )
                    OutlinedTextField(
                        value = seedMinStr,
                        onValueChange = { seedMinStr = it },
                        label = { Text("Seeding Time Limit (Minutes)") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showLimitsDialog = false
                    val dlBytes = (dlKiB.toLongOrNull() ?: 0L) * 1024L
                    val upBytes = (upKiB.toLongOrNull() ?: 0L) * 1024L
                    val rat = ratioStr.toDoubleOrNull() ?: -2.0
                    val mins = seedMinStr.toIntOrNull() ?: -2
                    onRunAction("Updated torrent limits") {
                        repo.setTorrentSpeedLimits(listOf(torrent.hash), dlBytes, upBytes)
                        repo.setShareLimits(listOf(torrent.hash), rat, mins)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLimitsDialog = false }) { Text("Cancel") } }
        )
    }

    // Delete Dialog
    if (showDeleteDialog) {
        var deleteFiles by remember { mutableStateOf(settings.defaultDeleteFilesWithTorrent) }
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove Torrent?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(torrent.name, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it })
                        Text("Also permanently delete downloaded files on PC disk")
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteDialog = false
                        onDismiss()
                        onRunAction("Deleted torrent") { repo.delete(listOf(torrent.hash), deleteFiles) }
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } }
        )
    }

    // Add Tracker Dialog
    if (showAddTrackerDialog) {
        var trackerUrls by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTrackerDialog = false },
            title = { Text("Add Tracker URLs") },
            text = {
                OutlinedTextField(
                    value = trackerUrls,
                    onValueChange = { trackerUrls = it },
                    label = { Text("Tracker URL(s), one per line") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showAddTrackerDialog = false
                    if (trackerUrls.isNotBlank()) {
                        onRunAction("Added tracker(s)") {
                            repo.addTrackers(torrent.hash, trackerUrls)
                            onRefresh()
                        }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddTrackerDialog = false }) { Text("Cancel") } }
        )
    }

    // Add Peer Dialog
    if (showAddPeerDialog) {
        var peerAddr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPeerDialog = false },
            title = { Text("Connect to Peer") },
            text = {
                OutlinedTextField(
                    value = peerAddr,
                    onValueChange = { peerAddr = it },
                    label = { Text("IP:Port (e.g. 192.0.2.10:51413)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showAddPeerDialog = false
                    if (peerAddr.contains(":")) {
                        onRunAction("Added peer") {
                            repo.addPeers(torrent.hash, listOf(peerAddr.trim()))
                            onRefresh()
                        }
                    }
                }) { Text("Connect") }
            },
            dismissButton = { TextButton(onClick = { showAddPeerDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewTabContent(
    torrent: TorrentItem,
    settings: AppSettings,
    categories: Map<String, CategoryInfo>,
    availableTags: Set<String>,
    onPauseResume: () -> Unit,
    onForceStart: () -> Unit,
    onRecheck: () -> Unit,
    onReannounce: () -> Unit,
    onQueueAction: (String) -> Unit,
    onOpenRename: () -> Unit,
    onOpenMove: () -> Unit,
    onOpenLimits: () -> Unit,
    onOpenDelete: () -> Unit,
    onCopyMagnet: () -> Unit,
    onCopyHash: () -> Unit,
    onToggleSequential: () -> Unit,
    onToggleFirstLast: () -> Unit,
    onToggleSuperSeed: () -> Unit,
    onToggleAutoTmm: () -> Unit,
    onSetCategory: (String) -> Unit,
    onToggleTag: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Primary Action Buttons
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onPauseResume) {
                Icon(if (torrent.isPausedOrStopped) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (torrent.isPausedOrStopped) "Resume" else "Pause")
            }
            OutlinedButton(onClick = onForceStart) {
                Icon(Icons.Default.FastForward, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (torrent.forceStart) "Normal Start" else "Force Start")
            }
            OutlinedButton(onClick = onRecheck) {
                Icon(Icons.Default.Sync, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Recheck")
            }
            OutlinedButton(onClick = onReannounce) {
                Text("Reannounce")
            }
            OutlinedButton(onClick = onOpenRename) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Rename")
            }
            OutlinedButton(onClick = onOpenMove) {
                Icon(Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Move Folder")
            }
            OutlinedButton(onClick = onOpenLimits) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Limits")
            }
            OutlinedButton(onClick = onCopyMagnet) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Magnet")
            }
            OutlinedButton(onClick = onCopyHash) {
                Text("Copy Hash")
            }
            OutlinedButton(
                onClick = onOpenDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete")
            }
        }

        // Queue Position Controls
        if (torrent.priority > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Queue #${torrent.priority}:", style = MaterialTheme.typography.labelLarge)
                AssistChip(onClick = { onQueueAction("topPrio") }, label = { Text("Top") })
                AssistChip(
                    onClick = { onQueueAction("increasePrio") },
                    label = { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up") }
                )
                AssistChip(
                    onClick = { onQueueAction("decreasePrio") },
                    label = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down") }
                )
                AssistChip(onClick = { onQueueAction("bottomPrio") }, label = { Text("Bottom") })
            }
        }

        // Stats Grid
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatPairRow("Total Size", FormatUtils.formatBytes(torrent.size, settings.useBinaryUnits), "Remaining", FormatUtils.formatBytes(torrent.amountLeft, settings.useBinaryUnits))
                StatPairRow("Downloaded", FormatUtils.formatBytes(torrent.downloaded, settings.useBinaryUnits), "Uploaded", FormatUtils.formatBytes(torrent.uploaded, settings.useBinaryUnits))
                StatPairRow("Share Ratio", FormatUtils.formatRatio(torrent.ratio), "ETA", FormatUtils.formatEta(torrent.eta))
                StatPairRow("Seeds", "${torrent.numSeeds} (${torrent.numComplete})", "Peers", "${torrent.numLeechs} (${torrent.numIncomplete})")
                StatPairRow("Availability", String.format("%.2f", torrent.availability), "Time Active", FormatUtils.formatDuration(torrent.timeActive))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("PC Save Path: ${torrent.savePath}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text("Added: ${FormatUtils.formatEpochSeconds(torrent.addedOn, settings.use24HourClock)}  •  Completed: ${FormatUtils.formatEpochSeconds(torrent.completionOn, settings.use24HourClock)}", style = MaterialTheme.typography.bodySmall)
            }
        }

        // Live Toggles
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Behavior Flags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                SettingSwitchItem("Automatic Torrent Management", "Move automatically with Category path", torrent.autoTmm) { onToggleAutoTmm() }
                SettingSwitchItem("Sequential Download", "Download pieces in playback order", torrent.seqDl) { onToggleSequential() }
                SettingSwitchItem("First & Last Piece Priority", "Prioritize header/footer pieces for media preview", torrent.fLPiecePrio) { onToggleFirstLast() }
                SettingSwitchItem("Super Seeding Mode", "Optimize initial seeding efficiency", torrent.superSeeding) { onToggleSuperSeed() }
            }
        }

        // Categories & Tags
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = torrent.category.isEmpty(),
                        onClick = { onSetCategory("") },
                        label = { Text("None") }
                    )
                    categories.values.forEach { cat ->
                        FilterChip(
                            selected = torrent.category == cat.name,
                            onClick = { onSetCategory(cat.name) },
                            label = { Text(cat.name) }
                        )
                    }
                }
                val allTags = (availableTags + torrent.tags).distinct()
                if (allTags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        allTags.forEach { tag ->
                            FilterChip(
                                selected = torrent.tags.contains(tag),
                                onClick = { onToggleTag(tag) },
                                label = { Text("#$tag") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPairRow(k1: String, v1: String, k2: String, v2: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f)) {
            Text(k1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v1, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(k2, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v2, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun FilesTabContent(
    files: List<com.qbitdash.app.model.TorrentFileItem>,
    useBinary: Boolean,
    onSetPriority: (List<Int>, Int) -> Unit
) {
    if (files.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Waiting for torrent metadata or no files reported yet.")
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { onSetPriority(files.map { it.index }, 1) },
                    label = { Text("Select All (Normal)") }
                )
                AssistChip(
                    onClick = { onSetPriority(files.map { it.index }, 0) },
                    label = { Text("Skip All") }
                )
            }
        }
        items(files, key = { it.index }, contentType = { "file" }) { file ->
            var prioMenuOpen by remember { mutableStateOf(false) }
            val prioLabel = when (file.priority) {
                0 -> "Skipped"
                6 -> "High"
                7 -> "Maximum"
                else -> "Normal"
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(file.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    LinearProgressIndicator(
                        progress = { file.progress.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${(file.progress * 100).toInt()}% of ${FormatUtils.formatBytes(file.size, useBinary)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Box {
                            AssistChip(
                                onClick = { prioMenuOpen = true },
                                label = { Text("Priority: $prioLabel") }
                            )
                            DropdownMenu(expanded = prioMenuOpen, onDismissRequest = { prioMenuOpen = false }) {
                                listOf(
                                    0 to "Do Not Download (Skip)",
                                    1 to "Normal Priority",
                                    6 to "High Priority",
                                    7 to "Maximum Priority"
                                ).forEach { (code, text) ->
                                    DropdownMenuItem(
                                        text = { Text(text) },
                                        onClick = {
                                            prioMenuOpen = false
                                            onSetPriority(listOf(file.index), code)
                                        }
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

@Composable
private fun TrackersTabContent(
    trackers: List<com.qbitdash.app.model.TrackerItem>,
    onAddTrackerClick: () -> Unit,
    onRemoveTracker: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(onClick = onAddTrackerClick) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Tracker URL")
            }
        }
        items(trackers, key = { it.url }, contentType = { "tracker" }) { tr ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr.url, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${tr.statusLabel()} • Seeds: ${tr.numSeeds} • Peers: ${tr.numPeers} • Leeches: ${tr.numLeeches}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tr.msg.isNotBlank()) {
                            Text(tr.msg, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!tr.url.startsWith("**")) {
                        IconButton(onClick = { onRemoveTracker(tr.url) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove tracker")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeersTabContent(
    peers: List<com.qbitdash.app.model.PeerItem>,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onAddPeerClick: () -> Unit,
    onBanPeer: (String) -> Unit
) {
    val sortOption = settings.peerSortOption
    val sortDescending = settings.peerSortDescending

    val sortedPeers = remember(peers, sortOption, sortDescending) {
        val comparator: Comparator<com.qbitdash.app.model.PeerItem> = when (sortOption) {
            PeerSortOption.DOWN_SPEED -> compareBy<com.qbitdash.app.model.PeerItem> { it.dlSpeed }
                .thenBy { it.downloaded }
                .thenBy { it.upSpeed }
            PeerSortOption.UP_SPEED -> compareBy<com.qbitdash.app.model.PeerItem> { it.upSpeed }
                .thenBy { it.uploaded }
                .thenBy { it.dlSpeed }
            PeerSortOption.DOWNLOADED -> compareBy<com.qbitdash.app.model.PeerItem> { it.downloaded }
                .thenBy { it.dlSpeed }
            PeerSortOption.UPLOADED -> compareBy<com.qbitdash.app.model.PeerItem> { it.uploaded }
                .thenBy { it.upSpeed }
        }
        if (sortDescending) peers.sortedWith(comparator.reversed()) else peers.sortedWith(comparator)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${peers.size} Connected Peer(s)", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = onAddPeerClick) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add Peer")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort peers",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PeerSortOption.entries.forEach { option ->
                        val isSelected = sortOption == option
                        val arrow = if (isSelected) (if (sortDescending) " ↓" else " ↑") else ""
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (sortOption == option) {
                                    onUpdateSettings { it.copy(peerSortDescending = !it.peerSortDescending) }
                                } else {
                                    onUpdateSettings { it.copy(peerSortOption = option, peerSortDescending = true) }
                                }
                            },
                            label = { Text(option.label + arrow, maxLines = 1) }
                        )
                    }
                }
            }
        }
        items(sortedPeers, key = { it.key }, contentType = { "peer" }) { peer ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${peer.ip}:${peer.port}" + if (peer.country.isNotBlank()) " (${peer.country})" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${peer.client.ifBlank { "Peer" }} • ${(peer.progress * 100).toInt()}% • Flags: ${peer.flags}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "↓ ${FormatUtils.formatSpeed(peer.dlSpeed, settings)}   ↑ ${FormatUtils.formatSpeed(peer.upSpeed, settings)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Total: ↓ ${FormatUtils.formatBytes(peer.downloaded, settings.useBinaryUnits)}  •  ↑ ${FormatUtils.formatBytes(peer.uploaded, settings.useBinaryUnits)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onBanPeer(peer.key) }) {
                        Icon(Icons.Default.Block, contentDescription = "Ban Peer", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun PiecesAndInfoTabContent(
    torrent: TorrentItem,
    inspector: InspectorState,
    useBinary: Boolean
) {
    val p = inspector.properties
    val downloadedColor = MaterialTheme.colorScheme.primary
    val downloadingColor = MaterialTheme.colorScheme.secondary
    val missingColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (inspector.pieceStates.isNotEmpty()) {
            // Downsample large piece arrays (e.g. 16,000 pieces) into at most 480 crisp grid cells
            val displayPieces = remember(inspector.pieceStates) {
                val raw = inspector.pieceStates
                val maxCells = 480
                if (raw.size <= maxCells) {
                    IntArray(raw.size) { raw[it] }
                } else {
                    IntArray(maxCells) { bucket ->
                        val start = (bucket * raw.size) / maxCells
                        val end = (((bucket + 1) * raw.size) / maxCells).coerceAtLeast(start + 1).coerceAtMost(raw.size)
                        var hasDownloading = false
                        var downloadedCount = 0
                        for (idx in start until end) {
                            when (raw[idx]) {
                                1 -> hasDownloading = true
                                2 -> downloadedCount++
                            }
                        }
                        when {
                            hasDownloading -> 1
                            downloadedCount * 2 >= (end - start) -> 2
                            else -> 0
                        }
                    }
                }
            }
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Visual Piece Map (${p.piecesHave} / ${p.piecesNum} pieces)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    ) {
                        val cols = 40
                        val rows = ((displayPieces.size + cols - 1) / cols).coerceAtLeast(1)
                        val cellW = size.width / cols
                        val cellH = size.height / rows
                        val cellSize = Size((cellW - 1.5f).coerceAtLeast(1f), (cellH - 1.5f).coerceAtLeast(1f))
                        for (i in displayPieces.indices) {
                            val r = i / cols
                            val c = i % cols
                            val color: Color = when (displayPieces[i]) {
                                2 -> downloadedColor
                                1 -> downloadingColor
                                else -> missingColor
                            }
                            drawRect(
                                color = color,
                                topLeft = Offset(c * cellW, r * cellH),
                                size = cellSize
                            )
                        }
                    }
                    Text(
                        text = "Primary = Downloaded • Green = Active • Dim = Remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Technical Properties", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("InfoHash: ${torrent.hash}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                StatPairRow("Piece Size", FormatUtils.formatBytes(p.pieceSize, useBinary), "Wasted Data", FormatUtils.formatBytes(p.totalWasted, useBinary))
                StatPairRow("Avg DL Speed", "${FormatUtils.formatBytes(p.dlSpeedAvg, useBinary)}/s", "Avg UL Speed", "${FormatUtils.formatBytes(p.upSpeedAvg, useBinary)}/s")
                StatPairRow("Connections", "${p.nbConnections} / ${p.nbConnectionsLimit}", "Seeding Time", FormatUtils.formatDuration(p.seedingTime))
                Text("Created By: ${p.createdBy.ifBlank { "Unknown" }}", style = MaterialTheme.typography.bodySmall)
                if (p.comment.isNotBlank()) {
                    Text("Comment: ${p.comment}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
