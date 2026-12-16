package com.mappscreen.tvlauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.util.Colors
import com.mappscreen.tvlauncher.util.Units
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Look of the settings panel and the setup wizard: dark glass surfaces, system fonts for
 * legibility and the active template's accent color for focus and highlights.
 */
class Ui(val u: Units, templateAccent: Int) {
    val accent: Int = readable(templateAccent)
    val onAccent: Int = Colors.contrastOn(accent)
    val text = Color.WHITE
    val text2 = 0xB8FFFFFF.toInt()
    val text3 = 0x80FFFFFF.toInt()
    val surface = 0xFF12161C.toInt()
    val line = 0x1FFFFFFF
    val success = 0xFF5BD38A.toInt()
    val warning = 0xFFF5B851.toInt()

    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun px(v: Int) = u.px(v)
    fun pxf(v: Float) = u.pxf(v)

    fun text(tv: TextView, size: Int, color: Int = text, bold: Boolean = false) {
        u.textSize(tv, size)
        tv.setTextColor(color)
        tv.typeface = if (bold) medium else regular
        tv.includeFontPadding = false
    }

    fun label(ctx: Context, s: CharSequence, size: Int, color: Int = text, bold: Boolean = false) =
        TextView(ctx).apply {
            text = s
            text(this, size, color, bold)
        }

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(color)
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    fun icon(ctx: Context, res: Int, color: Int = accent): Drawable =
        ctx.getDrawable(res)!!.mutate().apply { setTint(color) }

    companion object {
        fun of(template: Template, u: Units) = Ui(u, template.style.accentColor)

        /** The accent must read well on a dark surface: dark accents are lightened. */
        fun readable(c: Int): Int {
            var color = c or 0xFF000000.toInt()
            var i = 0
            while (Colors.luminance(color) < 0.32f && i < 8) {
                color = blend(color, Color.WHITE, 0.18f)
                i++
            }
            return color
        }

        fun blend(a: Int, b: Int, t: Float): Int {
            val r = Color.red(a) + (Color.red(b) - Color.red(a)) * t
            val g = Color.green(a) + (Color.green(b) - Color.green(a)) * t
            val bl = Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t
            return Color.rgb(r.roundToInt(), g.roundToInt(), bl.roundToInt())
        }
    }
}

/** Animated on/off switch. */
class ToggleView(ctx: Context, private val ui: Ui) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var pos = 0f
    private var anim: ValueAnimator? = null
    /** Inside a focused row the colors turn to the row's contrast color. */
    var onFocusedRow = false
        set(v) {
            field = v
            invalidate()
        }

    var checked = false
        private set

    fun setChecked(v: Boolean, animate: Boolean = true) {
        if (v == checked && anim == null) return
        checked = v
        anim?.cancel()
        val to = if (v) 1f else 0f
        if (!animate) {
            pos = to
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(pos, to).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                pos = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(ui.px(40), ui.px(22))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val trackOn = if (onFocusedRow) ui.onAccent else ui.accent
        val trackOff = if (onFocusedRow) Colors.withAlpha(ui.onAccent, 0.22f) else 0x2EFFFFFF
        // ArgbEvaluator keeps the alpha (an "off" track is translucent).
        paint.style = Paint.Style.FILL
        paint.color = argb.evaluate(pos, trackOff, trackOn) as Int
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, h / 2, h / 2, paint)
        if (pos < 1f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (h * 0.07f).coerceAtLeast(1f)
            paint.color = Colors.withAlpha(if (onFocusedRow) ui.onAccent else Color.WHITE, 0.45f * (1f - pos))
            rect.inset(paint.strokeWidth / 2, paint.strokeWidth / 2)
            c.drawRoundRect(rect, h / 2, h / 2, paint)
            paint.style = Paint.Style.FILL
        }
        val pad = h * 0.16f
        val r = h / 2 - pad
        val cx = pad + r + (w - 2 * pad - 2 * r) * pos
        val knobOff = if (onFocusedRow) ui.onAccent else 0xFFD6DBE1.toInt()
        val knobOn = if (onFocusedRow) ui.accent else ui.onAccent
        paint.color = argb.evaluate(pos, knobOff, knobOn) as Int
        c.drawCircle(cx, h / 2, r * (0.82f + 0.18f * pos), paint)
    }

    private val argb = android.animation.ArgbEvaluator()
}

/** Small rounded status label ("✓ Hecho", "Faltan 2 pasos"). */
class Chip(ctx: Context, private val ui: Ui, text: CharSequence, private val color: Int, private val iconRes: Int = 0) : LinearLayout(ctx) {
    private val bg = GradientDrawable().apply { cornerRadius = ui.pxf(20f) }
    private val icon = ImageView(ctx)
    private val label = ui.label(ctx, text, 11, color, bold = true)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = bg
        setPadding(ui.px(9), ui.px(3), ui.px(10), ui.px(3))
        if (iconRes != 0) addView(icon, LayoutParams(ui.px(12), ui.px(12)).apply { marginEnd = ui.px(4) })
        addView(label)
        setOnFocusedRow(false)
    }

    /** Inside a focused (accent-filled) row the chip switches to the row's contrast color. */
    fun setOnFocusedRow(focused: Boolean) {
        val c = if (focused) ui.onAccent else color
        bg.setColor(Colors.withAlpha(c, if (focused) 0.14f else 0.18f))
        label.setTextColor(c)
        if (iconRes != 0) icon.setImageDrawable(ui.icon(context, iconRes, c))
    }
}

/** Ring with the share of completed steps and the percentage in the middle. */
class ProgressRing(ctx: Context, private val ui: Ui) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = ui.medium; color = Color.WHITE }
    private val oval = RectF()
    private var shown = 0f
    private var target = 0f

    fun setProgress(p: Float) {
        target = p.coerceIn(0f, 1f)
        ValueAnimator.ofFloat(shown, target).apply {
            duration = 600
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        val stroke = s * 0.09f
        paint.strokeWidth = stroke
        oval.set(stroke, stroke, s - stroke, s - stroke)
        paint.color = 0x26FFFFFF
        c.drawArc(oval, 0f, 360f, false, paint)
        paint.color = ui.accent
        if (shown > 0f) c.drawArc(oval, -90f, 360f * shown, false, paint)
        textPaint.textSize = s * 0.26f
        val y = s / 2 - (textPaint.descent() + textPaint.ascent()) / 2
        c.drawText("${(target * 100).roundToInt()}%", s / 2, y, textPaint)
    }
}

/**
 * A setting as a pill: icon, title (and subtitle), value and a trailing mark. Focus fills it with
 * the accent color and lifts it slightly.
 */
class PillRow(ctx: Context, private val ui: Ui) : LinearLayout(ctx) {
    enum class Trailing { NONE, CHEVRON, EXTERNAL, TOGGLE }

    private val bg = GradientDrawable().apply { cornerRadius = ui.pxf(40f) }
    private val iconView = ImageView(ctx)
    private val texts = LinearLayout(ctx).apply { orientation = VERTICAL }
    private val title = TextView(ctx)
    private val subtitle = TextView(ctx)
    private val value = TextView(ctx)
    private val extras = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val trailingIcon = ImageView(ctx)
    val toggle = ToggleView(ctx, ui)
    private var iconRes = 0
    private var trailing = Trailing.NONE

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        clipToPadding = false
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        minimumHeight = ui.px(48)
        setPadding(ui.px(16), ui.px(8), ui.px(16), ui.px(8))
        background = bg
        bg.setColor(0)
        addView(iconView, LayoutParams(ui.px(20), ui.px(20)).apply { marginEnd = ui.px(16) })
        ui.text(title, 15, ui.text, bold = true)
        title.maxLines = 2
        title.ellipsize = TextUtils.TruncateAt.END
        texts.addView(title)
        ui.text(subtitle, 11, ui.text2)
        subtitle.maxLines = 2
        subtitle.visibility = GONE
        subtitle.setLineSpacing(0f, 1.15f)
        texts.addView(subtitle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(3) })
        addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(extras, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(10) })
        ui.text(value, 12, ui.text2)
        value.maxLines = 1
        value.ellipsize = TextUtils.TruncateAt.END
        value.maxWidth = ui.px(190)
        value.visibility = GONE
        addView(value, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(10) })
        addView(trailingIcon, LayoutParams(ui.px(16), ui.px(16)).apply { marginStart = ui.px(10) })
        addView(toggle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(12) })
        setTrailing(Trailing.NONE)
    }

    fun set(iconRes: Int, title: CharSequence, subtitle: CharSequence? = null, value: CharSequence? = null, trailing: Trailing = Trailing.CHEVRON): PillRow {
        this.iconRes = iconRes
        iconView.visibility = if (iconRes == 0) GONE else VISIBLE
        this.title.text = title
        setSubtitle(subtitle)
        setValue(value)
        setTrailing(trailing)
        contentDescription = listOfNotNull(title, subtitle, value).joinToString(". ")
        updateColors(isFocused)
        return this
    }

    /** An app icon instead of a tinted vector icon. */
    fun setAppIcon(d: Drawable) {
        iconRes = 0
        iconView.visibility = VISIBLE
        iconView.setImageDrawable(d)
    }

    /** Any view (a key cap…) in place of the icon. */
    fun setLeading(v: View) {
        iconRes = 0
        iconView.visibility = GONE
        addView(v, 0, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = ui.px(16) })
    }

    fun setSubtitle(s: CharSequence?) {
        subtitle.text = s
        subtitle.visibility = if (s.isNullOrEmpty()) GONE else VISIBLE
    }

    fun setValue(s: CharSequence?) {
        value.text = s
        value.visibility = if (s.isNullOrEmpty()) GONE else VISIBLE
    }

    fun setTrailing(t: Trailing) {
        trailing = t
        toggle.visibility = if (t == Trailing.TOGGLE) VISIBLE else GONE
        trailingIcon.visibility = if (t == Trailing.CHEVRON || t == Trailing.EXTERNAL) VISIBLE else GONE
        updateColors(isFocused)
    }

    /** Chips or other small views between the title and the value. */
    fun setExtras(vararg views: View) {
        extras.removeAllViews()
        views.forEach { extras.addView(it, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = ui.px(6) }) }
        updateColors(isFocused)
    }

    private fun updateColors(focused: Boolean) {
        val fg = if (focused) ui.onAccent else ui.text
        val fg2 = if (focused) Colors.withAlpha(ui.onAccent, 0.75f) else ui.text2
        bg.setColor(if (focused) ui.accent else 0)
        title.setTextColor(fg)
        subtitle.setTextColor(fg2)
        value.setTextColor(fg2)
        if (iconRes != 0) iconView.setImageDrawable(ui.icon(context, iconRes, if (focused) ui.onAccent else ui.accent))
        val tr = when (trailing) {
            Trailing.CHEVRON -> R.drawable.ic_chevron_right
            Trailing.EXTERNAL -> R.drawable.ic_open_in_new
            else -> 0
        }
        if (tr != 0) trailingIcon.setImageDrawable(ui.icon(context, tr, fg2))
        toggle.onFocusedRow = focused
        for (i in 0 until extras.childCount) (extras.getChildAt(i) as? Chip)?.setOnFocusedRow(focused)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        updateColors(gainFocus)
        val s = if (gainFocus) 1.025f else 1f
        animate().scaleX(s).scaleY(s).setDuration(140).start()
        elevation = if (gainFocus) ui.pxf(8f) else 0f
    }
}

/** Primary (filled) or secondary (subtle) rounded button for the wizard and dialogs. */
class KitButton(ctx: Context, private val ui: Ui, text: CharSequence, private val primary: Boolean, iconRes: Int = 0) : LinearLayout(ctx) {
    /** Rounded rectangle (not a pill). */
    private val bg = GradientDrawable().apply { cornerRadius = ui.pxf(BUTTON_RADIUS) }
    private val label = ui.label(ctx, text, 15, ui.text, bold = true)
    private val icon = ImageView(ctx)
    private val iconRes = iconRes

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        setPadding(ui.px(26), ui.px(13), ui.px(26), ui.px(13))
        background = bg
        addView(label)
        if (iconRes != 0) addView(icon, LayoutParams(ui.px(16), ui.px(16)).apply { marginStart = ui.px(10) })
        update(false)
    }

    fun setText(s: CharSequence) {
        label.text = s
    }

    private fun update(focused: Boolean) {
        val fill: Int
        val fg: Int
        if (primary) {
            fill = if (focused) ui.accent else Colors.withAlpha(ui.accent, 0.78f)
            fg = ui.onAccent
        } else {
            fill = if (focused) Color.WHITE else 0x1AFFFFFF
            fg = if (focused) 0xFF111111.toInt() else ui.text
        }
        bg.setColor(fill)
        bg.setStroke(if (focused && primary) ui.px(2) else 0, Color.WHITE)
        label.setTextColor(fg)
        if (iconRes != 0) icon.setImageDrawable(ui.icon(context, iconRes, fg))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        unclipParents(this)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        update(gainFocus)
        val s = if (gainFocus) 1.06f else 1f
        animate().scaleX(s).scaleY(s).setDuration(140).start()
    }
}

/** Corner radius of buttons and labels in the wizard and dialogs, in canvas units. */
const val BUTTON_RADIUS = 12f

/**
 * A focused button grows a little (and gets a border): its row and the column around it must not
 * cut its edges.
 */
fun unclipParents(v: View, levels: Int = 3) {
    var p = v.parent
    repeat(levels) {
        val g = p as? android.view.ViewGroup ?: return
        g.clipChildren = false
        g.clipToPadding = false
        p = g.parent
    }
}

/** Lays its children out in a row and wraps to the next line when they don't fit. */
class FlowRow(ctx: Context, private val hGap: Int, private val vGap: Int) : android.view.ViewGroup(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxW = MeasureSpec.getSize(widthMeasureSpec).takeIf { MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED } ?: Int.MAX_VALUE
        var x = 0
        var y = 0
        var lineH = 0
        var widest = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            c.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (x > 0 && x + c.measuredWidth > maxW) {
                x = 0
                y += lineH + vGap
                lineH = 0
            }
            x += c.measuredWidth + hGap
            widest = maxOf(widest, x - hGap)
            lineH = maxOf(lineH, c.measuredHeight)
        }
        setMeasuredDimension(if (maxW == Int.MAX_VALUE) widest else resolveSize(widest, widthMeasureSpec), y + lineH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxW = r - l
        var x = 0
        var y = 0
        var lineH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            if (x > 0 && x + c.measuredWidth > maxW) {
                x = 0
                y += lineH + vGap
                lineH = 0
            }
            c.layout(x, y, x + c.measuredWidth, y + c.measuredHeight)
            x += c.measuredWidth + hGap
            lineH = maxOf(lineH, c.measuredHeight)
        }
    }
}

/** A remote control key drawn as a key cap: "OK", "←", "☰"… */
fun keyCap(ctx: Context, ui: Ui, cap: String, hold: Boolean = false) = TextView(ctx).apply {
    text = cap
    ui.text(this, 12, ui.text, bold = true)
    gravity = Gravity.CENTER
    minWidth = ui.px(34)
    setPadding(ui.px(8), ui.px(6), ui.px(8), ui.px(6))
    background = ui.rounded(0x1FFFFFFF, ui.pxf(9f), ui.px(1).coerceAtLeast(1), if (hold) ui.accent else 0x33FFFFFF)
}

/** Uppercase section title ("APARIENCIA"). */
fun sectionTitle(ctx: Context, ui: Ui, s: CharSequence) = ui.label(ctx, s.toString().uppercase(), 11, ui.accent, bold = true).apply {
    letterSpacing = 0.1f
    setPadding(ui.px(16), ui.px(18), ui.px(16), ui.px(6))
}

/** Grey info box with an ⓘ icon. */
fun infoBox(ctx: Context, ui: Ui, s: CharSequence) = LinearLayout(ctx).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    background = ui.rounded(0x0FFFFFFF, ui.pxf(16f), ui.px(1).coerceAtLeast(1), 0x14FFFFFF)
    setPadding(ui.px(16), ui.px(12), ui.px(16), ui.px(12))
    addView(ImageView(ctx).apply { setImageDrawable(ui.icon(ctx, R.drawable.ic_info, ui.accent)) }, LinearLayout.LayoutParams(ui.px(16), ui.px(16)).apply { marginEnd = ui.px(12) })
    addView(ui.label(ctx, s, 12, ui.text2).apply { setLineSpacing(0f, 1.25f) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
}
