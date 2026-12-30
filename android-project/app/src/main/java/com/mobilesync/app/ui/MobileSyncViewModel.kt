package com.mobilesync.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mobilesync.app.MobileSyncApp
import com.mobilesync.app.core.AppPermissionStatus
import com.mobilesync.app.core.SmsRoleHelper
import com.mobilesync.app.core.SyncMessageFormatter
import com.mobilesync.app.data.local.SyncRecordEntity
import com.mobilesync.app.data.model.SimInfo
import com.mobilesync.app.data.model.SmsThreadMessage
import com.mobilesync.app.data.model.SyncCounts
import com.mobilesync.app.data.model.SyncSettings
import com.mobilesync.app.data.model.ThemeMode
import com.mobilesync.app.services.SyncForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MobileSyncViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MobileSyncApp
    private val dao = app.database.syncDao()

    val settings: StateFlow<SyncSettings> = app.settingsStore.settings

    val counts: StateFlow<SyncCounts> = dao.observeCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncCounts())

    val recentRecords: StateFlow<List<SyncRecordEntity>> = dao.observeRecent(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allRecords: StateFlow<List<SyncRecordEntity>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeSims = MutableStateFlow<List<SimInfo>>(emptyList())
    val activeSims: StateFlow<List<SimInfo>> = _activeSims.asStateFlow()

    private val _permissions = MutableStateFlow(SmsRoleHelper.checkPermissions(app))
    val permissions: StateFlow<AppPermissionStatus> = _permissions.asStateFlow()

    private val _cellularStatus = MutableStateFlow("Checking...")
    val cellularStatus: StateFlow<String> = _cellularStatus.asStateFlow()

    private val _deviceMessages = MutableStateFlow<List<SmsThreadMessage>>(emptyList())
    val deviceMessages: StateFlow<List<SmsThreadMessage>> = _deviceMessages.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        refreshEnvironment()
    }

    fun refreshEnvironment() {
        val status = SmsRoleHelper.checkPermissions(app)
        _permissions.value = status
        _activeSims.value = app.simManager.getActiveSims()
        _cellularStatus.value = app.simManager.getCellularStatusLabel(
            settings.value.preferredSubId
        )
        viewModelScope.launch(Dispatchers.IO) {
            _deviceMessages.value = app.smsRepository.loadRecentDeviceMessages(80)
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun setSyncEnabled(enabled: Boolean) {
        val current = settings.value
        if (enabled && !SyncMessageFormatter.isValidPhoneNumber(current.receiverNumber)) {
            _feedbackMessage.value = "Enter a valid Phone B number before turning synchronization on."
            return
        }
        if (enabled && !_permissions.value.smsGranted) {
            _feedbackMessage.value = "Grant SMS permissions before enabling synchronization."
            return
        }

        app.settingsStore.update { it.copy(syncEnabled = enabled) }
        if (enabled && app.settingsStore.current().foregroundServiceEnabled) {
            SyncForegroundService.start(app)
        } else {
            SyncForegroundService.stop(app)
        }
        _feedbackMessage.value = if (enabled) {
            "Offline SMS synchronization turned ON."
        } else {
            "Synchronization paused."
        }
    }

    fun saveReceiverNumber(rawNumber: String) {
        val cleaned = rawNumber.trim()
        if (!SyncMessageFormatter.isValidPhoneNumber(cleaned)) {
            _feedbackMessage.value = "Please enter a valid phone number (5–15 digits)."
            return
        }
        app.settingsStore.update { it.copy(receiverNumber = cleaned) }
        if (app.settingsStore.current().syncEnabled && app.settingsStore.current().foregroundServiceEnabled) {
            SyncForegroundService.start(app)
        }
        _feedbackMessage.value = "Phone B number saved locally."
    }

    fun setIncomingEnabled(enabled: Boolean) {
        app.settingsStore.update { it.copy(incomingEnabled = enabled) }
    }

    fun setOutgoingEnabled(enabled: Boolean) {
        app.settingsStore.update { it.copy(outgoingEnabled = enabled) }
    }

    fun setPreferredSim(subId: Int) {
        app.settingsStore.update { it.copy(preferredSubId = subId) }
        _cellularStatus.value = app.simManager.getCellularStatusLabel(subId)
    }

    fun setAutoRetryEnabled(enabled: Boolean) {
        app.settingsStore.update { it.copy(autoRetryEnabled = enabled) }
    }

    fun setMaxRetries(value: Int) {
        app.settingsStore.update { it.copy(maxRetries = value.coerceIn(1, 20)) }
    }

    fun setForegroundServiceEnabled(enabled: Boolean) {
        app.settingsStore.update { it.copy(foregroundServiceEnabled = enabled) }
        if (enabled && settings.value.syncEnabled) {
            SyncForegroundService.start(app)
        } else if (!enabled) {
            SyncForegroundService.stop(app)
        }
    }

    fun setOutgoingObserverEnabled(enabled: Boolean) {
        app.settingsStore.update { it.copy(outgoingObserverEnabled = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        app.settingsStore.update { it.copy(themeMode = mode) }
    }

    fun retryRecord(recordId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            app.syncEngine.retrySingleRecord(recordId)
            _feedbackMessage.value = "Retry queued over GSM cellular."
        }
    }

    fun retryPendingQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            app.syncEngine.retryPendingQueue()
            _feedbackMessage.value = "Checked pending queue."
        }
    }

    fun deleteRecord(recordId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteById(recordId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearAll()
            _feedbackMessage.value = "Local sync history cleared."
        }
    }

    fun sendSmsAndSync(destination: String, body: String, subId: Int) {
        val target = destination.trim()
        val text = body.trim()
        if (!SyncMessageFormatter.isValidPhoneNumber(target)) {
            _feedbackMessage.value = "Enter a valid destination phone number."
            return
        }
        if (text.isEmpty()) {
            _feedbackMessage.value = "Message text cannot be empty."
            return
        }
        if (!_permissions.value.smsGranted) {
            _feedbackMessage.value = "SMS permission is required to send messages."
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val resolvedSubId = app.simManager.resolveSendingSubId(subId)
            val result = app.syncEngine.sendDirectSms(target, text, resolvedSubId)
            if (result.isSuccess) {
                val now = System.currentTimeMillis()
                if (SmsRoleHelper.isDefaultSmsApp(app)) {
                    app.smsRepository.insertSentMessage(target, text, now, resolvedSubId)
                }
                app.syncEngine.handleOutgoingSms(
                    destinationNumber = target,
                    body = text,
                    sourceSubId = resolvedSubId,
                    timestampMs = now
                )
                _deviceMessages.value = app.smsRepository.loadRecentDeviceMessages(80)
                _feedbackMessage.value = "SMS sent via cellular network."
            } else {
                _feedbackMessage.value = result.exceptionOrNull()?.message ?: "Failed to send SMS."
            }
        }
    }

    fun selectedSimLabel(): String {
        val subId = settings.value.preferredSubId
        if (subId == SyncSettings.DEFAULT_SUB_ID) {
            return "System Default SIM"
        }
        return _activeSims.value.firstOrNull { it.subscriptionId == subId }?.let {
            "${it.label} (SIM ${it.slotIndex + 1})"
        } ?: "Unknown SIM"
    }
}
