package com.mappscreen.tvlauncher.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import com.mappscreen.tvlauncher.template.TileStyle
import com.mappscreen.tvlauncher.util.Units
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Template effects on app icons and banners: pixelate (pixel art) and monochrome tint. */
object ArtEffects {

    /**
     * Shows [art] in [iv], which will be [w] × [h] px. [crop] fills the area (banners) instead of
     * fitting inside it (icons).
     */
    fun show(iv: ImageView, art: Drawable, ts: TileStyle, u: Units, w: Int, h: Int, crop: Boolean) =
        show(iv, art, ts.pixelate, ts.tint, u, w, h, crop)

    fun show(iv: ImageView, art: Drawable, pixelate: Int, tintColor: Int?, u: Units, w: Int, h: Int, crop: Boolean) {
        val block = if (pixelate > 0) u.px(pixelate).coerceAtLeast(2) else 0
        val pixels = if (block > 0 && w > 0 && h > 0) pixelate(art, w, h, block, crop) else null
        if (pixels != null) {
            iv.scaleType = ImageView.ScaleType.FIT_XY
            iv.setImageDrawable(pixels)
        } else {
            iv.scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            iv.setImageDrawable(art)
        }
        iv.colorFilter = tintColor?.let { tint(it) }
    }

    /** Luminance mapped to shades of [color]; keeps the alpha. */
    fun tint(color: Int): ColorFilter {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        // A little contrast boost so logos stay readable in one color.
        val k = 1.15f
        val lr = 0.299f * k
        val lg = 0.587f * k
        val lb = 0.114f * k
        return ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            lr * r, lg * r, lb * r, 0f, 0f,
            lr * g, lg * g, lb * g, 0f, 0f,
            lr * b, lg * b, lb * b, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )))
    }

    private fun pixelate(art: Drawable, w: Int, h: Int, block: Int, crop: Boolean): Drawable? = try {
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val iw = art.intrinsicWidth
        val ih = art.intrinsicHeight
        if (iw > 0 && ih > 0) {
            val s = if (crop) max(w / iw.toFloat(), h / ih.toFloat()) else min(w / iw.toFloat(), h / ih.toFloat())
            val dw = (iw * s).roundToInt()
            val dh = (ih * s).roundToInt()
            art.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh)
        } else {
            art.setBounds(0, 0, w, h)
        }
        art.draw(Canvas(full))
        // Halve step by step (an average of every pixel, not a sample), then the final size.
        val tw = ((w + block - 1) / block).coerceAtLeast(1)
        val th = ((h + block - 1) / block).coerceAtLeast(1)
        var cur = full
        while (cur.width / 2 >= tw && cur.height / 2 >= th) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== full) cur.recycle()
            cur = next
        }
        val small = Bitmap.createScaledBitmap(cur, tw, th, true)
        if (cur !== small) cur.recycle()
        if (full !== small && !full.isRecycled) full.recycle()
        PixelDrawable(small, block)
    } catch (e: Throwable) {
        Log.w("ArtEffects", "Could not pixelate", e)
        null
    }

    /** Draws a small bitmap enlarged by a whole number, without smoothing, centered. */
    private class PixelDrawable(private val bmp: Bitmap, private val block: Int) : Drawable() {
        private val paint = Paint().apply {
            isFilterBitmap = false
            isAntiAlias = false
        }
        private val dst = Rect()

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = bmp.width * block
            val h = bmp.height * block
            val l = b.left + (b.width() - w) / 2
            val t = b.top + (b.height() - h) / 2
            dst.set(l, t, l + w, t + h)
            canvas.save()
            canvas.clipRect(b)
            canvas.drawBitmap(bmp, null, dst, paint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
