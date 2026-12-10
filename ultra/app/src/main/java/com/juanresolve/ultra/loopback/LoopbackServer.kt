package com.juanresolve.ultra.loopback

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Servidor loopback con token secreto (PLAN-ULTRA §5.5).
 * Sirve GET y HEAD con Range desde una URL de origen.
 */
class LoopbackServer(private val token: String) {

    private val running = AtomicBoolean(false)
    private var socket: ServerSocket? = null
    private val targets = mutableMapOf<String, String>()

    @Volatile
    var port: Int = 0
        private set

    fun publish(path: String, upstream: String): String {
        targets[path] = upstream
        return "http://127.0.0.1:$port/$token/$path"
    }

    fun start(): Int {
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        socket = server
        port = server.localPort
        running.set(true)
        Thread {
            while (running.get()) {
                try {
                    val client = server.accept()
                    Thread { handle(client) }.start()
                } catch (e: Exception) {
                    // servidor cerrado
                }
            }
        }.start()
        return port
    }

    fun stop() {
        running.set(false)
        try { socket?.close() } catch (e: Exception) { /* nada */ }
    }

    private fun handle(client: Socket) {
        try {
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())
            val requestLine = readLine(input) ?: return
            var range: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.lowercase().startsWith("range:")) range = line.substring(6).trim()
            }
            val parts = requestLine.split(" ")
            val method = if (parts.isNotEmpty()) parts[0] else "GET"
            val path = if (parts.size > 1) parts[1].trimStart('/') else ""
            val prefix = "$token/"
            if (!path.startsWith(prefix)) {
                reply(output, 403, "forbidden", null)
                return
            }
            val upstream = targets[path.removePrefix(prefix)]
            if (upstream == null) {
                reply(output, 404, "not_found", null)
                return
            }
            forward(output, method, upstream, range)
        } catch (e: Exception) {
            // se cierra la conexión
        } finally {
            try { client.close() } catch (e: Exception) { /* nada */ }
        }
    }

    private fun forward(output: BufferedOutputStream, method: String, upstream: String, range: String?) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(upstream).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.requestMethod = if (method == "HEAD") "HEAD" else "GET"
            if (range != null) conn.setRequestProperty("Range", range)
            val status = conn.responseCode
            val head = StringBuilder()
            head.append("HTTP/1.1 ").append(status).append(" ").append(conn.responseMessage ?: "OK").append("\r\n")
            for ((name, values) in conn.headerFields) {
                if (name == null) continue
                if (name.equals("Transfer-Encoding", true)) continue
                for (value in values) head.append(name).append(": ").append(value).append("\r\n")
            }
            head.append("Connection: close\r\n\r\n")
            output.write(head.toString().toByteArray())
            if (method != "HEAD") {
                val body = if (status >= 400) conn.errorStream else conn.inputStream
                if (body != null) {
                    body.copyTo(output)
                    body.close()
                }
            }
            output.flush()
        } catch (e: Exception) {
            reply(output, 502, "upstream", e.message)
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { /* nada */ }
        }
    }

    private fun reply(output: BufferedOutputStream, status: Int, code: String, detail: String?) {
        val text = detail ?: code
        val body = text.toByteArray()
        val head = "HTTP/1.1 $status $code\r\n" +
            "Content-Type: text/plain\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "X-Resolver-Error: $code; $text\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray())
        output.write(body)
        output.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return if (line.isEmpty()) null else line.toString()
            if (c == '\n'.code) return line.toString().trimEnd('\r')
            line.append(c.toChar())
            if (line.length > 8192) return line.toString()
        }
    }
}
