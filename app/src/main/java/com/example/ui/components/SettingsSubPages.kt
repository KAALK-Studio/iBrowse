package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BrowserSettings
import com.example.model.MemorySnapshot
import com.example.model.PrivacyStats
import com.example.model.ProxyConfig
import com.example.model.ProxyPreset
import com.example.model.ProxyStatus
import com.example.model.SearchEngine
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.example.model.WebViewEngineInfo
import com.example.proxy.V2RayUriParser
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning

@Composable
fun NetworkTunnelSettingsPage(
    settings: BrowserSettings,
    proxyStatus: ProxyStatus,
    isTestingProxy: Boolean,
    onApplyProxy: (ProxyConfig) -> Unit,
    onTestProxy: (ProxyConfig) -> Unit,
    onConnectSsh: (SshConfig) -> Unit,
    onDisconnectTunnel: () -> Unit
) {
    val isProxySelected = settings.proxyConfig.tunnelMode != TunnelMode.DIRECT
    var proxyMasterEnabled by remember(settings.proxyConfig.tunnelMode) {
        mutableStateOf(isProxySelected)
    }
    var selectedProtocol by remember(settings.proxyConfig.tunnelMode, settings.proxyConfig.lastProxyMode) {
        mutableStateOf(
            if (settings.proxyConfig.tunnelMode != TunnelMode.DIRECT) {
                settings.proxyConfig.tunnelMode
            } else {
                settings.proxyConfig.effectiveResumeMode
            }
        )
    }

    var hostInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.host) }
    var portInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.port.toString()) }
    var userInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.username) }
    var passInput by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.password) }

    var v2rayCorePortInput by remember(settings.proxyConfig) {
        mutableStateOf(settings.proxyConfig.v2rayCorePort.toString())
    }
    var v2rayUseHttpCore by remember(settings.proxyConfig) {
        mutableStateOf(settings.proxyConfig.v2rayUseHttpCore)
    }
    var v2rayUseExternalCore by remember(settings.proxyConfig) {
        mutableStateOf(settings.proxyConfig.v2rayUseExternalCore)
    }
    var v2rayShareUriInput by remember(settings.proxyConfig) {
        mutableStateOf(settings.proxyConfig.v2rayShareUri)
    }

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

    fun draftProxyConfig(mode: TunnelMode = selectedProtocol): ProxyConfig {
        val fallbackPort = mode.defaultPort.takeIf { it > 0 } ?: 1080
        val parsedPort = portInput.trim().toIntOrNull()?.coerceIn(1, 65535) ?: fallbackPort
        val parsedV2RayPort = v2rayCorePortInput.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 10808
        return settings.proxyConfig.copy(
            tunnelMode = mode,
            lastProxyMode = if (mode != TunnelMode.DIRECT) mode else selectedProtocol,
            host = hostInput.trim().ifEmpty { "127.0.0.1" },
            port = parsedPort,
            username = userInput.trim(),
            password = passInput,
            v2rayCorePort = parsedV2RayPort,
            v2rayUseHttpCore = v2rayUseHttpCore,
            v2rayUseExternalCore = v2rayUseExternalCore,
            v2rayShareUri = v2rayShareUriInput.trim()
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
        val (statusText, statusColor) = when (proxyStatus) {
            is ProxyStatus.Connected ->
                "${proxyStatus.modeLabel} Connected • ${proxyStatus.latencyMs} ms" to StatusConnected
            is ProxyStatus.BridgeReady ->
                "${proxyStatus.modeLabel} Ready (${proxyStatus.targetHost}:${proxyStatus.targetPort})" to MaterialTheme.colorScheme.primary
            is ProxyStatus.Unreachable ->
                "${stringResource(R.string.socks5_status_unreachable)}: ${proxyStatus.reason}" to StatusWarning
            is ProxyStatus.SshConnecting ->
                (if (proxyStatus.viaJump) "Connecting SSH via Relay to ${proxyStatus.host}…" else "Connecting SSH to ${proxyStatus.host}…") to MaterialTheme.colorScheme.primary
            is ProxyStatus.SshConnected -> {
                val jumpPart = proxyStatus.jumpHost?.let { " via $it" }.orEmpty()
                "SSH Connected (${proxyStatus.host}:${proxyStatus.port}$jumpPart) • 127.0.0.1:${proxyStatus.localSocksPort}" to StatusConnected
            }
            is ProxyStatus.Error -> proxyStatus.message to StatusError
            is ProxyStatus.Direct -> stringResource(R.string.socks5_status_direct) to MaterialTheme.colorScheme.onSurfaceVariant
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Full-width rounded box to switch cleanly between Direct and Proxy
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SegmentToggleOption(
                    label = stringResource(R.string.mode_direct),
                    icon = Icons.Rounded.Public,
                    selected = !proxyMasterEnabled,
                    testTag = "tunnel_mode_direct",
                    onClick = {
                        proxyMasterEnabled = false
                        onDisconnectTunnel()
                    },
                    modifier = Modifier.weight(1f)
                )
                SegmentToggleOption(
                    label = stringResource(R.string.mode_proxy),
                    icon = Icons.Rounded.VpnLock,
                    selected = proxyMasterEnabled,
                    testTag = "tunnel_mode_proxy",
                    onClick = {
                        proxyMasterEnabled = true
                        if (selectedProtocol != TunnelMode.SSH_PROXY) {
                            onApplyProxy(draftProxyConfig(selectedProtocol))
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!proxyMasterEnabled) {
            SettingsSectionCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.proxy_direct_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Protocol Picker (progressive disclosure: pick protocol first, then only its settings appear)
            val proxyProtocols = listOf(
                TunnelMode.HTTP,
                TunnelMode.HTTPS,
                TunnelMode.FTP,
                TunnelMode.SOCKS5,
                TunnelMode.SSH_PROXY,
                TunnelMode.V2RAY
            )
            SettingsSectionCard(title = stringResource(R.string.proxy_protocol_label)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    proxyProtocols.chunked(3).forEach { rowProtocols ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowProtocols.forEach { protocol ->
                                val isSelected = selectedProtocol == protocol
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .testTag("protocol_${protocol.name.lowercase()}")
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedProtocol = protocol
                                            val standardDefaults = setOf("8080", "443", "2121", "1080", "9050", "10808", "22")
                                            if (protocol.defaultPort > 0 && (portInput.isBlank() || portInput in standardDefaults)) {
                                                portInput = protocol.defaultPort.toString()
                                            }
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                        Text(
                                            text = protocol.displayName,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (selectedProtocol) {
                TunnelMode.HTTP,
                TunnelMode.HTTPS,
                TunnelMode.FTP,
                TunnelMode.SOCKS5 -> {
                    SettingsSectionCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.VpnLock, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "${selectedProtocol.displayName} Proxy",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (selectedProtocol == TunnelMode.SOCKS5) {
                                        stringResource(R.string.socks5_enable_desc)
                                    } else {
                                        "Routes browser traffic through upstream ${selectedProtocol.displayName} proxy"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (selectedProtocol == TunnelMode.SOCKS5) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                items(ProxyPreset.entries.filter {
                                    it == ProxyPreset.DEFAULT_LOCAL || it == ProxyPreset.TOR_ORBOT
                                }) { preset ->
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
                                onClick = { onTestProxy(draftProxyConfig(selectedProtocol)) },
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
                                onClick = { onApplyProxy(draftProxyConfig(selectedProtocol)) },
                                modifier = Modifier.weight(1f).testTag("socks5_apply_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.socks5_apply_btn))
                            }
                        }
                    }
                }

                TunnelMode.SSH_PROXY -> {
                    SettingsSectionCard {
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

                        SettingsDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.ssh_relay_enable),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            Switch(
                                checked = jumpEnabled,
                                onCheckedChange = { jumpEnabled = it },
                                modifier = Modifier.testTag("ssh_jump_switch")
                            )
                        }

                        AnimatedVisibility(visible = jumpEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                TunnelMode.V2RAY -> {
                    val parsedEndpoint = remember(v2rayShareUriInput) {
                        V2RayUriParser.parse(v2rayShareUriInput)
                    }
                    SettingsSectionCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.VpnLock, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(stringResource(R.string.v2ray_section_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.v2ray_section_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !v2rayUseExternalCore,
                                onClick = { v2rayUseExternalCore = false },
                                label = { Text(stringResource(R.string.v2ray_builtin_direct_chip)) },
                                modifier = Modifier.testTag("v2ray_mode_builtin")
                            )
                            FilterChip(
                                selected = v2rayUseExternalCore,
                                onClick = { v2rayUseExternalCore = true },
                                label = { Text(stringResource(R.string.v2ray_external_core_chip)) },
                                modifier = Modifier.testTag("v2ray_mode_external")
                            )
                        }

                        if (!v2rayUseExternalCore) {
                            OutlinedTextField(
                                value = v2rayShareUriInput,
                                onValueChange = { v2rayShareUriInput = it },
                                label = { Text(stringResource(R.string.v2ray_share_uri_label)) },
                                placeholder = { Text("vless://… / vmess://… / trojan://… / ss://…") },
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("v2ray_uri_input"),
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                            )

                            if (parsedEndpoint != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "${parsedEndpoint.scheme} • ${parsedEndpoint.remark} (${parsedEndpoint.host}:${parsedEndpoint.port}, ${parsedEndpoint.network}/${parsedEndpoint.security})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            } else if (v2rayShareUriInput.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.v2ray_invalid_uri_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusWarning
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = v2rayCorePortInput,
                                    onValueChange = { v2rayCorePortInput = it.filter { c -> c.isDigit() }.take(5) },
                                    label = { Text(stringResource(R.string.v2ray_core_port_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f).testTag("v2ray_port_input"),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                FilterChip(
                                    selected = !v2rayUseHttpCore,
                                    onClick = { v2rayUseHttpCore = false },
                                    label = { Text("SOCKS5") }
                                )
                                FilterChip(
                                    selected = v2rayUseHttpCore,
                                    onClick = { v2rayUseHttpCore = true },
                                    label = { Text("HTTP") }
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.v2ray_auto_reconnect_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onTestProxy(draftProxyConfig(TunnelMode.V2RAY)) },
                                enabled = !isTestingProxy,
                                modifier = Modifier.weight(1f).testTag("v2ray_test_button")
                            ) {
                                if (isTestingProxy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(stringResource(R.string.socks5_test_btn))
                                }
                            }
                            Button(
                                onClick = { onApplyProxy(draftProxyConfig(TunnelMode.V2RAY)) },
                                enabled = v2rayUseExternalCore || parsedEndpoint != null,
                                modifier = Modifier.weight(1f).testTag("v2ray_apply_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.v2ray_connect_btn))
                            }
                        }
                    }
                }

                TunnelMode.DIRECT -> Unit
            }
        }
    }
}

@Composable
private fun SegmentToggleOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PrivacyShieldSettingsPage(
    settings: BrowserSettings,
    sessionStats: PrivacyStats,
    filterRulesCount: Int = 0,
    isUpdatingFilters: Boolean = false,
    onUpdateFilterLists: () -> Unit = {},
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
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
            StatPill(sessionStats.adsBlocked.toString(), stringResource(R.string.blocked_ads_label), Modifier.weight(1f))
            StatPill(sessionStats.trackersBlocked.toString(), stringResource(R.string.blocked_trackers_label), Modifier.weight(1f))
            StatPill(sessionStats.trackingParamsStripped.toString(), stringResource(R.string.blocked_params_label), Modifier.weight(1f))
        }

        SettingsSectionCard(title = "Content & Tracking Protection") {
            SettingsToggleRow(
                title = stringResource(R.string.ad_blocker_title),
                subtitle = stringResource(R.string.ad_blocker_desc),
                checked = settings.adBlockEnabled,
                testTag = "toggle_ad_blocker",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(adBlockEnabled = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.aggressive_adblock_title),
                subtitle = stringResource(R.string.aggressive_adblock_desc),
                checked = settings.aggressiveAdBlock,
                testTag = "toggle_aggressive_ad_blocker",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(aggressiveAdBlock = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.block_popups_title),
                subtitle = stringResource(R.string.block_popups_desc),
                checked = settings.blockPopups,
                testTag = "toggle_block_popups",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(blockPopups = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.cookie_blocker_title),
                subtitle = stringResource(R.string.cookie_blocker_desc),
                checked = settings.blockThirdPartyCookies || settings.blockCookieBanners,
                testTag = "toggle_cookie_blocker",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(blockThirdPartyCookies = enabled, blockCookieBanners = enabled) }
                }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.strict_cookie_title),
                subtitle = stringResource(R.string.strict_cookie_desc),
                checked = settings.strictNoCookies,
                testTag = "toggle_strict_cookies",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(strictNoCookies = enabled) } }
            )
        }

        SettingsSectionCard(title = stringResource(R.string.filter_lists_title)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "$filterRulesCount active block rules",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Built-in + Peter Lowe, HaGeZi & PersianBlocker",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onUpdateFilterLists,
                    enabled = !isUpdatingFilters,
                    modifier = Modifier.testTag("update_filters_button")
                ) {
                    if (isUpdatingFilters) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.filter_lists_update_btn))
                    }
                }
            }
        }

        SettingsSectionCard(title = "Transport & Browser Security") {
            SettingsToggleRow(
                title = stringResource(R.string.https_only_title),
                subtitle = stringResource(R.string.https_only_desc),
                checked = settings.httpsUpgradeEnabled,
                testTag = "toggle_https_upgrade",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(httpsUpgradeEnabled = enabled, stripTrackingParams = enabled) }
                }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.safe_browsing_title),
                subtitle = stringResource(R.string.safe_browsing_desc),
                checked = settings.safeBrowsingEnabled,
                testTag = "toggle_safe_browsing",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(safeBrowsingEnabled = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.fingerprint_shield_title),
                subtitle = stringResource(R.string.fingerprint_shield_desc),
                checked = settings.antiFingerprintEnabled,
                testTag = "toggle_anti_fingerprint",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(antiFingerprintEnabled = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.save_history_title),
                subtitle = stringResource(R.string.save_history_desc),
                checked = settings.saveHistoryEnabled,
                testTag = "toggle_save_history",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(saveHistoryEnabled = enabled) } }
            )
        }
    }
}

@Composable
fun AppearanceSettingsPage(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSectionCard(title = stringResource(R.string.search_engine_title)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchEngine.entries) { engine ->
                    FilterChip(
                        selected = settings.searchEngine == engine,
                        onClick = { onUpdateSettings { it.copy(searchEngine = engine) } },
                        label = { Text(engine.displayName) }
                    )
                }
            }
        }

        SettingsSectionCard(title = "Reading & Web Display") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.text_zoom_label),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                    )
                    Text(
                        text = "Default web font scaling (${settings.textZoomPercent}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            onUpdateSettings {
                                it.copy(textZoomPercent = (it.textZoomPercent - 15).coerceIn(75, 175))
                            }
                        },
                        enabled = settings.textZoomPercent > 75
                    ) { Text("-") }
                    Text(
                        text = "${settings.textZoomPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = {
                            onUpdateSettings {
                                it.copy(textZoomPercent = (it.textZoomPercent + 15).coerceIn(75, 175))
                            }
                        },
                        enabled = settings.textZoomPercent < 175
                    ) { Text("+") }
                }
            }
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.force_dark_web),
                subtitle = "Apply dark theme rendering to light web pages",
                checked = settings.forceDarkWebContent,
                testTag = "toggle_force_dark_web",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(forceDarkWebContent = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.block_autoplay_title),
                subtitle = stringResource(R.string.block_autoplay_desc),
                checked = settings.blockAutoplay,
                testTag = "toggle_block_autoplay",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(blockAutoplay = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.restore_tabs_title),
                subtitle = stringResource(R.string.restore_tabs_desc),
                checked = settings.restoreTabsOnLaunch,
                testTag = "toggle_restore_tabs",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(restoreTabsOnLaunch = enabled) } }
            )
        }
    }
}

@Composable
fun PerformanceDataSettingsPage(
    settings: BrowserSettings,
    memorySnapshot: MemorySnapshot,
    webViewEngineInfo: WebViewEngineInfo,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onTrimMemory: () -> Unit,
    onClearCacheOnly: () -> Unit,
    onClearCookiesOnly: () -> Unit,
    onPanicWipe: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSectionCard {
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
                        text = "Active engines: ${memorySnapshot.activeWebViewCount} • Hibernated: ${memorySnapshot.hibernatedTabCount}",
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

            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.hibernation_title),
                subtitle = stringResource(R.string.hibernation_desc),
                checked = settings.autoHibernateTabs,
                testTag = "toggle_auto_hibernate",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoHibernateTabs = enabled) } }
            )
            SettingsDivider()
            SettingsToggleRow(
                title = stringResource(R.string.lite_mode_title),
                subtitle = stringResource(R.string.lite_mode_desc),
                checked = settings.ecoGpuMode,
                testTag = "toggle_eco_gpu",
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(ecoGpuMode = enabled) } }
            )
        }

        SettingsSectionCard(title = "Storage & Data Wipe") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onClearCacheOnly,
                    modifier = Modifier.weight(1f).testTag("clear_cache_button")
                ) {
                    Text(stringResource(R.string.clear_cache_btn), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onClearCookiesOnly,
                    modifier = Modifier.weight(1f).testTag("clear_cookies_button")
                ) {
                    Text(stringResource(R.string.clear_cookies_btn), maxLines = 1)
                }
            }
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

        SettingsSectionCard(title = stringResource(R.string.engine_posture_title)) {
            Text(
                text = "Engine: ${webViewEngineInfo.packageName} (${webViewEngineInfo.versionName})",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Renderer Sandbox: Out-of-process isolated WebView renderer",
                style = MaterialTheme.typography.bodySmall,
                color = StatusConnected
            )
            Text(
                text = if (webViewEngineInfo.safeBrowsingSupported) {
                    "Safe Browsing API: Supported by device WebView"
                } else {
                    "Safe Browsing API: Unavailable on this WebView build"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (webViewEngineInfo.safeBrowsingSupported) StatusConnected else StatusWarning
            )
            Text(
                text = "Site Isolation: Managed by Android System WebView (not independently configurable)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SettingsSectionCard(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun SettingsToggleRow(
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

@Composable
fun SettingsDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    )
}

@Composable
fun StatPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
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
