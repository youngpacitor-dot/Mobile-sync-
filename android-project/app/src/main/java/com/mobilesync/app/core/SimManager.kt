package com.mobilesync.app.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.ServiceState
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.mobilesync.app.data.model.SimInfo
import com.mobilesync.app.data.model.SyncSettings

class SimManager(private val context: Context) {

    fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimInfo> {
        if (!hasPhoneStatePermission()) return emptyList()
        val subscriptionManager =
            context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val defaultSmsSubId = SubscriptionManager.getDefaultSmsSubscriptionId()

        return runCatching {
            val infoList: List<SubscriptionInfo> =
                subscriptionManager.activeSubscriptionInfoList.orEmpty()
            infoList
                .sortedBy { it.simSlotIndex }
                .map { info ->
                    val slotNumber = if (info.simSlotIndex >= 0) info.simSlotIndex + 1 else 0
                    val rawDisplay = info.displayName?.toString()?.trim().orEmpty()
                    val carrier = info.carrierName?.toString()?.trim().orEmpty()
                    val label = when {
                        rawDisplay.isNotEmpty() -> rawDisplay
                        slotNumber > 0 -> "SIM $slotNumber"
                        else -> "Unknown SIM"
                    }
                    SimInfo(
                        subscriptionId = info.subscriptionId,
                        slotIndex = info.simSlotIndex,
                        label = label,
                        carrierName = carrier.ifEmpty { "Cellular Carrier" },
                        isDefaultSms = info.subscriptionId == defaultSmsSubId
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun resolveSimLabel(subId: Int, fallbackSlotIndex: Int = -1): String {
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subId > 0) {
            val match = getActiveSims().firstOrNull { it.subscriptionId == subId }
            if (match != null) {
                val slotTag = if (match.slotIndex >= 0) "SIM ${match.slotIndex + 1}" else ""
                return if (match.label.equals(slotTag, ignoreCase = true) || slotTag.isEmpty()) {
                    match.label
                } else {
                    "${match.label} ($slotTag)"
                }
            }
        }
        return when {
            fallbackSlotIndex == 0 -> "SIM 1"
            fallbackSlotIndex == 1 -> "SIM 2"
            fallbackSlotIndex > 1 -> "SIM ${fallbackSlotIndex + 1}"
            else -> "Unknown SIM"
        }
    }

    fun extractSubscriptionId(intent: Intent?): Int {
        if (intent == null) return SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val candidates = listOf(
            "subscription",
            "android.telephony.extra.SUBSCRIPTION_INDEX",
            "sub_id",
            "simId"
        )
        for (key in candidates) {
            val value = intent.getIntExtra(key, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            if (value != SubscriptionManager.INVALID_SUBSCRIPTION_ID && value >= 0) {
                return value
            }
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    fun extractSlotIndex(intent: Intent?): Int {
        if (intent == null) return -1
        val candidates = listOf(
            "android.telephony.extra.SLOT_INDEX",
            "slot",
            "simSlot",
            "phone"
        )
        for (key in candidates) {
            val value = intent.getIntExtra(key, -1)
            if (value >= 0) return value
        }
        return -1
    }

    /**
     * Resolves the subscription ID used for forwarding SMS messages.
     */
    fun resolveSendingSubId(preferredSubId: Int): Int {
        val activeSims = getActiveSims()
        if (preferredSubId != SyncSettings.DEFAULT_SUB_ID &&
            activeSims.any { it.subscriptionId == preferredSubId }
        ) {
            return preferredSubId
        }
        val defaultSmsSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (isValidSubId(defaultSmsSubId) &&
            (activeSims.isEmpty() || activeSims.any { it.subscriptionId == defaultSmsSubId })
        ) {
            return defaultSmsSubId
        }
        return activeSims.firstOrNull()?.subscriptionId
            ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    @Suppress("DEPRECATION")
    fun getSmsManagerForSubId(subId: Int): SmsManager {
        return if (isValidSubId(subId)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            } else {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    fun isAirplaneModeOn(): Boolean {
        return Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) != 0
    }

    /**
     * Checks whether the cellular modem has service for outgoing GSM SMS.
     * Never depends on Wi-Fi or mobile internet data.
     */
    @SuppressLint("MissingPermission")
    fun isCellularSmsAvailable(subId: Int): Boolean {
        if (isAirplaneModeOn()) return false
        val baseTelephony = context.getSystemService(TelephonyManager::class.java) ?: return false
        val telephony = if (isValidSubId(subId)) {
            baseTelephony.createForSubscriptionId(subId)
        } else {
            baseTelephony
        }

        if (telephony.simState != TelephonyManager.SIM_STATE_READY) {
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasPhoneStatePermission()) {
            val state = runCatching { telephony.serviceState?.state }.getOrNull()
            if (state != null) {
                state == ServiceState.STATE_IN_SERVICE
            } else {
                telephony.networkType != TelephonyManager.NETWORK_TYPE_UNKNOWN ||
                    telephony.simState == TelephonyManager.SIM_STATE_READY
            }
        } else {
            telephony.simState == TelephonyManager.SIM_STATE_READY
        }
    }

    fun getCellularStatusLabel(preferredSubId: Int): String {
        if (isAirplaneModeOn()) return "Airplane Mode"
        val subId = resolveSendingSubId(preferredSubId)
        val baseTelephony = context.getSystemService(TelephonyManager::class.java)
            ?: return "Telephony Unavailable"
        val telephony = if (isValidSubId(subId)) {
            baseTelephony.createForSubscriptionId(subId)
        } else {
            baseTelephony
        }
        return when (telephony.simState) {
            TelephonyManager.SIM_STATE_ABSENT -> "No SIM Card"
            TelephonyManager.SIM_STATE_PIN_REQUIRED,
            TelephonyManager.SIM_STATE_PUK_REQUIRED,
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "SIM Locked"
            TelephonyManager.SIM_STATE_READY -> {
                if (isCellularSmsAvailable(subId)) "Cellular Ready" else "No Cellular Service"
            }
            else -> "SIM Unavailable"
        }
    }

    private fun isValidSubId(subId: Int): Boolean {
        return subId >= 0 && subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }
}
