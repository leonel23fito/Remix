package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.InstallerViewModel
import com.example.ui.screens.CodeExplorerScreen
import com.example.ui.screens.InstallerScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.theme.SwitchInstallerTheme
import kotlinx.coroutines.launch

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    INSTALLER(
        labelRes = R.string.nav_installer,
        selectedIcon = Icons.Rounded.InstallMobile,
        unselectedIcon = Icons.Outlined.InstallMobile,
        testTag = "nav_installer",
    ),
    LOGS(
        labelRes = R.string.nav_logs,
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_logs",
    ),
    CODE(
        labelRes = R.string.nav_code,
        selectedIcon = Icons.Rounded.Code,
        unselectedIcon = Icons.Outlined.Code,
        testTag = "nav_code",
    ),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SwitchInstallerTheme {
                SwitchInstallerApp()
            }
        }
    }
}

@Composable
private fun SwitchInstallerApp(
    viewModel: InstallerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.INSTALLER) }

    // Return to primary tab cleanly when pressing back on secondary tabs
    BackHandler(enabled = currentTab != AppTab.INSTALLER) {
        currentTab = AppTab.INSTALLER
    }

    // Re-check REQUEST_INSTALL_PACKAGES and mySessions whenever returning from system settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemState()
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.pendingConfirmIntent.collect { confirmIntent ->
            runCatching {
                context.startActivity(confirmIntent)
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar("No se pudo abrir confirmación del sistema: ${err.message}")
                }
            }
        }
    }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onApkFilesSelected(uris)
        }
    }

    val bundlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onBundleArchiveSelected(uri)
        }
    }

    val openUnknownSourcesSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            runCatching { context.startActivity(intent) }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("Abre Ajustes > Aplicaciones > Instalar apps desconocidas.")
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = currentTab,
                    label = "tab_crossfade",
                    modifier = Modifier.weight(1f),
                ) { tab ->
                    when (tab) {
                        AppTab.INSTALLER -> InstallerScreen(
                            state = state,
                            onPickApks = {
                                apkPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.android.package-archive",
                                        "application/octet-stream",
                                        "*/*",
                                    ),
                                )
                            },
                            onPickBundle = {
                                bundlePickerLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                        "*/*",
                                    ),
                                )
                            },
                            onClearSelection = viewModel::clearSelection,
                            onOpenInstallSettings = openUnknownSourcesSettings,
                            onUpdateOptions = viewModel::updateSessionOptions,
                            onStartInstall = viewModel::startInstallation,
                            onAbandonSession = viewModel::abandonActiveSession,
                            onRefreshSessions = viewModel::refreshSystemState,
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )

                        AppTab.LOGS -> LogsScreen(
                            logs = logs,
                            history = history,
                            onClearLogs = viewModel::clearLogs,
                            onClearHistory = viewModel::clearHistory,
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )

                        AppTab.CODE -> CodeExplorerScreen(
                            onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    }
                }
            }
        }
    }
}
