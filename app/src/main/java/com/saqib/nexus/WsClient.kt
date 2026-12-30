package com.saqib.nexus

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom

class WsClient(private val server: String, private val token: String) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: OutputStream? = null
    private val sendLock = Any()

    fun connect() {
        val uri = URI(server)
        val host = uri.host ?: throw IllegalArgumentException("Server IP galat hai")
        val httpPort = if (uri.port == -1) 8765 else uri.port
        val wsPort = httpPort + 1
        val sock = Socket()
        sock.connect(InetSocketAddress(host, wsPort), 5000)
        sock.soTimeout = 10_000
        socket = sock
        input = BufferedInputStream(sock.getInputStream())
        output = sock.getOutputStream()

        val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val request = "GET /ws HTTP/1.1\r\n" +
            "Host: $host:$wsPort\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "Sec-WebSocket-Key: $key\r\n" +
            "Sec-WebSocket-Version: 13\r\n" +
            "Authorization: Bearer $token\r\n" +
            "\r\n"
        output?.write(request.toByteArray())
        output?.flush()

        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val b = input?.read() ?: -1
            if (b == -1) throw IllegalStateException("WebSocket band ho gaya")
            header.append(b.toChar())
            if (header.length > 8192) throw IllegalStateException("WebSocket header galat hai")
        }
        if (!header.contains("101")) {
            // Check for specific error codes
            when {
                header.contains("401") -> throw IllegalStateException("Token ghalat hai — Settings mein token check karein")
                header.contains("400") -> throw IllegalStateException("WS handshake fail — server version check karein")
                header.contains("426") -> throw IllegalStateException("WS upgrade fail — app version check karein")
                else -> throw IllegalStateException("WebSocket connect nahi hua")
            }
        }
    }

    fun sendCommand(text: String) {
        val payload = JSONObject()
            .put("type", "command").put("text", text)
            .toString().toByteArray()
        sendFrame(1, payload)
    }

    fun readMessage(): String? {
        val fragments = ByteArrayOutputStream()
        while (true) {
            val first = input?.read() ?: -1
            if (first == -1) return null
            val second = input?.read() ?: -1
            if (second == -1) return null
            val fin = first and 0x80 != 0
            val opcode = first and 0x0F
            val masked = second and 0x80 != 0
            var length = (second and 0x7F).toLong()
            if (length == 126L) {
                val ext = readExact(2)
                length = ((ext[0].toInt() and 0xFF) shl 8 or
                    (ext[1].toInt() and 0xFF)).toLong()
            } else if (length == 127L) {
                val ext = readExact(8)
                length = 0
                for (b in ext) length = (length shl 8) or (b.toInt() and 0xFF).toLong()
            }
            if (length < 0 || length > 1_000_000) throw IllegalStateException("WebSocket frame bohat bara")
            val mask = if (masked) readExact(4) else ByteArray(0)
            val payload = readExact(length.toInt())
            if (masked) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                }
            }
            when (opcode) {
                8 -> return null
                9 -> sendFrame(10, payload)
                10 -> continue
                1, 2, 0 -> {
                    fragments.write(payload)
                    if (fin) return fragments.toString("UTF-8")
                }
            }
        }
    }

    private fun readExact(count: Int): ByteArray {
        val buffer = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input?.read(buffer, offset, count - offset) ?: -1
            if (read == -1) throw IllegalStateException("WebSocket band ho gaya")
            offset += read
        }
        return buffer
    }

    private fun sendFrame(opcode: Int, payload: ByteArray) {
        synchronized(sendLock) {
            val out = output ?: throw IllegalStateException("WebSocket connected nahi")
            val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
            val header = ByteArrayOutputStream()
            header.write(0x80 or opcode)
            when {
                payload.size < 126 -> header.write(0x80 or payload.size)
                payload.size < 65536 -> {
                    header.write(0x80 or 126)
                    header.write(payload.size shr 8)
                    header.write(payload.size)
                }
                else -> {
                    header.write(0x80 or 127)
                    for (shift in 56 downTo 0 step 8) {
                        header.write((payload.size.toLong() shr shift).toInt())
                    }
                }
            }
            header.write(mask)
            val masked = ByteArray(payload.size) { i ->
                (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            }
            out.write(header.toByteArray())
            out.write(masked)
            out.flush()
        }
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }
}
