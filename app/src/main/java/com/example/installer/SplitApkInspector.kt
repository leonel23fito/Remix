package com.example.installer

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Inspecciona APK simples, múltiples split APKs o paquetes comprimidos (.apks/.xapk/.zip)
 * antes de abrir la sesión de PackageInstaller, replicando la fase de validación de Smart Switch.
 */
class SplitApkInspector(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun inspectApkUris(uris: List<Uri>): Result<InspectedPackage> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No se seleccionó ningún archivo APK."))
        }

        val cacheDir = File(context.cacheDir, "preflight").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val entries = mutableListOf<ApkEntry>()
            val hashList = mutableListOf<String>()
            var baseTempFile: File? = null
            var totalBytes = 0L

            uris.forEachIndexed { idx, uri ->
                val rawName = queryDisplayName(uri) ?: "part_${idx + 1}.apk"
                val isBaseHint = rawName.equals("base.apk", ignoreCase = true) || uris.size == 1
                val tempFile = File(cacheDir, sanitizeFileName(rawName, idx))

                val (copiedBytes, sha256) = copyAndHash(uri, tempFile)
                totalBytes += copiedBytes
                hashList.add(sha256)

                val looksLikeBase = isBaseHint || (baseTempFile == null && !rawName.startsWith("split_", true))
                val abiTag = extractAbiTag(rawName)
                entries.add(
                    ApkEntry(
                        name = rawName,
                        sizeBytes = copiedBytes,
                        isBaseApk = looksLikeBase,
                        uri = uri,
                        abiTag = abiTag,
                        sha256 = sha256.take(16),
                    ),
                )
                if (looksLikeBase && baseTempFile == null) {
                    baseTempFile = tempFile
                }
            }

            // Si ninguno fue marcado como base, usa el archivo más grande como candidato base.apk
            val candidateBase = baseTempFile ?: cacheDir.listFiles()?.maxByOrNull { it.length() }
                ?: return@withContext Result.failure(IllegalStateException("No se pudo extraer ningún APK válido."))

            val sourceType = if (entries.size > 1) ApkSourceType.SPLIT_APKS else ApkSourceType.SINGLE_APK
            val parsed = parsePackageArchive(
                baseApkFile = candidateBase,
                entries = entries.sortedByDescending { it.isBaseApk },
                sourceType = sourceType,
                archiveUri = null,
                totalBytes = totalBytes,
                overallSha256 = sha256OfText(hashList.joinToString(":")),
            )

            InstallerEventBus.emitLog(
                LogLevel.INFO,
                "Inspección OK: ${parsed.packageName} v${parsed.versionName} (${entries.size} APK, ${formatBytes(totalBytes)})",
            )
            Result.success(parsed)
        } catch (t: Throwable) {
            InstallerEventBus.emitLog(LogLevel.ERROR, "Error inspeccionando APK: ${t.message}")
            Result.failure(t)
        } finally {
            cacheDir.deleteRecursively()
        }
    }

    suspend fun inspectArchiveBundle(bundleUri: Uri): Result<InspectedPackage> = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "preflight_bundle").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val entries = mutableListOf<ApkEntry>()
            val hashList = mutableListOf<String>()
            var baseTempFile: File? = null
            var largestTempFile: File? = null
            var totalBytes = 0L
            var apkCount = 0

            context.contentResolver.openInputStream(bundleUri)?.use { rawStream ->
                ZipInputStream(rawStream.buffered(64 * 1024)).use { zis ->
                    while (true) {
                        val zipEntry = zis.nextEntry ?: break
                        val entryName = zipEntry.name
                        if (!zipEntry.isDirectory && entryName.endsWith(".apk", ignoreCase = true)) {
                            apkCount++
                            val cleanName = entryName.substringAfterLast('/').substringAfterLast('\\')
                            val tempFile = File(cacheDir, sanitizeFileName(cleanName, apkCount))
                            val digest = MessageDigest.getInstance("SHA-256")
                            var written = 0L

                            FileOutputStream(tempFile).use { fos ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    fos.write(buf, 0, r)
                                    digest.update(buf, 0, r)
                                    written += r
                                }
                            }

                            val sha = digest.digest().toHex()
                            hashList.add(sha)
                            totalBytes += written

                            val isBase = cleanName.equals("base.apk", ignoreCase = true)
                            if (isBase && baseTempFile == null) {
                                baseTempFile = tempFile
                            }
                            if (largestTempFile == null || tempFile.length() > largestTempFile!!.length()) {
                                largestTempFile = tempFile
                            }

                            entries.add(
                                ApkEntry(
                                    name = cleanName,
                                    sizeBytes = written,
                                    isBaseApk = isBase,
                                    uri = null,
                                    zipEntryName = entryName,
                                    abiTag = extractAbiTag(cleanName),
                                    sha256 = sha.take(16),
                                ),
                            )
                        }
                        zis.closeEntry()
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el paquete comprimido."))

            if (entries.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("El archivo seleccionado no contiene ningún archivo .apk en su interior."),
                )
            }

            // Si no había base.apk explícito, marca el más grande que logre parsearse
            val chosenBase = baseTempFile ?: findParseableBase(cacheDir, largestTempFile)
                ?: return@withContext Result.failure(IllegalStateException("No se encontró un APK base legible dentro del archivo."))

            val normalizedEntries = entries.map { entry ->
                if (!entries.any { it.isBaseApk } && entry.name.equals(chosenBase.name, ignoreCase = true)) {
                    entry.copy(isBaseApk = true)
                } else {
                    entry
                }
            }.sortedByDescending { it.isBaseApk }

            val parsed = parsePackageArchive(
                baseApkFile = chosenBase,
                entries = normalizedEntries,
                sourceType = ApkSourceType.ARCHIVE_BUNDLE,
                archiveUri = bundleUri,
                totalBytes = totalBytes,
                overallSha256 = sha256OfText(hashList.joinToString(":")),
            )

            InstallerEventBus.emitLog(
                LogLevel.INFO,
                "Bundle OK: ${parsed.packageName} v${parsed.versionName} (${entries.size} splits, ${formatBytes(totalBytes)})",
            )
            Result.success(parsed)
        } catch (t: Throwable) {
            InstallerEventBus.emitLog(LogLevel.ERROR, "Error inspeccionando bundle: ${t.message}")
            Result.failure(t)
        } finally {
            cacheDir.deleteRecursively()
        }
    }

    private fun findParseableBase(cacheDir: File, fallback: File?): File? {
        val sorted = cacheDir.listFiles()?.sortedByDescending { it.length() }.orEmpty()
        for (file in sorted) {
            if (getArchiveInfoCompat(file.absolutePath) != null) return file
        }
        return fallback
    }

    private fun parsePackageArchive(
        baseApkFile: File,
        entries: List<ApkEntry>,
        sourceType: ApkSourceType,
        archiveUri: Uri?,
        totalBytes: Long,
        overallSha256: String,
    ): InspectedPackage {
        val info = getArchiveInfoCompat(baseApkFile.absolutePath)
            ?: error("PackageManager.getPackageArchiveInfo() devolvió null para ${baseApkFile.name}. Verifica que el APK base sea válido.")

        val appInfo = info.applicationInfo?.apply {
            sourceDir = baseApkFile.absolutePath
            publicSourceDir = baseApkFile.absolutePath
        }

        val label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?: info.packageName
        val iconBitmap = appInfo?.let { runCatching { drawableToBitmap(pm.getApplicationIcon(it)) }.getOrNull() }
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        val minSdk = appInfo?.minSdkVersion ?: Build.VERSION_CODES.M
        val targetSdk = appInfo?.targetSdkVersion ?: Build.VERSION.SDK_INT
        val sigHash = extractSignatureSha256(info)

        val warnings = mutableListOf<String>()
        if (minSdk > Build.VERSION.SDK_INT) {
            warnings.add("Requiere Android API $minSdk (este dispositivo tiene API ${Build.VERSION.SDK_INT}).")
        }

        val detectedAbis = entries.mapNotNull { it.abiTag }.distinct()
        val deviceAbis = Build.SUPPORTED_ABIS.toList()
        val abiCompatible = detectedAbis.isEmpty() || detectedAbis.any { abi ->
            deviceAbis.any { deviceAbi -> deviceAbi.equals(abi, ignoreCase = true) }
        }
        if (!abiCompatible) {
            warnings.add("ABI no coincidente: paquete=${detectedAbis.joinToString()}, dispositivo=${deviceAbis.firstOrNull()}.")
        }

        var installedVersionName: String? = null
        var installedVersionCode: Long? = null
        runCatching {
            val installed = getInstalledInfoCompat(info.packageName)
            installedVersionName = installed.versionName
            installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installed.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installed.versionCode.toLong()
            }
        }
        if (installedVersionCode != null && versionCode < installedVersionCode!!) {
            warnings.add("Degradación detectada (instalada: v$installedVersionName, archivo: v${info.versionName ?: "-"}). Android suele rechazar downgrades.")
        }

        return InspectedPackage(
            sourceType = sourceType,
            archiveUri = archiveUri,
            displayLabel = label,
            packageName = info.packageName,
            versionName = info.versionName ?: "1.0",
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            totalSizeBytes = totalBytes,
            entries = entries,
            signatureSha256 = sigHash,
            archiveSha256 = overallSha256,
            iconBitmap = iconBitmap,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            abiCompatible = abiCompatible,
            detectedAbis = detectedAbis,
            warnings = warnings,
        )
    }

    private fun getArchiveInfoCompat(path: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags))
        } else {
            @Suppress("DEPRECATION")
            val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, flag)
        }
    }

    private fun getInstalledInfoCompat(packageName: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }
    }

    private fun extractSignatureSha256(info: PackageInfo): String {
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            val sig = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo?.signingCertificateHistory?.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return "No disponible"

        return MessageDigest.getInstance("SHA-256").digest(certBytes).toHex().take(24).uppercase()
    }

    private fun copyAndHash(uri: Uri, target: File): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    total += read
                }
            }
        } ?: error("No se pudo abrir $uri")
        return total to digest.digest().toHex()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (col >= 0 && cursor.moveToFirst()) cursor.getString(col) else null
            }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 128
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 128
        val bitmap = Bitmap.createBitmap(width.coerceAtMost(256), height.coerceAtMost(256), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun extractAbiTag(fileName: String): String? {
        val lower = fileName.lowercase()
        return when {
            "arm64_v8a" in lower || "arm64-v8a" in lower -> "arm64-v8a"
            "armeabi_v7a" in lower || "armeabi-v7a" in lower -> "armeabi-v7a"
            "x86_64" in lower -> "x86_64"
            "x86" in lower -> "x86"
            else -> null
        }
    }

    private fun sanitizeFileName(name: String, idx: Int): String {
        val clean = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (clean.endsWith(".apk", true)) clean else "apk_$idx.apk"
    }

    private fun sha256OfText(text: String): String {
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHex().take(24).uppercase()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return "%.2f MB".format(mb)
            return "%.2f GB".format(mb / 1024.0)
        }
    }
}
