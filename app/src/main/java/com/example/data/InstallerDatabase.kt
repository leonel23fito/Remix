package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [InstallRecordEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class InstallerDatabase : RoomDatabase() {
    abstract fun installLogDao(): InstallLogDao

    companion object {
        @Volatile
        private var INSTANCE: InstallerDatabase? = null

        fun getInstance(context: Context): InstallerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InstallerDatabase::class.java,
                    "switch_installer.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
