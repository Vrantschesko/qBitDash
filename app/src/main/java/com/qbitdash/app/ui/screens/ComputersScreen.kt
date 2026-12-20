package com.qbitdash.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.model.ComputerOverview
import com.qbitdash.app.model.ConnectionDiagnosticsReport
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.ui.components.ExpandedSpeedGraphSheet
import com.qbitdash.app.ui.components.InteractiveSpeedGraph
import com.qbitdash.app.ui.components.resolveSpeedColors
import com.qbitdash.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComputersScreen(
    settings: AppSettings,
    overviews: Map<String, ComputerOverview>,
    fleetSpeedHistory: List<SpeedSample>,
    isRefreshingFleet: Boolean,
    diagnosticsRunning: Boolean,
    diagnosticsReport: ConnectionDiagnosticsReport?,
    onRefreshFleet: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onPairNewComputer: () -> Unit,
    onEditComputer: (ServerProfile) -> Unit,
    onUnpairComputer: (ServerProfile) -> Unit,
    onManageComputer: (ServerProfile) -> Unit,
    onAddMagnetToComputer: (ServerProfile) -> Unit,
    onPauseAllOnComputer: (ServerProfile) -> Unit,
    onResumeAllOnComputer: (ServerProfile) -> Unit,
    onToggleAltSpeedOnComputer: (ServerProfile) -> Unit,
    onRunDiagnosticsOnComputer: (ServerProfile) -> Unit,
    onClearDiagnostics: () -> Unit
) {
    var inspectedServerId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUnpairTarget by remember { mutableStateOf<ServerProfile?>(null) }
    var showExpandedFleetGraph by rememberSaveable { mutableStateOf(false) }
    val (dlColor, ulColor) = resolveSpeedColors(settings)

    val activeId = settings.activeServer?.id
    val servers = settings.servers
    val (onlineCount, fleetDlSpeed, fleetUpSpeed, fleetFreeDisk, fleetTotalTorrents) = remember(servers, overviews) {
        var online = 0
        var dl = 0L
        var ul = 0L
        var disk = 0L
        var torrentsCount = 0
        for (i in servers.indices) {
            val ov = overviews[servers[i].id]
            if (ov != null && ov.isOnline) {
                online++
                dl += ov.serverState.dlInfoSpeed
                ul += ov.serverState.upInfoSpeed
                disk += ov.serverState.freeSpaceOnDisk
                torrentsCount += ov.totalTorrents
            }
        }
        FleetTotals(online, dl, ul, disk, torrentsCount)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Paired Computers", fontWeight = FontWeight.Bold)
                        Text(
                            text = "$onlineCount of ${servers.size} online",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshFleet) {
                        if (isRefreshingFleet) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh all computers")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPairNewComputer,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Pair Computer") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (servers.isNotEmpty() && settings.showFleetSummaryBanner) {
                item(key = "fleet-summary", contentType = "fleet-summary") {
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (servers.size > 1) "Combined Multi-PC Fleet Overview" else "PC Fleet Overview",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (settings.showDualSpeedInBrackets) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text("TOTAL UPLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "↑ " + FormatUtils.formatSpeed(fleetUpSpeed, settings),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ulColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text("TOTAL DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "↓ " + FormatUtils.formatSpeed(fleetDlSpeed, settings),
                                            style = MaterialTheme.typography.titleMedium,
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
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("TOTAL DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "↓ " + FormatUtils.formatSpeed(fleetDlSpeed, settings),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = dlColor
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("TOTAL UPLOAD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "↑ " + FormatUtils.formatSpeed(fleetUpSpeed, settings),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ulColor
                                        )
                                    }
                                }
                            }
                            if (settings.showFleetSpeedGraph && settings.showSpeedGraph) {
                                InteractiveSpeedGraph(
                                    samples = fleetSpeedHistory,
                                    settings = settings,
                                    onExpandClick = { showExpandedFleetGraph = true }
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$fleetTotalTorrents total torrents across $onlineCount PC(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Free Storage: ${FormatUtils.formatBytes(fleetFreeDisk, settings)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item(key = "hint-caption", contentType = "hint-caption") {
                Text(
                    text = "Tap any computer below to inspect its full system stats, storage, build info, and start managing its torrents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            items(servers, key = { it.id }, contentType = { "pc-card" }) { profile ->
                val ov = overviews[profile.id]
                val isActive = profile.id == activeId
                ComputerOverviewCard(
                    profile = profile,
                    overview = ov,
                    isActive = isActive,
                    settings = settings,
                    onClickInspect = {
                        onClearDiagnostics()
                        inspectedServerId = profile.id
                    },
                    onQuickManage = { onManageComputer(profile) }
                )
            }
        }
    }

    // Full Computer Details, Stats & Control Sheet when tapping a computer
    val inspectedProfile = servers.firstOrNull { it.id == inspectedServerId }
    if (inspectedProfile != null) {
        val ov = overviews[inspectedProfile.id] ?: ComputerOverview(profile = inspectedProfile, isChecking = true)
        ComputerDetailSheet(
            profile = inspectedProfile,
            overview = ov,
            isActive = inspectedProfile.id == activeId,
            canUnpair = servers.size > 1,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            diagnosticsRunning = diagnosticsRunning,
            diagnosticsReport = diagnosticsReport,
            onDismiss = { inspectedServerId = null },
            onRefresh = onRefreshFleet,
            onStartManaging = {
                inspectedServerId = null
                onManageComputer(inspectedProfile)
            },
            onAddMagnet = {
                inspectedServerId = null
                onAddMagnetToComputer(inspectedProfile)
            },
            onPauseAll = { onPauseAllOnComputer(inspectedProfile) },
            onResumeAll = { onResumeAllOnComputer(inspectedProfile) },
            onToggleAltSpeed = { onToggleAltSpeedOnComputer(inspectedProfile) },
            onRunDiagnostics = { onRunDiagnosticsOnComputer(inspectedProfile) },
            onEdit = {
                inspectedServerId = null
                onEditComputer(inspectedProfile)
            },
            onUnpair = { confirmUnpairTarget = inspectedProfile }
        )
    }

    if (showExpandedFleetGraph) {
        ExpandedSpeedGraphSheet(
            title = "Combined Multi-PC Fleet Speeds",
            samples = fleetSpeedHistory,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showExpandedFleetGraph = false }
        )
    }

    confirmUnpairTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmUnpairTarget = null },
            title = { Text("Unpair '${target.name}'?") },
            text = {
                Text("This removes '${target.name}' from qBitDash on your phone. Your torrents and files on the computer itself will not be touched.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmUnpairTarget = null
                        inspectedServerId = null
                        onUnpairComputer(target)
                    }
                ) { Text("Unpair") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnpairTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComputerOverviewCard(
    profile: ServerProfile,
    overview: ComputerOverview?,
    isActive: Boolean,
    settings: AppSettings,
    onClickInspect: () -> Unit,
    onQuickManage: () -> Unit
) {
    val isOnline = overview?.isOnline == true
    val hasChecked = overview != null && overview.lastCheckedMs > 0L

    ElevatedCard(
        onClick = onClickInspect,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top Row: Status Dot + Name + Badges + Quick Manage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isOnline -> Color(0xFF00E676)
                                    hasChecked -> MaterialTheme.colorScheme.error
                                    else -> Color(0xFFFFB300)
                                }
                            )
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isActive) {
                                StatusPill("Managing", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            if (profile.isDemo) {
                                StatusPill("Demo", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                            } else if (overview?.usingFallbackUrl == true) {
                                StatusPill("Worldwide", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        Text(
                            text = when {
                                isOnline -> "${overview?.appVersion?.ifBlank { "qBittorrent" }} • ${overview?.latencyMs ?: 0} ms • ${if (profile.isDemo) "Simulated PC" else profile.buildPrimaryBaseUrl()}"
                                hasChecked -> "Offline • ${overview?.lastError ?: "Unreachable"}"
                                else -> "Checking status… (${profile.buildPrimaryBaseUrl()})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AssistChip(
                    onClick = onQuickManage,
                    label = { Text(if (isActive) "Open" else "Manage") }
                )
            }

            if (overview != null && overview.isOnline) {
                val st = overview.serverState
                val dl = FormatUtils.formatSpeed(st.dlInfoSpeed, settings)
                val ul = FormatUtils.formatSpeed(st.upInfoSpeed, settings)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = (if (st.useAltSpeedLimits) "${settings.effectiveAltEmoji()} " else "") + "↓ $dl   •   ↑ $ul",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Free: ${FormatUtils.formatBytes(st.freeSpaceOnDisk, settings)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider()

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${overview.totalTorrents} Torrents (${overview.downloadingCount} DL • ${overview.seedingCount} Seed" +
                            (if (overview.pausedCount > 0) " • ${overview.pausedCount} Paused" else "") +
                            (if (overview.erroredCount > 0) " • ${overview.erroredCount} Error" else "") + ")",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Details & Stats →",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private data class FleetTotals(
    val onlineCount: Int,
    val dlSpeed: Long,
    val upSpeed: Long,
    val freeDisk: Long,
    val totalTorrents: Int
)

@Composable
private fun StatusPill(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = MaterialTheme.shapes.extraSmall) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComputerDetailSheet(
    profile: ServerProfile,
    overview: ComputerOverview,
    isActive: Boolean,
    canUnpair: Boolean,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    diagnosticsRunning: Boolean,
    diagnosticsReport: ConnectionDiagnosticsReport?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onStartManaging: () -> Unit,
    onAddMagnet: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onToggleAltSpeed: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onEdit: () -> Unit,
    onUnpair: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val st = overview.serverState
    val (dlColor, ulColor) = resolveSpeedColors(settings)
    var showExpandedPcGraph by rememberSaveable { mutableStateOf(false) }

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
            // Sheet Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (overview.isOnline) {
                                "● Online (${overview.latencyMs} ms) • ${overview.appVersion.ifBlank { "qBittorrent" }}"
                            } else {
                                "● Offline • ${overview.lastError ?: "Not reachable"}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overview.isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh PC stats")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Primary CTA: Start Managing This Computer!
                Button(
                    onClick = onStartManaging,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isActive) "Open Torrents Dashboard (${overview.totalTorrents})"
                        else "Start Managing '${profile.name}' (${overview.totalTorrents} Torrents)",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }

                // Direct Remote Quick Controls for This PC
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onAddMagnet) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Magnet Here")
                    }
                    OutlinedButton(onClick = onPauseAll) {
                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pause All")
                    }
                    OutlinedButton(onClick = onResumeAll) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resume All")
                    }
                    OutlinedButton(onClick = onToggleAltSpeed) {
                        Text(if (st.useAltSpeedLimits) "Disable Alt Speed ${settings.effectiveAltEmoji()}" else "Alt Speed ${settings.effectiveAltEmoji()}")
                    }
                    OutlinedButton(onClick = onRunDiagnostics, enabled = !diagnosticsRunning) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (diagnosticsRunning) "Testing…" else "Diagnostics")
                    }
                    if (!profile.isDemo) {
                        OutlinedButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit PC")
                        }
                    }
                    if (canUnpair) {
                        OutlinedButton(
                            onClick = onUnpair,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unpair")
                        }
                    }
                }

                // Live Diagnostics Report if triggered
                diagnosticsReport?.let { rep ->
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (rep.overallSuccess) "✅ Connection Diagnostics Passed" else "⚠️ Diagnostics Found Issues",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            rep.steps.forEach { step ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (step.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (step.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("${step.title}: ${step.detail}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Card 1: Real-Time Speeds & Graph
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Live Transfer Telemetry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (settings.showDualSpeedInBrackets) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("UPLOAD SPEED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = if (st.upRateLimit > 0) "Limit: ${FormatUtils.formatSpeed(st.upRateLimit, settings)}" else "Limit: Unlimited",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("DOWNLOAD SPEED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = if (st.dlRateLimit > 0) "Limit: ${FormatUtils.formatSpeed(st.dlRateLimit, settings)}" else "Limit: Unlimited",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("DOWNLOAD SPEED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "↓ " + FormatUtils.formatSpeed(st.dlInfoSpeed, settings),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = dlColor
                                    )
                                    Text(
                                        text = if (st.dlRateLimit > 0) "Limit: ${FormatUtils.formatSpeed(st.dlRateLimit, settings)}" else "Limit: Unlimited",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                                    Text("UPLOAD SPEED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "↑ " + FormatUtils.formatSpeed(st.upInfoSpeed, settings),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ulColor
                                    )
                                    Text(
                                        text = if (st.upRateLimit > 0) "Limit: ${FormatUtils.formatSpeed(st.upRateLimit, settings)}" else "Limit: Unlimited",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        if (settings.showSpeedGraph) {
                            InteractiveSpeedGraph(
                                samples = overview.speedHistory,
                                settings = settings,
                                onExpandClick = { showExpandedPcGraph = true }
                            )
                        }
                    }
                }

                // Card 2: Session & All-Time Lifetime Bandwidth Stats
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Session & Lifetime Bandwidth Stats", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        PcMetricRow(
                            "Session Downloaded", FormatUtils.formatBytes(st.dlInfoData, settings.useBinaryUnits),
                            "Session Uploaded", FormatUtils.formatBytes(st.upInfoData, settings.useBinaryUnits)
                        )
                        PcMetricRow(
                            "All-Time Downloaded", FormatUtils.formatBytes(st.alltimeDl, settings.useBinaryUnits),
                            "All-Time Uploaded", FormatUtils.formatBytes(st.alltimeUl, settings.useBinaryUnits)
                        )
                        PcMetricRow(
                            "Global Share Ratio", st.globalRatio,
                            "Wasted (Session)", FormatUtils.formatBytes(st.totalWastedSession, settings.useBinaryUnits)
                        )
                    }
                }

                // Card 3: Torrent Queue Breakdown & Active Transfers Preview
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Torrent Breakdown on This PC", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        PcMetricRow(
                            "Total Torrents", "${overview.totalTorrents}",
                            "Total Payload Size", FormatUtils.formatBytes(overview.totalTorrentsSizeBytes, settings.useBinaryUnits)
                        )
                        PcMetricRow(
                            "Downloading", "${overview.downloadingCount}",
                            "Seeding", "${overview.seedingCount}"
                        )
                        PcMetricRow(
                            "Completed", "${overview.completedCount}",
                            "Paused / Stopped", "${overview.pausedCount}"
                        )
                        PcMetricRow(
                            "Stalled / Queued", "${overview.stalledCount} / ${overview.queuedCount}",
                            "Checking / Errored", "${overview.checkingCount} / ${overview.erroredCount}"
                        )
                        PcMetricRow(
                            "Categories", "${overview.categoriesCount}",
                            "Tags", "${overview.tagsCount}"
                        )

                        if (overview.topActiveTorrents.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text("Top Active Transfers Right Now", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            overview.topActiveTorrents.forEach { t ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(t.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        LinearProgressIndicator(progress = { t.progress.toFloat() }, modifier = Modifier.fillMaxWidth().height(4.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${(t.progress * 100).toInt()}% • ${t.humanStateLabel()}", style = MaterialTheme.typography.labelSmall)
                                            Text(
                                                "↓ ${FormatUtils.formatSpeed(t.dlspeed, settings.useBinaryUnits, settings.showSpeedInBits)}  ↑ ${FormatUtils.formatSpeed(t.upspeed, settings.useBinaryUnits, settings.showSpeedInBits)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Card 4: Storage, Network Health & Desktop Build Info
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Storage, Network & Engine Info", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        PcMetricRow(
                            "Free Drive Space", FormatUtils.formatBytes(st.freeSpaceOnDisk, settings.useBinaryUnits),
                            "Network Status", st.connectionStatus.replaceFirstChar { it.uppercase() }
                        )
                        PcMetricRow(
                            "DHT Nodes", "${st.dhtNodes}",
                            "Peer Connections", "${st.totalPeerConnections}"
                        )
                        PcMetricRow(
                            "Disk Cache Hit Rate", st.readCacheHits,
                            "Queued I/O Jobs", "${st.queuedIoJobs}"
                        )
                        if (overview.listenPort > 0) {
                            PcMetricRow(
                                "Incoming Peer Port", "${overview.listenPort}",
                                "Response Ping", "${overview.latencyMs} ms"
                            )
                        }
                        if (overview.defaultSavePath.isNotBlank()) {
                            Text(
                                text = "Default Save Path: ${overview.defaultSavePath}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        PcMetricRow(
                            "qBittorrent", overview.appVersion.ifBlank { "—" },
                            "WebAPI", overview.webApiVersion.ifBlank { "—" }
                        )
                        if (overview.buildInfo.libtorrent.isNotBlank()) {
                            PcMetricRow(
                                "libtorrent", overview.buildInfo.libtorrent,
                                "Qt / Arch", "${overview.buildInfo.qt} (${overview.buildInfo.bitness}-bit)"
                            )
                            PcMetricRow(
                                "OpenSSL", overview.buildInfo.openssl,
                                "Boost", overview.buildInfo.boost
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                if (overview.usingFallbackUrl) Icons.Default.Public else Icons.Default.Dns,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Active Endpoint: ${overview.connectedUrl.ifBlank { profile.buildPrimaryBaseUrl() }}" +
                                    if (overview.usingFallbackUrl) " (Worldwide Fallback)" else " (Primary)",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        profile.buildFallbackBaseUrl()?.let { fb ->
                            Text(
                                text = "Configured Worldwide Fallback: $fb",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showExpandedPcGraph) {
        ExpandedSpeedGraphSheet(
            title = "${profile.name} Transfer Graph",
            samples = overview.speedHistory,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showExpandedPcGraph = false }
        )
    }
}

@Composable
private fun PcMetricRow(k1: String, v1: String, k2: String, v2: String) {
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
private fun MiniComputerSparkline(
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

        drawPath(path = buildLine { it.upSpeed }, color = ulColor.copy(alpha = 0.75f), style = Stroke(width = 3f, cap = StrokeCap.Round))
        drawPath(path = buildLine { it.dlSpeed }, color = dlColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}
