package com.mappscreen.tvlauncher.home

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.template.Align
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.util.Colors
import com.mappscreen.tvlauncher.widgets.WidgetCard
import java.util.Locale
import kotlin.math.roundToInt

interface HomeCallbacks {
    fun onAppClick(view: View, app: AppEntry)
    fun onAppLongClick(view: AppView)
    fun onButton(id: String)
    fun hasInputs(): Boolean
    fun onWidgetClick(card: WidgetCard)
    fun onWidgetLongClick(card: WidgetCard)
    fun onContentClick(item: com.mappscreen.tvlauncher.media.ContentItem)
    fun onContentLongClick(row: com.mappscreen.tvlauncher.media.ContentRow)
}

object Clocks {
    fun time(ctx: Context): TextClock = TextClock(ctx).apply {
        format12Hour = "h:mm"
        format24Hour = "HH:mm"
    }

    fun date(ctx: Context): TextClock = TextClock(ctx).apply {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        format12Hour = pattern
        format24Hour = pattern
    }
}

/** Clock + date on the left, buttons on the right. */
class HeaderView(ctx: Context, spec: Section.Header, skin: Skin, callbacks: HomeCallbacks) : LinearLayout(ctx) {
    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
        val left = LinearLayout(ctx).apply { orientation = VERTICAL }
        if (spec.clock) {
            left.addView(Clocks.time(ctx).apply { skin.text(this, spec.clockSize, display = true) })
        }
        if (spec.date) {
            left.addView(Clocks.date(ctx).apply {
                skin.text(this, (spec.clockSize * 0.45f).roundToInt().coerceAtLeast(10), skin.style.secondaryTextColor)
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = skin.u.px(4) })
        }
        addView(left, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (spec.buttons.isNotEmpty()) {
            addView(ButtonsBar(ctx, spec.buttons, Align.END, false, skin, callbacks))
        }
    }
}

/** Big standalone clock. */
class ClockSectionView(ctx: Context, spec: Section.Clock, skin: Skin) : LinearLayout(ctx) {
    init {
        orientation = VERTICAL
        gravity = spec.align.gravity
        addView(Clocks.time(ctx).apply {
            skin.text(this, spec.size, display = true, light = spec.light)
            gravity = spec.align.gravity
        })
        if (spec.date) {
            addView(Clocks.date(ctx).apply {
                skin.text(this, spec.dateSize, skin.style.secondaryTextColor)
                gravity = spec.align.gravity
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = skin.u.px(6) })
        }
    }
}

class TextSectionView(ctx: Context, private val spec: Section.Text, skin: Skin) : TextView(ctx) {
    private val base = spec.text.get()
    private var on = true
    private val tick = object : Runnable {
        override fun run() {
            on = !on
            if (spec.blink) alpha = if (on) 1f else 0f
            if (spec.cursor != null) showCursor(on)
            postDelayed(this, BLINK_MS)
        }
    }

    init {
        skin.text(this, spec.size, spec.color ?: skin.style.textColor, display = spec.display)
        gravity = spec.align.gravity
        if (spec.cursor != null) showCursor(true) else text = base
    }

    /** The cursor is hidden by making it transparent, so the text never moves. */
    private fun showCursor(visible: Boolean) {
        val cursor = spec.cursor ?: return
        val s = SpannableString(base + cursor)
        if (!visible) s.setSpan(Hidden(), base.length, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text = s
    }

    /** Transparent and without the template's text shadow (a glow would stay visible otherwise). */
    private class Hidden : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            tp.color = Color.TRANSPARENT
            tp.clearShadowLayer()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (spec.blink || spec.cursor != null) postDelayed(tick, BLINK_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val BLINK_MS = 530L
    }
}

/** Round icon buttons (system settings, launcher options, templates, TV inputs). */
class ButtonsBar(
    ctx: Context,
    ids: List<String>,
    align: Align,
    vertical: Boolean,
    skin: Skin,
    callbacks: HomeCallbacks,
) : LinearLayout(ctx) {
    private val hint = TextView(ctx)

    init {
        orientation = if (vertical) VERTICAL else HORIZONTAL
        gravity = if (vertical) align.gravity else (align.gravity or Gravity.CENTER_VERTICAL)
        clipChildren = false
        clipToPadding = false
        val u = skin.u
        skin.text(hint, 13, skin.style.secondaryTextColor)
        hint.maxLines = 1
        hint.ellipsize = TextUtils.TruncateAt.END
        if (!vertical) addView(hint, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = u.px(12) })
        val size = u.px(40)
        var first = true
        for (id in ids) {
            if (id == "inputs" && !callbacks.hasInputs()) continue
            val (icon, label) = when (id) {
                "settings" -> R.drawable.ic_settings to R.string.btn_settings
                "launcher" -> R.drawable.ic_tune to R.string.btn_launcher
                "templates" -> R.drawable.ic_palette to R.string.btn_templates
                "inputs" -> R.drawable.ic_input to R.string.btn_inputs
                "widgets" -> R.drawable.ic_widgets to R.string.btn_widgets
                else -> continue
            }
            val b = IconButton(ctx, icon, ctx.getString(label), skin, size) { focused, text ->
                if (!vertical) hint.text = if (focused) text else ""
            }
            b.setOnClickListener { callbacks.onButton(id) }
            addView(b, LayoutParams(size, size).apply {
                if (!first) {
                    if (vertical) topMargin = u.px(10) else marginStart = u.px(12)
                }
            })
            first = false
        }
    }
}

class IconButton(
    ctx: Context,
    iconRes: Int,
    label: String,
    private val skin: Skin,
    size: Int,
    private val onFocus: (Boolean, String) -> Unit,
) : FrameLayout(ctx) {
    private val bg = GradientDrawable().apply {
        val r = skin.style.buttonRadius
        if (r < 0) shape = GradientDrawable.OVAL else cornerRadius = skin.u.pxf(r)
        setColor(Colors.withAlpha(skin.style.textColor, 0.12f))
    }
    private val icon = ImageView(ctx)
    private val text = label

    init {
        isFocusable = true
        isClickable = true
        contentDescription = label
        // The focused state is the filled circle: no grey square from the system behind it.
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        background = bg
        icon.setImageResource(iconRes)
        icon.imageTintList = ColorStateList.valueOf(skin.style.textColor)
        val pad = (size * 0.26f).roundToInt()
        addView(icon, LayoutParams(size - pad * 2, size - pad * 2, Gravity.CENTER))
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val c = skin.style.textColor
        bg.setColor(if (gainFocus) c else Colors.withAlpha(c, 0.12f))
        icon.imageTintList = ColorStateList.valueOf(if (gainFocus) Colors.contrastOn(c) else c)
        animate().scaleX(if (gainFocus) 1.12f else 1f).scaleY(if (gainFocus) 1.12f else 1f).setDuration(140).start()
        onFocus(gainFocus, text)
    }
}
