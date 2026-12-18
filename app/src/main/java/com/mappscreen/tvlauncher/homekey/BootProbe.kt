package com.mappscreen.tvlauncher.homekey

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings

/**
 * The accessibility service only hears about screens that come up while it's connected. Two
 * moments leave a screen in front that it never heard about:
 *  - At boot the TV shows its own home screen (or resumes the last app) before Android connects
 *    the service.
 *  - An update of this app closes it and its service; the TV's own home screen comes up while the
 *    service is away.
 * Then the original home stays up (pressing Home on it sends nothing new), and an app the TV
 * resumed escapes the parental rules until something else opens. So once after each boot and
 * each update, [HomeRedirectService] opens [ProbeActivity], an invisible screen that closes at
 * once: whatever was in front comes back, reports itself and gets the usual treatment. No screen
 * content is read. Idea from CleanYourTV (MIT, Copyright (c) 2026 Gathin).
 */
object BootProbe {
    /** After this uptime, a new connection of the service is not part of the boot any more. */
    const val BOOT_WINDOW_MS = 3 * 60 * 1000L
    /** The same, counted from the moment this app was installed or updated. */
    const val UPDATE_WINDOW_MS = 3 * 60 * 1000L

    private const val PREFS = "boot"
    private const val KEY_LAST_BOOT = "probe_boot"
    private const val KEY_LAST_UPDATE = "probe_update"

    /** Opens the probe if this is the first connection of the service since a boot or an update. */
    fun runIfNeeded(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val boot =
            if (Build.VERSION.SDK_INT >= 24) Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, -1)
            else -1
        val updated = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        } catch (e: Exception) {
            0L
        }
        val afterBoot = firstBindAfterBoot(boot, prefs.getInt(KEY_LAST_BOOT, -1), SystemClock.elapsedRealtime())
        val afterUpdate = firstBindAfterUpdate(updated, prefs.getLong(KEY_LAST_UPDATE, 0L), System.currentTimeMillis())
        prefs.edit().putInt(KEY_LAST_BOOT, boot).putLong(KEY_LAST_UPDATE, updated).apply()
        if (!afterBoot && !afterUpdate) return
        try {
            ctx.startActivity(
                Intent(ctx, ProbeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        } catch (e: ActivityNotFoundException) {
            // Can't happen: it's ours.
        } catch (e: SecurityException) {
            // Some firmware refuses background starts; the next window event will do.
        }
    }

    fun firstBindAfterBoot(boot: Int, lastBoot: Int, uptimeMs: Long): Boolean =
        boot >= 0 && boot != lastBoot && uptimeMs < BOOT_WINDOW_MS

    fun firstBindAfterUpdate(updatedAt: Long, lastUpdatedAt: Long, nowMs: Long): Boolean =
        updatedAt > 0L && updatedAt != lastUpdatedAt && nowMs - updatedAt in 0L until UPDATE_WINDOW_MS
}

/** Invisible screen that closes right away (see [BootProbe]). */
class ProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.post {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
