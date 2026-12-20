package com.qbitdash.app.data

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
import com.qbitdash.app.model.SearchPluginItem
import com.qbitdash.app.model.SearchResultItem
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.SpeedSample
import com.qbitdash.app.model.TorrentFileItem
import com.qbitdash.app.model.TorrentProperties
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.model.TrackerItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Full qBittorrent WebUI API v2 client supporting v4.x and v5.x (`pause`/`stop`, `resume`/`start`),
 * automatic CSRF Referer/Origin headers, cookie session renewal, self-signed LAN SSL option,
 * and automatic LAN -> Fallback/Tailscale URL failover.
 */
class QbitApiClient {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()
    private val webApiVersionCache = ConcurrentHashMap<String, String>()
    private val appVersionCache = ConcurrentHashMap<String, String>()
    private val buildInfoCache = ConcurrentHashMap<String, QbitBuildInfo>()
    private val savePathAndPortCache = ConcurrentHashMap<String, Pair<String, Int>>()
    private val activeBaseUrlCache = ConcurrentHashMap<String, Pair<String, Boolean>>()
    private val overviewSnapshots = ConcurrentHashMap<String, MainDataSnapshot>()

    fun clearServerSnapshotCache(serverId: String? = null) {
        if (serverId == null) {
            overviewSnapshots.clear()
        } else {
            overviewSnapshots.remove(serverId)
        }
    }

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val hostKey = "${url.host}:${url.port}"
            val list = cookieStore.getOrPut(hostKey) { mutableListOf() }
            synchronized(list) {
                cookies.forEach { incoming ->
                    list.removeAll { it.name == incoming.name }
                    list.add(incoming)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val hostKey = "${url.host}:${url.port}"
            val list = cookieStore[hostKey] ?: return emptyList()
            synchronized(list) {
                val now = System.currentTimeMillis()
                list.removeAll { it.expiresAt < now }
                return list.toList()
            }
        }
    }

    private val sharedConnectionPool = ConnectionPool(16, 5, TimeUnit.MINUTES)
    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }
    private val baseHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun getHttpClient(profile: ServerProfile): OkHttpClient {
        val key = "${profile.timeoutSeconds}-${profile.trustSelfSignedSsl}"
        return clientCache.getOrPut(key) {
            val timeout = profile.timeoutSeconds.coerceIn(3, 60).toLong()
            val builder = baseHttpClient.newBuilder()
                .connectTimeout(timeout, TimeUnit.SECONDS)
                .readTimeout(timeout, TimeUnit.SECONDS)
                .writeTimeout(timeout, TimeUnit.SECONDS)

            if (profile.trustSelfSignedSsl) {
                val trustAll = arrayOf<TrustManager>(
                    object : X509TrustManager {
                        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                    }
                )
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, trustAll, SecureRandom())
                }
                builder.sslSocketFactory(sslContext.socketFactory, trustAll[0] as X509TrustManager)
                builder.hostnameVerifier { _, _ -> true }
            }
            builder.build()
        }
    }

    private fun buildRequest(
        profile: ServerProfile,
        baseUrl: String,
        endpoint: String,
        postForm: Map<String, String>? = null,
        multipart: MultipartBody? = null
    ): Request {
        val fullUrl = "${baseUrl.trimEnd('/')}/api/v2/${endpoint.trimStart('/')}"
        val reqBuilder = Request.Builder()
            .url(fullUrl)
            .header("Referer", baseUrl)
            .header("Origin", baseUrl)
            .header("User-Agent", "qBitDash-Android/1.5")

        if (profile.customHeaderName.isNotBlank()) {
            reqBuilder.header(profile.customHeaderName.trim(), profile.customHeaderValue)
        }

        when {
            multipart != null -> reqBuilder.post(multipart)
            postForm != null -> {
                val formBuilder = FormBody.Builder()
                postForm.forEach { (k, v) -> formBuilder.add(k, v) }
                reqBuilder.post(formBuilder.build())
            }
            else -> reqBuilder.get()
        }
        return reqBuilder.build()
    }

    private fun loginAgainstBaseUrl(profile: ServerProfile, baseUrl: String): Result<Unit> {
        val client = getHttpClient(profile)
        // If username is blank, check if local auth bypass is active first
        if (profile.username.isBlank() && profile.password.isBlank()) {
            val probe = buildRequest(profile, baseUrl, "app/webapiVersion")
            client.newCall(probe).execute().use { resp ->
                if (resp.isSuccessful) return Result.success(Unit)
            }
        }

        val loginReq = buildRequest(
            profile = profile,
            baseUrl = baseUrl,
            endpoint = "auth/login",
            postForm = mapOf(
                "username" to profile.username,
                "password" to profile.password
            )
        )
        client.newCall(loginReq).execute().use { resp ->
            val body = resp.body?.string()?.trim() ?: ""
            if (resp.code == 403) {
                return Result.failure(
                    IllegalStateException(
                        "HTTP 403 Forbidden: Your IP may be temporarily banned after failed logins, or Host Header validation rejected the request."
                    )
                )
            }
            if (!resp.isSuccessful) {
                return Result.failure(IllegalStateException("HTTP ${resp.code}: ${resp.message}"))
            }
            if (body.equals("Fails.", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Invalid WebUI username or password."))
            }
            return Result.success(Unit)
        }
    }

    private suspend fun <T> executeAuthenticated(
        profile: ServerProfile,
        endpoint: String,
        postForm: Map<String, String>? = null,
        multipart: MultipartBody? = null,
        parser: (String) -> T
    ): T = withContext(Dispatchers.IO) {
        val primary = profile.buildPrimaryBaseUrl()
        val fallback = profile.buildFallbackBaseUrl()
        val cached = activeBaseUrlCache[profile.id]
        val orderedCandidates = buildList {
            if (cached != null && (cached.first == primary || cached.first == fallback)) {
                add(cached)
            }
            if (none { it.first == primary }) add(primary to false)
            if (fallback != null && none { it.first == fallback }) add(fallback to true)
        }

        var lastException: Throwable? = null
        for ((candidateUrl, isFallback) in orderedCandidates) {
            try {
                val res = executeOnSingleBase(profile, candidateUrl, endpoint, postForm, multipart, parser)
                activeBaseUrlCache[profile.id] = candidateUrl to isFallback
                return@withContext res
            } catch (e: Throwable) {
                lastException = e
                // Only failover on connectivity errors, not auth errors
                if (e is IllegalArgumentException) throw e
            }
        }
        throw (lastException ?: IllegalStateException("Unable to reach qBittorrent server"))
    }

    private fun <T> executeOnSingleBase(
        profile: ServerProfile,
        baseUrl: String,
        endpoint: String,
        postForm: Map<String, String>?,
        multipart: MultipartBody?,
        parser: (String) -> T
    ): T {
        val client = getHttpClient(profile)
        val firstReq = buildRequest(profile, baseUrl, endpoint, postForm, multipart)
        client.newCall(firstReq).execute().use { resp ->
            if (resp.code == 403) {
                // Session expired or not logged in yet -> authenticate and retry once
                loginAgainstBaseUrl(profile, baseUrl).getOrThrow()
            } else if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code} on $endpoint: ${resp.body?.string()?.take(160) ?: resp.message}")
            } else {
                return parser(resp.body?.string() ?: "")
            }
        }

        val retryReq = buildRequest(profile, baseUrl, endpoint, postForm, multipart)
        client.newCall(retryReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw HttpStatusException(resp.code, "HTTP ${resp.code} on $endpoint")
            }
            return parser(resp.body?.string() ?: "")
        }
    }

    class HttpStatusException(val code: Int, message: String) : IllegalStateException(message)

    /**
     * 5-step guided connection diagnostics with human-friendly troubleshooting advice!
     */
    suspend fun runDiagnostics(profile: ServerProfile): ConnectionDiagnosticsReport = withContext(Dispatchers.IO) {
        val steps = mutableListOf<DiagnosticStepResult>()
        val primaryUrl = profile.buildPrimaryBaseUrl()
        val parsedHttpUrl = primaryUrl.toHttpUrlOrNull()

        if (profile.host.isBlank() || parsedHttpUrl == null) {
            steps.add(
                DiagnosticStepResult(
                    title = "1. Server Address Format",
                    passed = false,
                    detail = "Host '${profile.host}' is empty or invalid.",
                    fixHint = "Enter your PC's IPv4 address (for example 192.168.1.50) or Tailscale IP/domain without spaces."
                )
            )
            return@withContext ConnectionDiagnosticsReport(false, steps)
        }

        steps.add(
            DiagnosticStepResult(
                title = "1. Server Address Format",
                passed = true,
                detail = "Formatted URL: $primaryUrl"
            )
        )

        val candidates = listOfNotNull(
            primaryUrl to false,
            profile.buildFallbackBaseUrl()?.let { it to true }
        )

        var chosenBase = primaryUrl
        var usedFallback = false
        var reachable = false
        var reachError: Throwable? = null

        val client = getHttpClient(profile)
        for ((url, isFallback) in candidates) {
            try {
                val req = Request.Builder()
                    .url("$url/")
                    .header("Referer", url)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    reachable = true
                    chosenBase = url
                    usedFallback = isFallback
                    steps.add(
                        DiagnosticStepResult(
                            title = "2. Network & Port Reachability",
                            passed = true,
                            detail = if (isFallback) "Reached Fallback URL ($url) — HTTP ${resp.code}"
                            else "Reached PC at $url — HTTP ${resp.code}"
                        )
                    )
                }
                break
            } catch (e: Throwable) {
                reachError = e
            }
        }

        if (!reachable) {
            val hint = explainNetworkFailure(reachError, profile)
            steps.add(
                DiagnosticStepResult(
                    title = "2. Network & Port Reachability",
                    passed = false,
                    detail = reachError?.message ?: "Could not connect to $primaryUrl",
                    fixHint = hint
                )
            )
            return@withContext ConnectionDiagnosticsReport(false, steps)
        }

        // Step 3: Authenticate
        val loginResult = runCatching { loginAgainstBaseUrl(profile, chosenBase).getOrThrow() }
        if (loginResult.isFailure) {
            val err = loginResult.exceptionOrNull()
            steps.add(
                DiagnosticStepResult(
                    title = "3. WebUI Authentication",
                    passed = false,
                    detail = err?.message ?: "Login rejected",
                    fixHint = "Verify your Username and Password in qBittorrent → Tools → Options → Web UI. Note: qBittorrent 4.6.1+ generates a temporary password in View → Execution Log until you set your own!"
                )
            )
            return@withContext ConnectionDiagnosticsReport(false, steps)
        }
        steps.add(
            DiagnosticStepResult(
                title = "3. WebUI Authentication",
                passed = true,
                detail = "Authenticated session cookie (SID) acquired."
            )
        )

        // Step 4: Version & API verification
        val appVer = runCatching {
            executeOnSingleBase(profile, chosenBase, "app/version", null, null) { it.trim() }
        }.getOrDefault("Unknown")
        val apiVer = runCatching {
            executeOnSingleBase(profile, chosenBase, "app/webapiVersion", null, null) { it.trim() }
        }.getOrDefault("Unknown")

        webApiVersionCache[profile.id] = apiVer
        appVersionCache[profile.id] = appVer
        activeBaseUrlCache[profile.id] = chosenBase to usedFallback

        steps.add(
            DiagnosticStepResult(
                title = "4. qBittorrent API Handshake",
                passed = apiVer != "Unknown",
                detail = "qBittorrent $appVer (WebAPI v$apiVer)",
                fixHint = if (apiVer == "Unknown") "Another web service might be running on port ${profile.port}. Check your WebUI port in qBittorrent." else null
            )
        )

        // Step 5: Sync MainData check
        val syncCheck = runCatching {
            executeOnSingleBase(profile, chosenBase, "sync/maindata?rid=0", null, null) { body ->
                val obj = JSONObject(body)
                val count = obj.optJSONObject("torrents")?.length() ?: 0
                count
            }
        }

        if (syncCheck.isFailure) {
            steps.add(
                DiagnosticStepResult(
                    title = "5. Live Torrent Sync Test",
                    passed = false,
                    detail = syncCheck.exceptionOrNull()?.message ?: "Failed to read maindata",
                    fixHint = "Check reverse proxy path settings if using Nginx/Caddy."
                )
            )
            return@withContext ConnectionDiagnosticsReport(false, steps, appVer, apiVer, usedFallback)
        }

        steps.add(
            DiagnosticStepResult(
                title = "5. Live Torrent Sync Test",
                passed = true,
                detail = "Successfully synced ${syncCheck.getOrDefault(0)} torrent(s) from PC!"
            )
        )

        ConnectionDiagnosticsReport(
            overallSuccess = true,
            steps = steps,
            detectedVersion = appVer,
            detectedApiVersion = apiVer,
            usedFallbackUrl = usedFallback
        )
    }

    private fun explainNetworkFailure(e: Throwable?, profile: ServerProfile): String = when (e) {
        is SocketTimeoutException ->
            "Connection timed out! Most common fixes:\n• Make sure your phone is on the same Wi-Fi network as your PC (or connected via Tailscale/VPN).\n• Open Windows Defender Firewall on your PC and allow TCP port ${profile.port} (see Step 2 of the Setup Guide).\n• Double-check your PC's IPv4 address using 'ipconfig' in Command Prompt."
        is ConnectException ->
            "Connection refused on ${profile.host}:${profile.port}! Make sure qBittorrent is running on your PC and 'Web User Interface (Remote control)' is enabled on port ${profile.port} in Tools → Options → Web UI."
        is SSLException ->
            "SSL/HTTPS handshake failed! If you didn't configure an SSL certificate in qBittorrent, turn OFF 'Use HTTPS'. If you use a self-signed LAN certificate, turn ON 'Trust Self-Signed SSL Certificates'."
        is UnknownHostException ->
            "Could not resolve hostname '${profile.host}'. Check for typos or use your PC's numeric IP address (e.g. 192.168.1.50)."
        else ->
            "Verify qBittorrent is open on your PC, Web UI is enabled on port ${profile.port}, and Windows Firewall allows inbound connections."
    }

    suspend fun syncMainData(profile: ServerProfile, previous: MainDataSnapshot): MainDataSnapshot {
        // Fetch version metadata once per profile session in parallel
        if (!webApiVersionCache.containsKey(profile.id)) {
            runCatching {
                coroutineScope {
                    val verDeferred = async { executeAuthenticated(profile, "app/version") { it.trim() } }
                    val apiDeferred = async { executeAuthenticated(profile, "app/webapiVersion") { it.trim() } }
                    appVersionCache[profile.id] = verDeferred.await()
                    webApiVersionCache[profile.id] = apiDeferred.await()
                }
            }
        }

        val rid = previous.rid
        val merged = executeAuthenticated(profile, "sync/maindata?rid=$rid") { raw ->
            MainDataMerger.mergeMainData(previous, JSONObject(raw))
        }
        val activeEndpoint = activeBaseUrlCache[profile.id]
        return merged.copy(
            appVersion = appVersionCache[profile.id] ?: previous.appVersion,
            webApiVersion = webApiVersionCache[profile.id] ?: previous.webApiVersion,
            connectedUrl = activeEndpoint?.first ?: profile.buildPrimaryBaseUrl(),
            usingFallbackUrl = activeEndpoint?.second ?: false,
            isOnline = true,
            lastUpdatedMs = System.currentTimeMillis(),
            lastError = null,
            consecutiveFailures = 0
        )
    }

    private fun usesV5StopStartEndpoints(profile: ServerProfile): Boolean {
        val api = webApiVersionCache[profile.id] ?: return false
        val parts = api.split(".").mapNotNull { it.toIntOrNull() }
        val major = parts.getOrElse(0) { 2 }
        val minor = parts.getOrElse(1) { 0 }
        return major > 2 || (major == 2 && minor >= 11)
    }

    suspend fun pauseTorrents(profile: ServerProfile, hashes: List<String>) {
        val joined = hashes.joinToString("|")
        val primaryEndpoint = if (usesV5StopStartEndpoints(profile)) "torrents/stop" else "torrents/pause"
        val fallbackEndpoint = if (primaryEndpoint == "torrents/stop") "torrents/pause" else "torrents/stop"
        try {
            executeAuthenticated(profile, primaryEndpoint, postForm = mapOf("hashes" to joined)) { }
        } catch (e: HttpStatusException) {
            if (e.code == 404) {
                executeAuthenticated(profile, fallbackEndpoint, postForm = mapOf("hashes" to joined)) { }
            } else throw e
        }
    }

    suspend fun resumeTorrents(profile: ServerProfile, hashes: List<String>) {
        val joined = hashes.joinToString("|")
        val primaryEndpoint = if (usesV5StopStartEndpoints(profile)) "torrents/start" else "torrents/resume"
        val fallbackEndpoint = if (primaryEndpoint == "torrents/start") "torrents/resume" else "torrents/start"
        try {
            executeAuthenticated(profile, primaryEndpoint, postForm = mapOf("hashes" to joined)) { }
        } catch (e: HttpStatusException) {
            if (e.code == 404) {
                executeAuthenticated(profile, fallbackEndpoint, postForm = mapOf("hashes" to joined)) { }
            } else throw e
        }
    }

    suspend fun setForceStart(profile: ServerProfile, hashes: List<String>, value: Boolean) {
        executeAuthenticated(
            profile,
            "torrents/setForceStart",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "value" to value.toString())
        ) { }
    }

    suspend fun deleteTorrents(profile: ServerProfile, hashes: List<String>, deleteFiles: Boolean) {
        executeAuthenticated(
            profile,
            "torrents/delete",
            postForm = mapOf(
                "hashes" to hashes.joinToString("|"),
                "deleteFiles" to deleteFiles.toString()
            )
        ) { }
    }

    suspend fun recheckTorrents(profile: ServerProfile, hashes: List<String>) {
        executeAuthenticated(profile, "torrents/recheck", postForm = mapOf("hashes" to hashes.joinToString("|"))) { }
    }

    suspend fun reannounceTorrents(profile: ServerProfile, hashes: List<String>) {
        executeAuthenticated(profile, "torrents/reannounce", postForm = mapOf("hashes" to hashes.joinToString("|"))) { }
    }

    suspend fun setQueuePriority(profile: ServerProfile, hashes: List<String>, action: String) {
        // action: topPrio, increasePrio, decreasePrio, bottomPrio
        executeAuthenticated(profile, "torrents/$action", postForm = mapOf("hashes" to hashes.joinToString("|"))) { }
    }

    suspend fun setCategory(profile: ServerProfile, hashes: List<String>, category: String) {
        executeAuthenticated(
            profile,
            "torrents/setCategory",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "category" to category)
        ) { }
    }

    suspend fun addTagsToTorrents(profile: ServerProfile, hashes: List<String>, tags: List<String>) {
        if (tags.isEmpty()) return
        executeAuthenticated(
            profile,
            "torrents/addTags",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "tags" to tags.joinToString(","))
        ) { }
    }

    suspend fun removeTagsFromTorrents(profile: ServerProfile, hashes: List<String>, tags: List<String>) {
        executeAuthenticated(
            profile,
            "torrents/removeTags",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "tags" to tags.joinToString(","))
        ) { }
    }

    suspend fun renameTorrent(profile: ServerProfile, hash: String, newName: String) {
        executeAuthenticated(
            profile,
            "torrents/rename",
            postForm = mapOf("hash" to hash, "name" to newName)
        ) { }
    }

    suspend fun setLocation(profile: ServerProfile, hashes: List<String>, newLocation: String) {
        executeAuthenticated(
            profile,
            "torrents/setLocation",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "location" to newLocation)
        ) { }
    }

    suspend fun toggleSequentialDownload(profile: ServerProfile, hashes: List<String>) {
        executeAuthenticated(profile, "torrents/toggleSequentialDownload", postForm = mapOf("hashes" to hashes.joinToString("|"))) { }
    }

    suspend fun toggleFirstLastPiecePrio(profile: ServerProfile, hashes: List<String>) {
        executeAuthenticated(profile, "torrents/toggleFirstLastPiecePrio", postForm = mapOf("hashes" to hashes.joinToString("|"))) { }
    }

    suspend fun setAutoManagement(profile: ServerProfile, hashes: List<String>, enable: Boolean) {
        executeAuthenticated(
            profile,
            "torrents/setAutoManagement",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "enable" to enable.toString())
        ) { }
    }

    suspend fun setSuperSeeding(profile: ServerProfile, hashes: List<String>, value: Boolean) {
        executeAuthenticated(
            profile,
            "torrents/setSuperSeeding",
            postForm = mapOf("hashes" to hashes.joinToString("|"), "value" to value.toString())
        ) { }
    }

    suspend fun setTorrentSpeedLimits(profile: ServerProfile, hashes: List<String>, dlLimit: Long, upLimit: Long) {
        val joined = hashes.joinToString("|")
        coroutineScope {
            launch { executeAuthenticated(profile, "torrents/setDownloadLimit", postForm = mapOf("hashes" to joined, "limit" to dlLimit.toString())) { } }
            launch { executeAuthenticated(profile, "torrents/setUploadLimit", postForm = mapOf("hashes" to joined, "limit" to upLimit.toString())) { } }
        }
    }

    suspend fun setShareLimits(profile: ServerProfile, hashes: List<String>, ratioLimit: Double, seedingMinutes: Int) {
        executeAuthenticated(
            profile,
            "torrents/setShareLimits",
            postForm = mapOf(
                "hashes" to hashes.joinToString("|"),
                "ratioLimit" to ratioLimit.toString(),
                "seedingTimeLimit" to seedingMinutes.toString(),
                "inactiveSeedingTimeLimit" to "-2"
            )
        ) { }
    }

    suspend fun addTorrent(profile: ServerProfile, req: AddTorrentRequest) {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        if (req.urls.isNotBlank()) {
            builder.addFormDataPart("urls", req.urls.trim())
        }
        req.torrentFiles.forEach { (fileName, bytes) ->
            builder.addFormDataPart(
                "torrents",
                fileName.ifBlank { "upload.torrent" },
                bytes.toRequestBody("application/x-bittorrent".toMediaType())
            )
        }
        if (req.savePath.isNotBlank()) builder.addFormDataPart("savepath", req.savePath.trim())
        if (req.category.isNotBlank()) builder.addFormDataPart("category", req.category.trim())
        if (req.tags.isNotEmpty()) builder.addFormDataPart("tags", req.tags.joinToString(","))
        if (req.rename.isNotBlank()) builder.addFormDataPart("rename", req.rename.trim())
        // Send both `paused` (qBit 4.x) and `stopped` (qBit 5.x) so both honour Start Paused!
        builder.addFormDataPart("paused", req.startPaused.toString())
        builder.addFormDataPart("stopped", req.startPaused.toString())
        builder.addFormDataPart("skip_checking", req.skipChecking.toString())
        req.autoTmm?.let { builder.addFormDataPart("autoTMM", it.toString()) }
        builder.addFormDataPart("sequentialDownload", req.sequentialDownload.toString())
        builder.addFormDataPart("firstLastPiecePrio", req.firstLastPiecePrio.toString())
        if (req.contentLayout.isNotBlank()) builder.addFormDataPart("contentLayout", req.contentLayout)
        if (req.dlLimitBytesPerSec > 0) builder.addFormDataPart("dlLimit", req.dlLimitBytesPerSec.toString())
        if (req.upLimitBytesPerSec > 0) builder.addFormDataPart("upLimit", req.upLimitBytesPerSec.toString())
        req.ratioLimit?.let { builder.addFormDataPart("ratioLimit", it.toString()) }
        req.seedingTimeLimitMinutes?.let { builder.addFormDataPart("seedingTimeLimit", it.toString()) }

        executeAuthenticated(profile, "torrents/add", multipart = builder.build()) { }
    }

    // Global transfer & categories / tags
    suspend fun toggleSpeedLimitsMode(profile: ServerProfile) {
        executeAuthenticated(profile, "transfer/toggleSpeedLimitsMode", postForm = emptyMap()) { }
    }

    suspend fun setGlobalSpeedLimits(profile: ServerProfile, dlBytes: Long, upBytes: Long) {
        coroutineScope {
            launch { executeAuthenticated(profile, "transfer/setDownloadLimit", postForm = mapOf("limit" to dlBytes.toString())) { } }
            launch { executeAuthenticated(profile, "transfer/setUploadLimit", postForm = mapOf("limit" to upBytes.toString())) { } }
        }
    }

    suspend fun createCategory(profile: ServerProfile, name: String, savePath: String) {
        executeAuthenticated(profile, "torrents/createCategory", postForm = mapOf("category" to name, "savePath" to savePath)) { }
    }

    suspend fun editCategory(profile: ServerProfile, name: String, savePath: String) {
        executeAuthenticated(profile, "torrents/editCategory", postForm = mapOf("category" to name, "savePath" to savePath)) { }
    }

    suspend fun removeCategory(profile: ServerProfile, name: String) {
        executeAuthenticated(profile, "torrents/removeCategories", postForm = mapOf("categories" to name)) { }
    }

    suspend fun createGlobalTags(profile: ServerProfile, tags: List<String>) {
        executeAuthenticated(profile, "torrents/createTags", postForm = mapOf("tags" to tags.joinToString(","))) { }
    }

    suspend fun deleteGlobalTags(profile: ServerProfile, tags: List<String>) {
        executeAuthenticated(profile, "torrents/deleteTags", postForm = mapOf("tags" to tags.joinToString(","))) { }
    }

    // Deep Inspector endpoints
    suspend fun getTorrentFiles(profile: ServerProfile, hash: String): List<TorrentFileItem> =
        executeAuthenticated(profile, "torrents/files?hash=$hash") { MainDataMerger.parseFiles(JSONArray(it)) }

    suspend fun setFilePriority(profile: ServerProfile, hash: String, fileIds: List<Int>, priority: Int) {
        executeAuthenticated(
            profile,
            "torrents/filePrio",
            postForm = mapOf("hash" to hash, "id" to fileIds.joinToString("|"), "priority" to priority.toString())
        ) { }
    }

    suspend fun renameFile(profile: ServerProfile, hash: String, oldPath: String, newPath: String) {
        executeAuthenticated(
            profile,
            "torrents/renameFile",
            postForm = mapOf("hash" to hash, "oldPath" to oldPath, "newPath" to newPath)
        ) { }
    }

    suspend fun getTorrentTrackers(profile: ServerProfile, hash: String): List<TrackerItem> =
        executeAuthenticated(profile, "torrents/trackers?hash=$hash") { MainDataMerger.parseTrackers(JSONArray(it)) }

    suspend fun addTrackers(profile: ServerProfile, hash: String, urlsNewlineSeparated: String) {
        executeAuthenticated(
            profile,
            "torrents/addTrackers",
            postForm = mapOf("hash" to hash, "urls" to urlsNewlineSeparated.trim())
        ) { }
    }

    suspend fun removeTrackers(profile: ServerProfile, hash: String, urls: List<String>) {
        executeAuthenticated(
            profile,
            "torrents/removeTrackers",
            postForm = mapOf("hash" to hash, "urls" to urls.joinToString("|"))
        ) { }
    }

    suspend fun getTorrentPeers(profile: ServerProfile, hash: String): List<PeerItem> =
        executeAuthenticated(profile, "sync/torrentPeers?hash=$hash&rid=0") { MainDataMerger.parsePeers(JSONObject(it)) }

    suspend fun addPeers(profile: ServerProfile, hash: String, peers: List<String>) {
        executeAuthenticated(
            profile,
            "torrents/addPeers",
            postForm = mapOf("hashes" to hash, "peers" to peers.joinToString("|"))
        ) { }
    }

    suspend fun banPeers(profile: ServerProfile, peers: List<String>) {
        executeAuthenticated(
            profile,
            "transfer/banPeers",
            postForm = mapOf("peers" to peers.joinToString("|"))
        ) { }
    }

    suspend fun getTorrentProperties(profile: ServerProfile, hash: String): TorrentProperties =
        executeAuthenticated(profile, "torrents/properties?hash=$hash") { MainDataMerger.parseProperties(JSONObject(it)) }

    suspend fun getPieceStates(profile: ServerProfile, hash: String): List<Int> =
        executeAuthenticated(profile, "torrents/pieceStates?hash=$hash") { MainDataMerger.parsePieceStates(JSONArray(it)) }

    // Remote PC Preferences, Logs, Search & RSS
    suspend fun getRemotePreferences(profile: ServerProfile): RemoteQbitPreferences =
        executeAuthenticated(profile, "app/preferences") { MainDataMerger.parseRemotePreferences(JSONObject(it)) }

    suspend fun saveRemotePreferences(profile: ServerProfile, updated: RemoteQbitPreferences) {
        val jsonStr = MainDataMerger.encodeRemotePreferencesPatch(updated).toString()
        executeAuthenticated(profile, "app/setPreferences", postForm = mapOf("json" to jsonStr)) { }
    }

    suspend fun getMainLogs(profile: ServerProfile): List<LogEntry> =
        executeAuthenticated(profile, "log/main?normal=true&info=true&warning=true&critical=true&last_known_id=-1") {
            MainDataMerger.parseLogs(JSONArray(it))
        }

    suspend fun getSearchPlugins(profile: ServerProfile): List<SearchPluginItem> =
        executeAuthenticated(profile, "search/plugins") { MainDataMerger.parseSearchPlugins(JSONArray(it)) }

    suspend fun runSearchJob(profile: ServerProfile, pattern: String, plugins: String = "enabled"): List<SearchResultItem> {
        val jobId = executeAuthenticated(
            profile,
            "search/start",
            postForm = mapOf("pattern" to pattern, "plugins" to plugins, "category" to "all")
        ) { JSONObject(it).optInt("id", -1) }
        if (jobId < 0) return emptyList()

        repeat(6) {
            delay(900L)
            val status = executeAuthenticated(profile, "search/status?id=$jobId") { raw ->
                val arr = JSONArray(raw)
                if (arr.length() > 0) arr.getJSONObject(0).optString("status", "") else "Stopped"
            }
            if (status.equals("Stopped", ignoreCase = true)) return@repeat
        }

        val results = executeAuthenticated(profile, "search/results?id=$jobId&limit=100&offset=0") {
            MainDataMerger.parseSearchResults(JSONObject(it))
        }
        runCatching { executeAuthenticated(profile, "search/delete", postForm = mapOf("id" to jobId.toString())) { } }
        return results
    }

    suspend fun getRssData(profile: ServerProfile): Pair<List<String>, List<RssArticleItem>> =
        executeAuthenticated(profile, "rss/items?withData=true") { MainDataMerger.parseRssArticles(JSONObject(it)) }

    suspend fun addRssFeed(profile: ServerProfile, url: String, path: String = "") {
        executeAuthenticated(profile, "rss/addFeed", postForm = mapOf("url" to url.trim(), "path" to path.trim())) { }
    }

    suspend fun refreshRssItem(profile: ServerProfile, itemPath: String) {
        executeAuthenticated(profile, "rss/refreshItem", postForm = mapOf("itemPath" to itemPath)) { }
    }

    suspend fun removeRssItem(profile: ServerProfile, path: String) {
        executeAuthenticated(profile, "rss/removeItem", postForm = mapOf("path" to path)) { }
    }

    suspend fun fetchComputerOverview(
        profile: ServerProfile,
        previous: ComputerOverview? = null
    ): ComputerOverview {
        val startMs = System.currentTimeMillis()
        val prevSnap = overviewSnapshots[profile.id] ?: MainDataSnapshot()
        val snap = try {
            syncMainData(profile, prevSnap).also { overviewSnapshots[profile.id] = it }
        } catch (e: Throwable) {
            overviewSnapshots.remove(profile.id)
            throw e
        }
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        val needBuildInfo = !buildInfoCache.containsKey(profile.id)
        val needPrefs = !savePathAndPortCache.containsKey(profile.id)
        if (needBuildInfo || needPrefs) {
            coroutineScope {
                if (needBuildInfo) {
                    launch {
                        runCatching {
                            val bi = executeAuthenticated(profile, "app/buildInfo") {
                                MainDataMerger.parseBuildInfo(JSONObject(it))
                            }
                            buildInfoCache[profile.id] = bi
                        }
                    }
                }
                if (needPrefs) {
                    launch {
                        runCatching {
                            val rp = getRemotePreferences(profile)
                            savePathAndPortCache[profile.id] = rp.savePath to rp.listenPort
                        }
                    }
                }
            }
        }

        val buildInfo = buildInfoCache[profile.id] ?: previous?.buildInfo ?: QbitBuildInfo()
        val pathAndPort = savePathAndPortCache[profile.id]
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
            latencyMs = latency,
            appVersion = snap.appVersion,
            webApiVersion = snap.webApiVersion,
            buildInfo = buildInfo,
            connectedUrl = snap.connectedUrl,
            usingFallbackUrl = snap.usingFallbackUrl,
            serverState = snap.serverState,
            defaultSavePath = pathAndPort?.first ?: previous?.defaultSavePath ?: "",
            listenPort = pathAndPort?.second ?: previous?.listenPort ?: 0,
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
