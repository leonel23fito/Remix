package com.example.installer

import android.content.pm.PackageInstaller
import android.graphics.Bitmap
import android.net.Uri

enum class ApkSourceType {
    SINGLE_APK,
    SPLIT_APKS,
    ARCHIVE_BUNDLE,
}

enum class InstallStage(val stepIndex: Int) {
    IDLE(0),
    CREATE_SESSION(1),
    VERIFY_PACKAGE(2),
    STREAM_AND_FSYNC(3),
    COMMIT(4),
    AWAITING_USER(4),
    RESULT_SUCCESS(5),
    RESULT_FAILURE(5),
}

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    SESSION("SESSION"),
    FSYNC("FSYNC"),
    CALLBACK("CALLBACK"),
    RECEIVER("RECEIVER"),
    WARN("WARN"),
    ERROR("ERROR"),
}

data class ApkEntry(
    val name: String,
    val sizeBytes: Long,
    val isBaseApk: Boolean,
    val uri: Uri? = null,
    val zipEntryName: String? = null,
    val abiTag: String? = null,
    val sha256: String? = null,
)

data class InspectedPackage(
    val sourceType: ApkSourceType,
    val archiveUri: Uri? = null,
    val displayLabel: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val totalSizeBytes: Long,
    val entries: List<ApkEntry>,
    val signatureSha256: String,
    val archiveSha256: String,
    val iconBitmap: Bitmap? = null,
    val installedVersionName: String? = null,
    val installedVersionCode: Long? = null,
    val abiCompatible: Boolean = true,
    val detectedAbis: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val isUpgrade: Boolean
        get() = installedVersionCode != null && versionCode >= installedVersionCode

    val isDowngrade: Boolean
        get() = installedVersionCode != null && versionCode < installedVersionCode
}

data class SessionOptions(
    val installMode: Int = PackageInstaller.SessionParams.MODE_FULL_INSTALL,
    val useRestoreReason: Boolean = true,
    val useLocalFileSource: Boolean = true,
    val requestNoUserAction: Boolean = true,
    val dontKillApp: Boolean = false,
    val requestUpdateOwnership: Boolean = true,
)

data class InstallLogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val message: String,
)

data class ActiveSystemSession(
    val sessionId: Int,
    val appPackageName: String?,
    val appLabel: CharSequence?,
    val progress: Float,
    val isActive: Boolean,
    val isSealed: Boolean,
    val mode: Int,
)

sealed class InstallOutcome {
    data class Success(
        val sessionId: Int,
        val packageName: String,
        val statusMessage: String,
        val durationMs: Long,
    ) : InstallOutcome()

    data class PendingUserAction(
        val sessionId: Int,
        val packageName: String,
        val statusMessage: String,
    ) : InstallOutcome()

    data class Failure(
        val sessionId: Int,
        val statusCode: Int,
        val statusName: String,
        val statusMessage: String,
    ) : InstallOutcome()
}

data class ReceiverResultEvent(
    val sessionId: Int,
    val statusCode: Int,
    val statusName: String,
    val statusMessage: String,
    val packageName: String?,
    val launchedUserAction: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class StreamingProgress(
    val currentEntryName: String = "",
    val currentEntryIndex: Int = 0,
    val totalEntries: Int = 0,
    val bytesWritten: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbps: Float = 0f,
    val systemProgress: Float = 0f,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else systemProgress
}
