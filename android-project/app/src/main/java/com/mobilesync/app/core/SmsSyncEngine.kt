package com.mobilesync.app.core

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import com.mobilesync.app.data.local.SettingsStore
import com.mobilesync.app.data.local.SyncDao
import com.mobilesync.app.data.local.SyncRecordEntity
import com.mobilesync.app.data.model.SyncDirection
import com.mobilesync.app.data.model.SyncStatus
import com.mobilesync.app.receivers.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Core offline GSM SMS forwarding engine.
 * Handles deduplication, loop prevention, exact formatting, cellular availability checks,
 * multipart SMS splitting, sent/delivered callback tracking, and pending queue retries.
 */
class SmsSyncEngine(
    private val context: Context,
    private val syncDao: SyncDao,
    private val settingsStore: SettingsStore,
    private val simManager: SimManager,
    private val contactLookup: ContactLookup
) {

    suspend fun handleIncomingSms(
        senderNumber: String,
        body: String,
        sourceSubId: Int,
        fallbackSlotIndex: Int = -1,
        timestampMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val settings = settingsStore.current()
        if (!settings.syncEnabled || !settings.incomingEnabled) return@withContext
        val targetNumber = settings.receiverNumber.trim()
        if (!SyncMessageFormatter.isValidPhoneNumber(targetNumber)) return@withContext

        // Loop protection: ignore messages already forwarded by Mobile Sync or sent by Phone B with marker
        if (SyncMessageFormatter.isForwardedByMobileSync(body)) return@withContext
        if (SyncMessageFormatter.areSamePhoneNumber(senderNumber, targetNumber) &&
            body.trimStart().startsWith(SyncMessageFormatter.HEADER_MARKER)
        ) {
            return@withContext
        }

        val contactName = contactLookup.resolveNameOrNumber(senderNumber)
        val receivingSimLabel = simManager.resolveSimLabel(sourceSubId, fallbackSlotIndex)
        val formatted = SyncMessageFormatter.formatIncoming(
            senderNumber = senderNumber,
            contactNameOrNumber = contactName,
            receivingSimLabel = receivingSimLabel,
            originalMessage = body
        )

        enqueueAndDispatch(
            direction = SyncDirection.INCOMING,
            peerNumber = senderNumber,
            contactName = contactName,
            simLabel = receivingSimLabel,
            sourceSubId = sourceSubId,
            receiverNumber = targetNumber,
            originalBody = body,
            formattedBody = formatted,
            timestampMs = timestampMs
        )
    }

    suspend fun handleOutgoingSms(
        destinationNumber: String,
        body: String,
        sourceSubId: Int,
        fallbackSlotIndex: Int = -1,
        timestampMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val settings = settingsStore.current()
        if (!settings.syncEnabled || !settings.outgoingEnabled) return@withContext
        val targetNumber = settings.receiverNumber.trim()
        if (!SyncMessageFormatter.isValidPhoneNumber(targetNumber)) return@withContext

        // Loop protection: never forward SMS sent directly to Phone B or forwarded copies
        if (SyncMessageFormatter.areSamePhoneNumber(destinationNumber, targetNumber)) return@withContext
        if (SyncMessageFormatter.isForwardedByMobileSync(body)) return@withContext

        val contactName = contactLookup.resolveNameOrNumber(destinationNumber)
        val sendingSimLabel = simManager.resolveSimLabel(sourceSubId, fallbackSlotIndex)
        val formatted = SyncMessageFormatter.formatOutgoing(
            sendingSimLabel = sendingSimLabel,
            destinationNumber = destinationNumber,
            contactNameOrNumber = contactName,
            originalMessage = body
        )

        enqueueAndDispatch(
            direction = SyncDirection.OUTGOING,
            peerNumber = destinationNumber,
            contactName = contactName,
            simLabel = sendingSimLabel,
            sourceSubId = sourceSubId,
            receiverNumber = targetNumber,
            originalBody = body,
            formattedBody = formatted,
            timestampMs = timestampMs
        )
    }

    private suspend fun enqueueAndDispatch(
        direction: SyncDirection,
        peerNumber: String,
        contactName: String,
        simLabel: String,
        sourceSubId: Int,
        receiverNumber: String,
        originalBody: String,
        formattedBody: String,
        timestampMs: Long
    ) {
        val dedupKey = SyncMessageFormatter.buildDedupKey(
            direction = direction,
            peerNumber = peerNumber,
            body = originalBody,
            timestampMs = timestampMs
        )
        val sendSubId = simManager.resolveSendingSubId(settingsStore.current().preferredSubId)

        val entity = SyncRecordEntity(
            dedupKey = dedupKey,
            direction = direction,
            peerNumber = peerNumber.trim(),
            contactName = contactName,
            simLabel = simLabel,
            sourceSubId = sourceSubId,
            sendSubId = sendSubId,
            receiverNumber = receiverNumber,
            originalBody = originalBody,
            formattedBody = formattedBody,
            status = SyncStatus.PENDING,
            timestamp = timestampMs,
            updatedAt = System.currentTimeMillis()
        )

        val insertedId = syncDao.insertIfAbsent(entity)
        if (insertedId <= 0L) {
            // Duplicate detected — skip forwarding.
            return
        }
        dispatchRecordById(insertedId)
    }

    suspend fun dispatchRecordById(recordId: Long) = withContext(Dispatchers.IO) {
        val record = syncDao.getById(recordId) ?: return@withContext
        val settings = settingsStore.current()
        if (!SmsRoleHelper.checkPermissions(context).smsGranted) {
            syncDao.updateStatus(
                id = record.id,
                status = SyncStatus.FAILED,
                errorMessage = "SMS permission not granted",
                incrementRetry = 0,
                updatedAt = System.currentTimeMillis()
            )
            return@withContext
        }

        val sendSubId = simManager.resolveSendingSubId(settings.preferredSubId)
        if (!simManager.isCellularSmsAvailable(sendSubId)) {
            val reason = simManager.getCellularStatusLabel(settings.preferredSubId)
            syncDao.updateStatus(
                id = record.id,
                status = SyncStatus.PENDING,
                errorMessage = "Waiting for cellular service ($reason)",
                incrementRetry = 0,
                updatedAt = System.currentTimeMillis()
            )
            return@withContext
        }

        runCatching {
            val smsManager = simManager.getSmsManagerForSubId(sendSubId)
            val divided = smsManager.divideMessage(record.formattedBody)
            val parts = if (divided.isNullOrEmpty()) {
                arrayListOf(record.formattedBody)
            } else {
                ArrayList(divided)
            }

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            val deliveryIntents = ArrayList<PendingIntent>(parts.size)
            val pendingFlags = buildPendingIntentFlags()

            for (index in parts.indices) {
                val sentRequestCode = ((record.id * 100) + index).toInt() and 0x7FFFFFFF
                val deliveryRequestCode = ((record.id * 100) + index + 50_000).toInt() and 0x7FFFFFFF

                val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_SENT
                    `package` = context.packageName
                    putExtra(SmsStatusReceiver.EXTRA_RECORD_ID, record.id)
                    putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, index)
                    putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, parts.size)
                }
                val deliveredIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                    `package` = context.packageName
                    putExtra(SmsStatusReceiver.EXTRA_RECORD_ID, record.id)
                    putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, index)
                    putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, parts.size)
                }

                sentIntents.add(
                    PendingIntent.getBroadcast(context, sentRequestCode, sentIntent, pendingFlags)
                )
                deliveryIntents.add(
                    PendingIntent.getBroadcast(context, deliveryRequestCode, deliveredIntent, pendingFlags)
                )
            }

            syncDao.markSending(
                id = record.id,
                status = SyncStatus.SENDING,
                sendSubId = sendSubId,
                totalParts = parts.size,
                updatedAt = System.currentTimeMillis()
            )

            if (parts.size == 1) {
                smsManager.sendTextMessage(
                    record.receiverNumber,
                    null,
                    parts[0],
                    sentIntents[0],
                    deliveryIntents[0]
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    record.receiverNumber,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            }
        }.onFailure { throwable ->
            val settingsNow = settingsStore.current()
            val nextRetryCount = record.retryCount + 1
            val shouldStayPending = settingsNow.autoRetryEnabled && nextRetryCount < settingsNow.maxRetries
            syncDao.updateStatus(
                id = record.id,
                status = if (shouldStayPending) SyncStatus.PENDING else SyncStatus.FAILED,
                errorMessage = throwable.message ?: "Unable to dispatch GSM SMS",
                incrementRetry = 1,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun retryPendingQueue() = withContext(Dispatchers.IO) {
        val settings = settingsStore.current()
        if (!settings.syncEnabled) return@withContext
        val sendSubId = simManager.resolveSendingSubId(settings.preferredSubId)
        if (!simManager.isCellularSmsAvailable(sendSubId)) return@withContext

        val pending = syncDao.getPendingRecords(settings.maxRetries)
        for (record in pending) {
            dispatchRecordById(record.id)
        }
    }

    suspend fun retrySingleRecord(recordId: Long) = withContext(Dispatchers.IO) {
        val record = syncDao.getById(recordId) ?: return@withContext
        syncDao.updateStatus(
            id = record.id,
            status = SyncStatus.PENDING,
            errorMessage = null,
            incrementRetry = 0,
            updatedAt = System.currentTimeMillis()
        )
        dispatchRecordById(record.id)
    }

    /**
     * Sends a normal user-composed SMS directly (used when Mobile Sync is the Default SMS App)
     * and triggers outgoing synchronization if enabled.
     */
    fun sendDirectSms(
        destinationNumber: String,
        messageBody: String,
        subId: Int
    ): Result<Unit> {
        return runCatching {
            val resolvedSubId = if (subId >= 0) subId else simManager.resolveSendingSubId(subId)
            val smsManager = simManager.getSmsManagerForSubId(resolvedSubId)
            val divided = smsManager.divideMessage(messageBody)
            val parts = if (divided.isNullOrEmpty()) arrayListOf(messageBody) else ArrayList(divided)
            if (parts.size == 1) {
                smsManager.sendTextMessage(destinationNumber, null, parts[0], null, null)
            } else {
                smsManager.sendMultipartTextMessage(destinationNumber, null, parts, null, null)
            }
        }
    }

    suspend fun handleSentCallback(
        recordId: Long,
        totalParts: Int,
        resultCode: Int,
        errorCode: Int
    ) = withContext(Dispatchers.IO) {
        val record = syncDao.getById(recordId) ?: return@withContext
        if (resultCode == Activity.RESULT_OK) {
            val newSentCount = (record.sentParts + 1).coerceAtMost(totalParts)
            val nextStatus = when {
                record.status == SyncStatus.FAILED -> SyncStatus.FAILED
                record.status == SyncStatus.DELIVERED -> SyncStatus.DELIVERED
                newSentCount >= totalParts -> SyncStatus.SENT
                else -> SyncStatus.SENDING
            }
            syncDao.updateSentProgress(
                id = recordId,
                sentParts = newSentCount,
                status = nextStatus,
                errorMessage = if (nextStatus == SyncStatus.FAILED) record.errorMessage else null,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            val errorLabel = mapSmsError(resultCode, errorCode)
            val settings = settingsStore.current()
            val retryable = (resultCode == SmsManager.RESULT_ERROR_NO_SERVICE ||
                resultCode == SmsManager.RESULT_ERROR_RADIO_OFF) &&
                settings.autoRetryEnabled &&
                (record.retryCount + 1) < settings.maxRetries
            syncDao.updateStatus(
                id = recordId,
                status = if (retryable) SyncStatus.PENDING else SyncStatus.FAILED,
                errorMessage = errorLabel,
                incrementRetry = 1,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun handleDeliveredCallback(
        recordId: Long,
        totalParts: Int,
        resultCode: Int
    ) = withContext(Dispatchers.IO) {
        if (resultCode != Activity.RESULT_OK) return@withContext
        val record = syncDao.getById(recordId) ?: return@withContext
        val newDelivered = (record.deliveredParts + 1).coerceAtMost(totalParts)
        val nextStatus = if (newDelivered >= totalParts && record.status != SyncStatus.FAILED) {
            SyncStatus.DELIVERED
        } else {
            record.status
        }
        syncDao.updateDeliveredProgress(
            id = recordId,
            deliveredParts = newDelivered,
            status = nextStatus,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun buildPendingIntentFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
    }

    private fun mapSmsError(resultCode: Int, errorCode: Int): String {
        val base = when (resultCode) {
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Generic GSM failure"
            SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service"
            SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid SMS PDU"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio off (Airplane mode)"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Carrier SMS rate limit exceeded"
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code blocked"
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Short code permanently blocked"
            else -> "SMS send error ($resultCode)"
        }
        return if (errorCode > 0) "$base [code $errorCode]" else base
    }
}
