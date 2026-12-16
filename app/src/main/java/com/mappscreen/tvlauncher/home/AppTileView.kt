package com.mappscreen.tvlauncher.home

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.template.LabelMode
import com.mappscreen.tvlauncher.template.TileShape
import com.mappscreen.tvlauncher.template.TileStyle
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Something on the home screen that represents an app (tile or list item). */
interface AppView {
    val app: AppEntry
    var section: AppsSectionView?
    /** Color for the background glow while this app is focused. */
    val glowColor: Int get() = app.color
    fun setMoving(moving: Boolean)
}

/** App tile: banner (16:9 artwork), icon or circle, with focus zoom, border and glow. */
class AppTileView(
    ctx: Context,
    override val app: AppEntry,
    private val ts: TileStyle,
    private val skin: Skin,
    private val tileW: Int,
    private val tileH: Int,
) : LinearLayout(ctx), AppView {

    override var section: AppsSectionView? = null
    private val holder = FrameLayout(ctx)
    private val card = FrameLayout(ctx)
    private val glow: View?
    private val label: TextView?
    private val border: GradientDrawable
    private val movingBorder: GradientDrawable
    private val baseBorder: GradientDrawable?
    private val focusedForeground: Drawable?
    private val shadow: View?
    private var pulse: ObjectAnimator? = null
    private val radius: Float
    override val glowColor: Int = ts.tint ?: app.color
    private var innerLabel = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false
        isFocusable = true
        isClickable = true
        isLongClickable = true
        contentDescription = app.label
        holder.clipChildren = false
        holder.clipToPadding = false

        val u = skin.u
        val circle = ts.shape == TileShape.CIRCLE
        radius = if (circle) min(tileW, tileH) / 2f else u.pxf(ts.cornerRadius).coerceAtMost(min(tileW, tileH) / 2f)

        // Glow behind the card (only visible while focused).
        glow = if (ts.focus.glow) {
            val gx = (tileW * 0.18f).roundToInt()
            val gy = (tileH * 0.30f).roundToInt()
            GlowView(ctx, glowColor).apply {
                alpha = 0f
                holder.addView(this, FrameLayout.LayoutParams(tileW + gx * 2, tileH + gy * 2).apply {
                    setMargins(-gx, -gy, -gx, -gy)
                })
            }
        } else {
            null
        }

        // Solid offset shadow (comic / pixel-art look), drawn behind the card.
        shadow = ts.shadow?.let { sh ->
            View(ctx).apply {
                background = GradientDrawable().apply {
                    if (circle) shape = GradientDrawable.OVAL else cornerRadius = radius
                    setColor(sh.color)
                }
                translationX = u.pxf(sh.x)
                translationY = u.pxf(sh.y)
                holder.addView(this, FrameLayout.LayoutParams(tileW, tileH))
            }
        }

        val bgColor = ts.background ?: Colors.darken(glowColor, 0.42f)
        card.background = GradientDrawable().apply {
            if (circle) shape = GradientDrawable.OVAL else cornerRadius = radius
            setColor(bgColor)
        }
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                if (circle) o.setOval(0, 0, v.width, v.height) else o.setRoundRect(0, 0, v.width, v.height, radius)
            }
        }
        card.clipToOutline = true
        fillCard(ctx, circle, bgColor)

        border = strokeDrawable(circle, u.px(ts.focus.borderWidth).coerceAtLeast(if (ts.focus.borderWidth > 0) 1 else 0), ts.focus.borderColor)
        baseBorder = if (ts.borderWidth > 0) strokeDrawable(circle, u.px(ts.borderWidth).coerceAtLeast(1), ts.borderColor) else null
        card.foreground = baseBorder
        // Focused: an optional soft reflection, under the focus border (or the resting one).
        val edge = if (ts.focus.borderWidth > 0) border else baseBorder
        val shine = if (ts.focus.shine) {
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x47FFFFFF, 0x10FFFFFF, 0x00FFFFFF)).apply {
                if (circle) shape = GradientDrawable.OVAL else cornerRadius = radius
            }
        } else {
            null
        }
        focusedForeground = when {
            shine == null -> edge
            edge == null -> shine
            else -> LayerDrawable(arrayOf(shine, edge))
        }
        movingBorder = strokeDrawable(circle, u.px(3).coerceAtLeast(2), skin.style.accentColor).apply {
            setColor(Colors.withAlpha(skin.style.accentColor, 0.18f))
        }
        holder.addView(card, FrameLayout.LayoutParams(tileW, tileH))
        val badgeSize = (min(tileW, tileH) * 0.3f).roundToInt().coerceIn(u.px(18), u.px(30))
        ParentalBadge.create(ctx, app.key, badgeSize)?.let { b ->
            val inset = if (circle) 0 else u.px(5)
            // Above the card even while it's lifted by focus.
            b.elevation = u.pxf(14)
            holder.addView(b, FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.END).apply {
                topMargin = inset
                marginEnd = inset
            })
        }
        addView(holder, LayoutParams(tileW, tileH))

        // No name under the tile when it already shows it inside (apps without a TV banner).
        label = if (ts.label != LabelMode.NEVER && !innerLabel) {
            TextView(ctx).apply {
                text = app.label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_HORIZONTAL
                skin.text(this, ts.labelSize, ts.labelColor)
                visibility = if (ts.label == LabelMode.FOCUSED) INVISIBLE else VISIBLE
                this@AppTileView.addView(this, LayoutParams((tileW * 1.2f).roundToInt(), LayoutParams.WRAP_CONTENT).apply {
                    topMargin = u.px(8)
                })
            }
        } else {
            null
        }
    }

    /**
     * A border drawn over the card. GradientDrawable draws the stroke centered on a rect inset by
     * half its width, so the radius is reduced to make its outer edge follow the card's clip.
     */
    private fun strokeDrawable(circle: Boolean, width: Int, color: Int) = GradientDrawable().apply {
        if (circle) shape = GradientDrawable.OVAL else cornerRadius = (radius - width / 2f).coerceAtLeast(0f)
        setColor(0)
        setStroke(width, color)
    }

    private fun fillCard(ctx: Context, circle: Boolean, bgColor: Int) {
        val banner = if (ts.shape == TileShape.BANNER) app.newBanner() else null
        if (banner != null) {
            card.addView(ImageView(ctx).apply {
                ArtEffects.show(this, banner, ts, skin.u, tileW, tileH, crop = true)
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return
        }
        val u = skin.u
        val maxIcon = (min(tileW, tileH) * if (circle) 0.62f else 0.7f).roundToInt()
        val iconPx = u.px(ts.iconSize).coerceAtMost(maxIcon)
        val inner = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
        }
        inner.addView(ImageView(ctx).apply {
            ArtEffects.show(this, app.newIcon(), ts, u, iconPx, iconPx, crop = false)
        }, LayoutParams(iconPx, iconPx))
        // Phone apps have no TV banner: show the name inside wide tiles so they're recognizable.
        if (ts.shape == TileShape.BANNER && tileW > tileH * 1.3f && ts.label != LabelMode.ALWAYS) {
            innerLabel = true
            inner.addView(TextView(ctx).apply {
                text = app.label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                // A translucent tile shows the template background through it: use the text color.
                // (or the label color when it reads well on the tile, e.g. green on a terminal).
                val onTile = when {
                    Color.alpha(bgColor) < 160 -> skin.style.textColor
                    abs(Colors.luminance(ts.labelColor) - Colors.luminance(bgColor)) > 0.35f -> ts.labelColor
                    else -> Colors.contrastOn(bgColor)
                }
                skin.text(this, (ts.labelSize - 1).coerceAtLeast(8), onTile)
                setPadding(u.px(8), 0, u.px(8), 0)
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(6) })
        }
        card.addView(inner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val s = if (gainFocus) ts.focus.scale else 1f
        holder.animate().scaleX(s).scaleY(s).setDuration(160).start()
        translationZ = if (gainFocus) skin.u.pxf(12) else 0f
        val sh = ts.shadow
        if (sh == null) {
            card.elevation = if (gainFocus) skin.u.pxf(10) else 0f
        } else {
            // The tile "lifts": its solid shadow moves further away.
            val k = if (gainFocus) 1.6f else 1f
            shadow?.animate()?.translationX(skin.u.pxf(sh.x) * k)?.translationY(skin.u.pxf(sh.y) * k)?.setDuration(160)?.start()
        }
        if (pulse == null) card.foreground = restingForeground(gainFocus)
        glow?.animate()?.alpha(if (gainFocus) 1f else 0f)?.setDuration(200)?.start()
        label?.let {
            if (ts.label == LabelMode.FOCUSED) it.visibility = if (gainFocus) VISIBLE else INVISIBLE
            it.animate().translationY(if (gainFocus) tileH * (s - 1f) / 2f else 0f).setDuration(160).start()
        }
    }

    override fun setMoving(moving: Boolean) {
        pulse?.cancel()
        pulse = null
        card.alpha = 1f
        if (moving) {
            card.foreground = movingBorder
            pulse = ObjectAnimator.ofFloat(card, "alpha", 1f, 0.6f).apply {
                duration = 550
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        } else {
            card.foreground = restingForeground(isFocused)
        }
    }

    private fun restingForeground(focused: Boolean) = if (focused) focusedForeground else baseBorder

    override fun onDetachedFromWindow() {
        pulse?.cancel()
        super.onDetachedFromWindow()
    }
}

/** Compact list row (icon + name) for sidebars. */
class AppListItemView(
    ctx: Context,
    override val app: AppEntry,
    private val ts: TileStyle,
    private val skin: Skin,
) : LinearLayout(ctx), AppView {

    override var section: AppsSectionView? = null
    override val glowColor: Int = ts.tint ?: app.color
    private val bg: GradientDrawable
    private var pulse: ObjectAnimator? = null

    init {
        val u = skin.u
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        isLongClickable = true
        contentDescription = app.label
        setPadding(u.px(10), u.px(7), u.px(10), u.px(7))
        bg = GradientDrawable().apply {
            cornerRadius = u.pxf(10)
            setColor(0)
        }
        background = bg
        val iconPx = u.px(ts.iconSize)
        addView(ImageView(ctx).apply {
            ArtEffects.show(this, app.newIcon(), ts, u, iconPx, iconPx, crop = false)
        }, LayoutParams(iconPx, iconPx))
        addView(TextView(ctx).apply {
            text = app.label
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            skin.text(this, ts.labelSize, ts.labelColor)
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = u.px(12) })
        val badgeSize = (iconPx * 0.7f).roundToInt().coerceAtLeast(u.px(14))
        ParentalBadge.create(ctx, app.key, badgeSize)?.let { b ->
            addView(b, LayoutParams(badgeSize, badgeSize).apply { marginStart = u.px(8) })
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (pulse == null) bg.setColor(if (gainFocus) Colors.withAlpha(skin.style.textColor, 0.16f) else 0)
        bg.setStroke(if (gainFocus) skin.u.px(2).coerceAtLeast(1) else 0, ts.focus.borderColor)
        animate().scaleX(if (gainFocus) 1.04f else 1f).scaleY(if (gainFocus) 1.04f else 1f).setDuration(140).start()
    }

    override fun setMoving(moving: Boolean) {
        pulse?.cancel()
        pulse = null
        alpha = 1f
        if (moving) {
            bg.setColor(Colors.withAlpha(skin.style.accentColor, 0.3f))
            pulse = ObjectAnimator.ofFloat(this, "alpha", 1f, 0.6f).apply {
                duration = 550
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        } else {
            bg.setColor(if (isFocused) Colors.withAlpha(skin.style.textColor, 0.16f) else 0)
        }
    }

    override fun onDetachedFromWindow() {
        pulse?.cancel()
        super.onDetachedFromWindow()
    }
}
