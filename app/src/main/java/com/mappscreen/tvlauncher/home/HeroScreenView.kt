package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.FocusFinder
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mappscreen.tvlauncher.R
import com.mappscreen.tvlauncher.apps.LauncherPrefs
import com.mappscreen.tvlauncher.media.ContentRow
import com.mappscreen.tvlauncher.template.Align
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.util.Colors
import com.mappscreen.tvlauncher.widgets.WidgetCard
import kotlin.math.max

/**
 * The content rows ([Section.Hero.content]) and the widgets ([Section.Hero.widgets]) inside a
 * hero's art, as if on a screen: for layouts drawn to fit their background, where one more
 * section would push everything out of place.
 *
 * The art stays while the focus is elsewhere, with a strip at its bottom that says what is in
 * there and which arrow ([arrow]) opens it. When the arrows land on the screen, the rows and
 * widgets cover the art and scroll inside it a row at a time, over the focused card's art; they
 * close when the focus leaves.
 */
class HeroScreenView(
    ctx: Context,
    skin: Skin,
    callbacks: HomeCallbacks,
    prefs: LauncherPrefs,
    private val arrow: String,
    align: Align,
    showRows: Boolean,
    showWidgets: Boolean,
) : FrameLayout(ctx) {
    /** Title of the focused card (for the hero's name), or null when the focus leaves the screen. */
    var onFocusTitle: (CharSequence?) -> Unit = {}

    private val pane = FrameLayout(ctx)
    private val backdrop = ContentBackdropView(ctx)
    private val scroll = RowScroll(ctx) { y -> rowTop(y) }
    private val list = LinearLayout(ctx)
    private val hint = TextView(ctx)
    private val accent = skin.style.accentColor
    private var rowsTitle: String? = null
    private var showing = false
    /** A directional focus search has just listed this screen (see [requestFocus]). */
    private var offered = false
    private val clearOffer = Runnable { offered = false }
    private var lastWidget: WidgetCard? = null
    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, now -> onFocusMoved(now) }

    private val content: ContentSectionView?
    /** The widgets the user turned on, or null if the template keeps them elsewhere. */
    val widgets: WidgetsSectionView?

    private val hasItems: Boolean
        get() = rowsTitle != null || widgets?.cards?.isNotEmpty() == true

    init {
        val u = skin.u
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        // The screen goes dark behind the rows: the template's background color, very dim.
        val dark = Colors.darken(skin.style.background.colors.firstOrNull() ?: Color.BLACK, 0.35f)
        pane.setBackgroundColor(dark or 0xFF000000.toInt())
        pane.alpha = 0f
        pane.addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        scroll.setPadding(u.px(14), u.px(10), u.px(14), u.px(10))
        pane.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(pane, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        skin.text(hint, 13, display = true)
        hint.maxLines = 1
        hint.ellipsize = TextUtils.TruncateAt.END
        hint.gravity = align.gravity or Gravity.CENTER_VERTICAL
        hint.setBackgroundColor(0xB3000000.toInt())
        hint.setPadding(u.px(12), u.px(5), u.px(12), u.px(5))
        hint.visibility = GONE
        addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        list.orientation = LinearLayout.VERTICAL
        list.clipChildren = false
        list.clipToPadding = false
        scroll.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        content = if (showRows) {
            ContentSectionView(ctx, Section.Content(15), skin, callbacks, inScreen = true) { r -> onRows(r) }.also {
                list.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        } else {
            null
        }
        this.widgets = if (showWidgets) {
            WidgetsSectionView(ctx, Section.Widgets(null, true, 15), skin, prefs, callbacks).also {
                list.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    // After the rows, as far apart as two rows.
                    if (showRows) topMargin = u.px(18)
                })
            }
        } else {
            null
        }
        updateHint()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusListener)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusListener)
        removeCallbacks(clearOffer)
        super.onDetachedFromWindow()
    }

    private fun onRows(rows: List<ContentRow>) {
        rowsTitle = rows.firstOrNull()?.let { "${it.title}  ·  ${it.source.label}" }
        // Called from the content section's constructor too, before the widgets exist.
        if (content != null) updateHint()
        if (!showing) return
        if (!hasItems) {
            hide()
        } else {
            // The focused card may be gone with the old rows: then the focus is elsewhere now.
            post { if (showing && !hasFocus()) hide() }
        }
    }

    /** The strip announces the first row, or the widgets when there are no rows. */
    private fun updateHint() {
        val what = rowsTitle ?: if (widgets?.cards?.isNotEmpty() == true) context.getString(R.string.widgets_title) else null
        hint.visibility = if (what != null) VISIBLE else GONE
        if (what != null) {
            hint.text = SpannableString("$arrow  $what").apply {
                setSpan(ForegroundColorSpan(accent), 0, arrow.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /** While closed, the whole screen is one focus target for the arrows (the cards are not). */
    override fun addFocusables(views: ArrayList<View>?, direction: Int, focusableMode: Int) {
        if (showing) return super.addFocusables(views, direction, focusableMode)
        if (!hasItems || views == null) return
        views += this
        offered = true
        removeCallbacks(clearOffer)
        post(clearOffer)
    }

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (showing) return super.requestFocus(direction, previouslyFocusedRect)
        // Only an arrow key opens the screen (its search found it just now), not focus handed
        // down the tree, like the first focus Android gives when the home screen appears.
        if (!offered || !hasItems) return false
        offered = false
        val target = focusTarget() ?: return false
        show()
        if (target.requestFocus()) return true
        hide()
        return false
    }

    /** The widget focused last, else the content card focused last (or the first one), else the first widget. */
    private fun focusTarget(): View? =
        lastWidget?.takeIf { contains(it) } ?: content?.focusTarget() ?: widgets?.cards?.firstOrNull()

    private fun onFocusMoved(now: View?) {
        if (now == null) return
        if (contains(now)) {
            // A card can also get the focus from code (a widget just set up): open then too.
            if (!showing) show()
            if (now is WidgetCard) lastWidget = now else if (now is ContentCardView) lastWidget = null
            backdrop.show((now as? ContentCardView)?.backdrop)
            onFocusTitle((now as? ContentCardView)?.item?.title ?: (now as? WidgetCard)?.contentDescription)
        } else if (showing && content?.rebuilding != true) {
            hide()
        }
    }

    private fun contains(v: View): Boolean {
        var p: Any? = v.parent
        while (p != null) {
            if (p === this) return true
            p = (p as? View)?.parent
        }
        return false
    }

    /** Top of the row at [y] (in [list]'s coordinates): a content row, or the widgets. */
    private fun rowTop(y: Int): Int {
        val w = widgets
        if (w != null && w.visibility == VISIBLE && y >= w.top) return w.top
        val c = content ?: return 0
        return c.top + c.rowTop(y - c.top)
    }

    private fun show() {
        showing = true
        pane.animate().alpha(1f).setDuration(FADE).start()
        hint.animate().alpha(0f).setDuration(FADE).start()
    }

    private fun hide() {
        showing = false
        pane.animate().alpha(0f).setDuration(FADE).start()
        hint.animate().alpha(1f).setDuration(FADE).start()
        backdrop.show(null)
        onFocusTitle(null)
    }

    /**
     * Scrolls a row at a time: the focused card's row starts at the top of the screen, and
     * nothing of the row above peeks over it (the content is clipped to the padding).
     */
    private class RowScroll(ctx: Context, private val rowTop: (Int) -> Int) : ScrollView(ctx) {
        init {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            isSmoothScrollingEnabled = true
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            // Room under the rows, so that the last one can also scroll up to the top.
            val child = getChildAt(0) ?: return
            val room = measuredHeight - paddingTop - paddingBottom
            if (room > 0 && child.paddingBottom != room) {
                child.setPadding(child.paddingLeft, child.paddingTop, child.paddingRight, room)
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }

        /** The arrows only go from card to card: past the last row they leave the screen instead of scrolling into the room under it. */
        override fun arrowScroll(direction: Int): Boolean {
            if (FocusFinder.getInstance().findNextFocus(this, findFocus(), direction) == null) return false
            return super.arrowScroll(direction)
        }

        override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
            if (childCount == 0) return 0
            val child = getChildAt(0)
            val target = rowTop(rect.top - child.top) + child.top - paddingTop
            val maxScroll = max(0, child.height + paddingTop + paddingBottom - height)
            return target.coerceIn(0, maxScroll) - scrollY
        }
    }

    private companion object {
        const val FADE = 180L
    }
}
