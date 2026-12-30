package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.installer.SourceCodeCatalog
import com.example.installer.SourceModule
import com.example.ui.theme.CodeAnnotation
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeSurfaceBg
import com.example.ui.theme.CodeSurfaceHeader
import com.example.ui.theme.CodeTextDefault
import com.example.ui.theme.CodeType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun CodeExplorerScreen(
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val copiedMsg = stringResource(R.string.code_copied_toast)
    var selectedId by remember { mutableStateOf(SourceCodeCatalog.modules.first().id) }
    val selectedModule = remember(selectedId) {
        SourceCodeCatalog.modules.first { it.id == selectedId }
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
                Column {
                    Text(
                        text = stringResource(R.string.code_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.code_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SourceCodeCatalog.modules, key = { it.id }) { module ->
                        FilterChip(
                            selected = module.id == selectedId,
                            onClick = { selectedId = module.id },
                            label = {
                                Text(
                                    text = module.fileName,
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.testTag("code_tab_${module.id}"),
                        )
                    }
                }
            }

            item {
                CodeViewerCard(
                    module = selectedModule,
                    onCopy = {
                        copyTextToClipboard(context, selectedModule.fileName, selectedModule.code)
                        onNotify(copiedMsg)
                    },
                )
            }

            item {
                PrivilegeComparisonCard()
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CodeViewerCard(
    module: SourceModule,
    onCopy: () -> Unit,
) {
    val highlighted = remember(module.code) { highlightKotlinSnippet(module.code) }
    val horizontalScroll = rememberScrollState()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = module.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = module.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f)),
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(StatusWarning.copy(alpha = 0.85f)),
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(StatusSuccess.copy(alpha = 0.85f)),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = module.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = CodeTextDefault,
                        )
                    }
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("copy_code_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.code_copy),
                            tint = CodeType,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontalScroll)
                        .padding(16.dp),
                ) {
                    Text(
                        text = highlighted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                        color = CodeTextDefault,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivilegeComparisonCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.code_compare_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            SourceCodeCatalog.comparisonRows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (row.supportedHere) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (row.supportedHere) StatusSuccess else StatusWarning,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.capability,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Smart Switch: ${row.smartSwitch}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "App normal: ${row.normalApp}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (row.supportedHere) StatusSuccess else StatusWarning,
                        )
                    }
                }
            }
        }
    }
}

private fun highlightKotlinSnippet(source: String): AnnotatedString {
    val keywords = setOf(
        "val", "var", "fun", "class", "override", "if", "else", "when", "while",
        "true", "false", "null", "return", "break", "apply", "use", "forEach", "any",
    )
    val types = setOf(
        "PackageInstaller", "SessionParams", "PackageManager", "Build", "Intent",
        "PendingIntent", "BroadcastReceiver", "Context", "ByteArray", "InstallResultReceiver",
        "PackageInfoFlags", "Suppress",
    )

    return buildAnnotatedString {
        append(source)
        val lines = source.split("\n")
        var offset = 0
        for (line in lines) {
            val commentIdx = line.indexOf("//").takeIf { it >= 0 }
                ?: line.indexOf("<!--").takeIf { it >= 0 }
            if (commentIdx != null) {
                addStyle(
                    SpanStyle(color = CodeComment),
                    start = offset + commentIdx,
                    end = offset + line.length,
                )
            }
            val codePortion = if (commentIdx != null) line.substring(0, commentIdx) else line

            // Strings
            Regex("\"[^\"]*\"").findAll(codePortion).forEach { m ->
                addStyle(SpanStyle(color = CodeString), offset + m.range.first, offset + m.range.last + 1)
            }
            // Annotations
            Regex("@[A-Za-z]+").findAll(codePortion).forEach { m ->
                addStyle(SpanStyle(color = CodeAnnotation), offset + m.range.first, offset + m.range.last + 1)
            }
            // Identifiers
            Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(codePortion).forEach { m ->
                when (m.value) {
                    in keywords -> addStyle(
                        SpanStyle(color = CodeKeyword, fontWeight = FontWeight.Medium),
                        offset + m.range.first,
                        offset + m.range.last + 1,
                    )
                    in types -> addStyle(
                        SpanStyle(color = CodeType),
                        offset + m.range.first,
                        offset + m.range.last + 1,
                    )
                }
            }
            offset += line.length + 1
        }
    }
}

fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
