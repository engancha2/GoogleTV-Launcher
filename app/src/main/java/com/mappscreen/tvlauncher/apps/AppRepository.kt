package com.mappscreen.tvlauncher.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.Log
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.util.Colors
import java.text.Collator
import java.util.concurrent.CopyOnWriteArrayList

/** Installed launchable apps (TV + phone apps), kept up to date with package changes. */
class AppRepository(private val ctx: Context) {
    @Volatile
    var apps: List<AppEntry> = emptyList()
        private set
    var loaded = false
        private set

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val reload = Runnable { load() }
    private var loading = false
    private var pending = false

    fun addListener(l: () -> Unit) {
        listeners += l
    }

    fun removeListener(l: () -> Unit) {
        listeners -= l
    }

    fun start() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = scheduleReload()
        }
        val packages = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val locale = IntentFilter(Intent.ACTION_LOCALE_CHANGED)
        register(receiver, packages)
        register(receiver, locale)
        load()
    }

    private fun register(r: BroadcastReceiver, f: IntentFilter) {
        // Only protected system broadcasts are listened to, so EXPORTED is safe here.
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED)
        else ctx.registerReceiver(r, f)
    }

    fun scheduleReload() {
        LauncherApp.main.removeCallbacks(reload)
        LauncherApp.main.postDelayed(reload, 600)
    }

    fun load() {
        if (loading) {
            pending = true
            return
        }
        loading = true
        LauncherApp.io.execute {
            val list = try {
                query()
            } catch (e: Exception) {
                Log.e(TAG, "Could not list apps", e)
                null
            }
            LauncherApp.main.post {
                loading = false
                if (list != null) {
                    apps = list
                    loaded = true
                    listeners.forEach { it() }
                }
                if (pending) {
                    pending = false
                    load()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun query(): List<AppEntry> {
        val pm = ctx.packageManager
        val found = LinkedHashMap<String, Pair<ResolveInfo, Boolean>>()
        val categories = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER to true, Intent.CATEGORY_LAUNCHER to false)
        for ((category, leanback) in categories) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(intent, 0)) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == ctx.packageName || found.containsKey(pkg)) continue
                found[pkg] = ri to leanback
            }
        }
        val collator = Collator.getInstance()
        return found.values
            .mapNotNull { (ri, leanback) -> runCatching { build(pm, ri, leanback) }.getOrNull() }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    private fun build(pm: PackageManager, ri: ResolveInfo, leanback: Boolean): AppEntry {
        val ai = ri.activityInfo
        val info = ai.applicationInfo
        val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { ai.packageName }
        val icon = ri.loadIcon(pm)
        val banner = try {
            ai.loadBanner(pm)
        } catch (e: Exception) {
            null
        }
        val color = Colors.vivid(banner ?: icon)
        val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return AppEntry(
            key = ai.packageName,
            component = ComponentName(ai.packageName, ai.name),
            label = label,
            icon = icon,
            banner = banner,
            color = color,
            category = categoryOf(info),
            isSystem = isSystem,
            leanback = leanback,
        )
    }

    @Suppress("DEPRECATION")
    private fun categoryOf(info: ApplicationInfo): AppCategory {
        KnownApps.category(info.packageName)?.let { return it }
        if (Build.VERSION.SDK_INT >= 26) {
            when (info.category) {
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
                ApplicationInfo.CATEGORY_AUDIO -> return AppCategory.MUSIC
                ApplicationInfo.CATEGORY_VIDEO -> return AppCategory.VIDEO
                ApplicationInfo.CATEGORY_IMAGE -> return AppCategory.PHOTOS
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_NEWS -> return AppCategory.NEWS
                ApplicationInfo.CATEGORY_MAPS -> return AppCategory.MAPS
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
            }
        }
        if ((info.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return AppCategory.GAMES
        return AppCategory.OTHER
    }

    private companion object {
        const val TAG = "AppRepository"
    }
}
