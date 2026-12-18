package com.mappscreen.tvlauncher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import com.mappscreen.tvlauncher.apps.AppRepository
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.media.ContentRowsRepository
import com.mappscreen.tvlauncher.parental.Parental
import com.mappscreen.tvlauncher.template.TemplateManager
import com.mappscreen.tvlauncher.update.Updater
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LauncherApp : Application() {
    lateinit var prefs: LauncherPrefs
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var templates: TemplateManager
        private set
    lateinit var parental: Parental
        private set
    lateinit var contentRows: ContentRowsRepository
        private set
    lateinit var updater: Updater
        private set

    @Volatile private var ready = false
    private var initializing = false
    private val pending = ArrayList<() -> Unit>()
    private var unlockReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        // The accessibility service is directBootAware (see HomeRedirectService), so Android can start
        // this process at boot while the user is still locked. Preferences, rules and the app list live
        // in credential-protected storage, which can't be read until the unlock: wait for it.
        if (isUnlocked()) {
            ensureReady()
            return
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = ensureReady()
        }
        unlockReceiver = receiver
        val filter = IntentFilter(Intent.ACTION_USER_UNLOCKED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, filter)
        // The unlock may have happened in between.
        if (isUnlocked()) ensureReady()
    }

    /** Loads everything once the user is unlocked; does nothing before that. Safe to call often. */
    @Synchronized
    fun ensureReady() {
        if (ready || initializing || !isUnlocked()) return
        initializing = true
        unlockReceiver?.let {
            unlockReceiver = null
            try {
                unregisterReceiver(it)
            } catch (e: IllegalArgumentException) {
                // Already gone.
            }
        }
        prefs = LauncherPrefs(this)
        apps = AppRepository(this)
        templates = TemplateManager(this, prefs)
        parental = Parental(this)
        contentRows = ContentRowsRepository(this)
        updater = Updater(this)
        apps.start()
        parental.start()
        contentRows.start()
        updater.start()
        // A new or updated app may publish content rows.
        apps.addListener { contentRows.scheduleReload() }
        ready = true
        initializing = false
        val waiting = ArrayList(pending)
        pending.clear()
        if (Looper.myLooper() == Looper.getMainLooper()) waiting.forEach { it() }
        else main.post { waiting.forEach { it() } }
    }

    /**
     * Runs [block] on the main thread once [prefs], [parental] and the rest are loaded: now, or right
     * after the unlock when the process started at boot before it.
     */
    @Synchronized
    fun whenReady(block: () -> Unit) {
        if (ready) block() else pending += block
    }

    private fun isUnlocked(): Boolean =
        Build.VERSION.SDK_INT < 24 || getSystemService(UserManager::class.java).isUserUnlocked

    companion object {
        /** Background work: app list, template install, downloads. */
        val io: ExecutorService = Executors.newFixedThreadPool(3)
        val main = Handler(Looper.getMainLooper())
    }
}

/**
 * The app's shared state. Activities, providers and receivers only run after the unlock, so for them
 * it's always loaded (this loads it if the unlock broadcast hasn't arrived yet). Code that can run
 * before the unlock (the accessibility service) must go through [LauncherApp.whenReady].
 */
val Context.launcher: LauncherApp
    get() = (applicationContext as LauncherApp).also { it.ensureReady() }
