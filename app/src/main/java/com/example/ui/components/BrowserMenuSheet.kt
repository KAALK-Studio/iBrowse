package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BrowserSettings
import com.example.model.BrowserTab
import com.example.model.ControlDestination
import com.example.model.ProxyStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    activeTab: BrowserTab,
    settings: BrowserSettings,
    proxyStatus: ProxyStatus,
    totalBlockedCount: Int,
    enabledExtensionsCount: Int,
    isBookmarked: Boolean,
    canReopenClosed: Boolean,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onReopenClosedTab: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShareUrl: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onAdjustTextZoom: (Int) -> Unit,
    onOpenReaderMode: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onPinToHome: () -> Unit = {},
    onInstallPwa: () -> Unit,
    onToggleDirectProxy: () -> Unit,
    onToggleAdBlock: (Boolean) -> Unit = {},
    onOpenDestination: (ControlDestination) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Primary Tab Actions + Reopen if available
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("menu_new_tab")
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onDismiss()
                            onNewTab()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.new_tab),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("menu_new_private_tab")
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onDismiss()
                            onNewPrivateTab()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.new_private_tab),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                if (canReopenClosed) {
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("menu_reopen_closed")
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onReopenClosedTab()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Restore,
                                contentDescription = stringResource(R.string.reopen_closed_tab),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // 2. Clean 4-icon Page Toolbar (Forward, Reload, Bookmark, Share)
            if (!activeTab.isHome) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SheetIconAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            label = stringResource(R.string.forward_cd),
                            enabled = activeTab.canGoForward,
                            onClick = {
                                onDismiss()
                                onForward()
                            }
                        )
                        SheetIconAction(
                            icon = Icons.Rounded.Refresh,
                            label = stringResource(R.string.reload_cd),
                            enabled = true,
                            onClick = {
                                onDismiss()
                                onReload()
                            }
                        )
                        SheetIconAction(
                            icon = if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
                            label = stringResource(R.string.tab_bookmarks),
                            enabled = true,
                            highlighted = isBookmarked,
                            onClick = onToggleBookmark
                        )
                        SheetIconAction(
                            icon = Icons.Rounded.Share,
                            label = stringResource(R.string.share_url),
                            enabled = true,
                            onClick = {
                                onDismiss()
                                onShareUrl()
                            }
                        )
                    }
                }
            }

            // 3. Library Destinations (Single Clean Horizontal Pill Strip)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryTile(
                    icon = Icons.Rounded.Bookmark,
                    label = stringResource(R.string.tab_bookmarks),
                    onClick = { onOpenDestination(ControlDestination.LIBRARY_BOOKMARKS) },
                    modifier = Modifier.weight(1f)
                )
                LibraryTile(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.tab_history),
                    onClick = { onOpenDestination(ControlDestination.LIBRARY_HISTORY) },
                    modifier = Modifier.weight(1f)
                )
                LibraryTile(
                    icon = Icons.Rounded.Download,
                    label = stringResource(R.string.tab_downloads),
                    testTag = "menu_downloads",
                    onClick = { onOpenDestination(ControlDestination.LIBRARY_DOWNLOADS) },
                    modifier = Modifier.weight(1f)
                )
                LibraryTile(
                    icon = Icons.Rounded.Key,
                    label = stringResource(R.string.tab_passwords),
                    onClick = { onOpenDestination(ControlDestination.LIBRARY_PASSWORDS) },
                    modifier = Modifier.weight(1f)
                )
            }

            // 4. Page & Display Controls (Grouped Clean Tonal Card)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!activeTab.isHome) {
                        SheetRowAction(
                            icon = Icons.AutoMirrored.Rounded.Article,
                            label = stringResource(R.string.reader_mode),
                            testTag = "menu_reader_mode",
                            onClick = onOpenReaderMode
                        )
                        SubtleSheetDivider()
                        SheetRowAction(
                            icon = Icons.Rounded.FindInPage,
                            label = stringResource(R.string.find_in_page),
                            onClick = onOpenFindInPage
                        )
                        SubtleSheetDivider()
                        SheetRowAction(
                            icon = Icons.Rounded.BookmarkAdd,
                            label = stringResource(R.string.pin_to_home_action),
                            testTag = "menu_pin_home",
                            onClick = onPinToHome
                        )
                        SubtleSheetDivider()
                        SheetRowAction(
                            icon = Icons.Rounded.AddToHomeScreen,
                            label = stringResource(R.string.install_pwa_action),
                            testTag = "menu_install_pwa",
                            onClick = onInstallPwa
                        )
                        SubtleSheetDivider()
                        SheetSwitchRow(
                            icon = Icons.Rounded.DesktopWindows,
                            label = stringResource(R.string.desktop_mode),
                            checked = activeTab.isDesktopMode,
                            onCheckedChange = { onToggleDesktopMode() }
                        )
                        SubtleSheetDivider()
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TextFields,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.text_zoom_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onAdjustTextZoom(-15) },
                                enabled = settings.textZoomPercent > 75,
                                modifier = Modifier.testTag("menu_zoom_out")
                            ) { Text("-") }
                            Text(
                                text = "${settings.textZoomPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(
                                onClick = { onAdjustTextZoom(15) },
                                enabled = settings.textZoomPercent < 175,
                                modifier = Modifier.testTag("menu_zoom_in")
                            ) { Text("+") }
                        }
                    }

                    SubtleSheetDivider()

                    SheetSwitchRow(
                        icon = Icons.Rounded.DarkMode,
                        label = stringResource(R.string.force_dark_web),
                        checked = settings.forceDarkWebContent,
                        onCheckedChange = onToggleForceDarkWeb
                    )
                }
            }

            // 5. Quick Direct / Proxy Switch + Extensions Row
            val isProxyOn = settings.proxyConfig.enabled
            val activeProtocolLabel = settings.proxyConfig.effectiveResumeMode.displayName
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDestination(ControlDestination.SETTINGS_NETWORK) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isProxyOn) Icons.Rounded.VpnLock else Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (isProxyOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.proxy_mode_menu_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isProxyOn) "${settings.proxyConfig.tunnelMode.displayName} active" else "Direct (tap to configure $activeProtocolLabel)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isProxyOn,
                            onCheckedChange = { onToggleDirectProxy() },
                            modifier = Modifier.testTag("menu_proxy_switch")
                        )
                    }
                    SubtleSheetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDestination(ControlDestination.SETTINGS_PRIVACY) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (settings.adBlockEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.ad_blocker_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (settings.adBlockEnabled) {
                                        "$totalBlockedCount blocked • Tap for Shield settings"
                                    } else {
                                        "Off • Tap switch to enable"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.adBlockEnabled,
                            onCheckedChange = onToggleAdBlock,
                            modifier = Modifier.testTag("menu_adblock_switch")
                        )
                    }
                    SubtleSheetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("menu_extensions_entry")
                            .clickable { onOpenDestination(ControlDestination.LIBRARY_EXTENSIONS) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.extensions_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = if (enabledExtensionsCount > 0) "$enabledExtensionsCount on" else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (enabledExtensionsCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 6. Primary Footer Entry: Settings & Shield
            val tunnelSummary = when (proxyStatus) {
                is ProxyStatus.Connected -> "${proxyStatus.modeLabel} • ${proxyStatus.latencyMs}ms"
                is ProxyStatus.BridgeReady -> "${proxyStatus.modeLabel} Ready"
                is ProxyStatus.SshConnected -> "SSH Tunnel Active"
                is ProxyStatus.Unreachable -> "Proxy Unreachable"
                else -> "Direct"
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("menu_settings_entry")
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenDestination(ControlDestination.SETTINGS_HOME) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_and_shield),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$tunnelSummary • $totalBlockedCount blocked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetIconAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                highlighted -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            maxLines = 1
        )
    }
}

@Composable
private fun LibraryTile(
    icon: ImageVector,
    label: String,
    testTag: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .height(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SheetRowAction(
    icon: ImageVector,
    label: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SheetSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SubtleSheetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    )
}

@Composable
fun FindInPageBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onNext: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.find_hint)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("find_in_page_input")
            )
            IconButton(onClick = { onNext(false) }) {
                Text("▲", color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { onNext(true) }) {
                Text("▼", color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onClose) {
                Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
