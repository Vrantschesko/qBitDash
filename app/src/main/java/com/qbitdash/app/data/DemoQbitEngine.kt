package com.qbitdash.app.data

import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.CategoryInfo
import com.qbitdash.app.model.ComputerOverview
import com.qbitdash.app.model.LogEntry
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.PeerItem
import com.qbitdash.app.model.QbitBuildInfo
import com.qbitdash.app.model.RemoteQbitPreferences
import com.qbitdash.app.model.RssArticleItem
import com.qbitdash.app.model.SearchPluginItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.ServerState
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.model.TrackerItem
import com.qbitdash.app.util.FormatUtils
import kotlin.random.Random

/**
 * Interactive simulated qBittorrent server so users can explore the full Android dashboard,
 * speed graphs, notification tray speeds, magnet link adding, and settings before or alongside PC setup.
 */
class DemoQbitEngine(private val variant: Int = 0) {

    private var tick = 0
    private val dlTargetByHash = mutableMapOf<String, Long>()
    private val upTargetByHash = mutableMapOf<String, Long>()
    var simulateOffline: Boolean = false
    private var altSpeedMode: Boolean = false
    private var prefs = RemoteQbitPreferences(
        savePath = if (variant == 0) "D:\\Downloads\\Torrents" else "/mnt/nas_pool/torrents",
        tempPathEnabled = true,
        tempPath = if (variant == 0) "D:\\Downloads\\Incomplete" else "/mnt/nas_pool/incomplete",
        dlLimit = 0L,
        upLimit = 0L,
        altDlLimit = 5_242_880L,
        altUpLimit = 1_048_576L,
        listenPort = if (variant == 0) 51413 else 58810
    )

    private val categories = linkedMapOf(
        "Linux ISOs" to CategoryInfo("Linux ISOs", "D:\\Downloads\\ISOs"),
        "Media" to CategoryInfo("Media", "E:\\Media\\Library"),
        "Software" to CategoryInfo("Software", "D:\\Downloads\\Software"),
        "Backups" to CategoryInfo("Backups", "F:\\Backups")
    )

    private val tags = linkedSetOf("fiber", "nvme", "pinned", "4k", "open-source")

    private val torrents = linkedMapOf<String, TorrentItem>()
    private val filePriorities = mutableMapOf<Pair<String, Int>, Int>()

    init {
        val now = System.currentTimeMillis() / 1000L
        listOf(
            TorrentItem(
                hash = "a1b2c3d4e5f60718293a4b5c6d7e8f9011223344",
                name = "Ubuntu-24.04.2-Desktop-amd64.iso",
                size = 5_184_673_792L,
                totalSize = 5_184_673_792L,
                progress = 0.68,
                dlspeed = 36_400_000L,
                upspeed = 4_850_000L,
                priority = 1,
                numSeeds = 84,
                numComplete = 612,
                numLeechs = 29,
                numIncomplete = 95,
                ratio = 0.42,
                eta = 46L,
                state = "downloading",
                category = "Linux ISOs",
                tags = listOf("open-source", "nvme"),
                savePath = "D:\\Downloads\\ISOs",
                addedOn = now - 640L,
                tracker = "https://torrent.ubuntu.com/announce",
                downloaded = 3_525_578_178L,
                uploaded = 1_480_742_834L,
                amountLeft = 1_659_095_614L,
                availability = 42.5,
                magnetUri = "magnet:?xt=urn:btih:a1b2c3d4e5f60718293a4b5c6d7e8f9011223344&dn=Ubuntu-24.04.2-Desktop-amd64.iso"
            ),
            TorrentItem(
                hash = "b2c3d4e5f60718293a4b5c6d7e8f901122334455",
                name = "Blender-4.3-Open-Movie-Assets-Pack",
                size = 14_820_000_000L,
                totalSize = 14_820_000_000L,
                progress = 0.34,
                dlspeed = 18_900_000L,
                upspeed = 2_150_000L,
                priority = 2,
                numSeeds = 39,
                numComplete = 180,
                numLeechs = 14,
                numIncomplete = 44,
                ratio = 0.19,
                eta = 515L,
                state = "downloading",
                seqDl = true,
                fLPiecePrio = true,
                category = "Media",
                tags = listOf("4k", "fiber"),
                savePath = "E:\\Media\\Library",
                addedOn = now - 1800L,
                tracker = "https://tracker.blender.org/announce",
                downloaded = 5_038_800_000L,
                uploaded = 957_372_000L,
                amountLeft = 9_781_200_000L,
                availability = 18.2,
                magnetUri = "magnet:?xt=urn:btih:b2c3d4e5f60718293a4b5c6d7e8f901122334455&dn=Blender-4.3-Open-Movie-Assets-Pack"
            ),
            TorrentItem(
                hash = "c3d4e5f60718293a4b5c6d7e8f90112233445566",
                name = "Debian-12.9.0-arm64-DVD-1.iso",
                size = 3_992_977_408L,
                totalSize = 3_992_977_408L,
                progress = 1.0,
                dlspeed = 0L,
                upspeed = 9_420_000L,
                priority = 0,
                numSeeds = 0,
                numComplete = 410,
                numLeechs = 18,
                numIncomplete = 37,
                ratio = 3.84,
                eta = 8640000L,
                state = "uploading",
                category = "Linux ISOs",
                tags = listOf("open-source", "pinned"),
                savePath = "D:\\Downloads\\ISOs",
                addedOn = now - 86400L * 4,
                completionOn = now - 86400L * 4 + 320L,
                tracker = "http://bttracker.debian.org:6969/announce",
                downloaded = 3_992_977_408L,
                uploaded = 15_333_033_246L,
                amountLeft = 0L,
                availability = 1.0,
                magnetUri = "magnet:?xt=urn:btih:c3d4e5f60718293a4b5c6d7e8f90112233445566&dn=Debian-12.9.0-arm64-DVD-1.iso"
            ),
            TorrentItem(
                hash = "d4e5f60718293a4b5c6d7e8f9011223344556677",
                name = "ArchLinux-2026.12.01-x86_64.iso",
                size = 1_184_890_880L,
                totalSize = 1_184_890_880L,
                progress = 1.0,
                dlspeed = 0L,
                upspeed = 3_120_000L,
                priority = 0,
                numSeeds = 0,
                numComplete = 920,
                numLeechs = 11,
                numIncomplete = 22,
                ratio = 6.15,
                eta = 8640000L,
                state = "uploading",
                category = "Linux ISOs",
                tags = listOf("open-source"),
                savePath = "D:\\Downloads\\ISOs",
                addedOn = now - 86400L * 7,
                completionOn = now - 86400L * 7 + 90L,
                tracker = "https://tracker.archlinux.org/announce",
                downloaded = 1_184_890_880L,
                uploaded = 7_287_078_912L,
                amountLeft = 0L,
                availability = 1.0,
                magnetUri = "magnet:?xt=urn:btih:d4e5f60718293a4b5c6d7e8f9011223344556677&dn=ArchLinux-2026.12.01-x86_64.iso"
            ),
            TorrentItem(
                hash = "e5f60718293a4b5c6d7e8f901122334455667788",
                name = "KiCad-9.0-Full-3D-Footprints-Library",
                size = 6_420_000_000L,
                totalSize = 6_420_000_000L,
                progress = 0.52,
                dlspeed = 0L,
                upspeed = 0L,
                priority = 3,
                numSeeds = 12,
                numComplete = 54,
                numLeechs = 4,
                numIncomplete = 9,
                ratio = 0.11,
                eta = 8640000L,
                state = "stoppedDL",
                category = "Software",
                tags = listOf("nvme"),
                savePath = "D:\\Downloads\\Software",
                addedOn = now - 14400L,
                tracker = "https://tracker.opentrackr.org/announce",
                downloaded = 3_338_400_000L,
                uploaded = 367_224_000L,
                amountLeft = 3_081_600_000L,
                availability = 9.4,
                magnetUri = "magnet:?xt=urn:btih:e5f60718293a4b5c6d7e8f901122334455667788&dn=KiCad-9.0-Full-3D-Footprints-Library"
            )
        ).let { defaultList ->
            if (variant == 0) {
                defaultList.forEach { torrents[it.hash] = it }
            } else {
                listOf(
                    TorrentItem(
                        hash = "f1a2b3c4d5e60718293a4b5c6d7e8f9011223399",
                        name = "Proxmox-VE-8.3-1-x86_64.iso",
                        size = 1_490_000_000L,
                        totalSize = 1_490_000_000L,
                        progress = 0.81,
                        dlspeed = 52_100_000L,
                        upspeed = 8_600_000L,
                        priority = 1,
                        numSeeds = 112,
                        numComplete = 540,
                        numLeechs = 19,
                        numIncomplete = 41,
                        ratio = 0.72,
                        eta = 6L,
                        state = "downloading",
                        category = "Linux ISOs",
                        tags = listOf("pinned", "fiber"),
                        savePath = "/mnt/nas_pool/isos",
                        addedOn = now - 300L,
                        tracker = "https://enterprise.proxmox.com/announce",
                        downloaded = 1_206_900_000L,
                        uploaded = 868_968_000L,
                        amountLeft = 283_100_000L,
                        availability = 64.0,
                        magnetUri = "magnet:?xt=urn:btih:f1a2b3c4d5e60718293a4b5c6d7e8f9011223399&dn=Proxmox-VE-8.3-1-x86_64.iso"
                    ),
                    TorrentItem(
                        hash = "f2a2b3c4d5e60718293a4b5c6d7e8f9011223388",
                        name = "Tears-of-Steel-4K-Open-Movie-Master.mkv",
                        size = 24_600_000_000L,
                        totalSize = 24_600_000_000L,
                        progress = 1.0,
                        dlspeed = 0L,
                        upspeed = 19_400_000L,
                        priority = 0,
                        numComplete = 318,
                        numLeechs = 28,
                        numIncomplete = 60,
                        ratio = 9.48,
                        eta = 8640000L,
                        state = "uploading",
                        category = "Media",
                        tags = listOf("4k", "open-source"),
                        savePath = "/mnt/nas_pool/media",
                        addedOn = now - 86400L * 18,
                        completionOn = now - 86400L * 18 + 600L,
                        tracker = "https://tracker.blender.org/announce",
                        downloaded = 24_600_000_000L,
                        uploaded = 233_208_000_000L,
                        amountLeft = 0L,
                        availability = 1.0,
                        magnetUri = "magnet:?xt=urn:btih:f2a2b3c4d5e60718293a4b5c6d7e8f9011223388&dn=Tears-of-Steel-4K"
                    ),
                    TorrentItem(
                        hash = "f3a2b3c4d5e60718293a4b5c6d7e8f9011223377",
                        name = "Home-Assistant-OS-14.0-haos_ova.qcow2.xz",
                        size = 612_000_000L,
                        totalSize = 612_000_000L,
                        progress = 1.0,
                        dlspeed = 0L,
                        upspeed = 4_900_000L,
                        priority = 0,
                        numComplete = 412,
                        numLeechs = 9,
                        numIncomplete = 16,
                        ratio = 4.12,
                        eta = 8640000L,
                        state = "uploading",
                        category = "Backups",
                        tags = listOf("open-source"),
                        savePath = "/mnt/nas_pool/vm",
                        addedOn = now - 86400L * 6,
                        completionOn = now - 86400L * 6 + 60L,
                        tracker = "https://tracker.opentrackr.org/announce",
                        downloaded = 612_000_000L,
                        uploaded = 2_521_440_000L,
                        amountLeft = 0L,
                        availability = 1.0,
                        magnetUri = "magnet:?xt=urn:btih:f3a2b3c4d5e60718293a4b5c6d7e8f9011223377&dn=Home-Assistant-OS-14.0"
                    )
                ).forEach { torrents[it.hash] = it }
            }
        }
    }

    @Synchronized
    fun nextSnapshot(previous: MainDataSnapshot): MainDataSnapshot {
        if (simulateOffline) {
            throw IllegalStateException("Simulated PC Offline mode is active (disable in Server menu)")
        }
        tick++
        val speedCapFactor = if (altSpeedMode) 0.14 else 1.0
        val activeDlCap = if (altSpeedMode) prefs.altDlLimit else prefs.dlLimit
        val activeUpCap = if (altSpeedMode) prefs.altUpLimit else prefs.upLimit

        var totalDl = 0L
        var totalUp = 0L

        val updatedTorrents = torrents.mapValues { (_, t) ->
            when {
                t.state == "downloading" || t.state == "forcedDL" -> {
                    val nominalDl = dlTargetByHash.getOrPut(t.hash) { t.dlspeed.coerceAtLeast(18_000_000L) }
                    val nextTarget = if (Random.nextFloat() < 0.12f) {
                        val factor = Random.nextDouble(0.55, 1.45)
                        (nominalDl * factor).toLong().coerceIn(4_500_000L, 42_000_000L)
                    } else {
                        nominalDl
                    }
                    dlTargetByHash[t.hash] = nextTarget

                    val prevDl = t.dlspeed.coerceAtLeast(3_000_000L)
                    val smoothedDl = (prevDl * 0.68 + nextTarget * 0.32)
                    val microJitter = Random.nextDouble(0.86, 1.14)
                    val chokeDip = if (Random.nextFloat() < 0.08f) Random.nextDouble(0.45, 0.78) else 1.0
                    var baseDl = (smoothedDl * microJitter * chokeDip * speedCapFactor).toLong().coerceAtLeast(450_000L)
                    if (activeDlCap > 0L) {
                        baseDl = baseDl.coerceAtMost((activeDlCap * Random.nextDouble(0.93, 0.99)).toLong().coerceAtLeast(64_000L))
                    }

                    val nominalUp = upTargetByHash.getOrPut(t.hash) { t.upspeed.coerceAtLeast(2_200_000L) }
                    val upTarget = if (Random.nextFloat() < 0.14f) {
                        (nominalUp * Random.nextDouble(0.50, 1.55)).toLong().coerceIn(500_000L, 6_500_000L)
                    } else {
                        nominalUp
                    }
                    upTargetByHash[t.hash] = upTarget
                    val prevUp = t.upspeed.coerceAtLeast(500_000L)
                    var baseUp = ((prevUp * 0.65 + upTarget * 0.35) * Random.nextDouble(0.84, 1.16) * speedCapFactor)
                        .toLong().coerceAtLeast(120_000L)
                    if (activeUpCap > 0L) {
                        baseUp = baseUp.coerceAtMost((activeUpCap * Random.nextDouble(0.92, 0.99)).toLong().coerceAtLeast(32_000L))
                    }
                    val newlyDownloaded = (t.downloaded + baseDl * 2).coerceAtMost(t.size)
                    val nextProgress = (newlyDownloaded.toDouble() / t.size.coerceAtLeast(1L)).coerceIn(0.0, 1.0)
                    val left = (t.size - newlyDownloaded).coerceAtLeast(0L)
                    val finishedNow = nextProgress >= 1.0
                    val nextState = if (finishedNow) "uploading" else t.state
                    val nextDl = if (finishedNow) 0L else baseDl
                    totalDl += nextDl
                    totalUp += baseUp
                    t.copy(
                        dlspeed = nextDl,
                        upspeed = baseUp,
                        downloaded = newlyDownloaded,
                        uploaded = t.uploaded + baseUp * 2,
                        progress = nextProgress,
                        amountLeft = left,
                        eta = if (finishedNow || nextDl <= 0L) 8640000L else (left / nextDl).coerceAtLeast(1L),
                        state = nextState,
                        completionOn = if (finishedNow && t.completionOn == 0L) System.currentTimeMillis() / 1000L else t.completionOn,
                        ratio = (t.uploaded + baseUp * 2).toDouble() / newlyDownloaded.coerceAtLeast(1L)
                    )
                }
                t.state == "uploading" || t.state == "forcedUP" -> {
                    val nominalUp = upTargetByHash.getOrPut(t.hash) { t.upspeed.coerceAtLeast(3_200_000L) }
                    val upTarget = if (Random.nextFloat() < 0.14f) {
                        (nominalUp * Random.nextDouble(0.45, 1.65)).toLong().coerceIn(700_000L, 9_500_000L)
                    } else {
                        nominalUp
                    }
                    upTargetByHash[t.hash] = upTarget
                    val prevUp = t.upspeed.coerceAtLeast(700_000L)
                    val burst = if (Random.nextFloat() < 0.07f) Random.nextDouble(1.18, 1.40) else 1.0
                    val dip = if (Random.nextFloat() < 0.09f) Random.nextDouble(0.45, 0.78) else 1.0
                    var nextUp = ((prevUp * 0.66 + upTarget * 0.34) * Random.nextDouble(0.85, 1.15) * burst * dip * speedCapFactor)
                        .toLong().coerceAtLeast(180_000L)
                    if (activeUpCap > 0L) {
                        nextUp = nextUp.coerceAtMost((activeUpCap * Random.nextDouble(0.92, 0.99)).toLong().coerceAtLeast(32_000L))
                    }
                    totalUp += nextUp
                    val newUploaded = t.uploaded + nextUp * 2
                    t.copy(
                        dlspeed = 0L,
                        upspeed = nextUp,
                        uploaded = newUploaded,
                        ratio = newUploaded.toDouble() / t.size.coerceAtLeast(1L)
                    )
                }
                else -> t.copy(dlspeed = 0L, upspeed = 0L)
            }
        }
        torrents.clear()
        torrents.putAll(updatedTorrents)

        val prevServer = previous.serverState
        val nextServer = ServerState(
            dlInfoSpeed = totalDl,
            upInfoSpeed = totalUp,
            dlInfoData = (prevServer.dlInfoData.coerceAtLeast(18_400_000_000L)) + totalDl * 2,
            upInfoData = (prevServer.upInfoData.coerceAtLeast(9_200_000_000L)) + totalUp * 2,
            alltimeDl = 2_845_120_000_000L + tick * 25_000_000L,
            alltimeUl = 6_412_890_000_000L + tick * 12_000_000L,
            dlRateLimit = if (altSpeedMode) prefs.altDlLimit else prefs.dlLimit,
            upRateLimit = if (altSpeedMode) prefs.altUpLimit else prefs.upLimit,
            useAltSpeedLimits = altSpeedMode,
            connectionStatus = "connected",
            dhtNodes = (if (variant == 0) 482 else 718) + (tick % 19),
            freeSpaceOnDisk = if (variant == 0) 614_280_000_000L else 4_218_900_000_000L,
            globalRatio = if (variant == 0) "2.25" else "6.84",
            totalPeerConnections = updatedTorrents.values.sumOf { it.numSeeds + it.numLeechs },
            readCacheHits = if (variant == 0) "94.2%" else "98.1%"
        )

        return previous.copy(
            rid = previous.rid + 1,
            torrents = torrents.toMap(),
            categories = categories.toMap(),
            tags = tags.toSet(),
            serverState = nextServer,
            appVersion = if (variant == 0) "v5.0.3 (Demo PC)" else "v5.0.3 (Demo Linux NAS)",
            webApiVersion = "2.11.2",
            connectedUrl = if (variant == 0) "demo://home-desktop-pc:8080" else "demo://100.92.18.4:8080",
            usingFallbackUrl = variant != 0,
            isOnline = true,
            lastUpdatedMs = System.currentTimeMillis(),
            lastError = null,
            consecutiveFailures = 0
        )
    }

    @Synchronized
    fun pause(hashes: List<String>) {
        val target = if (hashes.contains("all")) torrents.keys.toList() else hashes
        target.forEach { h ->
            torrents[h]?.let { t ->
                torrents[h] = t.copy(
                    state = if (t.progress >= 1.0) "stoppedUP" else "stoppedDL",
                    dlspeed = 0L,
                    upspeed = 0L
                )
            }
        }
    }

    @Synchronized
    fun resume(hashes: List<String>, force: Boolean = false) {
        val target = if (hashes.contains("all")) torrents.keys.toList() else hashes
        target.forEach { h ->
            torrents[h]?.let { t ->
                val nextState = when {
                    t.progress >= 1.0 -> if (force) "forcedUP" else "uploading"
                    else -> if (force) "forcedDL" else "downloading"
                }
                torrents[h] = t.copy(
                    state = nextState,
                    forceStart = force,
                    dlspeed = if (t.progress < 1.0) 21_500_000L else 0L,
                    upspeed = 3_400_000L
                )
            }
        }
    }

    @Synchronized
    fun delete(hashes: List<String>) {
        if (hashes.contains("all")) torrents.clear() else hashes.forEach { torrents.remove(it) }
    }

    @Synchronized
    fun addTorrent(req: AddTorrentRequest) {
        val lines = req.urls.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val namesToAdd = mutableListOf<Pair<String, String>>()
        lines.forEach { line ->
            val parsed = FormatUtils.parseMagnetUri(line)
            val title = req.rename.ifBlank {
                parsed?.displayName ?: line.substringAfterLast('/').substringBefore('?').ifBlank { "Magnet-Download-${Random.nextInt(100, 999)}" }
            }
            namesToAdd.add(title to line)
        }
        req.torrentFiles.forEach { (fileName, _) ->
            val clean = req.rename.ifBlank { fileName.removeSuffix(".torrent") }
            namesToAdd.add(clean to "magnet:?xt=urn:btih:${Random.nextBytes(20).joinToString("") { "%02x".format(it) }}&dn=$clean")
        }
        if (namesToAdd.isEmpty()) return

        val now = System.currentTimeMillis() / 1000L
        namesToAdd.forEach { (title, uri) ->
            val hash = Random.nextBytes(20).joinToString("") { "%02x".format(it) }
            val size = Random.nextLong(850_000_000L, 12_500_000_000L)
            torrents[hash] = TorrentItem(
                hash = hash,
                name = title,
                size = size,
                totalSize = size,
                progress = 0.01,
                dlspeed = if (req.startPaused) 0L else 24_800_000L,
                upspeed = if (req.startPaused) 0L else 1_200_000L,
                priority = torrents.size + 1,
                numSeeds = 48,
                numComplete = 215,
                numLeechs = 16,
                numIncomplete = 32,
                eta = 240L,
                state = if (req.startPaused) "stoppedDL" else "downloading",
                seqDl = req.sequentialDownload,
                fLPiecePrio = req.firstLastPiecePrio,
                category = req.category,
                tags = req.tags,
                savePath = req.savePath.ifBlank { categories[req.category]?.savePath ?: prefs.savePath },
                addedOn = now,
                amountLeft = size,
                dlLimit = req.dlLimitBytesPerSec,
                upLimit = req.upLimitBytesPerSec,
                magnetUri = uri
            )
            tags.addAll(req.tags)
        }
    }

    @Synchronized
    fun toggleAltSpeed() {
        altSpeedMode = !altSpeedMode
    }

    @Synchronized
    fun setGlobalLimits(dlBytes: Long, upBytes: Long) {
        if (altSpeedMode) {
            prefs = prefs.copy(altDlLimit = dlBytes, altUpLimit = upBytes)
        } else {
            prefs = prefs.copy(dlLimit = dlBytes, upLimit = upBytes)
        }
    }

    @Synchronized
    fun updateTorrentField(hashes: List<String>, transform: (TorrentItem) -> TorrentItem) {
        hashes.forEach { h ->
            torrents[h]?.let { torrents[h] = transform(it) }
        }
    }

    @Synchronized
    fun createCategory(name: String, savePath: String) {
        categories[name] = CategoryInfo(name, savePath)
    }

    @Synchronized
    fun removeCategory(name: String) {
        categories.remove(name)
    }

    @Synchronized
    fun createTags(newTags: List<String>) {
        tags.addAll(newTags.filter { it.isNotBlank() })
    }

    @Synchronized
    fun deleteTags(toRemove: List<String>) {
        tags.removeAll(toRemove.toSet())
    }

    @Synchronized
    fun getFiles(hash: String): List<TorrentFileItem> {
        val t = torrents[hash] ?: return emptyList()
        return listOf(
            TorrentFileItem(
                index = 0,
                name = "${t.name}/${t.name}.mkv",
                size = (t.size * 0.92).toLong(),
                progress = t.progress,
                priority = filePriorities[hash to 0] ?: 1,
                availability = t.availability
            ),
            TorrentFileItem(
                index = 1,
                name = "${t.name}/README-Verification.txt",
                size = (t.size * 0.01).toLong().coerceAtLeast(4096L),
                progress = 1.0,
                priority = filePriorities[hash to 1] ?: 6,
                availability = 1.0
            ),
            TorrentFileItem(
                index = 2,
                name = "${t.name}/Sample-Extras.mp4",
                size = (t.size * 0.07).toLong(),
                progress = (t.progress * 0.8).coerceIn(0.0, 1.0),
                priority = filePriorities[hash to 2] ?: 1,
                availability = t.availability
            )
        )
    }

    @Synchronized
    fun setFilePriority(hash: String, indices: List<Int>, priority: Int) {
        indices.forEach { idx -> filePriorities[hash to idx] = priority }
    }

    fun getTrackers(hash: String): List<TrackerItem> {
        val t = torrents[hash]
        return listOf(
            TrackerItem(t?.tracker?.ifBlank { "https://tracker.opentrackr.org/announce" } ?: "", 2, 0, 64, 180, 22, 1450, "Working"),
            TrackerItem("udp://open.stealth.si:80/announce", 2, 1, 41, 95, 14, 820, "Working"),
            TrackerItem("** [DHT] **", 2, -1, 38, 0, 0, 0, ""),
            TrackerItem("** [PeX] **", 2, -1, 24, 0, 0, 0, "")
        )
    }

    fun getPeers(hash: String): List<PeerItem> {
        val t = torrents[hash]
        if (t == null || t.isPausedOrStopped) return emptyList()
        return listOf(
            PeerItem("185.125.190.42:51413", "185.125.190.42", 51413, "Germany", "DE", "qBittorrent/5.0.3", 1.0, (t.dlspeed * 0.45).toLong(), 0L, 840_000_000L, 12_000_000L, "D E H"),
            PeerItem("91.189.91.48:6881", "91.189.91.48", 6881, "Netherlands", "NL", "Transmission/4.0.6", 1.0, (t.dlspeed * 0.35).toLong(), (t.upspeed * 0.30).toLong(), 620_000_000L, 45_000_000L, "D U E"),
            PeerItem("149.56.23.11:44210", "149.56.23.11", 44210, "Canada", "CA", "libtorrent/2.0.10", 0.64, (t.dlspeed * 0.20).toLong(), (t.upspeed * 0.70).toLong(), 210_000_000L, 180_000_000L, "U D X")
        )
    }

    fun getProperties(hash: String): TorrentProperties {
        val t = torrents[hash] ?: return TorrentProperties()
        return TorrentProperties(
            savePath = t.savePath,
            creationDate = t.addedOn - 86400L,
            pieceSize = 4_194_304L,
            comment = "Verified official distribution torrent",
            totalDownloaded = t.downloaded,
            totalUploaded = t.uploaded,
            dlLimit = t.dlLimit,
            upLimit = t.upLimit,
            timeElapsed = (System.currentTimeMillis() / 1000L - t.addedOn).coerceAtLeast(10L),
            nbConnections = 34,
            nbConnectionsLimit = 100,
            shareRatio = t.ratio,
            additionDate = t.addedOn,
            completionDate = t.completionOn,
            createdBy = "qBittorrent v5.0.3",
            dlSpeedAvg = 22_400_000L,
            upSpeedAvg = 3_800_000L,
            piecesHave = (512 * t.progress).toInt(),
            piecesNum = 512
        )
    }

    fun getPieceStates(hash: String): List<Int> {
        val t = torrents[hash] ?: return emptyList()
        return List(160) { idx ->
            val ratio = idx / 160.0
            when {
                ratio < t.progress -> 2 // Downloaded
                ratio < t.progress + 0.05 && !t.isPausedOrStopped -> 1 // Downloading
                else -> 0
            }
        }
    }

    fun getPreferences(): RemoteQbitPreferences = prefs

    fun updatePreferences(updated: RemoteQbitPreferences) {
        prefs = updated
    }

    fun getLogs(): List<LogEntry> {
        val now = System.currentTimeMillis()
        return listOf(
            LogEntry(1, "qBitDash remote mobile session authenticated.", now - 15_000L, 2),
            LogEntry(2, "UPnP/NAT-PMP port mapping succeeded on port ${prefs.listenPort} (TCP/UDP).", now - 120_000L, 1),
            LogEntry(3, "WebUI listening on 0.0.0.0:8080 (API v2.11.2).", now - 360_000L, 1),
            LogEntry(4, "Detected external IP and initialized 482 DHT nodes.", now - 400_000L, 1)
        )
    }

    fun searchDemo(query: String): List<SearchResultItem> {
        val q = query.ifBlank { "Linux ISO" }
        return listOf(
            SearchResultItem(
                fileName = "$q - Official Release x86_64 [Verified]",
                fileUrl = "magnet:?xt=urn:btih:99887766554433221100aabbccddeeff00112233&dn=${q.replace(' ', '+')}+x86_64",
                fileSize = 4_720_000_000L,
                nbSeeders = 642,
                nbLeechers = 41,
                siteUrl = "https://linuxtracker.org",
                descrLink = "https://linuxtracker.org"
            ),
            SearchResultItem(
                fileName = "$q - Minimal NetInstall Edition",
                fileUrl = "magnet:?xt=urn:btih:11223344556677889900ffeeddccbbaa99887766&dn=${q.replace(' ', '+')}+Minimal",
                fileSize = 890_000_000L,
                nbSeeders = 318,
                nbLeechers = 12,
                siteUrl = "https://fosstorrents.com",
                descrLink = "https://fosstorrents.com"
            )
        )
    }

    fun getRssDemo(): Pair<List<String>, List<RssArticleItem>> {
        val feeds = listOf("LinuxTracker Releases", "Blender Cloud Open Releases")
        val items = listOf(
            RssArticleItem(
                id = "rss-1",
                feedName = "LinuxTracker Releases",
                title = "Fedora-Workstation-Live-x86_64-41-1.4.iso",
                torrentUrl = "magnet:?xt=urn:btih:fed04a41140000112233445566778899aabbccdd&dn=Fedora-Workstation-Live-x86_64-41",
                link = "https://fedoraproject.org",
                date = "Today, 18:30",
                isRead = false
            ),
            RssArticleItem(
                id = "rss-2",
                feedName = "LinuxTracker Releases",
                title = "Linux-Mint-22.1-Cinnamon-64bit.iso",
                torrentUrl = "magnet:?xt=urn:btih:ee112233445566778899aabbccddeeff00112244&dn=Linux-Mint-22.1-Cinnamon-64bit.iso",
                link = "https://linuxmint.com",
                date = "Yesterday",
                isRead = true
            )
        )
        return feeds to items
    }

    fun getBuildInfo(): QbitBuildInfo = QbitBuildInfo(
        qt = "6.8.0",
        libtorrent = "2.0.11.0",
        boost = "1.86.0",
        openssl = "3.4.0",
        zlib = "1.3.1",
        bitness = 64
    )

    @Synchronized
    fun buildComputerOverview(profile: ServerProfile, previous: ComputerOverview? = null): ComputerOverview {
        val snap = nextSnapshot(MainDataSnapshot())
        val summary = MainDataMerger.summarizeTorrentsForOverview(snap.torrents.values)
        val prevHistory = previous?.speedHistory ?: emptyList()
        val history = buildList(minOf(prevHistory.size + 1, QbitRepository.MAX_STORED_SPEED_SAMPLES)) {
            val drop = (prevHistory.size + 1 - QbitRepository.MAX_STORED_SPEED_SAMPLES).coerceAtLeast(0)
            for (i in drop until prevHistory.size) add(prevHistory[i])
            add(
                SpeedSample(
                    timestampMs = System.currentTimeMillis(),
                    dlSpeed = snap.serverState.dlInfoSpeed,
                    upSpeed = snap.serverState.upInfoSpeed
                )
            )
        }

        return ComputerOverview(
            profile = profile,
            isOnline = true,
            isChecking = false,
            latencyMs = if (variant == 0) 8L else 24L,
            appVersion = snap.appVersion,
            webApiVersion = snap.webApiVersion,
            buildInfo = getBuildInfo(),
            connectedUrl = snap.connectedUrl,
            usingFallbackUrl = snap.usingFallbackUrl,
            serverState = snap.serverState,
            defaultSavePath = prefs.savePath,
            listenPort = prefs.listenPort,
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
            categoriesCount = snap.categories.size,
            tagsCount = snap.tags.size,
            topActiveTorrents = summary.topActiveTorrents,
            speedHistory = history,
            lastCheckedMs = System.currentTimeMillis(),
            lastError = null
        )
    }
}
