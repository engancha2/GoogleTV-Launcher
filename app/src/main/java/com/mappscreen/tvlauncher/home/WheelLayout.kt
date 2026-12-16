package com.mappscreen.tvlauncher.home

import android.animation.ValueAnimator
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Vertical wheel of apps, like an arcade cabinet menu: the focused tile stays in the middle and
 * the others shrink and fade along an arc. UP/DOWN turn the wheel (it loops when there are
 * enough apps); LEFT/RIGHT leave it.
 */
class WheelLayout(ctx: Context, private val tileW: Int, private val tileH: Int) : FrameLayout(ctx) {

    /** Index of the tile in the middle; fractional while the wheel turns. */
    private var offset = 0f
    private var animator: ValueAnimator? = null
    private var order = IntArray(0)

    /** Distance from the middle to slot k, laid out by the real (shrinking) size of each tile. */
    private val slots = FloatArray(MAX_SLOTS + 2).also { y ->
        val gap = tileH * 0.12f
        for (k in 1 until y.size) y[k] = y[k - 1] + tileH * (scaleAt(k - 1f) + scaleAt(k.toFloat())) / 2f + gap * scaleAt(k.toFloat())
    }

    /** Radius of the arc the tiles follow. */
    private val radius = tileH * 3.4f

    private val loops: Boolean get() = childCount > VISIBLE_EACH_SIDE * 2 + 1

    init {
        clipChildren = false
        clipToPadding = false
        isChildrenDrawingOrderEnabled = true
    }

    fun setTiles(tiles: List<View>) {
        animator?.cancel()
        removeAllViews()
        for (t in tiles) addView(t, LayoutParams(tileW, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        offset = 0f
        requestLayout()
    }

    fun jumpTo(index: Int) {
        animator?.cancel()
        offset = index.toFloat()
        place()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        place()
    }

    /** Distance from the middle, in tiles (the shortest way round when the wheel loops). */
    private fun rel(i: Int): Float {
        val n = childCount
        var d = i - offset
        if (loops) {
            d %= n
            if (d > n / 2f) d -= n
            if (d < -n / 2f) d += n
        }
        return d
    }

    private fun place() {
        val n = childCount
        if (n == 0) return
        // The arc bends to the right; shift everything left so the far tiles still fit.
        val shift = -tileW * 0.14f
        val dist = FloatArray(n)
        for (i in 0 until n) {
            val c = getChildAt(i)
            val d = rel(i)
            val t = abs(d)
            dist[i] = t
            val y = slotY(t)
            val a = (y / radius).coerceAtMost(1.45f)
            c.translationY = if (d < 0) -radius * sin(a) else radius * sin(a)
            c.translationX = shift + radius * (1 - cos(a))
            val s = scaleAt(t)
            c.scaleX = s
            c.scaleY = s
            // Hidden tiles stay focusable (alpha 0 instead of INVISIBLE) so the wheel can reach them.
            c.alpha = (1.35f - 0.3f * t).coerceIn(0f, 1f)
        }
        // Draw the far tiles first so the middle one is on top.
        order = (0 until n).sortedByDescending { dist[it] }.toIntArray()
        invalidate()
    }

    private fun scaleAt(t: Float) = (1f - 0.15f * t).coerceAtLeast(0.4f)

    private fun slotY(t: Float): Float {
        if (t >= MAX_SLOTS) return slots[MAX_SLOTS] + (t - MAX_SLOTS) * tileH * 0.4f
        val k = t.toInt()
        return slots[k] + (slots[k + 1] - slots[k]) * (t - k)
    }

    override fun getChildDrawingOrder(childCount: Int, drawingPosition: Int): Int =
        if (order.size == childCount) order[drawingPosition] else drawingPosition

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        val i = indexOfChild(child)
        if (i < 0) return
        if (!isLaidOut) {
            offset = i.toFloat()
            return
        }
        val from = offset
        val to = offset + rel(i)
        animator?.cancel()
        animator = ValueAnimator.ofFloat(from, to).apply {
            duration = 200
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                offset = it.animatedValue as Float
                place()
            }
            start()
        }
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val i = indexOfChild(focused)
        if (i >= 0) {
            val n = childCount
            when (direction) {
                View.FOCUS_DOWN, View.FOCUS_UP -> {
                    val j = if (direction == View.FOCUS_DOWN) i + 1 else i - 1
                    val k = if (loops) (j + n) % n else j.coerceIn(0, n - 1)
                    return getChildAt(k)
                }
                else -> {
                    // Sideways: leave the wheel, but never jump to another tile of the arc.
                    val next = super.focusSearch(focused, direction)
                    return if (next != null && next.parent === this) focused else next
                }
            }
        }
        return super.focusSearch(focused, direction)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val VISIBLE_EACH_SIDE = 3
        const val MAX_SLOTS = 8
    }
}
