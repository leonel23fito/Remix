package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.InstallRecordEntity
import com.example.installer.InstallLogEntry
import com.example.installer.LogLevel
import com.example.installer.SplitApkInspector
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CodeAnnotation
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeSurfaceBg
import com.example.ui.theme.CodeSurfaceHeader
import com.example.ui.theme.CodeTextDefault
import com.example.ui.theme.CodeType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LogFilter { ALL, SESSION, ERROR }

@Composable
fun LogsScreen(
    logs: List<InstallLogEntry>,
    history: List<InstallRecordEntity>,
    onClearLogs: () -> Unit,
    onClearHistory: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.logs_copied_toast)
    var filter by remember { mutableStateOf(LogFilter.ALL) }

    val filteredLogs = remember(logs, filter) {
        when (filter) {
            LogFilter.ALL -> logs
            LogFilter.SESSION -> logs.filter {
                it.level in setOf(LogLevel.SESSION, LogLevel.FSYNC, LogLevel.CALLBACK, LogLevel.RECEIVER)
            }
            LogFilter.ERROR -> logs.filter {
                it.level == LogLevel.ERROR || it.level == LogLevel.WARN
            }
        }
    }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.logs_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val dumped = filteredLogs.joinToString("\n") {
                                "${it.timestamp} [${it.level.tag}] ${it.message}"
                            }
                            copyTextToClipboard(context, "SwitchInstaller Logs", dumped)
                            onNotify(copiedToast)
                        },
                        enabled = filteredLogs.isNotEmpty(),
                        modifier = Modifier.testTag("copy_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.logs_copy),
                        )
                    }
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag("clear_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.logs_clear),
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filter == LogFilter.ALL,
                        onClick = { filter = LogFilter.ALL },
                        label = { Text(stringResource(R.string.logs_filter_all)) },
                        modifier = Modifier.testTag("filter_logs_all"),
                    )
                    FilterChip(
                        selected = filter == LogFilter.SESSION,
                        onClick = { filter = LogFilter.SESSION },
                        label = { Text(stringResource(R.string.logs_filter_session)) },
                        modifier = Modifier.testTag("filter_logs_session"),
                    )
                    FilterChip(
                        selected = filter == LogFilter.ERROR,
                        onClick = { filter = LogFilter.ERROR },
                        label = { Text(stringResource(R.string.logs_filter_error)) },
                        modifier = Modifier.testTag("filter_logs_error"),
                    )
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CodeSurfaceBg,
                    tonalElevation = 2.dp,
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CodeSurfaceHeader)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = CodeType,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "PackageInstaller · logcat",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CodeTextDefault,
                                )
                            }
                            Text(
                                text = "${filteredLogs.size} eventos",
                                style = MaterialTheme.typography.labelSmall,
                                color = CodeComment,
                            )
                        }

                        if (filteredLogs.isEmpty()) {
                            Text(
                                text = stringResource(R.string.logs_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = CodeComment,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                filteredLogs.asReversed().take(80).forEach { entry ->
                                    LogEntryLine(entry = entry)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.history_title),
                    trailing = if (history.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_history_button"),
                            ) {
                                Text(stringResource(R.string.logs_clear))
                            }
                        }
                    } else null,
                )
            }

            if (history.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(history, key = { it.id }) { record ->
                    HistoryRecordCard(record = record)
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LogEntryLine(entry: InstallLogEntry) {
    val badgeColor = when (entry.level) {
        LogLevel.SESSION -> CodeKeyword
        LogLevel.FSYNC -> CodeString
        LogLevel.CALLBACK -> CodeType
        LogLevel.RECEIVER -> StatusSuccess
        LogLevel.WARN -> CodeAnnotation
        LogLevel.ERROR -> StatusError
        LogLevel.INFO -> CodeComment
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = entry.timestamp,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = CodeComment,
            )
            Text(
                text = entry.level.tag,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = badgeColor,
            )
        }
        Text(
            text = entry.message,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = CodeTextDefault,
        )
        HorizontalDivider(color = CodeSurfaceHeader, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun HistoryRecordCard(record: InstallRecordEntity) {
    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }
    val formattedDate = remember(record.timestampMs) { dateFormat.format(Date(record.timestampMs)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (record.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (record.success) StatusSuccess else StatusError,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.appLabel,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = record.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(
                    text = if (record.success) "OK" else "ERROR",
                    containerColor = if (record.success) StatusSuccessContainer else StatusErrorContainer,
                    contentColor = if (record.success) StatusSuccess else StatusError,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Sesión #${record.sessionId} · ${record.entryCount} APK · ${SplitApkInspector.formatBytes(record.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = "${record.statusName}: ${record.statusMessage}",
                style = MaterialTheme.typography.bodySmall,
                color = if (record.success) MaterialTheme.colorScheme.onSurfaceVariant else StatusError,
            )
        }
    }
}
