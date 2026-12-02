package com.floatingchan.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/** View bubble: menggambar 4 bentuk + bintang komet kecil di tengah. */
class BubbleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var shape: Int = 0
        set(value) { field = value; invalidate() }

    var fillColor: Int = Color.parseColor("#38BDF8")
        set(value) { field = value; invalidate() }

    var highlighted: Boolean = false
        set(value) { field = value; invalidate() }

    private val d = resources.displayMetrics.density
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rimP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xB3FFFFFF.toInt()
        strokeWidth = 1.5f * d
    }
    private val starP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val star = Path()
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val pad = 4f * d
        rect.set(pad, pad, width - pad, height - pad)
        path.reset()
        when (shape) {
            0 -> path.addOval(rect, Path.Direction.CW)
            1 -> path.addRect(rect, Path.Direction.CW)
            2 -> {
                val r = rect.width() * 0.28f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            else -> {
                path.moveTo(rect.centerX(), rect.top)
                path.lineTo(rect.right, rect.bottom)
                path.lineTo(rect.left, rect.bottom)
                path.close()
            }
        }

        // glow lembut (atau cincin pink jika dipilih)
        if (highlighted) {
            glowP.color = 0xFFF472B6.toInt()
            glowP.strokeWidth = 4f * d
        } else {
            glowP.color = (fillColor and 0x00FFFFFF) or 0x66000000
            glowP.strokeWidth = 5f * d
        }
        canvas.drawPath(path, glowP)

        fillP.color = fillColor
        canvas.drawPath(path, fillP)
        canvas.drawPath(path, rimP)

        // bintang komet
        val lum = (0.299f * Color.red(fillColor) + 0.587f * Color.green(fillColor) +
                0.114f * Color.blue(fillColor)) / 255f
        starP.color = if (lum > 0.72f) 0xFF1E293B.toInt() else Color.WHITE
        val cx = rect.centerX()
        val cy = if (shape == 3) rect.top + rect.height() * 0.64f else rect.centerY()
        val big = rect.width() * (if (shape == 3) 0.2f else 0.26f)
        val small = big * 0.3f
        star.reset()
        star.moveTo(cx, cy - big)
        star.lineTo(cx + small, cy - small)
        star.lineTo(cx + big, cy)
        star.lineTo(cx + small, cy + small)
        star.lineTo(cx, cy + big)
        star.lineTo(cx - small, cy + small)
        star.lineTo(cx - big, cy)
        star.lineTo(cx - small, cy - small)
        star.close()
        canvas.drawPath(star, starP)
    }
}
