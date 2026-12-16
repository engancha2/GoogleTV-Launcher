package com.mappscreen.tvlauncher.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object Colors {
    const val DEFAULT_ACCENT = 0xFF4F8CFF.toInt()

    /** Accepts #RGB, #ARGB, #RRGGBB, #AARRGGBB and Android color names. */
    fun parse(value: String?, fallback: Int): Int = parseOrNull(value) ?: fallback

    fun parseOrNull(value: String?): Int? {
        val s = value?.trim()
        if (s.isNullOrEmpty()) return null
        return try {
            if (s.startsWith("#") && (s.length == 4 || s.length == 5)) {
                val sb = StringBuilder("#")
                for (ch in s.substring(1)) sb.append(ch).append(ch)
                Color.parseColor(sb.toString())
            } else {
                Color.parseColor(s)
            }
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

    fun darken(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (hsv[2] * factor).coerceIn(0f, 1f)
        return Color.HSVToColor(Color.alpha(color), hsv)
    }

    /** Relative luminance 0..1 (sRGB approximation). */
    fun luminance(color: Int): Float =
        (0.2126f * Color.red(color) + 0.7152f * Color.green(color) + 0.0722f * Color.blue(color)) / 255f

    fun contrastOn(background: Int): Int =
        if (luminance(background) > 0.6f) 0xFF111111.toInt() else Color.WHITE

    /** A bright, saturated color taken from an app's artwork, used for glows. */
    fun vivid(d: Drawable?, fallback: Int = DEFAULT_ACCENT): Int {
        if (d == null) return fallback
        return try {
            val size = 24
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val old = Rect(d.bounds)
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bmp))
            d.bounds = old
            val px = IntArray(size * size)
            bmp.getPixels(px, 0, size, 0, 0, size, size)
            bmp.recycle()
            // Group colorful pixels by hue and keep the strongest group, so multicolor logos
            // give one of their colors instead of a muddy average.
            val buckets = 12
            val weight = DoubleArray(buckets)
            val r = DoubleArray(buckets)
            val g = DoubleArray(buckets)
            val b = DoubleArray(buckets)
            val hsv = FloatArray(3)
            for (c in px) {
                if (Color.alpha(c) < 128) continue
                Color.colorToHSV(c, hsv)
                val sat = hsv[1] * hsv[2]
                if (sat < 0.15f) continue
                val i = ((hsv[0] / 360f) * buckets).toInt().coerceIn(0, buckets - 1)
                val w = (sat * sat).toDouble()
                weight[i] += w
                r[i] += Color.red(c) * w
                g[i] += Color.green(c) * w
                b[i] += Color.blue(c) * w
            }
            var best = 0
            for (i in 1 until buckets) if (weight[i] > weight[best]) best = i
            // Mostly grey/white/black artwork: keep a neutral, slightly cool glow.
            if (weight[best] < 0.6) return 0xFFB8C4D6.toInt()
            val w = weight[best]
            Color.colorToHSV(Color.rgb((r[best] / w).toInt(), (g[best] / w).toInt(), (b[best] / w).toInt()), hsv)
            hsv[1] = min(1f, hsv[1] * 1.15f)
            hsv[2] = max(hsv[2], 0.8f)
            Color.HSVToColor(hsv)
        } catch (e: Exception) {
            fallback
        }
    }
}
