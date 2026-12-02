package com.floatingchan.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Overlay seleksi area layar: menampilkan screenshot beku sebagai latar,
 * dengan bingkai yang bisa digeser (di dalam) atau ditarik (sudut / area luar).
 */
class SelectionView(ctx: Context, private val shot: Bitmap) : View(ctx) {

    private val d = ctx.resources.displayMetrics.density
    private val sel = RectF()
    private val dst = RectF()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = 0xB3000000.toInt() }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * d
        color = 0x55EC4899
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * d
        color = 0xFFF472B6.toInt()
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val handleRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEC4899.toInt() }

    private var mode = 0 // 0 diam, 1 buat baru, 2 geser, 3 ubah ukuran
    private var ax = 0f
    private var ay = 0f
    private var lx = 0f
    private var ly = 0f
    private val minSize = 48f * d
    private val hitRadius = 30f * d

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        dst.set(0f, 0f, w.toFloat(), h.toFloat())
        if (sel.isEmpty) sel.set(w * 0.12f, h * 0.38f, w * 0.88f, h * 0.55f)
    }

    private fun cornerX(i: Int) = if (i % 2 == 0) sel.left else sel.right
    private fun cornerY(i: Int) = if (i < 2) sel.top else sel.bottom

    private fun hitCorner(x: Float, y: Float): Int {
        for (i in 0..3) {
            if (hypot(x - cornerX(i), y - cornerY(i)) < hitRadius) return i
        }
        return -1
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawBitmap(shot, null, dst, bmpPaint)
        canvas.drawRect(0f, 0f, w, sel.top, dimPaint)
        canvas.drawRect(0f, sel.bottom, w, h, dimPaint)
        canvas.drawRect(0f, sel.top, sel.left, sel.bottom, dimPaint)
        canvas.drawRect(sel.right, sel.top, w, sel.bottom, dimPaint)
        canvas.drawRoundRect(sel, 6f * d, 6f * d, glowPaint)
        canvas.drawRoundRect(sel, 6f * d, 6f * d, borderPaint)
        for (i in 0..3) {
            canvas.drawCircle(cornerX(i), cornerY(i), 9f * d, handleRim)
            canvas.drawCircle(cornerX(i), cornerY(i), 6f * d, handlePaint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        val x = e.x.coerceIn(0f, w)
        val y = e.y.coerceIn(0f, h)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val c = hitCorner(x, y)
                if (c >= 0) {
                    mode = 3
                    ax = if (c % 2 == 0) sel.right else sel.left
                    ay = if (c < 2) sel.bottom else sel.top
                } else if (sel.contains(x, y)) {
                    mode = 2
                    lx = x
                    ly = y
                } else {
                    mode = 1
                    ax = x
                    ay = y
                    sel.set(x, y, x, y)
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    1, 3 -> {
                        sel.set(min(ax, x), min(ay, y), max(ax, x), max(ay, y))
                    }
                    2 -> {
                        val dx = (x - lx).coerceIn(-sel.left, w - sel.right)
                        val dy = (y - ly).coerceIn(-sel.top, h - sel.bottom)
                        sel.offset(dx, dy)
                        lx = x
                        ly = y
                    }
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mode = 0
                if (sel.width() < minSize) sel.right = min(w, sel.left + minSize)
                if (sel.height() < minSize) sel.bottom = min(h, sel.top + minSize)
                if (sel.width() < minSize) sel.left = max(0f, sel.right - minSize)
                if (sel.height() < minSize) sel.top = max(0f, sel.bottom - minSize)
                invalidate()
            }
        }
        return true
    }

    /** Memotong screenshot sesuai bingkai terpilih. */
    fun cropSelection(): Bitmap? {
        if (width == 0 || height == 0) return null
        val sx = shot.width / width.toFloat()
        val sy = shot.height / height.toFloat()
        val l = (sel.left * sx).toInt().coerceIn(0, shot.width - 1)
        val t = (sel.top * sy).toInt().coerceIn(0, shot.height - 1)
        val r = (sel.right * sx).toInt().coerceIn(l + 1, shot.width)
        val b = (sel.bottom * sy).toInt().coerceIn(t + 1, shot.height)
        if (r - l < 8 || b - t < 8) return null
        return try {
            Bitmap.createBitmap(shot, l, t, r - l, b - t)
        } catch (e: Exception) {
            null
        }
    }
}
