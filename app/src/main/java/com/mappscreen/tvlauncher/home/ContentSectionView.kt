package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mappscreen.tvlauncher.launcher
import com.mappscreen.tvlauncher.media.ContentImages
import com.mappscreen.tvlauncher.media.ContentItem
import com.mappscreen.tvlauncher.media.ContentRow
import com.mappscreen.tvlauncher.template.Align
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Rows published by other apps (docs/CONTENT_ROWS.md): "Continue watching", "Next up"…
 * One title + one horizontal row of cards per content row, with the template's look.
 *
 * [inScreen]: the rows are shown inside a hero ([ContentScreenView]), which fills its own
 * background with the focused card's art instead of the whole home screen.
 */
class ContentSectionView(
    ctx: Context,
    private val spec: Section.Content,
    private val skin: Skin,
    private val callbacks: HomeCallbacks,
    private val inScreen: Boolean = false,
    /** Called with the rows shown after they change (empty = the section is hidden). */
    private val onRowsChanged: ((List<ContentRow>) -> Unit)? = null,
) : LinearLayout(ctx) {
    private val repo = ctx.launcher.contentRows
    private val listener: () -> Unit = { rebuild() }
    private var shownKeys: List<String> = emptyList()
    private var lastFocusKey: String? = null

    /** True while the cards are being replaced: the focus may leave them for a moment. */
    var rebuilding = false
        private set

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        rebuild()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        repo.addListener(listener)
    }

    override fun onDetachedFromWindow() {
        repo.removeListener(listener)
        super.onDetachedFromWindow()
    }

    /** Rows to show: not hidden by the user, and not from an app the parental control blocks now. */
    private fun visibleRows(): List<ContentRow> {
        val app = context.launcher
        val hidden = app.prefs.hiddenContentSources
        return repo.rows.filter { it.source.pkg !in hidden && app.parental.check(it.source.pkg) == null }
    }

    fun rebuild() {
        rebuilding = true
        try {
            rebuildRows()
        } finally {
            rebuilding = false
        }
    }

    private fun rebuildRows() {
        val rows = visibleRows()
        val keys = rows.map { r -> r.key + ":" + r.items.joinToString(",") { it.id + "@" + it.progress } }
        if (keys == shownKeys && childCount > 0) return
        shownKeys = keys
        // Keep the focus on the same item when the data refreshes.
        val focused = findFocus() as? ContentCardView
        val focusKey = focused?.let { it.row.key + "/" + it.item.id }
        removeAllViews()
        visibility = if (rows.isEmpty()) GONE else VISIBLE
        val u = skin.u
        rows.forEachIndexed { i, row ->
            val title = TextView(context).apply {
                text = "${row.title}  ·  ${row.source.label}"
                skin.text(this, spec.titleSize, display = true)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { if (i > 0) topMargin = u.px(18) })
            val strip = LinearLayout(context).apply {
                orientation = HORIZONTAL
                clipChildren = false
                clipToPadding = false
                setPadding(u.px(4), u.px(12), u.px(4), u.px(6))
            }
            row.items.forEachIndexed { j, item ->
                val card = ContentCardView(context, row, item, skin, inScreen)
                card.setOnClickListener { callbacks.onContentClick(item) }
                card.setOnLongClickListener {
                    callbacks.onContentLongClick(row)
                    true
                }
                strip.addView(card, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { if (j > 0) marginStart = u.px(18) })
                if (focusKey == row.key + "/" + item.id) card.post { card.requestFocus() }
            }
            addView(TvHScroll(context, u.px(60)).apply { addView(strip) }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        onRowsChanged?.invoke(rows)
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        (focused as? ContentCardView)?.let { lastFocusKey = it.row.key + "/" + it.item.id }
    }

    /** Top of the title of the row at [y] (in this view's coordinates), to scroll a row at a time. */
    fun rowTop(y: Int): Int {
        var top = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c is TextView && c.top <= y) top = c.top
        }
        return top
    }

    /** The card focused last if it's still there, else the first one. */
    fun focusTarget(): ContentCardView? {
        val cards = ArrayList<ContentCardView>()
        collectCards(this, cards)
        return cards.firstOrNull { it.row.key + "/" + it.item.id == lastFocusKey } ?: cards.firstOrNull()
    }

    private fun collectCards(group: ViewGroup, out: MutableList<ContentCardView>) {
        for (i in 0 until group.childCount) {
            when (val c = group.getChildAt(i)) {
                is ContentCardView -> out += c
                is ViewGroup -> collectCards(c, out)
            }
        }
    }
}

/**
 * A poster (2:3) or 16:9 card with an optional progress bar, the title and a subtitle.
 * [inScreen]: shown inside a hero, whose own background takes the art ([ContentScreenView]).
 */
class ContentCardView(
    ctx: Context,
    val row: ContentRow,
    val item: ContentItem,
    private val skin: Skin,
    val inScreen: Boolean = false,
) : LinearLayout(ctx) {
    private val frame = FrameLayout(ctx)
    private val border = GradientDrawable()
    private val cardW: Int
    private val cardH: Int

    init {
        orientation = VERTICAL
        isFocusable = true
        isClickable = true
        isLongClickable = true
        clipChildren = false
        clipToPadding = false
        if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        contentDescription = listOfNotNull(item.title, item.subtitle).joinToString(". ")
        val u = skin.u
        val ts = skin.style.tile
        cardW = if (row.landscape) u.px(196) else u.px(104)
        cardH = if (row.landscape) (cardW * 9f / 16f).roundToInt() else (cardW * 3f / 2f).roundToInt()
        val radius = u.pxf(ts.cornerRadius).coerceAtMost(cardW / 4f)

        frame.background = GradientDrawable().apply {
            cornerRadius = radius
            setColor(Colors.withAlpha(skin.style.textColor, 0.08f))
        }
        frame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, radius)
        }
        frame.clipToOutline = true
        val image = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        frame.addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        ContentImages.load(ctx, image, item.image, cardW, cardH)

        item.progress?.takeIf { it > 0f }?.let { p ->
            val barH = u.px(4).coerceAtLeast(3)
            val track = View(ctx).apply { setBackgroundColor(0x66000000) }
            frame.addView(track, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, barH, Gravity.BOTTOM))
            val bar = View(ctx).apply { setBackgroundColor(skin.style.accentColor) }
            frame.addView(bar, FrameLayout.LayoutParams((cardW * p).roundToInt().coerceAtLeast(barH), barH, Gravity.BOTTOM or Gravity.START))
        }
        border.cornerRadius = radius
        border.setColor(0)
        border.setStroke(u.px(ts.focus.borderWidth.coerceAtLeast(2)), ts.focus.borderColor)
        addView(frame, LayoutParams(cardW, cardH))

        addView(TextView(ctx).apply {
            text = item.title
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            skin.text(this, 12)
        }, LayoutParams(cardW, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(8) })
        item.subtitle?.let { s ->
            addView(TextView(ctx).apply {
                text = s
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                skin.text(this, 10, skin.style.secondaryTextColor)
            }, LayoutParams(cardW, LayoutParams.WRAP_CONTENT).apply { topMargin = u.px(3) })
        }
    }

    /** What fills the background while this card has the focus. */
    val backdrop: Uri get() = item.backdrop ?: item.image

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val s = if (gainFocus) skin.style.tile.focus.scale.coerceAtMost(1.12f) else 1f
        frame.animate().scaleX(s).scaleY(s).setDuration(160).start()
        frame.foreground = if (gainFocus) border else null
        translationZ = if (gainFocus) skin.u.pxf(12) else 0f
        frame.elevation = if (gainFocus) skin.u.pxf(10) else 0f
        val shift = if (gainFocus) cardH * (s - 1f) / 2f else 0f
        for (i in 1 until childCount) getChildAt(i).animate().translationY(shift).setDuration(160).start()
    }
}

/**
 * The art of the focused content card, behind the whole home screen (dimmed so the text stays
 * readable). Two images crossfade when the focus moves.
 */
class ContentBackdropView(ctx: Context) : FrameLayout(ctx) {
    private val a = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
    private val b = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
    private var front = a
    private var current: Uri? = null

    init {
        addView(a, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(b, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // Darker at the left and bottom, where the texts and rows are.
        addView(View(ctx).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xE6000000.toInt(), 0x99000000.toInt(), 0x33000000))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(View(ctx).apply {
            background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xCC000000.toInt(), 0x00000000))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        alpha = 0f
        isFocusable = false
        setBackgroundColor(Color.TRANSPARENT)
    }

    fun show(uri: Uri?) {
        if (uri == current) return
        current = uri
        if (uri == null) {
            animate().alpha(0f).setDuration(350).start()
            return
        }
        val next = if (front === a) b else a
        val w = resources.displayMetrics.widthPixels / 2
        ContentImages.load(context, next, uri, w, (w * 9f / 16f).roundToInt())
        next.animate().alpha(1f).setDuration(450).start()
        front.animate().alpha(0f).setDuration(450).start()
        front = next
        animate().alpha(1f).setDuration(350).start()
    }
}

/**
 * The content rows inside a hero's art, as if on a screen ([Section.Hero.content]): for layouts
 * drawn to fit their background, where one more section would push everything out of place.
 *
 * The art stays while the focus is elsewhere, with a strip at its bottom that says the rows are
 * there and which arrow ([arrow]) opens them. When the arrows land on the screen, the rows cover
 * the art and scroll inside it, over the focused card's art; they close when the focus leaves.
 */
class ContentScreenView(
    ctx: Context,
    skin: Skin,
    callbacks: HomeCallbacks,
    private val arrow: String,
    align: Align,
    /** The focused card, or null when the focus leaves the rows. */
    private val onCardFocus: (ContentCardView?) -> Unit,
) : FrameLayout(ctx) {
    private val pane = FrameLayout(ctx)
    private val backdrop = ContentBackdropView(ctx)
    private val scroll = RowScroll(ctx) { y -> section.rowTop(y) }
    private val hint = TextView(ctx)
    private val accent = skin.style.accentColor
    private var hasRows = false
    private var showing = false
    /** A directional focus search has just listed this screen (see [requestFocus]). */
    private var offered = false
    private val clearOffer = Runnable { offered = false }
    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, now -> onFocusMoved(now) }
    private val section: ContentSectionView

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

        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        section = ContentSectionView(ctx, Section.Content(15), skin, callbacks, inScreen = true) { rows -> onRows(rows) }
        scroll.addView(section, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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
        hasRows = rows.isNotEmpty()
        rows.firstOrNull()?.let { r ->
            hint.text = SpannableString("$arrow  ${r.title}  ·  ${r.source.label}").apply {
                setSpan(ForegroundColorSpan(accent), 0, arrow.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        hint.visibility = if (hasRows) VISIBLE else GONE
        if (!hasRows) {
            if (showing) hide()
        } else if (showing) {
            // The focused card may be gone with the old rows: then the focus is elsewhere now.
            post { if (showing && !hasFocus()) hide() }
        }
    }

    /** While closed, the whole screen is one focus target for the arrows (the cards are not). */
    override fun addFocusables(views: ArrayList<View>?, direction: Int, focusableMode: Int) {
        if (showing) return super.addFocusables(views, direction, focusableMode)
        if (!hasRows || views == null) return
        views += this
        offered = true
        removeCallbacks(clearOffer)
        post(clearOffer)
    }

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (showing) return super.requestFocus(direction, previouslyFocusedRect)
        // Only an arrow key opens the rows (its search found this screen just now), not focus
        // handed down the tree, like the first focus Android gives when the home screen appears.
        if (!offered || !hasRows) return false
        offered = false
        val target = section.focusTarget() ?: return false
        show()
        if (target.requestFocus()) return true
        hide()
        return false
    }

    private fun onFocusMoved(now: View?) {
        if (!showing || now == null) return
        if (contains(now)) {
            (now as? ContentCardView)?.let {
                backdrop.show(it.backdrop)
                onCardFocus(it)
            }
        } else if (!section.rebuilding) {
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

    private fun show() {
        showing = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        pane.animate().alpha(1f).setDuration(FADE).start()
        hint.animate().alpha(0f).setDuration(FADE).start()
    }

    private fun hide() {
        showing = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        pane.animate().alpha(0f).setDuration(FADE).start()
        hint.animate().alpha(1f).setDuration(FADE).start()
        backdrop.show(null)
        onCardFocus(null)
    }

    /**
     * Scrolls the rows a row at a time: the focused card's row starts at the top of the screen,
     * and nothing of the row above peeks over it (the content is clipped to the padding).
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
