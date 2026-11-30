package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserTab
import com.example.model.ProxyStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.BrowserViewModel

@Composable
fun UnifiedOmniTabBar(
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    closedTabsCount: Int,
    proxyStatus: ProxyStatus,
    isProxyEnabled: Boolean,
    isAdBlockEnabled: Boolean = true,
    totalBlockedCount: Int,
    isTabStripExpanded: Boolean,
    isMinimized: Boolean,
    onExpandBar: () -> Unit,
    onOpenOmnibox: () -> Unit,
    onToggleTabStrip: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onReopenClosedTab: () -> Unit,
    onCycleTab: (Int) -> Unit,
    onToggleDirectProxy: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onReloadOrStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedContent(
            targetState = isMinimized && !activeTab.isHome,
            transitionSpec = {
                fadeIn(tween(140)) togetherWith fadeOut(tween(140))
            },
            label = "TopBarMinimize"
        ) { minimized ->
            if (minimized) {
                MinimizedTopStrip(
                    activeTab = activeTab,
                    tabCount = tabs.size,
                    proxyStatus = proxyStatus,
                    onClick = onExpandBar,
                    onCycleTab = onCycleTab
                )
            } else {
                FullTopBar(
                    tabs = tabs,
                    activeTab = activeTab,
                    proxyStatus = proxyStatus,
                    isProxyEnabled = isProxyEnabled,
                    isAdBlockEnabled = isAdBlockEnabled,
                    totalBlockedCount = totalBlockedCount,
                    isTabStripExpanded = isTabStripExpanded,
                    onOpenOmnibox = onOpenOmnibox,
                    onToggleTabStrip = onToggleTabStrip,
                    onCycleTab = onCycleTab,
                    onToggleDirectProxy = onToggleDirectProxy,
                    onOpenDashboard = onOpenDashboard,
                    onOpenMenu = onOpenMenu,
                    onBack = onBack,
                    onReloadOrStop = onReloadOrStop
                )
            }
        }

        AnimatedVisibility(
            visible = isTabStripExpanded && !isMinimized,
            enter = fadeIn(tween(140)) + expandVertically(tween(150)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(140))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "new_tab_chip") {
                        Surface(
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("strip_new_tab_button")
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onNewTab),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.new_tab),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.new_tab),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    item(key = "new_private_tab_chip") {
                        Surface(
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("strip_private_tab_button")
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onNewPrivateTab),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = stringResource(R.string.new_private_tab),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.private_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (closedTabsCount > 0) {
                        item(key = "reopen_closed_chip") {
                            Surface(
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("strip_reopen_closed_button")
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onReopenClosedTab),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restore,
                                        contentDescription = stringResource(R.string.reopen_closed_tab),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.reopen_closed_tab),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(tabs, key = { _, t -> t.id }) { index, tab ->
                        TabStripChip(
                            tab = tab,
                            index = index + 1,
                            isActive = tab.id == activeTab.id,
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) }
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun FullTopBar(
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    proxyStatus: ProxyStatus,
    isProxyEnabled: Boolean,
    isAdBlockEnabled: Boolean = true,
    totalBlockedCount: Int,
    isTabStripExpanded: Boolean,
    onOpenOmnibox: () -> Unit,
    onToggleTabStrip: () -> Unit,
    onCycleTab: (Int) -> Unit,
    onToggleDirectProxy: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onReloadOrStop: () -> Unit
) {
    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    val proxyColor = proxyDotColor(proxyStatus)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp)
                .testTag("unified_omni_capsule"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (activeTab.canGoBack) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Sleek Pill Address Capsule (Shield Status + Security Icon + Domain + Reload)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("address_bar_pill")
                    .clip(RoundedCornerShape(21.dp))
                    .pointerInput(tabs.size) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragAccumulated > 55f) onCycleTab(-1)
                                else if (dragAccumulated < -55f) onCycleTab(1)
                                dragAccumulated = 0f
                            },
                            onDragCancel = { dragAccumulated = 0f },
                            onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount }
                        )
                    }
                    .clickable(onClick = onOpenOmnibox),
                shape = RoundedCornerShape(21.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(start = 4.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Integrated Shield + Live Tunnel Dot
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenDashboard)
                            .testTag("shield_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = stringResource(R.string.shield_button_cd),
                                tint = when {
                                    !isAdBlockEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    totalBlockedCount > 0 -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(proxyColor)
                            )
                        }
                    }

                    if (activeTab.isIncognito) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(R.string.private_badge),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        val isHttps = activeTab.url.startsWith("https://", ignoreCase = true)
                        val isHttp = activeTab.url.startsWith("http://", ignoreCase = true)
                        Icon(
                            imageVector = when {
                                isHttps -> Icons.Rounded.Lock
                                isHttp -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.Public
                            },
                            contentDescription = null,
                            tint = when {
                                isHttps -> StatusConnected
                                isHttp -> StatusWarning
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Text(
                        text = if (activeTab.isHome) {
                            stringResource(R.string.search_or_url_hint)
                        } else {
                            BrowserViewModel.extractDomainLabel(activeTab.url)
                        },
                        style = if (activeTab.isHome) {
                            MaterialTheme.typography.bodyMedium
                        } else {
                            MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp
                            )
                        },
                        color = if (activeTab.isHome) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!activeTab.isHome) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onReloadOrStop),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = if (activeTab.isLoading) {
                                    stringResource(R.string.stop_cd)
                                } else {
                                    stringResource(R.string.reload_cd)
                                },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // Quick Direct <-> Proxy Toggle (Circular)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("quick_proxy_toggle_button")
                    .clip(CircleShape)
                    .clickable(onClick = onToggleDirectProxy),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (isProxyEnabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isProxyEnabled) Icons.Rounded.VpnLock else Icons.Rounded.Public,
                        contentDescription = stringResource(R.string.quick_proxy_toggle_cd),
                        tint = if (isProxyEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Circular Tab Counter Button
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("tabs_pill_button")
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTabStrip),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            if (isTabStripExpanded) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .border(
                            width = 1.6.dp,
                            color = if (isTabStripExpanded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tabs.size.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isTabStripExpanded) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Menu Button
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.menu_button_cd),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent
            )
        } else if (!activeTab.isHome) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            )
        }
    }
}

@Composable
private fun MinimizedTopStrip(
    activeTab: BrowserTab,
    tabCount: Int,
    proxyStatus: ProxyStatus,
    onClick: () -> Unit,
    onCycleTab: (Int) -> Unit
) {
    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    val statusColor = proxyDotColor(proxyStatus)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .testTag("minimized_omni_pill")
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragAccumulated > 50f) onCycleTab(-1)
                            else if (dragAccumulated < -50f) onCycleTab(1)
                            dragAccumulated = 0f
                        },
                        onDragCancel = { dragAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount }
                    )
                }
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = BrowserViewModel.extractDomainLabel(activeTab.url),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
            Text(
                text = " • $tabCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
    }
}

@Composable
private fun TabStripChip(
    tab: BrowserTab,
    index: Int,
    isActive: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(38.dp)
            .widthIn(min = 118.dp, max = 176.dp)
            .testTag("tab_chip_${tab.id}")
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (tab.isIncognito) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = stringResource(R.string.private_badge),
                    tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
            } else if (tab.isHibernated) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Text(
                    text = index.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = tab.title.ifBlank {
                    if (tab.url.isBlank()) "New Tab" else BrowserViewModel.extractDomainLabel(tab.url)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("close_tab_${tab.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_tab_cd),
                    tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun proxyDotColor(status: ProxyStatus): Color {
    return when (status) {
        is ProxyStatus.Connected, is ProxyStatus.SshConnected -> StatusConnected
        is ProxyStatus.BridgeReady, is ProxyStatus.SshConnecting -> MaterialTheme.colorScheme.primary
        is ProxyStatus.Unreachable -> StatusWarning
        is ProxyStatus.Error -> StatusError
        is ProxyStatus.Direct -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
}
