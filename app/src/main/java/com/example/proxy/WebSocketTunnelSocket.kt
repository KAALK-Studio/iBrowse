package com.example.proxy

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import kotlin.math.min

/**
 * Lightweight RFC 6455 WebSocket client tunnel over an already-connected Socket/SSLSocket.
 * Exposes binary WebSocket frames as a clean InputStream/OutputStream pair.
 */
class WebSocketTunnelSocket private constructor(
    private val underlyingSocket: Socket
) : Closeable {

    private val rawIn = underlyingSocket.getInputStream()
    private val rawOut = underlyingSocket.getOutputStream()
    private val random = SecureRandom()

    val inputStream: InputStream = WsInputStream()
    val outputStream: OutputStream = WsOutputStream()

    override fun close() {
        runCatching {
            writeFrame(opcode = 0x08, payload = ByteArray(0), offset = 0, length = 0)
        }
        runCatching { underlyingSocket.close() }
    }

    companion object {
        fun upgrade(
            socket: Socket,
            hostHeader: String,
            path: String
        ): WebSocketTunnelSocket {
            val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val wsKey = Base64.encodeToString(nonce, Base64.NO_WRAP)
            val cleanPath = if (path.isBlank()) "/" else if (path.startsWith("/")) path else "/$path"

            val request = buildString {
                append("GET ").append(cleanPath).append(" HTTP/1.1\r\n")
                append("Host: ").append(hostHeader).append("\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                append("User-Agent: Mozilla/5.0 (Linux; Android 15) Chrome/131.0.0.0\r\n")
                append("\r\n")
            }

            val out = socket.getOutputStream()
            out.write(request.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()

            val inp = socket.getInputStream()
            val headerBytes = readHttpResponseHeader(inp)
                ?: throw IOException("WebSocket server closed before HTTP 101 handshake")
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val statusLine = headerText.lineSequence().firstOrNull().orEmpty()
            if (!statusLine.contains("101")) {
                throw IOException("WebSocket upgrade failed: $statusLine")
            }
            return WebSocketTunnelSocket(socket)
        }

        private fun readHttpResponseHeader(input: InputStream): ByteArray? {
            val buf = ByteArrayOutputStream()
            var state = 0
            while (buf.size() < 16384) {
                val b = input.read()
                if (b == -1) return null
                buf.write(b)
                state = when (state) {
                    0 -> if (b == '\r'.code) 1 else 0
                    1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                    2 -> if (b == '\r'.code) 3 else 0
                    3 -> if (b == '\n'.code) return buf.toByteArray() else 0
                    else -> 0
                }
            }
            return null
        }
    }

    @Synchronized
    private fun writeFrame(opcode: Int, payload: ByteArray, offset: Int, length: Int) {
        val header = ByteArrayOutputStream(14)
        header.write(0x80 or (opcode and 0x0F)) // FIN=1

        when {
            length <= 125 -> header.write(0x80 or length) // Masked=1
            length <= 65535 -> {
                header.write(0x80 or 126)
                header.write((length ushr 8) and 0xFF)
                header.write(length and 0xFF)
            }
            else -> {
                header.write(0x80 or 127)
                val l = length.toLong()
                for (shift in 56 downTo 0 step 8) {
                    header.write(((l ushr shift) and 0xFF).toInt())
                }
            }
        }

        val mask = ByteArray(4)
        random.nextBytes(mask)
        header.write(mask)

        val maskedPayload = ByteArray(length)
        for (i in 0 until length) {
            maskedPayload[i] = (payload[offset + i].toInt() xor mask[i and 3].toInt()).toByte()
        }

        rawOut.write(header.toByteArray())
        if (length > 0) {
            rawOut.write(maskedPayload)
        }
        rawOut.flush()
    }

    private inner class WsOutputStream : OutputStream() {
        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            var pos = off
            var remaining = len
            while (remaining > 0) {
                val chunk = min(remaining, 16384)
                writeFrame(opcode = 0x02, payload = b, offset = pos, length = chunk)
                pos += chunk
                remaining -= chunk
            }
        }

        override fun flush() {
            rawOut.flush()
        }

        override fun close() {
            this@WebSocketTunnelSocket.close()
        }
    }

    private inner class WsInputStream : InputStream() {
        private var currentFrame: ByteArray = ByteArray(0)
        private var cursor: Int = 0
        private var closed: Boolean = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (cursor >= currentFrame.size) {
                if (closed) return -1
                if (!readNextDataFrame()) {
                    closed = true
                    return -1
                }
            }
            val avail = min(len, currentFrame.size - cursor)
            System.arraycopy(currentFrame, cursor, b, off, avail)
            cursor += avail
            return avail
        }

        override fun close() {
            closed = true
            this@WebSocketTunnelSocket.close()
        }

        private fun readNextDataFrame(): Boolean {
            while (true) {
                val b0 = rawIn.read()
                if (b0 == -1) return false
                val b1 = rawIn.read()
                if (b1 == -1) return false

                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                val len7 = b1 and 0x7F
                val payloadLen = when (len7) {
                    126 -> {
                        val buf = readExactRaw(2)
                        ((buf[0].toInt() and 0xFF) shl 8) or (buf[1].toInt() and 0xFF)
                    }
                    127 -> {
                        val buf = readExactRaw(8)
                        var l = 0L
                        for (i in 0 until 8) {
                            l = (l shl 8) or (buf[i].toInt() and 0xFF).toLong()
                        }
                        if (l > 4 * 1024 * 1024) throw IOException("WebSocket frame too large")
                        l.toInt()
                    }
                    else -> len7
                }

                val maskKey = if (masked) readExactRaw(4) else null
                val data = if (payloadLen > 0) readExactRaw(payloadLen) else ByteArray(0)
                if (maskKey != null) {
                    for (i in data.indices) {
                        data[i] = (data[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x00, 0x01, 0x02 -> {
                        if (data.isNotEmpty()) {
                            currentFrame = data
                            cursor = 0
                            return true
                        }
                    }
                    0x08 -> return false // Close
                    0x09 -> {
                        // Ping -> respond with Pong
                        runCatching { writeFrame(0x0A, data, 0, data.size) }
                    }
                    0x0A -> Unit // Pong
                }
            }
        }

        private fun readExactRaw(count: Int): ByteArray {
            val out = ByteArray(count)
            var offset = 0
            while (offset < count) {
                val n = rawIn.read(out, offset, count - offset)
                if (n == -1) throw EOFException("Unexpected WebSocket EOF")
                offset += n
            }
            return out
        }
    }
}
