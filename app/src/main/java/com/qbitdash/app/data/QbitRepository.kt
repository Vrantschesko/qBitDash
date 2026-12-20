package com.qbitdash.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.Stable
import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.ComputerOverview
import com.qbitdash.app.model.ConnectionDiagnosticsReport
import com.qbitdash.app.model.DiagnosticStepResult
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.PeerItem
import com.qbitdash.app.model.QbitBuildInfo
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.ServerState
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TrackerItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class PollOutcome(
    val snapshot: MainDataSnapshot,
    val transitionedOfflineAlert: Boolean = false,
    val transitionedBackOnlineAlert: Boolean = false,
    val newlyCompletedTorrentNames: List<String> = emptyList(),
    val newlyErroredTorrentNames: List<String> = emptyList(),
    val triggeredLowDiskSpaceAlert: Boolean = false,
    val triggeredHighDiskQueueAlert: Boolean = false
)

@Stable
class QbitRepository(
    private val appContext: Context,
    val settingsRepository: SettingsRepository,
    val apiClient: QbitApiClient = QbitApiClient(),
    val demoEngine: DemoQbitEngine = DemoQbitEngine(0)
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pollMutex = Mutex()
    private val cacheLoadMutex = Mutex()
    private val demoEngines = ConcurrentHashMap<String, DemoQbitEngine>()

    private val _snapshot = MutableStateFlow(MainDataSnapshot())
    val snapshot: StateFlow<MainDataSnapshot> = _snapshot.asStateFlow()

    private val _computerOverviews = MutableStateFlow<Map<String, ComputerOverview>>(emptyMap())
    val computerOverviews: StateFlow<Map<String, ComputerOverview>> = _computerOverviews.asStateFlow()

    private val _fleetSpeedHistory = MutableStateFlow<List<SpeedSample>>(emptyList())
    val fleetSpeedHistory: StateFlow<List<SpeedSample>> = _fleetSpeedHistory.asStateFlow()

    private val serverSpeedHistories = ConcurrentHashMap<String, List<SpeedSample>>()
    private val cacheFile: File by lazy { File(appContext.filesDir, "speed_history_cache.json") }

    @Volatile
    private var cacheLoaded: Boolean = false

    @Volatile
    private var lastCacheSaveMs: Long = 0L
    private val cacheSaveInFlight = AtomicBoolean(false)

    init {
        ioScope.launch {
            ensureCacheLoaded()
        }
    }

    private var activeSyncedServerId: String? = null
    private var offlineAlertAlreadySent: Boolean = false
    private var lowDiskAlertAlreadySent: Boolean = false
    private var highDiskQueueAlertAlreadySent: Boolean = false
    private val knownCompletedHashes = mutableSetOf<String>()
    private val knownErroredHashes = mutableSetOf<String>()
    private var hasSeededInitialCompletions = false

    fun demoEngineFor(profile: ServerProfile): DemoQbitEngine {
        if (profile.id == "demo-server") return demoEngine
        return demoEngines.getOrPut(profile.id) {
            val variant = if (profile.name.contains("NAS", ignoreCase = true) ||
                profile.name.contains("Media", ignoreCase = true) ||
                demoEngines.isNotEmpty()
            ) 1 else 0
            DemoQbitEngine(variant)
        }
    }

    fun resetSessionState() {
        activeSyncedServerId = null
        offlineAlertAlreadySent = false
        lowDiskAlertAlreadySent = false
        highDiskQueueAlertAlreadySent = false
        knownCompletedHashes.clear()
        knownErroredHashes.clear()
        hasSeededInitialCompletions = false
        apiClient.clearServerSnapshotCache()
        _snapshot.value = MainDataSnapshot()
    }

    fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun appendSpeedSample(prev: List<SpeedSample>, sample: SpeedSample): List<SpeedSample> {
        val targetSize = minOf(prev.size + 1, MAX_STORED_SPEED_SAMPLES)
        val drop = (prev.size + 1 - MAX_STORED_SPEED_SAMPLES).coerceAtLeast(0)
        return buildList(targetSize) {
            for (i in drop until prev.size) add(prev[i])
            add(sample)
        }
    }

    suspend fun pollOnce(isBackground: Boolean = false): PollOutcome = pollMutex.withLock {
        ensureCacheLoaded()
        val settings = settingsRepository.getSnapshot()
        val server = settings.activeServer
            ?: return@withLock PollOutcome(_snapshot.value)

        if (isBackground && settings.wifiOnlyBackgroundSync && !server.isDemo && !isOnWifi()) {
            return@withLock PollOutcome(_snapshot.value)
        }

        if (activeSyncedServerId != server.id) {
            activeSyncedServerId = server.id
            offlineAlertAlreadySent = false
            lowDiskAlertAlreadySent = false
            knownCompletedHashes.clear()
            hasSeededInitialCompletions = false
            val cachedHistory = serverSpeedHistories[server.id].orEmpty()
            _snapshot.value = MainDataSnapshot(speedHistory = cachedHistory)
        }

        val prev = _snapshot.value
        val startMs = System.currentTimeMillis()
        return@withLock try {
            val nextRaw = if (server.isDemo) {
                demoEngineFor(server).nextSnapshot(prev)
            } else {
                apiClient.syncMainData(server, prev)
            }
            val nowMs = System.currentTimeMillis()
            val latency = (nowMs - startMs).coerceAtLeast(1L)

            val nextHistory = appendSpeedSample(
                prev.speedHistory,
                SpeedSample(
                    timestampMs = nowMs,
                    dlSpeed = nextRaw.serverState.dlInfoSpeed,
                    upSpeed = nextRaw.serverState.upInfoSpeed
                )
            )
            serverSpeedHistories[server.id] = nextHistory

            val next = nextRaw.copy(speedHistory = nextHistory)
            _snapshot.value = next

            // Keep active computer's overview live-synced in computerOverviews map using a single O(N) pass!
            val prevOverview = _computerOverviews.value[server.id]
            val summary = MainDataMerger.summarizeTorrentsForOverview(next.torrents.values)
            val activeOverview = ComputerOverview(
                profile = server,
                isOnline = true,
                isChecking = false,
                latencyMs = if (server.isDemo) 8L else latency,
                appVersion = next.appVersion,
                webApiVersion = next.webApiVersion,
                buildInfo = prevOverview?.buildInfo ?: if (server.isDemo) demoEngineFor(server).getBuildInfo() else QbitBuildInfo(),
                connectedUrl = next.connectedUrl,
                usingFallbackUrl = next.usingFallbackUrl,
                serverState = next.serverState,
                defaultSavePath = prevOverview?.defaultSavePath ?: "",
                listenPort = prevOverview?.listenPort ?: 0,
                totalTorrents = summary.totalTorrents,
                downloadingCount = summary.downloadingCount,
                seedingCount = summary.seedingCount,
                pausedCount = summary.pausedCount,
                completedCount = summary.completedCount,
                stalledCount = summary.stalledCount,
                queuedCount = summary.queuedCount,
                checkingCount = summary.checkingCount,
                erroredCount = summary.erroredCount,
                totalTorrentsSizeBytes = summary.totalTorrentsSizeBytes,
                categoriesCount = next.categories.size,
                tagsCount = next.tags.size,
                topActiveTorrents = summary.topActiveTorrents,
                speedHistory = nextHistory,
                lastCheckedMs = nowMs,
                lastError = null
            )
            _computerOverviews.update { it + (server.id to activeOverview) }
            recordFleetSpeedSample()

            // Detect newly finished and newly errored torrents
            val newlyFinished = mutableListOf<String>()
            val newlyErrored = mutableListOf<String>()
            if (!hasSeededInitialCompletions) {
                for (t in next.torrents.values) {
                    if (t.progress >= 0.9999) knownCompletedHashes.add(t.hash)
                    if (t.isErrored) knownErroredHashes.add(t.hash)
                }
                hasSeededInitialCompletions = true
            } else {
                for (t in next.torrents.values) {
                    if (t.progress >= 0.9999 && knownCompletedHashes.add(t.hash)) {
                        newlyFinished.add(t.name)
                    }
                    if (t.isErrored && knownErroredHashes.add(t.hash)) {
                        newlyErrored.add(t.name)
                    }
                }
            }

            val backOnline = offlineAlertAlreadySent && settings.notifyOnServerBackOnline
            offlineAlertAlreadySent = false

            val freeBytes = next.serverState.freeSpaceOnDisk
            val thresholdBytes = settings.lowDiskSpaceThresholdGb.toLong() * 1_000_000_000L
            val lowDiskNow = settings.notifyOnLowDiskSpace &&
                freeBytes in 1 until thresholdBytes &&
                !lowDiskAlertAlreadySent
            if (lowDiskNow) lowDiskAlertAlreadySent = true
            if (freeBytes > thresholdBytes * 1.1) lowDiskAlertAlreadySent = false

            val highQueueNow = settings.notifyOnHighDiskQueue &&
                next.serverState.queuedIoJobs >= 25 &&
                !highDiskQueueAlertAlreadySent
            if (highQueueNow) highDiskQueueAlertAlreadySent = true
            if (next.serverState.queuedIoJobs < 10) highDiskQueueAlertAlreadySent = false

            PollOutcome(
                snapshot = next,
                transitionedBackOnlineAlert = backOnline,
                newlyCompletedTorrentNames = if (settings.notifyOnTorrentCompleted) newlyFinished else emptyList(),
                newlyErroredTorrentNames = if (settings.notifyOnTorrentError) newlyErrored else emptyList(),
                triggeredLowDiskSpaceAlert = lowDiskNow,
                triggeredHighDiskQueueAlert = highQueueNow
            )
        } catch (e: Throwable) {
            val failures = prev.consecutiveFailures + 1
            val failedSnapshot = prev.copy(
                isOnline = false,
                lastError = e.message ?: "Connection failed",
                consecutiveFailures = failures,
                rid = 0
            )
            _snapshot.value = failedSnapshot

            val prevOv = _computerOverviews.value[server.id]
            _computerOverviews.update {
                it + (server.id to (prevOv ?: ComputerOverview(profile = server)).copy(
                    profile = server,
                    isOnline = false,
                    isChecking = false,
                    lastCheckedMs = System.currentTimeMillis(),
                    lastError = e.message ?: "Connection failed"
                ))
            }

            val shouldAlertOffline = settings.notifyOnServerOffline &&
                !offlineAlertAlreadySent &&
                failures >= settings.offlineAlertFailureThreshold
            if (shouldAlertOffline) {
                offlineAlertAlreadySent = true
            }

            PollOutcome(
                snapshot = failedSnapshot,
                transitionedOfflineAlert = shouldAlertOffline
            )
        }
    }

    /**
     * Probes ALL paired computers in parallel using differential maindata sync, while reusing
     * the active computer's live overview if it was already polled moments ago.
     */
    suspend fun refreshAllComputers() = coroutineScope {
        ensureCacheLoaded()
        val settings = settingsRepository.getSnapshot()
        val servers = settings.servers
        if (servers.isEmpty()) {
            _computerOverviews.value = emptyMap()
            return@coroutineScope
        }

        val activeId = settings.activeServer?.id
        val nowMs = System.currentTimeMillis()
        val currentMap = _computerOverviews.value
        val validIds = servers.map { it.id }.toSet()
        _computerOverviews.update { map -> map.filterKeys { it in validIds } }

        val results = servers.map { srv ->
            async {
                val existing = currentMap[srv.id]?.let { ov ->
                    if (ov.speedHistory.isEmpty()) {
                        val cachedHist = serverSpeedHistories[srv.id].orEmpty()
                        if (cachedHist.isNotEmpty()) ov.copy(speedHistory = cachedHist) else ov
                    } else ov
                }
                // Avoid redundant back-to-back network sync if active server was just polled
                if (srv.id == activeId && existing != null && existing.isOnline && (nowMs - existing.lastCheckedMs) < 1200L) {
                    return@async srv.id to existing
                }
                try {
                    val ov = if (srv.isDemo) {
                        demoEngineFor(srv).buildComputerOverview(srv, existing)
                    } else {
                        apiClient.fetchComputerOverview(srv, existing)
                    }
                    if (ov.speedHistory.isNotEmpty()) {
                        serverSpeedHistories[srv.id] = ov.speedHistory
                    }
                    srv.id to ov
                } catch (e: Throwable) {
                    srv.id to (existing ?: ComputerOverview(profile = srv)).copy(
                        profile = srv,
                        isOnline = false,
                        isChecking = false,
                        lastCheckedMs = System.currentTimeMillis(),
                        lastError = e.message ?: "Unreachable"
                    )
                }
            }
        }.awaitAll()

        _computerOverviews.update { prev ->
            val merged = LinkedHashMap<String, ComputerOverview>(prev.size + results.size)
            merged.putAll(prev)
            for ((id, ov) in results) merged[id] = ov
            merged
        }
        recordFleetSpeedSample()
    }

    private fun recordFleetSpeedSample() {
        var anyOnline = false
        var combinedDl = 0L
        var combinedUp = 0L
        for (ov in _computerOverviews.value.values) {
            if (ov.isOnline) {
                anyOnline = true
                combinedDl += ov.serverState.dlInfoSpeed
                combinedUp += ov.serverState.upInfoSpeed
            }
        }
        if (!anyOnline) return
        _fleetSpeedHistory.update { prev ->
            appendSpeedSample(prev, SpeedSample(System.currentTimeMillis(), combinedDl, combinedUp))
        }
        saveSpeedHistoryCacheThrottled()
    }

    private suspend fun ensureCacheLoaded() {
        if (cacheLoaded) return
        cacheLoadMutex.withLock {
            if (cacheLoaded) return
            loadSpeedHistoryCache()
            cacheLoaded = true
        }
    }

    private fun loadSpeedHistoryCache() {
        runCatching {
            if (!cacheFile.exists()) return
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            val serversObj = root.optJSONObject("servers")
            if (serversObj != null) {
                val keys = serversObj.keys()
                while (keys.hasNext()) {
                    val serverId = keys.next()
                    val arr = serversObj.optJSONArray(serverId) ?: continue
                    val parsed = parseSpeedSamples(arr).takeLast(MAX_STORED_SPEED_SAMPLES)
                    serverSpeedHistories.putIfAbsent(serverId, parsed)
                }
            }
            val fleetArr = root.optJSONArray("fleet")
            if (fleetArr != null && _fleetSpeedHistory.value.isEmpty()) {
                _fleetSpeedHistory.value = parseSpeedSamples(fleetArr).takeLast(MAX_STORED_SPEED_SAMPLES)
            }
        }
    }

    /**
     * Non-blocking single-flight background disk serializer using a direct [StringBuilder]
     * (zero [JSONObject] allocations and zero lock contention on the poll thread).
     */
    private fun saveSpeedHistoryCacheThrottled() {
        val now = System.currentTimeMillis()
        if (now - lastCacheSaveMs < 5000L) return
        if (!cacheSaveInFlight.compareAndSet(false, true)) return
        lastCacheSaveMs = now

        val serverEntries = serverSpeedHistories.entries.map { it.key to it.value }
        val fleetSamples = _fleetSpeedHistory.value

        ioScope.launch {
            try {
                val sb = StringBuilder(4096)
                sb.append("{\"servers\":{")
                var firstServer = true
                for ((id, samples) in serverEntries) {
                    if (!firstServer) sb.append(',')
                    firstServer = false
                    sb.append(JSONObject.quote(id)).append(':')
                    appendSpeedSamplesJson(sb, samples)
                }
                sb.append("},\"fleet\":")
                appendSpeedSamplesJson(sb, fleetSamples)
                sb.append('}')
                cacheFile.writeText(sb.toString(), Charsets.UTF_8)
            } catch (_: Throwable) {
            } finally {
                cacheSaveInFlight.set(false)
            }
        }
    }

    private fun appendSpeedSamplesJson(sb: StringBuilder, samples: List<SpeedSample>) {
        sb.append('[')
        val start = (samples.size - MAX_STORED_SPEED_SAMPLES).coerceAtLeast(0)
        for (i in start until samples.size) {
            if (i > start) sb.append(',')
            val s = samples[i]
            sb.append("{\"t\":").append(s.timestampMs)
                .append(",\"d\":").append(s.dlSpeed)
                .append(",\"u\":").append(s.upSpeed)
                .append('}')
        }
        sb.append(']')
    }

    private fun parseSpeedSamples(arr: JSONArray): List<SpeedSample> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                SpeedSample(
                    timestampMs = o.optLong("t", 0L),
                    dlSpeed = o.optLong("d", 0L),
                    upSpeed = o.optLong("u", 0L)
                )
            )
        }
    }

    /**
     * Applies an optimistic UI update directly to [_snapshot] so taps feel instantaneous (<1ms),
     * while the subsequent server action + [pollOnce] reconciles authoritative server state.
     */
    private fun applyOptimisticTorrents(
        hashes: List<String>,
        transform: (TorrentItem) -> TorrentItem?
    ) {
        if (hashes.isEmpty()) return
        val isAll = hashes.size == 1 && hashes[0].equals("all", ignoreCase = true)
        val hashSet = if (isAll) emptySet() else hashes.toSet()
        _snapshot.update { cur ->
            if (cur.torrents.isEmpty()) return@update cur
            val nextMap = LinkedHashMap<String, TorrentItem>(cur.torrents.size)
            var changed = false
            for ((h, item) in cur.torrents) {
                if (isAll || hashSet.contains(h)) {
                    val updated = transform(item)
                    if (updated == null) {
                        changed = true
                    } else {
                        nextMap[h] = updated
                        if (updated != item) changed = true
                    }
                } else {
                    nextMap[h] = item
                }
            }
            if (changed) cur.copy(torrents = nextMap) else cur
        }
    }

    private fun applyOptimisticServerState(transform: (ServerState) -> ServerState) {
        _snapshot.update { cur ->
            val updated = transform(cur.serverState)
            if (updated != cur.serverState) cur.copy(serverState = updated) else cur
        }
    }

    companion object {
        const val MAX_STORED_SPEED_SAMPLES = 300

        /**
         * Exponential retry backoff after 3 consecutive failures so qBittorrent's
         * WebUI anti-brute-force IP ban is never triggered during outages or auth errors.
         *
         * Failures 0..3 -> normal interval
         * Failure 4     -> 30s
         * Failure 5     -> 60s
         * Failure 6     -> 2m
         * Failure 7     -> 4m
         * Failure 8+    -> 5m (cap)
         */
        fun computeRetryDelayMs(baseIntervalMs: Long, consecutiveFailures: Int): Long {
            val safeBase = baseIntervalMs.coerceAtLeast(1000L)
            if (consecutiveFailures <= 3) return safeBase
            val step = (consecutiveFailures - 4).coerceIn(0, 4)
            val backoffMs = (30_000L shl step).coerceAtMost(300_000L)
            return maxOf(safeBase, backoffMs)
        }
    }

    suspend fun refreshSingleComputer(profile: ServerProfile) {
        val existing = _computerOverviews.value[profile.id]
        val updated = try {
            if (profile.isDemo) {
                demoEngineFor(profile).buildComputerOverview(profile, existing)
            } else {
                apiClient.fetchComputerOverview(profile, existing)
            }
        } catch (e: Throwable) {
            (existing ?: ComputerOverview(profile = profile)).copy(
                profile = profile,
                isOnline = false,
                isChecking = false,
                lastCheckedMs = System.currentTimeMillis(),
                lastError = e.message ?: "Unreachable"
            )
        }
        if (updated.speedHistory.isNotEmpty()) {
            serverSpeedHistories[profile.id] = updated.speedHistory
        }
        _computerOverviews.update { it + (profile.id to updated) }
    }

    // Direct per-PC quick controls from the Computer Detail Inspector
    suspend fun pauseOnComputer(profile: ServerProfile, hashes: List<String> = listOf("all")) {
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) {
            applyOptimisticTorrents(hashes) { t ->
                t.copy(
                    state = if (t.progress >= 0.9999) "stoppedUP" else "stoppedDL",
                    dlspeed = 0L,
                    upspeed = 0L
                )
            }
        }
        if (profile.isDemo) demoEngineFor(profile).pause(hashes) else apiClient.pauseTorrents(profile, hashes)
        refreshSingleComputer(profile)
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) pollOnce()
    }

    suspend fun resumeOnComputer(profile: ServerProfile, hashes: List<String> = listOf("all")) {
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) {
            applyOptimisticTorrents(hashes) { t ->
                t.copy(state = if (t.progress >= 0.9999) "stalledUP" else "stalledDL")
            }
        }
        if (profile.isDemo) demoEngineFor(profile).resume(hashes) else apiClient.resumeTorrents(profile, hashes)
        refreshSingleComputer(profile)
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) pollOnce()
    }

    suspend fun toggleAltSpeedOnComputer(profile: ServerProfile) {
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) {
            applyOptimisticServerState { it.copy(useAltSpeedLimits = !it.useAltSpeedLimits) }
        }
        if (profile.isDemo) demoEngineFor(profile).toggleAltSpeed() else apiClient.toggleSpeedLimitsMode(profile)
        refreshSingleComputer(profile)
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) pollOnce()
    }

    suspend fun runDiagnostics(profile: ServerProfile): ConnectionDiagnosticsReport {
        if (profile.isDemo) {
            return ConnectionDiagnosticsReport(
                overallSuccess = true,
                steps = listOf(
                    DiagnosticStepResult("1. Demo Sandbox Mode", true, "Interactive simulated computer '${profile.name}' ready."),
                    DiagnosticStepResult("2. Simulated WebAPI v2.11.2", true, "Sample torrents & telemetry online.")
                ),
                detectedVersion = "v5.0.3 (Demo)",
                detectedApiVersion = "2.11.2"
            )
        }
        return apiClient.runDiagnostics(profile)
    }

    // Unified actions for currently active computer
    private suspend fun activeProfileOrThrow(): ServerProfile =
        settingsRepository.getSnapshot().activeServer
            ?: throw IllegalStateException("No server configured yet.")

    suspend fun pause(hashes: List<String>) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { t ->
            t.copy(
                state = if (t.progress >= 0.9999) "stoppedUP" else "stoppedDL",
                dlspeed = 0L,
                upspeed = 0L,
                forceStart = false
            )
        }
        try {
            if (p.isDemo) demoEngineFor(p).pause(hashes) else apiClient.pauseTorrents(p, hashes)
        } finally {
            pollOnce()
        }
    }

    suspend fun resume(hashes: List<String>, force: Boolean = false) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { t ->
            val nextState = when {
                force && t.progress >= 0.9999 -> "forcedUP"
                force -> "forcedDL"
                t.progress >= 0.9999 -> "stalledUP"
                else -> "downloading"
            }
            t.copy(state = nextState, forceStart = force || t.forceStart)
        }
        try {
            if (p.isDemo) {
                demoEngineFor(p).resume(hashes, force)
            } else {
                if (force) apiClient.setForceStart(p, hashes, true) else apiClient.resumeTorrents(p, hashes)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun setForceStart(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { t ->
            val nextState = if (enabled) {
                if (t.progress >= 0.9999) "forcedUP" else "forcedDL"
            } else if (t.isPausedOrStopped) {
                t.state
            } else {
                if (t.progress >= 0.9999) "stalledUP" else "downloading"
            }
            t.copy(forceStart = enabled, state = nextState)
        }
        try {
            if (p.isDemo) {
                demoEngineFor(p).resume(hashes, enabled)
            } else {
                apiClient.setForceStart(p, hashes, enabled)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun delete(hashes: List<String>, deleteFiles: Boolean) {
        val p = activeProfileOrThrow()
        val backup = _snapshot.value
        applyOptimisticTorrents(hashes) { null }
        try {
            if (p.isDemo) demoEngineFor(p).delete(hashes) else apiClient.deleteTorrents(p, hashes, deleteFiles)
            pollOnce()
        } catch (e: Throwable) {
            _snapshot.value = backup
            pollOnce()
            throw e
        }
    }

    suspend fun recheck(hashes: List<String>) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { t ->
            t.copy(state = if (t.progress >= 0.9999) "checkingUP" else "checkingDL")
        }
        try {
            if (!p.isDemo) apiClient.recheckTorrents(p, hashes)
        } finally {
            pollOnce()
        }
    }

    suspend fun reannounce(hashes: List<String>) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.reannounceTorrents(p, hashes)
        pollOnce()
    }

    suspend fun queueAction(hashes: List<String>, action: String) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.setQueuePriority(p, hashes, action)
        pollOnce()
    }

    suspend fun addTorrent(req: AddTorrentRequest) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).addTorrent(req) else apiClient.addTorrent(p, req)
        if (req.category.isNotBlank()) {
            val s = settingsRepository.getSnapshot()
            if (s.rememberLastUsedCategory) {
                settingsRepository.update { it.copy(lastUsedCategory = req.category) }
            }
        }
        pollOnce()
    }

    suspend fun toggleAltSpeedLimits() {
        val p = activeProfileOrThrow()
        applyOptimisticServerState { it.copy(useAltSpeedLimits = !it.useAltSpeedLimits) }
        try {
            if (p.isDemo) demoEngineFor(p).toggleAltSpeed() else apiClient.toggleSpeedLimitsMode(p)
        } finally {
            pollOnce()
        }
    }

    suspend fun setGlobalSpeedLimits(dlBytes: Long, upBytes: Long) {
        val p = activeProfileOrThrow()
        applyOptimisticServerState { it.copy(dlRateLimit = dlBytes, upRateLimit = upBytes) }
        try {
            if (p.isDemo) demoEngineFor(p).setGlobalLimits(dlBytes, upBytes) else apiClient.setGlobalSpeedLimits(p, dlBytes, upBytes)
        } finally {
            pollOnce()
        }
    }

    suspend fun setCategory(hashes: List<String>, category: String) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(category = category) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(category = category) }
            } else {
                apiClient.setCategory(p, hashes, category)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun addTags(hashes: List<String>, tags: List<String>) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(tags = (it.tags + tags).distinct()) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).createTags(tags)
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(tags = (it.tags + tags).distinct()) }
            } else {
                apiClient.addTagsToTorrents(p, hashes, tags)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun removeTags(hashes: List<String>, tags: List<String>) {
        val p = activeProfileOrThrow()
        val removeSet = tags.toSet()
        applyOptimisticTorrents(hashes) { it.copy(tags = it.tags - removeSet) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(tags = it.tags - removeSet) }
            } else {
                apiClient.removeTagsFromTorrents(p, hashes, tags)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun renameTorrent(hash: String, newName: String) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(listOf(hash)) { it.copy(name = newName) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(listOf(hash)) { it.copy(name = newName) }
            } else {
                apiClient.renameTorrent(p, hash, newName)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun moveTorrent(hashes: List<String>, newPath: String) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(savePath = newPath) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(savePath = newPath) }
            } else {
                apiClient.setLocation(p, hashes, newPath)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun toggleSequential(hashes: List<String>) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(seqDl = !it.seqDl) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(seqDl = !it.seqDl) }
            } else {
                apiClient.toggleSequentialDownload(p, hashes)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun toggleFirstLastPiece(hashes: List<String>) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(fLPiecePrio = !it.fLPiecePrio) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(fLPiecePrio = !it.fLPiecePrio) }
            } else {
                apiClient.toggleFirstLastPiecePrio(p, hashes)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun setSuperSeeding(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(superSeeding = enabled) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(superSeeding = enabled) }
            } else {
                apiClient.setSuperSeeding(p, hashes, enabled)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun setAutoTmm(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(autoTmm = enabled) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(autoTmm = enabled) }
            } else {
                apiClient.setAutoManagement(p, hashes, enabled)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun setTorrentSpeedLimits(hashes: List<String>, dlBytes: Long, upBytes: Long) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(dlLimit = dlBytes, upLimit = upBytes) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(dlLimit = dlBytes, upLimit = upBytes) }
            } else {
                apiClient.setTorrentSpeedLimits(p, hashes, dlBytes, upBytes)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun setShareLimits(hashes: List<String>, ratio: Double, minutes: Int) {
        val p = activeProfileOrThrow()
        applyOptimisticTorrents(hashes) { it.copy(ratioLimit = ratio, seedingTimeLimit = minutes) }
        try {
            if (p.isDemo) {
                demoEngineFor(p).updateTorrentField(hashes) { it.copy(ratioLimit = ratio, seedingTimeLimit = minutes) }
            } else {
                apiClient.setShareLimits(p, hashes, ratio, minutes)
            }
        } finally {
            pollOnce()
        }
    }

    suspend fun createCategory(name: String, savePath: String) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).createCategory(name, savePath) else apiClient.createCategory(p, name, savePath)
        pollOnce()
    }

    suspend fun removeCategory(name: String) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).removeCategory(name) else apiClient.removeCategory(p, name)
        pollOnce()
    }

    suspend fun createGlobalTags(tags: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).createTags(tags) else apiClient.createGlobalTags(p, tags)
        pollOnce()
    }

    suspend fun deleteGlobalTags(tags: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).deleteTags(tags) else apiClient.deleteGlobalTags(p, tags)
        pollOnce()
    }

    // Inspector read/write
    suspend fun getFiles(hash: String): List<TorrentFileItem> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getFiles(hash) else apiClient.getTorrentFiles(p, hash)
    }

    suspend fun setFilePriority(hash: String, indices: List<Int>, priority: Int) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).setFilePriority(hash, indices, priority) else apiClient.setFilePriority(p, hash, indices, priority)
    }

    suspend fun renameFile(hash: String, oldPath: String, newPath: String) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.renameFile(p, hash, oldPath, newPath)
    }

    suspend fun getTrackers(hash: String): List<TrackerItem> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getTrackers(hash) else apiClient.getTorrentTrackers(p, hash)
    }

    suspend fun addTrackers(hash: String, urls: String) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.addTrackers(p, hash, urls)
    }

    suspend fun removeTrackers(hash: String, urls: List<String>) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.removeTrackers(p, hash, urls)
    }

    suspend fun getPeers(hash: String): List<PeerItem> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getPeers(hash) else apiClient.getTorrentPeers(p, hash)
    }

    suspend fun addPeers(hash: String, peers: List<String>) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.addPeers(p, hash, peers)
    }

    suspend fun banPeers(peers: List<String>) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.banPeers(p, peers)
    }

    suspend fun getProperties(hash: String): TorrentProperties {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getProperties(hash) else apiClient.getTorrentProperties(p, hash)
    }

    suspend fun getPieceStates(hash: String): List<Int> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getPieceStates(hash) else apiClient.getPieceStates(p, hash)
    }

    suspend fun getRemotePreferences(): RemoteQbitPreferences {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getPreferences() else apiClient.getRemotePreferences(p)
    }

    suspend fun saveRemotePreferences(updated: RemoteQbitPreferences) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).updatePreferences(updated) else apiClient.saveRemotePreferences(p, updated)
        pollOnce()
    }

    suspend fun getLogs(): List<LogEntry> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getLogs() else apiClient.getMainLogs(p)
    }

    suspend fun searchTorrents(query: String): List<SearchResultItem> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).searchDemo(query) else apiClient.runSearchJob(p, query)
    }

    suspend fun getRss(): Pair<List<String>, List<RssArticleItem>> {
        val p = activeProfileOrThrow()
        return if (p.isDemo) demoEngineFor(p).getRssDemo() else apiClient.getRssData(p)
    }

    suspend fun addRssFeed(url: String, path: String = "") {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.addRssFeed(p, url, path)
    }

    suspend fun refreshRss(path: String = "") {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.refreshRssItem(p, path)
    }

    suspend fun removeRss(path: String) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.removeRssItem(p, path)
    }
}
