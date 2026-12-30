package com.mobilesync.app.services

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mobilesync.app.MainActivity
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.R
import com.mobilesync.app.core.SmsRoleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Visible foreground service that keeps offline SMS synchronization reliable:
 * 1. Displays the mandatory transparent notification with a one-tap Turn Off button.
 * 2. Listens for cellular service restoration and retries queued PENDING messages.
 * 3. Registers [OutgoingSmsObserver] when enabled by the device owner.
 */
class SyncForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var outgoingObserver: OutgoingSmsObserver? = null
    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneListener: PhoneStateListener? = null
    private var serviceStateReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafely()
        registerOutgoingObserverIfPermitted()
        registerCellularStateMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as MobileSyncApp
        if (intent?.action == ACTION_STOP_SYNC) {
            app.settingsStore.update { it.copy(syncEnabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_RETRY_QUEUE) {
            serviceScope.launch { app.syncEngine.retryPendingQueue() }
        }

        val settings = app.settingsStore.current()
        if (!settings.syncEnabled || !settings.foregroundServiceEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundSafely()
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterOutgoingObserver()
        unregisterCellularStateMonitor()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely() {
        val app = applicationContext as MobileSyncApp
        val target = app.settingsStore.current().receiverNumber.ifBlank { "unconfigured number" }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SyncForegroundService::class.java).apply {
            action = ACTION_STOP_SYNC
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, MobileSyncApp.CHANNEL_SYNC_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mobile Sync is active")
            .setContentText("Offline GSM forwarding to $target")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Turn Off", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun registerOutgoingObserverIfPermitted() {
        val app = applicationContext as MobileSyncApp
        if (!SmsRoleHelper.checkPermissions(this).smsGranted) return

        // Seed watermark so historical SMS messages are never re-forwarded on first run
        if (app.settingsStore.current().lastObservedSmsId == 0L) {
            val latestId = app.smsRepository.getLatestSmsId()
            app.settingsStore.setLastObservedSmsId(latestId)
        }

        outgoingObserver = OutgoingSmsObserver(
            context = applicationContext,
            settingsStore = app.settingsStore,
            syncEngine = app.syncEngine,
            scope = serviceScope
        ).also { observer ->
            contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                observer
            )
        }
    }

    private fun unregisterOutgoingObserver() {
        outgoingObserver?.let {
            runCatching { contentResolver.unregisterContentObserver(it) }
        }
        outgoingObserver = null
    }

    private fun registerCellularStateMonitor() {
        val app = applicationContext as MobileSyncApp
        val telephony = getSystemService(TelephonyManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephony != null) {
            registerModernTelephonyCallback(telephony, app)
        } else if (telephony != null) {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onServiceStateChanged(serviceState: ServiceState?) {
                    if (serviceState?.state == ServiceState.STATE_IN_SERVICE) {
                        serviceScope.launch { app.syncEngine.retryPendingQueue() }
                    }
                }
            }
            runCatching {
                @Suppress("DEPRECATION")
                telephony.listen(listener, PhoneStateListener.LISTEN_SERVICE_STATE)
                legacyPhoneListener = listener
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
                    val isOff = !intent.getBooleanExtra("state", false)
                    if (isOff) {
                        serviceScope.launch { app.syncEngine.retryPendingQueue() }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        serviceStateReceiver = receiver
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerModernTelephonyCallback(telephony: TelephonyManager, app: MobileSyncApp) {
        val callback = object : TelephonyCallback(), TelephonyCallback.ServiceStateListener {
            override fun onServiceStateChanged(serviceState: ServiceState) {
                if (serviceState.state == ServiceState.STATE_IN_SERVICE) {
                    serviceScope.launch { app.syncEngine.retryPendingQueue() }
                }
            }
        }
        runCatching {
            telephony.registerTelephonyCallback(mainExecutor, callback)
            telephonyCallback = callback
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun unregisterModernTelephonyCallback(telephony: TelephonyManager) {
        (telephonyCallback as? TelephonyCallback)?.let {
            runCatching { telephony.unregisterTelephonyCallback(it) }
        }
        telephonyCallback = null
    }

    private fun unregisterCellularStateMonitor() {
        val telephony = getSystemService(TelephonyManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && telephony != null) {
            unregisterModernTelephonyCallback(telephony)
        } else if (telephony != null) {
            legacyPhoneListener?.let {
                @Suppress("DEPRECATION")
                runCatching { telephony.listen(it, PhoneStateListener.LISTEN_NONE) }
            }
            legacyPhoneListener = null
        }
        serviceStateReceiver?.let { runCatching { unregisterReceiver(it) } }
        serviceStateReceiver = null
    }

    companion object {
        const val NOTIFICATION_ID = 4100
        const val ACTION_STOP_SYNC = "com.mobilesync.app.ACTION_STOP_SYNC"
        const val ACTION_RETRY_QUEUE = "com.mobilesync.app.ACTION_RETRY_QUEUE"

        fun start(context: Context) {
            val intent = Intent(context, SyncForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SyncForegroundService::class.java))
        }

        fun triggerRetry(context: Context) {
            val intent = Intent(context, SyncForegroundService::class.java).apply {
                action = ACTION_RETRY_QUEUE
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
