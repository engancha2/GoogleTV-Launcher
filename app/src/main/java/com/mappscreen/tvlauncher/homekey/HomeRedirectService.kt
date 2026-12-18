package com.mappscreen.tvlauncher.homekey

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.home.HomeActivity
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.parental.Guard

/** Original home screens this launcher replaces. */
object StockLaunchers {
    val PACKAGES = listOf(
        "com.amazon.tv.launcher",                 // Fire TV
        "com.google.android.apps.tv.launcherx",   // Google TV
        "com.google.android.tvlauncher",          // Android TV (2018+)
        "com.google.android.leanbacklauncher",    // Android TV (old)
        "com.mitv.tvhome",                        // Xiaomi PatchWall
    )
}

/**
 * Optional accessibility service with two jobs:
 *  - Home button: on devices where the default home app can't be changed (Fire TV, Google TV),
 *    it notices when the original home screen comes to the front and opens this launcher instead.
 *  - Parental control: it tells [Guard] which app is in front, so apps opened from anywhere
 *    (the original home screen, voice search, a recommendation) follow the rules.
 * It only receives "window changed" events (package and class names) and never reads screen
 * content (canRetrieveWindowContent=false).
 *
 * It is directBootAware: on Android 11 a service that isn't gets skipped while the user is still
 * locked at boot, and some firmware (TCL) then writes accessibility_enabled=0 and never connects it
 * again, which would leave the parental control off after every restart. So it may connect before
 * the unlock, and waits for the app's data ([LauncherApp.whenReady]) before doing anything.
 */
class HomeRedirectService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastRedirect = 0L
    /** Redirects in a row without this launcher's screen coming up in between. */
    private var attempts = 0
    /** The screen in front, from the latest window event that was an activity. */
    private var frontPkg = ""
    private var frontCls = ""
    private var lastReplacedPkg = ""
    private var lastReplacedAt = 0L
    private var guard: Guard? = null
    private var ready = false
    private var destroyed = false

    /** Redirects if the original home screen is still the screen in front. */
    private val lookAgain = Runnable { if (frontPkg in StockLaunchers.PACKAGES) redirectHome(frontCls) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        (applicationContext as LauncherApp).whenReady {
            if (destroyed) return@whenReady
            ready = true
            connected = true
            guard = Guard(this).also { it.start() }
            val app = launcher
            if (app.prefs.homeRedirect || app.parental.store.config.enabled) BootProbe.runIfNeeded(this)
        }
    }

    override fun onDestroy() {
        destroyed = true
        connected = false
        handler.removeCallbacks(lookAgain)
        guard?.stop()
        guard = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!ready || event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        val guard = guard ?: return
        // Dialogs, toasts and popups (of the original home screen too) don't change the screen in front.
        val activity = guard.isActivity(pkg, cls)
        // An app coming to the front from another screen (not moving between its own screens).
        if (activity && pkg != frontPkg && replaceButtonApp(pkg)) return
        guard.onWindow(pkg, cls)
        if (!activity) return
        frontPkg = pkg
        frontCls = cls
        when (pkg) {
            in StockLaunchers.PACKAGES -> redirectHome(cls)
            packageName -> attempts = 0
            // Another app came up: it's what the person opened, leave it in front.
            else -> {
                attempts = 0
                handler.removeCallbacks(lookAgain)
            }
        }
    }

    /**
     * A remote app button (or voice search) opened [pkg], and the person chose another app for that
     * button ([AppButtons]): open that one on top. True if [pkg] was replaced (or is still opening
     * after being replaced), so the event needs nothing else.
     */
    private fun replaceButtonApp(pkg: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        // The app reports 2-3 screens as it opens (splash, then its home): one replacement.
        if (pkg == lastReplacedPkg && now - lastReplacedAt < REPLACE_SETTLE_MS) return true
        val app = launcher
        val target = AppButtons.replacement(pkg, app.prefs.appButtons, now) ?: return false
        val intent = app.apps.apps.firstOrNull { it.key == target }?.launchIntent()
            ?: packageManager.getLeanbackLaunchIntentForPackage(target)
            ?: packageManager.getLaunchIntentForPackage(target)
            ?: return false
        lastReplacedPkg = pkg
        lastReplacedAt = now
        AppButtons.openedHere(target)
        return try {
            // This launcher first, then the chosen app on top of it: Back from that app comes here,
            // not to the app it replaced (which stays behind this launcher).
            startActivity(homeIntent())
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun homeIntent(): Intent =
        Intent(this, HomeActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )

    private fun redirectHome(cls: String) {
        val prefs = launcher.prefs
        if (!prefs.homeRedirect || System.currentTimeMillis() < prefs.bypassUntil) return
        val now = SystemClock.elapsedRealtime()
        handler.removeCallbacks(lookAgain)
        // Home pressed again right after a redirect: the original home screen came back while this
        // launcher was still opening. Don't drop it (it would stay in front): redirect once the
        // previous one has settled, if it's still the screen in front then.
        val wait = lastRedirect + MIN_GAP_MS - now
        if (wait > 0) {
            handler.postDelayed(lookAgain, wait)
            return
        }
        if (now - lastRedirect > RESET_MS) attempts = 0
        // Opening this launcher isn't working (it never came up): don't loop.
        if (attempts >= MAX_ATTEMPTS) return
        attempts++
        lastRedirect = now
        // Google TV's home screen can bring itself back right after: look again in a moment.
        handler.postDelayed(lookAgain, RECHECK_MS)

        startActivity(homeIntent())
    }

    override fun onInterrupt() = Unit

    companion object {
        /** True while this service runs in this process (the system started it and it got the app's data). */
        @Volatile
        var connected = false
            private set

        /** Shortest time between two redirects (the original home reports itself 2-3 times as it opens). */
        private const val MIN_GAP_MS = 500L
        /** A second look after each redirect. */
        private const val RECHECK_MS = 1_200L
        private const val MAX_ATTEMPTS = 3
        /** After this long without redirects, the count of attempts starts again. */
        private const val RESET_MS = 5_000L
        /** Screens of a replaced app that come up within this time are part of the same opening. */
        private const val REPLACE_SETTLE_MS = 2_000L
    }
}
