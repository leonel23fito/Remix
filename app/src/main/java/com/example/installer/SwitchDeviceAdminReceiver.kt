package com.example.installer

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Receptor oficial DeviceAdminReceiver para modo Device Owner (DPC / Android Enterprise).
 *
 * Nota: Cuando esta app se aprovisiona legítimamente como Device Owner en un dispositivo
 * administrado (por ejemplo, en desarrollo sin cuentas vía
 * `adb shell dpm set-device-owner <paquete>/<componente>`), Android permite usar la API
 * estándar `context.packageManager.packageInstaller` sin diálogo de confirmación,
 * mostrando siempre una notificación del sistema al usuario.
 */
class SwitchDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        InstallerEventBus.emitLog(
            LogLevel.INFO,
            "SwitchDeviceAdminReceiver.onEnabled() — administrador de dispositivo habilitado",
        )
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        InstallerEventBus.emitLog(
            LogLevel.WARN,
            "SwitchDeviceAdminReceiver.onDisabled() — administrador de dispositivo deshabilitado",
        )
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        InstallerEventBus.emitLog(
            LogLevel.INFO,
            "Aprovisionamiento completado (Device Owner / perfil administrado)",
        )
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, SwitchDeviceAdminReceiver::class.java)
    }
}
