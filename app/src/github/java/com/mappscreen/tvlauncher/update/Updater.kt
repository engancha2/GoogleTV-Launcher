package com.mappscreen.tvlauncher.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.util.Http
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Self-update from the project's GitHub Releases (docs/UPDATES.md): checks now and then, downloads
 * a newer APK and installs it when nobody is looking at the home screen (or when the TV goes to
 * standby). Android only accepts it if it's signed with the same key as the installed app.
 */
class Updater(private val app: LauncherApp) {
    enum class State { IDLE, CHECKING, UP_TO_DATE, DOWNLOADING, READY, INSTALLING, ERROR }

    @Volatile
    var state = State.IDLE
        private set

    /** Version of the newest release found, when newer than this one. */
    @Volatile
    var available: String? = null
        private set

    @Volatile
    var error: String? = null
        private set

    @Volatile
    var lastCheck = 0L
        private set

    /** The home screen is in front: don't restart the launcher under the user's eyes. */
    @Volatile
    var homeVisible = false

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val periodic = Runnable { autoCheck() }
    private var apk: File? = null

    fun addListener(l: () -> Unit) {
        listeners += l
    }

    fun removeListener(l: () -> Unit) {
        listeners -= l
    }

    private fun set(s: State, err: String? = null) {
        state = s
        error = err
        LauncherApp.main.post { listeners.forEach { it() } }
    }

    fun start() {
        // The TV goes to standby: the best moment to install.
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = installIfReady(force = true)
        }
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED) else app.registerReceiver(r, filter)
        LauncherApp.main.postDelayed(periodic, FIRST_CHECK_MS)
    }

    private fun autoCheck() {
        LauncherApp.main.removeCallbacks(periodic)
        LauncherApp.main.postDelayed(periodic, PERIOD_MS)
        if (app.prefs.autoUpdate) check()
    }

    /** Looks for a newer release now (also from the settings, by hand). */
    fun check() {
        if (state == State.CHECKING || state == State.DOWNLOADING || state == State.INSTALLING) return
        if (BuildConfig.UPDATE_REPO.isBlank()) return
        set(State.CHECKING)
        LauncherApp.io.execute {
            try {
                lastCheck = System.currentTimeMillis()
                val json = JSONObject(String(Http.get(
                    "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest", 512 * 1024,
                    mapOf("Accept" to "application/vnd.github+json"),
                ), Charsets.UTF_8))
                val version = json.optString("tag_name").removePrefix("v")
                if (compareVersions(version, BuildConfig.VERSION_NAME) <= 0) {
                    available = null
                    set(State.UP_TO_DATE)
                    return@execute
                }
                val assets = json.optJSONArray("assets")
                var url: String? = null
                for (i in 0 until (assets?.length() ?: 0)) {
                    val a = assets!!.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
                }
                if (url.isNullOrEmpty()) {
                    set(State.ERROR, "no APK in release $version")
                    return@execute
                }
                available = version
                download(url, version)
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
                set(State.ERROR, e.message ?: e.toString())
            }
        }
    }

    private fun download(url: String, version: String) {
        set(State.DOWNLOADING)
        val dir = File(app.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "TVLauncher-$version.apk")
        val conn = Http.open(url)
        try {
            file.outputStream().use { out -> conn.inputStream.use { Http.copy(it, out, MAX_APK_BYTES, null) } }
        } finally {
            conn.disconnect()
        }
        // It must be this app, and newer. (The signature is checked by Android when installing.)
        @Suppress("DEPRECATION")
        val info = app.packageManager.getPackageArchiveInfo(file.path, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) info?.longVersionCode ?: 0 else info?.versionCode?.toLong() ?: 0
        val mine = if (Build.VERSION.SDK_INT >= 28) app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode
        else @Suppress("DEPRECATION") app.packageManager.getPackageInfo(app.packageName, 0).versionCode.toLong()
        if (info?.packageName != app.packageName || code <= mine) {
            file.delete()
            set(State.ERROR, "the downloaded file is not a newer TV Launcher")
            return
        }
        apk = file
        Log.i(TAG, "Downloaded $version")
        set(State.READY)
        LauncherApp.main.post { installIfReady() }
    }

    /** Can this app install updates without asking every time? (Android 8+: "install unknown apps".) */
    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || app.packageManager.canRequestPackageInstalls()

    /**
     * Installs the downloaded update. Without [force] it waits until the home screen isn't in front,
     * so the launcher doesn't restart while someone is using it.
     */
    fun installIfReady(force: Boolean = false) {
        val file = apk ?: return
        if (state != State.READY || (!force && homeVisible) || !app.prefs.autoUpdate && !force) return
        Log.i(TAG, "Installing $available (force=$force, homeVisible=$homeVisible)")
        set(State.INSTALLING)
        LauncherApp.io.execute {
            try {
                val pi = app.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    // Android 12+: an app updating itself doesn't need a confirmation.
                    if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val id = pi.createSession(params)
                pi.openSession(id).use { s ->
                    s.openWrite("base.apk", 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        s.fsync(out)
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(app, id, Intent(app, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION), flags)
                    s.commit(pending.intentSender)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Update install failed", e)
                set(State.ERROR, e.message ?: e.toString())
            }
        }
    }

    /** The installer answered (success, needs confirmation, failure). */
    internal fun onInstallStatus(status: Int, message: String?) {
        Log.i(TAG, "Install status $status: $message")
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> set(State.UP_TO_DATE)
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Unit // the system asks; we stay INSTALLING
            else -> set(State.READY.takeIf { apk?.exists() == true } ?: State.ERROR, message ?: "install failed ($status)")
        }
    }

    companion object {
        /** This build updates itself (GitHub build with a repository set). Hides the updates UI otherwise. */
        val ENABLED: Boolean = BuildConfig.UPDATE_REPO.isNotBlank()

        private const val TAG = "Updater"
        private const val FIRST_CHECK_MS = 2 * 60 * 1000L
        private const val PERIOD_MS = 6 * 60 * 60 * 1000L
        private const val MAX_APK_BYTES = 60L * 1024 * 1024

        /** "0.10.2" > "0.9.9"; missing parts count as 0; non-numeric suffixes are ignored. */
        fun compareVersions(a: String, b: String): Int {
            fun parts(v: String) = v.split('.', '-', '+').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }
    }
}
