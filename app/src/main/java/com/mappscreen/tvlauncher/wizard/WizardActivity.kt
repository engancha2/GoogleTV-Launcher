package com.mappscreen.tvlauncher.wizard

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.home.Images
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.parental.ParentalActivity
import com.mappscreen.tvlauncher.setup.SetupChecks
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.templates.TemplateCard
import com.mappscreen.tvlauncher.templates.TemplatePreviewDrawable
import com.mappscreen.tvlauncher.ui.BUTTON_RADIUS
import com.mappscreen.tvlauncher.ui.FlowRow
import com.mappscreen.tvlauncher.ui.KitButton
import com.mappscreen.tvlauncher.ui.ToggleView
import com.mappscreen.tvlauncher.ui.Ui
import com.mappscreen.tvlauncher.ui.infoBox
import com.mappscreen.tvlauncher.ui.keyCap
import com.mappscreen.tvlauncher.util.Colors
import com.mappscreen.tvlauncher.util.Device
import com.mappscreen.tvlauncher.util.Units
import com.mappscreen.tvlauncher.widgets.WidgetKind
import com.mappscreen.tvlauncher.widgets.WidgetSetup
import kotlin.math.roundToInt

/**
 * Welcome wizard: one idea per screen, a progress bar, an illustration of what will happen and
 * always a way out ("Later", "Skip setup"). Steps that are already done can be skipped; coming
 * back from system settings with a step done moves on by itself. What is left stays in the
 * "Get ready" checklist of the settings panel.
 */
class WizardActivity : Activity() {
    private enum class Step { WELCOME, HOME, WATCHDOG, TCL, STYLE, WEATHER, PARENTAL, DONE }

    private lateinit var u: Units
    private lateinit var ui: Ui
    private lateinit var root: FrameLayout
    private lateinit var pills: LinearLayout
    private lateinit var body: FrameLayout
    private lateinit var skip: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var steps: List<Step> = emptyList()
    private var index = 0
    private var current: View? = null
    /** Left for system settings from this step: check it when we're back. */
    private var waitingFor: Step? = null
    private var stylePreview: ImageView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        u = Units(this)
        ui = Ui.of(launcher.templates.active(), u)
        steps = Step.entries.filter { applies(it) }

        root = FrameLayout(this)
        root.background = backdrop()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = FrameLayout(this)
        pills = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(pills, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        skip = ui.label(this, getString(R.string.wizard_skip), 13, ui.text2).apply {
            isFocusable = true
            isClickable = true
            setPadding(ui.px(14), ui.px(8), ui.px(14), ui.px(8))
            if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
            setOnFocusChangeListener { _, f ->
                background = if (f) ui.rounded(Color.WHITE, ui.pxf(BUTTON_RADIUS)) else null
                setTextColor(if (f) 0xFF111111.toInt() else ui.text2)
            }
            setOnClickListener { finishWizard() }
        }
        top.addView(skip, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = ui.px(40) })
        col.addView(top, LinearLayout.LayoutParams(MATCH, ui.px(64)))
        body = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        col.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        buildPills()
        show(0, 0)
    }

    override fun onResume() {
        super.onResume()
        val w = waitingFor ?: return
        waitingFor = null
        if (steps.getOrNull(index) == w && isDone(w)) handler.postDelayed({ next() }, 350)
        else rebuild()
    }

    // ---- steps -------------------------------------------------------------------------

    private fun applies(s: Step): Boolean = when (s) {
        Step.HOME -> SetupChecks.canChooseHome(this)
        Step.TCL -> SetupChecks.isTcl()
        else -> true
    }

    private fun isDone(s: Step): Boolean = when (s) {
        Step.HOME -> Device.isDefaultHome(this)
        Step.WATCHDOG -> Device.isRedirectRunning(this)
        Step.TCL -> launcher.prefs.tclAutostartChecked
        Step.WEATHER -> launcher.prefs.widgetSetting("weather.name") != null && WidgetKind.WEATHER.id in launcher.prefs.widgets
        Step.PARENTAL -> launcher.parental.store.hasDevices()
        else -> false
    }

    private fun next() {
        if (index < steps.size - 1) show(index + 1, 1) else finishWizard()
    }

    private fun previous() {
        if (index > 0) show(index - 1, -1) else finishWizard()
    }

    private fun rebuild() = show(index, 0)

    private fun finishWizard() {
        launcher.prefs.wizardDone = true
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun show(i: Int, direction: Int) {
        index = i
        updatePills()
        stylePreview = null
        val step = steps[i]
        val v = when (step) {
            Step.STYLE -> styleStep()
            else -> standardStep(step)
        }
        val old = current
        body.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        current = v
        if (direction != 0) {
            v.alpha = 0f
            v.translationX = ui.pxf(60f) * direction
            v.animate().alpha(1f).translationX(0f).setDuration(320).setInterpolator(DecelerateInterpolator(2f)).start()
        }
        if (old != null) {
            if (direction == 0) body.removeView(old)
            else old.animate().alpha(0f).translationX(-ui.pxf(40f) * direction).setDuration(200).withEndAction { body.removeView(old) }.start()
        }
        skip.visibility = if (step == Step.DONE) View.INVISIBLE else View.VISIBLE
    }

    // ---- layout of a step ----------------------------------------------------------------

    private class Content(
        val title: String,
        val body: String,
        val info: String? = null,
        val primary: String,
        val primaryIcon: Int = R.drawable.ic_arrow_forward,
        val onPrimary: () -> Unit,
        val secondary: String? = null,
        val onSecondary: (() -> Unit)? = null,
        val extra: String? = null,
        val onExtra: (() -> Unit)? = null,
        val art: View,
    )

    private fun standardStep(step: Step): View {
        val c = content(step)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.px(72), 0, ui.px(64), ui.px(48))
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        left.addView(title(c.title))
        if (step == Step.WELCOME) left.addView(promises(), wide(16))
        left.addView(ui.label(this, c.body, 16, ui.text2).apply { setLineSpacing(0f, 1.32f) }, wide(14))
        if (step == Step.DONE) left.addView(tips(), wide(18))
        c.info?.let { left.addView(infoBox(this, ui, it), wide(20)) }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val primary = KitButton(this, ui, c.primary, true, c.primaryIcon).apply { setOnClickListener { c.onPrimary() } }
        buttons.addView(primary)
        if (c.secondary != null) {
            buttons.addView(KitButton(this, ui, c.secondary, false).apply { setOnClickListener { c.onSecondary?.invoke() } }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.px(14) })
        }
        if (c.extra != null) {
            buttons.addView(KitButton(this, ui, c.extra, false).apply { setOnClickListener { c.onExtra?.invoke() } }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.px(14) })
        }
        // Right from the last button must not jump to "Skip setup" (that's reached going up).
        (buttons.getChildAt(buttons.childCount - 1)).let { last ->
            last.id = View.generateViewId()
            last.nextFocusRightId = last.id
        }
        left.addView(buttons, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.px(28) })
        row.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(c.art, LinearLayout.LayoutParams(ui.px(380), WRAP).apply { marginStart = ui.px(48) })
        // A focused button grows a little: nothing around it may cut its edges.
        noClip(row, left, buttons)
        primary.post { primary.requestFocus() }
        return row
    }

    private fun noClip(vararg groups: ViewGroup) = groups.forEach {
        it.clipChildren = false
        it.clipToPadding = false
    }

    private fun title(s: String) = ui.label(this, s, 36, ui.text, bold = true).apply {
        setLineSpacing(0f, 1.05f)
        letterSpacing = -0.01f
    }

    private fun content(step: Step): Content = when (step) {
        Step.WELCOME -> Content(
            getString(R.string.wizard_welcome_title, getString(R.string.app_name)),
            getString(R.string.wizard_welcome_body),
            primary = getString(R.string.wizard_start), onPrimary = { next() },
            art = templateFrame(launcher.templates.active(), ui.px(380)),
        )
        Step.HOME -> Content(
            getString(R.string.wizard_home_title),
            getString(R.string.wizard_home_body),
            info = getString(R.string.wizard_home_info),
            primary = getString(if (isDone(step)) R.string.wizard_continue else R.string.wizard_open_settings),
            onPrimary = {
                if (isDone(step)) next() else {
                    waitingFor = step
                    SetupChecks.chooseHome(this)
                }
            },
            secondary = if (isDone(step)) null else getString(R.string.wizard_later), onSecondary = { next() },
            art = mockSettings(R.drawable.ic_home, getString(R.string.check_home), getString(R.string.wizard_mock_android),
                listOf(getString(R.string.wizard_mock_stock_home) to false, getString(R.string.app_name) to true), toggle = false),
        )
        Step.WATCHDOG -> Content(
            getString(R.string.wizard_watchdog_title),
            getString(if (SetupChecks.canChooseHome(this)) R.string.wizard_watchdog_body_androidtv else R.string.wizard_watchdog_body),
            info = getString(R.string.wizard_watchdog_info),
            primary = getString(if (isDone(step)) R.string.wizard_continue else R.string.wizard_open_accessibility),
            onPrimary = {
                if (isDone(step)) next() else {
                    waitingFor = step
                    SetupChecks.openAccessibility(this)
                }
            },
            secondary = if (isDone(step)) null else getString(R.string.wizard_later), onSecondary = { next() },
            art = mockSettings(R.drawable.ic_accessibility, getString(R.string.wizard_mock_accessibility), getString(R.string.wizard_mock_services),
                listOf(getString(R.string.home_service_label) to true), toggle = true),
        )
        Step.TCL -> Content(
            getString(R.string.check_tcl),
            getString(R.string.wizard_tcl_body),
            primary = getString(R.string.tcl_open_guard), primaryIcon = R.drawable.ic_open_in_new,
            onPrimary = {
                launcher.prefs.tclAutostartChecked = true
                waitingFor = step
                val i = packageManager.getLeanbackLaunchIntentForPackage(SetupChecks.TCL_GUARD) ?: packageManager.getLaunchIntentForPackage(SetupChecks.TCL_GUARD)
                if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else SetupChecks.tclHelp(this) { next() }
            },
            secondary = getString(R.string.wizard_later), onSecondary = { next() },
            extra = getString(R.string.wizard_more_help), onExtra = { SetupChecks.tclHelp(this) { next() } },
            art = mockSettings(R.drawable.ic_power, "Safety Guard", "Auto Launch Permission",
                listOf(getString(R.string.app_name) to true), toggle = true),
        )
        Step.WEATHER -> Content(
            getString(R.string.wizard_weather_title),
            getString(R.string.wizard_weather_body),
            info = getString(R.string.wizard_optional),
            primary = getString(if (isDone(step)) R.string.wizard_continue else R.string.wizard_choose_city),
            onPrimary = {
                if (isDone(step)) next() else WidgetSetup.enable(this, WidgetKind.WEATHER) { handler.postDelayed({ next() }, 250) }
            },
            secondary = if (isDone(step)) null else getString(R.string.wizard_later), onSecondary = { next() },
            art = mockWeather(),
        )
        Step.PARENTAL -> Content(
            getString(R.string.wizard_parental_title),
            getString(R.string.wizard_parental_body),
            info = getString(R.string.wizard_optional),
            primary = getString(if (isDone(step)) R.string.wizard_continue else R.string.wizard_parental_setup),
            onPrimary = {
                if (isDone(step)) next() else {
                    waitingFor = step
                    startActivity(Intent(this, ParentalActivity::class.java))
                }
            },
            secondary = if (isDone(step)) null else getString(R.string.wizard_no_kids), onSecondary = { next() },
            art = mockPhone(),
        )
        Step.DONE -> Content(
            getString(R.string.wizard_done_title, getString(R.string.app_name)),
            getString(R.string.wizard_done_body),
            primary = getString(R.string.wizard_go_home), primaryIcon = R.drawable.ic_home,
            onPrimary = { finishWizard() },
            art = DoneArt(),
        )
        Step.STYLE -> error("STYLE has its own layout")
    }

    // ---- style step: pick a template, live ---------------------------------------------------

    private fun styleStep(): View {
        val tm = launcher.templates
        val templates = tm.listAll()
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.px(72), 0, ui.px(64), ui.px(30))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(title(getString(R.string.wizard_style_title)))
        left.addView(ui.label(this, getString(R.string.wizard_style_body), 16, ui.text2).apply { setLineSpacing(0f, 1.32f) }, wide(14))
        val cont = KitButton(this, ui, getString(R.string.wizard_continue), true, R.drawable.ic_arrow_forward).apply { setOnClickListener { next() } }
        left.addView(cont, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.px(24) })
        top.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        val frame = templateFrame(tm.active(), ui.px(330))
        top.addView(frame, LinearLayout.LayoutParams(ui.px(330), WRAP).apply { marginStart = ui.px(40) })
        outer.addView(top, LinearLayout.LayoutParams(MATCH, 0, 1f))
        noClip(outer, top, left)

        val cardW = ui.px(150)
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(ui.px(6), ui.px(16), ui.px(6), ui.px(8))
        }
        val skin = com.mappscreen.tvlauncher.home.Skin(tm.active(), u)
        var activeCard: View? = null
        templates.forEachIndexed { i, t ->
            val card = TemplateCard(this, skin, cardW).apply {
                setTexts(t.name.get(), if (t.id == tm.active().id) getString(R.string.templates_active) else "")
                setPreview(preview(t, cardW))
                setOnFocusChangeListener { _, f -> if (f) setFramePreview(t) }
                setOnClickListener {
                    tm.setActive(t.id)
                    // Restart the step so the new accent and fonts are used everywhere.
                    ui = Ui.of(tm.active(), u)
                    root.background = backdrop()
                    buildPills()
                    updatePills()
                    show(index, 0)
                }
            }
            if (t.id == tm.active().id) activeCard = card
            strip.addView(card, LinearLayout.LayoutParams(cardW, WRAP).apply { if (i > 0) marginStart = ui.px(20) })
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            addView(strip)
        }
        outer.addView(scroll, LinearLayout.LayoutParams(MATCH, WRAP))
        (activeCard ?: cont).let { v -> v.post { v.requestFocus() } }
        return outer
    }

    private fun setFramePreview(t: Template) {
        val iv = stylePreview ?: return
        iv.setImageDrawable(preview(t, ui.px(330)))
    }

    /** The template's preview image (or a drawn sketch while it loads). */
    private fun preview(t: Template, w: Int): Drawable {
        val sketch = TemplatePreviewDrawable(t)
        val path = t.preview ?: return sketch
        val h = (w * 9f / 16f).roundToInt()
        return try {
            Images.decode(t.files, path, w, h)?.let { BitmapDrawable(resources, it) } ?: sketch
        } catch (e: Exception) {
            sketch
        }
    }

    // ---- illustrations -----------------------------------------------------------------------

    /** A TV-shaped frame with the template's preview and a soft glow of its accent. */
    private fun templateFrame(t: Template, w: Int): View {
        val h = (w * 9f / 16f).roundToInt()
        val frame = FrameLayout(this).apply {
            setPadding(ui.px(8), ui.px(8), ui.px(8), ui.px(8))
            background = ui.rounded(0xFF0B0E12.toInt(), ui.pxf(22f), ui.px(1).coerceAtLeast(1), 0x2EFFFFFF)
            elevation = ui.pxf(18f)
            outlineAmbientShadowColorCompat(ui.accent)
        }
        val iv = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(preview(t, w))
            clipToOutline = true
            outlineProvider = roundOutline(ui.pxf(14f))
        }
        frame.addView(iv, FrameLayout.LayoutParams(MATCH, h - ui.px(16)))
        stylePreview = iv
        return frame
    }

    private fun View.outlineAmbientShadowColorCompat(c: Int) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = c
            outlineSpotShadowColor = c
        }
    }

    private fun roundOutline(r: Float) = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
    }

    /** A sketch of a system settings screen: header and rows, one highlighted (with a switch). */
    private fun mockSettings(icon: Int, title: String, subtitle: String, rows: List<Pair<String, Boolean>>, toggle: Boolean): View {
        val card = mockCard()
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(ImageView(this).apply {
            setImageDrawable(ui.icon(this@WizardActivity, icon, ui.accent))
            val p = ui.px(8)
            setPadding(p, p, p, p)
            background = ui.rounded(0x1AFFFFFF, ui.pxf(12f))
        }, LinearLayout.LayoutParams(ui.px(38), ui.px(38)).apply { marginEnd = ui.px(14) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(ui.label(this, title, 15, ui.text, bold = true).apply { maxLines = 1 }, wideFill(0))
        texts.addView(ui.label(this, subtitle, 11, ui.text3).apply { maxLines = 1 }, wideFill(3))
        head.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(head)
        card.addView(View(this).apply { background = ui.rounded(0x26FFFFFF, ui.pxf(4f)) }, LinearLayout.LayoutParams(ui.px(120), ui.px(6)).apply { topMargin = ui.px(18) })
        for ((label, on) in rows) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ui.px(14), ui.px(11), ui.px(14), ui.px(11))
                background = if (on) ui.rounded(Colors.withAlpha(ui.accent, 0.22f), ui.pxf(30f), ui.px(1).coerceAtLeast(1), Colors.withAlpha(ui.accent, 0.6f)) else null
            }
            if (on) r.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher) }, LinearLayout.LayoutParams(ui.px(20), ui.px(20)).apply { marginEnd = ui.px(10) })
            r.addView(ui.label(this, label, 13, if (on) ui.text else ui.text2, bold = on), LinearLayout.LayoutParams(0, WRAP, 1f))
            if (on && toggle) r.addView(ToggleView(this, ui).also { t -> loopToggle(t) })
            if (on && !toggle) r.addView(ImageView(this).apply { setImageDrawable(ui.icon(this@WizardActivity, R.drawable.ic_check, ui.accent)) }, LinearLayout.LayoutParams(ui.px(18), ui.px(18)))
            card.addView(r, wideFill(10))
        }
        return card
    }

    private fun mockCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ui.rounded(0xE60F141A.toInt(), ui.pxf(26f), ui.px(1).coerceAtLeast(1), 0x1FFFFFFF)
        setPadding(ui.px(22), ui.px(22), ui.px(22), ui.px(22))
        elevation = ui.pxf(14f)
    }

    /** The switch turns on by itself every few seconds, to show what to do. */
    private fun loopToggle(t: ToggleView) {
        val r = object : Runnable {
            override fun run() {
                if (!t.isAttachedToWindow) return
                t.setChecked(!t.checked)
                handler.postDelayed(this, if (t.checked) 2200 else 700)
            }
        }
        handler.postDelayed(r, 900)
    }

    private fun mockWeather(): View {
        val card = mockCard()
        val city = launcher.prefs.widgetSetting("weather.name") ?: getString(R.string.wizard_mock_city)
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(ui.label(this, city, 15, ui.text2, bold = true))
        texts.addView(ui.label(this, "21°", 46, ui.text, bold = true), wide(2))
        top.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(ImageView(this).apply { setImageDrawable(ui.icon(this@WizardActivity, R.drawable.ic_cloud, ui.accent)) }, LinearLayout.LayoutParams(ui.px(64), ui.px(64)))
        card.addView(top)
        val days = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ui.rounded(0x0FFFFFFF, ui.pxf(16f))
            setPadding(ui.px(10), ui.px(12), ui.px(10), ui.px(12))
        }
        for ((d, temp) in listOf(getString(R.string.wizard_mock_day1) to "19°", getString(R.string.wizard_mock_day2) to "22°", getString(R.string.wizard_mock_day3) to "18°")) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            c.addView(ui.label(this, d, 11, ui.text3))
            c.addView(ImageView(this).apply { setImageDrawable(ui.icon(this@WizardActivity, R.drawable.ic_cloud, ui.text2)) }, LinearLayout.LayoutParams(ui.px(18), ui.px(18)).apply { topMargin = ui.px(6) })
            c.addView(ui.label(this, temp, 13, ui.text, bold = true), wide(6))
            days.addView(c, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        card.addView(days, wideFill(18))
        return card
    }

    /** A phone with the parental control panel: what a parent will see. */
    private fun mockPhone(): View {
        val wrap = FrameLayout(this)
        val phone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rounded(0xFF0B0E12.toInt(), ui.pxf(28f), ui.px(3), 0x40FFFFFF)
            setPadding(ui.px(14), ui.px(18), ui.px(14), ui.px(18))
            elevation = ui.pxf(16f)
        }
        phone.addView(View(this).apply { background = ui.rounded(0x40FFFFFF, ui.pxf(4f)) }, LinearLayout.LayoutParams(ui.px(46), ui.px(5)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        phone.addView(ui.label(this, getString(R.string.parental_title), 13, ui.text, bold = true), wide(14))
        fun line(icon: Int, title: String, value: String, color: Int) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = ui.rounded(0x12FFFFFF, ui.pxf(14f))
                setPadding(ui.px(10), ui.px(9), ui.px(10), ui.px(9))
            }
            r.addView(ImageView(this).apply { setImageDrawable(ui.icon(this@WizardActivity, icon, color)) }, LinearLayout.LayoutParams(ui.px(16), ui.px(16)).apply { marginEnd = ui.px(8) })
            r.addView(ui.label(this, title, 11, ui.text, bold = true), LinearLayout.LayoutParams(0, WRAP, 1f))
            r.addView(ui.label(this, value, 10, color, bold = true))
            phone.addView(r, wideFill(8))
        }
        line(R.drawable.ic_hourglass, "YouTube", getString(R.string.wizard_mock_limit), ui.warning)
        line(R.drawable.ic_lock, "TikTok", getString(R.string.wizard_mock_blocked), 0xFFFF6B6B.toInt())
        line(R.drawable.ic_check, getString(R.string.wizard_mock_schedule), "17:00–21:00", ui.success)
        phone.addView(ui.label(this, getString(R.string.wizard_mock_lock_all), 11, ui.onAccent, bold = true).apply {
            gravity = Gravity.CENTER
            background = ui.rounded(ui.accent, ui.pxf(20f))
            setPadding(0, ui.px(9), 0, ui.px(9))
        }, wideFill(12))
        wrap.addView(phone, FrameLayout.LayoutParams(ui.px(210), WRAP, Gravity.CENTER))
        return wrap
    }

    /** What TV Launcher promises, right under the welcome title: no ads, no tracking, parental control. */
    private fun promises(): View {
        // Wraps to a second line when the three don't fit (long translations).
        val row = FlowRow(this, ui.px(10), ui.px(8))
        fun pill(icon: Int, text: Int) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ui.rounded(Colors.withAlpha(ui.accent, 0.14f), ui.pxf(BUTTON_RADIUS - 2f), ui.px(1).coerceAtLeast(1), Colors.withAlpha(ui.accent, 0.45f))
            setPadding(ui.px(12), ui.px(7), ui.px(14), ui.px(7))
            addView(ImageView(context).apply { setImageDrawable(ui.icon(context, icon, ui.accent)) }, LinearLayout.LayoutParams(ui.px(15), ui.px(15)).apply { marginEnd = ui.px(7) })
            addView(ui.label(context, getString(text), 13, ui.text, bold = true).apply { maxLines = 1 })
        }
        row.addView(pill(R.drawable.ic_check, R.string.wizard_promise_no_ads))
        row.addView(pill(R.drawable.ic_check, R.string.wizard_promise_no_tracking))
        row.addView(pill(R.drawable.ic_shield, R.string.wizard_promise_parental))
        return row
    }

    /** Remote gestures on the last screen. */
    private fun tips(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun tip(cap: String, hold: Boolean, text: Int) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            r.addView(keyCap(this, ui, cap, hold), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = ui.px(14) })
            r.addView(ui.label(this, getString(text), 15, ui.text))
            col.addView(r, wide(10))
        }
        tip("OK", true, R.string.wizard_tip_hold_ok)
        tip("←", false, R.string.wizard_tip_back)
        tip("☰", false, R.string.wizard_tip_menu)
        return col
    }

    /** Concentric rings breathing around a check mark. */
    private inner class DoneArt : FrameLayout(this@WizardActivity) {
        init {
            val size = ui.px(240)
            for (i in 3 downTo 1) {
                val ring = View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0)
                        setStroke(ui.px(1).coerceAtLeast(1), Colors.withAlpha(ui.accent, 0.18f * i))
                    }
                }
                val s = size * (0.45f + 0.18f * i)
                addView(ring, LayoutParams(s.roundToInt(), s.roundToInt(), Gravity.CENTER))
                ValueAnimator.ofFloat(1f, 1.06f).apply {
                    duration = 1600L + i * 200
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    startDelay = i * 180L
                    addUpdateListener { ring.scaleX = it.animatedValue as Float; ring.scaleY = it.animatedValue as Float }
                    start()
                }
            }
            val check = ImageView(context).apply {
                setImageDrawable(ui.icon(context, R.drawable.ic_check, ui.onAccent))
                val p = ui.px(26)
                setPadding(p, p, p, p)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    colors = intArrayOf(ui.accent, Ui.blend(ui.accent, Color.WHITE, 0.35f))
                    gradientType = GradientDrawable.LINEAR_GRADIENT
                }
                elevation = ui.pxf(20f)
            }
            addView(check, LayoutParams(ui.px(104), ui.px(104), Gravity.CENTER))
            // Room for the rings while they breathe (scaled up to 106 %).
            minimumHeight = (size * 1.12f).roundToInt()
            clipChildren = false
        }
    }

    // ---- chrome ------------------------------------------------------------------------------

    private fun buildPills() {
        pills.removeAllViews()
        repeat(steps.size) {
            pills.addView(View(this).apply { background = GradientDrawable().apply { cornerRadius = ui.pxf(4f) } }, LinearLayout.LayoutParams(ui.px(18), ui.px(5)).apply { marginStart = ui.px(4); marginEnd = ui.px(4) })
        }
    }

    private fun updatePills() {
        for (i in 0 until pills.childCount) {
            val v = pills.getChildAt(i)
            val lp = v.layoutParams as LinearLayout.LayoutParams
            val target = if (i == index) ui.px(34) else ui.px(18)
            (v.background as GradientDrawable).setColor(
                when {
                    i == index -> ui.accent
                    i < index -> Colors.withAlpha(ui.accent, 0.55f)
                    else -> 0x2EFFFFFF
                },
            )
            if (lp.width != target) {
                ValueAnimator.ofInt(lp.width, target).apply {
                    duration = 260
                    addUpdateListener {
                        lp.width = it.animatedValue as Int
                        v.layoutParams = lp
                    }
                    start()
                }
            }
        }
    }

    /** Almost black, with a soft light of the accent color from the top. */
    private fun backdrop(): Drawable {
        val base = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF10141A.toInt(), 0xFF07090C.toInt()))
        val glow = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            colors = intArrayOf(Colors.withAlpha(ui.accent, 0.20f), 0x00000000)
            gradientRadius = u.screenW * 0.55f
            setGradientCenter(0.5f, 0f)
        }
        return LayerDrawable(arrayOf(base, glow))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) previous()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun wide(top: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.px(top) }

    private fun wideFill(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ui.px(top) }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
