package com.qbitdash.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.ComputerOverview
import com.qbitdash.app.model.ConnectionDiagnosticsReport
import com.qbitdash.app.model.DiagnosticStepResult
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.PeerItem
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.model.TrackerItem
import com.qbitdash.app.model.TransferCheckpoint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class PollOutcome(
    val snapshot: MainDataSnapshot,
    val transitionedOfflineAlert: Boolean = false,
    val transitionedBackOnlineAlert: Boolean = false,
    val newlyCompletedTorrentNames: List<String> = emptyList(),
    val newlyErroredTorrentNames: List<String> = emptyList(),
    val triggeredLowDiskSpaceAlert: Boolean = false,
    val triggeredHighDiskQueueAlert: Boolean = false
)

class QbitRepository(
    private val appContext: Context,
    val settingsRepository: SettingsRepository,
    val apiClient: QbitApiClient = QbitApiClient(),
    val demoEngine: DemoQbitEngine = DemoQbitEngine(0)
) {
    private val pollMutex = Mutex()
    private val demoEngines = ConcurrentHashMap<String, DemoQbitEngine>()

    private val _snapshot = MutableStateFlow(MainDataSnapshot())
    val snapshot: StateFlow<MainDataSnapshot> = _snapshot.asStateFlow()

    private val _computerOverviews = MutableStateFlow<Map<String, ComputerOverview>>(emptyMap())
    val computerOverviews: StateFlow<Map<String, ComputerOverview>> = _computerOverviews.asStateFlow()

    private val _fleetSpeedHistory = MutableStateFlow<List<SpeedSample>>(emptyList())
    val fleetSpeedHistory: StateFlow<List<SpeedSample>> = _fleetSpeedHistory.asStateFlow()

    private val serverSpeedHistories = ConcurrentHashMap<String, List<SpeedSample>>()
    private val serverTransferLedgers = ConcurrentHashMap<String, List<TransferCheckpoint>>()
    private val cacheFile: File by lazy { File(appContext.filesDir, "speed_history_cache.json") }
    private val ledgerFile: File by lazy { File(appContext.filesDir, "transfer_ledger.json") }
    @Volatile
    private var lastCacheSaveMs: Long = 0L
    @Volatile
    private var lastLedgerSaveMs: Long = 0L

    init {
        loadSpeedHistoryCache()
        loadTransferLedger()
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

    suspend fun pollOnce(isBackground: Boolean = false): PollOutcome = pollMutex.withLock {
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
            val cachedLedger = serverTransferLedgers[server.id].orEmpty()
            _snapshot.value = MainDataSnapshot(
                speedHistory = cachedHistory,
                transferCheckpoints = cachedLedger
            )
        }

        val prev = _snapshot.value
        val startMs = System.currentTimeMillis()
        return@withLock try {
            val nextRaw = if (server.isDemo) {
                demoEngineFor(server).nextSnapshot(prev)
            } else {
                apiClient.syncMainData(server, prev)
            }
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

            val nextHistory = (prev.speedHistory + SpeedSample(
                timestampMs = System.currentTimeMillis(),
                dlSpeed = nextRaw.serverState.dlInfoSpeed,
                upSpeed = nextRaw.serverState.upInfoSpeed
            )).takeLast(MAX_STORED_SPEED_SAMPLES)
            serverSpeedHistories[server.id] = nextHistory
            saveSpeedHistoryCacheThrottled()

            // Compute actual torrent payload deltas (excludes TCP/uTP/DHT protocol overhead!)
            var payloadDlGain = 0L
            var payloadUlGain = 0L
            if (prev.torrents.isNotEmpty()) {
                nextRaw.torrents.forEach { (hash, nt) ->
                    val pt = prev.torrents[hash]
                    if (pt != null) {
                        if (nt.downloaded > pt.downloaded) payloadDlGain += (nt.downloaded - pt.downloaded)
                        if (nt.uploaded > pt.uploaded) payloadUlGain += (nt.uploaded - pt.uploaded)
                    } else {
                        if (nt.downloadedSession > 0L) payloadDlGain += nt.downloadedSession
                        if (nt.uploadedSession > 0L) payloadUlGain += nt.uploadedSession
                    }
                }
            }

            val nextLedger = recordTransferCheckpoint(
                serverId = server.id,
                nowMs = System.currentTimeMillis(),
                dlGain = payloadDlGain,
                ulGain = payloadUlGain
            )

            val next = nextRaw.copy(
                speedHistory = nextHistory,
                transferCheckpoints = nextLedger
            )
            _snapshot.value = next

            // Keep active computer's overview live-synced in computerOverviews map too!
            val prevOverview = _computerOverviews.value[server.id]
            val list = next.torrents.values
            val activeOverview = ComputerOverview(
                profile = server,
                isOnline = true,
                isChecking = false,
                latencyMs = if (server.isDemo) 8L else latency,
                appVersion = next.appVersion,
                webApiVersion = next.webApiVersion,
                buildInfo = prevOverview?.buildInfo ?: if (server.isDemo) demoEngineFor(server).getBuildInfo() else com.qbitdash.app.model.QbitBuildInfo(),
                connectedUrl = next.connectedUrl,
                usingFallbackUrl = next.usingFallbackUrl,
                serverState = next.serverState,
                defaultSavePath = prevOverview?.defaultSavePath ?: "",
                listenPort = prevOverview?.listenPort ?: 0,
                totalTorrents = list.size,
                downloadingCount = list.count { it.matchesGroup(TorrentStateGroup.DOWNLOADING) && !it.isPausedOrStopped },
                seedingCount = list.count { it.matchesGroup(TorrentStateGroup.SEEDING) && !it.isPausedOrStopped },
                pausedCount = list.count { it.isPausedOrStopped },
                completedCount = list.count { it.matchesGroup(TorrentStateGroup.COMPLETED) },
                stalledCount = list.count { it.matchesGroup(TorrentStateGroup.STALLED) },
                queuedCount = list.count { it.matchesGroup(TorrentStateGroup.QUEUED) },
                checkingCount = list.count { it.matchesGroup(TorrentStateGroup.CHECKING) },
                erroredCount = list.count { it.matchesGroup(TorrentStateGroup.ERROR) },
                totalTorrentsSizeBytes = list.sumOf { it.size },
                categoriesCount = next.categories.size,
                tagsCount = next.tags.size,
                topActiveTorrents = list.sortedByDescending { it.dlspeed + it.upspeed }.take(3),
                speedHistory = nextHistory.takeLast(MAX_STORED_SPEED_SAMPLES),
                lastCheckedMs = System.currentTimeMillis(),
                lastError = null
            )
            _computerOverviews.update { it + (server.id to activeOverview) }
            recordFleetSpeedSample()

            // Detect newly finished and newly errored torrents
            val newlyFinished = mutableListOf<String>()
            val newlyErrored = mutableListOf<String>()
            if (!hasSeededInitialCompletions) {
                next.torrents.values.filter { it.progress >= 0.9999 }.forEach { knownCompletedHashes.add(it.hash) }
                next.torrents.values.filter { it.isErrored }.forEach { knownErroredHashes.add(it.hash) }
                hasSeededInitialCompletions = true
            } else {
                next.torrents.values.forEach { t ->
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
     * Probes ALL paired computers in parallel so the Multi-Computer Fleet Hub
     * shows real-time online/offline status, transfer speeds, torrent counts,
     * disk space, and build info across every paired PC simultaneously!
     */
    suspend fun refreshAllComputers() = coroutineScope {
        val servers = settingsRepository.getSnapshot().servers
        if (servers.isEmpty()) {
            _computerOverviews.value = emptyMap()
            return@coroutineScope
        }

        val currentMap = _computerOverviews.value
        // Prune removed servers
        val validIds = servers.map { it.id }.toSet()
        _computerOverviews.update { map -> map.filterKeys { it in validIds } }

        val results = servers.map { srv ->
            async {
                val existing = currentMap[srv.id]
                try {
                    if (srv.isDemo) {
                        srv.id to demoEngineFor(srv).buildComputerOverview(srv, existing)
                    } else {
                        srv.id to apiClient.fetchComputerOverview(srv, existing)
                    }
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
            val merged = prev.toMutableMap()
            results.forEach { (id, ov) -> merged[id] = ov }
            merged
        }
        recordFleetSpeedSample()
    }

    private fun recordFleetSpeedSample() {
        val online = _computerOverviews.value.values.filter { it.isOnline }
        if (online.isEmpty()) return
        val combinedDl = online.sumOf { it.serverState.dlInfoSpeed }
        val combinedUp = online.sumOf { it.serverState.upInfoSpeed }
        _fleetSpeedHistory.update { prev ->
            (prev + SpeedSample(System.currentTimeMillis(), combinedDl, combinedUp))
                .takeLast(MAX_STORED_SPEED_SAMPLES)
        }
        saveSpeedHistoryCacheThrottled()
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
                    serverSpeedHistories[serverId] = parseSpeedSamples(arr).takeLast(MAX_STORED_SPEED_SAMPLES)
                }
            }
            val fleetArr = root.optJSONArray("fleet")
            if (fleetArr != null) {
                _fleetSpeedHistory.value = parseSpeedSamples(fleetArr).takeLast(MAX_STORED_SPEED_SAMPLES)
            }
        }
    }

    private fun saveSpeedHistoryCacheThrottled() {
        val now = System.currentTimeMillis()
        if (now - lastCacheSaveMs < 5000L) return
        lastCacheSaveMs = now
        runCatching {
            val root = JSONObject()
            val serversObj = JSONObject()
            serverSpeedHistories.forEach { (id, samples) ->
                serversObj.put(id, serializeSpeedSamples(samples.takeLast(MAX_STORED_SPEED_SAMPLES)))
            }
            root.put("servers", serversObj)
            root.put("fleet", serializeSpeedSamples(_fleetSpeedHistory.value.takeLast(MAX_STORED_SPEED_SAMPLES)))
            cacheFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private fun serializeSpeedSamples(samples: List<SpeedSample>): JSONArray {
        val arr = JSONArray()
        samples.forEach { s ->
            arr.put(
                JSONObject()
                    .put("t", s.timestampMs)
                    .put("d", s.dlSpeed)
                    .put("u", s.upSpeed)
            )
        }
        return arr
    }

    private fun parseSpeedSamples(arr: JSONArray): List<SpeedSample> = buildList {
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

    private fun recordTransferCheckpoint(
        serverId: String,
        nowMs: Long,
        dlGain: Long,
        ulGain: Long
    ): List<TransferCheckpoint> {
        val cutoff = nowMs - 26L * 3_600_000L
        val existing = serverTransferLedgers[serverId].orEmpty().filter { it.timestampMs >= cutoff }
        val last = existing.lastOrNull()
        val nextCumDl = (last?.alltimeDl ?: 0L) + dlGain.coerceAtLeast(0L)
        val nextCumUl = (last?.alltimeUl ?: 0L) + ulGain.coerceAtLeast(0L)

        val updated = when {
            last == null -> listOf(TransferCheckpoint(nowMs, nextCumDl, nextCumUl))
            nowMs - last.timestampMs >= 60_000L -> {
                (existing + TransferCheckpoint(nowMs, nextCumDl, nextCumUl)).takeLast(1600)
            }
            dlGain > 0L || ulGain > 0L -> {
                existing.dropLast(1) + TransferCheckpoint(last.timestampMs, nextCumDl, nextCumUl)
            }
            else -> existing
        }
        serverTransferLedgers[serverId] = updated
        if (last == null || nowMs - lastLedgerSaveMs >= 30_000L) {
            lastLedgerSaveMs = nowMs
            saveTransferLedger()
        }
        return updated
    }

    private fun loadTransferLedger() {
        runCatching {
            if (!ledgerFile.exists()) return
            val root = JSONObject(ledgerFile.readText(Charsets.UTF_8))
            // v2 stores payload-only cumulative deltas; ignore legacy v1 raw overhead ledgers
            if (root.optInt("version", 1) < 2) return
            val serversObj = root.optJSONObject("servers") ?: return
            val cutoff = System.currentTimeMillis() - 26L * 3_600_000L
            val keys = serversObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val arr = serversObj.optJSONArray(id) ?: continue
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val t = o.optLong("t", 0L)
                        if (t >= cutoff) {
                            add(TransferCheckpoint(t, o.optLong("d", 0L), o.optLong("u", 0L)))
                        }
                    }
                }
                if (list.isNotEmpty()) serverTransferLedgers[id] = list
            }
        }
    }

    private fun saveTransferLedger() {
        runCatching {
            val root = JSONObject().put("version", 2)
            val serversObj = JSONObject()
            serverTransferLedgers.forEach { (id, list) ->
                val arr = JSONArray()
                list.forEach { cp ->
                    arr.put(
                        JSONObject()
                            .put("t", cp.timestampMs)
                            .put("d", cp.alltimeDl)
                            .put("u", cp.alltimeUl)
                    )
                }
                serversObj.put(id, arr)
            }
            root.put("servers", serversObj)
            ledgerFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        const val MAX_STORED_SPEED_SAMPLES = 300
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
        _computerOverviews.update { it + (profile.id to updated) }
    }

    // Direct per-PC quick controls from the Computer Detail Inspector
    suspend fun pauseOnComputer(profile: ServerProfile, hashes: List<String> = listOf("all")) {
        if (profile.isDemo) demoEngineFor(profile).pause(hashes) else apiClient.pauseTorrents(profile, hashes)
        refreshSingleComputer(profile)
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) pollOnce()
    }

    suspend fun resumeOnComputer(profile: ServerProfile, hashes: List<String> = listOf("all")) {
        if (profile.isDemo) demoEngineFor(profile).resume(hashes) else apiClient.resumeTorrents(profile, hashes)
        refreshSingleComputer(profile)
        if (settingsRepository.getSnapshot().activeServer?.id == profile.id) pollOnce()
    }

    suspend fun toggleAltSpeedOnComputer(profile: ServerProfile) {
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
        if (p.isDemo) demoEngineFor(p).pause(hashes) else apiClient.pauseTorrents(p, hashes)
        pollOnce()
    }

    suspend fun resume(hashes: List<String>, force: Boolean = false) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).resume(hashes, force)
        } else {
            if (force) apiClient.setForceStart(p, hashes, true) else apiClient.resumeTorrents(p, hashes)
        }
        pollOnce()
    }

    suspend fun setForceStart(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).resume(hashes, enabled)
        } else {
            apiClient.setForceStart(p, hashes, enabled)
        }
        pollOnce()
    }

    suspend fun delete(hashes: List<String>, deleteFiles: Boolean) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).delete(hashes) else apiClient.deleteTorrents(p, hashes, deleteFiles)
        pollOnce()
    }

    suspend fun recheck(hashes: List<String>) {
        val p = activeProfileOrThrow()
        if (!p.isDemo) apiClient.recheckTorrents(p, hashes)
        pollOnce()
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
        if (p.isDemo) demoEngineFor(p).toggleAltSpeed() else apiClient.toggleSpeedLimitsMode(p)
        pollOnce()
    }

    suspend fun setGlobalSpeedLimits(dlBytes: Long, upBytes: Long) {
        val p = activeProfileOrThrow()
        if (p.isDemo) demoEngineFor(p).setGlobalLimits(dlBytes, upBytes) else apiClient.setGlobalSpeedLimits(p, dlBytes, upBytes)
        pollOnce()
    }

    suspend fun setCategory(hashes: List<String>, category: String) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(category = category) }
        } else {
            apiClient.setCategory(p, hashes, category)
        }
        pollOnce()
    }

    suspend fun addTags(hashes: List<String>, tags: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).createTags(tags)
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(tags = (it.tags + tags).distinct()) }
        } else {
            apiClient.addTagsToTorrents(p, hashes, tags)
        }
        pollOnce()
    }

    suspend fun removeTags(hashes: List<String>, tags: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(tags = it.tags - tags.toSet()) }
        } else {
            apiClient.removeTagsFromTorrents(p, hashes, tags)
        }
        pollOnce()
    }

    suspend fun renameTorrent(hash: String, newName: String) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(listOf(hash)) { it.copy(name = newName) }
        } else {
            apiClient.renameTorrent(p, hash, newName)
        }
        pollOnce()
    }

    suspend fun moveTorrent(hashes: List<String>, newPath: String) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(savePath = newPath) }
        } else {
            apiClient.setLocation(p, hashes, newPath)
        }
        pollOnce()
    }

    suspend fun toggleSequential(hashes: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(seqDl = !it.seqDl) }
        } else {
            apiClient.toggleSequentialDownload(p, hashes)
        }
        pollOnce()
    }

    suspend fun toggleFirstLastPiece(hashes: List<String>) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(fLPiecePrio = !it.fLPiecePrio) }
        } else {
            apiClient.toggleFirstLastPiecePrio(p, hashes)
        }
        pollOnce()
    }

    suspend fun setSuperSeeding(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(superSeeding = enabled) }
        } else {
            apiClient.setSuperSeeding(p, hashes, enabled)
        }
        pollOnce()
    }

    suspend fun setAutoTmm(hashes: List<String>, enabled: Boolean) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(autoTmm = enabled) }
        } else {
            apiClient.setAutoManagement(p, hashes, enabled)
        }
        pollOnce()
    }

    suspend fun setTorrentSpeedLimits(hashes: List<String>, dlBytes: Long, upBytes: Long) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(dlLimit = dlBytes, upLimit = upBytes) }
        } else {
            apiClient.setTorrentSpeedLimits(p, hashes, dlBytes, upBytes)
        }
        pollOnce()
    }

    suspend fun setShareLimits(hashes: List<String>, ratio: Double, minutes: Int) {
        val p = activeProfileOrThrow()
        if (p.isDemo) {
            demoEngineFor(p).updateTorrentField(hashes) { it.copy(ratioLimit = ratio, seedingTimeLimit = minutes) }
        } else {
            apiClient.setShareLimits(p, hashes, ratio, minutes)
        }
        pollOnce()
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
