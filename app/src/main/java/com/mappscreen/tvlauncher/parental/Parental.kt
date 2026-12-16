package com.mappscreen.tvlauncher.parental

import android.content.Context
import android.content.Intent
import com.mappscreen.tvlauncher.LauncherApp
import com.mappscreen.tvlauncher.homekey.StockLaunchers
import com.mappscreen.tvlauncher.parental.panel.PanelServer
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Parental control, managed from a phone through the web panel the TV serves on the home
 * network (see docs/PARENTAL.md). There is no PIN on the TV: only paired phones unlock things.
 */
class Parental(private val app: LauncherApp) {
    enum class Kind { EXEMPT, SETTINGS, APP }

    enum class Badge { LOCK, LIMIT }

    val store = ParentalStore(app)
    val server = PanelServer(app, this)

    /** The app in front right now (set by the watcher), or null. */
    @Volatile
    var watching: String? = null
        private set

    @Volatile
    var watchingSince = 0L
        private set

    private val kinds = ConcurrentHashMap<String, Kind>()

    fun start() {
        app.apps.addListener { kinds.clear() }
        if (store.hasDevices()) server.start()
    }

    // ---- time ------------------------------------------------------------------------------

    fun moment(now: Long = System.currentTimeMillis()): Moment {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        val dow = c.get(Calendar.DAY_OF_WEEK)
        val day = if (dow == Calendar.SUNDAY) 7 else dow - 1
        return Moment(now, day, c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE))
    }

    fun dayKey(now: Long = System.currentTimeMillis()): String {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    // ---- what is controlled ----------------------------------------------------------------

    /** Launchable apps are controlled; the launcher itself, home screens and system parts are not. */
    fun kind(pkg: String): Kind = kinds.getOrPut(pkg) { classify(pkg) }

    private fun classify(pkg: String): Kind {
        if (pkg == app.packageName || pkg in StockLaunchers.PACKAGES) return Kind.EXEMPT
        if (pkg in SETTINGS_PACKAGES) return Kind.SETTINGS
        val pm = app.packageManager
        val launchable = try {
            pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null
        } catch (e: Exception) {
            false
        }
        return if (launchable) Kind.APP else Kind.EXEMPT
    }

    /** Settings apps share one unlock. */
    fun unlockKey(pkg: String): String = if (kind(pkg) == Kind.SETTINGS) SETTINGS_KEY else pkg

    // ---- decisions -------------------------------------------------------------------------

    /** Why [pkg] can't be opened now, or null if it can. */
    fun check(pkg: String, now: Long = System.currentTimeMillis()): Reason? {
        val k = kind(pkg)
        if (k == Kind.EXEMPT) return null
        val cfg = store.config
        if (!cfg.enabled) return null
        val day = dayKey(now)
        return ParentalRules.evaluate(
            cfg, pkg, k == Kind.SETTINGS, moment(now),
            store.usedMs(day, pkg), store.bonusMinutes(day, pkg), store.unlockedUntil(unlockKey(pkg)),
        )
    }

    /** Why the system Settings can't be opened now, or null if they can. */
    fun checkSettings(): Reason? = check(SETTINGS_PACKAGES.first())

    /** Minutes left today for an app with a daily limit, or null if it has none. */
    fun remainingMinutes(pkg: String): Int? {
        val cfg = store.config
        if (!cfg.enabled) return null
        val rule = cfg.apps[pkg]?.takeIf { it.mode == AppMode.LIMIT } ?: return null
        val day = dayKey()
        return ParentalRules.remainingMinutes(rule, store.usedMs(day, pkg), store.bonusMinutes(day, pkg))
    }

    /** Mark for a home screen tile: blocked (or new and blocked) apps, and apps with a limit. */
    fun badge(pkg: String): Badge? {
        val cfg = store.config
        if (!cfg.enabled) return null
        if (kind(pkg) == Kind.SETTINGS) return if (cfg.protectSettings) Badge.LOCK else null
        val rule = cfg.apps[pkg]
        return when {
            rule?.mode == AppMode.BLOCKED -> Badge.LOCK
            rule == null && cfg.blockNewApps && cfg.isNew(pkg) -> Badge.LOCK
            rule?.mode == AppMode.LIMIT -> Badge.LIMIT
            else -> null
        }
    }

    // ---- watcher ---------------------------------------------------------------------------

    fun setWatching(pkg: String?, since: Long) {
        watching = pkg
        watchingSince = since
    }

    // ---- setup -----------------------------------------------------------------------------

    /** The first phone was paired: turn the control on, with today's apps as "known". */
    fun onFirstDevicePaired() {
        val installed = app.apps.apps.map { it.key }.toSet()
        store.update { it.copy(enabled = true, known = it.known + installed) }
    }

    /** Opens the block screen for [pkg]. */
    fun showBlock(ctx: Context, pkg: String, reason: Reason) {
        ctx.startActivity(BlockActivity.intent(ctx, pkg, reason).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Address of the panel on the home network, e.g. http://192.168.1.50:8642, or null if offline. */
    fun panelUrl(): String? {
        val port = server.port.takeIf { it > 0 } ?: return null
        val ip = localIp() ?: return null
        return "http://$ip:$port"
    }

    companion object {
        /**
         * Protected together with the system Settings: from them the watchdog could be turned off
         * or this launcher uninstalled (app stores and the system uninstall screen included).
         * The first one is the system Settings app.
         */
        val SETTINGS_PACKAGES = listOf(
            "com.android.tv.settings",
            "com.android.settings",
            "com.amazon.tv.settings.v2",
            "com.amazon.tv.settings",
            "com.android.vending",
            "com.amazon.venezia",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            // TCL "Safety Guard": it can stop this launcher from starting with the TV.
            "com.tcl.guard",
        )

        /** The system Settings apps among [SETTINGS_PACKAGES] (the block screen names them). */
        val SYSTEM_SETTINGS = SETTINGS_PACKAGES.take(4).toSet()
        const val SETTINGS_KEY = "settings"

        /** IPv4 address on the local network: Wi-Fi or Ethernet first. */
        fun localIp(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { n -> if (n.name.startsWith("wlan") || n.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }
}
