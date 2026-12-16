package com.mappscreen.tvlauncher.util

import com.mappscreen.tvlauncher.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Small blocking HTTP client: redirects followed by hand (max 6), size limits, timeouts. */
object Http {
    fun get(url: String, max: Long, headers: Map<String, String> = emptyMap()): ByteArray {
        val conn = open(url, headers)
        try {
            val out = ByteArrayOutputStream()
            conn.inputStream.use { copy(it, out, max, null) }
            return out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    fun copy(input: InputStream, out: OutputStream, max: Long, digest: MessageDigest?) {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw IOException("file too large")
            digest?.update(buf, 0, n)
            out.write(buf, 0, n)
        }
    }

    fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        var current = URL(url)
        repeat(6) {
            if (current.protocol != "https" && current.protocol != "http") throw IOException("unsupported URL")
            val c = current.openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "TvLauncher/${BuildConfig.VERSION_NAME}")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location")
                c.disconnect()
                if (location.isNullOrBlank()) throw IOException("HTTP $code")
                current = URL(current, location)
                return@repeat
            }
            if (code !in 200..299) {
                c.disconnect()
                throw IOException("HTTP $code")
            }
            return c
        }
        throw IOException("too many redirects")
    }
}
