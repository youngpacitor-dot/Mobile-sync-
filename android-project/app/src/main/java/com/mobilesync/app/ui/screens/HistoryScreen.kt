package com.mobilesync.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mobilesync.app.data.local.SyncRecordEntity
import com.mobilesync.app.data.model.SyncDirection
import com.mobilesync.app.data.model.SyncStatus
import com.mobilesync.app.ui.components.SyncRecordDetailDialog
import com.mobilesync.app.ui.components.SyncRecordRow

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    PENDING("Pending"),
    FAILED("Failed")
}

@Composable
fun HistoryScreen(
    records: List<SyncRecordEntity>,
    onRetryRecord: (Long) -> Unit,
    onRetryAllPending: () -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var selectedRecord by remember { mutableStateOf<SyncRecordEntity?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val filtered = remember(records, query, filter) {
        records.filter { record ->
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.INCOMING -> record.direction == SyncDirection.INCOMING
                HistoryFilter.OUTGOING -> record.direction == SyncDirection.OUTGOING
                HistoryFilter.PENDING -> record.status == SyncStatus.PENDING || record.status == SyncStatus.SENDING
                HistoryFilter.FAILED -> record.status == SyncStatus.FAILED
            }
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                record.peerNumber.lowercase().contains(q) ||
                record.contactName.lowercase().contains(q) ||
                record.originalBody.lowercase().contains(q) ||
                record.simLabel.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search number, contact, SIM, or message") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRetryAllPending) {
                    Text("Retry Pending")
                }
                if (records.isNotEmpty()) {
                    OutlinedButton(onClick = { showClearDialog = true }) {
                        Text("Clear History")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Text(
                text = "No matching synchronization records found.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { record ->
                    SyncRecordRow(
                        record = record,
                        onClick = { selectedRecord = record },
                        onRetry = { onRetryRecord(record.id) }
                    )
                }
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

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Local History") },
            text = { Text("Delete all saved synchronization records from this device? This does not delete SMS messages from Android's inbox.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearAll()
                    showClearDialog = false
                }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
