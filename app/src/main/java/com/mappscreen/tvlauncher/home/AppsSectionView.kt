package com.mappscreen.tvlauncher.home

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.AppCategory
import com.mappscreen.tvlauncher.apps.AppEntry
import com.mappscreen.tvlauncher.apps.AppLists
import com.mappscreen.tvlauncher.template.Display
import com.mappscreen.tvlauncher.template.Section
import kotlin.math.max
import kotlin.math.roundToInt

/** One "apps" section of a template: a row, a grid or a list. */
class AppsSectionView(
    ctx: Context,
    val spec: Section.Apps,
    private val skin: Skin,
    availableWidth: Int,
    private val callbacks: HomeCallbacks,
) : LinearLayout(ctx) {

    var apps: List<AppEntry> = emptyList()
        private set
    private val views = ArrayList<View>()
    private val tileW: Int
    private val tileH: Int
    private val spacing: Int
    private val container: LinearLayout
    private val rowScroll: TvHScroll?
    private val wheel: WheelLayout?
    private val empty: TextView

    val columns: Int get() = if (spec.display == Display.GRID) spec.columns else 1

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val u = skin.u
        val ts = spec.tile
        spacing = u.px(ts.spacing)
        if (spec.display == Display.GRID) {
            val cols = spec.columns
            tileW = max(u.px(32), (availableWidth - spacing * (cols - 1)) / cols)
            tileH = (tileW * ts.height.toFloat() / ts.width).roundToInt()
        } else {
            tileW = u.px(ts.width)
            tileH = u.px(ts.height)
        }

        if (spec.showTitle) {
            addView(TextView(ctx).apply {
                text = spec.title?.get() ?: defaultTitle(ctx, spec.source)
                skin.text(this, spec.titleSize, skin.style.secondaryTextColor, display = true)
                gravity = spec.align.gravity
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = u.px(10)
            })
        }

        container = LinearLayout(ctx).apply {
            clipChildren = false
            clipToPadding = false
        }
        when (spec.display) {
            Display.ROW -> {
                // Room around the row so the zoomed, glowing tile isn't clipped by the scroller.
                val padH = (tileW * (ts.focus.scale - 1f) / 2f + tileW * 0.2f).roundToInt() + u.px(4)
                val padV = (tileH * (ts.focus.scale - 1f) / 2f + tileH * 0.3f).roundToInt() + u.px(4)
                container.orientation = HORIZONTAL
                container.gravity = spec.align.gravity or Gravity.TOP
                rowScroll = TvHScroll(ctx, tileW / 2 + spacing).apply {
                    setPadding(padH, padV, padH, padV)
                    addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                addView(rowScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(-padH, -padV, -padH, -padV)
                })
            }
            Display.GRID, Display.LIST -> {
                rowScroll = null
                container.orientation = VERTICAL
                addView(container, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }
            Display.WHEEL -> rowScroll = null
        }
        wheel = if (spec.display == Display.WHEEL) {
            WheelLayout(ctx, tileW, tileH).also {
                addView(it, LayoutParams(LayoutParams.MATCH_PARENT, u.px(spec.height)))
            }
        } else {
            null
        }

        empty = TextView(ctx).apply {
            text = ctx.getString(R.string.section_empty)
            skin.text(this, 14, skin.style.secondaryTextColor)
            visibility = GONE
        }
        addView(empty)
    }

    fun setApps(list: List<AppEntry>) {
        apps = list
        views.clear()
        container.removeAllViews()
        visibility = if (list.isEmpty() && spec.hideIfEmpty) GONE else VISIBLE
        empty.visibility = if (list.isEmpty() && !spec.hideIfEmpty) VISIBLE else GONE
        val u = skin.u
        when (spec.display) {
            Display.ROW -> list.forEachIndexed { i, app ->
                container.addView(tile(app), LayoutParams(tileW, LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) marginStart = spacing
                })
            }
            Display.GRID -> list.chunked(spec.columns).forEachIndexed { r, chunk ->
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    clipChildren = false
                    clipToPadding = false
                    gravity = spec.align.gravity
                }
                chunk.forEachIndexed { i, app ->
                    row.addView(tile(app), LayoutParams(tileW, LayoutParams.WRAP_CONTENT).apply {
                        if (i > 0) marginStart = spacing
                    })
                }
                container.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (r > 0) topMargin = spacing
                })
            }
            Display.WHEEL -> wheel?.setTiles(list.map { tile(it) })
            Display.LIST -> list.forEach { app ->
                val v = AppListItemView(context, app, spec.tile, skin).also { bind(it) }
                container.addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = u.px(4)
                })
            }
        }
    }

    private fun tile(app: AppEntry): View = AppTileView(context, app, spec.tile, skin, tileW, tileH).also { bind(it) }

    private fun bind(v: View) {
        val av = v as AppView
        av.section = this
        v.setOnClickListener { callbacks.onAppClick(v, av.app) }
        v.setOnLongClickListener {
            callbacks.onAppLongClick(av)
            true
        }
        views += v
    }

    fun viewFor(key: String): View? = views.firstOrNull { (it as AppView).app.key == key }

    fun firstView(): View? = views.firstOrNull()

    fun scrollToStart() {
        rowScroll?.scrollTo(0, 0)
        wheel?.jumpTo(0)
    }

    /** Moves an app inside this section (move mode). Returns true if it moved. */
    fun move(key: String, dx: Int, dy: Int): Boolean {
        val i = apps.indexOfFirst { it.key == key }
        if (i < 0) return false
        val step = when (spec.display) {
            Display.GRID -> dx + dy * spec.columns
            Display.ROW -> if (dy != 0) 0 else dx
            Display.LIST, Display.WHEEL -> if (dx != 0) 0 else dy
        }
        if (step == 0) return false
        val j = (i + step).coerceIn(0, apps.size - 1)
        if (j == i) return false
        val l = apps.toMutableList()
        val item = l.removeAt(i)
        l.add(j, item)
        setApps(l)
        return true
    }

    val isFavorites: Boolean get() = spec.source.trim().equals(AppLists.FAVORITES, ignoreCase = true)

    companion object {
        fun defaultTitle(ctx: Context, source: String): String {
            val s = source.trim().lowercase()
            val res = when {
                s == "favorites" -> R.string.section_favorites
                s == "others" -> R.string.section_apps
                s.startsWith("category:") -> when (AppCategory.of(s.removePrefix("category:").substringBefore(',').trim())) {
                    AppCategory.GAMES -> R.string.section_games
                    AppCategory.VIDEO -> R.string.section_video
                    AppCategory.MUSIC -> R.string.section_music
                    AppCategory.PHOTOS -> R.string.section_photos
                    AppCategory.SOCIAL -> R.string.section_social
                    AppCategory.NEWS -> R.string.section_news
                    AppCategory.MAPS -> R.string.section_maps
                    AppCategory.PRODUCTIVITY -> R.string.section_productivity
                    else -> R.string.section_other
                }
                else -> R.string.section_all_apps
            }
            return ctx.getString(res)
        }
    }
}
