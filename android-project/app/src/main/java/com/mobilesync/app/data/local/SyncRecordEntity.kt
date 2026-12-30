package com.mobilesync.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mobilesync.app.data.model.SyncDirection
import com.mobilesync.app.data.model.SyncStatus

@Entity(
    tableName = "sync_records",
    indices = [
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["status"]),
        Index(value = ["timestamp"])
    ]
)
data class SyncRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dedupKey: String,
    val direction: SyncDirection,
    val peerNumber: String,
    val contactName: String,
    val simLabel: String,
    val sourceSubId: Int,
    val sendSubId: Int,
    val receiverNumber: String,
    val originalBody: String,
    val formattedBody: String,
    val status: SyncStatus,
    val totalParts: Int = 1,
    val sentParts: Int = 0,
    val deliveredParts: Int = 0,
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
