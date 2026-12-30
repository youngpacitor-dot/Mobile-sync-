package com.mobilesync.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.core.SmsRoleHelper
import kotlinx.coroutines.launch

/**
 * Standard incoming SMS receiver used when Mobile Sync is NOT the Default SMS App.
 * Skips execution if Mobile Sync holds the Default SMS role to prevent duplicates
 * with [SmsDeliverReceiver].
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (SmsRoleHelper.isDefaultSmsApp(context)) return

        val app = context.applicationContext as MobileSyncApp
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val subId = app.simManager.extractSubscriptionId(intent)
        val slotIndex = app.simManager.extractSlotIndex(intent)

        // Group multipart SMS PDU segments by originating address
        val grouped = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress.orEmpty()
            val bodyPart = sms.displayMessageBody ?: sms.messageBody.orEmpty()
            val ts = if (sms.timestampMillis > 0) sms.timestampMillis else System.currentTimeMillis()
            val existing = grouped[sender]
            if (existing == null) {
                grouped[sender] = StringBuilder(bodyPart) to ts
            } else {
                existing.first.append(bodyPart)
            }
        }

        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                for ((sender, pair) in grouped) {
                    app.syncEngine.handleIncomingSms(
                        senderNumber = sender,
                        body = pair.first.toString(),
                        sourceSubId = subId,
                        fallbackSlotIndex = slotIndex,
                        timestampMs = pair.second
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
