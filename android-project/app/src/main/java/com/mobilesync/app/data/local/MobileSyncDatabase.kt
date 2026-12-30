package com.mobilesync.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [SyncRecordEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(SyncConverters::class)
abstract class MobileSyncDatabase : RoomDatabase() {

    abstract fun syncDao(): SyncDao

    companion object {
        private const val DATABASE_NAME = "mobile_sync_local.db"

        @Volatile
        private var instance: MobileSyncDatabase? = null

        fun getInstance(context: Context): MobileSyncDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MobileSyncDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
