package com.mappscreen.tvlauncher.apps

import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Drawable

enum class AppCategory(val id: String) {
    GAMES("games"),
    VIDEO("video"),
    MUSIC("music"),
    PHOTOS("photos"),
    SOCIAL("social"),
    NEWS("news"),
    MAPS("maps"),
    PRODUCTIVITY("productivity"),
    OTHER("other");

    companion object {
        fun of(id: String): AppCategory? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

class AppEntry(
    /** Stable key used in preferences: the package name. */
    val key: String,
    val component: ComponentName,
    val label: String,
    private val icon: Drawable,
    private val banner: Drawable?,
    /** Vivid color taken from the artwork, used for glows and icon tiles. */
    val color: Int,
    val category: AppCategory,
    val isSystem: Boolean,
    private val leanback: Boolean,
) {
    val hasBanner: Boolean get() = banner != null

    /** Every view needs its own Drawable instance, so these return copies. */
    fun newIcon(): Drawable = copy(icon)

    fun newBanner(): Drawable? = banner?.let { copy(it) }

    fun launchIntent(): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(if (leanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
        .setComponent(component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    private fun copy(d: Drawable): Drawable = d.constantState?.newDrawable()?.mutate() ?: d
}
