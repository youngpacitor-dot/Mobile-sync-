package com.mobilesync.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mobilesync.app.core.AppPermissionStatus
import com.mobilesync.app.data.model.SimInfo
import com.mobilesync.app.data.model.SyncSettings
import com.mobilesync.app.data.model.ThemeMode

@Composable
fun SettingsScreen(
    settings: SyncSettings,
    activeSims: List<SimInfo>,
    permissions: AppPermissionStatus,
    onSelectSim: (Int) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onToggleAutoRetry: (Boolean) -> Unit,
    onMaxRetriesChanged: (Int) -> Unit,
    onToggleForegroundService: (Boolean) -> Unit,
    onToggleOutgoingObserver: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefaultSmsRole: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsCard(title = "Preferred Sending SIM") {
                SimOptionRow(
                    title = "System Default SMS SIM",
                    subtitle = "Follows Android's active default SMS subscription",
                    selected = settings.preferredSubId == SyncSettings.DEFAULT_SUB_ID,
                    onClick = { onSelectSim(SyncSettings.DEFAULT_SUB_ID) }
                )
                activeSims.forEach { sim ->
                    SimOptionRow(
                        title = "${sim.label} (SIM ${sim.slotIndex + 1})",
                        subtitle = sim.carrierName + if (sim.isDefaultSms) " · System Default" else "",
                        selected = settings.preferredSubId == sim.subscriptionId,
                        onClick = { onSelectSim(sim.subscriptionId) }
                    )
                }
                if (activeSims.isEmpty()) {
                    Text(
                        text = if (permissions.phoneStateGranted) {
                            "No active SIM subscriptions detected."
                        } else {
                            "Grant Phone State permission to list installed SIM cards."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Appearance") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Background Execution & Retry") {
                ToggleRow(
                    title = "Keep foreground service active",
                    subtitle = "Displays a persistent low-priority notification so Android keeps offline retry and cellular monitoring alive.",
                    checked = settings.foregroundServiceEnabled,
                    onCheckedChange = onToggleForegroundService
                )
                ToggleRow(
                    title = "Auto-retry when signal returns",
                    subtitle = "Queues pending SMS locally when offline and dispatches automatically once cellular service resumes.",
                    checked = settings.autoRetryEnabled,
                    onCheckedChange = onToggleAutoRetry
                )
                Column {
                    Text(
                        text = "Maximum retry attempts: ${settings.maxRetries}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.maxRetries.toFloat(),
                        onValueChange = { onMaxRetriesChanged(it.toInt()) },
                        valueRange = 1f..15f,
                        steps = 13
                    )
                }
                ToggleRow(
                    title = "Outgoing SMS ContentObserver",
                    subtitle = "Best-effort listener for classic SENT SMS rows written by other SMS apps while the service runs.",
                    checked = settings.outgoingObserverEnabled,
                    onCheckedChange = onToggleOutgoingObserver
                )
            }
        }

        item {
            SettingsCard(title = "Permissions & Android Roles") {
                PermissionRow("SMS (Send, Receive, Read)", permissions.smsGranted)
                PermissionRow("Contacts (Saved Names)", permissions.contactsGranted)
                PermissionRow("Phone State (SIM Detection)", permissions.phoneStateGranted)
                PermissionRow("Notifications", permissions.notificationsGranted)
                PermissionRow("Default SMS App Role", permissions.isDefaultSmsApp)
                PermissionRow("Battery Optimization Excluded", permissions.ignoringBatteryOptimizations)

                Spacer(Modifier.height(4.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                        Text("Request Runtime Permissions")
                    }
                    OutlinedButton(onClick = onRequestDefaultSmsRole, modifier = Modifier.fillMaxWidth()) {
                        Text("Request Default SMS App Role")
                    }
                    OutlinedButton(onClick = onRequestBatteryExemption, modifier = Modifier.fillMaxWidth()) {
                        Text("Battery Optimization Settings")
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Privacy & Android Limitations") {
                Text(
                    text = "Mobile Sync requests NO internet permission. All settings and synchronization history remain stored strictly locally in Room and SharedPreferences on this device. No Firebase, cloud server, or external database is used.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Android platform limitation: An ordinary third-party app cannot universally intercept outgoing SMS from every OEM messaging app or RCS client. For guaranteed outgoing synchronization, grant Mobile Sync the Default SMS App role. Required foreground notifications remain visible at all times.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun SimOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = if (granted) "Granted" else "Not granted",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}
