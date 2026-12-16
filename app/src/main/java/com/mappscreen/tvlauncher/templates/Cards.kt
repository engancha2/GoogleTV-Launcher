package com.mappscreen.tvlauncher.templates

import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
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
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.roundToInt

/** Rounded text button that follows the template colors. */
class PillButton(ctx: Context, text: CharSequence, private val skin: Skin) : TextView(ctx) {
    private val bg = GradientDrawable()

    init {
        this.text = text
        isFocusable = true
        isClickable = true
        gravity = Gravity.CENTER
        skin.text(this, 15)
        val u = skin.u
        setPadding(u.px(20), u.px(10), u.px(20), u.px(10))
        bg.cornerRadius = u.pxf(40)
        background = bg
        // The pill shows focus itself: no gray system highlight box around it.
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        update(false)
    }

    private fun update(focused: Boolean) {
        val c = skin.style.textColor
        bg.setColor(if (focused) c else Colors.withAlpha(c, 0.12f))
        setTextColor(if (focused) Colors.contrastOn(c) else c)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.mappscreen.tvlauncher.ui.unclipParents(this)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        update(gainFocus)
        animate().scaleX(if (gainFocus) 1.06f else 1f).scaleY(if (gainFocus) 1.06f else 1f).setDuration(140).start()
    }
}

/** Template thumbnail + name + status line. */
class TemplateCard(ctx: Context, private val skin: Skin, val cardWidth: Int) : LinearLayout(ctx) {
    private val frame = FrameLayout(ctx)
    private val image = ImageView(ctx)
    private val title = TextView(ctx)
    private val subtitle = TextView(ctx)
    private val border = GradientDrawable()

    init {
        orientation = VERTICAL
        isFocusable = true
        isClickable = true
        isLongClickable = true
        clipChildren = false
        clipToPadding = false
        // The border and zoom show focus: no gray system highlight box.
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        val u = skin.u
        val h = (cardWidth * 9f / 16f).roundToInt()
        val r = u.pxf(12)
        frame.background = GradientDrawable().apply {
            cornerRadius = r
            setColor(Colors.withAlpha(skin.style.textColor, 0.08f))
        }
        frame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
        }
        frame.clipToOutline = true
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        frame.addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        border.cornerRadius = r
        border.setColor(0)
        border.setStroke(u.px(3).coerceAtLeast(2), skin.style.textColor)
        addView(frame, LayoutParams(cardWidth, h))

        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        skin.text(title, 15)
        addView(title, LayoutParams(cardWidth, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(10) })
        subtitle.maxLines = 1
        subtitle.ellipsize = TextUtils.TruncateAt.END
        skin.text(subtitle, 12, skin.style.secondaryTextColor)
        addView(subtitle, LayoutParams(cardWidth, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(3) })
    }

    fun setTexts(name: String, sub: String) {
        title.text = name
        subtitle.text = sub
        contentDescription = "$name. $sub"
    }

    fun setPreview(d: Drawable?) {
        image.setImageDrawable(d)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val s = if (gainFocus) 1.07f else 1f
        frame.animate().scaleX(s).scaleY(s).setDuration(150).start()
        frame.foreground = if (gainFocus) border else null
        translationZ = if (gainFocus) skin.u.pxf(10) else 0f
        val shift = if (gainFocus) frame.layoutParams.height * (s - 1f) / 2f else 0f
        title.animate().translationY(shift).setDuration(150).start()
        subtitle.animate().translationY(shift).setDuration(150).start()
    }
}
