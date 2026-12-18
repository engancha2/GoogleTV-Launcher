package com.mappscreen.tvlauncher.homekey

import android.os.SystemClock

/**
 * The app buttons of the remote (Netflix, YouTube…) can open another app instead, for example
 * AMET in place of Netflix.
 *
 * There's no reading or filtering of the remote's keys: on TCL Google TV the firmware hands these
 * buttons to the stock home screen, which opens the app, and a key-filtering accessibility service
 * breaks the held-volume ramp on those sets. Instead [HomeRedirectService] notices the app coming
 * to the front from another screen and opens the chosen one on top. When this launcher opened the
 * app itself (a tile, a content row, the block screen), it's left alone, so it can still be used
 * from here. Voice search ("open Netflix") goes to the chosen app too.
 */
object AppButtons {
    /** Apps with their own button on common TV remotes (TCL, Google, Sony, Hisense…). */
    val BUTTON_APPS = listOf(
        "com.netflix.ninja", // Netflix
        "com.google.android.youtube.tv", // YouTube
        "com.amazon.amazonvideo.livingroom", // Prime Video
        "com.disney.disneyplus", // Disney+
    )

    /** An app this launcher opened counts as opened from here for this long (slow cold starts). */
    const val OWN_LAUNCH_MS = 10_000L

    @Volatile private var ownPkg: String? = null
    @Volatile private var ownAt = 0L

    /** This launcher is about to open [pkg] itself: it's not a remote button. */
    fun openedHere(pkg: String) {
        ownPkg = pkg
        ownAt = SystemClock.elapsedRealtime()
    }

    /**
     * The app to open instead of [pkg], which just came to the front from another screen, or null
     * to leave it. An opening from here is used up by the app's arrival: the next press of its
     * button counts again.
     */
    fun replacement(pkg: String, buttons: Map<String, String>, now: Long = SystemClock.elapsedRealtime()): String? {
        val target = replacement(pkg, buttons, ownPkg, now - ownAt)
        if (pkg == ownPkg) ownPkg = null
        return target
    }

    fun replacement(pkg: String, buttons: Map<String, String>, ownPkg: String?, sinceOwnLaunchMs: Long): String? {
        val target = buttons[pkg]?.takeIf { it.isNotBlank() && it != pkg } ?: return null
        if (pkg == ownPkg && sinceOwnLaunchMs in 0L until OWN_LAUNCH_MS) return null
        return target
    }

    /** "from=to;from=to" as stored in the preferences. */
    fun parse(s: String?): Map<String, String> =
        s.orEmpty().split(';').mapNotNull { pair ->
            val parts = pair.split('=')
            if (parts.size != 2) return@mapNotNull null
            val (from, to) = parts.map { it.trim() }
            if (from.isEmpty() || to.isEmpty() || from == to) null else from to to
        }.toMap()

    fun format(map: Map<String, String>): String =
        map.filter { (from, to) -> from.isNotBlank() && to.isNotBlank() && from != to }
            .entries.sortedBy { it.key }
            .joinToString(";") { "${it.key}=${it.value}" }
}
