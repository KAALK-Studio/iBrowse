package com.example.proxy

import com.example.model.SshConfig
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * Pure-JVM SSH client powered by JSch supporting direct SSH tunneling, ProxyJump (-J) chaining,
 * shared connection multiplexing across all tabs, and automatic dead-session recovery.
 */
class SshTunnelManager {

    private val connectMutex = Mutex()

    @Volatile
    private var jumpSession: Session? = null

    @Volatile
    private var targetSession: Session? = null

    @Volatile
    private var lastConfig: SshConfig? = null

    val isConnected: Boolean
        get() = targetSession?.isConnected == true &&
            (jumpSession == null || jumpSession?.isConnected == true)

    suspend fun connect(config: SshConfig): Result<Unit> = connectMutex.withLock {
        withContext(Dispatchers.IO) {
            connectInternal(config)
        }
    }

    suspend fun ensureConnected(config: SshConfig? = lastConfig): Result<Unit> = connectMutex.withLock {
        withContext(Dispatchers.IO) {
            if (isConnected) {
                return@withContext Result.success(Unit)
            }
            val cfg = config ?: lastConfig
                ?: return@withContext Result.failure(IllegalStateException("Missing SSH configuration"))
            connectInternal(cfg)
        }
    }

    /**
     * Verifies whether the active SSH session can still pass a keepalive packet.
     * Useful right after Wi-Fi <-> Cellular handovers where TCP sockets stall silently.
     */
    suspend fun verifyAliveOrReconnect(config: SshConfig? = lastConfig): Result<Unit> = connectMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = targetSession
            if (current != null && current.isConnected && (jumpSession == null || jumpSession?.isConnected == true)) {
                val alive = runCatching {
                    jumpSession?.sendKeepAliveMsg()
                    current.sendKeepAliveMsg()
                    true
                }.getOrDefault(false)
                if (alive) {
                    return@withContext Result.success(Unit)
                }
            }
            val cfg = config ?: lastConfig
                ?: return@withContext Result.failure(IllegalStateException("Missing SSH configuration"))
            connectInternal(cfg)
        }
    }

    private fun connectInternal(config: SshConfig): Result<Unit> {
        lastConfig = config
        disconnectInternal()

        val host = config.host.trim()
        if (host.isBlank() || config.username.isBlank()) {
            return Result.failure(IllegalArgumentException("SSH host and username are required"))
        }

        return runCatching {
            val jsch = JSch()

            if (config.jumpEnabled && config.jumpHost.isNotBlank()) {
                val jUser = config.jumpUsername.trim().ifBlank { config.username.trim() }
                val jHost = config.jumpHost.trim()
                val jPort = config.jumpPort.coerceIn(1, 65535)

                if (config.jumpPrivateKeyPem.isNotBlank()) {
                    jsch.addIdentity(
                        "jump_key",
                        config.jumpPrivateKeyPem.trim().toByteArray(StandardCharsets.UTF_8),
                        null,
                        config.jumpPassword.takeIf { it.isNotEmpty() }?.toByteArray(StandardCharsets.UTF_8)
                    )
                }

                val jSession = jsch.getSession(jUser, jHost, jPort).apply {
                    if (config.jumpPrivateKeyPem.isBlank() && config.jumpPassword.isNotEmpty()) {
                        setPassword(config.jumpPassword)
                    }
                    setConfig("StrictHostKeyChecking", "no")
                    setConfig("TCPKeepAlive", "yes")
                    setServerAliveInterval(8_000)
                    setServerAliveCountMax(2)
                }
                jSession.connect(10_000)
                jumpSession = jSession

                val forwardedPort = jSession.setPortForwardingL(0, host, config.port.coerceIn(1, 65535))
                targetSession = connectTargetSession(
                    jsch = jsch,
                    connectHost = "127.0.0.1",
                    connectPort = forwardedPort,
                    config = config
                )
            } else {
                targetSession = connectTargetSession(
                    jsch = jsch,
                    connectHost = host,
                    connectPort = config.port.coerceIn(1, 65535),
                    config = config
                )
            }
            Unit
        }.onFailure {
            disconnectInternal()
        }
    }

    private fun connectTargetSession(
        jsch: JSch,
        connectHost: String,
        connectPort: Int,
        config: SshConfig
    ): Session {
        if (config.privateKeyPem.isNotBlank()) {
            jsch.addIdentity(
                "target_key",
                config.privateKeyPem.trim().toByteArray(StandardCharsets.UTF_8),
                null,
                config.password.takeIf { it.isNotEmpty() }?.toByteArray(StandardCharsets.UTF_8)
            )
        }
        val session = jsch.getSession(config.username.trim(), connectHost, connectPort).apply {
            if (config.privateKeyPem.isBlank() && config.password.isNotEmpty()) {
                setPassword(config.password)
            }
            setConfig("StrictHostKeyChecking", "no")
            setConfig("TCPKeepAlive", "yes")
            setServerAliveInterval(8_000)
            setServerAliveCountMax(2)
        }
        session.connect(10_000)
        return session
    }

    /**
     * Opens a multiplexed direct-tcpip channel on the shared SSH session.
     * If the SSH session dropped silently, transparently rebuilds it once and retries.
     */
    suspend fun openDirectTcpIp(
        destHost: String,
        destPort: Int,
        config: SshConfig? = lastConfig
    ): ChannelDirectTCPIP = withContext(Dispatchers.IO) {
        if (!isConnected) {
            ensureConnected(config).getOrThrow()
        }

        val firstAttempt = runCatching {
            openChannelOnce(destHost, destPort)
        }
        if (firstAttempt.isSuccess) {
            return@withContext firstAttempt.getOrThrow()
        }

        val firstError = firstAttempt.exceptionOrNull()
        val shouldHealSession = !isConnected || (config != null && config.host.isNotBlank())
        if (!shouldHealSession) {
            throw (firstError as? IOException) ?: IOException(firstError?.message ?: "SSH channel failed", firstError)
        }

        // Force-check / reconnect the shared SSH session if dead, then retry opening the channel once
        verifyAliveOrReconnect(config).getOrElse { reconnectErr ->
            throw IOException(reconnectErr.message ?: firstError?.message ?: "SSH reconnect failed", reconnectErr)
        }

        return@withContext runCatching {
            openChannelOnce(destHost, destPort)
        }.getOrElse { retryErr ->
            throw (retryErr as? IOException) ?: IOException(retryErr.message ?: "SSH channel failed", retryErr)
        }
    }

    private fun openChannelOnce(destHost: String, destPort: Int): ChannelDirectTCPIP {
        val session = targetSession
            ?: throw IOException("SSH session is not connected")
        if (!session.isConnected) {
            throw IOException("SSH session disconnected")
        }
        val channel = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
        channel.setHost(destHost)
        channel.setPort(destPort)
        channel.connect(8_000)
        return channel
    }

    fun disconnect() {
        synchronized(this) {
            disconnectInternal()
        }
    }

    private fun disconnectInternal() {
        runCatching { targetSession?.disconnect() }
        targetSession = null
        runCatching { jumpSession?.disconnect() }
        jumpSession = null
    }
}
