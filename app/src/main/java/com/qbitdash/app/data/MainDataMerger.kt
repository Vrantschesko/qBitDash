package com.qbitdash.app.data

import com.qbitdash.app.model.CategoryInfo
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.PeerItem
import com.qbitdash.app.model.QbitBuildInfo
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchPluginItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerState
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.model.TrackerItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.EnumMap

data class TorrentOverviewSummary(
    val totalTorrents: Int,
    val downloadingCount: Int,
    val seedingCount: Int,
    val pausedCount: Int,
    val completedCount: Int,
    val stalledCount: Int,
    val queuedCount: Int,
    val checkingCount: Int,
    val erroredCount: Int,
    val totalTorrentsSizeBytes: Long,
    val topActiveTorrents: List<TorrentItem>
)

/**
 * Handles differential JSON merging for `/api/v2/sync/maindata` and structured parsing
 * for all qBittorrent WebUI API v2 responses (v4.x and v5.x compatible).
 */
object MainDataMerger {

    /**
     * Single-pass O(N) summary of all torrent state counts, payload size, and top-3 active transfers.
     * Avoids 10 separate collection traversals + full O(N log N) sorting on every poll tick.
     */
    fun summarizeTorrentsForOverview(torrents: Collection<TorrentItem>): TorrentOverviewSummary {
        var downloading = 0
        var seeding = 0
        var paused = 0
        var completed = 0
        var stalled = 0
        var queued = 0
        var checking = 0
        var errored = 0
        var totalSize = 0L

        var top1: TorrentItem? = null
        var top1Speed = -1L
        var top2: TorrentItem? = null
        var top2Speed = -1L
        var top3: TorrentItem? = null
        var top3Speed = -1L

        for (t in torrents) {
            val isPaused = t.isPausedOrStopped
            if (isPaused) paused++
            val isDl = t.isDownloadingPhase
            val isSeed = t.isSeedingPhase
            if (isDl && !isPaused) downloading++
            if (isSeed && !isPaused) seeding++
            if (t.progress >= 0.9999 || t.completionOn > 0L || isSeed || t.state == "pausedUP" || t.state == "stoppedUP") {
                completed++
            }
            if (t.state == "stalledDL" || t.state == "stalledUP") stalled++
            if (t.state == "queuedDL" || t.state == "queuedUP") queued++
            if (t.isCheckingOrMoving) checking++
            if (t.isErrored) errored++
            totalSize += t.size

            val combinedSpeed = t.dlspeed + t.upspeed
            if (combinedSpeed > top1Speed) {
                top3 = top2; top3Speed = top2Speed
                top2 = top1; top2Speed = top1Speed
                top1 = t; top1Speed = combinedSpeed
            } else if (combinedSpeed > top2Speed) {
                top3 = top2; top3Speed = top2Speed
                top2 = t; top2Speed = combinedSpeed
            } else if (combinedSpeed > top3Speed) {
                top3 = t; top3Speed = combinedSpeed
            }
        }

        val topActive = buildList(3) {
            if (top1 != null) add(top1)
            if (top2 != null) add(top2)
            if (top3 != null) add(top3)
        }

        return TorrentOverviewSummary(
            totalTorrents = torrents.size,
            downloadingCount = downloading,
            seedingCount = seeding,
            pausedCount = paused,
            completedCount = completed,
            stalledCount = stalled,
            queuedCount = queued,
            checkingCount = checking,
            erroredCount = errored,
            totalTorrentsSizeBytes = totalSize,
            topActiveTorrents = topActive
        )
    }

    /**
     * Single-pass O(N) computation of all [TorrentStateGroup] filter chip counts.
     */
    fun computeGroupCounts(torrents: Collection<TorrentItem>): Map<TorrentStateGroup, Int> {
        val map = EnumMap<TorrentStateGroup, Int>(TorrentStateGroup::class.java)
        var downloading = 0
        var seeding = 0
        var active = 0
        var completed = 0
        var paused = 0
        var stalled = 0
        var queued = 0
        var checking = 0
        var errored = 0

        for (t in torrents) {
            val isDl = t.isDownloadingPhase
            val isSeed = t.isSeedingPhase
            val isPause = t.isPausedOrStopped
            if (isDl) downloading++
            if (isSeed) seeding++
            if (t.isActiveTransfer) active++
            if (t.progress >= 0.9999 || t.completionOn > 0L || isSeed || t.state == "pausedUP" || t.state == "stoppedUP") {
                completed++
            }
            if (isPause) paused++
            if (t.state == "stalledDL" || t.state == "stalledUP") stalled++
            if (t.state == "queuedDL" || t.state == "queuedUP") queued++
            if (t.isCheckingOrMoving) checking++
            if (t.isErrored) errored++
        }

        map[TorrentStateGroup.ALL] = torrents.size
        map[TorrentStateGroup.DOWNLOADING] = downloading
        map[TorrentStateGroup.SEEDING] = seeding
        map[TorrentStateGroup.ACTIVE] = active
        map[TorrentStateGroup.COMPLETED] = completed
        map[TorrentStateGroup.PAUSED] = paused
        map[TorrentStateGroup.STALLED] = stalled
        map[TorrentStateGroup.QUEUED] = queued
        map[TorrentStateGroup.CHECKING] = checking
        map[TorrentStateGroup.ERROR] = errored
        return map
    }

    fun mergeMainData(previous: MainDataSnapshot, json: JSONObject): MainDataSnapshot {
        val fullUpdate = json.optBoolean("full_update", false) || previous.rid == 0
        val newRid = json.optInt("rid", previous.rid)

        // 1. Torrents map — reuse previous map reference when no torrent deltas arrived!
        val removedTorrentsArr = json.optJSONArray("torrents_removed")
        val torrentsObj = json.optJSONObject("torrents")
        val hasTorrentRemovals = removedTorrentsArr != null && removedTorrentsArr.length() > 0
        val hasTorrentUpdates = torrentsObj != null && torrentsObj.length() > 0

        val torrentsMap: Map<String, TorrentItem> = if (!fullUpdate && !hasTorrentRemovals && !hasTorrentUpdates) {
            previous.torrents
        } else {
            val mutable = if (fullUpdate) {
                LinkedHashMap(torrentsObj?.length() ?: 16)
            } else {
                LinkedHashMap(previous.torrents)
            }
            var mutated = fullUpdate
            if (removedTorrentsArr != null) {
                for (i in 0 until removedTorrentsArr.length()) {
                    val hash = removedTorrentsArr.optString(i)
                    if (hash.isNotEmpty() && mutable.remove(hash) != null) {
                        mutated = true
                    }
                }
            }
            if (torrentsObj != null) {
                val keys = torrentsObj.keys()
                while (keys.hasNext()) {
                    val hash = keys.next()
                    val delta = torrentsObj.optJSONObject(hash) ?: continue
                    val prevItem = mutable[hash]
                    val existing = prevItem ?: TorrentItem(hash = hash)
                    val mergedItem = mergeTorrent(existing, delta)
                    if (prevItem == null || mergedItem != prevItem) {
                        mutable[hash] = mergedItem
                        mutated = true
                    }
                }
            }
            if (mutated) mutable else previous.torrents
        }

        // 2. Categories map — reuse previous map reference when unchanged
        val removedCatsArr = json.optJSONArray("categories_removed")
        val catsObj = json.optJSONObject("categories")
        val hasCatRemovals = removedCatsArr != null && removedCatsArr.length() > 0
        val hasCatUpdates = catsObj != null && catsObj.length() > 0

        val categoriesMap: Map<String, CategoryInfo> = if (!fullUpdate && !hasCatRemovals && !hasCatUpdates) {
            previous.categories
        } else {
            val mutable = if (fullUpdate) LinkedHashMap() else LinkedHashMap(previous.categories)
            if (removedCatsArr != null) {
                for (i in 0 until removedCatsArr.length()) {
                    val catName = removedCatsArr.optString(i)
                    if (catName.isNotEmpty()) mutable.remove(catName)
                }
            }
            if (catsObj != null) {
                val keys = catsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val cObj = catsObj.optJSONObject(key)
                    if (cObj != null) {
                        val existing = mutable[key] ?: CategoryInfo(name = key)
                        mutable[key] = existing.copy(
                            name = if (cObj.has("name")) cObj.optString("name", key) else existing.name,
                            savePath = if (cObj.has("savePath")) cObj.optString("savePath", "") else existing.savePath
                        )
                    }
                }
            }
            mutable
        }

        // 3. Tags set — reuse previous set reference when unchanged
        val removedTagsArr = json.optJSONArray("tags_removed")
        val addedTagsArr = json.optJSONArray("tags")
        val hasTagRemovals = removedTagsArr != null && removedTagsArr.length() > 0
        val hasTagAdds = addedTagsArr != null && addedTagsArr.length() > 0

        val tagsSet: Set<String> = if (!fullUpdate && !hasTagRemovals && !hasTagAdds) {
            previous.tags
        } else {
            val mutable = if (fullUpdate) LinkedHashSet() else LinkedHashSet(previous.tags)
            if (removedTagsArr != null) {
                for (i in 0 until removedTagsArr.length()) {
                    val tag = removedTagsArr.optString(i)
                    if (tag.isNotEmpty()) mutable.remove(tag)
                }
            }
            if (addedTagsArr != null) {
                for (i in 0 until addedTagsArr.length()) {
                    val tag = addedTagsArr.optString(i).trim()
                    if (tag.isNotEmpty()) mutable.add(tag)
                }
            }
            mutable
        }

        // 4. Server state
        val baseState = if (fullUpdate) ServerState() else previous.serverState
        val sObj = json.optJSONObject("server_state")
        val mergedServerState = if (sObj != null && sObj.length() > 0) {
            mergeServerState(baseState, sObj)
        } else {
            baseState
        }

        return previous.copy(
            rid = newRid,
            torrents = torrentsMap,
            categories = categoriesMap,
            tags = tagsSet,
            serverState = mergedServerState
        )
    }

    fun mergeTorrent(existing: TorrentItem, d: JSONObject): TorrentItem {
        if (d.length() == 0) return existing
        val parsedTags = if (d.has("tags")) {
            val rawTags = d.optString("tags", "")
            if (rawTags.isEmpty()) {
                emptyList()
            } else {
                rawTags.split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
        } else {
            existing.tags
        }

        return existing.copy(
            name = if (d.has("name")) d.optString("name", existing.name) else existing.name,
            size = if (d.has("size")) d.optLong("size", existing.size) else existing.size,
            totalSize = if (d.has("total_size")) d.optLong("total_size", existing.totalSize) else existing.totalSize,
            progress = if (d.has("progress")) d.optDouble("progress", existing.progress).coerceIn(0.0, 1.0) else existing.progress,
            dlspeed = if (d.has("dlspeed")) d.optLong("dlspeed", existing.dlspeed) else existing.dlspeed,
            upspeed = if (d.has("upspeed")) d.optLong("upspeed", existing.upspeed) else existing.upspeed,
            priority = if (d.has("priority")) d.optInt("priority", existing.priority) else existing.priority,
            numSeeds = if (d.has("num_seeds")) d.optInt("num_seeds", existing.numSeeds) else existing.numSeeds,
            numComplete = if (d.has("num_complete")) d.optInt("num_complete", existing.numComplete) else existing.numComplete,
            numLeechs = if (d.has("num_leechs")) d.optInt("num_leechs", existing.numLeechs) else existing.numLeechs,
            numIncomplete = if (d.has("num_incomplete")) d.optInt("num_incomplete", existing.numIncomplete) else existing.numIncomplete,
            ratio = if (d.has("ratio")) d.optDouble("ratio", existing.ratio) else existing.ratio,
            eta = if (d.has("eta")) d.optLong("eta", existing.eta) else existing.eta,
            state = if (d.has("state")) d.optString("state", existing.state) else existing.state,
            seqDl = if (d.has("seq_dl")) d.optBoolean("seq_dl", existing.seqDl) else existing.seqDl,
            fLPiecePrio = if (d.has("f_l_piece_prio")) d.optBoolean("f_l_piece_prio", existing.fLPiecePrio) else existing.fLPiecePrio,
            category = if (d.has("category")) d.optString("category", "") else existing.category,
            tags = parsedTags,
            superSeeding = if (d.has("super_seeding")) d.optBoolean("super_seeding", existing.superSeeding) else existing.superSeeding,
            forceStart = if (d.has("force_start")) d.optBoolean("force_start", existing.forceStart) else existing.forceStart,
            savePath = if (d.has("save_path")) d.optString("save_path", existing.savePath) else existing.savePath,
            contentPath = if (d.has("content_path")) d.optString("content_path", existing.contentPath) else existing.contentPath,
            addedOn = if (d.has("added_on")) d.optLong("added_on", existing.addedOn) else existing.addedOn,
            completionOn = if (d.has("completion_on")) d.optLong("completion_on", existing.completionOn) else existing.completionOn,
            tracker = if (d.has("tracker")) d.optString("tracker", existing.tracker) else existing.tracker,
            dlLimit = if (d.has("dl_limit")) d.optLong("dl_limit", existing.dlLimit) else existing.dlLimit,
            upLimit = if (d.has("up_limit")) d.optLong("up_limit", existing.upLimit) else existing.upLimit,
            downloaded = if (d.has("downloaded")) d.optLong("downloaded", existing.downloaded) else existing.downloaded,
            uploaded = if (d.has("uploaded")) d.optLong("uploaded", existing.uploaded) else existing.uploaded,
            downloadedSession = if (d.has("downloaded_session")) d.optLong("downloaded_session", existing.downloadedSession) else existing.downloadedSession,
            uploadedSession = if (d.has("uploaded_session")) d.optLong("uploaded_session", existing.uploadedSession) else existing.uploadedSession,
            amountLeft = if (d.has("amount_left")) d.optLong("amount_left", existing.amountLeft) else existing.amountLeft,
            completed = if (d.has("completed")) d.optLong("completed", existing.completed) else existing.completed,
            ratioLimit = if (d.has("ratio_limit")) d.optDouble("ratio_limit", existing.ratioLimit) else existing.ratioLimit,
            seedingTimeLimit = if (d.has("seeding_time_limit")) d.optInt("seeding_time_limit", existing.seedingTimeLimit) else existing.seedingTimeLimit,
            autoTmm = if (d.has("auto_tmm")) d.optBoolean("auto_tmm", existing.autoTmm) else existing.autoTmm,
            timeActive = if (d.has("time_active")) d.optLong("time_active", existing.timeActive) else existing.timeActive,
            availability = if (d.has("availability")) d.optDouble("availability", existing.availability) else existing.availability,
            magnetUri = if (d.has("magnet_uri")) d.optString("magnet_uri", existing.magnetUri) else existing.magnetUri
        )
    }

    private fun mergeServerState(existing: ServerState, s: JSONObject): ServerState {
        return existing.copy(
            dlInfoSpeed = if (s.has("dl_info_speed")) s.optLong("dl_info_speed", existing.dlInfoSpeed) else existing.dlInfoSpeed,
            upInfoSpeed = if (s.has("up_info_speed")) s.optLong("up_info_speed", existing.upInfoSpeed) else existing.upInfoSpeed,
            dlInfoData = if (s.has("dl_info_data")) s.optLong("dl_info_data", existing.dlInfoData) else existing.dlInfoData,
            upInfoData = if (s.has("up_info_data")) s.optLong("up_info_data", existing.upInfoData) else existing.upInfoData,
            alltimeDl = if (s.has("alltime_dl")) s.optLong("alltime_dl", existing.alltimeDl) else existing.alltimeDl,
            alltimeUl = if (s.has("alltime_ul")) s.optLong("alltime_ul", existing.alltimeUl) else existing.alltimeUl,
            dlRateLimit = if (s.has("dl_rate_limit")) s.optLong("dl_rate_limit", existing.dlRateLimit) else existing.dlRateLimit,
            upRateLimit = if (s.has("up_rate_limit")) s.optLong("up_rate_limit", existing.upRateLimit) else existing.upRateLimit,
            useAltSpeedLimits = if (s.has("use_alt_speed_limits")) s.optBoolean("use_alt_speed_limits", existing.useAltSpeedLimits) else existing.useAltSpeedLimits,
            connectionStatus = if (s.has("connection_status")) s.optString("connection_status", existing.connectionStatus) else existing.connectionStatus,
            dhtNodes = if (s.has("dht_nodes")) s.optInt("dht_nodes", existing.dhtNodes) else existing.dhtNodes,
            freeSpaceOnDisk = if (s.has("free_space_on_disk")) s.optLong("free_space_on_disk", existing.freeSpaceOnDisk) else existing.freeSpaceOnDisk,
            globalRatio = if (s.has("global_ratio")) s.optString("global_ratio", existing.globalRatio) else existing.globalRatio,
            totalPeerConnections = if (s.has("total_peer_connections")) s.optInt("total_peer_connections", existing.totalPeerConnections) else existing.totalPeerConnections,
            queuedIoJobs = if (s.has("queued_io_jobs")) s.optInt("queued_io_jobs", existing.queuedIoJobs) else existing.queuedIoJobs,
            readCacheHits = if (s.has("read_cache_hits")) s.optString("read_cache_hits", existing.readCacheHits) else existing.readCacheHits,
            totalWastedSession = if (s.has("total_wasted_session")) s.optLong("total_wasted_session", existing.totalWastedSession) else existing.totalWastedSession,
            refreshIntervalMs = if (s.has("refresh_interval")) s.optInt("refresh_interval", existing.refreshIntervalMs) else existing.refreshIntervalMs
        )
    }

    fun parseFiles(arr: JSONArray): List<TorrentFileItem> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                TorrentFileItem(
                    index = o.optInt("index", i),
                    name = o.optString("name", "File $i"),
                    size = o.optLong("size", 0L),
                    progress = o.optDouble("progress", 0.0).coerceIn(0.0, 1.0),
                    priority = o.optInt("priority", 1),
                    isSeed = o.optBoolean("is_seed", false),
                    availability = o.optDouble("availability", 0.0)
                )
            )
        }
    }

    fun parseTrackers(arr: JSONArray): List<TrackerItem> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                TrackerItem(
                    url = o.optString("url", ""),
                    status = o.optInt("status", 0),
                    tier = o.optInt("tier", 0),
                    numPeers = o.optInt("num_peers", 0),
                    numSeeds = o.optInt("num_seeds", 0),
                    numLeeches = o.optInt("num_leeches", 0),
                    numDownloaded = o.optInt("num_downloaded", 0),
                    msg = o.optString("msg", "")
                )
            )
        }
    }

    fun parsePeers(obj: JSONObject): List<PeerItem> {
        val peersObj = obj.optJSONObject("peers") ?: return emptyList()
        return buildList(peersObj.length()) {
            val keys = peersObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val p = peersObj.optJSONObject(key) ?: continue
                add(
                    PeerItem(
                        key = key,
                        ip = p.optString("ip", key.substringBefore(":")),
                        port = p.optInt("port", 0),
                        country = p.optString("country", ""),
                        countryCode = p.optString("country_code", ""),
                        client = p.optString("client", ""),
                        progress = p.optDouble("progress", 0.0).coerceIn(0.0, 1.0),
                        dlSpeed = p.optLong("dl_speed", 0L),
                        upSpeed = p.optLong("up_speed", 0L),
                        downloaded = p.optLong("downloaded", 0L),
                        uploaded = p.optLong("uploaded", 0L),
                        flags = p.optString("flags", "")
                    )
                )
            }
        }
    }

    fun parseProperties(o: JSONObject): TorrentProperties = TorrentProperties(
        savePath = o.optString("save_path", ""),
        creationDate = o.optLong("creation_date", 0L),
        pieceSize = o.optLong("piece_size", 0L),
        comment = o.optString("comment", ""),
        totalWasted = o.optLong("total_wasted", 0L),
        totalUploaded = o.optLong("total_uploaded", 0L),
        totalDownloaded = o.optLong("total_downloaded", 0L),
        upLimit = o.optLong("up_limit", 0L),
        dlLimit = o.optLong("dl_limit", 0L),
        timeElapsed = o.optLong("time_elapsed", 0L),
        seedingTime = o.optLong("seeding_time", 0L),
        nbConnections = o.optInt("nb_connections", 0),
        nbConnectionsLimit = o.optInt("nb_connections_limit", 0),
        shareRatio = o.optDouble("share_ratio", 0.0),
        additionDate = o.optLong("addition_date", 0L),
        completionDate = o.optLong("completion_date", 0L),
        createdBy = o.optString("created_by", ""),
        dlSpeedAvg = o.optLong("dl_speed_avg", 0L),
        upSpeedAvg = o.optLong("up_speed_avg", 0L),
        piecesHave = o.optInt("pieces_have", 0),
        piecesNum = o.optInt("pieces_num", 0)
    )

    fun parsePieceStates(arr: JSONArray): List<Int> = IntArray(arr.length()) { arr.optInt(it, 0) }.toList()

    fun parseLogs(arr: JSONArray): List<LogEntry> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                LogEntry(
                    id = o.optInt("id", i),
                    message = o.optString("message", ""),
                    timestamp = o.optLong("timestamp", 0L),
                    type = o.optInt("type", 1)
                )
            )
        }
    }

    fun parseSearchPlugins(arr: JSONArray): List<SearchPluginItem> = buildList(arr.length()) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
                SearchPluginItem(
                    name = o.optString("name", ""),
                    fullName = o.optString("fullName", o.optString("name", "")),
                    enabled = o.optBoolean("enabled", true),
                    version = o.optString("version", ""),
                    url = o.optString("url", "")
                )
            )
        }
    }

    fun parseSearchResults(obj: JSONObject): List<SearchResultItem> {
        val arr = obj.optJSONArray("results") ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SearchResultItem(
                        fileName = o.optString("fileName", "Unknown"),
                        fileUrl = o.optString("fileUrl", ""),
                        fileSize = o.optLong("fileSize", 0L),
                        nbSeeders = o.optInt("nbSeeders", 0),
                        nbLeechers = o.optInt("nbLeechers", 0),
                        siteUrl = o.optString("siteUrl", ""),
                        descrLink = o.optString("descrLink", "")
                    )
                )
            }
        }
    }

    fun parseRssArticles(root: JSONObject): Pair<List<String>, List<RssArticleItem>> {
        val feedPaths = mutableListOf<String>()
        val articles = mutableListOf<RssArticleItem>()

        fun walk(prefix: String, node: JSONObject) {
            val keys = node.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val child = node.optJSONObject(key) ?: continue
                val currentPath = if (prefix.isEmpty()) key else "$prefix\\$key"
                if (child.has("articles") || child.has("url")) {
                    feedPaths.add(currentPath)
                    val artArr = child.optJSONArray("articles")
                    if (artArr != null) {
                        for (i in 0 until artArr.length()) {
                            val a = artArr.optJSONObject(i) ?: continue
                            val torrentUrl = a.optString("torrentURL").ifBlank { a.optString("link") }
                            articles.add(
                                RssArticleItem(
                                    id = a.optString("id", "$currentPath-$i"),
                                    feedName = currentPath,
                                    title = a.optString("title", "Untitled"),
                                    torrentUrl = torrentUrl,
                                    link = a.optString("link", ""),
                                    date = a.optString("date", ""),
                                    isRead = a.optBoolean("isRead", false)
                                )
                            )
                        }
                    }
                } else {
                    walk(currentPath, child)
                }
            }
        }
        walk("", root)
        return feedPaths to articles
    }

    fun parseBuildInfo(o: JSONObject): QbitBuildInfo = QbitBuildInfo(
        qt = o.optString("qt", ""),
        libtorrent = o.optString("libtorrent", ""),
        boost = o.optString("boost", ""),
        openssl = o.optString("openssl", ""),
        zlib = o.optString("zlib", ""),
        bitness = o.optInt("bitness", 64)
    )

    fun parseRemotePreferences(o: JSONObject): RemoteQbitPreferences = RemoteQbitPreferences(
        savePath = o.optString("save_path", ""),
        tempPathEnabled = o.optBoolean("temp_path_enabled", false),
        tempPath = o.optString("temp_path", ""),
        preallocateAll = o.optBoolean("preallocate_all", false),
        incompleteFilesExt = o.optBoolean("incomplete_files_ext", true),
        autoTmmEnabled = o.optBoolean("auto_tmm_enabled", false),
        startPausedEnabled = o.optBoolean("start_paused_enabled", o.optBoolean("add_stopped_enabled", false)),
        createSubfolderEnabled = o.optBoolean("create_subfolder_enabled", true),
        dlLimit = o.optLong("dl_limit", 0L),
        upLimit = o.optLong("up_limit", 0L),
        altDlLimit = o.optLong("alt_dl_limit", 0L),
        altUpLimit = o.optLong("alt_up_limit", 0L),
        schedulerEnabled = o.optBoolean("scheduler_enabled", false),
        scheduleFromHour = o.optInt("schedule_from_hour", 8),
        scheduleFromMin = o.optInt("schedule_from_min", 0),
        scheduleToHour = o.optInt("schedule_to_hour", 20),
        scheduleToMin = o.optInt("schedule_to_min", 0),
        schedulerDays = o.optInt("scheduler_days", 0),
        limitUtpRate = o.optBoolean("limit_utp_rate", true),
        limitTcpOverhead = o.optBoolean("limit_tcp_overhead", false),
        limitLanPeers = o.optBoolean("limit_lan_peers", true),
        dht = o.optBoolean("dht", true),
        pex = o.optBoolean("pex", true),
        lsd = o.optBoolean("lsd", true),
        encryption = o.optInt("encryption", 0),
        anonymousMode = o.optBoolean("anonymous_mode", false),
        queueingEnabled = o.optBoolean("queueing_enabled", true),
        maxActiveDownloads = o.optInt("max_active_downloads", 5),
        maxActiveUploads = o.optInt("max_active_uploads", 5),
        maxActiveTorrents = o.optInt("max_active_torrents", 10),
        dontCountSlowTorrents = o.optBoolean("dont_count_slow_torrents", false),
        maxRatioEnabled = o.optBoolean("max_ratio_enabled", false),
        maxRatio = o.optDouble("max_ratio", 2.0),
        maxSeedingTimeEnabled = o.optBoolean("max_seeding_time_enabled", false),
        maxSeedingTime = o.optInt("max_seeding_time", 1440),
        maxRatioAct = o.optInt("max_ratio_act", 0),
        listenPort = o.optInt("listen_port", 6881),
        upnp = o.optBoolean("upnp", true),
        maxConnec = o.optInt("max_connec", 500),
        maxConnecPerTorrent = o.optInt("max_connec_per_torrent", 100),
        maxUploads = o.optInt("max_uploads", 20),
        maxUploadsPerTorrent = o.optInt("max_uploads_per_torrent", 4),
        webUiPort = o.optInt("web_ui_port", 8080),
        webUiSessionTimeout = o.optInt("web_ui_session_timeout", 3600),
        bypassLocalAuth = o.optBoolean("bypass_local_auth", false),
        webUiCsrfProtection = o.optBoolean("web_ui_csrf_protection_enabled", true),
        webUiHostHeaderValidation = o.optBoolean("web_ui_host_header_validation_enabled", true)
    )

    fun encodeRemotePreferencesPatch(p: RemoteQbitPreferences): JSONObject = JSONObject().apply {
        put("save_path", p.savePath)
        put("temp_path_enabled", p.tempPathEnabled)
        put("temp_path", p.tempPath)
        put("preallocate_all", p.preallocateAll)
        put("incomplete_files_ext", p.incompleteFilesExt)
        put("auto_tmm_enabled", p.autoTmmEnabled)
        put("start_paused_enabled", p.startPausedEnabled)
        put("add_stopped_enabled", p.startPausedEnabled)
        put("dl_limit", p.dlLimit)
        put("up_limit", p.upLimit)
        put("alt_dl_limit", p.altDlLimit)
        put("alt_up_limit", p.altUpLimit)
        put("scheduler_enabled", p.schedulerEnabled)
        put("schedule_from_hour", p.scheduleFromHour)
        put("schedule_from_min", p.scheduleFromMin)
        put("schedule_to_hour", p.scheduleToHour)
        put("schedule_to_min", p.scheduleToMin)
        put("scheduler_days", p.schedulerDays)
        put("limit_utp_rate", p.limitUtpRate)
        put("limit_tcp_overhead", p.limitTcpOverhead)
        put("limit_lan_peers", p.limitLanPeers)
        put("dht", p.dht)
        put("pex", p.pex)
        put("lsd", p.lsd)
        put("encryption", p.encryption)
        put("anonymous_mode", p.anonymousMode)
        put("queueing_enabled", p.queueingEnabled)
        put("max_active_downloads", p.maxActiveDownloads)
        put("max_active_uploads", p.maxActiveUploads)
        put("max_active_torrents", p.maxActiveTorrents)
        put("dont_count_slow_torrents", p.dontCountSlowTorrents)
        put("max_ratio_enabled", p.maxRatioEnabled)
        put("max_ratio", p.maxRatio)
        put("max_seeding_time_enabled", p.maxSeedingTimeEnabled)
        put("max_seeding_time", p.maxSeedingTime)
        put("max_ratio_act", p.maxRatioAct)
        put("listen_port", p.listenPort)
        put("upnp", p.upnp)
        put("max_connec", p.maxConnec)
        put("max_connec_per_torrent", p.maxConnecPerTorrent)
        put("max_uploads", p.maxUploads)
        put("max_uploads_per_torrent", p.maxUploadsPerTorrent)
        put("web_ui_session_timeout", p.webUiSessionTimeout)
        put("bypass_local_auth", p.bypassLocalAuth)
        put("web_ui_csrf_protection_enabled", p.webUiCsrfProtection)
        put("web_ui_host_header_validation_enabled", p.webUiHostHeaderValidation)
    }
}
