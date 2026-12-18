package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.apps.AppLists
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.template.Insets
import com.mappscreen.tvlauncher.template.Layout
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.util.Units

class RenderedHome(
    val root: View,
    val background: BackgroundView,
    /** Art of the focused content card, over the template background. */
    val backdrop: ContentBackdropView,
    val heroes: List<HeroView>,
    val sections: List<AppsSectionView>,
    val scrollers: List<TvVScroll>,
    val widgets: List<WidgetsSectionView>,
) {
    fun firstAppView(): View? = sections.firstNotNullOfOrNull { s -> if (s.visibility == View.VISIBLE) s.firstView() else null }
}

/** Turns a template into the home screen's view tree. */
class HomeRenderer(
    private val ctx: Context,
    private val template: Template,
    private val u: Units,
    private val callbacks: HomeCallbacks,
) {
    private val skin = Skin(template, u)
    private val heroes = ArrayList<HeroView>()
    private val sections = ArrayList<AppsSectionView>()
    private val scrollers = ArrayList<TvVScroll>()
    private val widgets = ArrayList<WidgetsSectionView>()

    fun build(apps: List<AppEntry>, prefs: LauncherPrefs): RenderedHome {
        val layout = template.layout
        val mainSections = AutoSections.main(layout)
        val root = FrameLayout(ctx)
        val bg = BackgroundView(ctx, template)
        root.addView(bg, FrameLayout.LayoutParams(MATCH, MATCH))
        val backdrop = ContentBackdropView(ctx)
        root.addView(backdrop, FrameLayout.LayoutParams(MATCH, MATCH))

        val sidebar = layout.sidebar
        if (sidebar == null) {
            val width = u.screenW - u.px(layout.padding.left) - u.px(layout.padding.right)
            // A hero showing the content rows is entered from the apps, usually below it.
            root.addView(scrollColumn(mainSections, layout.padding, width, apps, prefs, ARROW_UP), FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            val sbWidth = u.px(sidebar.width)
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            val side = scrollColumn(
                sidebar.sections, sidebar.padding,
                sbWidth - u.px(sidebar.padding.left) - u.px(sidebar.padding.right), apps, prefs,
                if (sidebar.end) ARROW_RIGHT else ARROW_LEFT,
            ).apply { setBackgroundColor(sidebar.background) }
            val mainWidth = u.screenW - sbWidth - u.px(layout.padding.left) - u.px(layout.padding.right)
            val main = scrollColumn(mainSections, layout.padding, mainWidth, apps, prefs, if (sidebar.end) ARROW_LEFT else ARROW_RIGHT)
            if (sidebar.end) {
                row.addView(main, LinearLayout.LayoutParams(0, MATCH, 1f))
                row.addView(side, LinearLayout.LayoutParams(sbWidth, MATCH))
            } else {
                row.addView(side, LinearLayout.LayoutParams(sbWidth, MATCH))
                row.addView(main, LinearLayout.LayoutParams(0, MATCH, 1f))
            }
            root.addView(row, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        return RenderedHome(root, bg, backdrop, heroes, sections, scrollers, widgets)
    }

    /** [arrow]: the key that enters this column from the other one (hint of a hero showing the content rows). */
    private fun scrollColumn(
        list: List<Section>,
        padding: Insets,
        width: Int,
        apps: List<AppEntry>,
        prefs: LauncherPrefs,
        arrow: String,
    ): TvVScroll {
        val scroll = TvVScroll(ctx, (u.screenH * 0.08f).toInt())
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(u.px(padding.left), u.px(padding.top), u.px(padding.right), u.px(padding.bottom))
        }
        val gap = u.px(template.layout.spacing)
        var first = true
        for (s in list) {
            val bleed = s is Section.Hero && s.bleed
            val padL = u.px(padding.left)
            val padR = u.px(padding.right)
            val padT = u.px(padding.top)
            val v = if (s is Section.Hero) {
                // A bleeding hero covers the column padding; its content keeps it.
                val edge = if (bleed) Rect(padL, if (first) padT else 0, padR, 0) else null
                val screen = if (s.art && (s.content || s.widgets)) {
                    HeroScreenView(ctx, skin, callbacks, prefs, arrow, s.align, s.content, s.widgets)
                        .also { sc -> sc.widgets?.let { widgets += it } }
                } else {
                    null
                }
                HeroView(ctx, s, skin, if (bleed) width + padL + padR else width, edge, screen).also { heroes += it }
            } else {
                sectionView(s, width, apps, prefs) ?: continue
            }
            // A plain View with WRAP_CONTENT would grab all the remaining height: give spacers an exact one.
            val lp = LinearLayout.LayoutParams(MATCH, if (s is Section.Spacer) u.px(s.height) else WRAP)
            if (!first && s !is Section.Spacer) lp.topMargin = gap
            if (bleed) {
                lp.leftMargin = -padL
                lp.rightMargin = -padR
                if (first) lp.topMargin = -padT
            }
            if (s is Section.Buttons || s is Section.Clock || s is Section.Text) lp.gravity = alignOf(s)
            col.addView(v, lp)
            first = false
        }
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        scrollers += scroll
        return scroll
    }

    private fun alignOf(s: Section): Int = when (s) {
        is Section.Buttons -> s.align.gravity
        is Section.Clock -> s.align.gravity
        is Section.Text -> s.align.gravity
        else -> 0
    }

    private fun sectionView(s: Section, width: Int, apps: List<AppEntry>, prefs: LauncherPrefs): View? = when (s) {
        is Section.Header -> HeaderView(ctx, s, skin, callbacks)
        is Section.Clock -> ClockSectionView(ctx, s, skin)
        is Section.Hero -> null // built in scrollColumn, which knows the padding it may bleed into
        is Section.Buttons -> ButtonsBar(ctx, s.buttons, s.align, s.vertical, skin, callbacks)
        is Section.Spacer -> View(ctx)
        is Section.Text -> TextSectionView(ctx, s, skin)
        is Section.Widgets -> WidgetsSectionView(ctx, s, skin, prefs, callbacks).also { widgets += it }
        is Section.Content -> ContentSectionView(ctx, s, skin, callbacks)
        is Section.Apps -> {
            val list = AppLists.resolve(s.source, apps, prefs).let { if (s.max > 0) it.take(s.max) else it }
            AppsSectionView(ctx, s, skin, width, callbacks).also {
                it.setApps(list)
                sections += it
            }
        }
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val ARROW_LEFT = "◀"
        const val ARROW_RIGHT = "▶"
        const val ARROW_UP = "▲"
    }
}

/** Sections the launcher adds to the main column of templates that don't place them. */
internal object AutoSections {
    fun main(layout: Layout): List<Section> {
        val side = layout.sidebar?.sections.orEmpty()
        return withContent(withWidgets(layout.sections, side), side)
    }

    /**
     * Content rows go right after the first apps section, unless the template places them: with
     * a `content` section or a hero that shows them inside its art.
     */
    private fun withContent(main: List<Section>, side: List<Section>): List<Section> {
        if ((main + side).any { it is Section.Content || (it is Section.Hero && it.content) }) return main
        return insertAfterFirstApps(main, Section.Content(15))
    }

    /**
     * Widgets go after the first apps section (or at the end), unless the template places them:
     * with a `widgets` section or a hero that shows them inside its art.
     */
    private fun withWidgets(main: List<Section>, side: List<Section>): List<Section> {
        if ((main + side).any { it is Section.Widgets || (it is Section.Hero && it.widgets) }) return main
        return insertAfterFirstApps(main, Section.Widgets(null, false, 16))
    }

    private fun insertAfterFirstApps(main: List<Section>, auto: Section): List<Section> {
        val i = main.indexOfFirst { it is Section.Apps }
        return if (i < 0) main + auto else main.subList(0, i + 1) + auto + main.subList(i + 1, main.size)
    }
}
