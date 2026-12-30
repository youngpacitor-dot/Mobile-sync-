package com.mobilesync.app.services

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.mobilesync.app.core.SmsRoleHelper
import com.mobilesync.app.core.SmsSyncEngine
import com.mobilesync.app.data.local.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Watches Telephony.Sms.CONTENT_URI for newly created SENT SMS rows.
 *
 * IMPORTANT ANDROID LIMITATION:
 * An ordinary third-party app cannot universally intercept outgoing SMS from every OEM
 * messaging app or RCS client. Outgoing forwarding is guaranteed when Mobile Sync is
 * selected as the Default SMS App; this observer provides transparent best-effort
 * detection for classic SMS rows written to the system Telephony provider while the
 * foreground service is running.
 */
class OutgoingSmsObserver(
    private val context: Context,
    private val settingsStore: SettingsStore,
    private val syncEngine: SmsSyncEngine,
    private val scope: CoroutineScope
) : ContentObserver(Handler(Looper.getMainLooper())) {

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        val settings = settingsStore.current()
        if (!settings.syncEnabled || !settings.outgoingEnabled || !settings.outgoingObserverEnabled) {
            return
        }
        if (!SmsRoleHelper.checkPermissions(context).smsGranted) return

        scope.launch {
            checkNewOutgoingMessages()
        }
    }

    private suspend fun checkNewOutgoingMessages() {
        val lastSeenId = settingsStore.current().lastObservedSmsId
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )

        val selection = "${Telephony.Sms._ID} > ? AND ${Telephony.Sms.TYPE} = ?"
        val selectionArgs = arrayOf(
            lastSeenId.toString(),
            Telephony.Sms.MESSAGE_TYPE_SENT.toString()
        )

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms._ID} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                var maxId = lastSeenId
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val address = cursor.getString(addrIdx).orEmpty()
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val date = cursor.getLong(dateIdx)
                    val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1

                    if (id > maxId) maxId = id

                    if (address.isNotBlank() && body.isNotEmpty()) {
                        syncEngine.handleOutgoingSms(
                            destinationNumber = address,
                            body = body,
                            sourceSubId = subId,
                            timestampMs = if (date > 0) date else System.currentTimeMillis()
                        )
                    }
                }
                if (maxId > lastSeenId) {
                    settingsStore.setLastObservedSmsId(maxId)
                }
            }
        }
    }
}
