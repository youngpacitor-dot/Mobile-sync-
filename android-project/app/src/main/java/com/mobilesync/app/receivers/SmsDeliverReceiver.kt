package com.mobilesync.app.receivers

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mobilesync.app.MainActivity
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.R
import kotlinx.coroutines.launch

/**
 * Primary incoming SMS receiver required for the Android Default SMS App role.
 * Saves received SMS into the local Telephony Inbox, displays a message notification
 * for the device owner, and triggers offline forwarding to Phone B.
 */
class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val app = context.applicationContext as MobileSyncApp
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val subId = app.simManager.extractSubscriptionId(intent)
        val slotIndex = app.simManager.extractSlotIndex(intent)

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
                    val fullBody = pair.first.toString()
                    val timestamp = pair.second

                    // Persist received SMS in the device's Inbox as the default SMS handler
                    app.smsRepository.insertInboxMessage(
                        address = sender,
                        body = fullBody,
                        timestampMs = timestamp,
                        subId = subId
                    )

                    // Show normal inbox notification for the user (not a forwarding-spam alert)
                    val displayName = app.contactLookup.resolveNameOrNumber(sender)
                    showInboxNotification(context, displayName, fullBody, sender.hashCode())

                    // Forward copy offline to Phone B
                    app.syncEngine.handleIncomingSms(
                        senderNumber = sender,
                        body = fullBody,
                        sourceSubId = subId,
                        fallbackSlotIndex = slotIndex,
                        timestampMs = timestamp
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showInboxNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int
    ) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, MobileSyncApp.CHANNEL_INCOMING_SMS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
