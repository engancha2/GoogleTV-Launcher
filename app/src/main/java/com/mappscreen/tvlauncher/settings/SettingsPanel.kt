package com.mappscreen.tvlauncher.settings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.mappscreen.tvlauncher.home.TvVScroll
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.ui.PillRow
import com.mappscreen.tvlauncher.ui.Ui
import com.mappscreen.tvlauncher.ui.sectionTitle
import com.mappscreen.tvlauncher.util.Units
import kotlin.math.roundToInt

/** What the settings panel needs from the home screen. */
interface SettingsHost {
    fun openSystemSettings()
    fun hasInputs(): Boolean
    fun showInputs()
    /** The panel closed: redraw the home screen if a setting changed. */
    fun onSettingsClosed()
}

/** A page of the panel. [build] adds its rows; it runs again whenever the page is shown or refreshed. */
class Page(val title: String?, val build: PageBuilder.() -> Unit)

class PageBuilder(val activity: Activity, val ui: Ui, val panel: SettingsPanel, private val col: LinearLayout) {
    internal val rows = ArrayList<PillRow>()

    fun section(title: String) {
        col.addView(sectionTitle(activity, ui, title))
    }

    fun row(
        icon: Int,
        title: CharSequence,
        subtitle: CharSequence? = null,
        value: CharSequence? = null,
        trailing: PillRow.Trailing = PillRow.Trailing.CHEVRON,
        onClick: ((PillRow) -> Unit)? = null,
    ): PillRow {
        val r = PillRow(activity, ui).set(icon, title, subtitle, value, trailing)
        r.setOnClickListener { onClick?.invoke(r) }
        add(r)
        return r
    }

    fun toggle(icon: Int, title: CharSequence, subtitle: CharSequence? = null, checked: Boolean, onChange: (Boolean) -> Unit): PillRow {
        val r = PillRow(activity, ui).set(icon, title, subtitle, null, PillRow.Trailing.TOGGLE)
        r.toggle.setChecked(checked, animate = false)
        r.setOnClickListener {
            val v = !r.toggle.checked
            r.toggle.setChecked(v)
            onChange(v)
        }
        add(r)
        return r
    }

    fun add(r: PillRow) {
        rows += r
        col.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(2) })
    }

    fun view(v: View, topMargin: Int = 0) {
        col.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { this.topMargin = ui.px(topMargin) })
    }

    fun text(s: CharSequence) {
        view(ui.label(activity, s, 12, ui.text2).apply {
            setLineSpacing(0f, 1.3f)
            setPadding(ui.px(16), ui.px(6), ui.px(16), ui.px(10))
        })
    }
}

/**
 * Settings as a panel on the right of the home screen: the home screen stays
 * visible (blurred behind the glass), sections of pill rows, and sub-pages that slide in.
 */
class SettingsPanel(
    private val activity: Activity,
    private val host: FrameLayout,
    private val backdropSource: () -> View?,
    val callbacks: SettingsHost,
) {
    private class Entry(val page: Page, var focus: Int = 0, var scrollY: Int = 0)

    private var overlay: FrameLayout? = null
    private lateinit var panel: FrameLayout
    private lateinit var glass: ImageView
    private lateinit var pages: FrameLayout
    private lateinit var ui: Ui
    private val stack = ArrayList<Entry>()
    private var current: View? = null
    private var currentRows: List<PillRow> = emptyList()
    private var currentScroll: TvVScroll? = null
    private var backdrop: Bitmap? = null

    val isOpen: Boolean get() = overlay != null

    fun open(page: Page) {
        if (isOpen) return
        val u = Units(activity)
        ui = Ui.of(activity.launcher.templates.active(), u)
        val margin = ui.px(22)
        val width = ui.px(420)

        val ov = FrameLayout(activity).apply {
            isClickable = true
            setBackgroundColor(0x8C000000.toInt())
            alpha = 0f
        }
        panel = FrameLayout(activity).apply {
            val r = ui.pxf(28f)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
            }
            clipToOutline = true
            elevation = ui.pxf(30f)
        }
        glass = ImageView(activity).apply { scaleType = ImageView.ScaleType.MATRIX }
        panel.addView(glass, FrameLayout.LayoutParams(MATCH, MATCH))
        // Tinted glass: the surface color with a hint of the accent, over the blurred home screen.
        panel.addView(View(activity).apply {
            background = ui.rounded(Ui.blend(ui.surface, ui.accent, 0.10f) and 0x00FFFFFF or (0xD6 shl 24), ui.pxf(28f), ui.px(1).coerceAtLeast(1), 0x24FFFFFF)
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        pages = FrameLayout(activity)
        panel.addView(pages, FrameLayout.LayoutParams(MATCH, MATCH))
        ov.addView(panel, FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).apply {
            setMargins(margin, margin, margin, margin)
        })
        host.addView(ov, FrameLayout.LayoutParams(MATCH, MATCH))
        overlay = ov
        blockHome(true)
        takeBackdrop(u.screenW - width - margin, margin)

        stack.clear()
        stack += Entry(page)
        show(stack.last(), direction = 0)
        ov.animate().alpha(1f).setDuration(180).start()
        panel.translationX = width * 0.25f
        panel.animate().translationX(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
    }

    fun close(animate: Boolean = true) {
        val ov = overlay ?: return
        overlay = null
        stack.clear()
        blockHome(false)
        val done = {
            host.removeView(ov)
            backdrop = null
            callbacks.onSettingsClosed()
        }
        if (!animate) {
            done()
            return
        }
        ov.animate().alpha(0f).setDuration(160).withEndAction(done).start()
        panel.animate().translationX(panel.width * 0.2f).setDuration(160).start()
    }

    /** Back: previous page, or close. */
    fun onBack(): Boolean {
        if (!isOpen) return false
        if (stack.size > 1) pop() else close()
        return true
    }

    fun push(page: Page) {
        saveState()
        stack += Entry(page)
        show(stack.last(), direction = 1)
    }

    private fun pop() {
        stack.removeAt(stack.size - 1)
        show(stack.last(), direction = -1)
    }

    /** Rebuilds the visible page (values may have changed), keeping the focused row. */
    fun refresh() {
        if (!isOpen || stack.isEmpty()) return
        saveState()
        show(stack.last(), direction = 0)
    }

    private fun saveState() {
        val e = stack.lastOrNull() ?: return
        val i = currentRows.indexOfFirst { it.isFocused }
        if (i >= 0) e.focus = i
        currentScroll?.let { e.scrollY = it.scrollY }
    }

    private fun show(e: Entry, direction: Int) {
        val old = current
        val view = build(e)
        pages.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        current = view
        val shift = panel.width.takeIf { it > 0 } ?: ui.px(420)
        if (direction != 0) {
            view.alpha = 0f
            view.translationX = shift * 0.35f * direction
            view.animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
        if (old != null) {
            if (direction == 0) {
                pages.removeView(old)
            } else {
                old.animate().alpha(0f).translationX(-shift * 0.2f * direction).setDuration(180)
                    .withEndAction { pages.removeView(old) }.start()
            }
        }
        view.post {
            currentScroll?.scrollTo(0, e.scrollY)
            (currentRows.getOrNull(e.focus) ?: currentRows.firstOrNull())?.requestFocus()
        }
    }

    private fun build(e: Entry): View {
        val outer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        e.page.title?.let { t ->
            outer.addView(ui.label(activity, t, 20, ui.text, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(ui.px(16), ui.px(22), ui.px(16), ui.px(6))
            }, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val scroll = TvVScroll(activity, ui.px(70)).apply { isFillViewport = false }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(ui.px(14), if (e.page.title == null) ui.px(14) else ui.px(4), ui.px(14), ui.px(20))
        }
        val b = PageBuilder(activity, ui, this, col)
        e.page.build(b)
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        outer.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        currentRows = b.rows
        currentScroll = scroll
        return outer
    }

    /** While the panel is open, focus must not wander to the home screen behind it. */
    private fun blockHome(block: Boolean) {
        backdropSource()?.let { (it as? ViewGroup)?.descendantFocusability = if (block) ViewGroup.FOCUS_BLOCK_DESCENDANTS else ViewGroup.FOCUS_AFTER_DESCENDANTS }
    }

    /** The home screen changed behind the panel (a template was applied): retake the glass. */
    fun homeRebuilt() {
        if (!isOpen) return
        blockHome(true)
        panel.post {
            val loc = IntArray(2)
            panel.getLocationInWindow(loc)
            takeBackdrop(loc[0], loc[1])
        }
    }

    /**
     * Frosted glass: a small copy of the home screen, scaled up behind the panel (the low
     * resolution already blurs it) and blurred for real on Android 12+.
     */
    private fun takeBackdrop(panelLeft: Int, panelTop: Int) {
        val src = backdropSource() ?: return
        if (src.width <= 0 || src.height <= 0) return
        val scale = 1f / 12f
        val bmp = try {
            Bitmap.createBitmap((src.width * scale).roundToInt().coerceAtLeast(1), (src.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it)
                c.scale(scale, scale)
                src.draw(c)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "No glass backdrop", e)
            return
        }
        backdrop = bmp
        glass.setImageBitmap(bmp)
        glass.imageMatrix = Matrix().apply {
            setScale(1f / scale, 1f / scale)
            postTranslate(-panelLeft.toFloat(), -panelTop.toFloat())
        }
        if (Build.VERSION.SDK_INT >= 31) {
            glass.setRenderEffect(RenderEffect.createBlurEffect(ui.pxf(18f), ui.pxf(18f), Shader.TileMode.CLAMP))
        }
    }

    private companion object {
        const val TAG = "SettingsPanel"
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}
