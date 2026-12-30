package com.mobilesync.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.mobilesync.app.core.ContactLookup
import com.mobilesync.app.core.SimManager
import com.mobilesync.app.core.SmsRepository
import com.mobilesync.app.core.SmsSyncEngine
import com.mobilesync.app.data.local.MobileSyncDatabase
import com.mobilesync.app.data.local.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MobileSyncApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: MobileSyncDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var simManager: SimManager
        private set
    lateinit var contactLookup: ContactLookup
        private set
    lateinit var smsRepository: SmsRepository
        private set
    lateinit var syncEngine: SmsSyncEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = MobileSyncDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        simManager = SimManager(this)
        contactLookup = ContactLookup(this)
        smsRepository = SmsRepository(this, contactLookup, simManager)
        syncEngine = SmsSyncEngine(
            context = this,
            syncDao = database.syncDao(),
            settingsStore = settingsStore,
            simManager = simManager,
            contactLookup = contactLookup
        )
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val serviceChannel = NotificationChannel(
                CHANNEL_SYNC_SERVICE,
                getString(R.string.sync_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.sync_notification_channel_desc)
                setShowBadge(false)
            }

            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING_SMS,
                getString(R.string.incoming_sms_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.incoming_sms_channel_desc)
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(incomingChannel)
        }
    }

    companion object {
        const val CHANNEL_SYNC_SERVICE = "mobile_sync_foreground_service"
        const val CHANNEL_INCOMING_SMS = "mobile_sync_incoming_sms"
    }
}
