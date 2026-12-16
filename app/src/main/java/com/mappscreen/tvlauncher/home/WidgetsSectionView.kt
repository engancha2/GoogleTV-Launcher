package com.mappscreen.tvlauncher.home

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.widgets.WidgetCard
import com.mappscreen.tvlauncher.widgets.WidgetFactory
import com.mappscreen.tvlauncher.widgets.WidgetKind
import kotlin.math.roundToInt

/** A scrolling row with the widgets the user turned on. Hidden when there are none. */
class WidgetsSectionView(
    ctx: Context,
    spec: Section.Widgets,
    skin: Skin,
    prefs: LauncherPrefs,
    callbacks: HomeCallbacks,
) : LinearLayout(ctx) {
    val cards = ArrayList<WidgetCard>()

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val u = skin.u
        val kinds = prefs.widgets.mapNotNull { WidgetKind.of(it) }
        visibility = if (kinds.isEmpty()) GONE else VISIBLE
        if (spec.showTitle) {
            addView(TextView(ctx).apply {
                text = spec.title?.get() ?: ctx.getString(R.string.widgets_title)
                skin.text(this, spec.titleSize, skin.style.secondaryTextColor, display = true)
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = u.px(10) })
        }
        val row = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.TOP
            clipChildren = false
            clipToPadding = false
        }
        val gap = u.px(skin.style.tile.spacing.coerceIn(12, 30))
        kinds.forEachIndexed { i, kind ->
            val card = WidgetFactory.create(kind, ctx, skin, prefs)
            card.setOnClickListener { callbacks.onWidgetClick(card) }
            card.setOnLongClickListener {
                callbacks.onWidgetLongClick(card)
                true
            }
            row.addView(card, LayoutParams(card.cardW, card.cardH).apply { if (i > 0) marginStart = gap })
            cards += card
        }
        // Room so the zoomed card and its border aren't clipped by the scroller.
        val pad = (u.px(WidgetCard.HEIGHT) * 0.12f).roundToInt()
        val scroll = TvHScroll(ctx, u.px(200)).apply {
            setPadding(pad, pad, pad, pad)
            addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { setMargins(-pad, -pad, -pad, -pad) })
    }

    fun refresh() = cards.forEach { it.refresh() }
}
