package com.qbitdash.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.DemoQbitEngine
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.service.QbitMonitorService
import com.qbitdash.app.ui.AppDestination
import com.qbitdash.app.ui.MainViewModel
import com.qbitdash.app.ui.screens.AppSettingsScreen
import com.qbitdash.app.ui.screens.ComputersScreen
import com.qbitdash.app.ui.screens.DashboardScreen
import com.qbitdash.app.ui.screens.RemotePcPreferencesScreen
import com.qbitdash.app.ui.screens.SearchAndRssScreen
import com.qbitdash.app.ui.screens.SetupWizardScreen
import com.qbitdash.app.ui.sheets.AddTorrentSheet
import com.qbitdash.app.ui.sheets.TorrentInspectorSheet
import com.qbitdash.app.ui.theme.QbitDashTheme
import com.qbitdash.app.util.FormatUtils
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            routeIncomingIntent(intent)
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            DisposableEffect(settings.keepScreenAwake) {
                if (settings.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            QbitDashTheme(
                themeMode = settings.themeMode,
                useDynamicColors = settings.useDynamicColors,
                amoledPureBlack = settings.amoledPureBlack
            ) {
                QbitDashAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        QbitMonitorService.setUiInForeground(true)
    }

    override fun onStop() {
        QbitMonitorService.setUiInForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeIncomingIntent(intent)
    }

    private fun routeIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    viewModel.handleIncomingTorrentUri(uri)
                }
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    val magnets = FormatUtils.extractMagnetOrTorrentUrlsFromText(sharedText)
                    val payload = if (magnets.isNotEmpty()) magnets.joinToString("\n") else sharedText.trim()
                    viewModel.openAddTorrentSheet(payload)
                } else {
                    val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    streamUri?.let { viewModel.handleIncomingTorrentUri(it) }
                }
            }
        }
    }
}

@Composable
fun QbitDashAppContent(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val computerOverviews by viewModel.computerOverviews.collectAsStateWithLifecycle()
    val fleetSpeedHistory by viewModel.fleetSpeedHistory.collectAsStateWithLifecycle()
    val isRefreshingFleet by viewModel.isRefreshingFleet.collectAsStateWithLifecycle()
    val editingComputerProfile by viewModel.editingComputerProfile.collectAsStateWithLifecycle()
    val torrents by viewModel.filteredTorrents.collectAsStateWithLifecycle()
    val groupCounts by viewModel.groupCounts.collectAsStateWithLifecycle()
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val isMonitorRunning by viewModel.isMonitorServiceRunning.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedGroup by viewModel.selectedGroup.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedTag by viewModel.selectedTag.collectAsStateWithLifecycle()
    val sortField by viewModel.sortField.collectAsStateWithLifecycle()
    val sortAscending by viewModel.sortAscending.collectAsStateWithLifecycle()
    val selectedHashes by viewModel.selectedHashes.collectAsStateWithLifecycle()

    val inspectedHash by viewModel.inspectedHash.collectAsStateWithLifecycle()
    val inspectorState by viewModel.inspectorState.collectAsStateWithLifecycle()
    val pendingAddSheet by viewModel.pendingAddSheet.collectAsStateWithLifecycle()

    val diagRunning by viewModel.diagnosticsRunning.collectAsStateWithLifecycle()
    val diagReport by viewModel.diagnosticsReport.collectAsStateWithLifecycle()

    val remotePrefs by viewModel.remotePrefs.collectAsStateWithLifecycle()
    val remotePrefsLoading by viewModel.remotePrefsLoading.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingRemote by viewModel.isSearchingRemote.collectAsStateWithLifecycle()
    val rssFeeds by viewModel.rssFeeds.collectAsStateWithLifecycle()
    val rssArticles by viewModel.rssArticles.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (!settings.hasCompletedSetup ||
        destination == AppDestination.SETUP_GUIDE ||
        destination == AppDestination.PAIR_COMPUTER
    ) {
        SetupWizardScreen(
            initialSettings = settings,
            diagnosticsRunning = diagRunning,
            diagnosticsReport = diagReport,
            isStandaloneGuideMode = settings.hasCompletedSetup && destination == AppDestination.SETUP_GUIDE,
            onCloseStandaloneGuide = { viewModel.navigateTo(AppDestination.DASHBOARD) },
            isPairComputerMode = settings.hasCompletedSetup && destination == AppDestination.PAIR_COMPUTER,
            editingProfile = editingComputerProfile,
            onCancelPairing = viewModel::cancelPairingComputer,
            onSavePairedComputer = viewModel::finishPairingComputer,
            onPairDemoNas = viewModel::pairSampleSecondDemoComputer,
            onClearDiagnostics = viewModel::clearDiagnostics,
            onTestConnection = viewModel::runConnectionDiagnostics,
            onStartDemo = viewModel::startDemoMode,
            onCompleteSetup = viewModel::completeSetupWithProfile
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            QbitBottomNavigationDock(
                destination = destination,
                pairedComputersCount = settings.servers.size,
                onNavigate = viewModel::navigateTo
            )
        }
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = outerPadding.calculateBottomPadding())
        ) {
            AnimatedContent(
                targetState = destination,
                transitionSpec = {
                    val order: (AppDestination) -> Int = { dest ->
                        when (dest) {
                            AppDestination.REMOTE_PC_SETTINGS -> 0
                            AppDestination.COMPUTERS -> 1
                            AppDestination.DASHBOARD -> 2
                            AppDestination.APP_SETTINGS -> 3
                            AppDestination.SEARCH_AND_RSS,
                            AppDestination.SETUP_GUIDE,
                            AppDestination.PAIR_COMPUTER -> -1
                        }
                    }
                    val fromIdx = order(initialState)
                    val toIdx = order(targetState)
                    val duration = 195
                    val easing = FastOutSlowInEasing

                    when {
                        fromIdx >= 0 && toIdx >= 0 && toIdx > fromIdx -> {
                            (slideInHorizontally(tween(duration, easing = easing)) { it } +
                                fadeIn(tween(duration / 2)))
                                .togetherWith(
                                    slideOutHorizontally(tween(duration, easing = easing)) { -it } +
                                        fadeOut(tween(duration / 2))
                                )
                        }
                        fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx -> {
                            (slideInHorizontally(tween(duration, easing = easing)) { -it } +
                                fadeIn(tween(duration / 2)))
                                .togetherWith(
                                    slideOutHorizontally(tween(duration, easing = easing)) { it } +
                                        fadeOut(tween(duration / 2))
                                )
                        }
                        targetState == AppDestination.SEARCH_AND_RSS -> {
                            (slideInHorizontally(tween(duration, easing = easing)) { it } +
                                fadeIn(tween(duration)))
                                .togetherWith(
                                    slideOutHorizontally(tween(duration, easing = easing)) { -it / 3 } +
                                        fadeOut(tween(duration / 2))
                                )
                        }
                        initialState == AppDestination.SEARCH_AND_RSS -> {
                            (slideInHorizontally(tween(duration, easing = easing)) { -it / 3 } +
                                fadeIn(tween(duration)))
                                .togetherWith(
                                    slideOutHorizontally(tween(duration, easing = easing)) { it } +
                                        fadeOut(tween(duration / 2))
                                )
                        }
                        else -> fadeIn(tween(200)).togetherWith(fadeOut(tween(200)))
                    }
                },
                label = "BottomTabSlideTransition"
            ) { currentDest ->
                when (currentDest) {
                    AppDestination.COMPUTERS -> ComputersScreen(
                        settings = settings,
                        overviews = computerOverviews,
                        fleetSpeedHistory = fleetSpeedHistory,
                        isRefreshingFleet = isRefreshingFleet,
                        diagnosticsRunning = diagRunning,
                        diagnosticsReport = diagReport,
                        onRefreshFleet = viewModel::refreshFleetOverviews,
                        onUpdateSettings = viewModel::updateAppSettings,
                        onPairNewComputer = { viewModel.startPairingComputer(null) },
                        onEditComputer = { srv -> viewModel.startPairingComputer(srv) },
                        onUnpairComputer = { srv -> viewModel.deleteServerProfile(srv.id) },
                        onManageComputer = viewModel::manageComputer,
                        onAddMagnetToComputer = viewModel::addMagnetToComputer,
                        onPauseAllOnComputer = viewModel::pauseAllOnComputer,
                        onResumeAllOnComputer = viewModel::resumeAllOnComputer,
                        onToggleAltSpeedOnComputer = viewModel::toggleAltSpeedOnComputer,
                        onRunDiagnosticsOnComputer = viewModel::runConnectionDiagnostics,
                        onClearDiagnostics = viewModel::clearDiagnostics
                    )

                    AppDestination.DASHBOARD -> DashboardScreen(
                        snapshot = snapshot,
                        torrents = torrents,
                        groupCounts = groupCounts,
                        settings = settings,
                        isMonitorRunning = isMonitorRunning,
                        searchQuery = searchQuery,
                        selectedGroup = selectedGroup,
                        selectedCategory = selectedCategory,
                        selectedTag = selectedTag,
                        sortField = sortField,
                        sortAscending = sortAscending,
                        selectedHashes = selectedHashes,
                        repo = viewModel.qbitRepo,
                        onSearchChange = viewModel::setSearchQuery,
                        onGroupChange = viewModel::setFilterGroup,
                        onCategoryChange = viewModel::setCategoryFilter,
                        onTagChange = viewModel::setTagFilter,
                        onSortChange = { viewModel.setSorting(it) },
                        onToggleSelect = viewModel::toggleSelection,
                        onSelectAll = viewModel::selectAllVisible,
                        onClearSelection = viewModel::clearSelection,
                        onOpenInspector = viewModel::openInspector,
                        onOpenAddTorrent = { viewModel.openAddTorrentSheet() },
                        onSwitchServer = viewModel::switchActiveServer,
                        onOpenComputersHub = { viewModel.navigateTo(AppDestination.COMPUTERS) },
                        onOpenSearchAndRss = { viewModel.navigateTo(AppDestination.SEARCH_AND_RSS) },
                        onOpenSetupGuide = { viewModel.navigateTo(AppDestination.SETUP_GUIDE) },
                        onToggleStatusAndSortBar = { show ->
                            viewModel.updateAppSettings { it.copy(showStatusAndSortBar = show) }
                        },
                        onToggleCategoryAndTagBar = { show ->
                            viewModel.updateAppSettings { it.copy(showCategoryAndTagFilterBar = show) }
                        },
                        onUpdateSettings = viewModel::updateAppSettings,
                        onToggleBgMonitor = { enabled ->
                            viewModel.updateAppSettings { it.copy(backgroundServiceEnabled = enabled) }
                            viewModel.showMessage(if (enabled) "Started Live Speed Tray Monitor" else "Stopped Background Monitor")
                        },
                        onToggleDemoOffline = viewModel::toggleSimulatedOfflineForDemo,
                        onRunAction = viewModel::runTorrentAction
                    )

                    AppDestination.SEARCH_AND_RSS -> SearchAndRssScreen(
                        useBinaryUnits = settings.useBinaryUnits,
                        use24HourClock = settings.use24HourClock,
                        searchResults = searchResults,
                        isSearching = isSearchingRemote,
                        rssFeeds = rssFeeds,
                        rssArticles = rssArticles,
                        logs = logs,
                        onExecuteSearch = viewModel::executeRemoteSearch,
                        onAddTorrentFromUrl = { url -> viewModel.openAddTorrentSheet(url) },
                        onRefreshRss = viewModel::refreshRssState,
                        onAddRssFeed = viewModel::addRssFeedUrl,
                        onRefreshLogs = viewModel::loadLogs,
                        onBack = { viewModel.navigateTo(AppDestination.DASHBOARD) }
                    )

                    AppDestination.REMOTE_PC_SETTINGS -> RemotePcPreferencesScreen(
                        remotePrefs = remotePrefs,
                        isLoading = remotePrefsLoading,
                        serverName = settings.activeServer?.name ?: "My PC",
                        onReload = viewModel::loadRemotePreferences,
                        onSave = viewModel::saveRemotePreferences
                    )

                    AppDestination.APP_SETTINGS -> AppSettingsScreen(
                        settings = settings,
                        settingsRepo = viewModel.settingsRepo,
                        onUpdateSettings = viewModel::updateAppSettings,
                        onSaveServer = viewModel::saveServerProfile,
                        onDeleteServer = viewModel::deleteServerProfile,
                        onSwitchServer = viewModel::switchActiveServer,
                        onOpenSetupGuide = { viewModel.navigateTo(AppDestination.SETUP_GUIDE) },
                        onForceResync = viewModel::forceFullResync,
                        onImportSettingsJson = viewModel::importSettingsFromClipboard,
                        onResetDefaults = {
                            viewModel.runTorrentAction("Reset UI & behavior defaults") {
                                viewModel.settingsRepo.resetDisplayAndBehaviorDefaults()
                            }
                        },
                        onShowMessage = viewModel::showMessage
                    )

                    AppDestination.SETUP_GUIDE,
                    AppDestination.PAIR_COMPUTER -> Unit
                }
            }
        }
    }

    // Add Magnet / .torrent Modal Sheet
    pendingAddSheet?.let { pending ->
        AddTorrentSheet(
            initialData = pending,
            settings = settings,
            categories = snapshot.categories,
            availableTags = snapshot.tags,
            onDismiss = viewModel::closeAddTorrentSheet,
            onSubmit = viewModel::submitAddTorrent
        )
    }

    // Deep 5-Tab Torrent Inspector Modal Sheet
    inspectedHash?.let { hash ->
        val targetTorrent = snapshot.torrents[hash]
        if (targetTorrent != null) {
            TorrentInspectorSheet(
                torrent = targetTorrent,
                inspectorState = inspectorState,
                settings = settings,
                categories = snapshot.categories,
                availableTags = snapshot.tags,
                repo = viewModel.qbitRepo,
                onDismiss = viewModel::closeInspector,
                onRefresh = { viewModel.refreshInspector(hash) },
                onSelectedTabChanged = viewModel::setInspectorActiveTab,
                onRunAction = viewModel::runTorrentAction,
                onSetFilePriority = { indices, prio -> viewModel.changeFilePriority(hash, indices, prio) },
                onUpdateSettings = viewModel::updateAppSettings
            )
        }
    }
}

private val DOCK_SLIDE_SPRING = spring<Dp>(
    dampingRatio = 0.72f,
    stiffness = 380f
)

/**
 * Custom Material 3 Bottom Dock with a single unified iOS-style elastic sliding
 * pill that glides smoothly and consistently across all 4 tabs (PC Config ↔ PCs ↔ Torrents ↔ Settings).
 */
@Composable
private fun QbitBottomNavigationDock(
    destination: AppDestination,
    pairedComputersCount: Int,
    onNavigate: (AppDestination) -> Unit
) {
    val activeSlot = when (destination) {
        AppDestination.REMOTE_PC_SETTINGS -> 0
        AppDestination.COMPUTERS -> 1
        AppDestination.DASHBOARD -> 2
        AppDestination.APP_SETTINGS -> 3
        else -> -1
    }
    val isCenterActive = activeSlot == 1 || activeSlot == 2

    val capsuleBorderAlpha by animateFloatAsState(
        targetValue = if (isCenterActive) 0.50f else 0.28f,
        animationSpec = tween(220),
        label = "CapsuleBorderAlpha"
    )
    val capsuleFillAlpha by animateFloatAsState(
        targetValue = if (isCenterActive) 0.44f else 0.28f,
        animationSpec = tween(220),
        label = "CapsuleFillAlpha"
    )

    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .height(60.dp)
        ) {
            // Deterministic layout geometry for all 4 slots (zero layout-pass lag or snap!)
            val outerGap = 8.dp
            val innerPad = 4.dp
            val innerGap = 4.dp
            val usableW = (maxWidth - outerGap * 2).coerceAtLeast(1.dp)
            val totalWeight = 0.95f + 2.4f + 0.95f

            val leftW = usableW * (0.95f / totalWeight)
            val centerW = usableW * (2.4f / totalWeight)
            val rightW = leftW

            val leftX = 0.dp
            val centerX = leftW + outerGap
            val rightX = centerX + centerW + outerGap

            val innerSlotW = ((centerW - innerPad * 2 - innerGap) / 2f).coerceAtLeast(1.dp)
            val pcsX = centerX + innerPad
            val torrentsX = pcsX + innerSlotW + innerGap

            val targetX = when (activeSlot) {
                0 -> leftX
                1 -> pcsX
                2 -> torrentsX
                3 -> rightX
                else -> torrentsX
            }
            val targetW = when (activeSlot) {
                0 -> leftW
                1 -> innerSlotW
                2 -> innerSlotW
                3 -> rightW
                else -> innerSlotW
            }

            // Single unified spring driving the sliding pill between ANY pair of tabs
            val animX by animateDpAsState(targetValue = targetX, animationSpec = DOCK_SLIDE_SPRING, label = "UnifiedPillX")
            val animW by animateDpAsState(targetValue = targetW, animationSpec = DOCK_SLIDE_SPRING, label = "UnifiedPillW")
            val pillAlpha by animateFloatAsState(
                targetValue = if (activeSlot >= 0) 1f else 0f,
                animationSpec = tween(180),
                label = "UnifiedPillAlpha"
            )

            // Smooth iOS-style elastic liquid stretch proportional to travel distance
            val travelDist = abs((animX - targetX).value)
            val stretchFactor = (travelDist / 52f).coerceIn(0f, 1f)
            val extraW = 14.dp * stretchFactor
            val stretchedW = (animW + extraW).coerceAtMost(maxWidth)
            val stretchedX = (animX - extraW / 2f).coerceIn(0.dp, (maxWidth - stretchedW).coerceAtLeast(0.dp))
            val liftScaleY = 1f + 0.045f * stretchFactor

            // Layer 0 (Back): Elevated Spotlight Capsule Track behind PCs | Torrents
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = capsuleFillAlpha),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = capsuleBorderAlpha)),
                tonalElevation = 6.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .offset { IntOffset(centerX.roundToPx(), 0) }
                    .width(centerW)
                    .fillMaxHeight()
            ) {}

            // Layer 1 (Middle): ONE Unified iOS Sliding Switch Pill across all 4 tabs
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                shadowElevation = if (stretchFactor > 0.06f) 8.dp else 3.dp,
                modifier = Modifier
                    .offset { IntOffset(stretchedX.roundToPx(), innerPad.roundToPx()) }
                    .width(stretchedW)
                    .height(60.dp - innerPad * 2)
                    .graphicsLayer {
                        alpha = pillAlpha
                        scaleY = liftScaleY
                    }
            ) {}

            // Layer 2 (Front): All 4 Interactive Tab Items aligned to exact slot geometry
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockTabItem(
                    icon = Icons.Default.Tune,
                    label = "PC Config",
                    selected = activeSlot == 0,
                    isHero = false,
                    onClick = { onNavigate(AppDestination.REMOTE_PC_SETTINGS) },
                    modifier = Modifier
                        .width(leftW)
                        .fillMaxHeight()
                )
                Spacer(Modifier.width(outerGap))
                Row(
                    modifier = Modifier
                        .width(centerW)
                        .fillMaxHeight()
                        .padding(horizontal = innerPad),
                    horizontalArrangement = Arrangement.spacedBy(innerGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockTabItem(
                        icon = Icons.Default.Devices,
                        label = "PCs",
                        selected = activeSlot == 1,
                        isHero = true,
                        onClick = { onNavigate(AppDestination.COMPUTERS) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    DockTabItem(
                        icon = Icons.Default.Dashboard,
                        label = "Torrents",
                        selected = activeSlot == 2,
                        isHero = true,
                        onClick = { onNavigate(AppDestination.DASHBOARD) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Spacer(Modifier.width(outerGap))
                DockTabItem(
                    icon = Icons.Default.Settings,
                    label = "Settings",
                    selected = activeSlot == 3,
                    isHero = false,
                    onClick = { onNavigate(AppDestination.APP_SETTINGS) },
                    modifier = Modifier
                        .width(rightW)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun DockTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    isHero: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unselectedColor = if (isHero) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else unselectedColor,
        animationSpec = tween(200),
        label = "DockTabFg"
    )
    val itemScale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 0.96f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "DockTabScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .graphicsLayer {
                    scaleX = itemScale
                    scaleY = itemScale
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(if (isHero) 22.dp else 20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = if (isHero) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                fontWeight = if (selected || isHero) FontWeight.Bold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun SetupWizardPreview() {
    QbitDashTheme {
        SetupWizardScreen(
            initialSettings = AppSettings(),
            diagnosticsRunning = false,
            diagnosticsReport = null,
            onClearDiagnostics = {},
            onTestConnection = {},
            onStartDemo = {},
            onCompleteSetup = { _, _ -> }
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun DemoSnapshotPreview() {
    val engine = remember { DemoQbitEngine() }
    val snap = remember { engine.nextSnapshot(MainDataSnapshot()) }
    QbitDashTheme {
        Text("Loaded ${snap.torrents.size} demo torrents")
    }
}
