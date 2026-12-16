package com.mappscreen.tvlauncher.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.LruCache
import android.widget.ImageView
import com.mappscreen.tvlauncher.LauncherApp

/** Loads content row images (content:// of the app that published them), downsampled and cached. */
object ContentImages {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 10).toInt().coerceAtLeast(8 * 1024 * 1024)) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Shows [uri] in [iv] at about [w] × [h] pixels. A later call for the same view wins. */
    fun load(ctx: Context, iv: ImageView, uri: Uri, w: Int, h: Int) {
        val withSize = uri.buildUpon().appendQueryParameter("w", w.toString()).build()
        val key = "$withSize@$h"
        iv.tag = key
        cache.get(key)?.let {
            iv.setImageBitmap(it)
            return
        }
        iv.setImageDrawable(null)
        LauncherApp.io.execute {
            val bmp = decode(ctx, withSize, w, h) ?: return@execute
            cache.put(key, bmp)
            LauncherApp.main.post { if (iv.tag == key) iv.setImageBitmap(bmp) }
        }
    }

    private fun decode(ctx: Context, uri: Uri, w: Int, h: Int): Bitmap? = try {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    } catch (e: Throwable) {
        Log.w("ContentImages", "Cannot load $uri: $e")
        null
    }
}
