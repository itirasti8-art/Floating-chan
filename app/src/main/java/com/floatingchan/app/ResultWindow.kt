package com.floatingchan.app

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

/** Floating WebView mini-window: bisa digeser, di-minimize, di-maximize, dan ditutup. */
class ResultWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val type: Int,
    private val screen: Point,
    private val panelPct: Int,
    private val onClosed: () -> Unit
) {
    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    var root: LinearLayout? = null
        private set
    private var web: WebView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private var minimized = false
    private var maximized = false

    private val normalW = (screen.x * 0.96f * panelPct / 100f).toInt()
    private val normalH = (screen.y * 0.70f * panelPct / 100f).toInt()

    fun show(title: String, url: String) {
        val self = this
        val r = object : LinearLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) {
                        val w = self.web
                        if (w != null && w.canGoBack()) w.goBack() else self.close()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        r.orientation = LinearLayout.VERTICAL
        r.background = ctx.getDrawable(R.drawable.bg_panel)
        r.clipToOutline = true
        r.outlineProvider = ViewOutlineProvider.BACKGROUND

        // ---- title bar ----
        val bar = LinearLayout(ctx)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(14), dp(6), dp(8), dp(6))

        val tv = TextView(ctx)
        tv.text = title
        tv.setTextColor(Color.WHITE)
        tv.textSize = 14f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.maxLines = 1
        bar.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun ctrl(symbol: String, click: () -> Unit) {
            val b = TextView(ctx)
            b.text = symbol
            b.setTextColor(Color.WHITE)
            b.textSize = 16f
            b.typeface = Typeface.DEFAULT_BOLD
            b.gravity = Gravity.CENTER
            b.background = ctx.getDrawable(R.drawable.bg_ctrl)
            b.setOnClickListener { click() }
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.leftMargin = dp(6)
            bar.addView(b, p)
        }
        ctrl("–") { toggleMin() }
        ctrl("□") { toggleMax() }
        ctrl("×") { close() }

        // geser jendela lewat title bar
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        bar.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!maximized) {
                        lp.x = ox + (e.rawX - sx).toInt()
                        lp.y = oy + (e.rawY - sy).toInt()
                        update()
                    }
                }
            }
            true
        }
        r.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // tali merah (kumihimo)
        val string = View(ctx)
        string.background = ctx.getDrawable(R.drawable.red_string)
        val sp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
        sp.leftMargin = dp(12); sp.rightMargin = dp(12)
        r.addView(string, sp)

        // ---- WebView ----
        val w = WebView(ctx)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.setSupportZoom(true)
        w.settings.builtInZoomControls = true
        w.settings.displayZoomControls = false
        w.setBackgroundColor(Color.WHITE)
        w.webViewClient = WebViewClient()
        r.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        web = w
        root = r

        lp = WindowManager.LayoutParams(
            normalW, normalH, type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.CENTER
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        wm.addView(r, lp)
        w.loadUrl(url)
    }

    private fun update() {
        val r = root ?: return
        if (r.isAttachedToWindow) wm.updateViewLayout(r, lp)
    }

    private fun toggleMin() {
        minimized = !minimized
        web?.visibility = if (minimized) View.GONE else View.VISIBLE
        lp.height = when {
            minimized -> WindowManager.LayoutParams.WRAP_CONTENT
            maximized -> (screen.y * 0.9f).toInt()
            else -> normalH
        }
        update()
    }

    private fun toggleMax() {
        maximized = !maximized
        if (minimized) {
            minimized = false
            web?.visibility = View.VISIBLE
        }
        if (maximized) {
            lp.width = screen.x
            lp.height = (screen.y * 0.9f).toInt()
            lp.x = 0
            lp.y = 0
        } else {
            lp.width = normalW
            lp.height = normalH
        }
        update()
    }

    fun setVisible(visible: Boolean) {
        root?.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    fun close() {
        val r = root ?: return
        root = null
        web?.let {
            it.stopLoading()
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        web = null
        try {
            wm.removeView(r)
        } catch (e: Exception) {
        }
        onClosed()
    }
}
