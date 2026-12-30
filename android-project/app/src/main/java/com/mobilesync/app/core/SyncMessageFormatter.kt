package com.mobilesync.app.core

import android.telephony.PhoneNumberUtils
import com.mobilesync.app.data.model.SyncDirection
import java.security.MessageDigest

object SyncMessageFormatter {

    const val HEADER_MARKER = "MOBILE SYNC"

    /**
     * Exact required incoming SMS format:
     *
     * MOBILE SYNC
     *
     * From: [Sender phone number]
     * Name: [Saved contact name or phone number]
     * To: [Receiving SIM name or SIM 1/SIM 2]
     *
     * Message:
     * [Original received message]
     */
    fun formatIncoming(
        senderNumber: String,
        contactNameOrNumber: String,
        receivingSimLabel: String,
        originalMessage: String
    ): String {
        val safeSender = senderNumber.trim().ifEmpty { "Unknown" }
        val safeName = contactNameOrNumber.trim().ifEmpty { safeSender }
        val safeSim = receivingSimLabel.trim().ifEmpty { "Unknown SIM" }
        return buildString {
            append(HEADER_MARKER)
            append("\n\n")
            append("From: ").append(safeSender).append('\n')
            append("Name: ").append(safeName).append('\n')
            append("To: ").append(safeSim).append("\n\n")
            append("Message:\n")
            append(originalMessage)
        }
    }

    /**
     * Exact required outgoing SMS format:
     *
     * MOBILE SYNC
     *
     * From: [Sending SIM name or SIM 1/SIM 2]
     * To: [Destination phone number]
     * Name: [Saved contact name or phone number]
     *
     * Message:
     * [Original sent message]
     */
    fun formatOutgoing(
        sendingSimLabel: String,
        destinationNumber: String,
        contactNameOrNumber: String,
        originalMessage: String
    ): String {
        val safeSim = sendingSimLabel.trim().ifEmpty { "Unknown SIM" }
        val safeDest = destinationNumber.trim().ifEmpty { "Unknown" }
        val safeName = contactNameOrNumber.trim().ifEmpty { safeDest }
        return buildString {
            append(HEADER_MARKER)
            append("\n\n")
            append("From: ").append(safeSim).append('\n')
            append("To: ").append(safeDest).append('\n')
            append("Name: ").append(safeName).append("\n\n")
            append("Message:\n")
            append(originalMessage)
        }
    }

    /**
     * Prevents infinite forwarding loops when Phone B replies or Mobile Sync forwards its own copy.
     */
    fun isForwardedByMobileSync(body: String): Boolean {
        val trimmed = body.trimStart()
        return trimmed.startsWith("$HEADER_MARKER\n\nFrom:") ||
            trimmed.startsWith("$HEADER_MARKER\r\n\r\nFrom:")
    }

    fun normalizePhoneNumber(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        val hasPlus = cleaned.startsWith("+")
        val digits = cleaned.filter { it.isDigit() }
        return if (hasPlus) "+$digits" else digits
    }

    fun isValidPhoneNumber(raw: String): Boolean {
        val normalized = normalizePhoneNumber(raw)
        val digitsOnly = normalized.filter { it.isDigit() }
        return digitsOnly.length in 5..15
    }

    @Suppress("DEPRECATION")
    fun areSamePhoneNumber(a: String, b: String): Boolean {
        val normA = normalizePhoneNumber(a)
        val normB = normalizePhoneNumber(b)
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        if (PhoneNumberUtils.compare(normA, normB)) return true
        val digitsA = normA.filter { it.isDigit() }
        val digitsB = normB.filter { it.isDigit() }
        if (digitsA.length >= 7 && digitsB.length >= 7) {
            return digitsA.endsWith(digitsB.takeLast(7)) || digitsB.endsWith(digitsA.takeLast(7))
        }
        return false
    }

    /**
     * Creates a deterministic SHA-256 deduplication key.
     * Bucketing timestamp into 10-second windows stops duplicate triggers from
     * overlapping SMS_DELIVER / SMS_RECEIVED / ContentObserver callbacks while
     * allowing genuine repeat messages sent later.
     */
    fun buildDedupKey(
        direction: SyncDirection,
        peerNumber: String,
        body: String,
        timestampMs: Long
    ): String {
        val bucket = timestampMs / 10_000L
        val raw = "${direction.name}|${normalizePhoneNumber(peerNumber)}|${body.trim()}|$bucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
