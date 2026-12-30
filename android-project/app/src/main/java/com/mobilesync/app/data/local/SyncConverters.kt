package com.mobilesync.app.data.local

import androidx.room.TypeConverter
import com.mobilesync.app.data.model.SyncDirection
import com.mobilesync.app.data.model.SyncStatus

class SyncConverters {
    @TypeConverter
    fun fromDirection(value: SyncDirection): String = value.name

    @TypeConverter
    fun toDirection(value: String): SyncDirection = SyncDirection.valueOf(value)

    @TypeConverter
    fun fromStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): SyncStatus = SyncStatus.valueOf(value)
}
