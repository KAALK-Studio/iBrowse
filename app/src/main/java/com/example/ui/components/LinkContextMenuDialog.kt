package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContextMenuTarget
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun LinkContextMenuDialog(
    target: ContextMenuTarget,
    onDismiss: () -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onOpenInBackgroundTab: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onDownloadUrl: (String) -> Unit
) {
    val headerUrl = target.linkUrl ?: target.imageUrl.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!target.title.isNullOrBlank()) {
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = headerUrl,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )

                target.linkUrl?.takeIf { it.isNotBlank() }?.let { link ->
                    ContextMenuItem(
                        icon = Icons.Rounded.OpenInNew,
                        label = stringResource(R.string.ctx_open_new_tab),
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(link)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.Layers,
                        label = stringResource(R.string.ctx_open_background_tab),
                        onClick = {
                            onDismiss()
                            onOpenInBackgroundTab(link)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.ContentCopy,
                        label = stringResource(R.string.ctx_copy_link),
                        onClick = {
                            onDismiss()
                            onCopyUrl(link)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.Download,
                        label = stringResource(R.string.ctx_download_link),
                        onClick = {
                            onDismiss()
                            onDownloadUrl(link)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.ctx_share_link),
                        onClick = {
                            onDismiss()
                            onShareUrl(link)
                        }
                    )
                }

                target.imageUrl?.takeIf { it.isNotBlank() }?.let { img ->
                    if (!target.linkUrl.isNullOrBlank()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    }
                    ContextMenuItem(
                        icon = Icons.Rounded.Image,
                        label = stringResource(R.string.ctx_open_image_new_tab),
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(img)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.ContentCopy,
                        label = stringResource(R.string.ctx_copy_image_link),
                        onClick = {
                            onDismiss()
                            onCopyUrl(img)
                        }
                    )
                    ContextMenuItem(
                        icon = Icons.Rounded.Download,
                        label = stringResource(R.string.ctx_download_image),
                        onClick = {
                            onDismiss()
                            onDownloadUrl(img)
                        }
                    )
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun ContextMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
