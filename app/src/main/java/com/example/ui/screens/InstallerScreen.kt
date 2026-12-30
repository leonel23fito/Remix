package com.example.ui.screens

import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.installer.ActiveSystemSession
import com.example.installer.InspectedPackage
import com.example.installer.InstallOutcome
import com.example.installer.InstallStage
import com.example.installer.SessionOptions
import com.example.installer.SmartSwitchInstaller
import com.example.installer.SplitApkInspector
import com.example.installer.StreamingProgress
import com.example.ui.InstallerUiState
import com.example.ui.components.DeviceOwnerCard
import com.example.ui.components.MetricCell
import com.example.ui.components.PipelineStepper
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

@Composable
fun InstallerScreen(
    state: InstallerUiState,
    onPickApks: () -> Unit,
    onPickBundle: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onUpdateOptions: ((SessionOptions) -> SessionOptions) -> Unit,
    onStartInstall: () -> Unit,
    onAbandonSession: (Int) -> Unit,
    onRefreshSessions: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                InstallerHeader(
                    sdkInt = state.deviceSdk,
                    abi = state.deviceAbi,
                )
            }

            item {
                PermissionStatusCard(
                    granted = state.canInstallPackages || state.isDeviceOwner,
                    onConfigure = onOpenInstallSettings,
                )
            }

            item {
                DeviceOwnerCard(
                    isDeviceOwner = state.isDeviceOwner,
                    isDeviceAdmin = state.isDeviceAdmin,
                    provisionCommand = state.provisionCommand,
                    onNotify = onNotify,
                )
            }

            item {
                AnimatedVisibility(
                    visible = state.selectedPackage == null && !state.isInspecting,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    HeroBannerCard()
                }
            }

            item {
                PickerActionsRow(
                    enabled = !state.isInstalling && !state.isInspecting,
                    onPickApks = onPickApks,
                    onPickBundle = onPickBundle,
                )
            }

            if (state.isInspecting) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Column {
                                Text(
                                    text = "Verificando paquete...",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "Leyendo manifiesto, splits, ABI y firma SHA-256",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            state.inspectionError?.let { err ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = StatusErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = stringResource(R.string.cd_status_icon),
                                tint = StatusError,
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusError,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            state.selectedPackage?.let { pkg ->
                item {
                    InspectedPackageCard(
                        pkg = pkg,
                        onClear = onClearSelection,
                        clearEnabled = !state.isInstalling,
                    )
                }

                item {
                    ExecutionPipelineCard(
                        stage = state.stage,
                        sessionId = state.activeSessionId,
                        progress = state.progress,
                        outcome = state.lastOutcome,
                        isInstalling = state.isInstalling,
                        canInstall = state.canInstallPackages || state.isDeviceOwner,
                        onStartInstall = onStartInstall,
                        onAbandonSession = {
                            state.activeSessionId?.let(onAbandonSession)
                        },
                    )
                }
            }

            item {
                SessionParamsCard(
                    options = state.sessionOptions,
                    enabled = !state.isInstalling,
                    onUpdateOptions = onUpdateOptions,
                )
            }

            item {
                ActiveSessionsCard(
                    sessions = state.activeSystemSessions,
                    onRefresh = onRefreshSessions,
                    onAbandon = onAbandonSession,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun InstallerHeader(
    sdkInt: Int,
    abi: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(CobaltPrimary, CyanBright))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusPill(
            text = "API $sdkInt · $abi",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun PermissionStatusCard(
    granted: Boolean,
    onConfigure: () -> Unit,
) {
    val container = if (granted) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        StatusWarningContainer
    }
    val accent = if (granted) StatusSuccess else StatusWarning

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                contentDescription = stringResource(R.string.cd_status_icon),
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (granted) R.string.permission_granted_title else R.string.permission_denied_title,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        if (granted) R.string.permission_granted_desc else R.string.permission_denied_desc,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!granted) {
                Button(
                    onClick = onConfigure,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusWarning,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("open_unknown_sources_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.permission_open_settings), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun HeroBannerCard() {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_transfer_hero_1798648555961)
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            AsyncImage(
                model = R.drawable.img_transfer_hero_1798648555961,
                contentDescription = stringResource(R.string.cd_hero_illustration),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f),
            )
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PickerActionsRow(
    enabled: Boolean,
    onPickApks: () -> Unit,
    onPickBundle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = onPickApks,
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .testTag("pick_apk_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.pick_apk_button),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = onPickBundle,
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .testTag("pick_bundle_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderZip,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.pick_bundle_button),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InspectedPackageCard(
    pkg: InspectedPackage,
    onClear: () -> Unit,
    clearEnabled: Boolean,
) {
    val imageBitmap = remember(pkg.iconBitmap) { pkg.iconBitmap?.asImageBitmap() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = stringResource(R.string.cd_app_icon),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Android,
                            contentDescription = stringResource(R.string.cd_app_icon),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pkg.displayLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pkg.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = "v${pkg.versionName} (${pkg.versionCode})",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        val modeLabel = when {
                            pkg.isDowngrade -> "Downgrade"
                            pkg.isUpgrade -> "Actualización"
                            else -> "Nueva"
                        }
                        val (bg, fg) = when {
                            pkg.isDowngrade -> StatusWarningContainer to StatusWarning
                            pkg.isUpgrade -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            else -> StatusSuccessContainer to StatusSuccess
                        }
                        StatusPill(text = modeLabel, containerColor = bg, contentColor = fg)
                    }
                }
                IconButton(
                    onClick = onClear,
                    enabled = clearEnabled,
                    modifier = Modifier.testTag("clear_package_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_selection),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricCell(
                    label = "Tamaño total",
                    value = SplitApkInspector.formatBytes(pkg.totalSizeBytes),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "min / target SDK",
                    value = "API ${pkg.minSdk} / ${pkg.targetSdk}",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricCell(
                    label = "Entradas APK",
                    value = "${pkg.entries.size} archivo(s)",
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    label = "Firma SHA-256",
                    value = pkg.signatureSha256,
                    monospace = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (pkg.warnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusWarningContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        pkg.warnings.forEach { warning ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = StatusWarning,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp),
                                )
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = stringResource(R.string.section_splits),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pkg.entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (entry.isBaseApk) Icons.Rounded.InstallMobile else Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = if (entry.isBaseApk) CobaltBright else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.abiTag != null) {
                            Text(
                                text = entry.abiTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = SplitApkInspector.formatBytes(entry.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutionPipelineCard(
    stage: InstallStage,
    sessionId: Int?,
    progress: StreamingProgress,
    outcome: InstallOutcome?,
    isInstalling: Boolean,
    canInstall: Boolean,
    onStartInstall: () -> Unit,
    onAbandonSession: () -> Unit,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = progress.fraction,
        label = "stream_progress",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sesión PackageInstaller",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (sessionId != null) {
                    StatusPill(
                        text = "ID #$sessionId",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            PipelineStepper(stage = stage)

            if (isInstalling || progress.bytesWritten > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (progress.currentEntryName.isNotBlank()) {
                                "${progress.currentEntryName} (${progress.currentEntryIndex}/${progress.totalEntries})"
                            } else {
                                "Sincronizando con PackageInstaller..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(animatedFraction * 100).toInt()}% · %.1f MB/s".format(progress.speedMbps),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            outcome?.let { result ->
                OutcomeBanner(outcome = result)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onStartInstall,
                    enabled = !isInstalling && canInstall,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("start_install_button"),
                ) {
                    if (isInstalling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Ejecutando sesión...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.install_action_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (isInstalling && sessionId != null) {
                    OutlinedButton(
                        onClick = onAbandonSession,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("abandon_active_session_button"),
                    ) {
                        Text(stringResource(R.string.abandon_action_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun OutcomeBanner(outcome: InstallOutcome) {
    val (bg, fg, icon, title, subtitle) = when (outcome) {
        is InstallOutcome.Success -> OutcomeVisuals(
            bg = StatusSuccessContainer,
            fg = StatusSuccess,
            icon = Icons.Rounded.CheckCircle,
            title = "STATUS_SUCCESS (${outcome.durationMs} ms)",
            subtitle = "${outcome.packageName}: ${outcome.statusMessage}",
        )
        is InstallOutcome.PendingUserAction -> OutcomeVisuals(
            bg = StatusWarningContainer,
            fg = StatusWarning,
            icon = Icons.Rounded.Security,
            title = "STATUS_PENDING_USER_ACTION",
            subtitle = outcome.statusMessage,
        )
        is InstallOutcome.Failure -> OutcomeVisuals(
            bg = StatusErrorContainer,
            fg = StatusError,
            icon = Icons.Rounded.ErrorOutline,
            title = outcome.statusName,
            subtitle = outcome.statusMessage,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.cd_status_icon),
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private data class OutcomeVisuals(
    val bg: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
)

@Composable
private fun SessionParamsCard(
    options: SessionOptions,
    enabled: Boolean,
    onUpdateOptions: ((SessionOptions) -> SessionOptions) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.section_session_params),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = options.installMode == PackageInstaller.SessionParams.MODE_FULL_INSTALL,
                    onClick = {
                        onUpdateOptions { it.copy(installMode = PackageInstaller.SessionParams.MODE_FULL_INSTALL) }
                    },
                    enabled = enabled,
                    label = {
                        Text(
                            text = stringResource(R.string.param_mode_full),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                        )
                    },
                    modifier = Modifier.testTag("mode_full_chip"),
                )
                FilterChip(
                    selected = options.installMode == PackageInstaller.SessionParams.MODE_INHERIT_EXISTING,
                    onClick = {
                        onUpdateOptions { it.copy(installMode = PackageInstaller.SessionParams.MODE_INHERIT_EXISTING) }
                    },
                    enabled = enabled,
                    label = {
                        Text(
                            text = stringResource(R.string.param_mode_inherit),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                        )
                    },
                    modifier = Modifier.testTag("mode_inherit_chip"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ParamToggleRow(
                title = stringResource(R.string.param_restore_reason),
                subtitle = stringResource(R.string.param_restore_reason_desc),
                checked = options.useRestoreReason,
                enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
                testTag = "toggle_restore_reason",
                onCheckedChange = { v -> onUpdateOptions { it.copy(useRestoreReason = v) } },
            )
            ParamToggleRow(
                title = stringResource(R.string.param_source_local),
                subtitle = stringResource(R.string.param_source_local_desc),
                checked = options.useLocalFileSource,
                enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                testTag = "toggle_source_local",
                onCheckedChange = { v -> onUpdateOptions { it.copy(useLocalFileSource = v) } },
            )
            ParamToggleRow(
                title = stringResource(R.string.param_no_user_action),
                subtitle = stringResource(R.string.param_no_user_action_desc),
                checked = options.requestNoUserAction,
                enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                testTag = "toggle_no_user_action",
                onCheckedChange = { v -> onUpdateOptions { it.copy(requestNoUserAction = v) } },
            )
            ParamToggleRow(
                title = stringResource(R.string.param_dont_kill),
                subtitle = stringResource(R.string.param_dont_kill_desc),
                checked = options.dontKillApp,
                enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                testTag = "toggle_dont_kill",
                onCheckedChange = { v -> onUpdateOptions { it.copy(dontKillApp = v) } },
            )
            ParamToggleRow(
                title = stringResource(R.string.param_update_ownership),
                subtitle = stringResource(R.string.param_update_ownership_desc),
                checked = options.requestUpdateOwnership,
                enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                testTag = "toggle_update_ownership",
                onCheckedChange = { v -> onUpdateOptions { it.copy(requestUpdateOwnership = v) } },
            )
        }
    }
}

@Composable
private fun ParamToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = JetBrainsMonoFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked && enabled,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ActiveSessionsCard(
    sessions: List<ActiveSystemSession>,
    onRefresh: () -> Unit,
    onAbandon: (Int) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionHeader(
                title = stringResource(R.string.section_active_sessions),
                trailing = {
                    TextButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_sessions_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.refresh_sessions))
                    }
                },
            )

            if (sessions.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_active_sessions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                sessions.forEach { session ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sesión #${session.sessionId} · ${session.appPackageName ?: "Sin paquete"}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${SmartSwitchInstaller.modeName(session.mode)} · ${(session.progress * 100).toInt()}% · ${if (session.isActive) "Activa" else "Inactiva"}${if (session.isSealed) " · Sellada" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onAbandon(session.sessionId) },
                            modifier = Modifier.testTag("abandon_session_${session.sessionId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.abandon_session_cd),
                                tint = StatusError,
                            )
                        }
                    }
                }
            }
        }
    }
}
