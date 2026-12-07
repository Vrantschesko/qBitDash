package com.qbitdash.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.qbitdash.app.QbitDashApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MonitorActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? QbitDashApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_PAUSE_ALL -> app.repository.pause(listOf("all"))
                    ACTION_RESUME_ALL -> app.repository.resume(listOf("all"))
                    ACTION_TOGGLE_ALT_SPEED -> app.repository.toggleAltSpeedLimits()
                    ACTION_STOP_MONITOR -> {
                        app.settingsRepository.update { it.copy(backgroundServiceEnabled = false) }
                        QbitMonitorService.stop(context)
                        return@launch
                    }
                    ACTION_TRAY_DISMISSED -> {
                        val settings = app.settingsRepository.getSnapshot()
                        if (settings.backgroundServiceEnabled && settings.activeServer != null) {
                            QbitMonitorService.restoreNotification(context)
                        }
                        return@launch
                    }
                }
                val settings = app.settingsRepository.getSnapshot()
                if (settings.backgroundServiceEnabled && NotificationHelper.hasNotificationPermission(context)) {
                    val updatedNotif = NotificationHelper.buildLiveTrayNotification(
                        context = context,
                        snapshot = app.repository.snapshot.value,
                        settings = settings
                    )
                    NotificationManagerCompat.from(context)
                        .notify(NotificationHelper.activeTrayNotifId, updatedNotif)
                }
            } catch (_: Throwable) {
                // Ignore transient network failures from notification button taps
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE_ALL = "com.qbitdash.app.notif.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.qbitdash.app.notif.RESUME_ALL"
        const val ACTION_TOGGLE_ALT_SPEED = "com.qbitdash.app.notif.TOGGLE_ALT_SPEED"
        const val ACTION_STOP_MONITOR = "com.qbitdash.app.notif.STOP_MONITOR"
        const val ACTION_TRAY_DISMISSED = "com.qbitdash.app.notif.TRAY_DISMISSED"
    }
}
