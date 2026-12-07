package com.qbitdash.app.model

import java.util.UUID

data class ServerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "My Home PC",
    val host: String = "",
    val port: Int = 8080,
    val useHttps: Boolean = false,
    val trustSelfSignedSsl: Boolean = false,
    val basePath: String = "",
    val fallbackUrl: String = "",
    val username: String = "admin",
    val password: String = "",
    val timeoutSeconds: Int = 10,
    val customHeaderName: String = "",
    val customHeaderValue: String = "",
    val isDemo: Boolean = false
) {
    fun buildPrimaryBaseUrl(): String {
        val trimmedHost = host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
        val scheme = if (useHttps) "https" else "http"
        val cleanPath = basePath.trim().let {
            if (it.isEmpty() || it == "/") "" else "/" + it.trim('/')
        }
        // If user already typed port inside host, respect it
        val hasExplicitPort = trimmedHost.substringAfterLast(']', trimmedHost).contains(":")
        return if (hasExplicitPort) {
            "$scheme://$trimmedHost$cleanPath"
        } else {
            "$scheme://$trimmedHost:$port$cleanPath"
        }
    }

    fun buildFallbackBaseUrl(): String? {
        val raw = fallbackUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return null
        return if (raw.startsWith("http://") || raw.startsWith("https://")) {
            raw
        } else {
            val scheme = if (useHttps) "https" else "http"
            "$scheme://$raw"
        }
    }
}

enum class TorrentStateGroup(val label: String) {
    ALL("All"),
    DOWNLOADING("Downloading"),
    SEEDING("Seeding"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    STALLED("Stalled"),
    QUEUED("Queued"),
    CHECKING("Checking"),
    ERROR("Errored")
}

data class TorrentItem(
    val hash: String,
    val name: String = "",
    val size: Long = 0L,
    val totalSize: Long = 0L,
    val progress: Double = 0.0,
    val dlspeed: Long = 0L,
    val upspeed: Long = 0L,
    val priority: Int = 0,
    val numSeeds: Int = 0,
    val numComplete: Int = 0,
    val numLeechs: Int = 0,
    val numIncomplete: Int = 0,
    val ratio: Double = 0.0,
    val eta: Long = 8640000L,
    val state: String = "unknown",
    val seqDl: Boolean = false,
    val fLPiecePrio: Boolean = false,
    val category: String = "",
    val tags: List<String> = emptyList(),
    val superSeeding: Boolean = false,
    val forceStart: Boolean = false,
    val savePath: String = "",
    val contentPath: String = "",
    val addedOn: Long = 0L,
    val completionOn: Long = 0L,
    val tracker: String = "",
    val dlLimit: Long = 0L,
    val upLimit: Long = 0L,
    val downloaded: Long = 0L,
    val uploaded: Long = 0L,
    val downloadedSession: Long = 0L,
    val uploadedSession: Long = 0L,
    val amountLeft: Long = 0L,
    val completed: Long = 0L,
    val ratioLimit: Double = -2.0,
    val seedingTimeLimit: Int = -2,
    val autoTmm: Boolean = false,
    val timeActive: Long = 0L,
    val availability: Double = 0.0,
    val magnetUri: String = ""
) {
    val isPausedOrStopped: Boolean
        get() = state.startsWith("paused", ignoreCase = true) ||
            state.startsWith("stopped", ignoreCase = true)

    val isDownloadingPhase: Boolean
        get() = state in setOf(
            "downloading", "metaDL", "forcedMetaDL", "forcedDL",
            "stalledDL", "queuedDL", "checkingDL", "allocating"
        )

    val isSeedingPhase: Boolean
        get() = state in setOf(
            "uploading", "forcedUP", "stalledUP", "queuedUP", "checkingUP"
        )

    val isErrored: Boolean
        get() = state in setOf("error", "missingFiles", "unknown")

    val isCheckingOrMoving: Boolean
        get() = state in setOf("checkingDL", "checkingUP", "checkingResumeData", "moving", "allocating")

    val isActiveTransfer: Boolean
        get() = dlspeed > 0L || upspeed > 0L || state in setOf("downloading", "uploading", "forcedDL", "forcedUP", "metaDL")

    fun matchesGroup(group: TorrentStateGroup): Boolean = when (group) {
        TorrentStateGroup.ALL -> true
        TorrentStateGroup.DOWNLOADING -> isDownloadingPhase
        TorrentStateGroup.SEEDING -> isSeedingPhase
        TorrentStateGroup.ACTIVE -> isActiveTransfer
        TorrentStateGroup.COMPLETED -> progress >= 0.9999 || completionOn > 0L || isSeedingPhase || state == "pausedUP" || state == "stoppedUP"
        TorrentStateGroup.PAUSED -> isPausedOrStopped
        TorrentStateGroup.STALLED -> state == "stalledDL" || state == "stalledUP"
        TorrentStateGroup.QUEUED -> state == "queuedDL" || state == "queuedUP"
        TorrentStateGroup.CHECKING -> isCheckingOrMoving
        TorrentStateGroup.ERROR -> isErrored
    }

    fun humanStateLabel(): String = when (state) {
        "downloading" -> "Downloading"
        "forcedDL" -> "Forced DL"
        "metaDL", "forcedMetaDL" -> "Fetching Metadata"
        "allocating" -> "Allocating Disk"
        "stalledDL" -> "Stalled (DL)"
        "queuedDL" -> "Queued (DL)"
        "pausedDL", "stoppedDL" -> "Paused"
        "uploading" -> "Seeding"
        "forcedUP" -> "Forced Seed"
        "stalledUP" -> "Seeding (Idle)"
        "queuedUP" -> "Queued (Seed)"
        "pausedUP", "stoppedUP" -> "Completed (Paused)"
        "checkingDL", "checkingUP", "checkingResumeData" -> "Checking Files"
        "moving" -> "Moving Files"
        "missingFiles" -> "Missing Files"
        "error" -> "Error"
        else -> state.replaceFirstChar { it.uppercase() }
    }
}

data class CategoryInfo(
    val name: String,
    val savePath: String = ""
)

data class ServerState(
    val dlInfoSpeed: Long = 0L,
    val upInfoSpeed: Long = 0L,
    val dlInfoData: Long = 0L,
    val upInfoData: Long = 0L,
    val alltimeDl: Long = 0L,
    val alltimeUl: Long = 0L,
    val dlRateLimit: Long = 0L,
    val upRateLimit: Long = 0L,
    val useAltSpeedLimits: Boolean = false,
    val connectionStatus: String = "connected",
    val dhtNodes: Int = 0,
    val freeSpaceOnDisk: Long = 0L,
    val globalRatio: String = "0.00",
    val totalPeerConnections: Int = 0,
    val queuedIoJobs: Int = 0,
    val readCacheHits: String = "0%",
    val totalWastedSession: Long = 0L,
    val refreshIntervalMs: Int = 1500
)

data class SpeedSample(
    val timestampMs: Long,
    val dlSpeed: Long,
    val upSpeed: Long
)

data class TransferCheckpoint(
    val timestampMs: Long,
    val alltimeDl: Long,
    val alltimeUl: Long
)

data class MainDataSnapshot(
    val rid: Int = 0,
    val torrents: Map<String, TorrentItem> = emptyMap(),
    val categories: Map<String, CategoryInfo> = emptyMap(),
    val tags: Set<String> = emptySet(),
    val serverState: ServerState = ServerState(),
    val appVersion: String = "",
    val webApiVersion: String = "",
    val connectedUrl: String = "",
    val usingFallbackUrl: Boolean = false,
    val isOnline: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val lastError: String? = null,
    val consecutiveFailures: Int = 0,
    val speedHistory: List<SpeedSample> = emptyList(),
    val transferCheckpoints: List<TransferCheckpoint> = emptyList()
) {
    fun dailyTransferTotals(nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return transferDeltaSince(cal.timeInMillis)
    }

    fun rollingTransferTotals(hours: Int, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cutoff = nowMs - hours.coerceAtLeast(1) * 3_600_000L
        return transferDeltaSince(cutoff)
    }

    private fun transferDeltaSince(cutoffMs: Long): Pair<Long, Long> {
        val curDl = if (serverState.alltimeDl > 0L) serverState.alltimeDl else serverState.dlInfoData
        val curUl = if (serverState.alltimeUl > 0L) serverState.alltimeUl else serverState.upInfoData
        if (transferCheckpoints.isEmpty()) return 0L to 0L
        val baseline = transferCheckpoints.lastOrNull { it.timestampMs <= cutoffMs }
            ?: transferCheckpoints.firstOrNull { it.timestampMs >= cutoffMs }
            ?: return 0L to 0L
        val dlDelta = (curDl - baseline.alltimeDl).coerceAtLeast(0L)
        val ulDelta = (curUl - baseline.alltimeUl).coerceAtLeast(0L)
        return dlDelta to ulDelta
    }
}

data class TorrentFileItem(
    val index: Int,
    val name: String,
    val size: Long,
    val progress: Double,
    val priority: Int, // 0 = Do not download, 1 = Normal, 6 = High, 7 = Maximal
    val isSeed: Boolean = false,
    val availability: Double = 0.0
)

data class TrackerItem(
    val url: String,
    val status: Int, // 0 Disabled, 1 Not contacted, 2 Working, 3 Updating, 4 Not working
    val tier: Int,
    val numPeers: Int,
    val numSeeds: Int,
    val numLeeches: Int,
    val numDownloaded: Int,
    val msg: String
) {
    fun statusLabel(): String = when (status) {
        0 -> "Disabled"
        1 -> "Not Contacted"
        2 -> "Working"
        3 -> "Updating"
        4 -> "Not Working"
        else -> "Unknown"
    }
}

data class PeerItem(
    val key: String,
    val ip: String,
    val port: Int,
    val country: String,
    val countryCode: String,
    val client: String,
    val progress: Double,
    val dlSpeed: Long,
    val upSpeed: Long,
    val downloaded: Long,
    val uploaded: Long,
    val flags: String
)

data class TorrentProperties(
    val savePath: String = "",
    val creationDate: Long = 0L,
    val pieceSize: Long = 0L,
    val comment: String = "",
    val totalWasted: Long = 0L,
    val totalUploaded: Long = 0L,
    val totalDownloaded: Long = 0L,
    val upLimit: Long = 0L,
    val dlLimit: Long = 0L,
    val timeElapsed: Long = 0L,
    val seedingTime: Long = 0L,
    val nbConnections: Int = 0,
    val nbConnectionsLimit: Int = 0,
    val shareRatio: Double = 0.0,
    val additionDate: Long = 0L,
    val completionDate: Long = 0L,
    val createdBy: String = "",
    val dlSpeedAvg: Long = 0L,
    val upSpeedAvg: Long = 0L,
    val piecesHave: Int = 0,
    val piecesNum: Int = 0
)

data class LogEntry(
    val id: Int,
    val message: String,
    val timestamp: Long,
    val type: Int // 1 Normal, 2 Info, 4 Warning, 8 Critical
)

data class SearchPluginItem(
    val name: String,
    val fullName: String,
    val enabled: Boolean,
    val version: String,
    val url: String
)

data class SearchResultItem(
    val fileName: String,
    val fileUrl: String,
    val fileSize: Long,
    val nbSeeders: Int,
    val nbLeechers: Int,
    val siteUrl: String,
    val descrLink: String
)

data class RssArticleItem(
    val id: String,
    val feedName: String,
    val title: String,
    val torrentUrl: String,
    val link: String,
    val date: String,
    val isRead: Boolean
)

data class RemoteQbitPreferences(
    val savePath: String = "",
    val tempPathEnabled: Boolean = false,
    val tempPath: String = "",
    val preallocateAll: Boolean = false,
    val incompleteFilesExt: Boolean = true,
    val autoTmmEnabled: Boolean = false,
    val startPausedEnabled: Boolean = false,
    val createSubfolderEnabled: Boolean = true,
    val dlLimit: Long = 0L, // bytes/s
    val upLimit: Long = 0L, // bytes/s
    val altDlLimit: Long = 1024000L, // bytes/s
    val altUpLimit: Long = 512000L, // bytes/s
    val schedulerEnabled: Boolean = false,
    val scheduleFromHour: Int = 8,
    val scheduleFromMin: Int = 0,
    val scheduleToHour: Int = 20,
    val scheduleToMin: Int = 0,
    val schedulerDays: Int = 0, // 0 Every day, 1 Weekdays, 2 Weekends
    val limitUtpRate: Boolean = true,
    val limitTcpOverhead: Boolean = false,
    val limitLanPeers: Boolean = true,
    val dht: Boolean = true,
    val pex: Boolean = true,
    val lsd: Boolean = true,
    val encryption: Int = 0, // 0 Prefer/Allow, 1 Force On, 2 Force Off
    val anonymousMode: Boolean = false,
    val queueingEnabled: Boolean = true,
    val maxActiveDownloads: Int = 5,
    val maxActiveUploads: Int = 5,
    val maxActiveTorrents: Int = 10,
    val dontCountSlowTorrents: Boolean = false,
    val maxRatioEnabled: Boolean = false,
    val maxRatio: Double = 2.0,
    val maxSeedingTimeEnabled: Boolean = false,
    val maxSeedingTime: Int = 1440,
    val maxRatioAct: Int = 0, // 0 Pause, 1 Remove, 3 Remove with files, 2 Enable super seeding
    val listenPort: Int = 6881,
    val upnp: Boolean = true,
    val maxConnec: Int = 500,
    val maxConnecPerTorrent: Int = 100,
    val maxUploads: Int = 20,
    val maxUploadsPerTorrent: Int = 4,
    val webUiPort: Int = 8080,
    val webUiSessionTimeout: Int = 3600,
    val bypassLocalAuth: Boolean = false,
    val webUiCsrfProtection: Boolean = true,
    val webUiHostHeaderValidation: Boolean = true
)

data class AddTorrentRequest(
    val urls: String = "",
    val torrentFiles: List<Pair<String, ByteArray>> = emptyList(),
    val savePath: String = "",
    val category: String = "",
    val tags: List<String> = emptyList(),
    val rename: String = "",
    val startPaused: Boolean = false,
    val skipChecking: Boolean = false,
    val autoTmm: Boolean? = null,
    val sequentialDownload: Boolean = false,
    val firstLastPiecePrio: Boolean = false,
    val contentLayout: String = "Original", // Original, Subfolder, NoSubfolder
    val dlLimitBytesPerSec: Long = 0L,
    val upLimitBytesPerSec: Long = 0L,
    val ratioLimit: Double? = null,
    val seedingTimeLimitMinutes: Int? = null
)

data class DiagnosticStepResult(
    val title: String,
    val passed: Boolean,
    val detail: String,
    val fixHint: String? = null
)

data class ConnectionDiagnosticsReport(
    val overallSuccess: Boolean,
    val steps: List<DiagnosticStepResult>,
    val detectedVersion: String = "",
    val detectedApiVersion: String = "",
    val usedFallbackUrl: Boolean = false
)

data class QbitBuildInfo(
    val qt: String = "",
    val libtorrent: String = "",
    val boost: String = "",
    val openssl: String = "",
    val zlib: String = "",
    val bitness: Int = 64
)

data class ComputerOverview(
    val profile: ServerProfile,
    val isOnline: Boolean = false,
    val isChecking: Boolean = false,
    val latencyMs: Long = 0L,
    val appVersion: String = "",
    val webApiVersion: String = "",
    val buildInfo: QbitBuildInfo = QbitBuildInfo(),
    val connectedUrl: String = "",
    val usingFallbackUrl: Boolean = false,
    val serverState: ServerState = ServerState(),
    val defaultSavePath: String = "",
    val listenPort: Int = 0,
    val totalTorrents: Int = 0,
    val downloadingCount: Int = 0,
    val seedingCount: Int = 0,
    val pausedCount: Int = 0,
    val completedCount: Int = 0,
    val stalledCount: Int = 0,
    val queuedCount: Int = 0,
    val checkingCount: Int = 0,
    val erroredCount: Int = 0,
    val totalTorrentsSizeBytes: Long = 0L,
    val categoriesCount: Int = 0,
    val tagsCount: Int = 0,
    val topActiveTorrents: List<TorrentItem> = emptyList(),
    val speedHistory: List<SpeedSample> = emptyList(),
    val lastCheckedMs: Long = 0L,
    val lastError: String? = null
)
