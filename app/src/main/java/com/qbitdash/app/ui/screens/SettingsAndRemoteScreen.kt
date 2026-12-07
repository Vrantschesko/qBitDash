package com.qbitdash.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.BracketStyle
import com.qbitdash.app.data.CardDensity
import com.qbitdash.app.data.DecimalPrecision
import com.qbitdash.app.data.GraphColorPalette
import com.qbitdash.app.data.GraphLineThickness
import com.qbitdash.app.data.ProgressBarThickness
import com.qbitdash.app.data.RollingTransferWindow
import com.qbitdash.app.data.SettingsRepository
import com.qbitdash.app.data.SpeedDisplayOrder
import com.qbitdash.app.data.SwipeCardAction
import com.qbitdash.app.data.ThemeMode
import com.qbitdash.app.data.TorrentSortField
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.service.NotificationHelper
import com.qbitdash.app.util.FormatUtils
import java.util.UUID
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppSettingsScreen(
    settings: AppSettings,
    settingsRepo: SettingsRepository,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSaveServer: (ServerProfile, Boolean) -> Unit,
    onDeleteServer: (String) -> Unit,
    onSwitchServer: (String) -> Unit,
    onOpenSetupGuide: () -> Unit,
    onForceResync: () -> Unit,
    onImportSettingsJson: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Standard, 1 = Advanced

    // Collapsible sections (progressive disclosure so 65+ settings never feel overwhelming!)
    var expServers by rememberSaveable { mutableStateOf(true) }
    var expTray by rememberSaveable { mutableStateOf(true) }
    var expAlerts by rememberSaveable { mutableStateOf(false) }
    var expAppearance by rememberSaveable { mutableStateOf(false) }
    var expBehavior by rememberSaveable { mutableStateOf(false) }
    var expAddDefaults by rememberSaveable { mutableStateOf(false) }
    var expBackup by rememberSaveable { mutableStateOf(false) }

    // Advanced tab collapsible sections
    var expAdvUnits by rememberSaveable { mutableStateOf(true) }
    var expAdvCards by rememberSaveable { mutableStateOf(true) }
    var expAdvSync by rememberSaveable { mutableStateOf(false) }
    var expAdvAutomation by rememberSaveable { mutableStateOf(false) }

    var editingServer by remember { mutableStateOf<ServerProfile?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun matchesSearch(vararg keywords: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return keywords.any { it.lowercase().contains(q) }
    }

    var showSearchField by rememberSaveable { mutableStateOf(false) }
    val isSearching = query.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("App Settings", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        onClick = {
                            showSearchField = !showSearchField
                            if (!showSearchField) query = ""
                        }
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search settings")
                    }
                    IconButton(onClick = onOpenSetupGuide) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "PC Setup Guide")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Standard") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Advanced") }
                )
            }

            AnimatedVisibility(visible = showSearchField) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Standard & Advanced settings (brackets, Mbps, quiet hours…)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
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
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                // ================= STANDARD TAB =================
                if (activeTab == 0 || isSearching) {

            // 1. Server Profiles
            if (matchesSearch("server", "pc", "ip", "port", "https", "ssl", "tailscale", "fallback", "password", "demo")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Dns,
                        title = "PC Servers & Connections",
                        subtitle = "${settings.servers.size} profile(s) • Active: ${settings.activeServer?.name ?: "None"}",
                        expanded = expServers || isSearching,
                        onToggle = { expServers = !expServers }
                    ) {
                        settings.servers.forEach { srv ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = (if (srv.id == settings.activeServer?.id) "● " else "○ ") + srv.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (srv.id == settings.activeServer?.id) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(
                                        text = if (srv.isDemo) "Interactive Demo Server" else srv.buildPrimaryBaseUrl(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    if (srv.id != settings.activeServer?.id) {
                                        TextButton(onClick = { onSwitchServer(srv.id) }) { Text("Use") }
                                    }
                                    if (!srv.isDemo) {
                                        IconButton(onClick = { editingServer = srv }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit server")
                                        }
                                    }
                                    if (settings.servers.size > 1) {
                                        IconButton(onClick = { onDeleteServer(srv.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete server", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    editingServer = ServerProfile(id = UUID.randomUUID().toString(), name = "My PC")
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Add PC Server")
                            }
                            OutlinedButton(onClick = onOpenSetupGuide) {
                                Text("PC Setup Guide")
                            }
                        }
                    }
                }
            }

            // 2. Background Monitor & Live Notification Tray
            if (matchesSearch("background", "notification", "tray", "speed", "poll", "refresh", "boot", "battery", "wifi")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Notifications,
                        title = "Background Service & Live Speed Tray",
                        subtitle = if (settings.backgroundServiceEnabled) "Enabled (every ${settings.backgroundPollIntervalMs / 1000}s)" else "Off",
                        expanded = expTray || isSearching,
                        onToggle = { expTray = !expTray }
                    ) {
                        SettingSwitchItem(
                            title = "Keep Running in Background (Live Speed Tray)",
                            subtitle = "Displays persistent ↓ DL / ↑ UL speeds & quick controls in your notification shade",
                            checked = settings.backgroundServiceEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onUpdateSettings { it.copy(backgroundServiceEnabled = enabled) }
                            }
                        )
                        SettingSwitchItem(
                            title = "Auto-Start Speed Tray on Phone Reboot",
                            subtitle = "Resume monitoring automatically after restarting your phone",
                            checked = settings.autoStartServiceOnBoot,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoStartServiceOnBoot = v) } }
                        )
                        SettingSwitchItem(
                            title = "Background Sync on Wi-Fi / VPN Only",
                            subtitle = "Pause background polling on cellular data unless connected to Tailscale/VPN",
                            checked = settings.wifiOnlyBackgroundSync,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlyBackgroundSync = v) } }
                        )

                        val fgSec = (settings.foregroundPollIntervalMs / 1000L).toInt().coerceIn(1, 30)
                        Text("In-App Refresh Interval: ${fgSec}s", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = fgSec.toFloat(),
                            onValueChange = { s -> onUpdateSettings { it.copy(foregroundPollIntervalMs = s.toLong() * 1000L) } },
                            valueRange = 1f..30f,
                            steps = 28
                        )

                        val bgSec = (settings.backgroundPollIntervalMs / 1000L).toInt().coerceIn(2, 120)
                        Text("Background Tray Refresh Interval: ${bgSec}s", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = bgSec.toFloat(),
                            onValueChange = { s -> onUpdateSettings { it.copy(backgroundPollIntervalMs = s.toLong() * 1000L) } },
                            valueRange = 2f..120f
                        )

                        HorizontalDivider()
                        Text("Customize Notification Tray Content", style = MaterialTheme.typography.labelLarge)
                        SettingSwitchItem("Show Active Download / Seed Counts", "e.g. 2 DL • 8 Seed", settings.notifShowActiveCounts) { v ->
                            onUpdateSettings { it.copy(notifShowActiveCounts = v) }
                        }
                        SettingSwitchItem("Show Free PC Disk Space", "e.g. Free: 512 GiB", settings.notifShowFreeDiskSpace) { v ->
                            onUpdateSettings { it.copy(notifShowFreeDiskSpace = v) }
                        }
                        SettingSwitchItem("Show Session Downloaded / Uploaded Totals", "Total data transferred this session", settings.notifShowSessionTotals) { v ->
                            onUpdateSettings { it.copy(notifShowSessionTotals = v) }
                        }
                        SettingSwitchItem("Show Alt Speed Badge in Tray", "Prefix speeds with ${settings.effectiveAltEmoji()} when capped", settings.notifShowAltSpeedBadge) { v ->
                            onUpdateSettings { it.copy(notifShowAltSpeedBadge = v) }
                        }
                        SettingSwitchItem("Show Quick Action Buttons in Shade", "Pause/Resume All, Alt Speed, Stop Monitor", settings.notifShowActionButtons) { v ->
                            onUpdateSettings { it.copy(notifShowActionButtons = v) }
                        }
                        SettingSwitchItem("Priority Notification", "Keep speed notification near the top of your shade & status bar (still silent)", settings.notifHighPriority) { v ->
                            onUpdateSettings { it.copy(notifHighPriority = v) }
                            if (settings.backgroundServiceEnabled) {
                                com.qbitdash.app.service.QbitMonitorService.restoreNotification(context)
                            }
                        }

                        // Unrestricted Battery helper
                        val pm = context.getSystemService(PowerManager::class.java)
                        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                        if (!ignoringBattery) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(i)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.BatteryChargingFull, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Allow Unrestricted Background Battery")
                            }
                        }
                    }
                }
            }

            // 3. Offline, Completion & Disk Space Alerts
            if (matchesSearch("offline", "alert", "complete", "finish", "disk", "space", "retry")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Notifications,
                        title = "Offline, Completion & Disk Alerts",
                        subtitle = "Offline alert after ${settings.offlineAlertFailureThreshold} failed checks",
                        expanded = expAlerts || isSearching,
                        onToggle = { expAlerts = !expAlerts }
                    ) {
                        SettingSwitchItem(
                            title = "Notify If PC / qBittorrent Goes Offline",
                            subtitle = "Alerts you when your PC stops responding",
                            checked = settings.notifyOnServerOffline,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnServerOffline = v) } }
                        )
                        Text("Consecutive Retries Before Offline Alert: ${settings.offlineAlertFailureThreshold}", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = settings.offlineAlertFailureThreshold.toFloat(),
                            onValueChange = { n -> onUpdateSettings { it.copy(offlineAlertFailureThreshold = n.toInt()) } },
                            valueRange = 1f..10f,
                            steps = 8
                        )
                        SettingSwitchItem(
                            title = "Notify When PC Reconnects",
                            subtitle = "Post recovery notification when server comes back online",
                            checked = settings.notifyOnServerBackOnline,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnServerBackOnline = v) } }
                        )
                        SettingSwitchItem(
                            title = "Notify When Torrent Finishes Downloading",
                            subtitle = "Alert on your phone as soon as a torrent reaches 100%",
                            checked = settings.notifyOnTorrentCompleted,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnTorrentCompleted = v) } }
                        )
                        SettingSwitchItem(
                            title = "Low PC Disk Space Warning",
                            subtitle = "Alert when PC free drive space drops below ${settings.lowDiskSpaceThresholdGb} GB",
                            checked = settings.notifyOnLowDiskSpace,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnLowDiskSpace = v) } }
                        )
                        if (settings.notifyOnLowDiskSpace) {
                            Slider(
                                value = settings.lowDiskSpaceThresholdGb.toFloat(),
                                onValueChange = { gb -> onUpdateSettings { it.copy(lowDiskSpaceThresholdGb = gb.toInt()) } },
                                valueRange = 5f..250f
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    NotificationHelper.sendOfflineAlert(
                                        context,
                                        settings.activeServer?.name ?: "Test PC",
                                        "This is a test offline alert notification from qBitDash!"
                                    )
                                    onShowMessage("Sent test alert to your notification shade")
                                }
                            }
                        ) {
                            Text("Send Test Offline Alert")
                        }
                    }
                }
            }

            // 4. Appearance & Display
            if (matchesSearch("theme", "dark", "light", "amoled", "black", "dynamic", "material", "density", "compact", "graph", "awake", "haptic", "emoji", "alt", "normal", "turtle", "speed")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Palette,
                        title = "Appearance & Display",
                        subtitle = "${settings.themeMode.label} • ${settings.cardDensity.name}",
                        expanded = expAppearance || isSearching,
                        onToggle = { expAppearance = !expAppearance }
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { m ->
                                FilterChip(
                                    selected = settings.themeMode == m,
                                    onClick = { onUpdateSettings { it.copy(themeMode = m) } },
                                    label = { Text(m.label) }
                                )
                            }
                        }
                        SettingSwitchItem("Material You Dynamic Colors", "Adapt colors to your phone's wallpaper (Android 12+)", settings.useDynamicColors) { v ->
                            onUpdateSettings { it.copy(useDynamicColors = v) }
                        }
                        SettingSwitchItem("Pure AMOLED Black Mode", "True #000000 background in Dark Theme", settings.amoledPureBlack) { v ->
                            onUpdateSettings { it.copy(amoledPureBlack = v) }
                        }
                        Text("Torrent Card Density", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardDensity.entries.forEach { d ->
                                FilterChip(
                                    selected = settings.cardDensity == d,
                                    onClick = { onUpdateSettings { it.copy(cardDensity = d) } },
                                    label = { Text(d.name) }
                                )
                            }
                        }
                        SettingSwitchItem("Show Live Transfer Speed Sparkline Graph", "Real-time dual-line DL/UL chart", settings.showSpeedGraph) { v ->
                            onUpdateSettings { it.copy(showSpeedGraph = v) }
                        }
                        SettingSwitchItem("Show Category & Tag Chips on Cards", "Display 📁 Category and #tag pills", settings.showCategoryAndTagsOnCards) { v ->
                            onUpdateSettings { it.copy(showCategoryAndTagsOnCards = v) }
                        }
                        SettingSwitchItem("Show Seeds & Peers Counts on Cards", "Display S: x/y • P: x/y", settings.showSeedsPeersOnCards) { v ->
                            onUpdateSettings { it.copy(showSeedsPeersOnCards = v) }
                        }
                        SettingSwitchItem("Show PC Save Path on Cards", "Display target drive/folder directly on list cards", settings.showSavePathOnCards) { v ->
                            onUpdateSettings { it.copy(showSavePathOnCards = v) }
                        }
                        SettingSwitchItem("Show Tracker Hostname on Cards", "Display primary announce tracker domain", settings.showTrackerOnCards) { v ->
                            onUpdateSettings { it.copy(showTrackerOnCards = v) }
                        }
                        SettingSwitchItem("Keep Screen Awake While Open", "Prevent screen timeout while monitoring live dashboard", settings.keepScreenAwake) { v ->
                            onUpdateSettings { it.copy(keepScreenAwake = v) }
                        }
                        SettingSwitchItem("Tactile Haptic Feedback", "Subtle vibration on quick actions & selection", settings.hapticFeedbackEnabled) { v ->
                            onUpdateSettings { it.copy(hapticFeedbackEnabled = v) }
                        }

                        HorizontalDivider()
                        Text("Speed Mode Emojis (Normal & Alt)", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Type or paste any emoji from your keyboard, or tap a preset below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = settings.normalSpeedEmoji,
                                onValueChange = { raw ->
                                    onUpdateSettings { it.copy(normalSpeedEmoji = raw.take(8)) }
                                },
                                label = { Text("Normal Speed") },
                                placeholder = { Text("⚡") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = settings.altSpeedEmoji,
                                onValueChange = { raw ->
                                    onUpdateSettings { it.copy(altSpeedEmoji = raw.take(8)) }
                                },
                                label = { Text("Alt Speed") },
                                placeholder = { Text("🐢") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("Normal Speed Presets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("⚡", "🚀", "🔥", "🏎️", "💨", "🟢").forEach { preset ->
                                FilterChip(
                                    selected = settings.effectiveNormalEmoji() == preset,
                                    onClick = { onUpdateSettings { it.copy(normalSpeedEmoji = preset) } },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        Text("Alt Speed Presets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("🐢", "🐌", "🌙", "🛌", "🪶", "🟠").forEach { preset ->
                                FilterChip(
                                    selected = settings.effectiveAltEmoji() == preset,
                                    onClick = { onUpdateSettings { it.copy(altSpeedEmoji = preset) } },
                                    label = { Text(preset) }
                                )
                            }
                        }
                    }
                }
            }

            // 5. Units, Sorting, Swipe Gestures & Confirmations
            if (matchesSearch("unit", "mib", "mb", "mbps", "bit", "sort", "filter", "swipe", "gesture", "delete", "confirm", "clipboard")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Tune,
                        title = "Units, Gestures & Dashboard Behavior",
                        subtitle = if (settings.showSpeedInBits) "Mbps (Bits)" else if (settings.useBinaryUnits) "MiB/s (Binary)" else "MB/s (Decimal)",
                        expanded = expBehavior || isSearching,
                        onToggle = { expBehavior = !expBehavior }
                    ) {
                        SettingSwitchItem("Use Binary Units (KiB, MiB, GiB)", "Matches desktop qBittorrent (1024 base)", settings.useBinaryUnits) { v ->
                            onUpdateSettings { it.copy(useBinaryUnits = v) }
                        }
                        SettingSwitchItem("Display Transfer Speeds in Bits (Mbps)", "Use megabits/sec as primary speed unit", settings.showSpeedInBits) { v ->
                            onUpdateSettings {
                                val nextOrder = when {
                                    it.showDualSpeedInBrackets && v -> SpeedDisplayOrder.BITS_THEN_BYTES
                                    it.showDualSpeedInBrackets && !v -> SpeedDisplayOrder.BYTES_THEN_BITS
                                    v -> SpeedDisplayOrder.BITS_ONLY
                                    else -> SpeedDisplayOrder.BYTES_ONLY
                                }
                                it.copy(showSpeedInBits = v, speedDisplayOrder = nextOrder)
                            }
                        }
                        SettingSwitchItem(
                            "Show Dual Speeds in Brackets (MiB/s & Mbps)",
                            "Preview: ${FormatUtils.formatSpeed(44_564_480L, settings)} — customize order & brackets in Advanced tab",
                            settings.showDualSpeedInBrackets
                        ) { enabled ->
                            onUpdateSettings {
                                val nextOrder = if (enabled) {
                                    if (it.showSpeedInBits) SpeedDisplayOrder.BITS_THEN_BYTES else SpeedDisplayOrder.BYTES_THEN_BITS
                                } else {
                                    if (it.showSpeedInBits) SpeedDisplayOrder.BITS_ONLY else SpeedDisplayOrder.BYTES_ONLY
                                }
                                it.copy(showDualSpeedInBrackets = enabled, speedDisplayOrder = nextOrder)
                            }
                        }
                        SettingSwitchItem("Dash Out Zero Speeds", "Show '—' instead of '0 B/s' on idle torrents", settings.hideZeroSpeeds) { v ->
                            onUpdateSettings { it.copy(hideZeroSpeeds = v) }
                        }
                        Text("Default Startup Filter", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(TorrentStateGroup.ALL, TorrentStateGroup.DOWNLOADING, TorrentStateGroup.ACTIVE, TorrentStateGroup.SEEDING).forEach { g ->
                                FilterChip(
                                    selected = settings.defaultFilterGroup == g,
                                    onClick = { onUpdateSettings { it.copy(defaultFilterGroup = g) } },
                                    label = { Text(g.label) }
                                )
                            }
                        }
                        Text("Default Startup Sort", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TorrentSortField.entries.forEach { f ->
                                FilterChip(
                                    selected = settings.defaultSortField == f,
                                    onClick = { onUpdateSettings { it.copy(defaultSortField = f) } },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                        Text("Swipe Right on Card Action", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SwipeCardAction.entries.forEach { a ->
                                FilterChip(
                                    selected = settings.swipeRightAction == a,
                                    onClick = { onUpdateSettings { it.copy(swipeRightAction = a) } },
                                    label = { Text(a.label) }
                                )
                            }
                        }
                        Text("Swipe Left on Card Action", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SwipeCardAction.entries.forEach { a ->
                                FilterChip(
                                    selected = settings.swipeLeftAction == a,
                                    onClick = { onUpdateSettings { it.copy(swipeLeftAction = a) } },
                                    label = { Text(a.label) }
                                )
                            }
                        }
                        SettingSwitchItem("Confirm Before Deleting Torrents", "Ask before removing torrents", settings.confirmBeforeDelete) { v ->
                            onUpdateSettings { it.copy(confirmBeforeDelete = v) }
                        }
                        SettingSwitchItem("Pre-check 'Delete Files on PC' in Delete Dialog", "Default checkbox state when deleting", settings.defaultDeleteFilesWithTorrent) { v ->
                            onUpdateSettings { it.copy(defaultDeleteFilesWithTorrent = v) }
                        }
                        SettingSwitchItem("Confirm Pause All / Resume All", "Prevent accidental global state changes", settings.confirmGlobalPauseResume) { v ->
                            onUpdateSettings { it.copy(confirmGlobalPauseResume = v) }
                        }
                        SettingSwitchItem("Auto-Detect Magnet Links on Clipboard", "Show 1-tap paste banner in Add Torrent sheet", settings.autoDetectClipboardMagnet) { v ->
                            onUpdateSettings { it.copy(autoDetectClipboardMagnet = v) }
                        }
                    }
                }
            }

            // 6. Add Torrent & Magnet Defaults
            if (matchesSearch("magnet", "add", "default", "paused", "sequential", "save path", "category", "subfolder")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Add,
                        title = "Magnet & Add Torrent Defaults",
                        subtitle = "Pre-filled choices when opening magnet links",
                        expanded = expAddDefaults || isSearching,
                        onToggle = { expAddDefaults = !expAddDefaults }
                    ) {
                        SettingSwitchItem("Add Torrents in Paused State by Default", "Review files before downloading", settings.defaultAddStartPaused) { v ->
                            onUpdateSettings { it.copy(defaultAddStartPaused = v) }
                        }
                        SettingSwitchItem("Enable Sequential Download by Default", "Download pieces sequentially", settings.defaultAddSequential) { v ->
                            onUpdateSettings { it.copy(defaultAddSequential = v) }
                        }
                        SettingSwitchItem("Prioritize First & Last Pieces by Default", "Fast media header preview", settings.defaultAddFirstLastPiecePrio) { v ->
                            onUpdateSettings { it.copy(defaultAddFirstLastPiecePrio = v) }
                        }
                        SettingSwitchItem("Enable Auto TMM by Default", "Automatic Category-based folder management", settings.defaultAddAutoTmm) { v ->
                            onUpdateSettings { it.copy(defaultAddAutoTmm = v) }
                        }
                        SettingSwitchItem("Remember Last Selected Category", "Pre-select previous category on new magnets", settings.rememberLastUsedCategory) { v ->
                            onUpdateSettings { it.copy(rememberLastUsedCategory = v) }
                        }
                        OutlinedTextField(
                            value = settings.defaultSavePathOverride,
                            onValueChange = { path -> onUpdateSettings { it.copy(defaultSavePathOverride = path) } },
                            label = { Text("Default PC Save Path Override (Optional)") },
                            placeholder = { Text("Leave blank to use PC's default path") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 7. Backup & Reset
            if (matchesSearch("backup", "export", "reset", "guide", "help")) {
                item {
                    CollapsibleSettingsCard(
                        icon = Icons.Default.Restore,
                        title = "Setup Guide, Backup & Reset",
                        subtitle = "Export settings JSON or restore defaults",
                        expanded = expBackup || isSearching,
                        onToggle = { expBackup = !expBackup }
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val json = settingsRepo.exportToJsonString(settings, includePasswords = settings.includePasswordsInExport)
                                    clipboard.setText(AnnotatedString(json))
                                    onShowMessage("Copied Settings JSON to clipboard")
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Settings JSON")
                            }
                            OutlinedButton(
                                onClick = onResetDefaults,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Reset UI Defaults")
                            }
                        }
                    }
                }
            }
                } // end Standard tab

                // ================= ADVANCED TAB =================
                if (activeTab == 1 || isSearching) {

                    // A1. Dual Speed, Units, Brackets & Precision
                    if (matchesSearch("dual", "bracket", "speed", "mib", "mbps", "bit", "byte", "decimal", "precision", "size", "progress", "percent", "unit")) {
                        item {
                            val sampleSpeed = FormatUtils.formatSpeed(44_564_480L, settings)
                            val sampleSize = FormatUtils.formatBytes(5_184_673_792L, settings)
                            val samplePct = FormatUtils.formatProgressPercent(0.684, settings.showExactProgressDecimals)
                            CollapsibleSettingsCard(
                                icon = Icons.Default.Speed,
                                title = "Dual Speeds, Brackets & Precision",
                                subtitle = sampleSpeed,
                                expanded = expAdvUnits || isSearching,
                                onToggle = { expAdvUnits = !expAdvUnits }
                            ) {
                                // Live Format Preview Card
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("LIVE PREVIEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "↓ $sampleSpeed",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Downloading • $samplePct of $sampleSize",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                SettingSwitchItem(
                                    title = "Display Dual Speeds in Brackets",
                                    subtitle = "Show both MiB/s (or MB/s) and Mbps side-by-side everywhere",
                                    checked = settings.showDualSpeedInBrackets,
                                    onCheckedChange = { enabled ->
                                        onUpdateSettings {
                                            val nextOrder = if (enabled) {
                                                if (it.showSpeedInBits) SpeedDisplayOrder.BITS_THEN_BYTES else SpeedDisplayOrder.BYTES_THEN_BITS
                                            } else {
                                                if (it.showSpeedInBits) SpeedDisplayOrder.BITS_ONLY else SpeedDisplayOrder.BYTES_ONLY
                                            }
                                            it.copy(showDualSpeedInBrackets = enabled, speedDisplayOrder = nextOrder)
                                        }
                                    }
                                )

                                Text("Speed Format & Unit Order", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val byteUnit = if (settings.useBinaryUnits) "MiB/s" else "MB/s"
                                    val b = settings.bracketStyle
                                    listOf(
                                        SpeedDisplayOrder.BYTES_THEN_BITS to "$byteUnit ${b.open}Mbps${b.close}",
                                        SpeedDisplayOrder.BITS_THEN_BYTES to "Mbps ${b.open}$byteUnit${b.close}",
                                        SpeedDisplayOrder.BINARY_THEN_DECIMAL to "MiB/s ${b.open}MB/s${b.close}",
                                        SpeedDisplayOrder.BYTES_ONLY to "$byteUnit Only",
                                        SpeedDisplayOrder.BITS_ONLY to "Mbps Only"
                                    ).forEach { (order, chipLabel) ->
                                        FilterChip(
                                            selected = settings.effectiveSpeedOrder() == order,
                                            onClick = {
                                                onUpdateSettings {
                                                    val isDual = order == SpeedDisplayOrder.BYTES_THEN_BITS ||
                                                        order == SpeedDisplayOrder.BITS_THEN_BYTES ||
                                                        order == SpeedDisplayOrder.BINARY_THEN_DECIMAL
                                                    val bitsPrimary = order == SpeedDisplayOrder.BITS_ONLY ||
                                                        order == SpeedDisplayOrder.BITS_THEN_BYTES
                                                    it.copy(
                                                        showDualSpeedInBrackets = isDual,
                                                        showSpeedInBits = bitsPrimary,
                                                        speedDisplayOrder = order
                                                    )
                                                }
                                            },
                                            label = { Text(chipLabel) }
                                        )
                                    }
                                }

                                Text("Bracket Style", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BracketStyle.entries.forEach { style ->
                                        FilterChip(
                                            selected = settings.bracketStyle == style,
                                            onClick = { onUpdateSettings { it.copy(bracketStyle = style) } },
                                            label = { Text(style.label) }
                                        )
                                    }
                                }

                                Text("Number Decimal Precision", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DecimalPrecision.entries.forEach { prec ->
                                        FilterChip(
                                            selected = settings.decimalPrecision == prec,
                                            onClick = { onUpdateSettings { it.copy(decimalPrecision = prec) } },
                                            label = { Text(prec.label) }
                                        )
                                    }
                                }

                                SettingSwitchItem(
                                    title = "Show Dual Speeds in Live Notification Tray",
                                    subtitle = "Include bracketed secondary speed right inside the notification shade",
                                    checked = settings.showDualSpeedInNotification,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showDualSpeedInNotification = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Dual File Sizes in Brackets",
                                    subtitle = "Display both GiB and GB side-by-side (e.g. 4.83 GiB (5.18 GB))",
                                    checked = settings.showDualSizeInBrackets,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showDualSizeInBrackets = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Exact Progress Decimals",
                                    subtitle = "Display 68.4% instead of rounded 68%",
                                    checked = settings.showExactProgressDecimals,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showExactProgressDecimals = v) } }
                                )
                            }
                        }
                    }

                    // A2. Advanced Torrent Card, Graph & UI Tuning
                    if (matchesSearch("card", "graph", "history", "progress", "bar", "thickness", "queue", "ratio", "remaining", "hash", "limit", "clock", "24", "add", "expand", "session", "upload", "download", "totals", "daily", "rolling", "24h", "12h", "6h", "3h")) {
                        item {
                            CollapsibleSettingsCard(
                                icon = Icons.Default.Palette,
                                title = "Advanced Card Telemetry & Graph",
                                subtitle = "Progress bar, graph window (${settings.speedGraphHistorySize} pts), extra badges",
                                expanded = expAdvCards || isSearching,
                                onToggle = { expAdvCards = !expAdvCards }
                            ) {
                                SettingSwitchItem(
                                    title = "Show Remaining Bytes on Torrent Cards",
                                    subtitle = "Append e.g. '1.54 GiB left' on active downloads",
                                    checked = settings.showRemainingSizeOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showRemainingSizeOnCards = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Session Upload & Download Totals",
                                    subtitle = "Display session DL/UL data in the dashboard header and on torrent cards",
                                    checked = settings.showSessionTransferTotals,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showSessionTransferTotals = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Daily Upload & Download (Since 00:00)",
                                    subtitle = "Track data transferred since midnight using qBittorrent lifetime counters",
                                    checked = settings.showDailyTransferTotals,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showDailyTransferTotals = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Rolling Window Upload & Download",
                                    subtitle = "Track data transferred over a rolling 3h / 6h / 12h / 24h window",
                                    checked = settings.showRollingTransferTotals,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showRollingTransferTotals = v) } }
                                )
                                if (settings.showRollingTransferTotals) {
                                    Text("Rolling Window Length", style = MaterialTheme.typography.labelLarge)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        RollingTransferWindow.entries.forEach { win ->
                                            FilterChip(
                                                selected = settings.rollingTransferWindow == win,
                                                onClick = { onUpdateSettings { it.copy(rollingTransferWindow = win) } },
                                                label = { Text("Last ${win.label}") }
                                            )
                                        }
                                    }
                                }
                                SettingSwitchItem(
                                    title = "Always Show Share Ratio While Downloading",
                                    subtitle = "Show Ratio next to ETA even before 100%",
                                    checked = settings.alwaysShowRatioOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(alwaysShowRatioOnCards = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Queue Position Badges (#1, #2)",
                                    subtitle = "Display queue priority number on queued/downloading cards",
                                    checked = settings.showQueuePositionOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showQueuePositionOnCards = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Per-Torrent Speed Cap Badges",
                                    subtitle = "Display 'Cap ↓… ↑…' chip when individual torrent limits are set",
                                    checked = settings.showPerTorrentLimitsOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showPerTorrentLimitsOnCards = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Short InfoHash Prefix on Cards",
                                    subtitle = "Display 8-character torrent infohash tag for power debugging",
                                    checked = settings.showInfoHashOnCards,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showInfoHashOnCards = v) } }
                                )

                                Text("Progress Bar Thickness", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ProgressBarThickness.entries.forEach { t ->
                                        FilterChip(
                                            selected = settings.progressBarThickness == t,
                                            onClick = { onUpdateSettings { it.copy(progressBarThickness = t) } },
                                            label = { Text(t.label) }
                                        )
                                    }
                                }

                                Text("Speed Graph Length: ${settings.speedGraphHistorySize} samples", style = MaterialTheme.typography.bodyMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(20, 40, 60, 120, 180, 300).forEach { pts ->
                                        FilterChip(
                                            selected = settings.speedGraphHistorySize == pts,
                                            onClick = { onUpdateSettings { it.copy(speedGraphHistorySize = pts) } },
                                            label = { Text("$pts pts") }
                                        )
                                    }
                                }

                                Text("Speed & Graph Color Palette", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    GraphColorPalette.entries.forEach { pal ->
                                        FilterChip(
                                            selected = settings.graphColorPalette == pal,
                                            onClick = { onUpdateSettings { it.copy(graphColorPalette = pal) } },
                                            label = { Text(pal.label) }
                                        )
                                    }
                                }
                                if (settings.graphColorPalette == GraphColorPalette.CUSTOM) {
                                    com.qbitdash.app.ui.components.CustomSpeedColorPickerSection(
                                        settings = settings,
                                        onUpdateSettings = onUpdateSettings
                                    )
                                }

                                Text("Graph Line Thickness", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GraphLineThickness.entries.forEach { th ->
                                        FilterChip(
                                            selected = settings.graphLineThickness == th,
                                            onClick = { onUpdateSettings { it.copy(graphLineThickness = th) } },
                                            label = { Text(th.label) }
                                        )
                                    }
                                }

                                Text("Inline Graph Height: ${settings.graphHeightDp}dp", style = MaterialTheme.typography.bodyMedium)
                                Slider(
                                    value = settings.graphHeightDp.toFloat(),
                                    onValueChange = { v -> onUpdateSettings { it.copy(graphHeightDp = v.toInt()) } },
                                    valueRange = 44f..150f
                                )

                                SettingSwitchItem(
                                    title = "Gradient Area Fill Under Graph Lines",
                                    subtitle = "Soft translucent fill below Download & Upload curves",
                                    checked = settings.graphFillArea,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(graphFillArea = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Smooth Curved Graph Lines",
                                    subtitle = "Use smooth Bezier curves instead of jagged straight segments",
                                    checked = settings.graphSmoothCurves,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(graphSmoothCurves = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Horizontal Gridlines & Peak Speed",
                                    subtitle = "Display dashed guide lines and current Peak scale value",
                                    checked = settings.graphShowGridAndScale,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(graphShowGridAndScale = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Color Legend Dots (UL / DL)",
                                    subtitle = "Display color-coded UL and DL indicators above graphs",
                                    checked = settings.graphShowLegend,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(graphShowLegend = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Show Combined Speed Graph in Multi-PC Fleet Overview",
                                    subtitle = "Display live combined speed chart on the PCs screen",
                                    checked = settings.showFleetSpeedGraph,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showFleetSpeedGraph = v) } }
                                )

                                SettingSwitchItem(
                                    title = "Use 24-Hour Clock Format",
                                    subtitle = "Format dates as 22:15 instead of 10:15 PM",
                                    checked = settings.use24HourClock,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(use24HourClock = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Auto-Expand Advanced Options in Add Torrent Sheet",
                                    subtitle = "Immediately show sequential, tags, limits & layout when opening magnets",
                                    checked = settings.autoExpandAddTorrentAdvanced,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoExpandAddTorrentAdvanced = v) } }
                                )
                            }
                        }
                    }

                    // A3. Multi-PC Fleet & Sync Engine
                    if (matchesSearch("fleet", "multi", "pc", "sync", "idle", "battery", "poll", "resync", "rid")) {
                        item {
                            CollapsibleSettingsCard(
                                icon = Icons.Default.Sync,
                                title = "Multi-PC Fleet & Sync Engine",
                                subtitle = "Fleet banner, parallel polling, idle battery backoff",
                                expanded = expAdvSync || isSearching,
                                onToggle = { expAdvSync = !expAdvSync }
                            ) {
                                SettingSwitchItem(
                                    title = "Show Combined Multi-PC Fleet Summary Banner",
                                    subtitle = "Aggregate DL/UL speed & total free storage across all paired PCs",
                                    checked = settings.showFleetSummaryBanner,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(showFleetSummaryBanner = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Auto-Refresh All Paired Computers on PCs Tab",
                                    subtitle = "Poll every paired PC in parallel while viewing the PCs list",
                                    checked = settings.autoPollAllComputers,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoPollAllComputers = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Smart Idle Background Polling Backoff",
                                    subtitle = "Automatically poll 2× slower in background when 0 B/s is transferring to save battery",
                                    checked = settings.idleSlowPollingEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(idleSlowPollingEnabled = v) } }
                                )
                                OutlinedButton(onClick = onForceResync) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Force Full Server Resync (Reset rid=0)")
                                }
                            }
                        }
                    }

                    // A4. Advanced Alerts, Quiet Hours & Backup Import
                    if (matchesSearch("quiet", "hours", "error", "disk", "queue", "alert", "import", "export", "password", "json", "backup")) {
                        item {
                            CollapsibleSettingsCard(
                                icon = Icons.Default.Notifications,
                                title = "Advanced Alerts, Quiet Hours & Backup",
                                subtitle = if (settings.quietHoursEnabled) "Quiet ${settings.quietHoursStart}:00–${settings.quietHoursEnd}:00" else "Torrent errors, disk queue & JSON import",
                                expanded = expAdvAutomation || isSearching,
                                onToggle = { expAdvAutomation = !expAdvAutomation }
                            ) {
                                SettingSwitchItem(
                                    title = "Alert When Any Torrent Errors / Missing Files",
                                    subtitle = "Notify immediately if a torrent enters Error or Missing Files state on your PC",
                                    checked = settings.notifyOnTorrentError,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnTorrentError = v) } }
                                )
                                SettingSwitchItem(
                                    title = "Alert on High PC Disk I/O Queue",
                                    subtitle = "Warn if ≥ 25 disk write jobs back up on your PC drive",
                                    checked = settings.notifyOnHighDiskQueue,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(notifyOnHighDiskQueue = v) } }
                                )
                                HorizontalDivider()
                                SettingSwitchItem(
                                    title = "Enable Quiet Hours for Audible Alerts",
                                    subtitle = "Silence offline, completion & error chimes overnight (live tray stays silent)",
                                    checked = settings.quietHoursEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(quietHoursEnabled = v) } }
                                )
                                if (settings.quietHoursEnabled) {
                                    Text("Quiet Hours Start: ${String.format("%02d:00", settings.quietHoursStart)}", style = MaterialTheme.typography.bodyMedium)
                                    Slider(
                                        value = settings.quietHoursStart.toFloat(),
                                        onValueChange = { h -> onUpdateSettings { it.copy(quietHoursStart = h.toInt()) } },
                                        valueRange = 0f..23f,
                                        steps = 22
                                    )
                                    Text("Quiet Hours End: ${String.format("%02d:00", settings.quietHoursEnd)}", style = MaterialTheme.typography.bodyMedium)
                                    Slider(
                                        value = settings.quietHoursEnd.toFloat(),
                                        onValueChange = { h -> onUpdateSettings { it.copy(quietHoursEnd = h.toInt()) } },
                                        valueRange = 0f..23f,
                                        steps = 22
                                    )
                                }
                                HorizontalDivider()
                                SettingSwitchItem(
                                    title = "Include Passwords in JSON Backup Export",
                                    subtitle = "Off by default for safety; turn on when cloning full credentials to a new phone",
                                    checked = settings.includePasswordsInExport,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(includePasswordsInExport = v) } }
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val json = settingsRepo.exportToJsonString(settings, includePasswords = settings.includePasswordsInExport)
                                            clipboard.setText(AnnotatedString(json))
                                            onShowMessage("Copied Settings JSON to clipboard")
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export JSON")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val clip = clipboard.getText()?.text
                                            if (clip.isNullOrBlank()) {
                                                onShowMessage("Clipboard is empty — copy a Settings JSON export first")
                                            } else {
                                                onImportSettingsJson(clip)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Import from Clipboard")
                                    }
                                }
                            }
                        }
                    }
                } // end Advanced tab
            }
        }
    }

    // Server Add / Edit Dialog
    editingServer?.let { initial ->
        var name by remember { mutableStateOf(initial.name) }
        var host by remember { mutableStateOf(initial.host) }
        var port by remember { mutableStateOf(initial.port.toString()) }
        var user by remember { mutableStateOf(initial.username) }
        var pass by remember { mutableStateOf(initial.password) }
        var https by remember { mutableStateOf(initial.useHttps) }
        var selfSigned by remember { mutableStateOf(initial.trustSelfSignedSsl) }
        var fallback by remember { mutableStateOf(initial.fallbackUrl) }
        var basePath by remember { mutableStateOf(initial.basePath) }

        AlertDialog(
            onDismissRequest = { editingServer = null },
            title = { Text("Configure PC Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(0.68f))
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.32f)
                        )
                    }
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = fallback,
                        onValueChange = { fallback = it },
                        label = { Text("Fallback / Tailscale URL (Optional)") },
                        placeholder = { Text("http://100.x.y.z:8080") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = basePath,
                        onValueChange = { basePath = it },
                        label = { Text("URL Base Path (Optional)") },
                        singleLine = true
                    )
                    SettingSwitchItem("Use HTTPS", "Connect via TLS", https) { https = it }
                    if (https) {
                        SettingSwitchItem("Trust Self-Signed SSL", "For LAN certs", selfSigned) { selfSigned = it }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = host.isNotBlank(),
                    onClick = {
                        editingServer = null
                        onSaveServer(
                            initial.copy(
                                name = name.ifBlank { "My PC" },
                                host = host.trim(),
                                port = port.toIntOrNull() ?: 8080,
                                username = user.trim(),
                                password = pass,
                                useHttps = https,
                                trustSelfSignedSsl = selfSigned,
                                fallbackUrl = fallback.trim(),
                                basePath = basePath.trim(),
                                isDemo = false
                            ),
                            true
                        )
                    }
                ) { Text("Save & Connect") }
            },
            dismissButton = { TextButton(onClick = { editingServer = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemotePcPreferencesScreen(
    remotePrefs: RemoteQbitPreferences?,
    isLoading: Boolean,
    serverName: String,
    onReload: () -> Unit,
    onSave: (RemoteQbitPreferences) -> Unit
) {
    var draft by remember(remotePrefs) { mutableStateOf(remotePrefs ?: RemoteQbitPreferences()) }

    var expDownloads by rememberSaveable { mutableStateOf(true) }
    var expSpeeds by rememberSaveable { mutableStateOf(true) }
    var expBittorrent by rememberSaveable { mutableStateOf(false) }
    var expConnection by rememberSaveable { mutableStateOf(false) }
    var expWebUi by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (remotePrefs == null) onReload()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Remote PC qBit Config", fontWeight = FontWeight.Bold)
                        Text(serverName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    IconButton(onClick = onReload) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload from PC")
                    }
                    Button(
                        enabled = !isLoading && remotePrefs != null,
                        onClick = { onSave(draft) },
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Apply to PC")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (isLoading && remotePrefs == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(10.dp))
                Text("Reading desktop qBittorrent preferences…")
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Downloads & Paths
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Dns,
                    title = "Downloads & PC Folders",
                    subtitle = draft.savePath.ifBlank { "Default Save Path" },
                    expanded = expDownloads,
                    onToggle = { expDownloads = !expDownloads }
                ) {
                    OutlinedTextField(
                        value = draft.savePath,
                        onValueChange = { draft = draft.copy(savePath = it) },
                        label = { Text("Default Save Path on PC") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingSwitchItem("Keep Incomplete Torrents in Temp Folder", "Move when 100% finished", draft.tempPathEnabled) {
                        draft = draft.copy(tempPathEnabled = it)
                    }
                    if (draft.tempPathEnabled) {
                        OutlinedTextField(
                            value = draft.tempPath,
                            onValueChange = { draft = draft.copy(tempPath = it) },
                            label = { Text("Incomplete Temp Path on PC") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingSwitchItem("Pre-allocate Disk Space for All Files", "Prevents drive fragmentation", draft.preallocateAll) {
                        draft = draft.copy(preallocateAll = it)
                    }
                    SettingSwitchItem("Append .!qB Extension to Incomplete Files", "Clear once download finishes", draft.incompleteFilesExt) {
                        draft = draft.copy(incompleteFilesExt = it)
                    }
                    SettingSwitchItem("Default Torrent Management Mode: Automatic", "Auto-move files when Category changes", draft.autoTmmEnabled) {
                        draft = draft.copy(autoTmmEnabled = it)
                    }
                    SettingSwitchItem("Do Not Start Download Automatically", "Add new torrents in Paused/Stopped state on PC", draft.startPausedEnabled) {
                        draft = draft.copy(startPausedEnabled = it)
                    }
                }
            }

            // 2. Speed & Rate Limits
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Tune,
                    title = "Global & Alternative Speed Limits",
                    subtitle = "Normal, Turtle 🐢, and Rate Limit Scheduler",
                    expanded = expSpeeds,
                    onToggle = { expSpeeds = !expSpeeds }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = (draft.dlLimit / 1024L).toString(),
                            onValueChange = { v -> draft = draft.copy(dlLimit = (v.filter(Char::isDigit).toLongOrNull() ?: 0L) * 1024L) },
                            label = { Text("Normal DL (KiB/s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = (draft.upLimit / 1024L).toString(),
                            onValueChange = { v -> draft = draft.copy(upLimit = (v.filter(Char::isDigit).toLongOrNull() ?: 0L) * 1024L) },
                            label = { Text("Normal UL (KiB/s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = (draft.altDlLimit / 1024L).toString(),
                            onValueChange = { v -> draft = draft.copy(altDlLimit = (v.filter(Char::isDigit).toLongOrNull() ?: 0L) * 1024L) },
                            label = { Text("Alt 🐢 DL (KiB/s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = (draft.altUpLimit / 1024L).toString(),
                            onValueChange = { v -> draft = draft.copy(altUpLimit = (v.filter(Char::isDigit).toLongOrNull() ?: 0L) * 1024L) },
                            label = { Text("Alt 🐢 UL (KiB/s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    SettingSwitchItem("Schedule Alternative Rate Limits", "Automatically enable 🐢 speeds during set hours", draft.schedulerEnabled) {
                        draft = draft.copy(schedulerEnabled = it)
                    }
                    if (draft.schedulerEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.scheduleFromHour.toString(),
                                onValueChange = { draft = draft.copy(scheduleFromHour = (it.filter(Char::isDigit).toIntOrNull() ?: 8).coerceIn(0, 23)) },
                                label = { Text("From Hour (0-23)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.scheduleToHour.toString(),
                                onValueChange = { draft = draft.copy(scheduleToHour = (it.filter(Char::isDigit).toIntOrNull() ?: 20).coerceIn(0, 23)) },
                                label = { Text("To Hour (0-23)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    SettingSwitchItem("Apply Rate Limit to µTP Protocol", "Include µTP peers in speed caps", draft.limitUtpRate) {
                        draft = draft.copy(limitUtpRate = it)
                    }
                    SettingSwitchItem("Apply Rate Limit to Peers on LAN", "Cap local network transfers", draft.limitLanPeers) {
                        draft = draft.copy(limitLanPeers = it)
                    }
                }
            }

            // 3. BitTorrent, Privacy, Queueing & Seeding Goals
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Tune,
                    title = "BitTorrent, Privacy, Queueing & Seeding",
                    subtitle = "DHT, PeX, Encryption, Active Queue & Share Ratio Goals",
                    expanded = expBittorrent,
                    onToggle = { expBittorrent = !expBittorrent }
                ) {
                    SettingSwitchItem("Enable DHT (Decentralized Network)", "Find peers without trackers", draft.dht) { draft = draft.copy(dht = it) }
                    SettingSwitchItem("Enable Peer Exchange (PeX)", "Share peer lists with connected peers", draft.pex) { draft = draft.copy(pex = it) }
                    SettingSwitchItem("Enable Local Peer Discovery (LSD)", "Discover peers on local network", draft.lsd) { draft = draft.copy(lsd = it) }
                    SettingSwitchItem("Anonymous Mode", "Hide client fingerprint & user-agent", draft.anonymousMode) { draft = draft.copy(anonymousMode = it) }

                    Text("Protocol Encryption Mode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Allow Encryption", 1 to "Require Encryption", 2 to "Disable Encryption").forEach { (code, lbl) ->
                            FilterChip(
                                selected = draft.encryption == code,
                                onClick = { draft = draft.copy(encryption = code) },
                                label = { Text(lbl) }
                            )
                        }
                    }

                    HorizontalDivider()
                    SettingSwitchItem("Torrent Queueing", "Limit simultaneous active transfers", draft.queueingEnabled) {
                        draft = draft.copy(queueingEnabled = it)
                    }
                    if (draft.queueingEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.maxActiveDownloads.toString(),
                                onValueChange = { draft = draft.copy(maxActiveDownloads = it.filter(Char::isDigit).toIntOrNull() ?: 5) },
                                label = { Text("Max DL") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.maxActiveUploads.toString(),
                                onValueChange = { draft = draft.copy(maxActiveUploads = it.filter(Char::isDigit).toIntOrNull() ?: 5) },
                                label = { Text("Max Seed") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.maxActiveTorrents.toString(),
                                onValueChange = { draft = draft.copy(maxActiveTorrents = it.filter(Char::isDigit).toIntOrNull() ?: 10) },
                                label = { Text("Max Total") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider()
                    SettingSwitchItem("Stop Seeding at Ratio", "Cap share ratio automatically", draft.maxRatioEnabled) {
                        draft = draft.copy(maxRatioEnabled = it)
                    }
                    if (draft.maxRatioEnabled) {
                        OutlinedTextField(
                            value = draft.maxRatio.toString(),
                            onValueChange = { draft = draft.copy(maxRatio = it.toDoubleOrNull() ?: 2.0) },
                            label = { Text("Target Share Ratio") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingSwitchItem("Stop Seeding After Minutes", "Cap seeding duration", draft.maxSeedingTimeEnabled) {
                        draft = draft.copy(maxSeedingTimeEnabled = it)
                    }
                    if (draft.maxSeedingTimeEnabled) {
                        OutlinedTextField(
                            value = draft.maxSeedingTime.toString(),
                            onValueChange = { draft = draft.copy(maxSeedingTime = it.filter(Char::isDigit).toIntOrNull() ?: 1440) },
                            label = { Text("Max Seeding Minutes") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 4. Connection & Listening Port
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Dns,
                    title = "Connection, Listening Port & UPnP",
                    subtitle = "Port ${draft.listenPort} • Max ${draft.maxConnec} connections",
                    expanded = expConnection,
                    onToggle = { expConnection = !expConnection }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft.listenPort.toString(),
                            onValueChange = { draft = draft.copy(listenPort = (it.filter(Char::isDigit).toIntOrNull() ?: 6881).coerceIn(1024, 65535)) },
                            label = { Text("Incoming Peer Port") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        AssistChip(
                            onClick = { draft = draft.copy(listenPort = Random.nextInt(49152, 65534)) },
                            label = { Text("Random") }
                        )
                    }
                    SettingSwitchItem("UPnP / NAT-PMP Port Forwarding", "Forward incoming BitTorrent port automatically on router", draft.upnp) {
                        draft = draft.copy(upnp = it)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.maxConnec.toString(),
                            onValueChange = { draft = draft.copy(maxConnec = it.filter(Char::isDigit).toIntOrNull() ?: 500) },
                            label = { Text("Global Max Conns") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = draft.maxConnecPerTorrent.toString(),
                            onValueChange = { draft = draft.copy(maxConnecPerTorrent = it.filter(Char::isDigit).toIntOrNull() ?: 100) },
                            label = { Text("Per-Torrent Conns") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 5. WebUI Security
            item {
                CollapsibleSettingsCard(
                    icon = Icons.Default.Tune,
                    title = "PC WebUI Security",
                    subtitle = "Session timeout & local auth",
                    expanded = expWebUi,
                    onToggle = { expWebUi = !expWebUi }
                ) {
                    OutlinedTextField(
                        value = draft.webUiSessionTimeout.toString(),
                        onValueChange = { draft = draft.copy(webUiSessionTimeout = it.filter(Char::isDigit).toIntOrNull() ?: 3600) },
                        label = { Text("Session Timeout (seconds)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingSwitchItem("Bypass Authentication for Localhost", "Skip password for apps running on the PC itself", draft.bypassLocalAuth) {
                        draft = draft.copy(bypassLocalAuth = it)
                    }
                    SettingSwitchItem("Enable CSRF Protection", "Recommended security check (qBitDash supports this automatically)", draft.webUiCsrfProtection) {
                        draft = draft.copy(webUiCsrfProtection = it)
                    }
                    SettingSwitchItem("Enable Host Header Validation", "Prevent DNS rebinding attacks", draft.webUiHostHeaderValidation) {
                        draft = draft.copy(webUiHostHeaderValidation = it)
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onToggle) {
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = "Expand")
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider()
                    content()
                }
            }
        }
    }
}
