package com.mappscreen.tvlauncher.util

import android.content.Context
import android.util.TypedValue
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Templates are designed on a 960 × 540 canvas (≈ dp on a 1080p TV).
 * This converts template units to pixels so a template looks the same on every screen,
 * whatever density the TV reports.
 */
class Units(ctx: Context) {
    val screenW: Int
    val screenH: Int
    val scale: Float

    init {
        val dm = ctx.resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels
        scale = min(screenW / CANVAS_W, screenH / CANVAS_H)
    }

    fun px(v: Int): Int = (v * scale).roundToInt()
    fun pxf(v: Float): Float = v * scale
    fun pxf(v: Int): Float = v * scale

    fun textSize(tv: TextView, units: Int) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, units * scale)
    }

    companion object {
        const val CANVAS_W = 960f
        const val CANVAS_H = 540f
    }
}
