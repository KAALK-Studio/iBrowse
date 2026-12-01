package com.example.proxy

import android.util.Base64
import android.util.Log
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.model.ProxyConfig as BrowserProxyConfig
import com.example.model.ProxyStatus
import com.example.model.SshConfig
import com.example.model.TunnelMode
import com.jcraft.jsch.ChannelDirectTCPIP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executor
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Dual-mode local proxy bridge for WebKit with self-healing resilience:
 * 1) HTTP/CONNECT local proxy (used by WebView ProxyController) -> tunnels through upstream SOCKS5 OR shared multiplexed SSH (+ ProxyJump).
 * 2) Real local SOCKS5 server (when SSH_PROXY mode is active) backed by SSH DirectTCPIP with remote DNS resolution.
 * 3) Transparent per-request retry, network-handover recovery, and exponential backoff auto-heal.
 */
class Socks5ProxyBridge {

    companion object {
        private const val TAG = "Socks5ProxyBridge"
        private const val CONNECT_TIMEOUT_MS = 4500
        private const val BUFFER_SIZE = 8192
        private val AUTO_HEAL_BACKOFF_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L, 15_000L)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sshManager = SshTunnelManager()

    private var httpBridgeSocket: ServerSocket? = null
    private var httpAcceptJob: Job? = null

    private var localSocksServer: ServerSocket? = null
    private var socksAcceptJob: Job? = null

    private var autoHealJob: Job? = null
    private var keepAliveJob: Job? = null

    @Volatile
    private var currentConfig: BrowserProxyConfig = BrowserProxyConfig()

    @Volatile
    private var currentSshConfig: SshConfig = SshConfig()

    private val _status = MutableStateFlow<ProxyStatus>(ProxyStatus.Direct)
    val status: StateFlow<ProxyStatus> = _status.asStateFlow()

    private val _tunnelRecovered = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val tunnelRecovered: SharedFlow<Unit> = _tunnelRecovered.asSharedFlow()

    val activeLocalHttpPort: Int?
        get() {
            if (currentConfig.tunnelMode == TunnelMode.DIRECT) return null
            val port = httpBridgeSocket?.takeIf { !it.isClosed }?.localPort ?: return null
            return if (port > 0) port else null
        }

    private val directExecutor = Executor { runnable -> runnable.run() }

    private fun updateStatus(newStatus: ProxyStatus) {
        val prev = _status.value
        _status.value = newStatus
        val wasDown = prev is ProxyStatus.Unreachable || prev is ProxyStatus.Error
        val isNowHealthy = newStatus is ProxyStatus.Connected || newStatus is ProxyStatus.SshConnected
        if (isNowHealthy) {
            cancelAutoHeal()
            if (wasDown) {
                _tunnelRecovered.tryEmit(Unit)
            }
        } else if (newStatus is ProxyStatus.Unreachable) {
            scheduleAutoHealIfNeeded()
        } else if (newStatus is ProxyStatus.Direct) {
            cancelAutoHeal()
            cancelKeepAlive()
        }
    }

    private fun cancelAutoHeal() {
        autoHealJob?.cancel()
        autoHealJob = null
    }

    private fun cancelKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = null
    }

    private fun startKeepAliveMonitorIfNeeded() {
        val mode = currentConfig.tunnelMode
        if (mode != TunnelMode.V2RAY && mode != TunnelMode.SSH_PROXY) {
            cancelKeepAlive()
            return
        }
        if (keepAliveJob?.isActive == true) return
        keepAliveJob = scope.launch {
            while (isActive) {
                delay(25_000L)
                val cfg = currentConfig
                when (cfg.tunnelMode) {
                    TunnelMode.V2RAY -> {
                        if (!cfg.v2rayUseExternalCore) {
                            val parsed = V2RayUriParser.parse(cfg.v2rayShareUri)
                            if (parsed != null) {
                                testConnection(cfg)
                            }
                        }
                    }
                    TunnelMode.SSH_PROXY -> {
                        val sshCfg = currentSshConfig
                        if (sshCfg.host.isNotBlank() && sshCfg.username.isNotBlank()) {
                            val res = sshManager.verifyAliveOrReconnect(sshCfg)
                            val socksPort = localSocksServer?.localPort ?: ensureLocalSocksServerRunning()
                            if (res.isSuccess && socksPort > 0) {
                                updateStatus(
                                    ProxyStatus.SshConnected(
                                        host = sshCfg.host.trim(),
                                        port = sshCfg.port,
                                        jumpHost = sshCfg.jumpHost.takeIf { sshCfg.jumpEnabled && it.isNotBlank() },
                                        localSocksPort = socksPort
                                    )
                                )
                            } else {
                                updateStatus(
                                    ProxyStatus.Unreachable(
                                        targetHost = sshCfg.host.trim(),
                                        targetPort = sshCfg.port,
                                        reason = res.exceptionOrNull()?.message ?: "SSH keep-alive failed"
                                    )
                                )
                            }
                        }
                    }
                    else -> break
                }
            }
        }
    }

    private fun scheduleAutoHealIfNeeded() {
        if (autoHealJob?.isActive == true) return
        if (currentConfig.tunnelMode == TunnelMode.DIRECT) return
        autoHealJob = scope.launch {
            var attempt = 0
            while (isActive) {
                val waitMs = AUTO_HEAL_BACKOFF_MS.getOrElse(attempt) { 15_000L }
                attempt++
                delay(waitMs)
                if (!isActive) break
                val mode = currentConfig.tunnelMode
                if (mode == TunnelMode.DIRECT) break
                val current = _status.value
                if (current !is ProxyStatus.Unreachable && current !is ProxyStatus.Error) break

                val recovered = when (mode) {
                    TunnelMode.SSH_PROXY -> {
                        val sshCfg = currentSshConfig
                        if (sshCfg.host.isBlank() || sshCfg.username.isBlank()) {
                            false
                        } else {
                            val res = sshManager.verifyAliveOrReconnect(sshCfg)
                            val socksPort = localSocksServer?.localPort ?: ensureLocalSocksServerRunning()
                            if (res.isSuccess && socksPort > 0) {
                                updateStatus(
                                    ProxyStatus.SshConnected(
                                        host = sshCfg.host.trim(),
                                        port = sshCfg.port,
                                        jumpHost = sshCfg.jumpHost.takeIf { sshCfg.jumpEnabled && it.isNotBlank() },
                                        localSocksPort = socksPort
                                    )
                                )
                                true
                            } else false
                        }
                    }
                    TunnelMode.HTTP,
                    TunnelMode.HTTPS,
                    TunnelMode.FTP,
                    TunnelMode.SOCKS5,
                    TunnelMode.V2RAY -> {
                        testConnection(currentConfig) is ProxyStatus.Connected
                    }
                    TunnelMode.DIRECT -> false
                }
                if (recovered) break
                if (mode != TunnelMode.V2RAY && mode != TunnelMode.SSH_PROXY && attempt >= AUTO_HEAL_BACKOFF_MS.size) {
                    break
                }
            }
        }
    }

    /**
     * Called when Android reports connectivity regained or interface handover (Wi-Fi <-> 4G/5G).
     */
    fun onNetworkAvailable() {
        val mode = currentConfig.tunnelMode
        if (mode == TunnelMode.DIRECT) return
        scope.launch {
            when (mode) {
                TunnelMode.SSH_PROXY -> {
                    val sshCfg = currentSshConfig
                    if (sshCfg.host.isNotBlank() && sshCfg.username.isNotBlank()) {
                        val wasDown = _status.value is ProxyStatus.Unreachable || _status.value is ProxyStatus.Error
                        val res = sshManager.verifyAliveOrReconnect(sshCfg)
                        val socksPort = ensureLocalSocksServerRunning()
                        if (res.isSuccess && socksPort > 0) {
                            updateStatus(
                                ProxyStatus.SshConnected(
                                    host = sshCfg.host.trim(),
                                    port = sshCfg.port,
                                    jumpHost = sshCfg.jumpHost.takeIf { sshCfg.jumpEnabled && it.isNotBlank() },
                                    localSocksPort = socksPort
                                )
                            )
                            if (wasDown) _tunnelRecovered.tryEmit(Unit)
                        }
                    }
                }
                TunnelMode.HTTP,
                TunnelMode.HTTPS,
                TunnelMode.FTP,
                TunnelMode.SOCKS5,
                TunnelMode.V2RAY -> {
                    if (_status.value is ProxyStatus.Unreachable || _status.value is ProxyStatus.Error) {
                        testConnection(currentConfig)
                    }
                }
                TunnelMode.DIRECT -> Unit
            }
        }
    }

    /**
     * Immediately heals the active tunnel. Used by inline 1-tap Reconnect UI
     * or when WebView catches a main-frame proxy failure.
     */
    suspend fun reconnectNow(): Boolean = withContext(Dispatchers.IO) {
        when (currentConfig.tunnelMode) {
            TunnelMode.DIRECT -> false
            TunnelMode.SSH_PROXY -> {
                val sshCfg = currentSshConfig
                if (sshCfg.host.isBlank() || sshCfg.username.isBlank()) return@withContext false
                val httpPort = ensureHttpBridgeRunning()
                val socksPort = ensureLocalSocksServerRunning()
                if (httpPort <= 0 || socksPort <= 0) return@withContext false
                applyWebViewProxy(httpPort, currentConfig.bypassLocalAddresses)
                updateStatus(
                    ProxyStatus.SshConnecting(
                        host = sshCfg.host.trim(),
                        viaJump = sshCfg.jumpEnabled && sshCfg.jumpHost.isNotBlank()
                    )
                )
                val res = sshManager.verifyAliveOrReconnect(sshCfg)
                res.fold(
                    onSuccess = {
                        updateStatus(
                            ProxyStatus.SshConnected(
                                host = sshCfg.host.trim(),
                                port = sshCfg.port,
                                jumpHost = sshCfg.jumpHost.takeIf { sshCfg.jumpEnabled && it.isNotBlank() },
                                localSocksPort = socksPort
                            )
                        )
                        true
                    },
                    onFailure = { err ->
                        updateStatus(
                            ProxyStatus.Unreachable(
                                targetHost = sshCfg.host.trim(),
                                targetPort = sshCfg.port,
                                reason = err.message ?: "SSH reconnect failed"
                            )
                        )
                        false
                    }
                )
            }
            TunnelMode.HTTP,
            TunnelMode.HTTPS,
            TunnelMode.FTP,
            TunnelMode.SOCKS5,
            TunnelMode.V2RAY -> {
                val httpPort = ensureHttpBridgeRunning()
                if (httpPort <= 0) return@withContext false
                applyWebViewProxy(httpPort, currentConfig.bypassLocalAddresses)
                testConnection(currentConfig) is ProxyStatus.Connected
            }
        }
    }

    @Synchronized
    fun applyConfiguration(config: BrowserProxyConfig, sshConfig: SshConfig = currentSshConfig) {
        currentConfig = config
        currentSshConfig = sshConfig

        when (config.tunnelMode) {
            TunnelMode.DIRECT -> {
                cancelAutoHeal()
                cancelKeepAlive()
                stopAllServers()
                sshManager.disconnect()
                clearWebViewProxy()
                updateStatus(ProxyStatus.Direct)
            }
            TunnelMode.HTTP,
            TunnelMode.HTTPS,
            TunnelMode.FTP,
            TunnelMode.SOCKS5,
            TunnelMode.V2RAY -> {
                cancelAutoHeal()
                stopSocks5Server()
                sshManager.disconnect()
                val port = ensureHttpBridgeRunning()
                if (port <= 0) {
                    updateStatus(ProxyStatus.Error("Failed to start local ${config.tunnelMode.displayName} bridge"))
                    return
                }
                applyWebViewProxy(port, config.bypassLocalAddresses)
                val (targetHost, targetPort) = resolveTargetEndpoint(config)
                updateStatus(
                    ProxyStatus.BridgeReady(
                        localPort = port,
                        targetHost = targetHost,
                        targetPort = targetPort,
                        modeLabel = config.tunnelMode.displayName
                    )
                )
                if (config.tunnelMode == TunnelMode.V2RAY) {
                    startKeepAliveMonitorIfNeeded()
                } else {
                    cancelKeepAlive()
                }
            }
            TunnelMode.SSH_PROXY -> {
                cancelAutoHeal()
                val httpPort = ensureHttpBridgeRunning()
                val socksPort = ensureLocalSocksServerRunning()
                if (httpPort <= 0 || socksPort <= 0) {
                    updateStatus(ProxyStatus.Error("Failed to bind local SSH/SOCKS5 bridge"))
                    return
                }
                applyWebViewProxy(httpPort, config.bypassLocalAddresses)
                if (sshManager.isConnected) {
                    updateStatus(
                        ProxyStatus.SshConnected(
                            host = sshConfig.host.trim(),
                            port = sshConfig.port,
                            jumpHost = sshConfig.jumpHost.takeIf { sshConfig.jumpEnabled && it.isNotBlank() },
                            localSocksPort = socksPort
                        )
                    )
                } else if (sshConfig.host.isNotBlank() && sshConfig.username.isNotBlank()) {
                    scope.launch {
                        connectSshTunnel(sshConfig, config)
                    }
                } else {
                    updateStatus(
                        ProxyStatus.SshConnecting(
                            host = sshConfig.host.trim(),
                            viaJump = sshConfig.jumpEnabled && sshConfig.jumpHost.isNotBlank()
                        )
                    )
                }
            }
        }
    }

    suspend fun connectSshTunnel(sshConfig: SshConfig, proxyConfig: BrowserProxyConfig) {
        currentSshConfig = sshConfig
        currentConfig = proxyConfig.copy(tunnelMode = TunnelMode.SSH_PROXY)

        val httpPort = ensureHttpBridgeRunning()
        val socksPort = ensureLocalSocksServerRunning()
        if (httpPort <= 0 || socksPort <= 0) {
            updateStatus(ProxyStatus.Error("Failed to bind local SSH/SOCKS5 ports"))
            return
        }
        applyWebViewProxy(httpPort, currentConfig.bypassLocalAddresses)

        updateStatus(
            ProxyStatus.SshConnecting(
                host = sshConfig.host.trim(),
                viaJump = sshConfig.jumpEnabled && sshConfig.jumpHost.isNotBlank()
            )
        )
        val result = sshManager.connect(sshConfig)
        result.fold(
            onSuccess = {
                updateStatus(
                    ProxyStatus.SshConnected(
                        host = sshConfig.host.trim(),
                        port = sshConfig.port,
                        jumpHost = sshConfig.jumpHost.takeIf { sshConfig.jumpEnabled && it.isNotBlank() },
                        localSocksPort = socksPort
                    )
                )
            },
            onFailure = { err ->
                updateStatus(
                    ProxyStatus.Unreachable(
                        targetHost = sshConfig.host.trim().ifBlank { "SSH" },
                        targetPort = sshConfig.port,
                        reason = err.message ?: "SSH handshake failed"
                    )
                )
            }
        )
    }

    @Synchronized
    fun shutdown() {
        cancelAutoHeal()
        cancelKeepAlive()
        stopAllServers()
        sshManager.disconnect()
        clearWebViewProxy()
    }

    private fun ensureHttpBridgeRunning(): Int {
        val existing = httpBridgeSocket
        if (existing != null && !existing.isClosed) return existing.localPort
        return try {
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            httpBridgeSocket = socket
            val localPort = socket.localPort
            httpAcceptJob = scope.launch {
                while (!socket.isClosed) {
                    try {
                        val client = socket.accept()
                        launch { handleHttpProxyClient(client) }
                    } catch (_: IOException) {
                        break
                    }
                }
            }
            localPort
        } catch (e: IOException) {
            Log.e(TAG, "Failed to bind HTTP bridge", e)
            -1
        }
    }

    private fun ensureLocalSocksServerRunning(): Int {
        val existing = localSocksServer
        if (existing != null && !existing.isClosed) return existing.localPort
        return try {
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            localSocksServer = socket
            val socksPort = socket.localPort
            socksAcceptJob = scope.launch {
                while (!socket.isClosed) {
                    try {
                        val client = socket.accept()
                        launch { handleLocalSocks5Client(client) }
                    } catch (_: IOException) {
                        break
                    }
                }
            }
            socksPort
        } catch (e: IOException) {
            Log.e(TAG, "Failed to bind local SOCKS5 server", e)
            -1
        }
    }

    private fun stopAllServers() {
        stopHttpBridge()
        stopSocks5Server()
    }

    private fun stopHttpBridge() {
        httpAcceptJob?.cancel()
        httpAcceptJob = null
        runCatching { httpBridgeSocket?.close() }
        httpBridgeSocket = null
    }

    private fun stopSocks5Server() {
        socksAcceptJob?.cancel()
        socksAcceptJob = null
        runCatching { localSocksServer?.close() }
        localSocksServer = null
    }

    private fun applyWebViewProxy(localPort: Int, bypassLocal: Boolean) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            _status.value = ProxyStatus.Error("WebView does not support ProxyOverride")
            return
        }
        try {
            val builder = ProxyConfig.Builder()
                .addProxyRule("http://127.0.0.1:$localPort")
            if (bypassLocal) {
                builder
                    .addBypassRule("localhost")
                    .addBypassRule("127.0.0.1")
                    .addBypassRule("[::1]")
                    .addBypassRule("192.168.*")
                    .addBypassRule("10.*")
            }
            ProxyController.getInstance().setProxyOverride(
                builder.build(),
                directExecutor
            ) {}
        } catch (e: Exception) {
            Log.e(TAG, "ProxyController.setProxyOverride failed", e)
            updateStatus(ProxyStatus.Error(e.message ?: "Failed to apply WebKit proxy"))
        }
    }

    private fun clearWebViewProxy() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
        runCatching {
            ProxyController.getInstance().clearProxyOverride(directExecutor) {}
        }
    }

    private fun resolveTargetEndpoint(config: BrowserProxyConfig): Pair<String, Int> {
        return if (config.tunnelMode == TunnelMode.V2RAY) {
            if (config.v2rayUseExternalCore) {
                "127.0.0.1" to config.v2rayCorePort.coerceIn(1, 65535)
            } else {
                val parsed = V2RayUriParser.parse(config.v2rayShareUri)
                (parsed?.host ?: "V2Ray Server") to (parsed?.port ?: 443)
            }
        } else {
            config.host.trim() to config.port
        }
    }

    suspend fun testConnection(config: BrowserProxyConfig): ProxyStatus = withContext(Dispatchers.IO) {
        if (config.tunnelMode == TunnelMode.V2RAY && !config.v2rayUseExternalCore) {
            val parsed = V2RayUriParser.parse(config.v2rayShareUri)
                ?: return@withContext ProxyStatus.Error("Paste a valid vless://, vmess://, trojan://, or ss:// link")
            return@withContext try {
                val latency = V2RayClientEngine.probeEndpoint(parsed)
                val connected = ProxyStatus.Connected(
                    targetHost = parsed.host,
                    targetPort = parsed.port,
                    latencyMs = latency,
                    modeLabel = "V2Ray (${parsed.scheme})"
                )
                if (config == currentConfig) {
                    updateStatus(connected)
                }
                connected
            } catch (e: Exception) {
                val unreachable = ProxyStatus.Unreachable(
                    targetHost = parsed.host,
                    targetPort = parsed.port,
                    reason = e.message ?: "V2Ray connection failed"
                )
                if (config == currentConfig) {
                    updateStatus(unreachable)
                }
                unreachable
            }
        }

        val (host, port) = resolveTargetEndpoint(config)
        if (host.isBlank() || port !in 1..65535) {
            return@withContext ProxyStatus.Error("Invalid ${config.tunnelMode.displayName} host or port")
        }
        val start = System.currentTimeMillis()
        var socket: Socket? = null
        return@withContext try {
            socket = when (config.tunnelMode) {
                TunnelMode.HTTPS -> {
                    val plain = Socket()
                    plain.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    val ssl = sslFactory.createSocket(plain, host, port, true) as SSLSocket
                    ssl.soTimeout = CONNECT_TIMEOUT_MS
                    ssl.startHandshake()
                    ssl
                }
                else -> {
                    Socket().apply {
                        connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                        soTimeout = CONNECT_TIMEOUT_MS
                    }
                }
            }
            val usesSocks5Handshake = config.tunnelMode == TunnelMode.SOCKS5 ||
                (config.tunnelMode == TunnelMode.V2RAY && config.v2rayUseExternalCore && !config.v2rayUseHttpCore)
            if (usesSocks5Handshake) {
                performSocks5GreetingAndAuth(
                    socket.getInputStream(),
                    socket.getOutputStream(),
                    if (config.tunnelMode == TunnelMode.V2RAY) "" else config.username,
                    if (config.tunnelMode == TunnelMode.V2RAY) "" else config.password
                )
            }
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val connected = ProxyStatus.Connected(host, port, latency, config.tunnelMode.displayName)
            if (config == currentConfig && config.tunnelMode != TunnelMode.DIRECT && config.tunnelMode != TunnelMode.SSH_PROXY) {
                updateStatus(connected)
            }
            connected
        } catch (e: Exception) {
            val unreachable = ProxyStatus.Unreachable(
                targetHost = host,
                targetPort = port,
                reason = e.message ?: "Connection failed"
            )
            if (config == currentConfig && config.tunnelMode != TunnelMode.DIRECT && config.tunnelMode != TunnelMode.SSH_PROXY) {
                updateStatus(unreachable)
            }
            unreachable
        } finally {
            runCatching { socket?.close() }
        }
    }

    private suspend fun handleHttpProxyClient(client: Socket) {
        var upstreamSocket: Socket? = null
        var sshChannel: ChannelDirectTCPIP? = null
        var v2rayStream: TunnelStream? = null
        try {
            client.soTimeout = 30_000
            val clientIn = BufferedInputStream(client.getInputStream(), BUFFER_SIZE)
            val clientOut = client.getOutputStream()

            val headerBytes = readHttpHeaderBlock(clientIn) ?: return
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestLineParts = lines[0].split(" ")
            if (requestLineParts.size < 3) return
            val method = requestLineParts[0].uppercase()
            val target = requestLineParts[1]
            val httpVersion = requestLineParts[2]

            val cfg = currentConfig
            if (cfg.tunnelMode == TunnelMode.DIRECT) {
                writeHttpError(clientOut, 503, "Proxy Disabled")
                return
            }

            val destHost: String
            val destPort: Int
            var rewrittenHttpRequest: ByteArray? = null

            if (method == "CONNECT") {
                val parsed = parseHostPort(target, 443)
                destHost = parsed.first
                destPort = parsed.second
            } else {
                val uri = runCatching { URI(target) }.getOrNull()
                val hostHeader = lines.drop(1).firstOrNull {
                    it.startsWith("Host:", ignoreCase = true)
                }?.substringAfter(":")?.trim()

                val rawHost = uri?.host ?: hostHeader ?: return
                val defaultPort = if (uri?.scheme.equals("https", ignoreCase = true)) 443 else 80
                val parsed = if (uri?.port != null && uri.port > 0) {
                    rawHost to uri.port
                } else {
                    parseHostPort(rawHost, defaultPort)
                }
                destHost = parsed.first
                destPort = parsed.second

                val path = buildString {
                    val rawPath = uri?.rawPath
                    append(if (rawPath.isNullOrEmpty()) "/" else rawPath)
                    if (!uri?.rawQuery.isNullOrEmpty()) {
                        append("?").append(uri?.rawQuery)
                    }
                }
                val rebuiltHeaders = StringBuilder()
                rebuiltHeaders.append("$method $path $httpVersion\r\n")
                for (line in lines.drop(1)) {
                    if (line.isBlank() || line.startsWith("Proxy-Connection:", ignoreCase = true)) continue
                    rebuiltHeaders.append(line).append("\r\n")
                }
                rebuiltHeaders.append("\r\n")
                rewrittenHttpRequest = rebuiltHeaders.toString().toByteArray(StandardCharsets.ISO_8859_1)
            }

            val upstreamIn: InputStream
            val upstreamOut: OutputStream
            var upstreamHandledConnect = false

            when (cfg.tunnelMode) {
                TunnelMode.SSH_PROXY -> {
                    try {
                        val sshCfg = currentSshConfig
                        sshChannel = sshManager.openDirectTcpIp(destHost, destPort, sshCfg)
                        if (_status.value !is ProxyStatus.SshConnected) {
                            val socksPort = localSocksServer?.localPort ?: 0
                            updateStatus(
                                ProxyStatus.SshConnected(
                                    host = sshCfg.host.trim(),
                                    port = sshCfg.port,
                                    jumpHost = sshCfg.jumpHost.takeIf { sshCfg.jumpEnabled && it.isNotBlank() },
                                    localSocksPort = socksPort
                                )
                            )
                        }
                        upstreamIn = sshChannel.inputStream
                        upstreamOut = sshChannel.outputStream
                    } catch (e: Exception) {
                        throw UpstreamTunnelException(e.message ?: "SSH tunnel unavailable", e)
                    }
                }
                TunnelMode.HTTP,
                TunnelMode.HTTPS,
                TunnelMode.FTP -> {
                    upstreamSocket = openHttpOrTlsUpstreamProxy(
                        cfg = cfg,
                        useTls = cfg.tunnelMode == TunnelMode.HTTPS,
                        method = method,
                        target = target,
                        destHost = destHost,
                        destPort = destPort,
                        originalHeaderLines = lines
                    )
                    upstreamHandledConnect = true
                    upstreamIn = upstreamSocket.getInputStream()
                    upstreamOut = upstreamSocket.getOutputStream()
                }
                TunnelMode.V2RAY -> {
                    if (cfg.v2rayUseExternalCore) {
                        val v2rayEffective = cfg.copy(
                            host = "127.0.0.1",
                            port = cfg.v2rayCorePort.coerceIn(1, 65535),
                            username = "",
                            password = ""
                        )
                        if (cfg.v2rayUseHttpCore) {
                            upstreamSocket = openHttpOrTlsUpstreamProxy(
                                cfg = v2rayEffective,
                                useTls = false,
                                method = method,
                                target = target,
                                destHost = destHost,
                                destPort = destPort,
                                originalHeaderLines = lines
                            )
                            upstreamHandledConnect = true
                        } else {
                            upstreamSocket = openSocks5TunnelWithRetry(v2rayEffective, destHost, destPort)
                        }
                        upstreamIn = upstreamSocket.getInputStream()
                        upstreamOut = upstreamSocket.getOutputStream()
                    } else {
                        val parsed = V2RayUriParser.parse(cfg.v2rayShareUri)
                            ?: throw UpstreamTunnelException("Invalid V2Ray server link", IllegalArgumentException("Empty URI"))
                        val start = System.currentTimeMillis()
                        v2rayStream = try {
                            V2RayClientEngine.openTunnel(parsed, destHost, destPort)
                        } catch (_: Exception) {
                            delay(250)
                            try {
                                V2RayClientEngine.openTunnel(parsed, destHost, destPort)
                            } catch (e: Exception) {
                                throw UpstreamTunnelException(e.message ?: "V2Ray direct connect failed", e)
                            }
                        }
                        val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                        if (_status.value !is ProxyStatus.Connected) {
                            updateStatus(
                                ProxyStatus.Connected(
                                    targetHost = parsed.host,
                                    targetPort = parsed.port,
                                    latencyMs = latency,
                                    modeLabel = "V2Ray (${parsed.scheme})"
                                )
                            )
                        }
                        upstreamIn = v2rayStream.inputStream
                        upstreamOut = v2rayStream.outputStream
                    }
                }
                TunnelMode.SOCKS5,
                TunnelMode.DIRECT -> {
                    upstreamSocket = openSocks5TunnelWithRetry(cfg, destHost, destPort)
                    upstreamIn = upstreamSocket.getInputStream()
                    upstreamOut = upstreamSocket.getOutputStream()
                }
            }

            if (!upstreamHandledConnect) {
                if (method == "CONNECT") {
                    clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
                    clientOut.flush()
                } else if (rewrittenHttpRequest != null) {
                    upstreamOut.write(rewrittenHttpRequest)
                    upstreamOut.flush()
                }
            }

            relayBidirectional(clientIn, clientOut, upstreamIn, upstreamOut)
        } catch (e: UpstreamTunnelException) {
            val (targetHost, targetPort) = if (currentConfig.tunnelMode == TunnelMode.SSH_PROXY) {
                currentSshConfig.host to currentSshConfig.port
            } else {
                resolveTargetEndpoint(currentConfig)
            }
            updateStatus(
                ProxyStatus.Unreachable(
                    targetHost = targetHost,
                    targetPort = targetPort,
                    reason = e.message ?: "Tunnel unreachable"
                )
            )
            runCatching {
                writeHttpError(client.getOutputStream(), 502, "Proxy Tunnel Unreachable")
            }
        } catch (_: Exception) {
        } finally {
            runCatching { sshChannel?.disconnect() }
            runCatching { v2rayStream?.close() }
            runCatching { upstreamSocket?.close() }
            runCatching { client.close() }
        }
    }

    private fun openHttpOrTlsUpstreamProxy(
        cfg: BrowserProxyConfig,
        useTls: Boolean,
        method: String,
        target: String,
        destHost: String,
        destPort: Int,
        originalHeaderLines: List<String>
    ): Socket {
        val proxyHost = cfg.host.trim()
        val proxyPort = cfg.port.coerceIn(1, 65535)
        val start = System.currentTimeMillis()
        var socket: Socket? = null
        try {
            socket = if (useTls) {
                val plain = Socket()
                plain.connect(InetSocketAddress(proxyHost, proxyPort), CONNECT_TIMEOUT_MS)
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val ssl = sslFactory.createSocket(plain, proxyHost, proxyPort, true) as SSLSocket
                ssl.soTimeout = 30_000
                ssl.startHandshake()
                ssl
            } else {
                Socket().apply {
                    connect(InetSocketAddress(proxyHost, proxyPort), CONNECT_TIMEOUT_MS)
                    soTimeout = 30_000
                }
            }

            val out = socket.getOutputStream()
            val authHeader = if (cfg.username.isNotEmpty() || cfg.password.isNotEmpty()) {
                val token = Base64.encodeToString(
                    "${cfg.username}:${cfg.password}".toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP
                )
                "Proxy-Authorization: Basic $token\r\n"
            } else {
                ""
            }

            if (method == "CONNECT") {
                val req = "CONNECT $destHost:$destPort HTTP/1.1\r\nHost: $destHost:$destPort\r\n$authHeader\r\n"
                out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
                out.flush()
                // Upstream proxy responds with 200 Connection Established which will be relayed back directly to WebView
            } else {
                val rebuilt = StringBuilder()
                rebuilt.append(originalHeaderLines[0]).append("\r\n")
                for (line in originalHeaderLines.drop(1)) {
                    if (line.isBlank()) continue
                    if (authHeader.isNotEmpty() && line.startsWith("Proxy-Authorization:", ignoreCase = true)) continue
                    rebuilt.append(line).append("\r\n")
                }
                if (authHeader.isNotEmpty()) rebuilt.append(authHeader)
                rebuilt.append("\r\n")
                out.write(rebuilt.toString().toByteArray(StandardCharsets.ISO_8859_1))
                out.flush()
            }

            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            updateStatus(ProxyStatus.Connected(proxyHost, proxyPort, latency, cfg.tunnelMode.displayName))
            return socket
        } catch (e: Exception) {
            runCatching { socket?.close() }
            throw UpstreamTunnelException(e.message ?: "Cannot reach $proxyHost:$proxyPort", e)
        }
    }

    /**
     * Exposes a genuine RFC 1928 SOCKS5 server locally backed by the active SSH session.
     */
    private suspend fun handleLocalSocks5Client(client: Socket) {
        var sshChannel: ChannelDirectTCPIP? = null
        try {
            client.soTimeout = 30_000
            val input = client.getInputStream()
            val output = client.getOutputStream()

            val greeting = readExact(input, 2)
            if (greeting[0] != 0x05.toByte()) return
            val nMethods = greeting[1].toInt() and 0xFF
            readExact(input, nMethods)
            // Select No-Auth (0x00)
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            val reqHead = readExact(input, 4)
            if (reqHead[0] != 0x05.toByte() || reqHead[1] != 0x01.toByte()) {
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                return
            }

            val destHost = when (reqHead[3].toInt() and 0xFF) {
                0x01 -> {
                    val addr = readExact(input, 4)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                0x03 -> {
                    val len = readExact(input, 1)[0].toInt() and 0xFF
                    String(readExact(input, len), StandardCharsets.UTF_8)
                }
                0x04 -> {
                    val addr = readExact(input, 16)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                else -> return
            }
            val portBytes = readExact(input, 2)
            val destPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            sshChannel = sshManager.openDirectTcpIp(destHost, destPort, currentSshConfig)
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()

            relayBidirectional(input, output, sshChannel.inputStream, sshChannel.outputStream)
        } catch (_: Exception) {
        } finally {
            runCatching { sshChannel?.disconnect() }
            runCatching { client.close() }
        }
    }

    private suspend fun openSocks5TunnelWithRetry(
        config: BrowserProxyConfig,
        destHost: String,
        destPort: Int
    ): Socket {
        return try {
            openSocks5Tunnel(config, destHost, destPort)
        } catch (_: UpstreamTunnelException) {
            delay(350)
            openSocks5Tunnel(config, destHost, destPort)
        }
    }

    private fun openSocks5Tunnel(
        config: BrowserProxyConfig,
        destHost: String,
        destPort: Int
    ): Socket {
        val socksHost = config.host.trim()
        val start = System.currentTimeMillis()
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(socksHost, config.port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = 30_000
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            performSocks5GreetingAndAuth(input, output, config.username, config.password)
            performSocks5Connect(input, output, destHost, destPort)

            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            updateStatus(ProxyStatus.Connected(socksHost, config.port, latency))
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw UpstreamTunnelException(e.message ?: "Cannot reach $socksHost:${config.port}", e)
        }
    }

    internal fun performSocks5GreetingAndAuth(
        input: InputStream,
        output: OutputStream,
        username: String,
        password: String
    ) {
        val hasCreds = username.isNotEmpty() || password.isNotEmpty()
        if (hasCreds) {
            output.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            output.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        output.flush()

        val verMethod = readExact(input, 2)
        if (verMethod[0] != 0x05.toByte()) {
            throw IOException("Invalid SOCKS5 server response (version ${verMethod[0].toInt() and 0xFF})")
        }
        when (verMethod[1].toInt() and 0xFF) {
            0x00 -> Unit
            0x02 -> {
                if (!hasCreds) throw IOException("SOCKS5 server requires username and password")
                val userBytes = username.toByteArray(StandardCharsets.UTF_8)
                val passBytes = password.toByteArray(StandardCharsets.UTF_8)
                if (userBytes.size > 255 || passBytes.size > 255) {
                    throw IOException("Username or password exceeds 255 bytes")
                }
                val authPacket = ByteArray(3 + userBytes.size + passBytes.size)
                authPacket[0] = 0x01
                authPacket[1] = userBytes.size.toByte()
                System.arraycopy(userBytes, 0, authPacket, 2, userBytes.size)
                authPacket[2 + userBytes.size] = passBytes.size.toByte()
                System.arraycopy(passBytes, 0, authPacket, 3 + userBytes.size, passBytes.size)
                output.write(authPacket)
                output.flush()

                val authResp = readExact(input, 2)
                if (authResp[1] != 0x00.toByte()) {
                    throw IOException("SOCKS5 authentication failed")
                }
            }
            0xFF -> throw IOException("SOCKS5 authentication method rejected")
            else -> throw IOException("Unsupported SOCKS5 authentication method")
        }
    }

    internal fun performSocks5Connect(
        input: InputStream,
        output: OutputStream,
        destHost: String,
        destPort: Int
    ) {
        val hostBytes = destHost.toByteArray(StandardCharsets.UTF_8)
        if (hostBytes.size > 255) throw IOException("Domain name too long")

        // VER=5, CMD=1 (CONNECT), RSV=0, ATYP=3 (Domain Name for remote DNS)
        val req = ByteArray(7 + hostBytes.size)
        req[0] = 0x05
        req[1] = 0x01
        req[2] = 0x00
        req[3] = 0x03
        req[4] = hostBytes.size.toByte()
        System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
        req[5 + hostBytes.size] = ((destPort ushr 8) and 0xFF).toByte()
        req[6 + hostBytes.size] = (destPort and 0xFF).toByte()

        output.write(req)
        output.flush()

        val head = readExact(input, 4)
        if (head[0] != 0x05.toByte() || head[1] != 0x00.toByte()) {
            throw IOException("SOCKS5 connect rejected (code ${head[1].toInt() and 0xFF})")
        }
        when (head[3].toInt() and 0xFF) {
            0x01 -> readExact(input, 4 + 2)
            0x03 -> {
                val len = readExact(input, 1)[0].toInt() and 0xFF
                readExact(input, len + 2)
            }
            0x04 -> readExact(input, 16 + 2)
            else -> throw IOException("Unknown SOCKS5 address type")
        }
    }

    private suspend fun relayBidirectional(
        clientIn: InputStream,
        clientOut: OutputStream,
        upstreamIn: InputStream,
        upstreamOut: OutputStream
    ) = withContext(Dispatchers.IO) {
        val upJob = launch { copyStream(clientIn, upstreamOut) }
        val downJob = launch { copyStream(upstreamIn, clientOut) }
        upJob.join()
        downJob.join()
    }

    private fun copyStream(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(BUFFER_SIZE)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: IOException) {
        }
    }

    private fun readHttpHeaderBlock(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 32768) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) return out.toByteArray() else 0
                else -> 0
            }
        }
        return null
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = input.read(buf, offset, count - offset)
            if (n == -1) throw IOException("SOCKS5 connection closed unexpectedly")
            offset += n
        }
        return buf
    }

    private fun parseHostPort(authority: String, defaultPort: Int): Pair<String, Int> {
        val cleaned = authority.trim()
        if (cleaned.startsWith("[")) {
            val closing = cleaned.indexOf(']')
            if (closing > 0) {
                val host = cleaned.substring(1, closing)
                val port = cleaned.substring(closing + 1).removePrefix(":").toIntOrNull() ?: defaultPort
                return host to port
            }
        }
        val lastColon = cleaned.lastIndexOf(':')
        return if (lastColon > 0) {
            val host = cleaned.substring(0, lastColon)
            val port = cleaned.substring(lastColon + 1).toIntOrNull() ?: defaultPort
            host to port
        } else {
            cleaned to defaultPort
        }
    }

    private fun writeHttpError(out: OutputStream, code: Int, message: String) {
        val body = "<html><body><h3>$code $message</h3></body></html>"
        val response = "HTTP/1.1 $code $message\r\nContent-Type: text/html\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
        out.write(response.toByteArray(StandardCharsets.ISO_8859_1))
        out.flush()
    }

    private class UpstreamTunnelException(message: String, cause: Throwable) : IOException(message, cause)
}
