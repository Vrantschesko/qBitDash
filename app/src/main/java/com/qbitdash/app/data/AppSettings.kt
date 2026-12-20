package com.qbitdash.app.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.util.SecretCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.enums.enumEntries

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "qbitdash_settings")

enum class ThemeMode(val label: String) {
    SYSTEM("Follow System Theme"),
    DARK("Always Dark"),
    LIGHT("Always Light")
}

enum class CardDensity(val label: String) {
    COMPACT("Compact (More torrents per screen)"),
    COMFORTABLE("Comfortable (Balanced)"),
    DETAILED("Detailed (Extra stats & paths)")
}

enum class TorrentSortField(val label: String) {
    ADDED_ON("Date Added"),
    NAME("Name"),
    DL_SPEED("Download Speed"),
    UP_SPEED("Upload Speed"),
    SESSION_UP("Session Upload"),
    SESSION_DL("Session Download"),
    TOTAL_UP("Total Upload"),
    TOTAL_DL("Total Download"),
    PROGRESS("Progress"),
    SIZE("Size"),
    ETA("ETA"),
    RATIO("Share Ratio"),
    PRIORITY("Queue Priority")
}

enum class SwipeCardAction(val label: String) {
    TOGGLE_PAUSE("Pause / Resume"),
    FORCE_START("Force Start"),
    RECHECK("Force Recheck"),
    DELETE("Delete Prompt"),
    NONE("Disabled")
}

enum class SpeedDisplayOrder(val label: String) {
    BYTES_ONLY("Bytes Only (MiB/s or MB/s)"),
    BITS_ONLY("Bits Only (Mbps)"),
    BYTES_THEN_BITS("MiB/s (Mbps)"),
    BITS_THEN_BYTES("Mbps (MiB/s)"),
    BINARY_THEN_DECIMAL("MiB/s (MB/s)")
}

enum class BracketStyle(val label: String, val open: String, val close: String) {
    ROUND("Parentheses ( )", "(", ")"),
    SQUARE("Square [ ]", "[", "]")
}

enum class DecimalPrecision(val label: String) {
    AUTO("Auto"),
    ZERO("0 (42)"),
    ONE("1 (42.5)"),
    TWO("2 (42.54)")
}

enum class ProgressBarThickness(val label: String, val dpValue: Int) {
    THIN("Thin (3dp)", 3),
    NORMAL("Normal (6dp)", 6),
    BOLD("Bold (9dp)", 9)
}

enum class GraphColorPalette(val label: String) {
    CYAN_EMERALD("Sky Blue & Emerald"),
    CYAN_AMBER("Sky Blue & Orange"),
    BLUE_MAGENTA("Electric Blue & Magenta"),
    MATERIAL_YOU("Material You (Dynamic)"),
    CUSTOM("Custom Colors")
}

enum class PeerSortOption(val label: String) {
    DOWN_SPEED("Down Speed"),
    UP_SPEED("Up Speed"),
    DOWNLOADED("Most Downloaded"),
    UPLOADED("Most Uploaded")
}

enum class GraphLineThickness(val label: String, val strokePx: Float) {
    THIN("Thin", 2.5f),
    NORMAL("Normal", 4.2f),
    BOLD("Bold", 6.5f)
}

@Immutable
data class AppSettings(
    val hasCompletedSetup: Boolean = false,
    val servers: List<ServerProfile> = emptyList(),
    val activeServerId: String = "",

    // Background & Notification Tray
    val backgroundServiceEnabled: Boolean = false,
    val autoStartServiceOnBoot: Boolean = false,
    val foregroundPollIntervalMs: Long = 2000L,
    val backgroundPollIntervalMs: Long = 5000L,
    val wifiOnlyBackgroundSync: Boolean = false,
    val notifShowActiveCounts: Boolean = true,
    val notifShowFreeDiskSpace: Boolean = true,
    val notifShowSessionTotals: Boolean = false,
    val notifShowAltSpeedBadge: Boolean = true,
    val notifShowActionButtons: Boolean = true,
    val notifHighPriority: Boolean = false,

    // Alerts
    val notifyOnServerOffline: Boolean = true,
    val offlineAlertFailureThreshold: Int = 3,
    val notifyOnServerBackOnline: Boolean = true,
    val notifyOnTorrentCompleted: Boolean = true,
    val notifyOnLowDiskSpace: Boolean = false,
    val lowDiskSpaceThresholdGb: Int = 20,

    // Appearance & Display
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColors: Boolean = true,
    val amoledPureBlack: Boolean = false,
    val cardDensity: CardDensity = CardDensity.COMFORTABLE,
    val showSpeedGraph: Boolean = true,
    val showCategoryAndTagsOnCards: Boolean = true,
    val showTrackerOnCards: Boolean = false,
    val showSeedsPeersOnCards: Boolean = true,
    val showSavePathOnCards: Boolean = false,
    val keepScreenAwake: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,

    // Units, Sorting & Gestures
    val useBinaryUnits: Boolean = true,
    val showSpeedInBits: Boolean = false,
    val hideZeroSpeeds: Boolean = false,
    val defaultFilterGroup: TorrentStateGroup = TorrentStateGroup.ALL,
    val defaultSortField: TorrentSortField = TorrentSortField.ADDED_ON,
    val defaultSortAscending: Boolean = false,
    val swipeRightAction: SwipeCardAction = SwipeCardAction.TOGGLE_PAUSE,
    val swipeLeftAction: SwipeCardAction = SwipeCardAction.DELETE,
    val confirmBeforeDelete: Boolean = true,
    val defaultDeleteFilesWithTorrent: Boolean = false,
    val confirmGlobalPauseResume: Boolean = true,
    val autoDetectClipboardMagnet: Boolean = true,

    // Add Torrent Defaults
    val defaultAddStartPaused: Boolean = false,
    val defaultAddSequential: Boolean = false,
    val defaultAddFirstLastPiecePrio: Boolean = false,
    val defaultAddSkipHashCheck: Boolean = false,
    val defaultAddAutoTmm: Boolean = false,
    val defaultAddContentLayout: String = "Original",
    val defaultSavePathOverride: String = "",
    val rememberLastUsedCategory: Boolean = true,
    val lastUsedCategory: String = "",

    // Advanced Tab Options (Dual Speeds, Precision, Card Telemetry, Alerts, Automation)
    val showDualSpeedInBrackets: Boolean = false,
    val speedDisplayOrder: SpeedDisplayOrder = SpeedDisplayOrder.BYTES_ONLY,
    val bracketStyle: BracketStyle = BracketStyle.ROUND,
    val decimalPrecision: DecimalPrecision = DecimalPrecision.AUTO,
    val showDualSpeedInNotification: Boolean = false,
    val showDualSizeInBrackets: Boolean = false,
    val showExactProgressDecimals: Boolean = false,
    val showRemainingSizeOnCards: Boolean = false,
    val alwaysShowRatioOnCards: Boolean = false,
    val showQueuePositionOnCards: Boolean = true,
    val showInfoHashOnCards: Boolean = false,
    val showPerTorrentLimitsOnCards: Boolean = true,
    val speedGraphHistorySize: Int = 60,
    val progressBarThickness: ProgressBarThickness = ProgressBarThickness.NORMAL,
    val use24HourClock: Boolean = true,
    val autoExpandAddTorrentAdvanced: Boolean = false,
    val showFleetSummaryBanner: Boolean = true,
    val autoPollAllComputers: Boolean = true,
    val notifyOnTorrentError: Boolean = true,
    val notifyOnHighDiskQueue: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: Int = 23,
    val quietHoursEnd: Int = 7,
    val idleSlowPollingEnabled: Boolean = false,
    val includePasswordsInExport: Boolean = false,
    val showStatusAndSortBar: Boolean = true,
    val showCategoryAndTagFilterBar: Boolean = true,

    // Speed Graph & Colors
    val graphColorPalette: GraphColorPalette = GraphColorPalette.CYAN_EMERALD,
    val customDlColorArgb: Long = 0xFF38BDF8L,
    val customUlColorArgb: Long = 0xFF34D399L,
    val graphHeightDp: Int = 68,
    val graphFillArea: Boolean = true,
    val graphSmoothCurves: Boolean = true,
    val graphShowGridAndScale: Boolean = true,
    val graphShowYAxisScale: Boolean = true,
    val graphShowLatestCallout: Boolean = false,
    val graphShowPeakStat: Boolean = true,
    val graphShowAvgStat: Boolean = false,
    val graphShowLegend: Boolean = true,
    val graphLineThickness: GraphLineThickness = GraphLineThickness.NORMAL,
    val graphShowDownloadLine: Boolean = true,
    val graphShowUploadLine: Boolean = true,
    val showFleetSpeedGraph: Boolean = true,
    val peerSortOption: PeerSortOption = PeerSortOption.DOWN_SPEED,
    val peerSortDescending: Boolean = true,
    val altSpeedEmoji: String = "🐢",
    val normalSpeedEmoji: String = "⚡",
    val showSessionTransferTotals: Boolean = false
) {
    fun effectiveAltEmoji(): String = altSpeedEmoji.trim().ifBlank { "🐢" }
    fun effectiveNormalEmoji(): String = normalSpeedEmoji.trim().ifBlank { "⚡" }
    val activeServer: ServerProfile?
        get() = servers.firstOrNull { it.id == activeServerId } ?: servers.firstOrNull()

    fun effectiveSpeedOrder(): SpeedDisplayOrder = when {
        showDualSpeedInBrackets -> when (speedDisplayOrder) {
            SpeedDisplayOrder.BYTES_THEN_BITS,
            SpeedDisplayOrder.BITS_THEN_BYTES,
            SpeedDisplayOrder.BINARY_THEN_DECIMAL -> speedDisplayOrder
            SpeedDisplayOrder.BITS_ONLY -> SpeedDisplayOrder.BITS_THEN_BYTES
            SpeedDisplayOrder.BYTES_ONLY -> if (showSpeedInBits) SpeedDisplayOrder.BITS_THEN_BYTES else SpeedDisplayOrder.BYTES_THEN_BITS
        }
        speedDisplayOrder == SpeedDisplayOrder.BITS_ONLY || showSpeedInBits -> SpeedDisplayOrder.BITS_ONLY
        else -> SpeedDisplayOrder.BYTES_ONLY
    }
}

@Stable
class SettingsRepository(private val context: Context) {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cachedSnapshot: AppSettings? = null

    @Volatile
    private var cachedServersRawJson: String? = null

    @Volatile
    private var cachedServersList: List<ServerProfile> = emptyList()

    private fun decodeServersCached(raw: String?): List<ServerProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        if (raw == cachedServersRawJson) return cachedServersList
        val parsed = parseServersJson(raw)
        cachedServersRawJson = raw
        cachedServersList = parsed
        return parsed
    }

    private object Keys {
        val HAS_COMPLETED_SETUP = booleanPreferencesKey("has_completed_setup")
        val SERVERS_JSON = stringPreferencesKey("servers_json")
        val ACTIVE_SERVER_ID = stringPreferencesKey("active_server_id")

        val BG_SERVICE_ENABLED = booleanPreferencesKey("bg_service_enabled")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val FG_POLL_MS = longPreferencesKey("fg_poll_ms")
        val BG_POLL_MS = longPreferencesKey("bg_poll_ms")
        val WIFI_ONLY_BG = booleanPreferencesKey("wifi_only_bg")
        val NOTIF_ACTIVE_COUNTS = booleanPreferencesKey("notif_active_counts")
        val NOTIF_FREE_DISK = booleanPreferencesKey("notif_free_disk")
        val NOTIF_SESSION_TOTALS = booleanPreferencesKey("notif_session_totals")
        val NOTIF_ALT_BADGE = booleanPreferencesKey("notif_alt_badge")
        val NOTIF_ACTION_BUTTONS = booleanPreferencesKey("notif_action_buttons")
        val NOTIF_HIGH_PRIORITY = booleanPreferencesKey("notif_high_priority")

        val NOTIFY_OFFLINE = booleanPreferencesKey("notify_offline")
        val OFFLINE_THRESHOLD = intPreferencesKey("offline_threshold")
        val NOTIFY_BACK_ONLINE = booleanPreferencesKey("notify_back_online")
        val NOTIFY_COMPLETED = booleanPreferencesKey("notify_completed")
        val NOTIFY_LOW_DISK = booleanPreferencesKey("notify_low_disk")
        val LOW_DISK_GB = intPreferencesKey("low_disk_gb")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val CARD_DENSITY = stringPreferencesKey("card_density")
        val SHOW_SPEED_GRAPH = booleanPreferencesKey("show_speed_graph")
        val SHOW_CAT_TAGS = booleanPreferencesKey("show_cat_tags")
        val SHOW_TRACKER = booleanPreferencesKey("show_tracker")
        val SHOW_SEEDS_PEERS = booleanPreferencesKey("show_seeds_peers")
        val SHOW_SAVE_PATH = booleanPreferencesKey("show_save_path")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")

        val BINARY_UNITS = booleanPreferencesKey("binary_units")
        val SPEED_IN_BITS = booleanPreferencesKey("speed_in_bits")
        val HIDE_ZERO_SPEEDS = booleanPreferencesKey("hide_zero_speeds")
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")
        val DEFAULT_SORT_FIELD = stringPreferencesKey("default_sort_field")
        val DEFAULT_SORT_ASC = booleanPreferencesKey("default_sort_asc")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
        val DEFAULT_DELETE_FILES = booleanPreferencesKey("default_delete_files")
        val CONFIRM_GLOBAL_PAUSE = booleanPreferencesKey("confirm_global_pause")
        val AUTO_CLIPBOARD_MAGNET = booleanPreferencesKey("auto_clipboard_magnet")

        val ADD_START_PAUSED = booleanPreferencesKey("add_start_paused")
        val ADD_SEQUENTIAL = booleanPreferencesKey("add_sequential")
        val ADD_FIRST_LAST = booleanPreferencesKey("add_first_last")
        val ADD_SKIP_CHECK = booleanPreferencesKey("add_skip_check")
        val ADD_AUTO_TMM = booleanPreferencesKey("add_auto_tmm")
        val ADD_CONTENT_LAYOUT = stringPreferencesKey("add_content_layout")
        val ADD_SAVE_PATH = stringPreferencesKey("add_save_path")
        val REMEMBER_LAST_CATEGORY = booleanPreferencesKey("remember_last_category")
        val LAST_USED_CATEGORY = stringPreferencesKey("last_used_category")

        // Advanced keys
        val DUAL_SPEED_BRACKETS = booleanPreferencesKey("dual_speed_brackets")
        val SPEED_DISPLAY_ORDER = stringPreferencesKey("speed_display_order")
        val BRACKET_STYLE = stringPreferencesKey("bracket_style")
        val DECIMAL_PRECISION = stringPreferencesKey("decimal_precision")
        val DUAL_SPEED_NOTIF = booleanPreferencesKey("dual_speed_notif")
        val DUAL_SIZE_BRACKETS = booleanPreferencesKey("dual_size_brackets")
        val EXACT_PROGRESS_DECIMALS = booleanPreferencesKey("exact_progress_decimals")
        val SHOW_REMAINING_CARDS = booleanPreferencesKey("show_remaining_cards")
        val ALWAYS_SHOW_RATIO = booleanPreferencesKey("always_show_ratio")
        val SHOW_QUEUE_POS = booleanPreferencesKey("show_queue_pos")
        val SHOW_INFO_HASH = booleanPreferencesKey("show_info_hash")
        val SHOW_TORRENT_LIMITS = booleanPreferencesKey("show_torrent_limits")
        val GRAPH_HISTORY_SIZE = intPreferencesKey("graph_history_size")
        val PROGRESS_BAR_THICKNESS = stringPreferencesKey("progress_bar_thickness")
        val USE_24_HOUR_CLOCK = booleanPreferencesKey("use_24_hour_clock")
        val AUTO_EXPAND_ADD_ADV = booleanPreferencesKey("auto_expand_add_adv")
        val SHOW_FLEET_BANNER = booleanPreferencesKey("show_fleet_banner")
        val AUTO_POLL_ALL_PCS = booleanPreferencesKey("auto_poll_all_pcs")
        val NOTIFY_TORRENT_ERROR = booleanPreferencesKey("notify_torrent_error")
        val NOTIFY_HIGH_DISK_QUEUE = booleanPreferencesKey("notify_high_disk_queue")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
        val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
        val IDLE_SLOW_POLL = booleanPreferencesKey("idle_slow_poll")
        val EXPORT_PASSWORDS = booleanPreferencesKey("export_passwords")
        val SHOW_STATUS_SORT_BAR = booleanPreferencesKey("show_status_sort_bar")
        val SHOW_CAT_TAG_FILTER_BAR = booleanPreferencesKey("show_cat_tag_filter_bar")
        val GRAPH_COLOR_PALETTE = stringPreferencesKey("graph_color_palette")
        val GRAPH_CUSTOM_DL_COLOR = longPreferencesKey("graph_custom_dl_color")
        val GRAPH_CUSTOM_UL_COLOR = longPreferencesKey("graph_custom_ul_color")
        val GRAPH_HEIGHT_DP = intPreferencesKey("graph_height_dp")
        val GRAPH_FILL_AREA = booleanPreferencesKey("graph_fill_area")
        val GRAPH_SMOOTH_CURVES = booleanPreferencesKey("graph_smooth_curves")
        val GRAPH_SHOW_GRID = booleanPreferencesKey("graph_show_grid")
        val GRAPH_SHOW_Y_SCALE = booleanPreferencesKey("graph_show_y_scale")
        val GRAPH_SHOW_LATEST_CALLOUT = booleanPreferencesKey("graph_show_latest_callout")
        val GRAPH_SHOW_PEAK_STAT = booleanPreferencesKey("graph_show_peak_stat")
        val GRAPH_SHOW_AVG_STAT = booleanPreferencesKey("graph_show_avg_stat")
        val GRAPH_SHOW_LEGEND = booleanPreferencesKey("graph_show_legend")
        val GRAPH_LINE_THICKNESS = stringPreferencesKey("graph_line_thickness")
        val GRAPH_SHOW_DL = booleanPreferencesKey("graph_show_dl")
        val GRAPH_SHOW_UL = booleanPreferencesKey("graph_show_ul")
        val SHOW_FLEET_GRAPH = booleanPreferencesKey("show_fleet_graph")
        val PEER_SORT_OPTION = stringPreferencesKey("peer_sort_option")
        val PEER_SORT_DESCENDING = booleanPreferencesKey("peer_sort_descending")
        val ALT_SPEED_EMOJI = stringPreferencesKey("alt_speed_emoji")
        val NORMAL_SPEED_EMOJI = stringPreferencesKey("normal_speed_emoji")
        val SHOW_SESSION_TOTALS = booleanPreferencesKey("show_session_totals")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val servers = decodeServersCached(prefs[Keys.SERVERS_JSON])
        AppSettings(
            hasCompletedSetup = prefs[Keys.HAS_COMPLETED_SETUP] ?: false,
            servers = servers,
            activeServerId = prefs[Keys.ACTIVE_SERVER_ID] ?: (servers.firstOrNull()?.id ?: ""),

            backgroundServiceEnabled = prefs[Keys.BG_SERVICE_ENABLED] ?: false,
            autoStartServiceOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: false,
            foregroundPollIntervalMs = (prefs[Keys.FG_POLL_MS] ?: 2000L).coerceIn(1000L, 60000L),
            backgroundPollIntervalMs = (prefs[Keys.BG_POLL_MS] ?: 5000L).coerceIn(2000L, 600000L),
            wifiOnlyBackgroundSync = prefs[Keys.WIFI_ONLY_BG] ?: false,
            notifShowActiveCounts = prefs[Keys.NOTIF_ACTIVE_COUNTS] ?: true,
            notifShowFreeDiskSpace = prefs[Keys.NOTIF_FREE_DISK] ?: true,
            notifShowSessionTotals = prefs[Keys.NOTIF_SESSION_TOTALS] ?: false,
            notifShowAltSpeedBadge = prefs[Keys.NOTIF_ALT_BADGE] ?: true,
            notifShowActionButtons = prefs[Keys.NOTIF_ACTION_BUTTONS] ?: true,
            notifHighPriority = prefs[Keys.NOTIF_HIGH_PRIORITY] ?: false,

            notifyOnServerOffline = prefs[Keys.NOTIFY_OFFLINE] ?: true,
            offlineAlertFailureThreshold = (prefs[Keys.OFFLINE_THRESHOLD] ?: 3).coerceIn(1, 15),
            notifyOnServerBackOnline = prefs[Keys.NOTIFY_BACK_ONLINE] ?: true,
            notifyOnTorrentCompleted = prefs[Keys.NOTIFY_COMPLETED] ?: true,
            notifyOnLowDiskSpace = prefs[Keys.NOTIFY_LOW_DISK] ?: false,
            lowDiskSpaceThresholdGb = (prefs[Keys.LOW_DISK_GB] ?: 20).coerceIn(1, 2000),

            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
            useDynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: true,
            amoledPureBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            cardDensity = enumOrDefault(prefs[Keys.CARD_DENSITY], CardDensity.COMFORTABLE),
            showSpeedGraph = prefs[Keys.SHOW_SPEED_GRAPH] ?: true,
            showCategoryAndTagsOnCards = prefs[Keys.SHOW_CAT_TAGS] ?: true,
            showTrackerOnCards = prefs[Keys.SHOW_TRACKER] ?: false,
            showSeedsPeersOnCards = prefs[Keys.SHOW_SEEDS_PEERS] ?: true,
            showSavePathOnCards = prefs[Keys.SHOW_SAVE_PATH] ?: false,
            keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: false,
            hapticFeedbackEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,

            useBinaryUnits = prefs[Keys.BINARY_UNITS] ?: true,
            showSpeedInBits = prefs[Keys.SPEED_IN_BITS] ?: false,
            hideZeroSpeeds = prefs[Keys.HIDE_ZERO_SPEEDS] ?: false,
            defaultFilterGroup = enumOrDefault(prefs[Keys.DEFAULT_FILTER], TorrentStateGroup.ALL),
            defaultSortField = enumOrDefault(prefs[Keys.DEFAULT_SORT_FIELD], TorrentSortField.ADDED_ON),
            defaultSortAscending = prefs[Keys.DEFAULT_SORT_ASC] ?: false,
            swipeRightAction = enumOrDefault(prefs[Keys.SWIPE_RIGHT], SwipeCardAction.TOGGLE_PAUSE),
            swipeLeftAction = enumOrDefault(prefs[Keys.SWIPE_LEFT], SwipeCardAction.DELETE),
            confirmBeforeDelete = prefs[Keys.CONFIRM_DELETE] ?: true,
            defaultDeleteFilesWithTorrent = prefs[Keys.DEFAULT_DELETE_FILES] ?: false,
            confirmGlobalPauseResume = prefs[Keys.CONFIRM_GLOBAL_PAUSE] ?: true,
            autoDetectClipboardMagnet = prefs[Keys.AUTO_CLIPBOARD_MAGNET] ?: true,

            defaultAddStartPaused = prefs[Keys.ADD_START_PAUSED] ?: false,
            defaultAddSequential = prefs[Keys.ADD_SEQUENTIAL] ?: false,
            defaultAddFirstLastPiecePrio = prefs[Keys.ADD_FIRST_LAST] ?: false,
            defaultAddSkipHashCheck = prefs[Keys.ADD_SKIP_CHECK] ?: false,
            defaultAddAutoTmm = prefs[Keys.ADD_AUTO_TMM] ?: false,
            defaultAddContentLayout = prefs[Keys.ADD_CONTENT_LAYOUT] ?: "Original",
            defaultSavePathOverride = prefs[Keys.ADD_SAVE_PATH] ?: "",
            rememberLastUsedCategory = prefs[Keys.REMEMBER_LAST_CATEGORY] ?: true,
            lastUsedCategory = prefs[Keys.LAST_USED_CATEGORY] ?: "",

            showDualSpeedInBrackets = prefs[Keys.DUAL_SPEED_BRACKETS] ?: false,
            speedDisplayOrder = enumOrDefault(prefs[Keys.SPEED_DISPLAY_ORDER], SpeedDisplayOrder.BYTES_ONLY),
            bracketStyle = enumOrDefault(prefs[Keys.BRACKET_STYLE], BracketStyle.ROUND),
            decimalPrecision = enumOrDefault(prefs[Keys.DECIMAL_PRECISION], DecimalPrecision.AUTO),
            showDualSpeedInNotification = prefs[Keys.DUAL_SPEED_NOTIF] ?: false,
            showDualSizeInBrackets = prefs[Keys.DUAL_SIZE_BRACKETS] ?: false,
            showExactProgressDecimals = prefs[Keys.EXACT_PROGRESS_DECIMALS] ?: false,
            showRemainingSizeOnCards = prefs[Keys.SHOW_REMAINING_CARDS] ?: false,
            alwaysShowRatioOnCards = prefs[Keys.ALWAYS_SHOW_RATIO] ?: false,
            showQueuePositionOnCards = prefs[Keys.SHOW_QUEUE_POS] ?: true,
            showInfoHashOnCards = prefs[Keys.SHOW_INFO_HASH] ?: false,
            showPerTorrentLimitsOnCards = prefs[Keys.SHOW_TORRENT_LIMITS] ?: true,
            speedGraphHistorySize = (prefs[Keys.GRAPH_HISTORY_SIZE] ?: 60).coerceIn(20, 300),
            progressBarThickness = enumOrDefault(prefs[Keys.PROGRESS_BAR_THICKNESS], ProgressBarThickness.NORMAL),
            use24HourClock = prefs[Keys.USE_24_HOUR_CLOCK] ?: true,
            autoExpandAddTorrentAdvanced = prefs[Keys.AUTO_EXPAND_ADD_ADV] ?: false,
            showFleetSummaryBanner = prefs[Keys.SHOW_FLEET_BANNER] ?: true,
            autoPollAllComputers = prefs[Keys.AUTO_POLL_ALL_PCS] ?: true,
            notifyOnTorrentError = prefs[Keys.NOTIFY_TORRENT_ERROR] ?: true,
            notifyOnHighDiskQueue = prefs[Keys.NOTIFY_HIGH_DISK_QUEUE] ?: false,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietHoursStart = (prefs[Keys.QUIET_HOURS_START] ?: 23).coerceIn(0, 23),
            quietHoursEnd = (prefs[Keys.QUIET_HOURS_END] ?: 7).coerceIn(0, 23),
            idleSlowPollingEnabled = prefs[Keys.IDLE_SLOW_POLL] ?: false,
            includePasswordsInExport = prefs[Keys.EXPORT_PASSWORDS] ?: false,
            showStatusAndSortBar = prefs[Keys.SHOW_STATUS_SORT_BAR] ?: true,
            showCategoryAndTagFilterBar = prefs[Keys.SHOW_CAT_TAG_FILTER_BAR] ?: true,
            graphColorPalette = enumOrDefault(prefs[Keys.GRAPH_COLOR_PALETTE], GraphColorPalette.CYAN_EMERALD),
            customDlColorArgb = prefs[Keys.GRAPH_CUSTOM_DL_COLOR] ?: 0xFF38BDF8L,
            customUlColorArgb = prefs[Keys.GRAPH_CUSTOM_UL_COLOR] ?: 0xFF34D399L,
            graphHeightDp = (prefs[Keys.GRAPH_HEIGHT_DP] ?: 68).coerceIn(44, 150),
            graphFillArea = prefs[Keys.GRAPH_FILL_AREA] ?: true,
            graphSmoothCurves = prefs[Keys.GRAPH_SMOOTH_CURVES] ?: true,
            graphShowGridAndScale = prefs[Keys.GRAPH_SHOW_GRID] ?: true,
            graphShowYAxisScale = prefs[Keys.GRAPH_SHOW_Y_SCALE] ?: true,
            graphShowLatestCallout = prefs[Keys.GRAPH_SHOW_LATEST_CALLOUT] ?: false,
            graphShowPeakStat = prefs[Keys.GRAPH_SHOW_PEAK_STAT] ?: true,
            graphShowAvgStat = prefs[Keys.GRAPH_SHOW_AVG_STAT] ?: false,
            graphShowLegend = prefs[Keys.GRAPH_SHOW_LEGEND] ?: true,
            graphLineThickness = enumOrDefault(prefs[Keys.GRAPH_LINE_THICKNESS], GraphLineThickness.NORMAL),
            graphShowDownloadLine = prefs[Keys.GRAPH_SHOW_DL] ?: true,
            graphShowUploadLine = prefs[Keys.GRAPH_SHOW_UL] ?: true,
            showFleetSpeedGraph = prefs[Keys.SHOW_FLEET_GRAPH] ?: true,
            peerSortOption = enumOrDefault(prefs[Keys.PEER_SORT_OPTION], PeerSortOption.DOWN_SPEED),
            peerSortDescending = prefs[Keys.PEER_SORT_DESCENDING] ?: true,
            altSpeedEmoji = prefs[Keys.ALT_SPEED_EMOJI] ?: "🐢",
            normalSpeedEmoji = prefs[Keys.NORMAL_SPEED_EMOJI] ?: "⚡",
            showSessionTransferTotals = prefs[Keys.SHOW_SESSION_TOTALS] ?: false
        ).also { cachedSnapshot = it }
    }.distinctUntilChanged()

    init {
        repoScope.launch {
            runCatching {
                settingsFlow.collect { cachedSnapshot = it }
            }
        }
    }

    suspend fun getSnapshot(): AppSettings =
        cachedSnapshot ?: settingsFlow.first().also { cachedSnapshot = it }

    /**
     * Automatically re-saves any legacy plaintext server passwords / custom header values
     * using Android Keystore AES-256-GCM encryption on startup.
     */
    suspend fun migratePlaintextSecretsIfNeeded() {
        runCatching {
            val prefs = context.dataStore.data.first()
            val raw = prefs[Keys.SERVERS_JSON] ?: return@runCatching
            val arr = JSONArray(raw)
            var needsMigration = false
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pw = o.optString("password", "")
                val hv = o.optString("customHeaderValue", "")
                if ((pw.isNotEmpty() && !SecretCrypto.isEncrypted(pw)) ||
                    (hv.isNotEmpty() && !SecretCrypto.isEncrypted(hv))
                ) {
                    needsMigration = true
                    break
                }
            }
            if (needsMigration) {
                val decoded = parseServersJson(raw)
                context.dataStore.edit { mutable ->
                    mutable[Keys.SERVERS_JSON] = encodeServersJson(decoded)
                }
            }
        }
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = getSnapshot()
        val updated = transform(current)
        saveFullSettings(updated)
    }

    suspend fun saveFullSettings(s: AppSettings) {
        cachedSnapshot = s
        val encodedServers = encodeServersJson(s.servers)
        cachedServersRawJson = encodedServers
        cachedServersList = s.servers
        context.dataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_SETUP] = s.hasCompletedSetup
            prefs[Keys.SERVERS_JSON] = encodedServers
            prefs[Keys.ACTIVE_SERVER_ID] = s.activeServerId

            prefs[Keys.BG_SERVICE_ENABLED] = s.backgroundServiceEnabled
            prefs[Keys.AUTO_START_ON_BOOT] = s.autoStartServiceOnBoot
            prefs[Keys.FG_POLL_MS] = s.foregroundPollIntervalMs
            prefs[Keys.BG_POLL_MS] = s.backgroundPollIntervalMs
            prefs[Keys.WIFI_ONLY_BG] = s.wifiOnlyBackgroundSync
            prefs[Keys.NOTIF_ACTIVE_COUNTS] = s.notifShowActiveCounts
            prefs[Keys.NOTIF_FREE_DISK] = s.notifShowFreeDiskSpace
            prefs[Keys.NOTIF_SESSION_TOTALS] = s.notifShowSessionTotals
            prefs[Keys.NOTIF_ALT_BADGE] = s.notifShowAltSpeedBadge
            prefs[Keys.NOTIF_ACTION_BUTTONS] = s.notifShowActionButtons
            prefs[Keys.NOTIF_HIGH_PRIORITY] = s.notifHighPriority

            prefs[Keys.NOTIFY_OFFLINE] = s.notifyOnServerOffline
            prefs[Keys.OFFLINE_THRESHOLD] = s.offlineAlertFailureThreshold
            prefs[Keys.NOTIFY_BACK_ONLINE] = s.notifyOnServerBackOnline
            prefs[Keys.NOTIFY_COMPLETED] = s.notifyOnTorrentCompleted
            prefs[Keys.NOTIFY_LOW_DISK] = s.notifyOnLowDiskSpace
            prefs[Keys.LOW_DISK_GB] = s.lowDiskSpaceThresholdGb

            prefs[Keys.THEME_MODE] = s.themeMode.name
            prefs[Keys.DYNAMIC_COLORS] = s.useDynamicColors
            prefs[Keys.AMOLED_BLACK] = s.amoledPureBlack
            prefs[Keys.CARD_DENSITY] = s.cardDensity.name
            prefs[Keys.SHOW_SPEED_GRAPH] = s.showSpeedGraph
            prefs[Keys.SHOW_CAT_TAGS] = s.showCategoryAndTagsOnCards
            prefs[Keys.SHOW_TRACKER] = s.showTrackerOnCards
            prefs[Keys.SHOW_SEEDS_PEERS] = s.showSeedsPeersOnCards
            prefs[Keys.SHOW_SAVE_PATH] = s.showSavePathOnCards
            prefs[Keys.KEEP_SCREEN_AWAKE] = s.keepScreenAwake
            prefs[Keys.HAPTICS_ENABLED] = s.hapticFeedbackEnabled

            prefs[Keys.BINARY_UNITS] = s.useBinaryUnits
            prefs[Keys.SPEED_IN_BITS] = s.showSpeedInBits
            prefs[Keys.HIDE_ZERO_SPEEDS] = s.hideZeroSpeeds
            prefs[Keys.DEFAULT_FILTER] = s.defaultFilterGroup.name
            prefs[Keys.DEFAULT_SORT_FIELD] = s.defaultSortField.name
            prefs[Keys.DEFAULT_SORT_ASC] = s.defaultSortAscending
            prefs[Keys.SWIPE_RIGHT] = s.swipeRightAction.name
            prefs[Keys.SWIPE_LEFT] = s.swipeLeftAction.name
            prefs[Keys.CONFIRM_DELETE] = s.confirmBeforeDelete
            prefs[Keys.DEFAULT_DELETE_FILES] = s.defaultDeleteFilesWithTorrent
            prefs[Keys.CONFIRM_GLOBAL_PAUSE] = s.confirmGlobalPauseResume
            prefs[Keys.AUTO_CLIPBOARD_MAGNET] = s.autoDetectClipboardMagnet

            prefs[Keys.ADD_START_PAUSED] = s.defaultAddStartPaused
            prefs[Keys.ADD_SEQUENTIAL] = s.defaultAddSequential
            prefs[Keys.ADD_FIRST_LAST] = s.defaultAddFirstLastPiecePrio
            prefs[Keys.ADD_SKIP_CHECK] = s.defaultAddSkipHashCheck
            prefs[Keys.ADD_AUTO_TMM] = s.defaultAddAutoTmm
            prefs[Keys.ADD_CONTENT_LAYOUT] = s.defaultAddContentLayout
            prefs[Keys.ADD_SAVE_PATH] = s.defaultSavePathOverride
            prefs[Keys.REMEMBER_LAST_CATEGORY] = s.rememberLastUsedCategory
            prefs[Keys.LAST_USED_CATEGORY] = s.lastUsedCategory

            prefs[Keys.DUAL_SPEED_BRACKETS] = s.showDualSpeedInBrackets
            prefs[Keys.SPEED_DISPLAY_ORDER] = s.speedDisplayOrder.name
            prefs[Keys.BRACKET_STYLE] = s.bracketStyle.name
            prefs[Keys.DECIMAL_PRECISION] = s.decimalPrecision.name
            prefs[Keys.DUAL_SPEED_NOTIF] = s.showDualSpeedInNotification
            prefs[Keys.DUAL_SIZE_BRACKETS] = s.showDualSizeInBrackets
            prefs[Keys.EXACT_PROGRESS_DECIMALS] = s.showExactProgressDecimals
            prefs[Keys.SHOW_REMAINING_CARDS] = s.showRemainingSizeOnCards
            prefs[Keys.ALWAYS_SHOW_RATIO] = s.alwaysShowRatioOnCards
            prefs[Keys.SHOW_QUEUE_POS] = s.showQueuePositionOnCards
            prefs[Keys.SHOW_INFO_HASH] = s.showInfoHashOnCards
            prefs[Keys.SHOW_TORRENT_LIMITS] = s.showPerTorrentLimitsOnCards
            prefs[Keys.GRAPH_HISTORY_SIZE] = s.speedGraphHistorySize
            prefs[Keys.PROGRESS_BAR_THICKNESS] = s.progressBarThickness.name
            prefs[Keys.USE_24_HOUR_CLOCK] = s.use24HourClock
            prefs[Keys.AUTO_EXPAND_ADD_ADV] = s.autoExpandAddTorrentAdvanced
            prefs[Keys.SHOW_FLEET_BANNER] = s.showFleetSummaryBanner
            prefs[Keys.AUTO_POLL_ALL_PCS] = s.autoPollAllComputers
            prefs[Keys.NOTIFY_TORRENT_ERROR] = s.notifyOnTorrentError
            prefs[Keys.NOTIFY_HIGH_DISK_QUEUE] = s.notifyOnHighDiskQueue
            prefs[Keys.QUIET_HOURS_ENABLED] = s.quietHoursEnabled
            prefs[Keys.QUIET_HOURS_START] = s.quietHoursStart
            prefs[Keys.QUIET_HOURS_END] = s.quietHoursEnd
            prefs[Keys.IDLE_SLOW_POLL] = s.idleSlowPollingEnabled
            prefs[Keys.EXPORT_PASSWORDS] = s.includePasswordsInExport
            prefs[Keys.SHOW_STATUS_SORT_BAR] = s.showStatusAndSortBar
            prefs[Keys.SHOW_CAT_TAG_FILTER_BAR] = s.showCategoryAndTagFilterBar
            prefs[Keys.GRAPH_COLOR_PALETTE] = s.graphColorPalette.name
            prefs[Keys.GRAPH_CUSTOM_DL_COLOR] = s.customDlColorArgb
            prefs[Keys.GRAPH_CUSTOM_UL_COLOR] = s.customUlColorArgb
            prefs[Keys.GRAPH_HEIGHT_DP] = s.graphHeightDp
            prefs[Keys.GRAPH_FILL_AREA] = s.graphFillArea
            prefs[Keys.GRAPH_SMOOTH_CURVES] = s.graphSmoothCurves
            prefs[Keys.GRAPH_SHOW_GRID] = s.graphShowGridAndScale
            prefs[Keys.GRAPH_SHOW_Y_SCALE] = s.graphShowYAxisScale
            prefs[Keys.GRAPH_SHOW_LATEST_CALLOUT] = s.graphShowLatestCallout
            prefs[Keys.GRAPH_SHOW_PEAK_STAT] = s.graphShowPeakStat
            prefs[Keys.GRAPH_SHOW_AVG_STAT] = s.graphShowAvgStat
            prefs[Keys.GRAPH_SHOW_LEGEND] = s.graphShowLegend
            prefs[Keys.GRAPH_LINE_THICKNESS] = s.graphLineThickness.name
            prefs[Keys.GRAPH_SHOW_DL] = s.graphShowDownloadLine
            prefs[Keys.GRAPH_SHOW_UL] = s.graphShowUploadLine
            prefs[Keys.SHOW_FLEET_GRAPH] = s.showFleetSpeedGraph
            prefs[Keys.PEER_SORT_OPTION] = s.peerSortOption.name
            prefs[Keys.PEER_SORT_DESCENDING] = s.peerSortDescending
            prefs[Keys.ALT_SPEED_EMOJI] = s.altSpeedEmoji
            prefs[Keys.NORMAL_SPEED_EMOJI] = s.normalSpeedEmoji
            prefs[Keys.SHOW_SESSION_TOTALS] = s.showSessionTransferTotals
        }
    }

    suspend fun upsertServer(server: ServerProfile, setActive: Boolean = true) {
        update { current ->
            val list = current.servers.toMutableList()
            val idx = list.indexOfFirst { it.id == server.id }
            if (idx >= 0) list[idx] = server else list.add(server)
            current.copy(
                servers = list,
                activeServerId = if (setActive || current.activeServerId.isBlank()) server.id else current.activeServerId
            )
        }
    }

    suspend fun deleteServer(serverId: String) {
        update { current ->
            val remaining = current.servers.filterNot { it.id == serverId }
            val nextActive = if (current.activeServerId == serverId) {
                remaining.firstOrNull()?.id ?: ""
            } else {
                current.activeServerId
            }
            current.copy(
                servers = remaining,
                activeServerId = nextActive,
                hasCompletedSetup = remaining.isNotEmpty()
            )
        }
    }

    suspend fun resetDisplayAndBehaviorDefaults() {
        update { current ->
            AppSettings(
                hasCompletedSetup = current.hasCompletedSetup,
                servers = current.servers,
                activeServerId = current.activeServerId,
                backgroundServiceEnabled = current.backgroundServiceEnabled
            )
        }
    }

    fun exportToJsonString(s: AppSettings, includePasswords: Boolean = s.includePasswordsInExport): String {
        val root = JSONObject()
        val serversArr = JSONArray()
        s.servers.forEach { srv ->
            serversArr.put(
                JSONObject().apply {
                    put("id", srv.id)
                    put("name", srv.name)
                    put("host", srv.host)
                    put("port", srv.port)
                    put("useHttps", srv.useHttps)
                    put("trustSelfSignedSsl", srv.trustSelfSignedSsl)
                    put("basePath", srv.basePath)
                    put("fallbackUrl", srv.fallbackUrl)
                    put("username", srv.username)
                    put("password", if (includePasswords) srv.password else "")
                    put("timeoutSeconds", srv.timeoutSeconds)
                    put("customHeaderName", srv.customHeaderName)
                    put("customHeaderValue", if (includePasswords) srv.customHeaderValue else "")
                    put("isDemo", srv.isDemo)
                }
            )
        }
        root.put("servers", serversArr)
        root.put("activeServerId", s.activeServerId)
        root.put("foregroundPollIntervalMs", s.foregroundPollIntervalMs)
        root.put("backgroundPollIntervalMs", s.backgroundPollIntervalMs)
        root.put("themeMode", s.themeMode.name)
        root.put("useDynamicColors", s.useDynamicColors)
        root.put("amoledPureBlack", s.amoledPureBlack)
        root.put("cardDensity", s.cardDensity.name)
        root.put("useBinaryUnits", s.useBinaryUnits)
        root.put("showSpeedInBits", s.showSpeedInBits)
        root.put("showDualSpeedInBrackets", s.showDualSpeedInBrackets)
        root.put("speedDisplayOrder", s.speedDisplayOrder.name)
        root.put("bracketStyle", s.bracketStyle.name)
        root.put("decimalPrecision", s.decimalPrecision.name)
        root.put("showDualSpeedInNotification", s.showDualSpeedInNotification)
        root.put("showDualSizeInBrackets", s.showDualSizeInBrackets)
        root.put("showExactProgressDecimals", s.showExactProgressDecimals)
        root.put("speedGraphHistorySize", s.speedGraphHistorySize)
        root.put("notifyOnServerOffline", s.notifyOnServerOffline)
        root.put("offlineAlertFailureThreshold", s.offlineAlertFailureThreshold)
        root.put("notifyOnTorrentCompleted", s.notifyOnTorrentCompleted)
        root.put("notifyOnTorrentError", s.notifyOnTorrentError)
        root.put("quietHoursEnabled", s.quietHoursEnabled)
        root.put("quietHoursStart", s.quietHoursStart)
        root.put("quietHoursEnd", s.quietHoursEnd)
        return root.toString(2)
    }

    suspend fun importFromJsonString(jsonText: String): Result<Int> = runCatching {
        val root = JSONObject(jsonText.trim())
        val importedServers = if (root.has("servers")) {
            parseServersJson(root.getJSONArray("servers").toString())
        } else {
            emptyList()
        }
        update { cur ->
            val mergedServers = if (importedServers.isNotEmpty()) {
                val map = cur.servers.associateBy { it.id }.toMutableMap()
                importedServers.forEach { map[it.id] = it }
                map.values.toList()
            } else cur.servers

            cur.copy(
                servers = mergedServers,
                hasCompletedSetup = mergedServers.isNotEmpty() || cur.hasCompletedSetup,
                foregroundPollIntervalMs = root.optLong("foregroundPollIntervalMs", cur.foregroundPollIntervalMs).coerceIn(1000L, 60000L),
                backgroundPollIntervalMs = root.optLong("backgroundPollIntervalMs", cur.backgroundPollIntervalMs).coerceIn(2000L, 600000L),
                themeMode = enumOrDefault(root.optString("themeMode", cur.themeMode.name), cur.themeMode),
                useDynamicColors = root.optBoolean("useDynamicColors", cur.useDynamicColors),
                amoledPureBlack = root.optBoolean("amoledPureBlack", cur.amoledPureBlack),
                cardDensity = enumOrDefault(root.optString("cardDensity", cur.cardDensity.name), cur.cardDensity),
                useBinaryUnits = root.optBoolean("useBinaryUnits", cur.useBinaryUnits),
                showSpeedInBits = root.optBoolean("showSpeedInBits", cur.showSpeedInBits),
                showDualSpeedInBrackets = root.optBoolean("showDualSpeedInBrackets", cur.showDualSpeedInBrackets),
                speedDisplayOrder = enumOrDefault(root.optString("speedDisplayOrder", cur.speedDisplayOrder.name), cur.speedDisplayOrder),
                bracketStyle = enumOrDefault(root.optString("bracketStyle", cur.bracketStyle.name), cur.bracketStyle),
                decimalPrecision = enumOrDefault(root.optString("decimalPrecision", cur.decimalPrecision.name), cur.decimalPrecision),
                showDualSpeedInNotification = root.optBoolean("showDualSpeedInNotification", cur.showDualSpeedInNotification),
                showDualSizeInBrackets = root.optBoolean("showDualSizeInBrackets", cur.showDualSizeInBrackets),
                showExactProgressDecimals = root.optBoolean("showExactProgressDecimals", cur.showExactProgressDecimals),
                speedGraphHistorySize = root.optInt("speedGraphHistorySize", cur.speedGraphHistorySize).coerceIn(20, 180),
                notifyOnServerOffline = root.optBoolean("notifyOnServerOffline", cur.notifyOnServerOffline),
                offlineAlertFailureThreshold = root.optInt("offlineAlertFailureThreshold", cur.offlineAlertFailureThreshold).coerceIn(1, 15),
                notifyOnTorrentCompleted = root.optBoolean("notifyOnTorrentCompleted", cur.notifyOnTorrentCompleted),
                notifyOnTorrentError = root.optBoolean("notifyOnTorrentError", cur.notifyOnTorrentError),
                quietHoursEnabled = root.optBoolean("quietHoursEnabled", cur.quietHoursEnabled),
                quietHoursStart = root.optInt("quietHoursStart", cur.quietHoursStart).coerceIn(0, 23),
                quietHoursEnd = root.optInt("quietHoursEnd", cur.quietHoursEnd).coerceIn(0, 23)
            )
        }
        importedServers.size
    }

    companion object {
        private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
            if (raw.isNullOrBlank()) return default
            val entries = enumEntries<T>()
            for (i in 0 until entries.size) {
                val entry = entries[i]
                if (entry.name == raw) return entry
            }
            return default
        }

        fun encodeServersJson(servers: List<ServerProfile>): String {
            val arr = JSONArray()
            servers.forEach { srv ->
                arr.put(
                    JSONObject().apply {
                        put("id", srv.id)
                        put("name", srv.name)
                        put("host", srv.host)
                        put("port", srv.port)
                        put("useHttps", srv.useHttps)
                        put("trustSelfSignedSsl", srv.trustSelfSignedSsl)
                        put("basePath", srv.basePath)
                        put("fallbackUrl", srv.fallbackUrl)
                        put("username", srv.username)
                        put("password", SecretCrypto.encrypt(srv.password))
                        put("timeoutSeconds", srv.timeoutSeconds)
                        put("customHeaderName", srv.customHeaderName)
                        put("customHeaderValue", SecretCrypto.encrypt(srv.customHeaderValue))
                        put("isDemo", srv.isDemo)
                    }
                )
            }
            return arr.toString()
        }

        fun parseServersJson(raw: String?): List<ServerProfile> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            ServerProfile(
                                id = o.optString("id").ifBlank { "srv-$i" },
                                name = o.optString("name", "My PC"),
                                host = o.optString("host", ""),
                                port = o.optInt("port", 8080),
                                useHttps = o.optBoolean("useHttps", false),
                                trustSelfSignedSsl = o.optBoolean("trustSelfSignedSsl", false),
                                basePath = o.optString("basePath", ""),
                                fallbackUrl = o.optString("fallbackUrl", ""),
                                username = o.optString("username", "admin"),
                                password = SecretCrypto.decrypt(o.optString("password", "")),
                                timeoutSeconds = o.optInt("timeoutSeconds", 10),
                                customHeaderName = o.optString("customHeaderName", ""),
                                customHeaderValue = SecretCrypto.decrypt(o.optString("customHeaderValue", "")),
                                isDemo = o.optBoolean("isDemo", false)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
