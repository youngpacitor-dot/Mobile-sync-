package com.mobilesync.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Required BroadcastReceiver component for eligibility as Android's Default SMS App.
 * Mobile Sync focuses on offline GSM SMS synchronization and does not transmit MMS over the internet.
 */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        // Accepted cleanly to satisfy the Android Default SMS Role contract.
    }
}
