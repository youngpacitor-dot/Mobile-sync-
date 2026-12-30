package com.mobilesync.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mobilesync.app.data.model.SyncCounts
import com.mobilesync.app.data.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(record: SyncRecordEntity): Long

    @Query("SELECT * FROM sync_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SyncRecordEntity?

    @Query("SELECT * FROM sync_records ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SyncRecordEntity>>

    @Query("SELECT * FROM sync_records ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SyncRecordEntity>>

    @Query(
        """
        SELECT 
            COUNT(*) AS total,
            COALESCE(SUM(CASE WHEN status IN ('SENT', 'DELIVERED') THEN 1 ELSE 0 END), 0) AS successful,
            COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed,
            COALESCE(SUM(CASE WHEN status IN ('PENDING', 'SENDING') THEN 1 ELSE 0 END), 0) AS pending
        FROM sync_records
        """
    )
    fun observeCounts(): Flow<SyncCounts>

    @Query(
        """
        SELECT * FROM sync_records
        WHERE status = 'PENDING' AND retryCount < :maxRetries
        ORDER BY timestamp ASC
        """
    )
    suspend fun getPendingRecords(maxRetries: Int): List<SyncRecordEntity>

    @Query(
        """
        UPDATE sync_records
        SET status = :status,
            sendSubId = :sendSubId,
            totalParts = :totalParts,
            sentParts = 0,
            deliveredParts = 0,
            errorMessage = NULL,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun markSending(
        id: Long,
        status: SyncStatus,
        sendSubId: Int,
        totalParts: Int,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE sync_records
        SET status = :status,
            errorMessage = :errorMessage,
            retryCount = retryCount + :incrementRetry,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: SyncStatus,
        errorMessage: String?,
        incrementRetry: Int,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE sync_records
        SET sentParts = :sentParts,
            status = :status,
            errorMessage = :errorMessage,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateSentProgress(
        id: Long,
        sentParts: Int,
        status: SyncStatus,
        errorMessage: String?,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE sync_records
        SET deliveredParts = :deliveredParts,
            status = :status,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateDeliveredProgress(
        id: Long,
        deliveredParts: Int,
        status: SyncStatus,
        updatedAt: Long
    )

    @Query("DELETE FROM sync_records")
    suspend fun clearAll()

    @Query("DELETE FROM sync_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}
