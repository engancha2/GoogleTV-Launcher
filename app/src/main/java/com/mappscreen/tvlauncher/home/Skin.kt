package com.mappscreen.tvlauncher.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.util.Log
import android.widget.TextView
import com.mappscreen.tvlauncher.template.Fonts
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.template.TemplateFiles
import com.mappscreen.tvlauncher.util.Units

/** Everything a view needs to draw itself with the active template. */
class Skin(val template: Template, val u: Units) {
    val style = template.style
    val bodyFont: Typeface? = Fonts.resolve(style.font, template.files)
    val displayFont: Typeface? = Fonts.resolve(style.displayFont, template.files) ?: bodyFont
    private val lightFont: Typeface by lazy { Typeface.create("sans-serif-light", Typeface.NORMAL) }

    fun text(tv: TextView, size: Int, color: Int = style.textColor, display: Boolean = false, light: Boolean = false) {
        u.textSize(tv, size)
        tv.setTextColor(color)
        val tf = when {
            display && style.displayFont != null -> displayFont
            light && style.displayFont == null -> lightFont
            display -> displayFont
            else -> bodyFont
        }
        tf?.let { tv.typeface = it }
        tv.includeFontPadding = false
        style.textShadow?.let { s ->
            // A radius of 0 would remove the shadow: a tiny one draws a hard, unblurred shadow.
            tv.setShadowLayer(u.pxf(s.radius).coerceAtLeast(0.01f), u.pxf(s.x), u.pxf(s.y), s.color)
        }
    }
}

object Images {
    /** Decodes an image of a template, downsampled to about [reqW] × [reqH]. */
    fun decode(files: TemplateFiles, path: String, reqW: Int, reqH: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        files.open(path)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            files.open(path)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }
    } catch (e: Throwable) {
        // OutOfMemoryError included: a bad template must never crash the launcher.
        null
    }

    fun decode(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            .also { if (it == null) Log.w("Images", "Could not decode image (${bytes.size} bytes)") }
    } catch (e: Throwable) {
        Log.w("Images", "Could not decode image", e)
        null
    }

    private var bgKey: String? = null
    private var bgBitmap: Bitmap? = null

    /** The wallpaper of the active template, cached across re-renders. */
    @Synchronized
    fun background(t: Template, path: String, w: Int, h: Int): Bitmap? {
        val key = "${t.id}:${t.stamp}:$path:$w"
        if (key == bgKey) return bgBitmap
        bgBitmap = decode(t.files, path, w, h)
        bgKey = key
        return bgBitmap
    }
}
