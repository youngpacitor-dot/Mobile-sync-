package com.mobilesync.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.mobilesync.app.data.model.SyncSettings
import com.mobilesync.app.data.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<SyncSettings> = _settings.asStateFlow()

    fun current(): SyncSettings = _settings.value

    private fun readSettings(): SyncSettings {
        val themeStr = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        return SyncSettings(
            syncEnabled = prefs.getBoolean(KEY_SYNC_ENABLED, false),
            receiverNumber = prefs.getString(KEY_RECEIVER_NUMBER, "") ?: "",
            incomingEnabled = prefs.getBoolean(KEY_INCOMING_ENABLED, true),
            outgoingEnabled = prefs.getBoolean(KEY_OUTGOING_ENABLED, true),
            preferredSubId = prefs.getInt(KEY_PREFERRED_SUB_ID, SyncSettings.DEFAULT_SUB_ID),
            autoRetryEnabled = prefs.getBoolean(KEY_AUTO_RETRY, true),
            maxRetries = prefs.getInt(KEY_MAX_RETRIES, 5),
            foregroundServiceEnabled = prefs.getBoolean(KEY_FOREGROUND_SERVICE, true),
            outgoingObserverEnabled = prefs.getBoolean(KEY_OUTGOING_OBSERVER, true),
            themeMode = theme,
            lastObservedSmsId = prefs.getLong(KEY_LAST_OBSERVED_SMS_ID, 0L)
        )
    }

    fun update(transform: (SyncSettings) -> SyncSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_SYNC_ENABLED, next.syncEnabled)
            .putString(KEY_RECEIVER_NUMBER, next.receiverNumber.trim())
            .putBoolean(KEY_INCOMING_ENABLED, next.incomingEnabled)
            .putBoolean(KEY_OUTGOING_ENABLED, next.outgoingEnabled)
            .putInt(KEY_PREFERRED_SUB_ID, next.preferredSubId)
            .putBoolean(KEY_AUTO_RETRY, next.autoRetryEnabled)
            .putInt(KEY_MAX_RETRIES, next.maxRetries.coerceIn(1, 20))
            .putBoolean(KEY_FOREGROUND_SERVICE, next.foregroundServiceEnabled)
            .putBoolean(KEY_OUTGOING_OBSERVER, next.outgoingObserverEnabled)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .putLong(KEY_LAST_OBSERVED_SMS_ID, next.lastObservedSmsId)
            .apply()
        _settings.value = next
    }

    fun setLastObservedSmsId(smsId: Long) {
        prefs.edit().putLong(KEY_LAST_OBSERVED_SMS_ID, smsId).apply()
        _settings.value = _settings.value.copy(lastObservedSmsId = smsId)
    }

    companion object {
        private const val PREFS_NAME = "mobile_sync_settings"
        private const val KEY_SYNC_ENABLED = "sync_enabled"
        private const val KEY_RECEIVER_NUMBER = "receiver_number"
        private const val KEY_INCOMING_ENABLED = "incoming_enabled"
        private const val KEY_OUTGOING_ENABLED = "outgoing_enabled"
        private const val KEY_PREFERRED_SUB_ID = "preferred_sub_id"
        private const val KEY_AUTO_RETRY = "auto_retry_enabled"
        private const val KEY_MAX_RETRIES = "max_retries"
        private const val KEY_FOREGROUND_SERVICE = "foreground_service_enabled"
        private const val KEY_OUTGOING_OBSERVER = "outgoing_observer_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LAST_OBSERVED_SMS_ID = "last_observed_sms_id"
    }
}
