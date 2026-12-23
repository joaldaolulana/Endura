package com.dataguard.app

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Fine gold line patterns. kind 0 = diamond lattice, kind 1 = fan of arcs and rays from the top-right corner. */
class PatternDrawable(
    private val kind: Int, private val unit: Float, private val corner: Float, private val strength: Int
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f; color = 0xFFD9A7FF.toInt()
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val clip = Path().apply { addRoundRect(RectF(b), corner, corner, Path.Direction.CW) }
        paint.alpha = strength
        c.save(); c.clipPath(clip)
        val l = b.left.toFloat(); val t = b.top.toFloat(); val r = b.right.toFloat(); val bt = b.bottom.toFloat()
        if (kind == 0) {
            var x = l - b.height()
            while (x < r) {
                c.drawLine(x, t, x + b.height(), bt, paint)
                c.drawLine(x, bt, x + b.height(), t, paint)
                x += unit
            }
        } else {
            var rad = unit
            while (rad < b.width() * 0.95f) { c.drawCircle(r, t, rad, paint); rad += unit }
            val len = b.width().toFloat()
            for (a in 90..180 step 15) {
                val th = Math.toRadians(a.toDouble())
                c.drawLine(r, t, r + (Math.cos(th) * len).toFloat(), t + (Math.sin(th) * len).toFloat(), paint)
            }
        }
        c.restore()
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
