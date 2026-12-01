package com.example.proxy

import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.min

interface TunnelStream : Closeable {
    val inputStream: InputStream
    val outputStream: OutputStream
}

/**
 * Pure-Kotlin V2Ray / Xray direct client engine (no external VPN/v2rayNG app required).
 * Supports direct TCP, TLS (SNI + ALPN), and RFC 6455 WebSocket (WS/WSS) transports with
 * VLESS, Trojan, Shadowsocks AEAD, and VMess AEAD (alterId=0) handshakes.
 */
object V2RayClientEngine {

    private const val CONNECT_TIMEOUT_MS = 6500
    private const val IO_TIMEOUT_MS = 35_000

    fun probeEndpoint(endpoint: ParsedV2RayEndpoint): Long {
        validateTransportSupported(endpoint)
        val start = System.currentTimeMillis()
        var ws: WebSocketTunnelSocket? = null
        var socket: Socket? = null
        try {
            val (s, w) = openTransport(endpoint)
            socket = s
            ws = w
            return (System.currentTimeMillis() - start).coerceAtLeast(1L)
        } finally {
            runCatching { ws?.close() }
            runCatching { socket?.close() }
        }
    }

    fun openTunnel(
        endpoint: ParsedV2RayEndpoint,
        destHost: String,
        destPort: Int
    ): TunnelStream {
        validateTransportSupported(endpoint)
        val (rawSocket, wsSocket) = openTransport(endpoint)
        return try {
            val baseIn = wsSocket?.inputStream ?: rawSocket.getInputStream()
            val baseOut = wsSocket?.outputStream ?: rawSocket.getOutputStream()
            val closeHandle = Closeable {
                runCatching { wsSocket?.close() }
                runCatching { rawSocket.close() }
            }

            when (endpoint.scheme.uppercase()) {
                "VLESS" -> {
                    val header = buildVlessRequestHeader(endpoint.idOrPassword, destHost, destPort)
                    baseOut.write(header)
                    baseOut.flush()
                    val wrappedIn = VlessResponseInputStream(baseIn)
                    SimpleTunnelStream(wrappedIn, baseOut, closeHandle)
                }
                "TROJAN" -> {
                    val header = buildTrojanRequestHeader(endpoint.idOrPassword, destHost, destPort)
                    baseOut.write(header)
                    baseOut.flush()
                    SimpleTunnelStream(baseIn, baseOut, closeHandle)
                }
                "SS" -> {
                    openShadowsocksAeadStream(endpoint, destHost, destPort, baseIn, baseOut, closeHandle)
                }
                "VMESS" -> {
                    openVmessAeadStream(endpoint, destHost, destPort, baseIn, baseOut, closeHandle)
                }
                else -> throw IOException("Unsupported V2Ray protocol: ${endpoint.scheme}")
            }
        } catch (e: Exception) {
            runCatching { wsSocket?.close() }
            runCatching { rawSocket.close() }
            throw e
        }
    }

    private fun validateTransportSupported(endpoint: ParsedV2RayEndpoint) {
        if (endpoint.host.isBlank() || endpoint.port !in 1..65535) {
            throw IOException("Invalid V2Ray server host or port")
        }
        val net = endpoint.network.lowercase()
        if (net !in listOf("tcp", "ws", "raw", "")) {
            throw IOException("Transport \"$net\" requires External Local Core mode (built-in engine supports TCP & WebSocket)")
        }
        val sec = endpoint.security.lowercase()
        if (sec == "reality") {
            throw IOException("XTLS-Reality requires External Local Core mode (built-in engine supports TLS & None)")
        }
        if (endpoint.scheme.equals("VMess", ignoreCase = true) && endpoint.vmessAlterId != 0) {
            throw IOException("Legacy VMess alterId=${endpoint.vmessAlterId} requires AEAD (set alterId=0) or External Core")
        }
    }

    private fun openTransport(endpoint: ParsedV2RayEndpoint): Pair<Socket, WebSocketTunnelSocket?> {
        val tcpSocket = Socket()
        try {
            tcpSocket.connect(InetSocketAddress(endpoint.host, endpoint.port), CONNECT_TIMEOUT_MS)
            tcpSocket.soTimeout = IO_TIMEOUT_MS
            tcpSocket.tcpNoDelay = true

            val transportSocket: Socket = if (endpoint.security.equals("tls", ignoreCase = true)) {
                val sniHost = endpoint.sni.ifBlank { endpoint.host }
                val sslFactory = if (endpoint.allowInsecure) {
                    insecureSslFactory()
                } else {
                    SSLSocketFactory.getDefault() as SSLSocketFactory
                }
                val ssl = sslFactory.createSocket(tcpSocket, sniHost, endpoint.port, true) as SSLSocket
                ssl.soTimeout = IO_TIMEOUT_MS
                val params = ssl.sslParameters
                runCatching {
                    params.serverNames = listOf(SNIHostName(sniHost))
                }
                val alpnList = if (endpoint.network.equals("ws", ignoreCase = true)) {
                    listOf("http/1.1")
                } else {
                    endpoint.alpn.ifEmpty { listOf("h2", "http/1.1") }
                }
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        params.applicationProtocols = alpnList.toTypedArray()
                    }
                }
                ssl.sslParameters = params
                ssl.startHandshake()
                ssl
            } else {
                tcpSocket
            }

            return if (endpoint.network.equals("ws", ignoreCase = true)) {
                val hostHdr = endpoint.wsHost.ifBlank { endpoint.sni }.ifBlank { endpoint.host }
                val ws = WebSocketTunnelSocket.upgrade(
                    socket = transportSocket,
                    hostHeader = hostHdr,
                    path = endpoint.wsPath
                )
                transportSocket to ws
            } else {
                transportSocket to null
            }
        } catch (e: Exception) {
            runCatching { tcpSocket.close() }
            throw IOException("V2Ray transport error (${endpoint.host}:${endpoint.port}): ${e.message}", e)
        }
    }

    internal fun buildVlessRequestHeader(uuidStr: String, destHost: String, destPort: Int): ByteArray {
        val uuid = runCatching { UUID.fromString(uuidStr.trim()) }
            .getOrElse { throw IOException("Invalid VLESS UUID") }
        val out = ByteArrayOutputStream(64)
        out.write(0x00) // Version 0
        val bb = ByteBuffer.allocate(16)
        bb.putLong(uuid.mostSignificantBits)
        bb.putLong(uuid.leastSignificantBits)
        out.write(bb.array())
        out.write(0x00) // Addons length 0
        out.write(0x01) // Command TCP
        out.write((destPort ushr 8) and 0xFF)
        out.write(destPort and 0xFF)

        val ipv4 = parseIpv4OrNull(destHost)
        if (ipv4 != null) {
            out.write(0x01) // VLESS IPv4
            out.write(ipv4)
        } else {
            val domainBytes = destHost.toByteArray(StandardCharsets.UTF_8)
            if (domainBytes.size > 255) throw IOException("Destination domain too long")
            out.write(0x02) // VLESS Domain
            out.write(domainBytes.size)
            out.write(domainBytes)
        }
        return out.toByteArray()
    }

    internal fun buildTrojanRequestHeader(password: String, destHost: String, destPort: Int): ByteArray {
        val hashHex = sha224Hex(password)
        val out = ByteArrayOutputStream(128)
        out.write(hashHex.toByteArray(StandardCharsets.US_ASCII))
        out.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
        out.write(0x01) // Command CONNECT
        out.write(buildSocks5Address(destHost, destPort))
        out.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
        return out.toByteArray()
    }

    private fun buildSocks5Address(destHost: String, destPort: Int): ByteArray {
        val out = ByteArrayOutputStream(64)
        val ipv4 = parseIpv4OrNull(destHost)
        if (ipv4 != null) {
            out.write(0x01)
            out.write(ipv4)
        } else {
            val domainBytes = destHost.toByteArray(StandardCharsets.UTF_8)
            out.write(0x03)
            out.write(domainBytes.size)
            out.write(domainBytes)
        }
        out.write((destPort ushr 8) and 0xFF)
        out.write(destPort and 0xFF)
        return out.toByteArray()
    }

    private fun parseIpv4OrNull(host: String): ByteArray? {
        val parts = host.split(".")
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0 until 4) {
            val num = parts[i].toIntOrNull() ?: return null
            if (num !in 0..255) return null
            out[i] = num.toByte()
        }
        return out
    }

    internal fun sha224Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-224")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---- Shadowsocks AEAD (aes-128-gcm / aes-256-gcm / chacha20-poly1305) ----

    private fun openShadowsocksAeadStream(
        endpoint: ParsedV2RayEndpoint,
        destHost: String,
        destPort: Int,
        baseIn: InputStream,
        baseOut: OutputStream,
        closeHandle: Closeable
    ): TunnelStream {
        val method = endpoint.ssMethod.lowercase()
        val (keySize, useChaCha) = when (method) {
            "aes-128-gcm" -> 16 to false
            "aes-256-gcm" -> 32 to false
            "chacha20-ietf-poly1305", "chacha20-poly1305" -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    throw IOException("Shadowsocks chacha20-poly1305 requires Android 9+; use aes-256-gcm/aes-128-gcm")
                }
                32 to true
            }
            else -> throw IOException("Unsupported Shadowsocks cipher: $method")
        }

        val masterKey = evpBytesToKey(endpoint.idOrPassword.toByteArray(StandardCharsets.UTF_8), keySize)
        val clientSalt = ByteArray(keySize).also { SecureRandom().nextBytes(it) }
        val writeSubKey = hkdfSha1SsSubkey(masterKey, clientSalt, keySize)
        baseOut.write(clientSalt)
        baseOut.flush()

        val ssOut = ShadowsocksAeadOutputStream(baseOut, writeSubKey, useChaCha)
        // Send SOCKS5 target header as first encrypted chunk
        ssOut.write(buildSocks5Address(destHost, destPort))
        ssOut.flush()

        val ssIn = ShadowsocksAeadInputStream(baseIn, masterKey, keySize, useChaCha)
        return SimpleTunnelStream(ssIn, ssOut, closeHandle)
    }

    private fun evpBytesToKey(password: ByteArray, keyLen: Int): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        val out = ByteArrayOutputStream()
        var prev: ByteArray? = null
        while (out.size() < keyLen) {
            md5.reset()
            if (prev != null) md5.update(prev)
            md5.update(password)
            prev = md5.digest()
            out.write(prev)
        }
        return out.toByteArray().copyOf(keyLen)
    }

    private fun hkdfSha1SsSubkey(ikm: ByteArray, salt: ByteArray, len: Int): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA1").apply {
            init(SecretKeySpec(if (salt.isEmpty()) ByteArray(20) else salt, "HmacSHA1"))
        }
        val prk = prkMac.doFinal(ikm)
        val info = "ss-subkey".toByteArray(StandardCharsets.US_ASCII)
        val okm = ByteArrayOutputStream()
        var prev = ByteArray(0)
        var counter = 1
        while (okm.size() < len) {
            val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(prk, "HmacSHA1")) }
            mac.update(prev)
            mac.update(info)
            mac.update(counter.toByte())
            prev = mac.doFinal()
            okm.write(prev)
            counter++
        }
        return okm.toByteArray().copyOf(len)
    }

    private fun incrementLittleEndianNonce(nonce: ByteArray) {
        for (i in nonce.indices) {
            val v = (nonce[i].toInt() and 0xFF) + 1
            nonce[i] = v.toByte()
            if (v <= 0xFF) break
        }
    }

    private fun aeadCipher(encrypt: Boolean, key: ByteArray, nonce: ByteArray, useChaCha: Boolean): Cipher {
        val algoName = if (useChaCha) "ChaCha20-Poly1305" else "AES/GCM/NoPadding"
        val keySpec = SecretKeySpec(key, if (useChaCha) "ChaCha20" else "AES")
        val cipher = Cipher.getInstance(algoName)
        if (useChaCha) {
            cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(nonce))
        } else {
            cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, nonce))
        }
        return cipher
    }

    private class ShadowsocksAeadOutputStream(
        private val out: OutputStream,
        private val subKey: ByteArray,
        private val useChaCha: Boolean
    ) : OutputStream() {
        private val nonce = ByteArray(12)

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        @Synchronized
        override fun write(b: ByteArray, off: Int, len: Int) {
            var pos = off
            var rem = len
            while (rem > 0) {
                val chunkLen = min(rem, 0x3FFF)
                val lenBytes = byteArrayOf(((chunkLen ushr 8) and 0x3F).toByte(), (chunkLen and 0xFF).toByte())
                val encLen = aeadCipher(true, subKey, nonce, useChaCha).doFinal(lenBytes)
                incrementLittleEndianNonce(nonce)

                val encPayload = aeadCipher(true, subKey, nonce, useChaCha).doFinal(b, pos, chunkLen)
                incrementLittleEndianNonce(nonce)

                out.write(encLen)
                out.write(encPayload)
                pos += chunkLen
                rem -= chunkLen
            }
        }

        override fun flush() = out.flush()
    }

    private class ShadowsocksAeadInputStream(
        private val inp: InputStream,
        private val masterKey: ByteArray,
        private val keySize: Int,
        private val useChaCha: Boolean
    ) : InputStream() {
        private var subKey: ByteArray? = null
        private val nonce = ByteArray(12)
        private var buf = ByteArray(0)
        private var cursor = 0

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (cursor >= buf.size) {
                if (!readNextChunk()) return -1
            }
            val avail = min(len, buf.size - cursor)
            System.arraycopy(buf, cursor, b, off, avail)
            cursor += avail
            return avail
        }

        private fun readNextChunk(): Boolean {
            if (subKey == null) {
                val salt = tryReadExactOrNull(inp, keySize) ?: return false
                subKey = hkdfSha1SsSubkey(masterKey, salt, keySize)
            }
            val key = subKey!!
            val encLen = tryReadExactOrNull(inp, 2 + 16) ?: return false
            val decLen = aeadCipher(false, key, nonce, useChaCha).doFinal(encLen)
            incrementLittleEndianNonce(nonce)

            val payloadLen = ((decLen[0].toInt() and 0x3F) shl 8) or (decLen[1].toInt() and 0xFF)
            val encPayload = readExact(inp, payloadLen + 16)
            buf = aeadCipher(false, key, nonce, useChaCha).doFinal(encPayload)
            incrementLittleEndianNonce(nonce)
            cursor = 0
            return true
        }
    }

    // ---- VMess AEAD (alterId = 0) ----

    private fun openVmessAeadStream(
        endpoint: ParsedV2RayEndpoint,
        destHost: String,
        destPort: Int,
        baseIn: InputStream,
        baseOut: OutputStream,
        closeHandle: Closeable
    ): TunnelStream {
        val uuid = runCatching { UUID.fromString(endpoint.idOrPassword.trim()) }
            .getOrElse { throw IOException("Invalid VMess UUID") }
        val uuidBytes = ByteBuffer.allocate(16).apply {
            putLong(uuid.mostSignificantBits)
            putLong(uuid.leastSignificantBits)
        }.array()

        val cmdKey = md5(uuidBytes + "c48619fe-8f02-49e0-b9e9-edf763e17e21".toByteArray(StandardCharsets.US_ASCII))
        val rand = SecureRandom()
        val reqBodyIv = ByteArray(16).also { rand.nextBytes(it) }
        val reqBodyKey = ByteArray(16).also { rand.nextBytes(it) }
        val respVerify = rand.nextInt(256) and 0xFF
        val secByte = 0x03 // AES-128-GCM

        val cmdPayload = ByteArrayOutputStream(128).apply {
            write(1) // Version
            write(reqBodyIv)
            write(reqBodyKey)
            write(respVerify)
            write(0x01) // Option: S (Standard format)
            write((0 shl 4) or secByte) // P=0 padding, Sec=AES-128-GCM
            write(0x00) // Reserved
            write(0x01) // Cmd TCP
            write((destPort ushr 8) and 0xFF)
            write(destPort and 0xFF)
            val ipv4 = parseIpv4OrNull(destHost)
            if (ipv4 != null) {
                write(0x01)
                write(ipv4)
            } else {
                val dom = destHost.toByteArray(StandardCharsets.UTF_8)
                write(0x02)
                write(dom.size)
                write(dom)
            }
        }.toByteArray()

        val fnv = fnv1a32(cmdPayload)
        val plainCmdWithChecksum = cmdPayload + ByteBuffer.allocate(4).putInt(fnv).array()

        val timestampSec = System.currentTimeMillis() / 1000L
        val authId = buildVmessAuthId(cmdKey, timestampSec, rand)
        val nonce = ByteArray(8).also { rand.nextBytes(it) }

        val lenKey = vmessKdf16(cmdKey, "VMess Header AEAD Key_Length", authId, nonce)
        val lenNonce = vmessKdf12(cmdKey, "VMess Header AEAD Nonce_Length", authId, nonce)
        val lenBytes = byteArrayOf(((plainCmdWithChecksum.size ushr 8) and 0xFF).toByte(), (plainCmdWithChecksum.size and 0xFF).toByte())
        val encHeaderLen = aesGcmEncrypt(lenKey, lenNonce, lenBytes, authId)

        val hdrKey = vmessKdf16(cmdKey, "VMess Header AEAD Key", authId, nonce)
        val hdrNonce = vmessKdf12(cmdKey, "VMess Header AEAD Nonce", authId, nonce)
        val encHeader = aesGcmEncrypt(hdrKey, hdrNonce, plainCmdWithChecksum, authId)

        baseOut.write(authId)
        baseOut.write(encHeaderLen)
        baseOut.write(nonce)
        baseOut.write(encHeader)
        baseOut.flush()

        val respBodyKey = sha256(reqBodyKey).copyOf(16)
        val respBodyIv = sha256(reqBodyIv).copyOf(16)

        val vOut = VmessGcmOutputStream(baseOut, reqBodyKey, reqBodyIv)
        val vIn = VmessGcmInputStream(baseIn, respBodyKey, respBodyIv, respVerify)
        return SimpleTunnelStream(vIn, vOut, closeHandle)
    }

    private fun buildVmessAuthId(cmdKey: ByteArray, timestamp: Long, rand: SecureRandom): ByteArray {
        val raw = ByteArrayOutputStream(16)
        val bb = ByteBuffer.allocate(12)
        bb.putLong(timestamp)
        bb.putInt(rand.nextInt())
        val first12 = bb.array()
        val crc = java.util.zip.CRC32().apply { update(first12) }.value.toInt()
        raw.write(first12)
        raw.write(ByteBuffer.allocate(4).putInt(crc).array())
        val aesKey = vmessKdf16(cmdKey, "AES Auth ID Encryption")
        val cipher = Cipher.getInstance("AES/ECB/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"))
        }
        return cipher.doFinal(raw.toByteArray())
    }

    private fun vmessKdf16(key: ByteArray, vararg parts: Any): ByteArray {
        return vmessKdfFull(key, *parts).copyOf(16)
    }

    private fun vmessKdf12(key: ByteArray, vararg parts: Any): ByteArray {
        return vmessKdfFull(key, *parts).copyOf(12)
    }

    private class NestedHmac(private val inner: NestedHmac?, private val hmacKey: ByteArray) {
        fun compute(data: ByteArray): ByteArray {
            val blockSize = 64
            val k = if (hmacKey.size > blockSize) baseDigest(hmacKey) else hmacKey
            val ipad = ByteArray(blockSize) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x36).toByte() }
            val opad = ByteArray(blockSize) { i -> ((if (i < k.size) k[i].toInt() else 0) xor 0x5c).toByte() }
            val innerHash = baseDigest(ipad + data)
            return baseDigest(opad + innerHash)
        }

        private fun baseDigest(input: ByteArray): ByteArray {
            return inner?.compute(input) ?: MessageDigest.getInstance("SHA-256").digest(input)
        }
    }

    private fun vmessKdfFull(key: ByteArray, vararg parts: Any): ByteArray {
        var creator = NestedHmac(null, "VMess AEAD KDF".toByteArray(StandardCharsets.US_ASCII))
        for (p in parts) {
            val keyBytes = when (p) {
                is String -> p.toByteArray(StandardCharsets.UTF_8)
                is ByteArray -> p
                else -> continue
            }
            creator = NestedHmac(creator, keyBytes)
        }
        return creator.compute(key)
    }

    private fun aesGcmEncrypt(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray?): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            if (aad != null) updateAAD(aad)
        }
        return cipher.doFinal(plain)
    }

    private fun aesGcmDecrypt(key: ByteArray, nonce: ByteArray, enc: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        }
        return cipher.doFinal(enc)
    }

    private class VmessGcmOutputStream(
        private val out: OutputStream,
        private val bodyKey: ByteArray,
        private val bodyIv: ByteArray
    ) : OutputStream() {
        private var count = 0

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        @Synchronized
        override fun write(b: ByteArray, off: Int, len: Int) {
            var pos = off
            var rem = len
            while (rem > 0) {
                val chunkLen = min(rem, 16360)
                val encLen = chunkLen + 16
                val nonce = ByteArray(12)
                nonce[0] = ((count ushr 8) and 0xFF).toByte()
                nonce[1] = (count and 0xFF).toByte()
                System.arraycopy(bodyIv, 2, nonce, 2, 10)
                count++

                val encrypted = aesGcmEncrypt(bodyKey, nonce, b.copyOfRange(pos, pos + chunkLen), null)
                out.write((encLen ushr 8) and 0xFF)
                out.write(encLen and 0xFF)
                out.write(encrypted)
                pos += chunkLen
                rem -= chunkLen
            }
        }

        override fun flush() = out.flush()
    }

    private class VmessGcmInputStream(
        private val inp: InputStream,
        private val respKey: ByteArray,
        private val respIv: ByteArray,
        private val expectedVerify: Int
    ) : InputStream() {
        private var headerStripped = false
        private var count = 0
        private var buf = ByteArray(0)
        private var cursor = 0

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (cursor >= buf.size) {
                if (!readNextChunk()) return -1
            }
            val avail = min(len, buf.size - cursor)
            System.arraycopy(buf, cursor, b, off, avail)
            cursor += avail
            return avail
        }

        private fun readNextChunk(): Boolean {
            if (!headerStripped) {
                val hdrLenKey = vmessKdf16(respKey, "AEAD Resp Header Len Key")
                val hdrLenIv = vmessKdf12(respIv, "AEAD Resp Header Len IV")
                val encLen = tryReadExactOrNull(inp, 2 + 16) ?: return false
                val decLen = aesGcmDecrypt(hdrLenKey, hdrLenIv, encLen)
                val hdrLen = ((decLen[0].toInt() and 0xFF) shl 8) or (decLen[1].toInt() and 0xFF)
                val encHdr = readExact(inp, hdrLen + 16)
                val hdrKey = vmessKdf16(respKey, "AEAD Resp Header Key")
                val hdrIv = vmessKdf12(respIv, "AEAD Resp Header IV")
                val hdr = aesGcmDecrypt(hdrKey, hdrIv, encHdr)
                if (hdr.isEmpty() || (hdr[0].toInt() and 0xFF) != expectedVerify) {
                    throw IOException("VMess response verification mismatch")
                }
                headerStripped = true
            }

            val lenBytes = tryReadExactOrNull(inp, 2) ?: return false
            val totalLen = ((lenBytes[0].toInt() and 0xFF) shl 8) or (lenBytes[1].toInt() and 0xFF)
            if (totalLen <= 16) return false
            val encPayload = readExact(inp, totalLen)
            val nonce = ByteArray(12)
            nonce[0] = ((count ushr 8) and 0xFF).toByte()
            nonce[1] = (count and 0xFF).toByte()
            System.arraycopy(respIv, 2, nonce, 2, 10)
            count++
            buf = aesGcmDecrypt(respKey, nonce, encPayload)
            cursor = 0
            return true
        }
    }

    // ---- Helpers ----

    private class VlessResponseInputStream(private val delegate: InputStream) : InputStream() {
        private var headerRead = false

        override fun read(): Int {
            ensureHeaderStripped()
            return delegate.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            ensureHeaderStripped()
            return delegate.read(b, off, len)
        }

        override fun close() = delegate.close()

        private fun ensureHeaderStripped() {
            if (headerRead) return
            headerRead = true
            val ver = delegate.read()
            if (ver == -1) return
            val addonsLen = delegate.read()
            if (addonsLen > 0) {
                readExact(delegate, addonsLen)
            }
        }
    }

    private class SimpleTunnelStream(
        override val inputStream: InputStream,
        override val outputStream: OutputStream,
        private val closeable: Closeable
    ) : TunnelStream {
        override fun close() {
            closeable.close()
        }
    }

    private fun insecureSslFactory(): SSLSocketFactory {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
        )
        val sc = SSLContext.getInstance("TLS")
        sc.init(null, trustAll, SecureRandom())
        return sc.socketFactory
    }

    private fun md5(data: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(data)
    private fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    private fun fnv1a32(data: ByteArray): Int {
        var hash = 0x811c9dc5.toInt()
        for (b in data) {
            hash = hash xor (b.toInt() and 0xFF)
            hash *= 0x01000193
        }
        return hash
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(buf, off, count - off)
            if (n == -1) throw EOFException("Unexpected stream EOF")
            off += n
        }
        return buf
    }

    private fun tryReadExactOrNull(input: InputStream, count: Int): ByteArray? {
        val buf = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(buf, off, count - off)
            if (n == -1) {
                return if (off == 0) null else throw EOFException("Truncated chunk")
            }
            off += n
        }
        return buf
    }
}
