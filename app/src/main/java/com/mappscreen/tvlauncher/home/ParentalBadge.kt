package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.parental.Parental
import kotlin.math.roundToInt

/** Small round mark on an app: a lock (blocked) or an hourglass (daily limit). */
object ParentalBadge {
    fun create(ctx: Context, pkg: String, sizePx: Int): ImageView? {
        val badge = ctx.launcher.parental.badge(pkg) ?: return null
        return ImageView(ctx).apply {
            setImageResource(if (badge == Parental.Badge.LOCK) R.drawable.ic_lock else R.drawable.ic_hourglass)
            setColorFilter(Color.WHITE)
            val pad = (sizePx * 0.2f).roundToInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (badge == Parental.Badge.LOCK) 0xE6C62828.toInt() else 0xE6111111.toInt())
                setStroke((sizePx / 16f).roundToInt().coerceAtLeast(1), 0x66FFFFFF)
            }
            elevation = sizePx / 6f
            contentDescription = ctx.getString(if (badge == Parental.Badge.LOCK) R.string.badge_locked else R.string.badge_limited)
        }
    }
}
