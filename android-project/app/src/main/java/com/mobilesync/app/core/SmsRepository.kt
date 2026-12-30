package com.mobilesync.app.core

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import com.mobilesync.app.data.model.SmsThreadMessage

/**
 * Reads and persists SMS messages in Android's local Telephony SMS provider.
 * Writing requires Mobile Sync to hold the Default SMS App role.
 */
class SmsRepository(
    private val context: Context,
    private val contactLookup: ContactLookup,
    private val simManager: SimManager
) {

    fun loadRecentDeviceMessages(limit: Int = 80): List<SmsThreadMessage> {
        val status = SmsRoleHelper.checkPermissions(context)
        if (!status.smsGranted) return emptyList()

        val result = mutableListOf<SmsThreadMessage>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID
        )

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val type = cursor.getInt(typeIdx)
                    if (type != Telephony.Sms.MESSAGE_TYPE_INBOX &&
                        type != Telephony.Sms.MESSAGE_TYPE_SENT
                    ) {
                        continue
                    }
                    val address = cursor.getString(addrIdx).orEmpty()
                    val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1
                    result.add(
                        SmsThreadMessage(
                            id = cursor.getLong(idIdx),
                            address = address,
                            contactName = contactLookup.resolveNameOrNumber(address),
                            body = cursor.getString(bodyIdx).orEmpty(),
                            date = cursor.getLong(dateIdx),
                            isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                            subId = subId,
                            simLabel = simManager.resolveSimLabel(subId)
                        )
                    )
                    count++
                }
            }
        }
        return result
    }

    fun getLatestSmsId(): Long {
        if (!SmsRoleHelper.checkPermissions(context).smsGranted) return 0L
        return runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                null,
                null,
                "${Telephony.Sms._ID} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    fun insertInboxMessage(
        address: String,
        body: String,
        timestampMs: Long,
        subId: Int
    ) {
        if (!SmsRoleHelper.isDefaultSmsApp(context)) return
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestampMs)
            put(Telephony.Sms.DATE_SENT, timestampMs)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subId >= 0) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            }
        }
        runCatching {
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }
    }

    fun insertSentMessage(
        address: String,
        body: String,
        timestampMs: Long,
        subId: Int
    ) {
        if (!SmsRoleHelper.isDefaultSmsApp(context)) return
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestampMs)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            if (subId >= 0) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            }
        }
        runCatching {
            context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
        }
    }
}
