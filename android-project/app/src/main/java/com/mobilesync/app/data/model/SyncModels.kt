package com.mobilesync.app.data.model

enum class SyncDirection {
    INCOMING,
    OUTGOING
}

enum class SyncStatus {
    PENDING,
    SENDING,
    SENT,
    DELIVERED,
    FAILED
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val label: String,
    val carrierName: String,
    val isDefaultSms: Boolean
)

data class SyncSettings(
    val syncEnabled: Boolean = false,
    val receiverNumber: String = "",
    val incomingEnabled: Boolean = true,
    val outgoingEnabled: Boolean = true,
    val preferredSubId: Int = DEFAULT_SUB_ID,
    val autoRetryEnabled: Boolean = true,
    val maxRetries: Int = 5,
    val foregroundServiceEnabled: Boolean = true,
    val outgoingObserverEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastObservedSmsId: Long = 0L
) {
    companion object {
        const val DEFAULT_SUB_ID = -1
    }
}

data class SyncCounts(
    val total: Int = 0,
    val successful: Int = 0,
    val failed: Int = 0,
    val pending: Int = 0
)

data class SmsThreadMessage(
    val id: Long,
    val address: String,
    val contactName: String,
    val body: String,
    val date: Long,
    val isIncoming: Boolean,
    val subId: Int,
    val simLabel: String
)
