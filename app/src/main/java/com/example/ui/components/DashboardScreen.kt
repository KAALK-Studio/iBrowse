package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.BrowserExtension
import com.example.model.BrowserSettings
import com.example.model.ControlDestination
import com.example.model.DownloadItem
import com.example.model.HistoryEntry
import com.example.model.MemorySnapshot
import com.example.model.PrivacyStats
import com.example.model.ProxyConfig
import com.example.model.ProxyStatus
import com.example.model.SavedCredential
import com.example.model.SitePermissionEntry
import com.example.model.SitePermissionType
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.example.model.WebViewEngineInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.BrowserViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    destination: ControlDestination,
    activePageUrl: String,
    settings: BrowserSettings,
    sessionStats: PrivacyStats,
    proxyStatus: ProxyStatus,
    isTestingProxy: Boolean,
    memorySnapshot: MemorySnapshot,
    webViewEngineInfo: WebViewEngineInfo,
    bookmarks: List<BookmarkItem>,
    history: List<HistoryEntry>,
    credentials: List<SavedCredential>,
    downloads: List<DownloadItem>,
    sitePermissions: List<SitePermissionEntry>,
    extensions: List<BrowserExtension>,
    onSelectDestination: (ControlDestination) -> Unit,
    onNavigateBack: () -> Unit,
    onClose: () -> Unit,
    onNavigateUrl: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSaveCredential: (String, String, String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onAutofillCredential: (SavedCredential) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onApplyProxy: (ProxyConfig) -> Unit,
    onTestProxy: (ProxyConfig) -> Unit,
    onConnectSsh: (SshConfig) -> Unit,
    onDisconnectTunnel: () -> Unit,
    onTrimMemory: () -> Unit,
    onClearCacheOnly: () -> Unit,
    onClearCookiesOnly: () -> Unit,
    onPanicWipe: () -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenDownload: (DownloadItem) -> Unit,
    onUpdateSitePermission: (String, SitePermissionType, Boolean) -> Unit,
    onRemoveSitePermission: (String) -> Unit,
    onClearSitePermissions: () -> Unit,
    onToggleExtension: (String) -> Unit,
    onSaveCustomExtension: (String, String, String, String, String) -> Unit,
    onDeleteExtension: (String) -> Unit,
    filterRulesCount: Int = 0,
    isUpdatingFilters: Boolean = false,
    onUpdateFilterLists: () -> Unit = {}
) {
    BackHandler(onBack = onNavigateBack)

    val titleText = when (destination) {
        ControlDestination.SETTINGS_HOME -> stringResource(R.string.settings_title)
        ControlDestination.SETTINGS_NETWORK -> stringResource(R.string.tab_network)
        ControlDestination.SETTINGS_PRIVACY -> stringResource(R.string.tab_privacy)
        ControlDestination.SETTINGS_APPEARANCE -> stringResource(R.string.settings_cat_appearance_title)
        ControlDestination.SETTINGS_PERFORMANCE -> stringResource(R.string.settings_cat_performance_title)
        ControlDestination.SETTINGS_PERMISSIONS -> stringResource(R.string.tab_permissions)
        ControlDestination.LIBRARY_HISTORY -> stringResource(R.string.history_title)
        ControlDestination.LIBRARY_BOOKMARKS -> stringResource(R.string.bookmarks_title)
        ControlDestination.LIBRARY_DOWNLOADS -> stringResource(R.string.tab_downloads)
        ControlDestination.LIBRARY_PASSWORDS -> stringResource(R.string.passwords_title)
        ControlDestination.LIBRARY_EXTENSIONS -> stringResource(R.string.extensions_title)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Clean Minimal Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("dashboard_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
            }

            when (destination) {
                ControlDestination.SETTINGS_HOME -> SettingsHubHome(
                    settings = settings,
                    sessionStats = sessionStats,
                    proxyStatus = proxyStatus,
                    memorySnapshot = memorySnapshot,
                    sitePermissionsCount = sitePermissions.size,
                    enabledExtensionsCount = extensions.count { it.enabled },
                    onSelectDestination = onSelectDestination,
                    onUpdateSettings = onUpdateSettings
                )
                ControlDestination.SETTINGS_NETWORK -> NetworkTunnelSettingsPage(
                    settings = settings,
                    proxyStatus = proxyStatus,
                    isTestingProxy = isTestingProxy,
                    onApplyProxy = onApplyProxy,
                    onTestProxy = onTestProxy,
                    onConnectSsh = onConnectSsh,
                    onDisconnectTunnel = onDisconnectTunnel
                )
                ControlDestination.SETTINGS_PRIVACY -> PrivacyShieldSettingsPage(
                    settings = settings,
                    sessionStats = sessionStats,
                    filterRulesCount = filterRulesCount,
                    isUpdatingFilters = isUpdatingFilters,
                    onUpdateFilterLists = onUpdateFilterLists,
                    onUpdateSettings = onUpdateSettings
                )
                ControlDestination.SETTINGS_APPEARANCE -> AppearanceSettingsPage(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
                ControlDestination.SETTINGS_PERFORMANCE -> PerformanceDataSettingsPage(
                    settings = settings,
                    memorySnapshot = memorySnapshot,
                    webViewEngineInfo = webViewEngineInfo,
                    onUpdateSettings = onUpdateSettings,
                    onTrimMemory = onTrimMemory,
                    onClearCacheOnly = onClearCacheOnly,
                    onClearCookiesOnly = onClearCookiesOnly,
                    onPanicWipe = onPanicWipe
                )
                ControlDestination.SETTINGS_PERMISSIONS -> PermissionsTab(
                    sitePermissions = sitePermissions,
                    onUpdatePermission = onUpdateSitePermission,
                    onRemoveOrigin = onRemoveSitePermission,
                    onClearAll = onClearSitePermissions
                )
                ControlDestination.LIBRARY_HISTORY -> HistoryTab(
                    history = history,
                    onNavigateUrl = { url ->
                        onClose()
                        onNavigateUrl(url)
                    },
                    onDeleteItem = onDeleteHistoryItem,
                    onClearAll = onClearHistory
                )
                ControlDestination.LIBRARY_BOOKMARKS -> BookmarksTab(
                    bookmarks = bookmarks,
                    onNavigateUrl = { url ->
                        onClose()
                        onNavigateUrl(url)
                    },
                    onRemoveBookmark = onRemoveBookmark
                )
                ControlDestination.LIBRARY_DOWNLOADS -> DownloadsTab(
                    downloads = downloads,
                    onPause = onPauseDownload,
                    onResume = onResumeDownload,
                    onCancel = onCancelDownload,
                    onRemove = onRemoveDownload,
                    onOpen = onOpenDownload
                )
                ControlDestination.LIBRARY_PASSWORDS -> PasswordsTab(
                    activePageUrl = activePageUrl,
                    credentials = credentials,
                    onSaveCredential = onSaveCredential,
                    onDeleteCredential = onDeleteCredential,
                    onAutofillCredential = onAutofillCredential
                )
                ControlDestination.LIBRARY_EXTENSIONS -> ExtensionsTab(
                    extensions = extensions,
                    onToggleExtension = onToggleExtension,
                    onSaveCustomExtension = onSaveCustomExtension,
                    onDeleteExtension = onDeleteExtension
                )
            }
        }
    }
}

@Composable
private fun SettingsHubHome(
    settings: BrowserSettings,
    sessionStats: PrivacyStats,
    proxyStatus: ProxyStatus,
    memorySnapshot: MemorySnapshot,
    sitePermissionsCount: Int,
    enabledExtensionsCount: Int,
    onSelectDestination: (ControlDestination) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Prominent Settings Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.clear_input_cd), modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_search_input")
        )

        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            FilteredSettingsResults(
                query = q,
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onSelectDestination = onSelectDestination
            )
            return
        }

        // Compact Live Overview Strip
        val tunnelSummary = when (proxyStatus) {
            is ProxyStatus.Connected -> "${proxyStatus.modeLabel} • ${proxyStatus.latencyMs} ms"
            is ProxyStatus.BridgeReady -> "${proxyStatus.modeLabel} Ready"
            is ProxyStatus.SshConnected -> "SSH • ${proxyStatus.host}"
            is ProxyStatus.Unreachable -> "Unreachable"
            else -> "Direct"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatPill(tunnelSummary, stringResource(R.string.tunnel_mode_title), Modifier.weight(1.3f))
            StatPill(sessionStats.totalBlocked.toString(), "Blocked", Modifier.weight(0.9f))
            StatPill("${memorySnapshot.usedAppRamMb} MB", "Memory", Modifier.weight(1f))
        }

        // Clean Categorized Settings Cards
        val networkSubtitle = when (settings.proxyConfig.tunnelMode) {
            TunnelMode.DIRECT -> "Direct connection • ${stringResource(R.string.settings_cat_network_desc)}"
            TunnelMode.HTTP,
            TunnelMode.HTTPS,
            TunnelMode.FTP,
            TunnelMode.SOCKS5 -> "${settings.proxyConfig.tunnelMode.displayName} (${settings.proxyConfig.host}:${settings.proxyConfig.port})"
            TunnelMode.SSH_PROXY -> "SSH SOCKS5 (${settings.sshConfig.host.ifBlank { "unconfigured" }})"
            TunnelMode.V2RAY -> if (settings.proxyConfig.v2rayUseExternalCore) {
                "V2Ray external core (127.0.0.1:${settings.proxyConfig.v2rayCorePort})"
            } else {
                val host = com.example.proxy.V2RayUriParser.parse(settings.proxyConfig.v2rayShareUri)?.remark ?: "Direct server"
                "V2Ray Built-in ($host)"
            }
        }
        val privacySubtitle = buildString {
            append(
                when {
                    settings.adBlockEnabled && settings.aggressiveAdBlock -> "Aggressive Shield"
                    settings.adBlockEnabled -> "Shield On"
                    else -> "Shield Off"
                }
            )
            append(" • ")
            append(if (settings.blockPopups) "Pop-up Block" else "Standard")
        }
        val permissionsSubtitle = if (sitePermissionsCount == 0) {
            stringResource(R.string.permissions_subtitle)
        } else {
            "$sitePermissionsCount sites configured"
        }
        val appearanceSubtitle = "${settings.searchEngine.displayName} • Zoom ${settings.textZoomPercent}%"
        val performanceSubtitle = if (settings.autoHibernateTabs) {
            "Auto hibernation on • ${memorySnapshot.hibernatedTabCount} hibernated"
        } else {
            stringResource(R.string.settings_cat_performance_desc)
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsCategoryRow(
                    icon = Icons.Rounded.VpnLock,
                    title = stringResource(R.string.tab_network),
                    subtitle = networkSubtitle,
                    testTag = "settings_cat_network",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_NETWORK) }
                )
                SettingsDivider()
                SettingsCategoryRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.tab_privacy),
                    subtitle = privacySubtitle,
                    testTag = "settings_cat_privacy",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_PRIVACY) }
                )
                SettingsDivider()
                SettingsCategoryRow(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.tab_permissions),
                    subtitle = permissionsSubtitle,
                    testTag = "settings_cat_permissions",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_PERMISSIONS) }
                )
                SettingsDivider()
                SettingsCategoryRow(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.settings_cat_appearance_title),
                    subtitle = appearanceSubtitle,
                    testTag = "settings_cat_appearance",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_APPEARANCE) }
                )
                SettingsDivider()
                SettingsCategoryRow(
                    icon = Icons.Rounded.Memory,
                    title = stringResource(R.string.settings_cat_performance_title),
                    subtitle = performanceSubtitle,
                    testTag = "settings_cat_performance",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_PERFORMANCE) }
                )
                SettingsDivider()
                SettingsCategoryRow(
                    icon = Icons.Rounded.Extension,
                    title = stringResource(R.string.extensions_title),
                    subtitle = if (enabledExtensionsCount > 0) {
                        "$enabledExtensionsCount active • ${stringResource(R.string.extensions_subtitle)}"
                    } else {
                        stringResource(R.string.extensions_subtitle)
                    },
                    testTag = "settings_cat_extensions",
                    onClick = { onSelectDestination(ControlDestination.LIBRARY_EXTENSIONS) }
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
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

@Composable
private fun FilteredSettingsResults(
    query: String,
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSelectDestination: (ControlDestination) -> Unit
) {
    val matches = buildList<@Composable () -> Unit> {
        if ("proxy socks5 ssh tunnel vpn http https ftp v2ray".contains(query) || query.contains("proxy") || query.contains("socks") || query.contains("ssh") || query.contains("v2ray")) {
            add {
                SettingsCategoryRow(
                    icon = Icons.Rounded.VpnLock,
                    title = stringResource(R.string.tab_network),
                    subtitle = stringResource(R.string.settings_cat_network_desc),
                    testTag = "search_res_network",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_NETWORK) }
                )
            }
        }
        if ("extensions userscript script css js".contains(query) || query.contains("ext")) {
            add {
                SettingsCategoryRow(
                    icon = Icons.Rounded.Extension,
                    title = stringResource(R.string.extensions_title),
                    subtitle = stringResource(R.string.extensions_subtitle),
                    testTag = "search_res_extensions",
                    onClick = { onSelectDestination(ControlDestination.LIBRARY_EXTENSIONS) }
                )
            }
        }
        if ("ad block ads tracker popup aggressive filter list easylist persianblocker".contains(query) ||
            query.contains("ad") || query.contains("track") || query.contains("pop") || query.contains("filter")
        ) {
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.ad_blocker_title),
                        subtitle = stringResource(R.string.ad_blocker_desc),
                        checked = settings.adBlockEnabled,
                        testTag = "search_toggle_adblock",
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(adBlockEnabled = enabled) } }
                    )
                }
            }
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.aggressive_adblock_title),
                        subtitle = stringResource(R.string.aggressive_adblock_desc),
                        checked = settings.aggressiveAdBlock,
                        testTag = "search_toggle_aggressive_adblock",
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(aggressiveAdBlock = enabled) } }
                    )
                }
            }
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.block_popups_title),
                        subtitle = stringResource(R.string.block_popups_desc),
                        checked = settings.blockPopups,
                        testTag = "search_toggle_block_popups",
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(blockPopups = enabled) } }
                    )
                }
            }
        }
        if ("cookie banner popup third party".contains(query) || query.contains("cookie")) {
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.cookie_blocker_title),
                        subtitle = stringResource(R.string.cookie_blocker_desc),
                        checked = settings.blockThirdPartyCookies || settings.blockCookieBanners,
                        testTag = "search_toggle_cookie",
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(blockThirdPartyCookies = enabled, blockCookieBanners = enabled) }
                        }
                    )
                }
            }
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.strict_cookie_title),
                        subtitle = stringResource(R.string.strict_cookie_desc),
                        checked = settings.strictNoCookies,
                        testTag = "search_toggle_strict_cookie",
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(strictNoCookies = enabled) } }
                    )
                }
            }
        }
        if ("https safe browsing security phishing fingerprint history".contains(query)) {
            add {
                Box(modifier = Modifier.padding(14.dp)) {
                    SettingsToggleRow(
                        title = stringResource(R.string.safe_browsing_title),
                        subtitle = stringResource(R.string.safe_browsing_desc),
                        checked = settings.safeBrowsingEnabled,
                        testTag = "search_toggle_safebrowsing",
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(safeBrowsingEnabled = enabled) } }
                    )
                }
            }
        }
        if ("dark autoplay zoom search engine appearance".contains(query)) {
            add {
                SettingsCategoryRow(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.settings_cat_appearance_title),
                    subtitle = stringResource(R.string.settings_cat_appearance_desc),
                    testTag = "search_res_appearance",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_APPEARANCE) }
                )
            }
        }
        if ("ram memory cache hibernate gpu wipe".contains(query)) {
            add {
                SettingsCategoryRow(
                    icon = Icons.Rounded.Memory,
                    title = stringResource(R.string.settings_cat_performance_title),
                    subtitle = stringResource(R.string.settings_cat_performance_desc),
                    testTag = "search_res_performance",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_PERFORMANCE) }
                )
            }
        }
        if ("permission camera mic location".contains(query)) {
            add {
                SettingsCategoryRow(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.tab_permissions),
                    subtitle = stringResource(R.string.permissions_subtitle),
                    testTag = "search_res_permissions",
                    onClick = { onSelectDestination(ControlDestination.SETTINGS_PERMISSIONS) }
                )
            }
        }
    }

    if (matches.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.settings_no_matches),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                matches.forEachIndexed { idx, item ->
                    if (idx > 0) SettingsDivider()
                    item()
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    history: List<HistoryEntry>,
    onNavigateUrl: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(history, search) {
        if (search.isBlank()) history
        else history.filter {
            it.title.contains(search, ignoreCase = true) || it.url.contains(search, ignoreCase = true)
        }
    }
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search history…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                OutlinedButton(onClick = onClearAll, modifier = Modifier.testTag("clear_history_button")) {
                    Text(stringResource(R.string.clear_history))
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    Text("No browsing history", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { entry ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigateUrl(entry.url) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatter.format(Date(entry.visitedAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteItem(entry.id) }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.cancel), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksTab(
    bookmarks: List<BookmarkItem>,
    onNavigateUrl: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit
) {
    if (bookmarks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                Text("No bookmarks saved", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(bookmarks, key = { it.id }) { bookmark ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigateUrl(bookmark.url) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bookmark.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bookmark.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onRemoveBookmark(bookmark.id) }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.remove_bookmark), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordsTab(
    activePageUrl: String,
    credentials: List<SavedCredential>,
    onSaveCredential: (String, String, String) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onAutofillCredential: (SavedCredential) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showAddDialog by remember { mutableStateOf(false) }
    val activeDomain = remember(activePageUrl) {
        if (activePageUrl.isBlank()) "" else BrowserViewModel.extractDomainLabel(activePageUrl)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Encrypted locally with Android Keystore AES-256-GCM",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_credential_button")
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add")
            }
        }

        if (credentials.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    Text("No saved logins", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(credentials, key = { it.id }) { cred ->
                    var revealed by remember { mutableStateOf(false) }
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
                                Text(cred.domain, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                IconButton(onClick = { onDeleteCredential(cred.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, "Delete", modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = "User: ${cred.username}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (revealed) cred.password else "••••••••••••",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { revealed = !revealed }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle visibility",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(cred.password)) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy password", modifier = Modifier.size(16.dp))
                                }
                            }
                            if (activePageUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onAutofillCredential(cred) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Login, null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.autofill_password))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var domain by remember { mutableStateOf(activeDomain) }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(R.string.add_password)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = domain,
                        onValueChange = { domain = it },
                        label = { Text("Domain (e.g. github.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_domain_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username / Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_user_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("vault_pass_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCredential(domain, username, password)
                        showAddDialog = false
                    },
                    enabled = domain.isNotBlank() && username.isNotBlank() && password.isNotBlank()
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
