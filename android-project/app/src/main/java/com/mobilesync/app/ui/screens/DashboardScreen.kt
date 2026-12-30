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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mobilesync.app.core.AppPermissionStatus
import com.mobilesync.app.data.local.SyncRecordEntity
import com.mobilesync.app.data.model.SyncCounts
import com.mobilesync.app.data.model.SyncSettings
import com.mobilesync.app.ui.components.SyncRecordDetailDialog
import com.mobilesync.app.ui.components.SyncRecordRow

@Composable
fun DashboardScreen(
    settings: SyncSettings,
    counts: SyncCounts,
    recentRecords: List<SyncRecordEntity>,
    selectedSimLabel: String,
    cellularStatus: String,
    permissions: AppPermissionStatus,
    onToggleSync: (Boolean) -> Unit,
    onSaveReceiver: (String) -> Unit,
    onToggleIncoming: (Boolean) -> Unit,
    onToggleOutgoing: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefaultSmsRole: () -> Unit,
    onRetryRecord: (Long) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    var receiverInput by remember(settings.receiverNumber) { mutableStateOf(settings.receiverNumber) }
    var selectedRecord by remember { mutableStateOf<SyncRecordEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (settings.syncEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.syncEnabled) {
                                "Synchronization Active"
                            } else {
                                "Synchronization Off"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$cellularStatus · Offline GSM SMS only",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.syncEnabled,
                        onCheckedChange = onToggleSync
                    )
                }
            }
        }

        if (!permissions.smsGranted || !permissions.phoneStateGranted || !permissions.contactsGranted) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Permissions Needed",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Grant SMS, Contacts, and Phone State permissions so Mobile Sync can forward messages, look up saved names, and identify SIM cards.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onRequestPermissions) {
                            Text("Grant Permissions")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Phone B Receiver Number",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = receiverInput,
                            onValueChange = { receiverInput = it },
                            placeholder = { Text("+1 555 010 9988") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onSaveReceiver(receiverInput) }) {
                            Text("Save")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Incoming SMS Forwarding", fontWeight = FontWeight.Medium)
                            Text(
                                text = "Forward received SMS messages to Phone B",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.incomingEnabled, onCheckedChange = onToggleIncoming)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Outgoing SMS Forwarding", fontWeight = FontWeight.Medium)
                            Text(
                                text = if (permissions.isDefaultSmsApp) {
                                    "Active via Default SMS App role"
                                } else {
                                    "Requires Default SMS App role for reliable capture"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.outgoingEnabled, onCheckedChange = onToggleOutgoing)
                    }

                    if (!permissions.isDefaultSmsApp && settings.outgoingEnabled) {
                        OutlinedButton(onClick = onRequestDefaultSmsRole) {
                            Text("Set as Default SMS App")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Selected Sending SIM", fontWeight = FontWeight.Medium)
                            Text(
                                text = selectedSimLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("Change")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile("Total", counts.total.toString(), Modifier.weight(1f))
                MetricTile("Success", counts.successful.toString(), Modifier.weight(1f))
                MetricTile("Failed", counts.failed.toString(), Modifier.weight(1f))
                MetricTile("Pending", counts.pending.toString(), Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Sync History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (recentRecords.isNotEmpty()) {
                    TextButton(onClick = onOpenHistory) {
                        Text("View All")
                    }
                }
            }
        }

        if (recentRecords.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No SMS messages forwarded yet. When cellular SMS messages arrive or are sent with sync enabled, they will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(recentRecords, key = { it.id }) { record ->
                SyncRecordRow(
                    record = record,
                    onClick = { selectedRecord = record },
                    onRetry = { onRetryRecord(record.id) }
                )
            }
        }
    }

    selectedRecord?.let { record ->
        SyncRecordDetailDialog(
            record = record,
            onDismiss = { selectedRecord = null },
            onRetry = { onRetryRecord(record.id) },
            onDelete = { onDeleteRecord(record.id) }
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
