package com.mappscreen.tvlauncher.parental

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.mappscreen.tvlauncher.BuildConfig
import com.mappscreen.tvlauncher.homekey.StockLaunchers
import com.mappscreen.tvlauncher.launcher

/**
 * Watches which app is in front (from the accessibility service's window events), counts the
 * minutes each app is used with the screen on, and covers an app with the block screen when it
 * can't be used now. Runs on the main thread.
 */
class Guard(private val ctx: Context) {
    private val parental = ctx.launcher.parental
    private val handler = Handler(Looper.getMainLooper())
    private val activities = HashMap<String, Boolean>()

    private var current: String? = null
    /** uptimeMillis of the last time usage was counted (doesn't advance while the TV sleeps). */
    private var countedAt = 0L
    private var screenOn = true
    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var started = false

    private val tick = object : Runnable {
        override fun run() {
            flushUsage()
            enforce()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val rulesChanged: () -> Unit = { enforce() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    flushUsage()
                    screenOn = false
                    parental.setWatching(null, 0L)
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    countedAt = SystemClock.uptimeMillis()
                    current?.let { parental.setWatching(it, System.currentTimeMillis()) }
                    enforce()
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        screenOn = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else ctx.registerReceiver(screenReceiver, filter)
        parental.store.addListener(rulesChanged)
        handler.postDelayed(tick, TICK_MS)
    }

    fun stop() {
        if (!started) return
        started = false
        flushUsage()
        handler.removeCallbacks(tick)
        parental.store.removeListener(rulesChanged)
        try {
            ctx.unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            // Not registered.
        }
        parental.setWatching(null, 0L)
    }

    /** A window came to the front: [cls] is its class name (an activity, a dialog, a toast…). */
    fun onWindow(pkg: String, cls: String) {
        val activity = isActivity(pkg, cls)
        if (BuildConfig.DEBUG) Log.d(TAG, "window $pkg/$cls activity=$activity")
        if (!activity) return
        if (pkg == current) {
            enforce()
            return
        }
        flushUsage()
        current = pkg
        countedAt = SystemClock.uptimeMillis()
        val controlled = parental.kind(pkg) != Parental.Kind.EXEMPT
        parental.setWatching(if (controlled && screenOn) pkg else null, System.currentTimeMillis())
        enforce()
    }

    private fun flushUsage() {
        val pkg = current ?: return
        val now = SystemClock.uptimeMillis()
        val delta = (now - countedAt).coerceIn(0L, TICK_MS * 2)
        countedAt = now
        if (!screenOn || parental.kind(pkg) != Parental.Kind.APP) return
        parental.store.addUsage(parental.dayKey(), pkg, delta)
    }

    private fun enforce() {
        val pkg = current ?: return
        if (!screenOn) return
        val reason = parental.check(pkg) ?: return
        val now = SystemClock.uptimeMillis()
        if (pkg == lastBlockPkg && now - lastBlockAt < 1500) return
        lastBlockPkg = pkg
        lastBlockAt = now
        Log.i(TAG, "Blocking $pkg: ${reason.id}")
        parental.showBlock(ctx, pkg, reason)
        // Once it's behind the block screen, stop it so it doesn't keep playing.
        handler.postDelayed({
            if (current != pkg) {
                try {
                    (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not stop $pkg", e)
                }
            }
        }, 2500)
    }

    /**
     * Only full-screen activities change the app in front: dialogs, toasts, the keyboard or the
     * volume bar don't.
     */
    /** True when the window [cls] of [pkg] is a full screen (an activity), not a dialog or popup. */
    fun isActivity(pkg: String, cls: String): Boolean {
        if (cls.isEmpty()) return false
        val key = "$pkg/$cls"
        activities[key]?.let { return it }
        val result = when {
            cls.startsWith("android.widget.") || cls.startsWith("android.view.") ||
                cls.startsWith("android.app.Dialog") || cls.startsWith("android.app.AlertDialog") ||
                cls.contains("Toast") || cls.contains("PopupWindow") -> false
            pkg == ctx.packageName -> cls.startsWith(ctx.packageName)
            // A controlled app: any other window of it is its screen (activity aliases included).
            // At worst a dialog of the app in front is taken for it, which changes nothing.
            parental.kind(pkg) == Parental.Kind.APP -> true
            else -> try {
                ctx.packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                // Packages we can't see (some system apps): trust names that look like activities.
                pkg in StockLaunchers.PACKAGES || pkg in Parental.SETTINGS_PACKAGES || cls.endsWith("Activity")
            } catch (e: Exception) {
                false
            }
        }
        if (activities.size > 500) activities.clear()
        activities[key] = result
        return result
    }

    private companion object {
        const val TAG = "ParentalGuard"
        const val TICK_MS = 15_000L
    }
}
