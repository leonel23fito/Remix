package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "install_records")
data class InstallRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Int,
    val appLabel: String,
    val packageName: String,
    val versionLabel: String,
    val entryCount: Int,
    val totalBytes: Long,
    val statusCode: Int,
    val statusName: String,
    val statusMessage: String,
    val success: Boolean,
    val timestampMs: Long,
)
