package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface InstallLogDao {
    @Query("SELECT * FROM install_records ORDER BY timestampMs DESC LIMIT 100")
    fun observeRecords(): Flow<List<InstallRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: InstallRecordEntity)

    @Query("DELETE FROM install_records")
    suspend fun clearAll()
}
