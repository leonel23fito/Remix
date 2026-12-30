package com.example.installer

data class SourceModule(
    val id: String,
    val fileName: String,
    val title: String,
    val description: String,
    val code: String,
)

data class PrivilegeComparisonRow(
    val capability: String,
    val smartSwitch: String,
    val normalApp: String,
    val supportedHere: Boolean,
)

object SourceCodeCatalog {

    val modules: List<SourceModule> = listOf(
        SourceModule(
            id = "engine",
            fileName = "SmartSwitchInstaller.kt",
            title = "Motor PackageInstaller",
            description = "Crea la sesión con INSTALL_REASON_DEVICE_RESTORE, copia APKs/splits con buffer de 64 KB, ejecuta fsync y envía session.commit().",
            code = """
val params = PackageInstaller.SessionParams(
    PackageInstaller.SessionParams.MODE_FULL_INSTALL
).apply {
    setAppPackageName(pkg.packageName)
    setAppLabel(pkg.displayLabel)
    pkg.iconBitmap?.let { setAppIcon(it) }
    setSize(pkg.totalSizeBytes)

    // API 26+: marca la sesión como restauración de dispositivo
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        setInstallReason(PackageManager.INSTALL_REASON_DEVICE_RESTORE)
    }
    // API 33+: origen archivo local
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        setPackageSource(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
    }
    // API 31+: silencioso SOLO en apps privilegiadas o updates propios
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setRequireUserAction(
            PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
        )
    }
    // API 34+: no cerrar en caliente / propiedad de updates
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        setDontKillApp(dontKill)
        setRequestUpdateOwnership(requestOwnership)
    }
}

val packageInstaller = context.packageManager.packageInstaller
val sessionId = packageInstaller.createSession(params)

packageInstaller.openSession(sessionId).use { session ->
    val buffer = ByteArray(64 * 1024)
    entries.forEach { entry ->
        session.openWrite(entry.name, 0, entry.sizeBytes).use { out ->
            openInput(entry).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
            // Fuerza persistencia en disco antes del commit
            session.fsync(out)
        }
    }

    val intent = Intent(context, InstallResultReceiver::class.java)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            PendingIntent.FLAG_MUTABLE else 0

    val pendingIntent = PendingIntent.getBroadcast(
        context, sessionId, intent, flags
    )
    session.commit(pendingIntent.intentSender)
}
            """.trimIndent(),
        ),
        SourceModule(
            id = "receiver",
            fileName = "InstallResultReceiver.kt",
            title = "BroadcastReceiver",
            description = "Recibe el resultado asíncrono del sistema Android (STATUS_PENDING_USER_ACTION, STATUS_SUCCESS o errores STATUS_FAILURE_*).",
            code = """
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(
            PackageInstaller.EXTRA_SESSION_ID, -1
        )
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(
            PackageInstaller.EXTRA_STATUS_MESSAGE
        )

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // App normal: Android exige mostrar su diálogo del sistema
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirmIntent != null) context.startActivity(confirmIntent)
            }
            PackageInstaller.STATUS_SUCCESS -> {
                // Instalación completada correctamente
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                // Firma o versión incompatible con app instalada
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                // ABI o minSdk no compatible con este equipo
            }
            else -> {
                // ABORTED / BLOCKED / INVALID / STORAGE / TIMEOUT
            }
        }
    }
}
            """.trimIndent(),
        ),
        SourceModule(
            id = "inspector",
            fileName = "SplitApkInspector.kt",
            title = "Validador de Splits",
            description = "Lee APK individuales o archivos .apks/.xapk/.zip, extrae metadatos reales, firma SHA-256 y valida compatibilidad ABI/SDK.",
            code = """
val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    pm.getPackageArchiveInfo(
        baseApkPath,
        PackageManager.PackageInfoFlags.of(
            PackageManager.GET_SIGNING_CERTIFICATES.toLong()
        )
    )
} else {
    @Suppress("DEPRECATION")
    pm.getPackageArchiveInfo(baseApkPath, PackageManager.GET_SIGNING_CERTIFICATES)
}

info?.applicationInfo?.apply {
    sourceDir = baseApkPath
    publicSourceDir = baseApkPath
}

val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    info.longVersionCode
} else {
    info.versionCode.toLong()
}

// Verifica compatibilidad con Build.SUPPORTED_ABIS y API actual
val compatibleAbi = detectedAbis.isEmpty() ||
    detectedAbis.any { abi -> Build.SUPPORTED_ABIS.contains(abi) }
val compatibleSdk = (info.applicationInfo?.minSdkVersion ?: 1) <= Build.VERSION.SDK_INT
            """.trimIndent(),
        ),
        SourceModule(
            id = "dpc",
            fileName = "SwitchDeviceAdminReceiver.kt",
            title = "Device Owner (DPC oficial)",
            description = "Vía oficial sin root para dispositivos administrados. Corrección clave: NO existe dpm.getPackageInstaller() ni se declara MANAGE_DEVICE_ADMINS; se usa context.packageManager.packageInstaller.",
            code = """
// AndroidManifest.xml (NO agregar MANAGE_DEVICE_ADMINS):
// <receiver
//     android:name=".installer.SwitchDeviceAdminReceiver"
//     android:exported="true"
//     android:permission="android.permission.BIND_DEVICE_ADMIN">
//     <meta-data
//         android:name="android.app.device_admin"
//         android:resource="@xml/device_admin" />
//     <intent-filter>
//         <action android:name="android.app.action.DEVICE_ADMIN_ENABLED" />
//     </intent-filter>
// </receiver>

class SwitchDeviceAdminReceiver : DeviceAdminReceiver()

fun isDeviceOwner(context: Context): Boolean {
    val dpm = context.getSystemService(DevicePolicyManager::class.java)
    return dpm?.isDeviceOwnerApp(context.packageName) == true
}

// Usa la MISMA API pública PackageInstaller:
// al ser Device Owner, commit() no envía STATUS_PENDING_USER_ACTION
// y el sistema publica una notificación informando al usuario.
val packageInstaller = context.packageManager.packageInstaller
// Provisioning de pruebas (dispositivo sin cuentas):
// adb shell dpm set-device-owner <paquete>/.installer.SwitchDeviceAdminReceiver
            """.trimIndent(),
        ),
        SourceModule(
            id = "manifest",
            fileName = "AndroidManifest.xml",
            title = "Permisos y Receiver",
            description = "Declaración mínima y legal para que PackageInstaller pueda iniciar sesiones desde una aplicación estándar.",
            code = """
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- Requerido para instalar APKs elegidos por el usuario -->
    <uses-permission
        android:name="android.permission.REQUEST_INSTALL_PACKAGES" />

    <application ...>
        <receiver
            android:name=".installer.InstallResultReceiver"
            android:exported="false" />
    </application>
</manifest>

<!-- Nota: Smart Switch además vive en /system/priv-app/ y usa:
     • android.permission.INSTALL_PACKAGES  (firma de plataforma OEM)
     • android.permission.DELETE_PACKAGES   (firma de plataforma OEM)
     • android.permission.GRANT_RUNTIME_PERMISSIONS -->
            """.trimIndent(),
        ),
    )

    val comparisonRows: List<PrivilegeComparisonRow> = listOf(
        PrivilegeComparisonRow(
            capability = "API PackageInstaller (SessionParams)",
            smartSwitch = "Sí (MODE_FULL_INSTALL)",
            normalApp = "Sí (idéntica API pública)",
            supportedHere = true,
        ),
        PrivilegeComparisonRow(
            capability = "Splits APK, .apks y .xapk con fsync",
            smartSwitch = "Sí (streaming directo)",
            normalApp = "Sí (streaming con ZipInputStream)",
            supportedHere = true,
        ),
        PrivilegeComparisonRow(
            capability = "INSTALL_REASON_DEVICE_RESTORE",
            smartSwitch = "Sí",
            normalApp = "Sí (API 26+)",
            supportedHere = true,
        ),
        PrivilegeComparisonRow(
            capability = "Instalación silenciosa sin diálogo",
            smartSwitch = "Sí (INSTALL_PACKAGES en priv-app)",
            normalApp = "Solo si es Device Owner (DPC administrado)",
            supportedHere = true,
        ),
        PrivilegeComparisonRow(
            capability = "Restaurar datos privados (/data/data)",
            smartSwitch = "Sí (sistema / backup manager OEM)",
            normalApp = "No (bloqueado por sandbox)",
            supportedHere = false,
        ),
        PrivilegeComparisonRow(
            capability = "Otorgar permisos en segundo plano",
            smartSwitch = "Sí (GRANT_RUNTIME_PERMISSIONS)",
            normalApp = "No (solo firma de plataforma)",
            supportedHere = false,
        ),
    )
}
