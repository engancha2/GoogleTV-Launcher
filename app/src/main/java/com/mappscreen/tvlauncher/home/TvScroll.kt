package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import kotlin.math.max
import kotlin.math.min

/** Vertical scroller that keeps the focused view away from the screen edges. */
class TvVScroll(ctx: Context, private val margin: Int) : ScrollView(ctx) {
    init {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        isSmoothScrollingEnabled = true
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        if (childCount == 0) return 0
        val top = scrollY
        val bottom = top + height
        val r = Rect(rect).apply { inset(0, -margin) }
        var delta = 0
        if (r.bottom > bottom && r.top > top) {
            delta = min(r.bottom - bottom, r.top - top)
        } else if (r.top < top && r.bottom < bottom) {
            delta = max(r.top - top, r.bottom - bottom)
        }
        val maxScroll = max(0, getChildAt(0).height + paddingTop + paddingBottom - height)
        return delta.coerceIn(-scrollY, max(0, maxScroll - scrollY))
    }
}

/**
 * Horizontal row scroller: keeps part of the next tile visible so it's clear there is more.
 * It clips to its own (padded) bounds instead of its content's bounds, so a zoomed, glowing
 * tile can spill into the padding without tiles scrolled out of view bleeding outside.
 */
class TvHScroll(ctx: Context, private val margin: Int) : HorizontalScrollView(ctx) {
    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        clipChildren = false
        isSmoothScrollingEnabled = true
        isFillViewport = true
    }

    override fun dispatchDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipRect(scrollX, scrollY, scrollX + width, scrollY + height)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        if (childCount == 0) return 0
        val left = scrollX
        val right = left + width
        val r = Rect(rect).apply { inset(-margin, 0) }
        var delta = 0
        if (r.right > right && r.left > left) {
            delta = min(r.right - right, r.left - left)
        } else if (r.left < left && r.right < right) {
            delta = max(r.left - left, r.right - right)
        }
        val maxScroll = max(0, getChildAt(0).width + paddingLeft + paddingRight - width)
        return delta.coerceIn(-scrollX, max(0, maxScroll - scrollX))
    }
}
