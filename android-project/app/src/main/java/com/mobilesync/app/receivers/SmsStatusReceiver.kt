package com.mobilesync.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mobilesync.app.MobileSyncApp
import kotlinx.coroutines.launch

/**
 * Receives sent and delivered callbacks for every part of a single or multipart forwarded SMS.
 */
class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_SMS_SENT && action != ACTION_SMS_DELIVERED) return

        val recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1L)
        if (recordId <= 0L) return
        val totalParts = intent.getIntExtra(EXTRA_TOTAL_PARTS, 1).coerceAtLeast(1)
        val errorCode = intent.getIntExtra("errorCode", 0)
        val code = resultCode

        val app = context.applicationContext as MobileSyncApp
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                when (action) {
                    ACTION_SMS_SENT -> app.syncEngine.handleSentCallback(
                        recordId = recordId,
                        totalParts = totalParts,
                        resultCode = code,
                        errorCode = errorCode
                    )
                    ACTION_SMS_DELIVERED -> app.syncEngine.handleDeliveredCallback(
                        recordId = recordId,
                        totalParts = totalParts,
                        resultCode = code
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.mobilesync.app.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.mobilesync.app.ACTION_SMS_DELIVERED"
        const val EXTRA_RECORD_ID = "extra_record_id"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_TOTAL_PARTS = "extra_total_parts"
    }
}
