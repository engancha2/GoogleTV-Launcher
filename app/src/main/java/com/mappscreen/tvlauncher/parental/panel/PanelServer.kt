package com.mappscreen.tvlauncher.parental.panel

import android.util.Log
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.parental.Parental
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    /** Lowercase names. */
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    fun cookie(name: String): String? =
        headers["cookie"]?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')

    companion object {
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val MAX_BODY_BYTES = 64 * 1024

        /** Reads one request, or null if it's malformed or too big. */
        fun read(input: InputStream): HttpRequest? {
            val head = readHead(input) ?: return null
            val lines = head.split("\r\n")
            val parts = lines.first().split(' ')
            if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
            val headers = HashMap<String, String>()
            for (l in lines.drop(1)) {
                val i = l.indexOf(':')
                if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            if (length < 0 || length > MAX_BODY_BYTES) return null
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(body, read, length - read)
                if (n < 0) return null
                read += n
            }
            val target = parts[1]
            val path = target.substringBefore('?')
            val query = HashMap<String, String>()
            if ('?' in target) {
                for (kv in target.substringAfter('?').split('&')) {
                    if (kv.isEmpty()) continue
                    val k = decode(kv.substringBefore('='))
                    val v = decode(kv.substringAfter('=', ""))
                    query[k] = v
                }
            }
            return HttpRequest(parts[0].uppercase(), decode(path), query, headers, body)
        }

        private fun decode(s: String) = try {
            URLDecoder.decode(s, "UTF-8")
        } catch (e: Exception) {
            s
        }

        private fun readHead(input: InputStream): String? {
            val buf = ByteArrayOutputStream()
            var matched = 0
            val end = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
            while (matched < 4) {
                val b = input.read()
                if (b < 0 || buf.size() >= MAX_HEADER_BYTES) return null
                buf.write(b)
                matched = if (b.toByte() == end[matched]) matched + 1 else if (b.toByte() == end[0]) 1 else 0
            }
            return buf.toString("ISO-8859-1").removeSuffix("\r\n\r\n")
        }
    }
}

class HttpResponse(
    val status: Int,
    val contentType: String,
    val body: ByteArray,
    val headers: List<Pair<String, String>> = emptyList(),
) {
    fun write(out: OutputStream) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Connection: close\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("Referrer-Policy: no-referrer\r\n")
        for ((k, v) in headers) sb.append(k).append(": ").append(v).append("\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    private fun reason(s: Int) = when (s) {
        200 -> "OK"
        204 -> "No Content"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        429 -> "Too Many Requests"
        else -> "Error"
    }
}

/**
 * Tiny HTTP server for the parental control panel. Runs only once a phone is paired (or while
 * pairing), and only answers devices on the local network.
 */
class PanelServer(app: LauncherApp, parental: Parental) {
    private val api = PanelApi(app, parental)
    private var socket: ServerSocket? = null
    private var pool: ExecutorService? = null

    @Volatile
    var port = 0
        private set

    val running: Boolean get() = socket != null

    @Synchronized
    fun start() {
        if (socket != null) return
        var s: ServerSocket? = null
        for (p in PORTS) {
            try {
                s = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(p), 16)
                }
                port = p
                break
            } catch (e: IOException) {
                Log.w(TAG, "Port $p busy")
            }
        }
        val server = s ?: return
        socket = server
        val workers = Executors.newFixedThreadPool(3)
        pool = workers
        Thread({
            while (!server.isClosed) {
                val c = try {
                    server.accept()
                } catch (e: IOException) {
                    break
                }
                try {
                    workers.execute { handle(c) }
                } catch (e: Exception) {
                    c.close()
                }
            }
        }, "panel-server").apply { isDaemon = true }.start()
        Log.i(TAG, "Panel listening on port $port")
    }

    @Synchronized
    fun stop() {
        socket?.close()
        socket = null
        pool?.shutdownNow()
        pool = null
        port = 0
    }

    private fun handle(c: Socket) {
        try {
            c.use {
                if (!isLocal(c.inetAddress)) return
                c.soTimeout = 15_000
                val input = BufferedInputStream(c.getInputStream())
                val req = HttpRequest.read(input) ?: run {
                    HttpResponse(400, "text/plain", "Bad request".toByteArray()).write(c.getOutputStream())
                    return
                }
                val res = try {
                    api.handle(req)
                } catch (e: Exception) {
                    Log.w(TAG, "Panel error on ${req.method} ${req.path}", e)
                    PanelApi.error(500, "internal")
                }
                res.write(c.getOutputStream())
            }
        } catch (e: IOException) {
            // Client went away.
        }
    }

    companion object {
        private const val TAG = "PanelServer"
        val PORTS = 8642..8650

        /** Loopback, private IPv4 ranges, link-local and IPv6 unique-local addresses. */
        fun isLocal(a: InetAddress): Boolean {
            if (a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress) return true
            if (a is Inet6Address) {
                val b = a.address
                if ((b[0].toInt() and 0xFE) == 0xFC) return true
            }
            return false
        }
    }
}
