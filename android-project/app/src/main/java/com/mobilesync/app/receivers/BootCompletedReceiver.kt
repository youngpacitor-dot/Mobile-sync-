package com.mobilesync.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.services.SyncForegroundService

/**
 * Restarts the visible foreground synchronization service after reboot or app update,
 * strictly respecting the owner's saved ON/OFF preference.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val app = context.applicationContext as MobileSyncApp
        val settings = app.settingsStore.current()
        if (settings.syncEnabled && settings.foregroundServiceEnabled) {
            SyncForegroundService.start(context)
        }
    }
}
