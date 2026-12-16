package com.mappscreen.tvlauncher.templates

import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.template.LText
import com.mappscreen.tvlauncher.util.Http
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest

/** One template offered by the community catalog. See docs/API.md. */
class CatalogEntry(
    val id: String,
    val name: LText,
    val author: String,
    val version: String,
    val description: LText?,
    val previewUrl: String?,
    val downloadUrl: String,
    val sha256: String?,
    val size: Long,
    val format: Int,
)

object CatalogClient {
    private const val MAX_CATALOG_BYTES = 4L * 1024 * 1024
    const val MAX_ZIP_BYTES = 25L * 1024 * 1024
    private const val MAX_PREVIEW_BYTES = 3L * 1024 * 1024

    /** Blocking. Reads the catalog JSON and resolves relative URLs against it. */
    fun fetchCatalog(url: String): List<CatalogEntry> {
        val bytes = get(url, MAX_CATALOG_BYTES)
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val arr = root.optJSONArray("templates") ?: JSONArray()
        val base = URL(url)
        val out = ArrayList<CatalogEntry>()
        for (i in 0 until minOf(arr.length(), 1000)) {
            val o = arr.optJSONObject(i) ?: continue
            parseEntry(o, base)?.let { out += it }
        }
        return out
    }

    private fun parseEntry(o: JSONObject, base: URL): CatalogEntry? {
        fun s(k: String) = (o.opt(k) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val id = s("id")?.lowercase() ?: return null
        val download = s("download")?.let { resolve(base, it) } ?: return null
        return CatalogEntry(
            id = id,
            name = LText.parse(o.opt("name")) ?: LText.of(id),
            author = s("author") ?: "",
            version = s("version") ?: "1.0.0",
            description = LText.parse(o.opt("description")),
            previewUrl = s("preview")?.let { resolve(base, it) },
            downloadUrl = download,
            sha256 = s("sha256")?.lowercase(),
            size = o.optLong("size", 0L),
            format = o.optInt("format", 1),
        )
    }

    private fun resolve(base: URL, s: String): String? = try {
        URL(base, s).takeIf { it.protocol == "https" || it.protocol == "http" }?.toString()
    } catch (e: Exception) {
        null
    }

    fun preview(url: String): ByteArray = get(url, MAX_PREVIEW_BYTES)

    /** Blocking. Downloads to [dest], enforcing the size limit and the SHA-256 when given. */
    fun download(url: String, dest: File, sha256: String?) {
        val conn = open(url)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { out -> copy(input, out, MAX_ZIP_BYTES, digest) }
            }
            if (sha256 != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(sha256, ignoreCase = true)) {
                    dest.delete()
                    throw IOException("checksum mismatch")
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private val HEADERS = mapOf("X-Template-Format" to BuildConfig.TEMPLATE_FORMAT.toString())

    private fun get(url: String, max: Long): ByteArray = Http.get(url, max, HEADERS)

    private fun open(url: String) = Http.open(url, HEADERS)

    private fun copy(input: java.io.InputStream, out: java.io.OutputStream, max: Long, digest: MessageDigest?) =
        Http.copy(input, out, max, digest)
}
