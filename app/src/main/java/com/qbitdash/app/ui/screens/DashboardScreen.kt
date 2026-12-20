package com.qbitdash.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.CardDensity
import com.qbitdash.app.data.QbitRepository
import com.qbitdash.app.data.SwipeCardAction
import com.qbitdash.app.data.TorrentSortField
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.ui.components.ExpandedSpeedGraphSheet
import com.qbitdash.app.ui.components.InteractiveSpeedGraph
import com.qbitdash.app.ui.components.resolveSpeedColors
import com.qbitdash.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    snapshot: MainDataSnapshot,
    torrents: List<TorrentItem>,
    groupCounts: Map<TorrentStateGroup, Int> = emptyMap(),
    settings: AppSettings,
    isMonitorRunning: Boolean,
    searchQuery: String,
    selectedGroup: TorrentStateGroup,
    selectedCategory: String?,
    selectedTag: String?,
    sortField: TorrentSortField,
    sortAscending: Boolean,
    selectedHashes: Set<String>,
    repo: QbitRepository,
    onSearchChange: (String) -> Unit,
    onGroupChange: (TorrentStateGroup) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onTagChange: (String?) -> Unit,
    onSortChange: (TorrentSortField) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenInspector: (String) -> Unit,
    onOpenAddTorrent: () -> Unit,
    onSwitchServer: (String) -> Unit,
    onOpenComputersHub: () -> Unit,
    onOpenSearchAndRss: () -> Unit,
    onOpenSetupGuide: () -> Unit,
    onToggleStatusAndSortBar: (Boolean) -> Unit,
    onToggleCategoryAndTagBar: (Boolean) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onToggleBgMonitor: (Boolean) -> Unit,
    onToggleDemoOffline: () -> Unit,
    onRunAction: (String, suspend () -> Unit) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var serverMenuExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showSearchField by remember { mutableStateOf(searchQuery.isNotEmpty()) }

    var showGlobalLimitsDialog by remember { mutableStateOf(false) }
    var showCategoriesManagerDialog by remember { mutableStateOf(false) }
    var showExpandedGraph by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember { derivedStateOf { listState.firstVisibleItemIndex >= 2 } }
    val isListScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    var swipeAllowed by remember { mutableStateOf(true) }
    LaunchedEffect(isListScrolling) {
        if (isListScrolling) {
            swipeAllowed = false
        } else {
            delay(220L)
            swipeAllowed = true
        }
    }
    var pendingDeleteHashes by remember { mutableStateOf<List<String>?>(null) }
    var pendingGlobalConfirm by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // title to isPause

    val activeServer = settings.activeServer
    val (dlColor, ulColor) = resolveSpeedColors(settings)
    val inSelectionMode = selectedHashes.isNotEmpty()

    val handleRowTap: (String) -> Unit = remember(inSelectionMode, onToggleSelect, onOpenInspector) {
        { hash ->
            if (inSelectionMode) onToggleSelect(hash) else onOpenInspector(hash)
        }
    }
    val handleRowLongPress: (String) -> Unit = remember(settings.hapticFeedbackEnabled, haptics, onToggleSelect) {
        { hash ->
            if (settings.hapticFeedbackEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onToggleSelect(hash)
        }
    }
    val handleQuickPauseResume: (TorrentItem) -> Unit = remember(settings.hapticFeedbackEnabled, haptics, onRunAction, repo) {
        { t ->
            if (settings.hapticFeedbackEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (t.isPausedOrStopped) {
                onRunAction("Resumed ${t.name}") { repo.resume(listOf(t.hash)) }
            } else {
                onRunAction("Paused ${t.name}") { repo.pause(listOf(t.hash)) }
            }
        }
    }
    val handleSwipeTrigger: (TorrentItem, SwipeCardAction) -> Unit = remember(
        settings.confirmBeforeDelete,
        settings.defaultDeleteFilesWithTorrent,
        onRunAction,
        repo
    ) {
        { t, action ->
            when (action) {
                SwipeCardAction.TOGGLE_PAUSE -> {
                    if (t.isPausedOrStopped) {
                        onRunAction("Resumed ${t.name}") { repo.resume(listOf(t.hash)) }
                    } else {
                        onRunAction("Paused ${t.name}") { repo.pause(listOf(t.hash)) }
                    }
                }
                SwipeCardAction.FORCE_START -> {
                    onRunAction("Force started ${t.name}") { repo.setForceStart(listOf(t.hash), true) }
                }
                SwipeCardAction.RECHECK -> {
                    onRunAction("Rechecking ${t.name}") { repo.recheck(listOf(t.hash)) }
                }
                SwipeCardAction.DELETE -> {
                    if (settings.confirmBeforeDelete) {
                        pendingDeleteHashes = listOf(t.hash)
                    } else {
                        onRunAction("Deleted ${t.name}") {
                            repo.delete(listOf(t.hash), settings.defaultDeleteFilesWithTorrent)
                        }
                    }
                }
                SwipeCardAction.NONE -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClick = onOpenComputersHub)
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        snapshot.isOnline -> Color(0xFF00E676)
                                        snapshot.consecutiveFailures > 0 -> MaterialTheme.colorScheme.error
                                        else -> Color(0xFFFFB300)
                                    }
                                )
                        )
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = activeServer?.name ?: "qBitDash",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (snapshot.usingFallbackUrl) {
                                    Text(
                                        text = " • Remote",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = if (snapshot.isOnline) {
                                    "${snapshot.appVersion.ifBlank { "Connected" }} • ${snapshot.torrents.size} torrents"
                                } else if (snapshot.consecutiveFailures > 0) {
                                    "Offline (Retry #${snapshot.consecutiveFailures})"
                                } else {
                                    "Connecting…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSearchField = !showSearchField }) {
                        Icon(Icons.Default.Search, contentDescription = "Search torrents")
                    }
                    // Turtle / Alternative Speed Limits quick button
                    IconButton(
                        onClick = {
                            if (settings.hapticFeedbackEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRunAction(
                                if (snapshot.serverState.useAltSpeedLimits) "Switched to Normal Speed Limits ${settings.effectiveNormalEmoji()}"
                                else "Enabled Alternative Speed Limits ${settings.effectiveAltEmoji()}"
                            ) { repo.toggleAltSpeedLimits() }
                        }
                    ) {
                        Text(
                            text = if (snapshot.serverState.useAltSpeedLimits) settings.effectiveAltEmoji() else settings.effectiveNormalEmoji(),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    // Server switcher if >1 server
                    if (settings.servers.size > 1) {
                        Box {
                            IconButton(onClick = { serverMenuExpanded = true }) {
                                Icon(Icons.Default.Dns, contentDescription = "Switch PC")
                            }
                            DropdownMenu(expanded = serverMenuExpanded, onDismissRequest = { serverMenuExpanded = false }) {
                                settings.servers.forEach { srv ->
                                    DropdownMenuItem(
                                        text = { Text((if (srv.id == activeServer?.id) "✓ " else "") + srv.name) },
                                        onClick = {
                                            serverMenuExpanded = false
                                            onSwitchServer(srv.id)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("View All Paired Computers…") },
                                    onClick = {
                                        serverMenuExpanded = false
                                        onOpenComputersHub()
                                    }
                                )
                            }
                        }
                    }
                    // More menu
                    Box {
                        IconButton(onClick = { overflowExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More controls")
                        }
                        DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.RssFeed, contentDescription = null) },
                                text = { Text("Search Plugins, RSS & PC Logs") },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenSearchAndRss()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
                                text = { Text("Pause All Torrents") },
                                onClick = {
                                    overflowExpanded = false
                                    if (settings.confirmGlobalPauseResume) {
                                        pendingGlobalConfirm = "Pause ALL torrents on PC?" to true
                                    } else {
                                        onRunAction("Paused all torrents") { repo.pause(listOf("all")) }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                                text = { Text("Resume All Torrents") },
                                onClick = {
                                    overflowExpanded = false
                                    if (settings.confirmGlobalPauseResume) {
                                        pendingGlobalConfirm = "Resume ALL torrents on PC?" to false
                                    } else {
                                        onRunAction("Resumed all torrents") { repo.resume(listOf("all")) }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null) },
                                text = { Text("Set Global Speed Limits…") },
                                onClick = {
                                    overflowExpanded = false
                                    showGlobalLimitsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Category, contentDescription = null) },
                                text = { Text("Manage Categories & Tags…") },
                                onClick = {
                                    overflowExpanded = false
                                    showCategoriesManagerDialog = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (settings.showStatusAndSortBar) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                },
                                text = {
                                    Text(if (settings.showStatusAndSortBar) "Hide Status & Sort Bar" else "Show Status & Sort Bar")
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onToggleStatusAndSortBar(!settings.showStatusAndSortBar)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (settings.showCategoryAndTagFilterBar) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                },
                                text = {
                                    Text(if (settings.showCategoryAndTagFilterBar) "Hide Category & Tag Bar" else "Show Category & Tag Bar")
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onToggleCategoryAndTagBar(!settings.showCategoryAndTagFilterBar)
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                                text = { Text(if (isMonitorRunning) "Stop Notification Tray Speeds" else "Start Notification Tray Speeds") },
                                onClick = {
                                    overflowExpanded = false
                                    onToggleBgMonitor(!isMonitorRunning)
                                }
                            )
                            if (activeServer?.isDemo == true) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.CloudOff, contentDescription = null) },
                                    text = { Text("Test Offline Alert (Demo)") },
                                    onClick = {
                                        overflowExpanded = false
                                        onToggleDemoOffline()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                                text = { Text("PC Setup & Troubleshooting Guide") },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenSetupGuide()
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = showScrollToTop) {
                    SmallFloatingActionButton(
                        onClick = {
                            coroutineScope.launch { listState.animateScrollToItem(0) }
                        },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Scroll to top")
                    }
                }
                if (selectedHashes.isEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = onOpenAddTorrent,
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Add Magnet / Torrent") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Multi-select Batch Action Bar
            AnimatedVisibility(visible = selectedHashes.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Default.Close, contentDescription = "Clear selection")
                            }
                            Text(
                                text = "${selectedHashes.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row {
                            IconButton(onClick = onSelectAll) {
                                Icon(Icons.Default.SelectAll, contentDescription = "Select All")
                            }
                            IconButton(onClick = {
                                val targets = selectedHashes.toList()
                                onClearSelection()
                                onRunAction("Resumed ${targets.size} torrent(s)") { repo.resume(targets) }
                            }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Resume selected")
                            }
                            IconButton(onClick = {
                                val targets = selectedHashes.toList()
                                onClearSelection()
                                onRunAction("Paused ${targets.size} torrent(s)") { repo.pause(targets) }
                            }) {
                                Icon(Icons.Default.Pause, contentDescription = "Pause selected")
                            }
                            IconButton(onClick = {
                                val targets = selectedHashes.toList()
                                onClearSelection()
                                onRunAction("Rechecking ${targets.size} torrent(s)") { repo.recheck(targets) }
                            }) {
                                Icon(Icons.Default.Sync, contentDescription = "Recheck selected")
                            }
                            IconButton(onClick = {
                                val targets = selectedHashes.toList()
                                if (settings.confirmBeforeDelete) {
                                    pendingDeleteHashes = targets
                                } else {
                                    onClearSelection()
                                    onRunAction("Deleted ${targets.size} torrent(s)") {
                                        repo.delete(targets, settings.defaultDeleteFilesWithTorrent)
                                    }
                                }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Offline Banner
            if (!snapshot.isOnline && snapshot.consecutiveFailures > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cannot reach ${activeServer?.name ?: "PC"}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = snapshot.lastError ?: "Retrying automatically…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 2
                            )
                        }
                        IconButton(onClick = { onRunAction("Refreshed connection") { repo.pollOnce() } }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Retry now")
                        }
                    }
                }
            }

            // Search bar
            AnimatedVisibility(visible = showSearchField) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search name, #tag, tracker\n(commas for multiple)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Speed Header + Expandable Speed Graph
                item(key = "header-telemetry", contentType = "header-telemetry") {
                    LiveTelemetryCard(
                        snapshot = snapshot,
                        settings = settings,
                        dlColor = dlColor,
                        ulColor = ulColor,
                        onOpenLimitsDialog = { showGlobalLimitsDialog = true },
                        onExpandGraph = { showExpandedGraph = true }
                    )
                }

                // Filter & Sort Strip (hiding either row removes it from view while keeping active sort/filters applied!)
                val showCatRow = settings.showCategoryAndTagFilterBar &&
                    (snapshot.categories.isNotEmpty() || snapshot.tags.isNotEmpty())
                if (settings.showStatusAndSortBar || showCatRow) {
                    item(key = "filter-strip", contentType = "filter-strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (settings.showStatusAndSortBar) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TorrentStateGroup.entries.forEach { group ->
                                            val count = groupCounts[group]
                                                ?: if (group == TorrentStateGroup.ALL) snapshot.torrents.size else 0
                                            if (group == TorrentStateGroup.ALL || group == selectedGroup || count > 0) {
                                                FilterChip(
                                                    selected = selectedGroup == group,
                                                    onClick = { onGroupChange(group) },
                                                    label = { Text("${group.label} ($count)") }
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Box {
                                        AssistChip(
                                            onClick = { sortMenuExpanded = true },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text(if (sortAscending) "↑" else "↓") }
                                        )
                                        DropdownMenu(
                                            expanded = sortMenuExpanded,
                                            onDismissRequest = { sortMenuExpanded = false },
                                            modifier = Modifier.heightIn(max = 420.dp)
                                        ) {
                                            TorrentSortField.entries.forEach { f ->
                                                DropdownMenuItem(
                                                    text = {
                                                        val suffix = if (sortField == f) (if (sortAscending) " ↑" else " ↓") else ""
                                                        Text(f.label + suffix)
                                                    },
                                                    onClick = {
                                                        sortMenuExpanded = false
                                                        onSortChange(f)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Optional Category / Tag Quick Filter Row
                            if (showCatRow) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    snapshot.categories.keys.forEach { catName ->
                                        InputChip(
                                            selected = selectedCategory == catName,
                                            onClick = { onCategoryChange(if (selectedCategory == catName) null else catName) },
                                            label = { Text("📁 $catName") }
                                        )
                                    }
                                    snapshot.tags.forEach { tag ->
                                        InputChip(
                                            selected = selectedTag == tag,
                                            onClick = { onTagChange(if (selectedTag == tag) null else tag) },
                                            label = { Text("#$tag") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (torrents.isEmpty()) {
                    item(key = "empty-state", contentType = "empty-state") {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (snapshot.torrents.isEmpty()) "No Torrents Yet" else "No Matching Torrents",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (snapshot.torrents.isEmpty()) {
                                        "Tap '+ Add Magnet / Torrent' below or click any magnet link in your phone's browser to start downloading straight onto your PC."
                                    } else {
                                        "Clear your active filter or search query to see all ${snapshot.torrents.size} torrent(s)."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = torrents,
                        key = { it.hash },
                        contentType = { "torrent" }
                    ) { torrent ->
                        val isSelected = inSelectionMode && selectedHashes.contains(torrent.hash)
                        TorrentRowWrapper(
                            torrent = torrent,
                            settings = settings,
                            dlColor = dlColor,
                            ulColor = ulColor,
                            isSelected = isSelected,
                            inSelectionMode = inSelectionMode,
                            swipeAllowed = swipeAllowed,
                            onTapHash = handleRowTap,
                            onLongPressHash = handleRowLongPress,
                            onQuickPauseResume = handleQuickPauseResume,
                            onSwipeTrigger = handleSwipeTrigger
                        )
                    }
                }
            }
        }
    }

    // Global Speed Limits Dialog
    if (showGlobalLimitsDialog) {
        val s = snapshot.serverState
        var dlKiB by remember { mutableStateOf((s.dlRateLimit / 1024L).toString()) }
        var upKiB by remember { mutableStateOf((s.upRateLimit / 1024L).toString()) }
        AlertDialog(
            onDismissRequest = { showGlobalLimitsDialog = false },
            title = {
                Text(if (s.useAltSpeedLimits) "Global Alt (Turtle) Speed Limits" else "Global Normal Speed Limits")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set to 0 for unlimited transfer speed on your PC.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = dlKiB,
                        onValueChange = { dlKiB = it.filter(Char::isDigit) },
                        label = { Text("Max Download Speed (KiB/s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = upKiB,
                        onValueChange = { upKiB = it.filter(Char::isDigit) },
                        label = { Text("Max Upload Speed (KiB/s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showGlobalLimitsDialog = false
                    val dl = (dlKiB.toLongOrNull() ?: 0L) * 1024L
                    val up = (upKiB.toLongOrNull() ?: 0L) * 1024L
                    onRunAction("Updated global PC speed limits") { repo.setGlobalSpeedLimits(dl, up) }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showGlobalLimitsDialog = false }) { Text("Cancel") } }
        )
    }

    // Categories & Tags Manager Dialog
    if (showCategoriesManagerDialog) {
        var newCatName by remember { mutableStateOf("") }
        var newCatPath by remember { mutableStateOf("") }
        var newTagName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoriesManagerDialog = false },
            title = { Text("Manage PC Categories & Tags") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add Category", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = newCatName,
                        onValueChange = { newCatName = it },
                        label = { Text("Category Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newCatPath,
                        onValueChange = { newCatPath = it },
                        label = { Text("Save Path on PC (Optional)") },
                        singleLine = true
                    )
                    Button(
                        enabled = newCatName.isNotBlank(),
                        onClick = {
                            val n = newCatName.trim()
                            val p = newCatPath.trim()
                            newCatName = ""
                            newCatPath = ""
                            onRunAction("Created category '$n'") { repo.createCategory(n, p) }
                        }
                    ) { Text("+ Create Category") }

                    if (snapshot.categories.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            snapshot.categories.keys.forEach { c ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRunAction("Deleted category '$c'") { repo.removeCategory(c) } },
                                    label = { Text("$c ✕") }
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                    Text("Add Global Tag", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTagName,
                            onValueChange = { newTagName = it },
                            label = { Text("Tag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = newTagName.isNotBlank(),
                            onClick = {
                                val t = newTagName.trim().removePrefix("#")
                                newTagName = ""
                                onRunAction("Created tag #$t") { repo.createGlobalTags(listOf(t)) }
                            }
                        ) { Text("Add") }
                    }
                    if (snapshot.tags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            snapshot.tags.forEach { t ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRunAction("Deleted tag #$t") { repo.deleteGlobalTags(listOf(t)) } },
                                    label = { Text("#$t ✕") }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategoriesManagerDialog = false }) { Text("Done") }
            }
        )
    }

    // Batch / Single Delete Confirmation Dialog
    pendingDeleteHashes?.let { hashes ->
        var deleteDiskFiles by remember { mutableStateOf(settings.defaultDeleteFilesWithTorrent) }
        AlertDialog(
            onDismissRequest = { pendingDeleteHashes = null },
            title = { Text("Delete ${hashes.size} Torrent(s)?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Remove selected torrent(s) from your PC's qBittorrent list?")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteDiskFiles, onCheckedChange = { deleteDiskFiles = it })
                        Text("Also delete downloaded files from PC hard drive")
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        pendingDeleteHashes = null
                        onClearSelection()
                        onRunAction("Deleted ${hashes.size} torrent(s)") { repo.delete(hashes, deleteDiskFiles) }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteHashes = null }) { Text("Cancel") }
            }
        )
    }

    // Global Pause / Resume Confirmation Dialog
    pendingGlobalConfirm?.let { (prompt, isPause) ->
        AlertDialog(
            onDismissRequest = { pendingGlobalConfirm = null },
            title = { Text(prompt) },
            text = { Text("This affects every torrent currently loaded in qBittorrent on your PC.") },
            confirmButton = {
                Button(onClick = {
                    pendingGlobalConfirm = null
                    if (isPause) {
                        onRunAction("Paused all torrents") { repo.pause(listOf("all")) }
                    } else {
                        onRunAction("Resumed all torrents") { repo.resume(listOf("all")) }
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { pendingGlobalConfirm = null }) { Text("Cancel") } }
        )
    }

    if (showExpandedGraph) {
        ExpandedSpeedGraphSheet(
            title = "${activeServer?.name ?: "PC"} Transfer Graph",
            samples = snapshot.speedHistory,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showExpandedGraph = false }
        )
    }
}

@Composable
private fun LiveTelemetryCard(
    snapshot: MainDataSnapshot,
    settings: AppSettings,
    dlColor: Color,
    ulColor: Color,
    onOpenLimitsDialog: () -> Unit,
    onExpandGraph: () -> Unit
) {
    val st = snapshot.serverState

    ElevatedCard(
        onClick = onOpenLimitsDialog,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.showDualSpeedInBrackets) {
                // Stacked layout: UPLOAD on top, DOWNLOAD below — full width so dual speeds never collide or wrap!
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("UPLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (st.upRateLimit > 0) {
                                Text(
                                    text = "Cap: ${FormatUtils.formatSpeed(st.upRateLimit, settings)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "↑ " + FormatUtils.formatSpeed(st.upInfoSpeed, settings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ulColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (st.dlRateLimit > 0) {
                                Text(
                                    text = "Cap: ${FormatUtils.formatSpeed(st.dlRateLimit, settings)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "↓ " + FormatUtils.formatSpeed(st.dlInfoSpeed, settings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = dlColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "↓ " + FormatUtils.formatSpeed(st.dlInfoSpeed, settings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = dlColor
                        )
                        if (st.dlRateLimit > 0) {
                            Text(
                                text = "Cap: ${FormatUtils.formatSpeed(st.dlRateLimit, settings)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("UPLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "↑ " + FormatUtils.formatSpeed(st.upInfoSpeed, settings),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ulColor
                        )
                        if (st.upRateLimit > 0) {
                            Text(
                                text = "Cap: ${FormatUtils.formatSpeed(st.upRateLimit, settings)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            if (settings.showSpeedGraph) {
                InteractiveSpeedGraph(
                    samples = snapshot.speedHistory,
                    settings = settings,
                    onExpandClick = onExpandGraph
                )
            }

            if (settings.showSessionTransferTotals) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Session ↓ ${FormatUtils.formatBytes(st.dlInfoData, settings)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = dlColor
                    )
                    Text(
                        text = "Session ↑ ${FormatUtils.formatBytes(st.upInfoData, settings)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = ulColor
                    )
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Free Disk: ${FormatUtils.formatBytes(st.freeSpaceOnDisk, settings)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "DHT: ${st.dhtNodes} • Peers: ${st.totalPeerConnections} • Ratio: ${st.globalRatio}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpeedSparklineCanvas(
    samples: List<SpeedSample>,
    dlColor: Color,
    ulColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (samples.size < 2) return@Canvas
        val maxSpeed = samples.maxOf { maxOf(it.dlSpeed, it.upSpeed) }.coerceAtLeast(1024L).toFloat()
        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

        fun buildLine(selector: (SpeedSample) -> Long): Path {
            val path = Path()
            samples.forEachIndexed { idx, s ->
                val x = idx * stepX
                val y = size.height - ((selector(s) / maxSpeed) * (size.height - 6f)) - 3f
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }

        drawPath(
            path = buildLine { it.upSpeed },
            color = ulColor.copy(alpha = 0.75f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
        drawPath(
            path = buildLine { it.dlSpeed },
            color = dlColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TorrentRowWrapper(
    torrent: TorrentItem,
    settings: AppSettings,
    dlColor: Color,
    ulColor: Color,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    swipeAllowed: Boolean,
    onTapHash: (String) -> Unit,
    onLongPressHash: (String) -> Unit,
    onQuickPauseResume: (TorrentItem) -> Unit,
    onSwipeTrigger: (TorrentItem, SwipeCardAction) -> Unit
) {
    val swipeEnabled = !inSelectionMode &&
        (settings.swipeRightAction != SwipeCardAction.NONE || settings.swipeLeftAction != SwipeCardAction.NONE)

    if (!swipeEnabled) {
        TorrentCardContent(
            torrent = torrent,
            settings = settings,
            dlColor = dlColor,
            ulColor = ulColor,
            isSelected = isSelected,
            onTapHash = onTapHash,
            onLongPressHash = onLongPressHash,
            onQuickPauseResume = onQuickPauseResume
        )
        return
    }

    var lastSwipeProgress by remember { mutableFloatStateOf(0f) }
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.65f },
        confirmValueChange = { target ->
            // Require list to be settled AND a deliberate horizontal drag past 45% of card width
            if (!swipeAllowed || lastSwipeProgress < 0.45f) return@rememberSwipeToDismissBoxState false
            when (target) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (settings.swipeRightAction != SwipeCardAction.NONE) {
                        onSwipeTrigger(torrent, settings.swipeRightAction)
                    }
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (settings.swipeLeftAction != SwipeCardAction.NONE) {
                        onSwipeTrigger(torrent, settings.swipeLeftAction)
                    }
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )
    LaunchedEffect(dismissState.progress, dismissState.targetValue) {
        lastSwipeProgress = if (dismissState.targetValue == SwipeToDismissBoxValue.Settled) {
            0f
        } else {
            dismissState.progress
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        gesturesEnabled = swipeAllowed,
        enableDismissFromStartToEnd = settings.swipeRightAction != SwipeCardAction.NONE,
        enableDismissFromEndToStart = settings.swipeLeftAction != SwipeCardAction.NONE,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            if (dir != SwipeToDismissBoxValue.Settled) {
                val bgColor = when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.medium)
                        .background(bgColor)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                ) {
                    val label = when (dir) {
                        SwipeToDismissBoxValue.StartToEnd -> settings.swipeRightAction.label
                        SwipeToDismissBoxValue.EndToStart -> settings.swipeLeftAction.label
                        else -> ""
                    }
                    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        TorrentCardContent(
            torrent = torrent,
            settings = settings,
            dlColor = dlColor,
            ulColor = ulColor,
            isSelected = isSelected,
            onTapHash = onTapHash,
            onLongPressHash = onLongPressHash,
            onQuickPauseResume = onQuickPauseResume
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TorrentCardContent(
    torrent: TorrentItem,
    settings: AppSettings,
    dlColor: Color,
    ulColor: Color,
    isSelected: Boolean,
    onTapHash: (String) -> Unit,
    onLongPressHash: (String) -> Unit,
    onQuickPauseResume: (TorrentItem) -> Unit
) {
    val pad = when (settings.cardDensity) {
        CardDensity.COMPACT -> 10.dp
        CardDensity.COMFORTABLE -> 14.dp
        CardDensity.DETAILED -> 16.dp
    }

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = { onTapHash(torrent.hash) },
                onLongClick = { onLongPressHash(torrent.hash) }
            )
    ) {
        Column(modifier = Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp).size(20.dp)
                        )
                    }
                    Text(
                        text = torrent.name,
                        style = if (settings.cardDensity == CardDensity.COMPACT) {
                            MaterialTheme.typography.bodyMedium
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (settings.cardDensity == CardDensity.COMPACT) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onQuickPauseResume(torrent) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (torrent.isPausedOrStopped) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (torrent.isPausedOrStopped) "Resume" else "Pause",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { torrent.progress.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        if (settings.cardDensity == CardDensity.COMPACT) {
                            (settings.progressBarThickness.dpValue - 1).coerceAtLeast(2).dp
                        } else {
                            settings.progressBarThickness.dpValue.dp
                        }
                    )
            )

            val pctText = FormatUtils.formatProgressPercent(torrent.progress, settings.showExactProgressDecimals)
            val remainingPart = if (settings.showRemainingSizeOnCards && torrent.amountLeft > 0L) {
                " • ${FormatUtils.formatBytes(torrent.amountLeft, settings)} left"
            } else ""

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${torrent.humanStateLabel()} • $pctText of ${FormatUtils.formatBytes(torrent.size, settings)}$remainingPart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                if (torrent.progress < 1.0 && !torrent.isPausedOrStopped) {
                    Text(
                        text = "ETA ${FormatUtils.formatEta(torrent.eta)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Speed & Peers Row (single-pass Row in standard view; single flat FlowRow only when dual speeds or caps need wrapping!)
            val dlText = FormatUtils.formatSpeed(torrent.dlspeed, settings)
            val ulText = FormatUtils.formatSpeed(torrent.upspeed, settings)
            val showLimits = settings.showPerTorrentLimitsOnCards
            val dlCapSuffix = if (showLimits && torrent.dlLimit > 0L) {
                " (max ${FormatUtils.formatSpeed(torrent.dlLimit, settings.useBinaryUnits, settings.showSpeedInBits)})"
            } else ""
            val ulCapSuffix = if (showLimits && torrent.upLimit > 0L) {
                " (max ${FormatUtils.formatSpeed(torrent.upLimit, settings.useBinaryUnits, settings.showSpeedInBits)})"
            } else ""
            val needsWrapSpeedRow = settings.showDualSpeedInBrackets || dlCapSuffix.isNotEmpty() || ulCapSuffix.isNotEmpty()

            if (!needsWrapSpeedRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "↓ $dlText",
                            style = MaterialTheme.typography.labelMedium,
                            color = dlColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "↑ $ulText",
                            style = MaterialTheme.typography.labelMedium,
                            color = ulColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    if (settings.showSeedsPeersOnCards && settings.cardDensity != CardDensity.COMPACT) {
                        Text(
                            text = "S: ${torrent.numSeeds}/${torrent.numComplete} • P: ${torrent.numLeechs}/${torrent.numIncomplete}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "↓ $dlText$dlCapSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        color = dlColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "↑ $ulText$ulCapSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        color = ulColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (settings.showSeedsPeersOnCards && settings.cardDensity != CardDensity.COMPACT) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "S: ${torrent.numSeeds}/${torrent.numComplete} • P: ${torrent.numLeechs}/${torrent.numIncomplete}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Share Ratio & Total Uploaded at a glance (with custom ratio / seeding-time limits inline!)
            val ratioLimitSuffix = if (torrent.ratioLimit >= 0.0) {
                " / ${FormatUtils.formatRatio(torrent.ratioLimit)}"
            } else ""
            val seedTimeLimitSuffix = if (torrent.seedingTimeLimit >= 0) {
                " • ⏱ ${FormatUtils.formatDuration(torrent.seedingTimeLimit * 60L)}"
            } else ""
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Uploaded: ${FormatUtils.formatBytes(torrent.uploaded, settings)}$seedTimeLimitSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Ratio: ${FormatUtils.formatRatio(torrent.ratio)}$ratioLimitSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (torrent.ratio >= 1.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (settings.showSessionTransferTotals) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Session ↓ ${FormatUtils.formatBytes(torrent.downloadedSession, settings)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Session ↑ ${FormatUtils.formatBytes(torrent.uploadedSession, settings)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Extra metadata badges
            val hasQueueBadge = settings.showQueuePositionOnCards && torrent.priority > 0
            val showBadges = (settings.showCategoryAndTagsOnCards &&
                (torrent.category.isNotBlank() || torrent.tags.isNotEmpty() || torrent.seqDl || torrent.forceStart)) ||
                hasQueueBadge || settings.showInfoHashOnCards
            if (showBadges && settings.cardDensity != CardDensity.COMPACT) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasQueueBadge) MiniBadge("#${torrent.priority}")
                    if (settings.showCategoryAndTagsOnCards && torrent.category.isNotBlank()) {
                        MiniBadge("📁 ${torrent.category}")
                    }
                    if (settings.showCategoryAndTagsOnCards) {
                        torrent.tags.forEach { tag ->
                            MiniBadge("#$tag")
                        }
                        if (torrent.seqDl) MiniBadge("Seq")
                        if (torrent.forceStart) MiniBadge("Forced")
                    }
                    if (settings.showInfoHashOnCards) {
                        MiniBadge(torrent.hash.take(8))
                    }
                }
            }

            if ((settings.showSavePathOnCards || settings.cardDensity == CardDensity.DETAILED) && torrent.savePath.isNotBlank()) {
                Text(
                    text = "📂 ${torrent.savePath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (settings.showTrackerOnCards && torrent.tracker.isNotBlank()) {
                Text(
                    text = "🌐 ${FormatUtils.extractTrackerHost(torrent.tracker)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniBadge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.extraSmall
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
