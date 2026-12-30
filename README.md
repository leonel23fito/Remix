# SwitchInstaller

Aplicación Android escrita en Kotlin y Jetpack Compose que replica el flujo oficial basado en `PackageInstaller` para instalar APK individuales, splits APK y paquetes `.apks` / `.xapk` / `.zip`, con inspección previa, monitor de registros en tiempo real, historial local con Room, visor del código fuente Kotlin y soporte oficial de **Device Owner (DPC / Android Enterprise)**.

## Cómo generar la APK en GitHub Actions

El repositorio incluye el flujo automático [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) (**Generar APK SwitchInstaller**).

1. Sube este proyecto a GitHub (con el botón de GitHub en AI Studio).
2. El workflow se ejecuta automáticamente en cada `push` a **cualquier rama** (y también manualmente desde **Actions → Generar APK SwitchInstaller → Run workflow**).
3. Al finalizar, descarga **`SwitchInstaller-debug.apk`** directamente desde **Releases → Latest** (o como artefacto **`SwitchInstaller-APK`** dentro de **Actions**).

### APK Release firmada (opcional)

Para generar también **`SwitchInstaller-release-apk`**, configura estos secretos en **Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64`: tu keystore `.jks` (alias `upload`) codificado en base64.
- `STORE_PASSWORD`: contraseña del keystore.
- `KEY_PASSWORD`: contraseña de la llave.

Luego ejecuta **Run workflow** manualmente o crea un tag `v1.0.0`.

## Compilar en local

```bash
chmod +x gradlew
./gradlew :app:assembleDebug
```

La APK queda en `app/build/outputs/apk/debug/app-debug.apk`.
