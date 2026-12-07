package com.qbitdash.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.qbitdash.app.QbitDashApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val app = context.applicationContext as? QbitDashApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.settingsRepository.getSnapshot()
                if (settings.hasCompletedSetup && settings.backgroundServiceEnabled && settings.autoStartServiceOnBoot) {
                    val started = runCatching {
                        QbitMonitorService.start(context)
                        true
                    }.getOrDefault(false)
                    if (!started) {
                        NotificationHelper.sendBootResumePrompt(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
