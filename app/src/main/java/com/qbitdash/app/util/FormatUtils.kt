package com.qbitdash.app.util

import androidx.compose.runtime.Immutable
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.BracketStyle
import com.qbitdash.app.data.DecimalPrecision
import com.qbitdash.app.data.SpeedDisplayOrder
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Immutable
data class ParsedMagnetInfo(
    val rawUri: String,
    val displayName: String?,
    val infoHash: String?,
    val trackers: List<String>
)

object FormatUtils {

    private val BINARY_SUFFIXES = arrayOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")
    private val DECIMAL_SUFFIXES = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
    private val BIT_SUFFIXES = arrayOf("bps", "Kbps", "Mbps", "Gbps")

    private val MAGNET_OR_TORRENT_REGEX = Regex(
        """(magnet:\?[^\s"'<>]+|https?://[^\s"'<>]+\.torrent(?:\?[^\s"'<>]+)?)""",
        RegexOption.IGNORE_CASE
    )

    private val epoch24Formatter = ThreadLocal<Pair<Locale, SimpleDateFormat>>()
    private val epoch12Formatter = ThreadLocal<Pair<Locale, SimpleDateFormat>>()
    private val log24Formatter = ThreadLocal<Pair<Locale, SimpleDateFormat>>()
    private val log12Formatter = ThreadLocal<Pair<Locale, SimpleDateFormat>>()

    private fun getCachedFormatter(
        slot: ThreadLocal<Pair<Locale, SimpleDateFormat>>,
        pattern: String
    ): SimpleDateFormat {
        val locale = Locale.getDefault()
        val cached = slot.get()
        if (cached != null && cached.first == locale) {
            return cached.second
        }
        val created = SimpleDateFormat(pattern, locale)
        slot.set(locale to created)
        return created
    }

    /**
     * Zero-Formatter fast decimal formatter matching `String.format(Locale.US, "%.Nf", value)`
     * without regex format-specifier parsing or vararg array allocations.
     */
    private fun formatFixedDecimals(value: Double, decimals: Int): String {
        if (!value.isFinite() || value <= 0.0) {
            return when (decimals) {
                0 -> "0"
                1 -> "0.0"
                else -> "0.00"
            }
        }
        return when (decimals) {
            0 -> value.roundToLong().toString()
            1 -> {
                val tenths = (value * 10.0).roundToLong()
                val whole = tenths / 10L
                val frac = (tenths % 10L).toInt()
                "$whole.$frac"
            }
            else -> {
                val hundredths = (value * 100.0).roundToLong()
                val whole = hundredths / 100L
                val frac = (hundredths % 100L).toInt()
                if (frac < 10) "$whole.0$frac" else "$whole.$frac"
            }
        }
    }

    private fun formatNumber(value: Double, precision: DecimalPrecision): String = when (precision) {
        DecimalPrecision.ZERO -> formatFixedDecimals(value, 0)
        DecimalPrecision.ONE -> formatFixedDecimals(value, 1)
        DecimalPrecision.TWO -> formatFixedDecimals(value, 2)
        DecimalPrecision.AUTO -> when {
            value >= 100.0 -> formatFixedDecimals(value, 0)
            value >= 10.0 -> formatFixedDecimals(value, 1)
            else -> formatFixedDecimals(value, 2)
        }
    }

    fun formatBytes(
        bytes: Long,
        useBinaryUnits: Boolean = false,
        precision: DecimalPrecision = DecimalPrecision.AUTO
    ): String {
        if (bytes <= 0L) return "0 B"
        val unit = if (useBinaryUnits) 1024.0 else 1000.0
        val suffixes = if (useBinaryUnits) BINARY_SUFFIXES else DECIMAL_SUFFIXES
        if (bytes < unit.toLong()) return "$bytes B"

        var value = bytes.toDouble()
        var exp = 0
        val maxExp = suffixes.lastIndex
        while (value >= unit && exp < maxExp) {
            value /= unit
            exp++
        }
        return "${formatNumber(value, precision)} ${suffixes[exp]}"
    }

    fun formatBytes(bytes: Long, settings: AppSettings): String {
        val primary = formatBytes(bytes, settings.useBinaryUnits, settings.decimalPrecision)
        if (!settings.showDualSizeInBrackets || bytes <= 0L) return primary
        val secondary = formatBytes(bytes, !settings.useBinaryUnits, settings.decimalPrecision)
        val b = settings.bracketStyle
        return "$primary ${b.open}$secondary${b.close}"
    }

    fun formatBitsPerSec(
        bytesPerSec: Long,
        precision: DecimalPrecision = DecimalPrecision.AUTO
    ): String {
        if (bytesPerSec <= 0L) return "0 bps"
        val bitsLong = bytesPerSec * 8L
        if (bitsLong < 1000L) return "$bitsLong bps"

        var value = bitsLong.toDouble()
        var exp = 0
        val maxExp = BIT_SUFFIXES.lastIndex
        while (value >= 1000.0 && exp < maxExp) {
            value /= 1000.0
            exp++
        }
        return "${formatNumber(value, precision)} ${BIT_SUFFIXES[exp]}"
    }

    fun formatSpeed(
        bytesPerSec: Long,
        useBinaryUnits: Boolean = false,
        showInBits: Boolean = false,
        hideZero: Boolean = false,
        precision: DecimalPrecision = DecimalPrecision.AUTO
    ): String {
        if (bytesPerSec <= 0L) {
            return if (hideZero) "—" else if (showInBits) "0 bps" else "0 B/s"
        }
        if (showInBits) {
            return formatBitsPerSec(bytesPerSec, precision)
        }
        return "${formatBytes(bytesPerSec, useBinaryUnits, precision)}/s"
    }

    fun formatSpeed(
        bytesPerSec: Long,
        settings: AppSettings,
        forNotification: Boolean = false
    ): String {
        val order = settings.effectiveSpeedOrder()
        if (bytesPerSec <= 0L) {
            if (settings.hideZeroSpeeds) return "—"
            return if (order == SpeedDisplayOrder.BITS_ONLY || order == SpeedDisplayOrder.BITS_THEN_BYTES) "0 bps" else "0 B/s"
        }

        val allowDual = !forNotification || settings.showDualSpeedInNotification
        val b: BracketStyle = settings.bracketStyle
        val prec = settings.decimalPrecision

        return when (order) {
            SpeedDisplayOrder.BYTES_ONLY -> "${formatBytes(bytesPerSec, settings.useBinaryUnits, prec)}/s"
            SpeedDisplayOrder.BITS_ONLY -> formatBitsPerSec(bytesPerSec, prec)
            SpeedDisplayOrder.BYTES_THEN_BITS -> {
                val bytesText = "${formatBytes(bytesPerSec, settings.useBinaryUnits, prec)}/s"
                if (allowDual) {
                    val bitsText = formatBitsPerSec(bytesPerSec, prec)
                    "$bytesText ${b.open}$bitsText${b.close}"
                } else {
                    bytesText
                }
            }
            SpeedDisplayOrder.BITS_THEN_BYTES -> {
                val bitsText = formatBitsPerSec(bytesPerSec, prec)
                if (allowDual) {
                    val bytesText = "${formatBytes(bytesPerSec, settings.useBinaryUnits, prec)}/s"
                    "$bitsText ${b.open}$bytesText${b.close}"
                } else {
                    bitsText
                }
            }
            SpeedDisplayOrder.BINARY_THEN_DECIMAL -> {
                val bin = "${formatBytes(bytesPerSec, true, prec)}/s"
                if (allowDual) {
                    val dec = "${formatBytes(bytesPerSec, false, prec)}/s"
                    "$bin ${b.open}$dec${b.close}"
                } else {
                    bin
                }
            }
        }
    }

    fun formatProgressPercent(progress: Double, showExactDecimals: Boolean): String {
        val pct = (progress * 100.0).coerceIn(0.0, 100.0)
        return if (showExactDecimals && pct < 100.0) {
            "${formatFixedDecimals(pct, 1)}%"
        } else {
            "${pct.toInt()}%"
        }
    }

    fun isWithinQuietHours(settings: AppSettings, currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = settings.quietHoursStart.coerceIn(0, 23)
        val end = settings.quietHoursEnd.coerceIn(0, 23)
        return if (start == end) {
            false
        } else if (start < end) {
            currentHour in start until end
        } else {
            currentHour >= start || currentHour < end
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L || seconds >= 8640000L) return "∞"
        if (seconds == 0L) return "Done"
        val days = seconds / 86400
        val hours = (seconds % 86400) / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "0m"
        val days = seconds / 86400
        val hours = (seconds % 86400) / 3600
        val mins = (seconds % 3600) / 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    fun formatEpochSeconds(epochSeconds: Long, use24Hour: Boolean = true): String {
        if (epochSeconds <= 0L) return "Never"
        val sdf = if (use24Hour) {
            getCachedFormatter(epoch24Formatter, "MMM d, yyyy HH:mm")
        } else {
            getCachedFormatter(epoch12Formatter, "MMM d, yyyy h:mm a")
        }
        return sdf.format(Date(epochSeconds * 1000L))
    }

    fun formatLogTimestamp(rawTimestamp: Long, use24Hour: Boolean = true): String {
        if (rawTimestamp <= 0L) return ""
        val millis = if (rawTimestamp < 10_000_000_000L) rawTimestamp * 1000L else rawTimestamp
        val sdf = if (use24Hour) {
            getCachedFormatter(log24Formatter, "MMM d, HH:mm:ss")
        } else {
            getCachedFormatter(log12Formatter, "MMM d, h:mm:ss a")
        }
        return sdf.format(Date(millis))
    }

    fun formatRatio(ratio: Double): String {
        if (ratio < 0) return "∞"
        return formatFixedDecimals(ratio, 2)
    }

    fun extractTrackerHost(url: String): String {
        if (url.isBlank()) return "DHT / Serverless"
        return url.substringAfter("://")
            .substringBefore("/")
            .substringBefore(":")
            .ifBlank { url }
    }

    fun parseMagnetUri(rawInput: String): ParsedMagnetInfo? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) return null
        val query = trimmed.substringAfter("?", "")
        var dn: String? = null
        var xtHash: String? = null
        val trackers = mutableListOf<String>()

        query.split("&").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).lowercase(Locale.US)
                val rawVal = part.substring(idx + 1)
                val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                when (key) {
                    "dn" -> if (dn.isNullOrBlank()) dn = decoded
                    "xt" -> {
                        if (decoded.startsWith("urn:btih:", ignoreCase = true)) {
                            xtHash = decoded.substringAfterLast(":").lowercase(Locale.US)
                        } else if (decoded.startsWith("urn:btmh:", ignoreCase = true)) {
                            xtHash = decoded.substringAfterLast(":")
                        }
                    }
                    "tr" -> if (decoded.isNotBlank()) trackers.add(decoded)
                }
            }
        }
        return ParsedMagnetInfo(
            rawUri = trimmed,
            displayName = dn,
            infoHash = xtHash,
            trackers = trackers
        )
    }

    fun extractMagnetOrTorrentUrlsFromText(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        return MAGNET_OR_TORRENT_REGEX.findAll(text).map { it.value.trim() }.distinct().toList()
    }
}
