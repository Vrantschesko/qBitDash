package com.qbitdash.app.util

import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.BracketStyle
import com.qbitdash.app.data.DecimalPrecision
import com.qbitdash.app.data.SpeedDisplayOrder
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

data class ParsedMagnetInfo(
    val rawUri: String,
    val displayName: String?,
    val infoHash: String?,
    val trackers: List<String>
)

object FormatUtils {

    private fun formatNumber(value: Double, precision: DecimalPrecision): String = when (precision) {
        DecimalPrecision.ZERO -> String.format(Locale.US, "%.0f", value)
        DecimalPrecision.ONE -> String.format(Locale.US, "%.1f", value)
        DecimalPrecision.TWO -> String.format(Locale.US, "%.2f", value)
        DecimalPrecision.AUTO -> when {
            value >= 100 -> String.format(Locale.US, "%.0f", value)
            value >= 10 -> String.format(Locale.US, "%.1f", value)
            else -> String.format(Locale.US, "%.2f", value)
        }
    }

    fun formatBytes(
        bytes: Long,
        useBinaryUnits: Boolean = false,
        precision: DecimalPrecision = DecimalPrecision.AUTO
    ): String {
        if (bytes <= 0L) return "0 B"
        val unit = if (useBinaryUnits) 1024.0 else 1000.0
        val suffixes = if (useBinaryUnits) {
            arrayOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")
        } else {
            arrayOf("B", "KB", "MB", "GB", "TB", "PB")
        }
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceIn(0, suffixes.lastIndex)
        val value = bytes / unit.pow(exp.toDouble())
        return if (exp == 0) {
            "$bytes B"
        } else {
            "${formatNumber(value, precision)} ${suffixes[exp]}"
        }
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
        val bits = bytesPerSec * 8.0
        val suffixes = arrayOf("bps", "Kbps", "Mbps", "Gbps")
        val exp = (ln(bits) / ln(1000.0)).toInt().coerceIn(0, suffixes.lastIndex)
        val value = bits / 1000.0.pow(exp.toDouble())
        return if (exp == 0) {
            "${bits.toLong()} bps"
        } else {
            "${formatNumber(value, precision)} ${suffixes[exp]}"
        }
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
            val primaryZero = if (order == SpeedDisplayOrder.BITS_ONLY || order == SpeedDisplayOrder.BITS_THEN_BYTES) "0 bps" else "0 B/s"
            return primaryZero
        }

        val allowDual = !forNotification || settings.showDualSpeedInNotification
        val b: BracketStyle = settings.bracketStyle
        val prec = settings.decimalPrecision

        val bytesText = "${formatBytes(bytesPerSec, settings.useBinaryUnits, prec)}/s"
        val bitsText = formatBitsPerSec(bytesPerSec, prec)

        return when (order) {
            SpeedDisplayOrder.BYTES_ONLY -> bytesText
            SpeedDisplayOrder.BITS_ONLY -> bitsText
            SpeedDisplayOrder.BYTES_THEN_BITS -> {
                if (allowDual) "$bytesText ${b.open}$bitsText${b.close}" else bytesText
            }
            SpeedDisplayOrder.BITS_THEN_BYTES -> {
                if (allowDual) "$bitsText ${b.open}$bytesText${b.close}" else bitsText
            }
            SpeedDisplayOrder.BINARY_THEN_DECIMAL -> {
                val bin = "${formatBytes(bytesPerSec, true, prec)}/s"
                val dec = "${formatBytes(bytesPerSec, false, prec)}/s"
                if (allowDual) "$bin ${b.open}$dec${b.close}" else bin
            }
        }
    }

    fun formatProgressPercent(progress: Double, showExactDecimals: Boolean): String {
        val pct = (progress * 100.0).coerceIn(0.0, 100.0)
        return if (showExactDecimals && pct < 100.0) {
            String.format(Locale.US, "%.1f%%", pct)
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
        val pattern = if (use24Hour) "MMM d, yyyy HH:mm" else "MMM d, yyyy h:mm a"
        val sdf = SimpleDateFormat(pattern, Locale.getDefault())
        return sdf.format(Date(epochSeconds * 1000L))
    }

    fun formatLogTimestamp(rawTimestamp: Long, use24Hour: Boolean = true): String {
        if (rawTimestamp <= 0L) return ""
        val millis = if (rawTimestamp < 10_000_000_000L) rawTimestamp * 1000L else rawTimestamp
        val pattern = if (use24Hour) "MMM d, HH:mm:ss" else "MMM d, h:mm:ss a"
        val sdf = SimpleDateFormat(pattern, Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatRatio(ratio: Double): String {
        if (ratio < 0) return "∞"
        return String.format(Locale.US, "%.2f", ratio)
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
        val regex = Regex("""(magnet:\?[^\s"'<>]+|https?://[^\s"'<>]+\.torrent(?:\?[^\s"'<>]+)?)""", RegexOption.IGNORE_CASE)
        return regex.findAll(text).map { it.value.trim() }.distinct().toList()
    }
}
