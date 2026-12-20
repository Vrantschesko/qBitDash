package com.qbitdash.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.qbitdash.app.MainActivity
import com.qbitdash.app.R
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.util.FormatUtils

object NotificationHelper {

    const val CHANNEL_LIVE_TRAY = "qbit_live_speed_tray"
    const val CHANNEL_LIVE_TRAY_HIGH = "qbit_live_speed_tray_priority"
    const val CHANNEL_SERVER_ALERTS = "qbit_server_alerts"
    const val CHANNEL_COMPLETION_ALERTS = "qbit_completion_alerts"

    const val NOTIF_ID_FOREGROUND_TRAY = 1001
    const val NOTIF_ID_FOREGROUND_TRAY_ALT = 1002
    const val NOTIF_ID_SERVER_OFFLINE = 2001
    const val NOTIF_ID_LOW_DISK = 2002
    const val NOTIF_ID_BOOT_RESUME = 2003
    private var completionCounter = 3000

    @Volatile
    var activeTrayNotifId: Int = NOTIF_ID_FOREGROUND_TRAY
        private set

    fun rotateTrayNotifId(): Pair<Int, Int> = synchronized(this) {
        val oldId = activeTrayNotifId
        val newId = if (oldId == NOTIF_ID_FOREGROUND_TRAY) {
            NOTIF_ID_FOREGROUND_TRAY_ALT
        } else {
            NOTIF_ID_FOREGROUND_TRAY
        }
        activeTrayNotifId = newId
        oldId to newId
    }

    fun isTrayNotificationVisible(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching {
            nm.activeNotifications.any { it.id == activeTrayNotifId }
        }.getOrDefault(false)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @Volatile
    private var channelsInitialized: Boolean = false

    fun ensureChannelsCreated(context: Context) {
        if (channelsInitialized) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val liveChannel = NotificationChannel(
            CHANNEL_LIVE_TRAY,
            "Live Speed Tray Monitor (Low Priority)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Silent minimized notification showing real-time qBittorrent download and upload speeds."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val liveHighChannel = NotificationChannel(
            CHANNEL_LIVE_TRAY_HIGH,
            "Live Speed Tray Monitor (Priority)",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Silent priority notification kept near the top of your shade and status bar."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val offlineChannel = NotificationChannel(
            CHANNEL_SERVER_ALERTS,
            "Server Offline & Disk Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts you when your PC / qBittorrent goes offline, reconnects, or runs low on disk space."
            enableVibration(true)
        }

        val completionChannel = NotificationChannel(
            CHANNEL_COMPLETION_ALERTS,
            "Torrent Finished Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies you when a torrent finishes downloading on your PC."
        }

        nm.createNotificationChannels(listOf(liveChannel, liveHighChannel, offlineChannel, completionChannel))
        channelsInitialized = true
    }

    fun buildLiveTrayNotification(
        context: Context,
        snapshot: MainDataSnapshot,
        settings: AppSettings
    ): Notification {
        ensureChannelsCreated(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val serverName = settings.activeServer?.name ?: "qBittorrent"
        val title: String
        val contentLines = mutableListOf<String>()

        if (!snapshot.isOnline && snapshot.consecutiveFailures > 0) {
            title = "⚠️ $serverName Offline (Retry #${snapshot.consecutiveFailures})"
            contentLines.add(snapshot.lastError ?: "Waiting for PC connection...")
        } else if (snapshot.lastUpdatedMs == 0L) {
            title = "Connecting to $serverName…"
            contentLines.add("Starting live speed monitor")
        } else {
            val dl = FormatUtils.formatSpeed(
                snapshot.serverState.dlInfoSpeed,
                settings = settings,
                forNotification = true
            )
            val ul = FormatUtils.formatSpeed(
                snapshot.serverState.upInfoSpeed,
                settings = settings,
                forNotification = true
            )
            val turtlePrefix = if (settings.notifShowAltSpeedBadge && snapshot.serverState.useAltSpeedLimits) "${settings.effectiveAltEmoji()} " else ""
            title = "${turtlePrefix}↓ $dl   •   ↑ $ul"

            if (settings.notifShowActiveCounts) {
                var dlCount = 0
                var upCount = 0
                var pausedCount = 0
                for (t in snapshot.torrents.values) {
                    val isPaused = t.isPausedOrStopped
                    if (isPaused) {
                        pausedCount++
                    } else {
                        if (t.isDownloadingPhase) dlCount++
                        if (t.isSeedingPhase) upCount++
                    }
                }
                contentLines.add("$dlCount DL • $upCount Seed" + if (pausedCount > 0) " • $pausedCount Paused" else "")
            }
            if (settings.notifShowFreeDiskSpace && snapshot.serverState.freeSpaceOnDisk > 0L) {
                contentLines.add("Free: ${FormatUtils.formatBytes(snapshot.serverState.freeSpaceOnDisk, settings.useBinaryUnits)}")
            }
            if (settings.notifShowSessionTotals) {
                val sesDl = FormatUtils.formatBytes(snapshot.serverState.dlInfoData, settings.useBinaryUnits)
                val sesUl = FormatUtils.formatBytes(snapshot.serverState.upInfoData, settings.useBinaryUnits)
                contentLines.add("Session ↓$sesDl ↑$sesUl")
            }
        }

        val subtitle = contentLines.joinToString("  •  ").ifBlank { serverName }
        val allPaused = snapshot.torrents.isNotEmpty() && snapshot.torrents.values.all { it.isPausedOrStopped }

        val dismissedPi = PendingIntent.getBroadcast(
            context,
            104,
            Intent(context, MonitorActionReceiver::class.java).apply {
                action = MonitorActionReceiver.ACTION_TRAY_DISMISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (settings.notifHighPriority) CHANNEL_LIVE_TRAY_HIGH else CHANNEL_LIVE_TRAY
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(if (!snapshot.isOnline && snapshot.consecutiveFailures > 0) R.drawable.ic_stat_offline else R.drawable.ic_stat_transfer)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setSubText(serverName + if (snapshot.usingFallbackUrl) " (Remote)" else "")
            .setContentIntent(openAppIntent)
            .setDeleteIntent(dismissedPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(if (settings.notifHighPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (settings.notifShowActionButtons) {
            val toggleAllAction = if (allPaused) {
                MonitorActionReceiver.ACTION_RESUME_ALL to "Resume All"
            } else {
                MonitorActionReceiver.ACTION_PAUSE_ALL to "Pause All"
            }
            val toggleAllPi = PendingIntent.getBroadcast(
                context,
                101,
                Intent(context, MonitorActionReceiver::class.java).apply { action = toggleAllAction.first },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val altSpeedPi = PendingIntent.getBroadcast(
                context,
                102,
                Intent(context, MonitorActionReceiver::class.java).apply { action = MonitorActionReceiver.ACTION_TOGGLE_ALT_SPEED },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopPi = PendingIntent.getBroadcast(
                context,
                103,
                Intent(context, MonitorActionReceiver::class.java).apply { action = MonitorActionReceiver.ACTION_STOP_MONITOR },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(0, toggleAllAction.second, toggleAllPi)
            builder.addAction(
                0,
                if (snapshot.serverState.useAltSpeedLimits) "Normal Speed ${settings.effectiveNormalEmoji()}" else "Alt Speed ${settings.effectiveAltEmoji()}",
                altSpeedPi
            )
            builder.addAction(0, "Stop Monitor", stopPi)
        }

        return builder.build()
    }

    fun sendOfflineAlert(context: Context, serverName: String, errorDetail: String?) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val openPi = PendingIntent.getActivity(
            context,
            201,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SERVER_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_offline)
            .setContentTitle("$serverName went offline")
            .setContentText(errorDetail ?: "Unable to reach qBittorrent WebUI on your PC.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "${errorDetail ?: "Unable to reach qBittorrent WebUI."}\nqBitDash will keep retrying automatically in the background."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_SERVER_OFFLINE, notif) }
    }

    fun sendBackOnlineAlert(context: Context, serverName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val openPi = PendingIntent.getActivity(
            context,
            202,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SERVER_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle("$serverName is back online")
            .setContentText("Reconnected to qBittorrent WebUI successfully.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_SERVER_OFFLINE, notif) }
    }

    fun sendTorrentCompletedAlert(context: Context, torrentName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val openPi = PendingIntent.getActivity(
            context,
            203,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_COMPLETION_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle("Torrent Completed")
            .setContentText(torrentName)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        val id = synchronized(this) { ++completionCounter }
        runCatching { NotificationManagerCompat.from(context).notify(id, notif) }
    }

    fun sendLowDiskAlert(context: Context, freeBytes: Long, useBinaryUnits: Boolean) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val formatted = FormatUtils.formatBytes(freeBytes, useBinaryUnits)
        val notif = NotificationCompat.Builder(context, CHANNEL_SERVER_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_offline)
            .setContentTitle("Low PC Disk Space Warning")
            .setContentText("Only $formatted free remaining on your PC download drive.")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_LOW_DISK, notif) }
    }

    fun sendTorrentErrorAlert(context: Context, torrentName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val openPi = PendingIntent.getActivity(
            context,
            206,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_SERVER_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_offline)
            .setContentTitle("Torrent Error on PC")
            .setContentText("$torrentName reported an error or missing files.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_LOW_DISK + 10, notif) }
    }

    fun sendHighDiskQueueAlert(context: Context, queuedJobs: Int) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val notif = NotificationCompat.Builder(context, CHANNEL_SERVER_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_offline)
            .setContentTitle("High PC Disk I/O Queue")
            .setContentText("$queuedJobs disk I/O jobs queued on your PC — storage may be bottlenecked.")
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_LOW_DISK + 11, notif) }
    }

    fun sendBootResumePrompt(context: Context) {
        if (!hasNotificationPermission(context)) return
        ensureChannelsCreated(context)
        val openPi = PendingIntent.getActivity(
            context,
            205,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_LIVE_TRAY)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle("Resume qBitDash Live Speed Monitor")
            .setContentText("Tap to start monitoring your PC's qBittorrent speeds.")
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID_BOOT_RESUME, notif) }
    }
}
