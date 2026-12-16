package com.mappscreen.tvlauncher.templates

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.mappscreen.tvlauncher.home.BackgroundView
import com.mappscreen.tvlauncher.template.Align
import com.mappscreen.tvlauncher.template.Display
import com.mappscreen.tvlauncher.template.Section
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.template.TileShape
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.min

/** Schematic thumbnail of a template, drawn from its JSON (used when it has no preview image). */
class TemplatePreviewDrawable(private val t: Template) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val palette = intArrayOf(
        0xFFE53935.toInt(), 0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFFB8C00.toInt(),
        0xFF8E24AA.toInt(), 0xFF00ACC1.toInt(), 0xFFFDD835.toInt(), 0xFF6D4C41.toInt(),
    )
    private var colorIndex = 0

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.save()
        canvas.clipRect(b)
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        val style = t.style
        val bg = style.background
        paint.shader = null
        paint.color = bg.colors.firstOrNull() ?: 0xFF000000.toInt()
        canvas.drawRect(0f, 0f, w, h, paint)
        if (bg.colors.size >= 2) {
            paint.shader = BackgroundView.gradient(bg, w, h)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }
        val s = w / 960f
        colorIndex = 0
        val layout = t.layout
        val sb = layout.sidebar
        var mainLeft = 0f
        var mainRight = w
        if (sb != null) {
            val sw = sb.width * s
            paint.color = sb.background
            if (sb.end) {
                canvas.drawRect(w - sw, 0f, w, h, paint)
                mainRight = w - sw
            } else {
                canvas.drawRect(0f, 0f, sw, h, paint)
                mainLeft = sw
            }
            val x0 = (if (sb.end) w - sw else 0f) + sb.padding.left * s
            drawSections(canvas, sb.sections, x0, (if (sb.end) w else sw) - sb.padding.right * s, sb.padding.top * s, h, s)
        }
        drawSections(canvas, layout.sections, mainLeft + layout.padding.left * s, mainRight - layout.padding.right * s, layout.padding.top * s, h, s)
        canvas.restore()
    }

    private fun drawSections(c: Canvas, sections: List<Section>, left: Float, right: Float, top: Float, h: Float, s: Float) {
        val style = t.style
        val text = style.textColor
        var y = top
        val gap = t.layout.spacing * s
        for (sec in sections) {
            if (y > h) break
            when (sec) {
                is Section.Header -> {
                    bar(c, left, y, 70 * s, sec.clockSize * s * 0.75f, text)
                    var x = right
                    repeat(sec.buttons.size.coerceAtMost(4)) {
                        val r = 9 * s
                        paint.color = Colors.withAlpha(text, 0.25f)
                        c.drawCircle(x - r, y + r, r, paint)
                        x -= r * 2.6f
                    }
                    y += sec.clockSize * s * 1.5f
                }
                is Section.Clock -> {
                    val bw = sec.size * s * 2.3f
                    val x = aligned(sec.align, left, right, bw)
                    bar(c, x, y, bw, sec.size * s * 0.72f, text)
                    y += sec.size * s * 1.05f
                    if (sec.date) {
                        val dw = sec.dateSize * s * 8f
                        bar(c, aligned(sec.align, left, right, dw), y, dw, sec.dateSize * s * 0.6f, style.secondaryTextColor)
                        y += sec.dateSize * s * 1.4f
                    }
                }
                is Section.Hero -> {
                    bar(c, left, y + sec.height * s * 0.3f, (right - left) * 0.35f, sec.nameSize * s * 0.7f, text)
                    if (sec.art) {
                        val ah = sec.height * s * 0.9f
                        tileRect(c, right - ah * 16f / 9f, y, ah * 16f / 9f, ah, 10 * s, false, Colors.withAlpha(text, 0.18f))
                    }
                    y += sec.height * s
                }
                is Section.Apps -> {
                    if (sec.showTitle) {
                        bar(c, left, y, 60 * s, sec.titleSize * s * 0.6f, style.secondaryTextColor)
                        y += sec.titleSize * s + 8 * s
                    }
                    val ts = sec.tile
                    val sp = ts.spacing * s
                    when (sec.display) {
                        Display.LIST -> repeat(4) {
                            val ih = ts.iconSize * s
                            tileRect(c, left, y, ih, ih, ih * 0.25f, false, nextColor())
                            bar(c, left + ih + 10 * s, y + ih * 0.3f, (right - left) * 0.5f, ih * 0.4f, text)
                            y += ih + 10 * s
                        }
                        Display.WHEEL -> {
                            val tw = ts.width * s
                            val th = ts.height * s
                            val mid = y + sec.height * s / 2f
                            for (d in -3..3) {
                                val k = 1f - 0.13f * kotlin.math.abs(d)
                                val w = tw * k
                                val hh = th * k
                                val cy = mid + d * th * 0.8f
                                val x = left + (right - left - tw) / 2f + d * d * th * 0.12f
                                tileRect(c, x, cy - hh / 2f, w, hh, ts.cornerRadius * s, false, nextColor())
                            }
                            y += sec.height * s
                        }
                        Display.ROW, Display.GRID -> {
                            val cols = if (sec.display == Display.GRID) sec.columns else 99
                            val tw = if (sec.display == Display.GRID) ((right - left) - sp * (cols - 1)) / cols else ts.width * s
                            val th = tw * ts.height / ts.width
                            val rows = if (sec.display == Display.GRID) 2 else 1
                            val perRow = if (sec.display == Display.GRID) cols else ((right - left + sp) / (tw + sp)).toInt().coerceAtLeast(1)
                            val count = if (sec.display == Display.ROW) min(perRow, 6) else perRow
                            val total = count * tw + (count - 1) * sp
                            val x0 = aligned(sec.align, left, right, total)
                            repeat(rows) {
                                for (i in 0 until count) {
                                    val color = ts.background?.takeIf { ts.shape != TileShape.BANNER } ?: nextColor()
                                    tileRect(c, x0 + i * (tw + sp), y, tw, th, ts.cornerRadius * s, ts.shape == TileShape.CIRCLE, color)
                                }
                                y += th + sp
                            }
                        }
                    }
                }
                is Section.Buttons -> {
                    val r = 9 * s
                    val n = sec.buttons.size.coerceAtMost(4)
                    val total = n * r * 2.6f
                    var x = aligned(sec.align, left, right, total)
                    repeat(n) {
                        paint.color = Colors.withAlpha(text, 0.25f)
                        c.drawCircle(x + r, y + r, r, paint)
                        x += r * 2.6f
                    }
                    y += r * 2.5f
                }
                is Section.Spacer -> y += sec.height * s - gap
                is Section.Widgets -> Unit // depends on the user's widgets, not on the template
                is Section.Content -> Unit // depends on the installed apps, not on the template
                is Section.Text -> {
                    val tw = (right - left) * 0.4f
                    bar(c, aligned(sec.align, left, right, tw), y, tw, sec.size * s * 0.6f, sec.color ?: text)
                    y += sec.size * s * 1.3f
                }
            }
            y += gap
        }
    }

    private fun aligned(a: Align, left: Float, right: Float, width: Float) = when (a) {
        Align.START -> left
        Align.CENTER -> left + (right - left - width) / 2f
        Align.END -> right - width
    }

    private fun nextColor(): Int = palette[colorIndex++ % palette.size]

    private fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        paint.color = Colors.withAlpha(color, 0.85f * (color ushr 24) / 255f)
        c.drawRoundRect(RectF(x, y, x + w, y + h), h / 2f, h / 2f, paint)
    }

    private fun tileRect(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, circle: Boolean, color: Int) {
        paint.color = color
        if (circle) c.drawOval(RectF(x, y, x + w, y + h), paint)
        else c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
