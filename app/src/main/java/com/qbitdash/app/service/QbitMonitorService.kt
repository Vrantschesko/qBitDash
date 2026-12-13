package com.qbitdash.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.qbitdash.app.QbitDashApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class QbitMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitorAndSelf()
            return START_NOT_STICKY
        }

        val app = application as QbitDashApplication
        val isRestore = intent?.action == ACTION_RESTORE_TRAY
        serviceScope.launch {
            val settings = app.settingsRepository.getSnapshot()
            if (!settings.backgroundServiceEnabled || settings.activeServer == null) {
                stopMonitorAndSelf()
                return@launch
            }
            val initialNotif = NotificationHelper.buildLiveTrayNotification(
                context = this@QbitMonitorService,
                snapshot = app.repository.snapshot.value,
                settings = settings
            )
            val needsRotate = isRestore || !NotificationHelper.isTrayNotificationVisible(this@QbitMonitorService)
            val startedOk = promoteForegroundNotification(initialNotif, rotateId = needsRotate)

            if (!startedOk) {
                stopSelf()
                return@launch
            }

            _isRunning.value = true
            startMonitorLoop(app)
        }

        return START_STICKY
    }

    private fun promoteForegroundNotification(notif: android.app.Notification, rotateId: Boolean): Boolean {
        return runCatching {
            val (oldId, targetId) = if (rotateId) {
                NotificationHelper.rotateTrayNotifId()
            } else {
                NotificationHelper.activeTrayNotifId to NotificationHelper.activeTrayNotifId
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this@QbitMonitorService,
                    targetId,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(targetId, notif)
            }
            if (oldId != targetId) {
                NotificationManagerCompat.from(this@QbitMonitorService).cancel(oldId)
            }
            true
        }.getOrDefault(false)
    }

    private fun startMonitorLoop(app: QbitDashApplication) {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                val settings = app.settingsRepository.getSnapshot()
                if (!settings.backgroundServiceEnabled || settings.activeServer == null) {
                    stopMonitorAndSelf()
                    break
                }

                val outcome = app.repository.pollOnce(isBackground = !_isUiInForeground.value)
                if (!_isUiInForeground.value && settings.servers.size > 1 && settings.autoPollAllComputers) {
                    runCatching { app.repository.refreshAllComputers() }
                }
                val serverName = settings.activeServer?.name ?: "qBittorrent PC"

                // Update persistent tray notification (and immediately restore if user swiped it away on Android 14/15)
                if (NotificationHelper.hasNotificationPermission(this@QbitMonitorService)) {
                    val updatedNotif = NotificationHelper.buildLiveTrayNotification(
                        context = this@QbitMonitorService,
                        snapshot = outcome.snapshot,
                        settings = settings
                    )
                    if (!NotificationHelper.isTrayNotificationVisible(this@QbitMonitorService)) {
                        promoteForegroundNotification(updatedNotif, rotateId = true)
                    } else {
                        runCatching {
                            NotificationManagerCompat.from(this@QbitMonitorService)
                                .notify(NotificationHelper.activeTrayNotifId, updatedNotif)
                        }
                    }
                }

                // Dispatch offline / back-online / completion / error / low-disk alerts (respecting Quiet Hours!)
                val quiet = com.qbitdash.app.util.FormatUtils.isWithinQuietHours(settings)
                if (!quiet) {
                    if (outcome.transitionedOfflineAlert) {
                        NotificationHelper.sendOfflineAlert(
                            this@QbitMonitorService,
                            serverName,
                            outcome.snapshot.lastError
                        )
                    }
                    if (outcome.transitionedBackOnlineAlert) {
                        NotificationHelper.sendBackOnlineAlert(this@QbitMonitorService, serverName)
                    }
                    outcome.newlyCompletedTorrentNames.forEach { name ->
                        NotificationHelper.sendTorrentCompletedAlert(this@QbitMonitorService, name)
                    }
                    outcome.newlyErroredTorrentNames.forEach { name ->
                        NotificationHelper.sendTorrentErrorAlert(this@QbitMonitorService, name)
                    }
                    if (outcome.triggeredLowDiskSpaceAlert) {
                        NotificationHelper.sendLowDiskAlert(
                            this@QbitMonitorService,
                            outcome.snapshot.serverState.freeSpaceOnDisk,
                            settings.useBinaryUnits
                        )
                    }
                    if (outcome.triggeredHighDiskQueueAlert) {
                        NotificationHelper.sendHighDiskQueueAlert(
                            this@QbitMonitorService,
                            outcome.snapshot.serverState.queuedIoJobs
                        )
                    }
                }

                val isIdle = outcome.snapshot.isOnline &&
                    outcome.snapshot.serverState.dlInfoSpeed == 0L &&
                    outcome.snapshot.serverState.upInfoSpeed == 0L
                val baseDelayMs = if (_isUiInForeground.value) {
                    settings.foregroundPollIntervalMs
                } else if (settings.idleSlowPollingEnabled && isIdle) {
                    (settings.backgroundPollIntervalMs * 2L).coerceAtMost(600_000L)
                } else {
                    settings.backgroundPollIntervalMs
                }
                val delayMs = com.qbitdash.app.data.QbitRepository.computeRetryDelayMs(
                    baseIntervalMs = baseDelayMs,
                    consecutiveFailures = outcome.snapshot.consecutiveFailures
                )
                delay(delayMs)
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopMonitorAndSelf()
    }

    private fun stopMonitorAndSelf() {
        _isRunning.value = false
        monitorJob?.cancel()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            val nm = NotificationManagerCompat.from(this)
            nm.cancel(NotificationHelper.NOTIF_ID_FOREGROUND_TRAY)
            nm.cancel(NotificationHelper.NOTIF_ID_FOREGROUND_TRAY_ALT)
        }
        stopSelf()
    }

    override fun onDestroy() {
        _isRunning.value = false
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.qbitdash.app.action.START_MONITOR"
        const val ACTION_STOP = "com.qbitdash.app.action.STOP_MONITOR"
        const val ACTION_RESTORE_TRAY = "com.qbitdash.app.action.RESTORE_TRAY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isUiInForeground = MutableStateFlow(false)

        fun setUiInForeground(inForeground: Boolean) {
            _isUiInForeground.value = inForeground
        }

        fun start(context: Context) {
            val intent = Intent(context, QbitMonitorService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun restoreNotification(context: Context) {
            val intent = Intent(context, QbitMonitorService::class.java).apply {
                action = ACTION_RESTORE_TRAY
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, QbitMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
            _isRunning.value = false
        }
    }
}
