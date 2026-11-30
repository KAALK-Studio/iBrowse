package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.SitePermissionEntry
import com.example.model.SitePermissionType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import java.util.Locale

@Composable
fun DownloadsTab(
    downloads: List<DownloadItem>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpen: (DownloadItem) -> Unit
) {
    if (downloads.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = stringResource(R.string.downloads_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(downloads, key = { it.id }) { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (item.isSuspicious) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = stringResource(R.string.download_suspicious_badge),
                                tint = StatusWarning,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.fileName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatBytesProgress(item),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = when (item.status) {
                                    DownloadStatus.COMPLETED -> StatusConnected
                                    DownloadStatus.FAILED -> StatusError
                                    DownloadStatus.PAUSED -> StatusWarning
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        when (item.status) {
                            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                                IconButton(
                                    onClick = { onPause(item.id) },
                                    modifier = Modifier.testTag("download_pause_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Pause, stringResource(R.string.download_pause), modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onCancel(item.id) },
                                    modifier = Modifier.testTag("download_cancel_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.cancel), modifier = Modifier.size(18.dp))
                                }
                            }
                            DownloadStatus.PAUSED -> {
                                IconButton(
                                    onClick = { onResume(item.id) },
                                    modifier = Modifier.testTag("download_resume_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, stringResource(R.string.download_resume), modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onCancel(item.id) },
                                    modifier = Modifier.testTag("download_cancel_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.cancel), modifier = Modifier.size(18.dp))
                                }
                            }
                            DownloadStatus.FAILED -> {
                                IconButton(
                                    onClick = { onResume(item.id) },
                                    modifier = Modifier.testTag("download_retry_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Refresh, stringResource(R.string.download_retry), modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemove(item.id) },
                                    modifier = Modifier.testTag("download_remove_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.download_remove), modifier = Modifier.size(18.dp))
                                }
                            }
                            DownloadStatus.COMPLETED -> {
                                IconButton(
                                    onClick = { onOpen(item) },
                                    modifier = Modifier.testTag("download_open_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, stringResource(R.string.download_open), modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemove(item.id) },
                                    modifier = Modifier.testTag("download_remove_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.download_remove), modifier = Modifier.size(18.dp))
                                }
                            }
                            DownloadStatus.CANCELED -> {
                                IconButton(
                                    onClick = { onRemove(item.id) },
                                    modifier = Modifier.testTag("download_remove_${item.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.download_remove), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.QUEUED) {
                        if (item.totalBytes > 0L) {
                            val ratio = (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0.02f, 1f)
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    if (!item.errorMessage.isNullOrBlank()) {
                        Text(
                            text = item.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusError,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionsTab(
    sitePermissions: List<SitePermissionEntry>,
    onUpdatePermission: (origin: String, type: SitePermissionType, granted: Boolean) -> Unit,
    onRemoveOrigin: (origin: String) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.permissions_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (sitePermissions.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearAll,
                    modifier = Modifier.testTag("clear_permissions_button")
                ) {
                    Text(stringResource(R.string.permissions_reset_all))
                }
            }
        }

        if (sitePermissions.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = stringResource(R.string.permissions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(sitePermissions, key = { it.origin }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.origin,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onRemoveOrigin(entry.origin) }) {
                                    Text(stringResource(R.string.permissions_remove_site))
                                }
                            }

                            SitePermissionType.entries.forEach { permType ->
                                val isGranted = entry.permissions[permType] == true
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = permType.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Switch(
                                        checked = isGranted,
                                        onCheckedChange = { checked ->
                                            onUpdatePermission(entry.origin, permType, checked)
                                        },
                                        modifier = Modifier.testTag("perm_${entry.origin}_${permType.name}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytesProgress(item: DownloadItem): String {
    val downMb = formatBytes(item.bytesDownloaded)
    val totalStr = if (item.totalBytes > 0L) " / ${formatBytes(item.totalBytes)}" else ""
    val statusLabel = when (item.status) {
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.DOWNLOADING -> "Downloading"
        DownloadStatus.PAUSED -> "Paused"
        DownloadStatus.COMPLETED -> "Completed"
        DownloadStatus.FAILED -> "Failed"
        DownloadStatus.CANCELED -> "Canceled"
    }
    return "$statusLabel • $downMb$totalStr"
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
