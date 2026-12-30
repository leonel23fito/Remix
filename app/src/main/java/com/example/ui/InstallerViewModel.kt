package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InstallRecordEntity
import com.example.data.InstallerDatabase
import com.example.installer.ActiveSystemSession
import com.example.installer.InspectedPackage
import com.example.installer.InstallLogEntry
import com.example.installer.InstallOutcome
import com.example.installer.InstallStage
import com.example.installer.InstallerEventBus
import com.example.installer.LogLevel
import com.example.installer.SessionOptions
import com.example.installer.SmartSwitchInstaller
import com.example.installer.SplitApkInspector
import com.example.installer.StreamingProgress
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InstallerUiState(
    val canInstallPackages: Boolean = false,
    val isDeviceOwner: Boolean = false,
    val isDeviceAdmin: Boolean = false,
    val provisionCommand: String = "",
    val isInspecting: Boolean = false,
    val isInstalling: Boolean = false,
    val selectedPackage: InspectedPackage? = null,
    val inspectionError: String? = null,
    val sessionOptions: SessionOptions = SessionOptions(),
    val stage: InstallStage = InstallStage.IDLE,
    val activeSessionId: Int? = null,
    val progress: StreamingProgress = StreamingProgress(),
    val lastOutcome: InstallOutcome? = null,
    val activeSystemSessions: List<ActiveSystemSession> = emptyList(),
    val deviceSdk: Int = Build.VERSION.SDK_INT,
    val deviceAbi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "universal",
)

class InstallerViewModel(application: Application) : AndroidViewModel(application) {

    private val installer = SmartSwitchInstaller(application)
    private val inspector = SplitApkInspector(application)
    private val dao = InstallerDatabase.getInstance(application).installLogDao()

    private val _uiState = MutableStateFlow(
        InstallerUiState(
            canInstallPackages = installer.canRequestPackageInstalls(),
            isDeviceOwner = installer.isDeviceOwner(),
            isDeviceAdmin = installer.isDeviceAdmin(),
            provisionCommand = installer.deviceOwnerProvisionCommand(),
        ),
    )
    val uiState: StateFlow<InstallerUiState> = _uiState.asStateFlow()

    val logs: StateFlow<List<InstallLogEntry>> = InstallerEventBus.logs

    val history: StateFlow<List<InstallRecordEntity>> = dao.observeRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingConfirmIntent: SharedFlow<Intent> = InstallerEventBus.pendingConfirmIntent

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var installStartTimeMs: Long = 0L

    init {
        InstallerEventBus.emitLog(
            LogLevel.INFO,
            "SwitchInstaller iniciado — API ${Build.VERSION.SDK_INT} (${Build.SUPPORTED_ABIS.joinToString()})",
        )
        refreshSystemState()
        observeReceiverResults()
    }

    private fun observeReceiverResults() {
        viewModelScope.launch {
            InstallerEventBus.results.collect { event ->
                val state = _uiState.value
                val pkg = state.selectedPackage
                val duration = if (installStartTimeMs > 0L) System.currentTimeMillis() - installStartTimeMs else 0L

                when (event.statusCode) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        _uiState.update {
                            it.copy(
                                stage = InstallStage.AWAITING_USER,
                                isInstalling = true,
                                lastOutcome = InstallOutcome.PendingUserAction(
                                    sessionId = event.sessionId,
                                    packageName = event.packageName ?: pkg?.packageName ?: "desconocido",
                                    statusMessage = event.statusMessage,
                                ),
                            )
                        }
                    }

                    PackageInstaller.STATUS_SUCCESS -> {
                        _uiState.update {
                            it.copy(
                                stage = InstallStage.RESULT_SUCCESS,
                                isInstalling = false,
                                activeSessionId = null,
                                lastOutcome = InstallOutcome.Success(
                                    sessionId = event.sessionId,
                                    packageName = event.packageName ?: pkg?.packageName ?: "desconocido",
                                    statusMessage = event.statusMessage,
                                    durationMs = duration,
                                ),
                            )
                        }
                        persistRecord(
                            sessionId = event.sessionId,
                            pkg = pkg,
                            fallbackPackage = event.packageName,
                            statusCode = event.statusCode,
                            statusName = event.statusName,
                            statusMessage = event.statusMessage,
                            success = true,
                        )
                        _snackbarMessages.tryEmit("Instalación completada: ${pkg?.displayLabel ?: event.packageName.orEmpty()}")
                        refreshSystemState()
                    }

                    else -> {
                        _uiState.update {
                            it.copy(
                                stage = InstallStage.RESULT_FAILURE,
                                isInstalling = false,
                                activeSessionId = null,
                                lastOutcome = InstallOutcome.Failure(
                                    sessionId = event.sessionId,
                                    statusCode = event.statusCode,
                                    statusName = event.statusName,
                                    statusMessage = event.statusMessage,
                                ),
                            )
                        }
                        persistRecord(
                            sessionId = event.sessionId,
                            pkg = pkg,
                            fallbackPackage = event.packageName,
                            statusCode = event.statusCode,
                            statusName = event.statusName,
                            statusMessage = event.statusMessage,
                            success = false,
                        )
                        _snackbarMessages.tryEmit("Fallo (${event.statusName})")
                        refreshSystemState()
                    }
                }
            }
        }
    }

    private suspend fun persistRecord(
        sessionId: Int,
        pkg: InspectedPackage?,
        fallbackPackage: String?,
        statusCode: Int,
        statusName: String,
        statusMessage: String,
        success: Boolean,
    ) {
        dao.insert(
            InstallRecordEntity(
                sessionId = sessionId,
                appLabel = pkg?.displayLabel ?: fallbackPackage ?: "APK",
                packageName = pkg?.packageName ?: fallbackPackage ?: "desconocido",
                versionLabel = pkg?.let { "${it.versionName} (${it.versionCode})" } ?: "-",
                entryCount = pkg?.entries?.size ?: 1,
                totalBytes = pkg?.totalSizeBytes ?: 0L,
                statusCode = statusCode,
                statusName = statusName,
                statusMessage = statusMessage,
                success = success,
                timestampMs = System.currentTimeMillis(),
            ),
        )
    }

    fun refreshSystemState() {
        val granted = installer.canRequestPackageInstalls()
        val deviceOwner = installer.isDeviceOwner()
        val deviceAdmin = installer.isDeviceAdmin()
        val sessions = installer.getMyActiveSessions()
        _uiState.update {
            it.copy(
                canInstallPackages = granted,
                isDeviceOwner = deviceOwner,
                isDeviceAdmin = deviceAdmin,
                provisionCommand = installer.deviceOwnerProvisionCommand(),
                activeSystemSessions = sessions,
            )
        }
    }

    fun onApkFilesSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspecting = true,
                    inspectionError = null,
                    stage = InstallStage.VERIFY_PACKAGE,
                    lastOutcome = null,
                    progress = StreamingProgress(),
                )
            }
            InstallerEventBus.emitLog(LogLevel.INFO, "Inspeccionando ${uris.size} archivo(s) APK...")
            val result = inspector.inspectApkUris(uris)
            result.fold(
                onSuccess = { pkg ->
                    _uiState.update {
                        it.copy(
                            isInspecting = false,
                            selectedPackage = pkg,
                            inspectionError = null,
                            stage = InstallStage.IDLE,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isInspecting = false,
                            inspectionError = error.message ?: "No se pudo leer el APK seleccionado.",
                            stage = InstallStage.IDLE,
                        )
                    }
                },
            )
        }
    }

    fun onBundleArchiveSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspecting = true,
                    inspectionError = null,
                    stage = InstallStage.VERIFY_PACKAGE,
                    lastOutcome = null,
                    progress = StreamingProgress(),
                )
            }
            InstallerEventBus.emitLog(LogLevel.INFO, "Abriendo bundle comprimido (.apks/.xapk/.zip)...")
            val result = inspector.inspectArchiveBundle(uri)
            result.fold(
                onSuccess = { pkg ->
                    _uiState.update {
                        it.copy(
                            isInspecting = false,
                            selectedPackage = pkg,
                            inspectionError = null,
                            stage = InstallStage.IDLE,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isInspecting = false,
                            inspectionError = error.message ?: "El archivo comprimido no contiene APKs válidos.",
                            stage = InstallStage.IDLE,
                        )
                    }
                },
            )
        }
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedPackage = null,
                inspectionError = null,
                stage = InstallStage.IDLE,
                lastOutcome = null,
                progress = StreamingProgress(),
            )
        }
    }

    fun updateSessionOptions(transform: (SessionOptions) -> SessionOptions) {
        _uiState.update { it.copy(sessionOptions = transform(it.sessionOptions)) }
    }

    fun startInstallation() {
        val state = _uiState.value
        val pkg = state.selectedPackage ?: return
        if (state.isInstalling) return

        refreshSystemState()
        if (!_uiState.value.isDeviceOwner && !_uiState.value.canInstallPackages) {
            _snackbarMessages.tryEmit("Primero autoriza \"Instalar aplicaciones desconocidas\" o aprovisiona Device Owner.")
            return
        }

        installStartTimeMs = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                isInstalling = true,
                stage = InstallStage.CREATE_SESSION,
                lastOutcome = null,
                progress = StreamingProgress(
                    totalBytes = pkg.totalSizeBytes,
                    totalEntries = pkg.entries.size,
                ),
            )
        }

        viewModelScope.launch {
            val result = installer.installPackage(
                pkg = pkg,
                options = state.sessionOptions,
                onStageChanged = { nextStage ->
                    _uiState.update { it.copy(stage = nextStage) }
                },
                onSessionCreated = { sid ->
                    _uiState.update { it.copy(activeSessionId = sid) }
                },
                onProgress = { streamProgress ->
                    _uiState.update { current ->
                        current.copy(
                            progress = if (streamProgress.currentEntryName.isBlank()) {
                                current.progress.copy(systemProgress = streamProgress.systemProgress)
                            } else {
                                streamProgress
                            },
                        )
                    }
                },
            )

            result.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isInstalling = false,
                        activeSessionId = null,
                        stage = InstallStage.RESULT_FAILURE,
                        lastOutcome = InstallOutcome.Failure(
                            sessionId = it.activeSessionId ?: -1,
                            statusCode = PackageInstaller.STATUS_FAILURE,
                            statusName = error.javaClass.simpleName,
                            statusMessage = error.message ?: "Error inesperado durante la sesión.",
                        ),
                    )
                }
                _snackbarMessages.tryEmit("Error en sesión: ${error.message}")
            }
            refreshSystemState()
        }
    }

    fun abandonActiveSession(sessionId: Int) {
        installer.abandonSession(sessionId)
        if (_uiState.value.activeSessionId == sessionId) {
            _uiState.update {
                it.copy(
                    isInstalling = false,
                    activeSessionId = null,
                    stage = InstallStage.IDLE,
                )
            }
        }
        refreshSystemState()
        _snackbarMessages.tryEmit("Sesión #$sessionId abandonada")
    }

    fun clearLogs() {
        InstallerEventBus.clearLogs()
        InstallerEventBus.emitLog(LogLevel.INFO, "Registro limpiado")
    }

    fun clearHistory() {
        viewModelScope.launch {
            dao.clearAll()
            _snackbarMessages.tryEmit("Historial local eliminado")
        }
    }

    override fun onCleared() {
        installer.unregisterCallback()
        super.onCleared()
    }
}
