package com.mappscreen.tvlauncher.home

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import com.mappscreen.tvlauncher.template.BackgroundSpec
import com.mappscreen.tvlauncher.template.Template
import com.mappscreen.tvlauncher.util.Colors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Template background (color, gradient or image) plus a soft glow tinted by the focused app. */
class BackgroundView(ctx: Context, private val template: Template) : View(ctx) {
    private val spec: BackgroundSpec = template.style.background
    private val glow = template.style.glow
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Paint() smooths bitmaps by default since Android 9, so pixel art has to turn it off explicitly.
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        if (spec.pixelated) {
            isFilterBitmap = false
            isAntiAlias = false
        }
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private var image: Bitmap? = null
    private var glowColor = template.style.accentColor
    private var animator: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        paint.shader = if (spec.type == "gradient" && spec.colors.size >= 2) gradient(spec, w.toFloat(), h.toFloat()) else null
        if (spec.type == "image") {
            image = spec.image?.let { Images.background(template, it, w, h) }
            image?.let { bmp ->
                var s = max(w / bmp.width.toFloat(), h / bmp.height.toFloat())
                // Pixel art: whole-number scale so every art pixel gets the same size on screen.
                if (spec.pixelated && s > 1f) s = ceil(s)
                matrix.setScale(s, s)
                matrix.postTranslate((w - bmp.width * s) / 2f, (h - bmp.height * s) / 2f)
            }
        }
        updateGlowShader()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(spec.colors.firstOrNull() ?: Color.BLACK)
        if (paint.shader != null) canvas.drawRect(0f, 0f, w, h, paint)
        image?.let { canvas.drawBitmap(it, matrix, imagePaint) }
        if (spec.dim > 0f) canvas.drawColor(Colors.withAlpha(Color.BLACK, spec.dim))
        if (glow.enabled && glowPaint.shader != null) canvas.drawRect(0f, 0f, w, h, glowPaint)
    }

    fun setGlowColor(color: Int) {
        if (!glow.enabled || color == glowColor) return
        animator?.cancel()
        animator = ValueAnimator.ofObject(ArgbEvaluator(), glowColor, color).apply {
            duration = 450
            addUpdateListener {
                glowColor = it.animatedValue as Int
                updateGlowShader()
                invalidate()
            }
            start()
        }
    }

    private fun updateGlowShader() {
        if (!glow.enabled || width == 0) return
        val r = max(1f, glow.radius * width)
        glowPaint.shader = RadialGradient(
            glow.x * width, glow.y * height, r,
            intArrayOf(Colors.withAlpha(glowColor, glow.opacity), Colors.withAlpha(glowColor, glow.opacity * 0.35f), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    companion object {
        /** Linear gradient using the CSS angle convention (180deg = top → bottom). */
        fun gradient(spec: BackgroundSpec, w: Float, h: Float): Shader {
            val rad = Math.toRadians(spec.angle.toDouble())
            val dx = sin(rad).toFloat()
            val dy = -cos(rad).toFloat()
            val len = abs(w * dx) + abs(h * dy)
            val cx = w / 2f
            val cy = h / 2f
            return LinearGradient(
                cx - dx * len / 2f, cy - dy * len / 2f, cx + dx * len / 2f, cy + dy * len / 2f,
                spec.colors, null, Shader.TileMode.CLAMP,
            )
        }
    }
}
