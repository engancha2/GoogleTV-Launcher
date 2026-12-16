package com.mappscreen.tvlauncher.media

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.mappscreen.tvlauncher.LauncherApp
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * "Content rows" from other apps (docs/CONTENT_ROWS.md): an app publishes rows such as
 * "Continue watching" through a ContentProvider, and the home screen shows them.
 */
object ContentRowsContract {
    const val ACTION = "com.mappscreen.tvlauncher.action.CONTENT_ROWS"
    const val META_VERSION = "com.mappscreen.tvlauncher.content_rows.version"
    const val VERSION = 1
    const val MAX_ROWS = 10
    const val MAX_ITEMS = 20

    /**
     * Permissions of partner apps this launcher declares in its manifest: Android only lets an app
     * ask at run time for permissions it declared, so a provider's readPermission must be one of these.
     */
    val KNOWN_PERMISSIONS = setOf(
        "tv.amet.permission.READ_HOME_FEED",
        "tv.amet.permission.READ_HOME_FEED_DEBUG",
    )
}

/** An app that publishes content rows. */
class ContentSource(
    val pkg: String,
    val authority: String,
    val label: String,
    /** Permission needed to read it, or null. */
    val permission: String?,
)

class ContentItem(
    val source: ContentSource,
    val id: String,
    val title: String,
    val subtitle: String?,
    val image: Uri,
    val backdrop: Uri?,
    val progress: Float?,
    val intent: Intent,
)

class ContentRow(
    val source: ContentSource,
    val id: String,
    val title: String,
    val landscape: Boolean,
    val items: List<ContentItem>,
) {
    /** Stable key for preferences and focus. */
    val key: String get() = "${source.pkg}/$id"
}

class ContentRowsRepository(private val ctx: Context) {
    @Volatile
    var rows: List<ContentRow> = emptyList()
        private set

    /** Sources found on the device, including those we may not read yet. */
    @Volatile
    var sources: List<ContentSource> = emptyList()
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private val queries = Executors.newSingleThreadExecutor()
    private val observers = HashMap<String, ContentObserver>()
    private val reloadRunnable = Runnable { load() }
    private var lastLoad = 0L

    fun addListener(l: () -> Unit) {
        listeners += l
    }

    fun removeListener(l: () -> Unit) {
        listeners -= l
    }

    fun start() {
        LauncherApp.main.post { load() }
    }

    /** Reload soon (several changes in a row become one reload). */
    fun scheduleReload(delayMs: Long = 1500) {
        main.removeCallbacks(reloadRunnable)
        main.postDelayed(reloadRunnable, delayMs)
    }

    /** Back on the home screen: reload if the data is a bit old. */
    fun refreshIfStale() {
        if (System.currentTimeMillis() - lastLoad > 60_000L) scheduleReload(300)
    }

    fun canRead(s: ContentSource): Boolean =
        s.permission == null ||
            ctx.checkPermission(s.permission, android.os.Process.myPid(), android.os.Process.myUid()) == PackageManager.PERMISSION_GRANTED

    /** Sources that need a permission this launcher can ask for and doesn't have yet. */
    fun needingPermission(): List<ContentSource> =
        sources.filter { it.permission != null && it.permission in ContentRowsContract.KNOWN_PERMISSIONS && !canRead(it) }

    private fun load() {
        lastLoad = System.currentTimeMillis()
        LauncherApp.io.execute {
            val found = discover()
            val result = ArrayList<ContentRow>()
            var timedOut = false
            for (s in found) {
                if (!canRead(s)) continue
                // A slow or broken app must not hold the home screen. Right after the TV starts,
                // an app's process starts cold and may need several seconds.
                val f = queries.submit<List<ContentRow>> { query(s) }
                val got = try {
                    f.get(QUERY_TIMEOUT_S, TimeUnit.SECONDS)
                } catch (e: Exception) {
                    f.cancel(true)
                    if (e is java.util.concurrent.TimeoutException) timedOut = true
                    Log.w(TAG, "Content rows of ${s.pkg} failed: $e")
                    // Keep what that app showed before rather than an empty gap.
                    this@ContentRowsRepository.rows.filter { it.source.pkg == s.pkg }
                }
                result += got
            }
            main.post {
                sources = found
                rows = result
                watch(found)
                listeners.forEach { it() }
                // A slow app gets another chance a bit later (a few times, not forever).
                if (timedOut && retries < MAX_RETRIES) {
                    retries++
                    scheduleReload(RETRY_DELAY_MS)
                } else if (!timedOut) {
                    retries = 0
                }
            }
        }
    }

    private var retries = 0

    private fun discover(): List<ContentSource> {
        val pm = ctx.packageManager
        val infos = try {
            pm.queryIntentContentProviders(Intent(ContentRowsContract.ACTION), PackageManager.GET_META_DATA)
        } catch (e: Exception) {
            emptyList()
        }
        return infos.mapNotNull { ri ->
            val p = ri.providerInfo ?: return@mapNotNull null
            if (!p.exported || p.packageName == ctx.packageName) return@mapNotNull null
            val authority = p.authority?.split(';')?.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val version = p.metaData?.getInt(ContentRowsContract.META_VERSION, 1) ?: 1
            if (version < 1) return@mapNotNull null
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(p.packageName, 0)).toString()
            } catch (e: Exception) {
                p.packageName
            }
            ContentSource(p.packageName, authority, label, p.readPermission)
        }.sortedBy { it.label.lowercase() }
    }

    private fun query(s: ContentSource): List<ContentRow> {
        val cr = ctx.contentResolver
        val out = ArrayList<ContentRow>()
        cr.query(Uri.parse("content://${s.authority}/rows"), null, null, null, null)?.use { c ->
            val cId = c.getColumnIndex("id")
            val cTitle = c.getColumnIndex("title")
            val cStyle = c.getColumnIndex("style")
            if (cId < 0 || cTitle < 0) return emptyList()
            while (c.moveToNext() && out.size < ContentRowsContract.MAX_ROWS) {
                val id = c.getString(cId) ?: continue
                val title = c.getString(cTitle) ?: continue
                val landscape = cStyle >= 0 && c.getString(cStyle) == "landscape"
                val items = queryItems(s, id)
                if (items.isNotEmpty()) out += ContentRow(s, id, title, landscape, items)
            }
        }
        return out
    }

    private fun queryItems(s: ContentSource, rowId: String): List<ContentItem> {
        val out = ArrayList<ContentItem>()
        val uri = Uri.parse("content://${s.authority}/rows").buildUpon().appendPath(rowId).appendPath("items").build()
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val ix = Columns(c)
            while (c.moveToNext() && out.size < ContentRowsContract.MAX_ITEMS) {
                val id = ix.str(c, "id") ?: continue
                val title = ix.str(c, "title") ?: continue
                val image = ix.str(c, "image")?.let { sameAuthority(s, it) } ?: continue
                val intent = ix.str(c, "intent")?.let { safeIntent(s, it) } ?: continue
                out += ContentItem(
                    s, id, title,
                    ix.str(c, "subtitle")?.takeIf { it.isNotBlank() },
                    image,
                    ix.str(c, "backdrop")?.let { sameAuthority(s, it) },
                    ix.float(c, "progress")?.coerceIn(0f, 1f),
                    intent,
                )
            }
        }
        return out
    }

    private class Columns(c: Cursor) {
        private val map = c.columnNames.withIndex().associate { (i, n) -> n to i }
        fun str(c: Cursor, n: String): String? = map[n]?.let { if (c.isNull(it)) null else c.getString(it) }
        fun float(c: Cursor, n: String): Float? = map[n]?.let { if (c.isNull(it)) null else c.getFloat(it) }
    }

    /** Images may only come from the same provider. */
    private fun sameAuthority(s: ContentSource, raw: String): Uri? {
        val u = Uri.parse(raw)
        return u.takeIf { it.scheme == "content" && it.authority == s.authority }
    }

    /**
     * The intent must open the app that published it; it can't grant URI permissions or carry
     * a selector to another app.
     */
    private fun safeIntent(s: ContentSource, raw: String): Intent? = try {
        val i = Intent.parseUri(raw, Intent.URI_INTENT_SCHEME)
        i.selector = null
        i.flags = i.flags and GRANT_FLAGS.inv()
        val target = i.`package` ?: i.component?.packageName
        if (target != s.pkg) null else i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } catch (e: Exception) {
        null
    }

    private fun watch(found: List<ContentSource>) {
        val keep = found.filter { canRead(it) }.map { it.authority }.toSet()
        observers.keys.filter { it !in keep }.forEach { a -> observers.remove(a)?.let { ctx.contentResolver.unregisterContentObserver(it) } }
        for (a in keep) {
            if (a in observers) continue
            val o = object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = scheduleReload()
            }
            try {
                ctx.contentResolver.registerContentObserver(Uri.parse("content://$a/rows"), true, o)
                observers[a] = o
            } catch (e: Exception) {
                Log.w(TAG, "Cannot watch $a", e)
            }
        }
    }

    private companion object {
        const val TAG = "ContentRows"
        const val QUERY_TIMEOUT_S = 10L
        const val MAX_RETRIES = 3
        const val RETRY_DELAY_MS = 15_000L
        val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
    }
}
