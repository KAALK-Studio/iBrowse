package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.BrowserSettings
import com.example.model.HistoryEntry
import com.example.model.MemorySnapshot
import com.example.model.PrivacyStats
import com.example.model.ProxyConfig
import com.example.model.ProxyPreset
import com.example.model.ProxyStatus
import com.example.model.SavedCredential
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.viewmodel.BrowserViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    selectedTabIndex: Int,
    activePageUrl: String,
    settings: BrowserSettings,
    sessionStats: PrivacyStats,
    proxyStatus: ProxyStatus,
    isTestingProxy: Boolean,
    memorySnapshot: MemorySnapshot,
    bookmarks: List<BookmarkItem>,
    history: List<HistoryEntry>,
    credentials: List<SavedCredential>,
    onSelectTabIndex: (Int) -> Unit,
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
    onPanicWipe: () -> Unit
) {
    BackHandler(onBack = onClose)

    val tabs = listOf(
        stringResource(R.string.tab_network),
        stringResource(R.string.tab_privacy),
        stringResource(R.string.tab_history),
        stringResource(R.string.tab_bookmarks),
        stringResource(R.string.tab_passwords)
    )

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("dashboard_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.dashboard_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { onSelectTabIndex(idx) },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            when (selectedTabIndex.coerceIn(0, tabs.lastIndex)) {
                0 -> NetworkTunnelTab(
                    settings = settings,
                    proxyStatus = proxyStatus,
                    isTestingProxy = isTestingProxy,
                    onApplyProxy = onApplyProxy,
                    onTestProxy = onTestProxy,
                    onConnectSsh = onConnectSsh,
                    onDisconnectTunnel = onDisconnectTunnel
                )
                1 -> ShieldAndRamTab(
                    settings = settings,
                    sessionStats = sessionStats,
                    memorySnapshot = memorySnapshot,
                    onUpdateSettings = onUpdateSettings,
                    onTrimMemory = onTrimMemory,
                    onPanicWipe = onPanicWipe
                )
                2 -> HistoryTab(
                    history = history,
                    onNavigateUrl = { url ->
                        onClose()
                        onNavigateUrl(url)
                    },
                    onDeleteItem = onDeleteHistoryItem,
                    onClearAll = onClearHistory
                )
                3 -> BookmarksTab(
                    bookmarks = bookmarks,
                    onNavigateUrl = { url ->
                        onClose()
                        onNavigateUrl(url)
                    },
                    onRemoveBookmark = onRemoveBookmark
                )
                4 -> PasswordsTab(
                    activePageUrl = activePageUrl,
                    credentials = credentials,
                    onSaveCredential = onSaveCredential,
                    onDeleteCredential = onDeleteCredential,
                    onAutofillCredential = onAutofillCredential
                )
            }
        }
    }
}

@Composable
private fun NetworkTunnelTab(
    settings: BrowserSettings,
    proxyStatus: ProxyStatus,
    isTestingProxy: Boolean,
    onApplyProxy: (ProxyConfig) -> Unit,
    onTestProxy: (ProxyConfig) -> Unit,
    onConnectSsh: (SshConfig) -> Unit,
    onDisconnectTunnel: () -> Unit
) {
    var tunnelMode by remember(settings.proxyConfig.tunnelMode) {
        mutableStateOf(settings.proxyConfig.tunnelMode)
    }

    // SOCKS5 draft state
    var hostInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.host) }
    var portInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.port.toString()) }
    var userInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.username) }
    var passInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.password) }

    // SSH + ProxyJump draft state
    var sshHost by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.host) }
    var sshPort by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.port.toString()) }
    var sshUser by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.username) }
    var sshPass by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.password) }
    var sshKey by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.privateKeyPem) }

    var jumpEnabled by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.jumpEnabled) }
    var jumpHost by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.jumpHost) }
    var jumpPort by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.jumpPort.toString()) }
    var jumpUser by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.jumpUsername) }
    var jumpPass by remember(settings.sshConfig) { mutableStateOf(settings.sshConfig.jumpPassword) }

    fun draftProxyConfig(mode: TunnelMode = tunnelMode): ProxyConfig {
        val parsedPort = portInput.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 1080
        return settings.proxyConfig.copy(
            tunnelMode = mode,
            host = hostInput.trim().ifEmpty { "127.0.0.1" },
            port = parsedPort,
            username = userInput.trim(),
            password = passInput
        )
    }

    fun draftSshConfig(): SshConfig = SshConfig(
        host = sshHost.trim(),
        port = sshPort.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 22,
        username = sshUser.trim(),
        password = sshPass,
        privateKeyPem = sshKey.trim(),
        jumpEnabled = jumpEnabled,
        jumpHost = jumpHost.trim(),
        jumpPort = jumpPort.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 22,
        jumpUsername = jumpUser.trim(),
        jumpPassword = jumpPass
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Tunnel Mode Picker
        Text(
            text = stringResource(R.string.tunnel_mode_title),
            style = MaterialTheme.typography.titleMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modes = listOf(
                TunnelMode.DIRECT to stringResource(R.string.mode_direct),
                TunnelMode.SOCKS5 to stringResource(R.string.mode_socks5),
                TunnelMode.SSH_PROXY to stringResource(R.string.mode_ssh)
            )
            modes.forEach { (mode, label) ->
                FilterChip(
                    selected = tunnelMode == mode,
                    onClick = {
                        tunnelMode = mode
                        if (mode == TunnelMode.DIRECT) {
                            onDisconnectTunnel()
                        } else if (mode == TunnelMode.SOCKS5) {
                            onApplyProxy(draftProxyConfig(TunnelMode.SOCKS5))
                        }
                    },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Live Status Banner
        val (statusText, statusColor) = when (proxyStatus) {
            is ProxyStatus.Connected ->
                "${stringResource(R.string.socks5_status_active)} • ${proxyStatus.latencyMs} ms" to StatusConnected
            is ProxyStatus.BridgeReady ->
                "${stringResource(R.string.socks5_status_ready)} (${proxyStatus.targetHost}:${proxyStatus.targetPort})" to MaterialTheme.colorScheme.primary
            is ProxyStatus.Unreachable ->
                "${stringResource(R.string.socks5_status_unreachable)}: ${proxyStatus.reason}" to StatusWarning
            is ProxyStatus.SshConnecting ->
                (if (proxyStatus.viaJump) "Connecting SSH via ProxyJump to ${proxyStatus.host}…" else "Connecting SSH to ${proxyStatus.host}…") to MaterialTheme.colorScheme.primary
            is ProxyStatus.SshConnected -> {
                val jumpPart = proxyStatus.jumpHost?.let { " via $it" }.orEmpty()
                "SSH Connected (${proxyStatus.host}:${proxyStatus.port}$jumpPart) • Local SOCKS5: 127.0.0.1:${proxyStatus.localSocksPort}" to StatusConnected
            }
            is ProxyStatus.Error -> proxyStatus.message to StatusError
            is ProxyStatus.Direct -> stringResource(R.string.socks5_status_direct) to MaterialTheme.colorScheme.onSurfaceVariant
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
            }
        }

        if (tunnelMode == TunnelMode.SOCKS5) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.VpnLock, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(stringResource(R.string.socks5_section_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.socks5_enable_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(ProxyPreset.entries.filter { it != ProxyPreset.CUSTOM }) { preset ->
                            FilterChip(
                                selected = hostInput == preset.host && portInput == preset.port.toString(),
                                onClick = {
                                    hostInput = preset.host
                                    portInput = preset.port.toString()
                                },
                                label = { Text(preset.label, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text(stringResource(R.string.socks5_host_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(2f).testTag("socks5_host_input"),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter { c -> c.isDigit() }.take(5) },
                            label = { Text(stringResource(R.string.socks5_port_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("socks5_port_input"),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text(stringResource(R.string.socks5_user_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("socks5_user_input")
                        )
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text(stringResource(R.string.socks5_pass_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).testTag("socks5_pass_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onTestProxy(draftProxyConfig(TunnelMode.SOCKS5)) },
                            enabled = !isTestingProxy,
                            modifier = Modifier.weight(1f).testTag("socks5_test_button")
                        ) {
                            if (isTestingProxy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(stringResource(R.string.socks5_test_btn))
                            }
                        }
                        Button(
                            onClick = { onApplyProxy(draftProxyConfig(TunnelMode.SOCKS5)) },
                            modifier = Modifier.weight(1f).testTag("socks5_apply_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.socks5_apply_btn))
                        }
                    }
                }
            }
        }

        if (tunnelMode == TunnelMode.SSH_PROXY) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(stringResource(R.string.ssh_section_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.ssh_section_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sshHost,
                            onValueChange = { sshHost = it },
                            label = { Text(stringResource(R.string.ssh_host_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(2f).testTag("ssh_host_input"),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        OutlinedTextField(
                            value = sshPort,
                            onValueChange = { sshPort = it.filter { c -> c.isDigit() }.take(5) },
                            label = { Text(stringResource(R.string.ssh_port_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("ssh_port_input"),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sshUser,
                            onValueChange = { sshUser = it },
                            label = { Text(stringResource(R.string.ssh_user_label)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("ssh_user_input")
                        )
                        OutlinedTextField(
                            value = sshPass,
                            onValueChange = { sshPass = it },
                            label = { Text(stringResource(R.string.ssh_pass_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f).testTag("ssh_pass_input")
                        )
                    }

                    OutlinedTextField(
                        value = sshKey,
                        onValueChange = { sshKey = it },
                        label = { Text(stringResource(R.string.ssh_key_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("ssh_key_input"),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.ssh_jump_enable),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                        )
                        Switch(
                            checked = jumpEnabled,
                            onCheckedChange = { jumpEnabled = it },
                            modifier = Modifier.testTag("ssh_jump_switch")
                        )
                    }

                    if (jumpEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = jumpHost,
                                onValueChange = { jumpHost = it },
                                label = { Text(stringResource(R.string.ssh_jump_host_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(2f).testTag("ssh_jump_host_input"),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            OutlinedTextField(
                                value = jumpPort,
                                onValueChange = { jumpPort = it.filter { c -> c.isDigit() }.take(5) },
                                label = { Text(stringResource(R.string.ssh_jump_port_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = jumpUser,
                                onValueChange = { jumpUser = it },
                                label = { Text(stringResource(R.string.ssh_jump_user_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = jumpPass,
                                onValueChange = { jumpPass = it },
                                label = { Text(stringResource(R.string.ssh_jump_pass_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (proxyStatus is ProxyStatus.SshConnected) {
                            OutlinedButton(
                                onClick = onDisconnectTunnel,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.ssh_disconnect_btn))
                            }
                        }
                        Button(
                            onClick = { onConnectSsh(draftSshConfig()) },
                            enabled = !isTestingProxy && sshHost.isNotBlank() && sshUser.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("ssh_connect_button")
                        ) {
                            if (isTestingProxy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(stringResource(R.string.ssh_connect_btn))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShieldAndRamTab(
    settings: BrowserSettings,
    sessionStats: PrivacyStats,
    memorySnapshot: MemorySnapshot,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onTrimMemory: () -> Unit,
    onPanicWipe: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatChip(sessionStats.adsBlocked.toString(), stringResource(R.string.blocked_ads_label), Modifier.weight(1f))
            StatChip(sessionStats.trackersBlocked.toString(), stringResource(R.string.blocked_trackers_label), Modifier.weight(1f))
            StatChip(sessionStats.trackingParamsStripped.toString(), stringResource(R.string.blocked_params_label), Modifier.weight(1f))
            StatChip(memorySnapshot.hibernatedTabCount.toString(), stringResource(R.string.hibernated_tabs_label), Modifier.weight(1f))
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShieldToggleRow(
                    title = stringResource(R.string.ad_blocker_title),
                    subtitle = stringResource(R.string.ad_blocker_desc),
                    checked = settings.adBlockEnabled,
                    testTag = "toggle_ad_blocker",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(adBlockEnabled = enabled) } }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.cookie_blocker_title),
                    subtitle = stringResource(R.string.cookie_blocker_desc),
                    checked = settings.blockThirdPartyCookies || settings.blockCookieBanners,
                    testTag = "toggle_cookie_blocker",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(blockThirdPartyCookies = enabled, blockCookieBanners = enabled) }
                    }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.strict_cookie_title),
                    subtitle = stringResource(R.string.strict_cookie_desc),
                    checked = settings.strictNoCookies,
                    testTag = "toggle_strict_cookies",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(strictNoCookies = enabled) } }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.https_only_title),
                    subtitle = stringResource(R.string.https_only_desc),
                    checked = settings.httpsUpgradeEnabled,
                    testTag = "toggle_https_upgrade",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(httpsUpgradeEnabled = enabled, stripTrackingParams = enabled) }
                    }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.fingerprint_shield_title),
                    subtitle = stringResource(R.string.fingerprint_shield_desc),
                    checked = settings.antiFingerprintEnabled,
                    testTag = "toggle_anti_fingerprint",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(antiFingerprintEnabled = enabled) } }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.save_history_title),
                    subtitle = stringResource(R.string.save_history_desc),
                    checked = settings.saveHistoryEnabled,
                    testTag = "toggle_save_history",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(saveHistoryEnabled = enabled) } }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.resource_section_title), style = MaterialTheme.typography.titleMedium)
                }

                val ramRatio = if (memorySnapshot.maxAppRamMb > 0) {
                    (memorySnapshot.usedAppRamMb.toFloat() / memorySnapshot.maxAppRamMb.toFloat()).coerceIn(0.05f, 1f)
                } else 0.1f

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Active engines: ${memorySnapshot.activeWebViewCount} | Hibernated: ${memorySnapshot.hibernatedTabCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${memorySnapshot.usedAppRamMb} / ${memorySnapshot.maxAppRamMb} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ramRatio },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                    )
                }

                ShieldToggleRow(
                    title = stringResource(R.string.hibernation_title),
                    subtitle = stringResource(R.string.hibernation_desc),
                    checked = settings.autoHibernateTabs,
                    testTag = "toggle_auto_hibernate",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoHibernateTabs = enabled) } }
                )
                ShieldToggleRow(
                    title = stringResource(R.string.lite_mode_title),
                    subtitle = stringResource(R.string.lite_mode_desc),
                    checked = settings.ecoGpuMode,
                    testTag = "toggle_eco_gpu",
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(ecoGpuMode = enabled) } }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onTrimMemory,
                        modifier = Modifier.weight(1f).testTag("ram_trim_button")
                    ) {
                        Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ram_trim_btn))
                    }
                    Button(
                        onClick = onPanicWipe,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.weight(1f).testTag("panic_wipe_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.panic_wipe_btn), maxLines = 1)
                    }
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onNavigateUrl(entry.url) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onNavigateUrl(bookmark.url) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.passwords_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    "Encrypted locally with Android Keystore AES-256-GCM",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(credentials, key = { it.id }) { cred ->
                    var revealed by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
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

@Composable
private fun StatChip(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShieldToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
