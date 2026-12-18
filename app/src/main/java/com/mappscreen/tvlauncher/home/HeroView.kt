package com.mappscreen.tvlauncher.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.template.ArtAlign
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Big name (and artwork) of the focused app. The art can sit to the right of the name or above it,
 * and a blurred copy can fill the whole hero as a backdrop.
 *
 * [edge] is the layout padding the hero covers when it bleeds to the screen edges, in px: the
 * content keeps that padding so it stays aligned with the rest of the screen.
 *
 * With [Section.Hero.content] the content rows play inside the art ([ContentScreenView]);
 * [arrow] is the key that reaches the hero from the apps, shown in the strip that announces them.
 */
class HeroView(
    ctx: Context,
    private val spec: Section.Hero,
    private val skin: Skin,
    availableWidth: Int,
    edge: Rect?,
    callbacks: HomeCallbacks? = null,
    arrow: String = "◀",
) : FrameLayout(ctx) {
    private val backdrop = if (spec.backdrop) BackdropView(ctx) else null
    private val name = TextView(ctx)
    private val hint = TextView(ctx)
    private val artFrame = FrameLayout(ctx)
    /** What the frame (shadow, corners, border) goes on: the art, or a box with the art and the rows. */
    private val artBox = if (spec.art && spec.content && callbacks != null) FrameLayout(ctx) else artFrame
    private val art = ImageView(ctx)
    private val artBg = GradientDrawable()
    private val artW: Int
    private val artH: Int
    private var current: String? = null
    private var currentLabel: CharSequence = ""

    init {
        val u = skin.u
        val h = u.px(spec.height)
        val pad = edge ?: Rect()
        minimumHeight = h + pad.top
        backdrop?.let { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }

        val top = spec.art && spec.artAlign == ArtAlign.TOP
        val content = LinearLayout(ctx).apply {
            orientation = if (top) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (top) spec.align.gravity else Gravity.CENTER_VERTICAL
            setPadding(pad.left, pad.top, pad.right, pad.bottom)
        }
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, h + pad.top))

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL or spec.align.gravity
        }
        name.maxLines = if (top) 1 else 2
        name.ellipsize = TextUtils.TruncateAt.END
        name.gravity = spec.align.gravity
        skin.text(name, spec.nameSize, display = true)
        texts.addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (spec.hint) {
            hint.text = ctx.getString(R.string.hero_hint)
            hint.gravity = spec.align.gravity
            skin.text(hint, 13, skin.style.secondaryTextColor)
            texts.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = u.px(10)
            })
        }

        if (top) {
            // Art on top, as big as fits; the name and hint underneath.
            val textH = (spec.nameSize * 1.35f + if (spec.hint) 13 * 1.35f + 10 else 0f).roundToInt()
            var ah = u.px(spec.height - textH - 12).coerceAtLeast(u.px(40))
            var aw = (ah * 16f / 9f).roundToInt()
            if (aw > availableWidth) {
                aw = availableWidth
                ah = (aw * 9f / 16f).roundToInt()
            }
            artW = aw
            artH = ah
        } else {
            artH = (h * 0.92f).roundToInt()
            artW = (artH * 16f / 9f).roundToInt()
        }

        if (spec.art) {
            val r = u.pxf(spec.artRadius)
            artBg.cornerRadius = r
            artFrame.background = artBg
            val outline = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
            }
            artFrame.outlineProvider = outline
            artFrame.clipToOutline = true
            artFrame.addView(art, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            if (artBox !== artFrame) {
                artBox.outlineProvider = outline
                artBox.clipToOutline = true
                artBox.addView(artFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                artBox.addView(
                    ContentScreenView(ctx, skin, callbacks!!, arrow, spec.align) { card -> showContent(card) },
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
                )
            }
            artBox.elevation = u.pxf(8)
            if (spec.artBorderWidth > 0) {
                val bw = u.px(spec.artBorderWidth).coerceAtLeast(1)
                artBox.foreground = GradientDrawable().apply {
                    cornerRadius = (r - bw / 2f).coerceAtLeast(0f)
                    setColor(0)
                    setStroke(bw, spec.artBorderColor)
                }
            }
            artFrame.alpha = 0f
        }

        if (top) {
            if (spec.art) content.addView(artBox, LinearLayout.LayoutParams(artW, artH))
            content.addView(texts, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = u.px(12)
            })
        } else {
            content.addView(texts, LinearLayout.LayoutParams(0, h, 1f))
            if (spec.art) {
                content.addView(artBox, LinearLayout.LayoutParams(artW, artH).apply { marginStart = u.px(24) })
            }
        }
    }

    /** A content card inside the art has the focus (or none, [card] null): its title takes the name's place. */
    private fun showContent(card: ContentCardView?) {
        name.text = card?.item?.title ?: currentLabel
    }

    fun show(app: AppEntry) {
        if (app.key == current) return
        current = app.key
        currentLabel = app.label
        name.text = app.label
        name.alpha = 0.2f
        name.animate().alpha(1f).setDuration(220).start()
        backdrop?.show(app.newBanner(), app.newIcon(), app.color)
        if (!spec.art) return
        val banner = app.newBanner()
        if (banner != null) {
            art.setPadding(0, 0, 0, 0)
            ArtEffects.show(art, banner, spec.pixelate, null, skin.u, artW, artH, crop = true)
        } else {
            val p = (artH * 0.22f).roundToInt()
            art.setPadding(p, p, p, p)
            ArtEffects.show(art, app.newIcon(), spec.pixelate, null, skin.u, artW - p * 2, artH - p * 2, crop = false)
        }
        artBg.setColor(Colors.darken(app.color, 0.45f))
        artFrame.alpha = 0.3f
        artFrame.animate().alpha(1f).setDuration(260).start()
    }
}

/**
 * Blurred, enlarged art that fades out at the bottom. The blur is done by shrinking the art a lot
 * and enlarging it again with smoothing, which works on every Android version.
 */
private class BackdropView(ctx: Context) : View(ctx) {
    private var current: Bitmap? = null
    private var previous: Bitmap? = null
    private var mix = 1f
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val mask = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val src = Rect()
    private val dst = Rect()

    /** Blurred banner; apps without one get a wash of their color with the icon glowing in the middle. */
    fun show(banner: Drawable?, icon: Drawable, color: Int) {
        val next = blur(banner, icon, color) ?: return
        previous?.recycle()
        previous = current
        current = next
        animator?.cancel()
        mix = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350
            addUpdateListener {
                mix = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun blur(banner: Drawable?, icon: Drawable, color: Int): Bitmap? = try {
        val big = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        val c = Canvas(big)
        if (banner != null) {
            val iw = banner.intrinsicWidth
            val ih = banner.intrinsicHeight
            if (iw > 0 && ih > 0) {
                val s = max(160f / iw, 90f / ih)
                val w = (iw * s).roundToInt()
                val h = (ih * s).roundToInt()
                banner.setBounds((160 - w) / 2, (90 - h) / 2, (160 - w) / 2 + w, (90 - h) / 2 + h)
            } else {
                banner.setBounds(0, 0, 160, 90)
            }
            banner.draw(c)
        } else {
            c.drawColor(Colors.darken(color, 0.55f))
            icon.setBounds(55, 20, 105, 70)
            icon.draw(c)
        }
        val small = Bitmap.createScaledBitmap(big, 64, 36, true)
        big.recycle()
        boxBlur(small, 5)
        small
    } catch (e: Throwable) {
        null
    }

    /** Three passes of a box blur (close to a gaussian), in place. Tiny bitmaps only. */
    private fun boxBlur(bmp: Bitmap, r: Int) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(3) {
            pass(px, tmp, w, h, r, horizontal = true)
            pass(tmp, px, w, h, r, horizontal = false)
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        for (line in 0 until lines) {
            for (i in 0 until len) {
                var a = 0
                var rr = 0
                var g = 0
                var b = 0
                var n = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, len - 1)
                    val p = src[if (horizontal) line * w + j else j * w + line]
                    a += p ushr 24
                    rr += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    n++
                }
                dst[if (horizontal) line * w + i else i * w + line] =
                    ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        mask.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w == 0 || h == 0 || current == null) return
        val save = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
        previous?.let { draw(canvas, it, 255) }
        current?.let { draw(canvas, it, (mix * 255).roundToInt()) }
        canvas.drawColor(DIM)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), mask)
        canvas.restoreToCount(save)
    }

    /** Center-crop of [bmp] over the whole view. */
    private fun draw(canvas: Canvas, bmp: Bitmap, alpha: Int) {
        val vr = width / height.toFloat()
        val br = bmp.width / bmp.height.toFloat()
        if (br > vr) {
            val sw = (bmp.height * vr).roundToInt()
            src.set((bmp.width - sw) / 2, 0, (bmp.width + sw) / 2, bmp.height)
        } else {
            val sh = (bmp.width / vr).roundToInt()
            src.set(0, (bmp.height - sh) / 2, bmp.width, (bmp.height + sh) / 2)
        }
        dst.set(0, 0, width, height)
        paint.alpha = alpha
        canvas.drawBitmap(bmp, src, dst, paint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val DIM = 0x47000000
    }
}
