package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.screens.copyTextToClipboard
import com.example.ui.theme.CodeSurfaceBg
import com.example.ui.theme.CodeTextDefault
import com.example.ui.theme.CodeType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer

@Composable
fun DeviceOwnerCard(
    isDeviceOwner: Boolean,
    isDeviceAdmin: Boolean,
    provisionCommand: String,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val copiedToast = stringResource(R.string.dpc_cmd_copied)
    val scrollState = rememberScrollState()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isDeviceOwner) Icons.Rounded.VerifiedUser else Icons.Rounded.AdminPanelSettings,
                    contentDescription = stringResource(R.string.cd_status_icon),
                    tint = if (isDeviceOwner) StatusSuccess else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (isDeviceOwner) R.string.dpc_title_active else R.string.dpc_title_inactive,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            if (isDeviceOwner) R.string.dpc_desc_active else R.string.dpc_desc_inactive,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = when {
                        isDeviceOwner -> "DPC ON"
                        isDeviceAdmin -> "ADMIN"
                        else -> "ESTÁNDAR"
                    },
                    containerColor = if (isDeviceOwner) StatusSuccessContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (isDeviceOwner) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!isDeviceOwner && provisionCommand.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CodeSurfaceBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(scrollState)
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = provisionCommand,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = CodeTextDefault,
                                maxLines = 1,
                            )
                        }
                        IconButton(
                            onClick = {
                                copyTextToClipboard(context, "ADB Device Owner", provisionCommand)
                                onNotify(copiedToast)
                            },
                            modifier = Modifier.testTag("copy_dpc_command_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.dpc_copy_cmd),
                                tint = CodeType,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(0.dp))
                Text(
                    text = "Requiere un dispositivo sin cuentas configuradas o aprovisionamiento MDM de fábrica.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                )
            }
        }
    }
}
