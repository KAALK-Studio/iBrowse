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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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

@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!target.title.isNullOrBlank()) {
                        Text(
                            text = target.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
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
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    target.linkUrl?.takeIf { it.isNotBlank() }?.let { link ->
                        ContextMenuItem(
                            icon = Icons.Rounded.OpenInNew,
                            label = stringResource(R.string.ctx_open_new_tab),
                            onClick = {
                                onDismiss()
                                onOpenInNewTab(link)
                            }
                        )
                        ContextMenuDivider()
                        ContextMenuItem(
                            icon = Icons.Rounded.Layers,
                            label = stringResource(R.string.ctx_open_background_tab),
                            onClick = {
                                onDismiss()
                                onOpenInBackgroundTab(link)
                            }
                        )
                        ContextMenuDivider()
                        ContextMenuItem(
                            icon = Icons.Rounded.ContentCopy,
                            label = stringResource(R.string.ctx_copy_link),
                            onClick = {
                                onDismiss()
                                onCopyUrl(link)
                            }
                        )
                        ContextMenuDivider()
                        ContextMenuItem(
                            icon = Icons.Rounded.Download,
                            label = stringResource(R.string.ctx_download_link),
                            onClick = {
                                onDismiss()
                                onDownloadUrl(link)
                            }
                        )
                        ContextMenuDivider()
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
                            ContextMenuDivider()
                        }
                        ContextMenuItem(
                            icon = Icons.Rounded.Image,
                            label = stringResource(R.string.ctx_open_image_new_tab),
                            onClick = {
                                onDismiss()
                                onOpenInNewTab(img)
                            }
                        )
                        ContextMenuDivider()
                        ContextMenuItem(
                            icon = Icons.Rounded.ContentCopy,
                            label = stringResource(R.string.ctx_copy_image_link),
                            onClick = {
                                onDismiss()
                                onCopyUrl(img)
                            }
                        )
                        ContextMenuDivider()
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
            }
        }
    }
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
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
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

@Composable
private fun ContextMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    )
}
