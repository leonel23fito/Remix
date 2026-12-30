package com.example.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Replica el BroadcastReceiver que Smart Switch usa al invocar session.commit(...).
 * Recibe los códigos STATUS_* reales del servicio PackageInstaller del sistema Android.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        val statusName = mapStatusName(status)

        InstallerEventBus.emitLog(
            level = when (status) {
                PackageInstaller.STATUS_SUCCESS -> LogLevel.RECEIVER
                PackageInstaller.STATUS_PENDING_USER_ACTION -> LogLevel.WARN
                else -> LogLevel.ERROR
            },
            message = "onReceive(sessionId=$sessionId, status=$statusName, pkg=${packageName ?: "-"}, msg=${rawMessage ?: "OK"})",
        )

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmIntent = extractConfirmIntent(intent)
            if (confirmIntent != null) {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                InstallerEventBus.emitLog(
                    level = LogLevel.SESSION,
                    message = "STATUS_PENDING_USER_ACTION -> lanzando Intent de confirmación del sistema",
                )
                InstallerEventBus.emitResult(
                    ReceiverResultEvent(
                        sessionId = sessionId,
                        statusCode = status,
                        statusName = statusName,
                        statusMessage = rawMessage ?: "Esperando confirmación del usuario en el diálogo del sistema.",
                        packageName = packageName,
                        launchedUserAction = true,
                    ),
                )
                InstallerEventBus.emitConfirmIntent(confirmIntent)
                return
            }
        }

        InstallerEventBus.emitResult(
            ReceiverResultEvent(
                sessionId = sessionId,
                statusCode = status,
                statusName = statusName,
                statusMessage = buildReadableMessage(status, rawMessage),
                packageName = packageName,
                launchedUserAction = false,
            ),
        )
    }

    private fun extractConfirmIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    companion object {
        fun mapStatusName(status: Int): String = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "STATUS_PENDING_USER_ACTION"
            PackageInstaller.STATUS_SUCCESS -> "STATUS_SUCCESS"
            PackageInstaller.STATUS_FAILURE -> "STATUS_FAILURE"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "STATUS_FAILURE_ABORTED"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "STATUS_FAILURE_BLOCKED"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "STATUS_FAILURE_CONFLICT"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "STATUS_FAILURE_INCOMPATIBLE"
            PackageInstaller.STATUS_FAILURE_INVALID -> "STATUS_FAILURE_INVALID"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "STATUS_FAILURE_STORAGE"
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> "STATUS_FAILURE_TIMEOUT"
            else -> "STATUS_UNKNOWN($status)"
        }

        private fun buildReadableMessage(status: Int, rawMessage: String?): String {
            if (!rawMessage.isNullOrBlank()) return rawMessage
            return when (status) {
                PackageInstaller.STATUS_SUCCESS -> "Paquete instalado correctamente por PackageInstaller."
                PackageInstaller.STATUS_FAILURE_ABORTED -> "La instalación fue cancelada por el usuario o abandonada."
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "El sistema o Play Protect bloqueó la instalación."
                PackageInstaller.STATUS_FAILURE_CONFLICT -> "Conflicto de firma o versión con la app ya instalada."
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK incompatible con la ABI o versión de Android del dispositivo."
                PackageInstaller.STATUS_FAILURE_INVALID -> "El paquete APK o split está corrupto o incompleto."
                PackageInstaller.STATUS_FAILURE_STORAGE -> "No hay suficiente espacio de almacenamiento disponible."
                PackageInstaller.STATUS_FAILURE_TIMEOUT -> "La sesión expiró antes de completarse."
                else -> "Error general devuelto por PackageInstaller."
            }
        }
    }
}
