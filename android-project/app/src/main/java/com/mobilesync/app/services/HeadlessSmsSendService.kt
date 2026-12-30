package com.mobilesync.app.services

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.core.SmsRoleHelper
import kotlinx.coroutines.launch

/**
 * Required service for Android's Default SMS App role.
 * Handles quick-reply SMS responses initiated from incoming phone calls.
 */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val recipient = intent.data?.schemeSpecificPart
                ?.substringBefore('?')
                ?.trim()
                .orEmpty()
            val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()

            if (recipient.isNotEmpty() && message.isNotEmpty()) {
                val app = applicationContext as MobileSyncApp
                val subId = app.simManager.resolveSendingSubId(app.settingsStore.current().preferredSubId)
                app.applicationScope.launch {
                    val sent = app.syncEngine.sendDirectSms(recipient, message, subId)
                    if (sent.isSuccess && SmsRoleHelper.isDefaultSmsApp(this@HeadlessSmsSendService)) {
                        val now = System.currentTimeMillis()
                        app.smsRepository.insertSentMessage(recipient, message, now, subId)
                        app.syncEngine.handleOutgoingSms(
                            destinationNumber = recipient,
                            body = message,
                            sourceSubId = subId,
                            timestampMs = now
                        )
                    }
                    stopSelf(startId)
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
