package com.mappscreen.tvlauncher.widgets

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.home.BackgroundView
import com.mappscreen.tvlauncher.home.Skin
import com.mappscreen.tvlauncher.home.TvVScroll
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.util.Dialogs
import com.mappscreen.tvlauncher.util.Units
import kotlin.math.roundToInt

/** Turn widgets on and off, set them up and order them. Every row shows the live widget. */
class WidgetsActivity : Activity() {
    private lateinit var u: Units
    private lateinit var skin: Skin
    private lateinit var list: LinearLayout
    private var focusKind: WidgetKind? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = launcher.templates.active()
        u = Units(this)
        skin = Skin(active, u)
        val root = FrameLayout(this)
        root.addView(BackgroundView(this, active), FrameLayout.LayoutParams(MATCH, MATCH))
        val scroll = TvVScroll(this, (u.screenH * 0.15f).roundToInt())
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(u.px(48), u.px(27), u.px(48), u.px(27))
        }
        col.addView(TextView(this).apply {
            text = getString(R.string.widgets_title)
            skin.text(this, 30, display = true)
        })
        col.addView(TextView(this).apply {
            text = getString(R.string.widgets_intro)
            skin.text(this, 14, skin.style.secondaryTextColor)
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(8) })
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        col.addView(list, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.px(20) })
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        build()
    }

    private fun build() {
        list.removeAllViews()
        val prefs = launcher.prefs
        val enabled = prefs.widgets
        var focusTarget: View? = null
        // Turned-on widgets first, in their order on the home screen; then the rest.
        val kinds = enabled.mapNotNull { WidgetKind.of(it) } + WidgetKind.entries.filter { it.id !in enabled }
        for (kind in kinds) {
            val on = kind.id in enabled
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                clipChildren = false
                clipToPadding = false
            }
            val card = WidgetFactory.create(kind, this, skin, prefs)
            card.setOnClickListener { options(kind) }
            card.setOnLongClickListener {
                options(kind)
                true
            }
            row.addView(card, LinearLayout.LayoutParams(card.cardW, card.cardH))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply {
                text = getString(kind.title)
                skin.text(this, 18, display = true)
            })
            texts.addView(TextView(this).apply {
                text = getString(kind.description)
                skin.text(this, 13, skin.style.secondaryTextColor)
                maxLines = 2
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(4) })
            texts.addView(TextView(this).apply {
                text = getString(if (on) R.string.widgets_on else R.string.widgets_off)
                skin.text(this, 13, if (on) skin.style.accentColor else skin.style.secondaryTextColor)
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = u.px(6) })
            row.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = u.px(28) })
            list.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = u.px(20) })
            if (kind == focusKind) focusTarget = card
        }
        (focusTarget ?: list.getChildAt(0)?.let { (it as ViewGroup).getChildAt(0) })?.let { v -> v.post { v.requestFocus() } }
    }

    private fun options(kind: WidgetKind) {
        focusKind = kind
        val prefs = launcher.prefs
        val enabled = prefs.widgets
        if (kind.id !in enabled) {
            WidgetSetup.enable(this, kind) { build() }
            return
        }
        val i = enabled.indexOf(kind.id)
        val items = buildList<Pair<String, () -> Unit>> {
            if (kind.configurable) add(getString(R.string.widgets_configure) to { WidgetSetup.configure(this@WidgetsActivity, kind) { build() } })
            if (i > 0) add(getString(R.string.widgets_move_left) to { WidgetSetup.move(this@WidgetsActivity, kind, -1); build() })
            if (i < enabled.size - 1) add(getString(R.string.widgets_move_right) to { WidgetSetup.move(this@WidgetsActivity, kind, 1); build() })
            add(getString(R.string.widgets_turn_off) to { WidgetSetup.disable(this@WidgetsActivity, kind); build() })
        }
        Dialogs.list(this, getString(kind.title), items)
    }

    override fun onResume() {
        super.onResume()
        for (i in 0 until list.childCount) (((list.getChildAt(i) as? ViewGroup)?.getChildAt(0)) as? WidgetCard)?.refresh()
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
