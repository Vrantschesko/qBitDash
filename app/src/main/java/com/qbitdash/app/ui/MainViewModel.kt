package com.qbitdash.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qbitdash.app.QbitDashApplication
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.MainDataMerger
import com.qbitdash.app.data.QbitRepository
import com.qbitdash.app.data.TorrentSortField
import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.ComputerOverview
import com.qbitdash.app.model.ConnectionDiagnosticsReport
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.PeerItem
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.model.TrackerItem
import com.qbitdash.app.service.NotificationHelper
import com.qbitdash.app.service.QbitMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppDestination {
    COMPUTERS,
    DASHBOARD,
    SEARCH_AND_RSS,
    REMOTE_PC_SETTINGS,
    APP_SETTINGS,
    SETUP_GUIDE,
    PAIR_COMPUTER
}

@Immutable
data class PendingIncomingTorrent(
    val magnetOrUrl: String = "",
    val torrentFiles: List<Pair<String, ByteArray>> = emptyList()
)

@Immutable
data class InspectorState(
    val hash: String = "",
    val isLoading: Boolean = false,
    val files: List<TorrentFileItem> = emptyList(),
    val trackers: List<TrackerItem> = emptyList(),
    val peers: List<PeerItem> = emptyList(),
    val properties: TorrentProperties = TorrentProperties(),
    val pieceStates: List<Int> = emptyList(),
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as QbitDashApplication
    val settingsRepo = app.settingsRepository
    val qbitRepo = app.repository

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings()
    )

    val snapshot: StateFlow<MainDataSnapshot> = qbitRepo.snapshot
    val computerOverviews: StateFlow<Map<String, ComputerOverview>> = qbitRepo.computerOverviews
    val fleetSpeedHistory: StateFlow<List<com.qbitdash.app.model.SpeedSample>> = qbitRepo.fleetSpeedHistory
    val isMonitorServiceRunning: StateFlow<Boolean> = QbitMonitorService.isRunning

    private val _isRefreshingFleet = MutableStateFlow(false)
    val isRefreshingFleet: StateFlow<Boolean> = _isRefreshingFleet.asStateFlow()

    private val _editingComputerProfile = MutableStateFlow<ServerProfile?>(null)
    val editingComputerProfile: StateFlow<ServerProfile?> = _editingComputerProfile.asStateFlow()

    private val _destination = MutableStateFlow(AppDestination.DASHBOARD)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedGroup = MutableStateFlow(TorrentStateGroup.ALL)
    val selectedGroup: StateFlow<TorrentStateGroup> = _selectedGroup.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _selectedTag = MutableStateFlow<String?>(null)
    val selectedTag: StateFlow<String?> = _selectedTag.asStateFlow()

    private val _sortField = MutableStateFlow(TorrentSortField.ADDED_ON)
    val sortField: StateFlow<TorrentSortField> = _sortField.asStateFlow()

    private val _sortAscending = MutableStateFlow(false)
    val sortAscending: StateFlow<Boolean> = _sortAscending.asStateFlow()

    private val _selectedHashes = MutableStateFlow<Set<String>>(emptySet())
    val selectedHashes: StateFlow<Set<String>> = _selectedHashes.asStateFlow()

    private val _inspectedHash = MutableStateFlow<String?>(null)
    val inspectedHash: StateFlow<String?> = _inspectedHash.asStateFlow()

    private val _inspectorState = MutableStateFlow(InspectorState())
    val inspectorState: StateFlow<InspectorState> = _inspectorState.asStateFlow()

    private val _pendingAddSheet = MutableStateFlow<PendingIncomingTorrent?>(null)
    val pendingAddSheet: StateFlow<PendingIncomingTorrent?> = _pendingAddSheet.asStateFlow()

    private val _diagnosticsRunning = MutableStateFlow(false)
    val diagnosticsRunning: StateFlow<Boolean> = _diagnosticsRunning.asStateFlow()

    private val _diagnosticsReport = MutableStateFlow<ConnectionDiagnosticsReport?>(null)
    val diagnosticsReport: StateFlow<ConnectionDiagnosticsReport?> = _diagnosticsReport.asStateFlow()

    private val _remotePrefs = MutableStateFlow<RemoteQbitPreferences?>(null)
    val remotePrefs: StateFlow<RemoteQbitPreferences?> = _remotePrefs.asStateFlow()

    private val _remotePrefsLoading = MutableStateFlow(false)
    val remotePrefsLoading: StateFlow<Boolean> = _remotePrefsLoading.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchResultItem>>(emptyList())
    val searchResults: StateFlow<List<SearchResultItem>> = _searchResults.asStateFlow()

    private val _isSearchingRemote = MutableStateFlow(false)
    val isSearchingRemote: StateFlow<Boolean> = _isSearchingRemote.asStateFlow()

    private val _rssFeeds = MutableStateFlow<List<String>>(emptyList())
    val rssFeeds: StateFlow<List<String>> = _rssFeeds.asStateFlow()

    private val _rssArticles = MutableStateFlow<List<RssArticleItem>>(emptyList())
    val rssArticles: StateFlow<List<RssArticleItem>> = _rssArticles.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var foregroundPollJob: Job? = null
    private var inspectorPollJob: Job? = null
    private val _inspectorActiveTab = MutableStateFlow(0)
    private var appliedInitialDefaults = false

    /**
     * Single-pass off-UI-thread status chip counts, short-circuited by reference equality when
     * differential maindata ticks contain only speed history / server_state updates.
     */
    val groupCounts: StateFlow<Map<TorrentStateGroup, Int>> = snapshot
        .map { it.torrents }
        .distinctUntilChanged { old, new -> old === new || old == new }
        .map { torrentsMap -> MainDataMerger.computeGroupCounts(torrentsMap.values) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val filteredTorrents: StateFlow<List<TorrentItem>> = combine(
        snapshot.map { it.torrents }.distinctUntilChanged { old, new -> old === new || old == new },
        _searchQuery,
        _selectedGroup,
        _selectedCategory,
        _selectedTag,
        _sortField,
        _sortAscending
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val torrentsMap = args[0] as Map<String, TorrentItem>
        val query = (args[1] as String).trim()
        val group = args[2] as TorrentStateGroup
        val cat = args[3] as String?
        val tag = args[4] as String?
        val sort = args[5] as TorrentSortField
        val asc = args[6] as Boolean

        val searchTerms = if (query.isEmpty()) {
            emptyList()
        } else {
            query.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        val base = ArrayList<TorrentItem>(torrentsMap.size)
        for (t in torrentsMap.values) {
            if (!t.matchesGroup(group)) continue
            if (cat != null && t.category != cat) continue
            if (tag != null && !t.tags.contains(tag)) continue
            if (searchTerms.isNotEmpty()) {
                var anyTermMatches = false
                for (i in 0 until searchTerms.size) {
                    val term = searchTerms[i]
                    if (t.name.contains(term, ignoreCase = true) ||
                        t.category.contains(term, ignoreCase = true) ||
                        t.tracker.contains(term, ignoreCase = true) ||
                        t.tags.any { it.contains(term, ignoreCase = true) }
                    ) {
                        anyTermMatches = true
                        break
                    }
                }
                if (!anyTermMatches) continue
            }
            base.add(t)
        }

        val comparator = when (sort) {
            TorrentSortField.ADDED_ON -> compareBy<TorrentItem> { it.addedOn }
            TorrentSortField.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            TorrentSortField.DL_SPEED -> compareBy { it.dlspeed }
            TorrentSortField.UP_SPEED -> compareBy { it.upspeed }
            TorrentSortField.SESSION_UP -> compareBy { it.uploadedSession }
            TorrentSortField.SESSION_DL -> compareBy { it.downloadedSession }
            TorrentSortField.TOTAL_UP -> compareBy { it.uploaded }
            TorrentSortField.TOTAL_DL -> compareBy { it.downloaded }
            TorrentSortField.PROGRESS -> compareBy { it.progress }
            TorrentSortField.SIZE -> compareBy { it.size }
            TorrentSortField.ETA -> compareBy { it.eta }
            TorrentSortField.RATIO -> compareBy { it.ratio }
            TorrentSortField.PRIORITY -> compareBy { if (it.priority <= 0) Int.MAX_VALUE else it.priority }
        }

        if (base.size > 1) {
            base.sortWith(if (asc) comparator else comparator.reversed())
        }
        base as List<TorrentItem>
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            settingsRepo.migratePlaintextSecretsIfNeeded()
            val initial = settingsRepo.getSnapshot()
            if (!appliedInitialDefaults) {
                _selectedGroup.value = initial.defaultFilterGroup
                _sortField.value = initial.defaultSortField
                _sortAscending.value = initial.defaultSortAscending
                appliedInitialDefaults = true
            }
            if (initial.hasCompletedSetup && initial.backgroundServiceEnabled) {
                QbitMonitorService.start(app)
            }
            if (initial.hasCompletedSetup && initial.servers.isNotEmpty()) {
                qbitRepo.refreshAllComputers()
            }
        }
        startForegroundPollingLoop()
    }

    private fun startForegroundPollingLoop() {
        foregroundPollJob?.cancel()
        foregroundPollJob = viewModelScope.launch {
            while (isActive) {
                val s = settingsRepo.getSnapshot()
                if (s.hasCompletedSetup && s.activeServer != null && !QbitMonitorService.isRunning.value) {
                    val outcome = qbitRepo.pollOnce(isBackground = false)
                    val srvName = s.activeServer?.name ?: "qBittorrent PC"
                    val quiet = com.qbitdash.app.util.FormatUtils.isWithinQuietHours(s)
                    if (!quiet) {
                        if (outcome.transitionedOfflineAlert) {
                            NotificationHelper.sendOfflineAlert(app, srvName, outcome.snapshot.lastError)
                        }
                        if (outcome.transitionedBackOnlineAlert) {
                            NotificationHelper.sendBackOnlineAlert(app, srvName)
                        }
                        outcome.newlyCompletedTorrentNames.forEach {
                            NotificationHelper.sendTorrentCompletedAlert(app, it)
                        }
                        outcome.newlyErroredTorrentNames.forEach {
                            NotificationHelper.sendTorrentErrorAlert(app, it)
                        }
                    }
                }
                if (s.hasCompletedSetup && s.autoPollAllComputers && _destination.value == AppDestination.COMPUTERS && s.servers.size > 1) {
                    qbitRepo.refreshAllComputers()
                }
                val failures = qbitRepo.snapshot.value.consecutiveFailures
                val nextDelayMs = com.qbitdash.app.data.QbitRepository.computeRetryDelayMs(
                    baseIntervalMs = s.foregroundPollIntervalMs,
                    consecutiveFailures = failures
                )
                delay(nextDelayMs)
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    fun navigateTo(dest: AppDestination) {
        _destination.value = dest
        if (dest == AppDestination.COMPUTERS) refreshFleetOverviews()
        if (dest == AppDestination.REMOTE_PC_SETTINGS) loadRemotePreferences()
        if (dest == AppDestination.SEARCH_AND_RSS) refreshRssState()
    }

    fun refreshFleetOverviews() {
        viewModelScope.launch {
            _isRefreshingFleet.value = true
            try {
                qbitRepo.refreshAllComputers()
            } finally {
                _isRefreshingFleet.value = false
            }
        }
    }

    fun forceFullResync() {
        viewModelScope.launch {
            qbitRepo.resetSessionState()
            qbitRepo.pollOnce()
            qbitRepo.refreshAllComputers()
            showMessage("Forced full server resync (rid=0)")
        }
    }

    fun importSettingsFromClipboard(jsonText: String) {
        viewModelScope.launch {
            settingsRepo.importFromJsonString(jsonText)
                .onSuccess { count ->
                    qbitRepo.resetSessionState()
                    qbitRepo.pollOnce()
                    qbitRepo.refreshAllComputers()
                    showMessage("Imported settings ($count server profile(s))!")
                }
                .onFailure { err ->
                    showMessage("Import failed: ${err.message ?: "Invalid JSON"}")
                }
        }
    }

    fun startPairingComputer(profileToEdit: ServerProfile? = null) {
        _editingComputerProfile.value = profileToEdit
        _diagnosticsReport.value = null
        _destination.value = AppDestination.PAIR_COMPUTER
    }

    fun cancelPairingComputer() {
        _editingComputerProfile.value = null
        _diagnosticsReport.value = null
        _destination.value = AppDestination.COMPUTERS
    }

    fun finishPairingComputer(profile: ServerProfile) {
        viewModelScope.launch {
            val wasEditing = _editingComputerProfile.value != null
            settingsRepo.upsertServer(profile, setActive = false)
            _editingComputerProfile.value = null
            _diagnosticsReport.value = null
            _destination.value = AppDestination.COMPUTERS
            qbitRepo.refreshAllComputers()
            showMessage(if (wasEditing) "Updated '${profile.name}'" else "Paired '${profile.name}'!")
        }
    }

    fun pairSampleSecondDemoComputer() {
        viewModelScope.launch {
            val idx = settings.value.servers.count { it.isDemo } + 1
            val sample = ServerProfile(
                id = "demo-nas-$idx-${System.currentTimeMillis()}",
                name = if (idx == 1) "Demo Home PC" else "Demo Linux Media NAS #$idx",
                host = "100.92.18.$idx",
                port = 8080,
                username = "admin",
                isDemo = true
            )
            settingsRepo.upsertServer(sample, setActive = false)
            _editingComputerProfile.value = null
            _destination.value = AppDestination.COMPUTERS
            qbitRepo.refreshAllComputers()
            showMessage("Paired '${sample.name}'!")
        }
    }

    fun manageComputer(profile: ServerProfile) {
        viewModelScope.launch {
            val currentId = settingsRepo.getSnapshot().activeServer?.id
            if (currentId != profile.id) {
                settingsRepo.update { it.copy(activeServerId = profile.id) }
                qbitRepo.resetSessionState()
                qbitRepo.pollOnce()
                showMessage("Now managing '${profile.name}'")
            }
            _destination.value = AppDestination.DASHBOARD
        }
    }

    fun addMagnetToComputer(profile: ServerProfile) {
        viewModelScope.launch {
            val currentId = settingsRepo.getSnapshot().activeServer?.id
            if (currentId != profile.id) {
                settingsRepo.update { it.copy(activeServerId = profile.id) }
                qbitRepo.resetSessionState()
                qbitRepo.pollOnce()
            }
            _destination.value = AppDestination.DASHBOARD
            openAddTorrentSheet()
        }
    }

    fun pauseAllOnComputer(profile: ServerProfile) {
        runTorrentAction("Paused all on '${profile.name}'") {
            qbitRepo.pauseOnComputer(profile)
        }
    }

    fun resumeAllOnComputer(profile: ServerProfile) {
        runTorrentAction("Resumed all on '${profile.name}'") {
            qbitRepo.resumeOnComputer(profile)
        }
    }

    fun toggleAltSpeedOnComputer(profile: ServerProfile) {
        runTorrentAction("Toggled Alt Speed on '${profile.name}'") {
            qbitRepo.toggleAltSpeedOnComputer(profile)
        }
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setFilterGroup(g: TorrentStateGroup) {
        _selectedGroup.value = g
        viewModelScope.launch {
            settingsRepo.update { it.copy(defaultFilterGroup = g) }
        }
    }
    fun setCategoryFilter(c: String?) { _selectedCategory.value = c }
    fun setTagFilter(t: String?) { _selectedTag.value = t }

    fun setSorting(field: TorrentSortField, ascending: Boolean? = null) {
        val nextAscending = if (_sortField.value == field && ascending == null) {
            !_sortAscending.value
        } else {
            ascending ?: _sortAscending.value
        }
        _sortField.value = field
        _sortAscending.value = nextAscending
        viewModelScope.launch {
            settingsRepo.update {
                it.copy(
                    defaultSortField = field,
                    defaultSortAscending = nextAscending
                )
            }
        }
    }

    // Multi-select
    fun toggleSelection(hash: String) {
        val cur = _selectedHashes.value
        _selectedHashes.value = if (cur.contains(hash)) cur - hash else cur + hash
    }

    fun selectAllVisible() {
        _selectedHashes.value = filteredTorrents.value.map { it.hash }.toSet()
    }

    fun clearSelection() {
        _selectedHashes.value = emptySet()
    }

    // Incoming Magnet / .torrent intents & Add sheet
    fun openAddTorrentSheet(initialMagnetOrUrl: String = "") {
        _pendingAddSheet.value = PendingIncomingTorrent(magnetOrUrl = initialMagnetOrUrl)
    }

    fun closeAddTorrentSheet() {
        _pendingAddSheet.value = null
    }

    fun handleIncomingTorrentUri(uri: Uri) {
        viewModelScope.launch {
            val scheme = uri.scheme?.lowercase() ?: ""
            if (scheme == "magnet" || scheme == "http" || scheme == "https") {
                _pendingAddSheet.value = PendingIncomingTorrent(magnetOrUrl = uri.toString())
                return@launch
            }
            // Read content:// or file:// .torrent bytes
            runCatching {
                val cr = app.contentResolver
                var displayName = "download.torrent"
                cr.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read .torrent file")
                val existing = _pendingAddSheet.value?.torrentFiles ?: emptyList()
                _pendingAddSheet.value = PendingIncomingTorrent(
                    magnetOrUrl = _pendingAddSheet.value?.magnetOrUrl ?: "",
                    torrentFiles = existing + (displayName to bytes)
                )
            }.onFailure {
                showMessage("Could not read .torrent file: ${it.message}")
            }
        }
    }

    fun submitAddTorrent(req: AddTorrentRequest) {
        viewModelScope.launch {
            runCatching {
                qbitRepo.addTorrent(req)
                _pendingAddSheet.value = null
                showMessage("Torrent sent to ${settings.value.activeServer?.name ?: "PC"}!")
            }.onFailure {
                showMessage("Failed to add torrent: ${it.message}")
            }
        }
    }

    // Setup & Diagnostics
    fun clearDiagnostics() {
        _diagnosticsReport.value = null
    }

    fun runConnectionDiagnostics(profile: ServerProfile) {
        viewModelScope.launch {
            _diagnosticsRunning.value = true
            _diagnosticsReport.value = null
            try {
                _diagnosticsReport.value = qbitRepo.runDiagnostics(profile)
            } finally {
                _diagnosticsRunning.value = false
            }
        }
    }

    fun completeSetupWithProfile(
        profile: ServerProfile,
        settingsTransform: (AppSettings) -> AppSettings = { it }
    ) {
        viewModelScope.launch {
            settingsRepo.update { current ->
                val list = current.servers.toMutableList()
                val idx = list.indexOfFirst { it.id == profile.id }
                if (idx >= 0) list[idx] = profile else list.add(profile)
                val base = current.copy(
                    hasCompletedSetup = true,
                    servers = list,
                    activeServerId = profile.id
                )
                settingsTransform(base)
            }
            qbitRepo.resetSessionState()
            val updated = settingsRepo.getSnapshot()
            _selectedGroup.value = updated.defaultFilterGroup
            _sortField.value = updated.defaultSortField
            _sortAscending.value = updated.defaultSortAscending
            if (updated.backgroundServiceEnabled) {
                QbitMonitorService.start(app)
            } else {
                QbitMonitorService.stop(app)
            }
            _destination.value = AppDestination.DASHBOARD
            qbitRepo.pollOnce()
        }
    }

    fun startDemoMode() {
        val demoServer = ServerProfile(
            id = "demo-server",
            name = "Demo Home PC (Simulated)",
            host = "192.168.1.50",
            port = 8080,
            username = "admin",
            isDemo = true
        )
        completeSetupWithProfile(demoServer)
    }

    fun switchActiveServer(serverId: String) {
        viewModelScope.launch {
            settingsRepo.update { it.copy(activeServerId = serverId) }
            qbitRepo.resetSessionState()
            qbitRepo.pollOnce()
            showMessage("Switched server")
        }
    }

    fun saveServerProfile(profile: ServerProfile, makeActive: Boolean = true) {
        viewModelScope.launch {
            settingsRepo.upsertServer(profile, makeActive)
            if (makeActive) qbitRepo.resetSessionState()
            qbitRepo.pollOnce()
            showMessage("Saved '${profile.name}'")
        }
    }

    fun deleteServerProfile(serverId: String) {
        viewModelScope.launch {
            settingsRepo.deleteServer(serverId)
            qbitRepo.resetSessionState()
            showMessage("Removed server profile")
        }
    }

    fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
            val latest = settingsRepo.getSnapshot()
            if (latest.hasCompletedSetup && latest.backgroundServiceEnabled) {
                QbitMonitorService.start(app)
            } else if (!latest.backgroundServiceEnabled) {
                QbitMonitorService.stop(app)
            }
        }
    }

    fun toggleSimulatedOfflineForDemo() {
        val active = settings.value.activeServer ?: return
        val eng = qbitRepo.demoEngineFor(active)
        eng.simulateOffline = !eng.simulateOffline
        val mode = if (eng.simulateOffline) "Simulated Offline ON for '${active.name}'" else "'${active.name}' Reconnected"
        showMessage(mode)
        viewModelScope.launch {
            qbitRepo.pollOnce()
            qbitRepo.refreshAllComputers()
        }
    }

    // Torrent mutations
    fun runTorrentAction(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { showMessage(label) }
                .onFailure { showMessage("$label failed: ${it.message}") }
        }
    }

    // Deep Inspector (parallel fetch + active-tab targeted live polling!)
    fun openInspector(hash: String) {
        _inspectedHash.value = hash
        _inspectorActiveTab.value = 0
        refreshInspector(hash, showLoading = true)
        inspectorPollJob?.cancel()
        inspectorPollJob = viewModelScope.launch {
            while (_inspectedHash.value == hash) {
                val intervalMs = settings.value.foregroundPollIntervalMs.coerceAtLeast(1500L)
                delay(intervalMs)
                if (_inspectedHash.value != hash) break
                refreshInspectorLive(hash, _inspectorActiveTab.value)
            }
        }
    }

    fun setInspectorActiveTab(tab: Int) {
        if (_inspectorActiveTab.value == tab) return
        _inspectorActiveTab.value = tab
        val hash = _inspectedHash.value ?: return
        if (tab > 0) {
            viewModelScope.launch {
                refreshInspectorLive(hash, tab)
            }
        }
    }

    fun closeInspector() {
        inspectorPollJob?.cancel()
        inspectorPollJob = null
        _inspectedHash.value = null
    }

    fun refreshInspector(hash: String = _inspectedHash.value ?: "", showLoading: Boolean = true) {
        if (hash.isBlank()) return
        viewModelScope.launch {
            if (showLoading) {
                _inspectorState.value = _inspectorState.value.copy(hash = hash, isLoading = true, error = null)
            }
            runCatching {
                coroutineScope {
                    val filesDef = async { qbitRepo.getFiles(hash) }
                    val trackersDef = async { qbitRepo.getTrackers(hash) }
                    val peersDef = async { qbitRepo.getPeers(hash) }
                    val propsDef = async { qbitRepo.getProperties(hash) }
                    val piecesDef = async { runCatching { qbitRepo.getPieceStates(hash) }.getOrDefault(emptyList()) }

                    InspectorState(
                        hash = hash,
                        isLoading = false,
                        files = filesDef.await(),
                        trackers = trackersDef.await(),
                        peers = peersDef.await(),
                        properties = propsDef.await(),
                        pieceStates = piecesDef.await()
                    )
                }
            }.onSuccess { loaded ->
                if (_inspectedHash.value == hash) {
                    _inspectorState.value = loaded
                }
            }.onFailure { e ->
                if (_inspectedHash.value == hash) {
                    _inspectorState.value = _inspectorState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Failed to load torrent details"
                    )
                }
            }
        }
    }

    private suspend fun refreshInspectorLive(hash: String, activeTab: Int) {
        // Tab 0 (Overview) is already fed live by sync/maindata every poll tick — zero extra requests needed!
        if (activeTab == 0) return
        runCatching {
            when (activeTab) {
                1 -> {
                    val files = qbitRepo.getFiles(hash)
                    if (_inspectedHash.value == hash) {
                        _inspectorState.value = _inspectorState.value.copy(hash = hash, isLoading = false, files = files, error = null)
                    }
                }
                2 -> {
                    val trackers = qbitRepo.getTrackers(hash)
                    if (_inspectedHash.value == hash) {
                        _inspectorState.value = _inspectorState.value.copy(hash = hash, isLoading = false, trackers = trackers, error = null)
                    }
                }
                3 -> {
                    val peers = qbitRepo.getPeers(hash)
                    if (_inspectedHash.value == hash) {
                        _inspectorState.value = _inspectorState.value.copy(hash = hash, isLoading = false, peers = peers, error = null)
                    }
                }
                4 -> coroutineScope {
                    val propsDef = async { qbitRepo.getProperties(hash) }
                    val piecesDef = async { runCatching { qbitRepo.getPieceStates(hash) }.getOrDefault(_inspectorState.value.pieceStates) }
                    val props = propsDef.await()
                    val pieces = piecesDef.await()
                    if (_inspectedHash.value == hash) {
                        _inspectorState.value = _inspectorState.value.copy(
                            hash = hash,
                            isLoading = false,
                            properties = props,
                            pieceStates = pieces,
                            error = null
                        )
                    }
                }
            }
        }
    }

    fun changeFilePriority(hash: String, fileIndices: List<Int>, priority: Int) {
        viewModelScope.launch {
            runCatching {
                qbitRepo.setFilePriority(hash, fileIndices, priority)
                refreshInspector(hash)
                showMessage("Updated file priority")
            }.onFailure { showMessage("Failed to set priority: ${it.message}") }
        }
    }

    // Remote PC Preferences
    fun loadRemotePreferences() {
        viewModelScope.launch {
            _remotePrefsLoading.value = true
            runCatching { qbitRepo.getRemotePreferences() }
                .onSuccess { _remotePrefs.value = it }
                .onFailure { showMessage("Could not load PC qBittorrent settings: ${it.message}") }
            _remotePrefsLoading.value = false
        }
    }

    fun saveRemotePreferences(prefs: RemoteQbitPreferences) {
        viewModelScope.launch {
            _remotePrefsLoading.value = true
            runCatching { qbitRepo.saveRemotePreferences(prefs) }
                .onSuccess {
                    _remotePrefs.value = prefs
                    showMessage("Applied settings to PC qBittorrent!")
                }
                .onFailure { showMessage("Failed to save PC settings: ${it.message}") }
            _remotePrefsLoading.value = false
        }
    }

    // Search & RSS & Logs
    fun executeRemoteSearch(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _isSearchingRemote.value = true
            runCatching { qbitRepo.searchTorrents(query.trim()) }
                .onSuccess {
                    _searchResults.value = it
                    if (it.isEmpty()) showMessage("No results returned (ensure Search Plugins are enabled on your PC).")
                }
                .onFailure { showMessage("Search failed: ${it.message}") }
            _isSearchingRemote.value = false
        }
    }

    fun refreshRssState() {
        viewModelScope.launch {
            runCatching { qbitRepo.getRss() }
                .onSuccess { (feeds, articles) ->
                    _rssFeeds.value = feeds
                    _rssArticles.value = articles
                }
        }
    }

    fun addRssFeedUrl(url: String) {
        viewModelScope.launch {
            runCatching {
                qbitRepo.addRssFeed(url)
                refreshRssState()
                showMessage("Added RSS feed")
            }.onFailure { showMessage("RSS error: ${it.message}") }
        }
    }

    fun loadLogs() {
        viewModelScope.launch {
            runCatching { qbitRepo.getLogs() }
                .onSuccess { _logs.value = it.reversed() }
                .onFailure { showMessage("Could not fetch logs: ${it.message}") }
        }
    }
}
