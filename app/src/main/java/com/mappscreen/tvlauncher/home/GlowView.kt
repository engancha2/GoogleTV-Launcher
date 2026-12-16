package com.mappscreen.tvlauncher.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import com.mappscreen.tvlauncher.util.Colors

/** Soft elliptical glow that fills its bounds and fades out at the edges. */
class GlowView(ctx: Context, private val color: Int) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()

    init {
        paint.shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(Colors.withAlpha(color, 0.6f), Colors.withAlpha(color, 0.28f), Colors.withAlpha(color, 0f)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        matrix.setScale(w / 2f, h / 2f)
        matrix.postTranslate(w / 2f, h / 2f)
        paint.shader.setLocalMatrix(matrix)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawOval(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}
