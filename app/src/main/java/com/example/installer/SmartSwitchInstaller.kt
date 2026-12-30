package com.example.installer

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Réplica limpia y funcional del motor de instalación de aplicaciones usado por Smart Switch.
 *
 * Smart Switch invoca la API oficial android.content.pm.PackageInstaller con sesiones:
 *  1) SessionParams(MODE_FULL_INSTALL / MODE_INHERIT_EXISTING) + metadatos + INSTALL_REASON_DEVICE_RESTORE
 *  2) packageInstaller.createSession(params) + openSession(sessionId)
 *  3) Streaming por buffer de 64 KB a session.openWrite(nombre, 0, sizeBytes) + session.fsync(out)
 *  4) session.commit(pendingIntent.intentSender) hacia BroadcastReceiver
 */
class SmartSwitchInstaller(private val context: Context) {

    private val packageInstaller: PackageInstaller = context.packageManager.packageInstaller
    private val devicePolicyManager: DevicePolicyManager? =
        context.getSystemService(DevicePolicyManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeCallback: PackageInstaller.SessionCallback? = null

    fun isDeviceOwner(): Boolean {
        return runCatching {
            devicePolicyManager?.isDeviceOwnerApp(context.packageName) == true
        }.getOrDefault(false)
    }

    fun isDeviceAdmin(): Boolean {
        return runCatching {
            val admin = SwitchDeviceAdminReceiver.componentName(context)
            devicePolicyManager?.isAdminActive(admin) == true
        }.getOrDefault(false)
    }

    fun deviceOwnerProvisionCommand(): String {
        val pkg = context.packageName
        val receiver = SwitchDeviceAdminReceiver::class.java.name
        return "adb shell dpm set-device-owner $pkg/$receiver"
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun getMyActiveSessions(): List<ActiveSystemSession> {
        return runCatching {
            packageInstaller.mySessions.map { info ->
                ActiveSystemSession(
                    sessionId = info.sessionId,
                    appPackageName = info.appPackageName,
                    appLabel = info.appLabel,
                    progress = info.progress,
                    isActive = info.isActive,
                    isSealed = info.isSealed,
                    mode = info.mode,
                )
            }
        }.getOrElse { error ->
            InstallerEventBus.emitLog(LogLevel.WARN, "No se pudieron listar sesiones: ${error.message}")
            emptyList()
        }
    }

    fun abandonSession(sessionId: Int) {
        runCatching {
            packageInstaller.abandonSession(sessionId)
            InstallerEventBus.emitLog(LogLevel.SESSION, "packageInstaller.abandonSession($sessionId) ejecutado")
        }.onFailure { error ->
            InstallerEventBus.emitLog(LogLevel.ERROR, "Error abandonando sesión $sessionId: ${error.message}")
        }
    }

    fun unregisterCallback() {
        activeCallback?.let { cb ->
            runCatching { packageInstaller.unregisterSessionCallback(cb) }
        }
        activeCallback = null
    }

    suspend fun installPackage(
        pkg: InspectedPackage,
        options: SessionOptions,
        onStageChanged: (InstallStage) -> Unit,
        onSessionCreated: (Int) -> Unit,
        onProgress: (StreamingProgress) -> Unit,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val deviceOwner = isDeviceOwner()
        if (!deviceOwner && !canRequestPackageInstalls()) {
            val msg = "Permiso REQUEST_INSTALL_PACKAGES no habilitado y la app no es Device Owner."
            InstallerEventBus.emitLog(LogLevel.ERROR, msg)
            return@withContext Result.failure(SecurityException(msg))
        }

        if (deviceOwner) {
            InstallerEventBus.emitLog(
                LogLevel.SESSION,
                "Modo Device Owner activo (isDeviceOwnerApp=true): PackageInstaller instalará sin diálogo de confirmación",
            )
        }

        var sessionId = -1
        var session: PackageInstaller.Session? = null

        try {
            onStageChanged(InstallStage.CREATE_SESSION)
            val params = buildSessionParams(pkg, options)
            sessionId = packageInstaller.createSession(params)
            onSessionCreated(sessionId)
            InstallerEventBus.emitLog(
                LogLevel.SESSION,
                "createSession() -> sessionId=$sessionId (mode=${modeName(options.installMode)}, size=${pkg.totalSizeBytes} B)",
            )

            registerSessionCallback(sessionId) { progress ->
                onProgress(
                    StreamingProgress(
                        systemProgress = progress,
                        totalBytes = pkg.totalSizeBytes,
                    ),
                )
            }

            session = packageInstaller.openSession(sessionId)
            InstallerEventBus.emitLog(LogLevel.SESSION, "openSession($sessionId) listo para streaming")

            onStageChanged(InstallStage.STREAM_AND_FSYNC)
            streamEntriesIntoSession(
                session = session,
                pkg = pkg,
                onProgress = onProgress,
            )

            onStageChanged(InstallStage.COMMIT)
            val commitIntent = Intent(context, InstallResultReceiver::class.java).apply {
                action = ACTION_INSTALL_COMMIT
                putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, pkg.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, commitIntent, flags)

            InstallerEventBus.emitLog(
                LogLevel.SESSION,
                "session.commit(intentSender) invocado para ${pkg.packageName} (${pkg.entries.size} entrada(s))",
            )
            session.commit(pendingIntent.intentSender)
            session.close()
            session = null

            Result.success(sessionId)
        } catch (t: Throwable) {
            InstallerEventBus.emitLog(
                LogLevel.ERROR,
                "Fallo en pipeline PackageInstaller (sessionId=$sessionId): ${t.javaClass.simpleName}: ${t.message}",
            )
            runCatching { session?.close() }
            if (sessionId != -1) {
                runCatching { packageInstaller.abandonSession(sessionId) }
                InstallerEventBus.emitLog(LogLevel.SESSION, "Sesión $sessionId abandonada tras error")
            }
            unregisterCallback()
            Result.failure(t)
        }
    }

    private fun buildSessionParams(
        pkg: InspectedPackage,
        options: SessionOptions,
    ): PackageInstaller.SessionParams {
        val params = PackageInstaller.SessionParams(options.installMode).apply {
            setAppPackageName(pkg.packageName)
            setAppLabel(pkg.displayLabel)
            pkg.iconBitmap?.let { setAppIcon(it) }
            if (pkg.totalSizeBytes > 0L) {
                setSize(pkg.totalSizeBytes)
            }
        }

        if (options.useRestoreReason && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            params.setInstallReason(PackageManager.INSTALL_REASON_DEVICE_RESTORE)
            InstallerEventBus.emitLog(LogLevel.SESSION, "params.setInstallReason(INSTALL_REASON_DEVICE_RESTORE)")
        }

        if (options.useLocalFileSource && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
            InstallerEventBus.emitLog(LogLevel.SESSION, "params.setPackageSource(PACKAGE_SOURCE_LOCAL_FILE)")
        }

        if (options.requestNoUserAction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            InstallerEventBus.emitLog(
                LogLevel.WARN,
                "params.setRequireUserAction(USER_ACTION_NOT_REQUIRED) — Android solo omite el prompt para apps privilegiadas o updates propios",
            )
        }

        if (options.dontKillApp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.setDontKillApp(true)
            InstallerEventBus.emitLog(LogLevel.SESSION, "params.setDontKillApp(true)")
        }

        if (options.requestUpdateOwnership && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            params.setRequestUpdateOwnership(true)
            InstallerEventBus.emitLog(LogLevel.SESSION, "params.setRequestUpdateOwnership(true)")
        }

        return params
    }

    private fun registerSessionCallback(
        targetSessionId: Int,
        onSystemProgress: (Float) -> Unit,
    ) {
        unregisterCallback()
        val callback = object : PackageInstaller.SessionCallback() {
            override fun onCreated(sessionId: Int) {
                if (sessionId == targetSessionId) {
                    InstallerEventBus.emitLog(LogLevel.CALLBACK, "onCreated(sessionId=$sessionId)")
                }
            }

            override fun onBadgingChanged(sessionId: Int) {
                if (sessionId == targetSessionId) {
                    InstallerEventBus.emitLog(LogLevel.CALLBACK, "onBadgingChanged(sessionId=$sessionId)")
                }
            }

            override fun onActiveChanged(sessionId: Int, active: Boolean) {
                if (sessionId == targetSessionId) {
                    InstallerEventBus.emitLog(LogLevel.CALLBACK, "onActiveChanged(sessionId=$sessionId, active=$active)")
                }
            }

            override fun onProgressChanged(sessionId: Int, progress: Float) {
                if (sessionId == targetSessionId) {
                    val pct = (progress * 100f).toInt()
                    InstallerEventBus.emitLog(LogLevel.CALLBACK, "onProgressChanged(sessionId=$sessionId, progress=$pct%)")
                    onSystemProgress(progress)
                }
            }

            override fun onFinished(sessionId: Int, success: Boolean) {
                if (sessionId == targetSessionId) {
                    InstallerEventBus.emitLog(
                        if (success) LogLevel.CALLBACK else LogLevel.ERROR,
                        "onFinished(sessionId=$sessionId, success=$success)",
                    )
                    unregisterCallback()
                }
            }
        }
        activeCallback = callback
        packageInstaller.registerSessionCallback(callback, mainHandler)
    }

    private fun streamEntriesIntoSession(
        session: PackageInstaller.Session,
        pkg: InspectedPackage,
        onProgress: (StreamingProgress) -> Unit,
    ) {
        val totalEntries = pkg.entries.size
        val totalBytes = pkg.totalSizeBytes.coerceAtLeast(1L)
        var cumulativeWritten = 0L
        val startNanos = System.nanoTime()
        val buffer = ByteArray(STREAM_BUFFER_SIZE)

        if (pkg.sourceType == ApkSourceType.ARCHIVE_BUNDLE && pkg.archiveUri != null) {
            val wantedNames = pkg.entries.associateBy { it.zipEntryName }
            var index = 0
            context.contentResolver.openInputStream(pkg.archiveUri)?.use { raw ->
                ZipInputStream(raw.buffered(STREAM_BUFFER_SIZE)).use { zis ->
                    while (true) {
                        val zipEntry = zis.nextEntry ?: break
                        val apkMeta = wantedNames[zipEntry.name]
                        if (apkMeta == null || zipEntry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        index++
                        val safeName = sanitizeSplitName(apkMeta.name, index)
                        val declaredSize = if (apkMeta.sizeBytes > 0L) apkMeta.sizeBytes else -1L
                        cumulativeWritten = writeStreamWithFsync(
                            session = session,
                            splitName = safeName,
                            declaredSize = declaredSize,
                            sourceStream = zis,
                            buffer = buffer,
                            entryIndex = index,
                            totalEntries = totalEntries,
                            initialBytes = cumulativeWritten,
                            totalBytes = totalBytes,
                            startNanos = startNanos,
                            onProgress = onProgress,
                        )
                        zis.closeEntry()
                    }
                }
            } ?: error("No se pudo abrir el archivo bundle desde ContentResolver.")
        } else {
            pkg.entries.forEachIndexed { idx, entry ->
                val uri = entry.uri ?: error("URI nula para la entrada ${entry.name}")
                val safeName = sanitizeSplitName(entry.name, idx + 1)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    cumulativeWritten = writeStreamWithFsync(
                        session = session,
                        splitName = safeName,
                        declaredSize = if (entry.sizeBytes > 0L) entry.sizeBytes else -1L,
                        sourceStream = input.buffered(STREAM_BUFFER_SIZE),
                        buffer = buffer,
                        entryIndex = idx + 1,
                        totalEntries = totalEntries,
                        initialBytes = cumulativeWritten,
                        totalBytes = totalBytes,
                        startNanos = startNanos,
                        onProgress = onProgress,
                    )
                } ?: error("No se pudo leer ${entry.name}")
            }
        }
    }

    private fun writeStreamWithFsync(
        session: PackageInstaller.Session,
        splitName: String,
        declaredSize: Long,
        sourceStream: InputStream,
        buffer: ByteArray,
        entryIndex: Int,
        totalEntries: Int,
        initialBytes: Long,
        totalBytes: Long,
        startNanos: Long,
        onProgress: (StreamingProgress) -> Unit,
    ): Long {
        var writtenTotal = initialBytes
        var writtenThisEntry = 0L
        var lastReportMs = 0L

        InstallerEventBus.emitLog(
            LogLevel.SESSION,
            "openWrite(\"$splitName\", 0, $declaredSize) [$entryIndex/$totalEntries]",
        )

        session.openWrite(splitName, 0, declaredSize).use { out ->
            while (true) {
                val read = sourceStream.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
                writtenThisEntry += read
                writtenTotal += read

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastReportMs >= 60L) {
                    lastReportMs = nowMs
                    val elapsedSec = ((System.nanoTime() - startNanos) / 1_000_000_000.0).coerceAtLeast(0.01)
                    val mbps = (writtenTotal / (1024.0 * 1024.0) / elapsedSec).toFloat()
                    val fraction = (writtenTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                    runCatching { session.setStagingProgress(fraction) }
                    onProgress(
                        StreamingProgress(
                            currentEntryName = splitName,
                            currentEntryIndex = entryIndex,
                            totalEntries = totalEntries,
                            bytesWritten = writtenTotal,
                            totalBytes = totalBytes,
                            speedMbps = mbps,
                            systemProgress = fraction,
                        ),
                    )
                }
            }
            session.fsync(out)
        }

        val elapsedSec = ((System.nanoTime() - startNanos) / 1_000_000_000.0).coerceAtLeast(0.01)
        val mbps = (writtenTotal / (1024.0 * 1024.0) / elapsedSec).toFloat()
        InstallerEventBus.emitLog(
            LogLevel.FSYNC,
            "fsync(\"$splitName\") OK — $writtenThisEntry bytes (total ${writtenTotal} B, %.1f MB/s)".format(mbps),
        )
        onProgress(
            StreamingProgress(
                currentEntryName = splitName,
                currentEntryIndex = entryIndex,
                totalEntries = totalEntries,
                bytesWritten = writtenTotal,
                totalBytes = totalBytes,
                speedMbps = mbps,
                systemProgress = (writtenTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f),
            ),
        )
        return writtenTotal
    }

    private fun sanitizeSplitName(rawName: String, fallbackIndex: Int): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val withExt = if (base.endsWith(".apk", ignoreCase = true)) base else "split_$fallbackIndex.apk"
        return withExt.ifBlank { "split_$fallbackIndex.apk" }
    }

    companion object {
        const val ACTION_INSTALL_COMMIT = "com.example.installer.ACTION_INSTALL_COMMIT"
        private const val STREAM_BUFFER_SIZE = 64 * 1024 // 64 KB buffer

        fun modeName(mode: Int): String = when (mode) {
            PackageInstaller.SessionParams.MODE_FULL_INSTALL -> "MODE_FULL_INSTALL"
            PackageInstaller.SessionParams.MODE_INHERIT_EXISTING -> "MODE_INHERIT_EXISTING"
            else -> "MODE_$mode"
        }
    }
}
