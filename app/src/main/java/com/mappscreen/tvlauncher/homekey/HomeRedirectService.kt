package com.mappscreen.tvlauncher.homekey

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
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
 */
class HomeRedirectService : AccessibilityService() {
    private var lastRedirect = 0L
    private var guard: Guard? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        guard = Guard(this).also { it.start() }
    }

    override fun onDestroy() {
        guard?.stop()
        guard = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        guard?.onWindow(pkg, cls)
        if (pkg in StockLaunchers.PACKAGES) redirectHome(cls)
    }

    private fun redirectHome(cls: String) {
        // Dialogs, toasts and popups of the stock launcher are not its home screen.
        if (cls.startsWith("android.widget.") || cls.startsWith("android.app.Dialog") || cls.contains("Toast")) return

        val prefs = launcher.prefs
        if (!prefs.homeRedirect || System.currentTimeMillis() < prefs.bypassUntil) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastRedirect < 800) return
        lastRedirect = now

        startActivity(
            Intent(this, HomeActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION,
                ),
        )
    }

    override fun onInterrupt() = Unit
}
