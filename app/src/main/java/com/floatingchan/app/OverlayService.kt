package com.floatingchan.app

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.URLEncoder
import kotlin.math.hypot

/**
 * Foreground service yang mengelola semua jendela overlay:
 * bubble, dock menu, overlay seleksi layar, dan Floating WebView hasil.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_SHOW = "com.floatingchan.app.action.SHOW"
        const val ACTION_IMAGE = "com.floatingchan.app.action.IMAGE"
        const val EXTRA_PATH = "path"
        private const val CHANNEL_ID = "floating_chan_channel"
        private const val NOTIF_ID = 1001

        @Volatile
        var instance: OverlayService? = null

        fun start(ctx: Context, action: String, path: String? = null) {
            val i = Intent(ctx, OverlayService::class.java).setAction(action)
            if (path != null) i.putExtra(EXTRA_PATH, path)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }

    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var bubble: BubbleView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var dock: View? = null
    private var selection: View? = null
    private var result: ResultWindow? = null
    private val hideDockRunnable = Runnable { hideDock() }

    private val density: Float get() = resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private val overlayType: Int
        get() = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_PHONE

    private fun screenSize(): Point {
        val p = Point()
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            p.set(b.width(), b.height())
        } else {
            wm.defaultDisplay.getRealSize(p)
        }
        return p
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        instance = this
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        showBubble()
        if (intent?.action == ACTION_IMAGE) {
            intent.getStringExtra(EXTRA_PATH)?.let { handleImage(it) }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handler.postDelayed({ snapToEdge(false) }, 300)
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        hideDock()
        removeSelection()
        result?.close()
        bubble?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        bubble = null
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, "Floating Chan", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun goForeground() {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
        else Notification.Builder(this)
        val n = b.setSmallIcon(R.drawable.ic_star)
            .setContentTitle("Floating Chan")
            .setContentText("Bubble aktif. Ketuk untuk membuka pengaturan.")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // ------------------------------------------------------------------ bubble

    private fun bubbleSize(): Int = (dp(56) * Prefs.scalePct / 100f).toInt().coerceAtLeast(dp(16))

    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Izin overlay belum diberikan")
            stopSelf()
            return
        }
        if (bubble != null) {
            refresh()
            return
        }
        val size = bubbleSize()
        val lp = WindowManager.LayoutParams(
            size, size, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        val s = screenSize()
        lp.x = if (Prefs.bubbleX == Int.MIN_VALUE) s.x - size else Prefs.bubbleX
        lp.y = if (Prefs.bubbleY < 0) s.y / 3 else Prefs.bubbleY

        val b = BubbleView(this)
        b.shape = Prefs.shape
        b.fillColor = Prefs.colorInt
        b.alpha = Prefs.alphaPct / 100f

        b.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY
                        startX = lp.x; startY = lp.y
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!moved && hypot(dx, dy) > 10 * density) {
                            moved = true
                            hideDock()
                        }
                        if (moved) {
                            lp.x = startX + dx.toInt()
                            lp.y = startY + dy.toInt()
                            wm.updateViewLayout(v, lp)
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) snapToEdge(true) else toggleDock()
                    }
                    MotionEvent.ACTION_CANCEL -> if (moved) snapToEdge(true)
                }
                return true
            }
        })

        bubble = b
        bubbleLp = lp
        wm.addView(b, lp)
        snapToEdge(false)
    }

    /** Dipanggil dari MainActivity saat pengaturan berubah. */
    fun refresh() {
        val b = bubble ?: return
        val lp = bubbleLp ?: return
        b.shape = Prefs.shape
        b.fillColor = Prefs.colorInt
        b.alpha = Prefs.alphaPct / 100f
        val size = bubbleSize()
        lp.width = size
        lp.height = size
        try {
            wm.updateViewLayout(b, lp)
        } catch (e: Exception) {
        }
        snapToEdge(false)
        if (dock != null) {
            hideDock()
            showDock()
        }
    }

    private fun snapToEdge(animate: Boolean) {
        val b = bubble ?: return
        val lp = bubbleLp ?: return
        val s = screenSize()
        val size = lp.width
        val edge = dp(Prefs.edgeDp) // negatif = sebagian bubble masuk ke tepi layar
        val left = lp.x + size / 2 < s.x / 2
        val targetX = if (left) edge else s.x - size - edge
        lp.y = lp.y.coerceIn(0, (s.y - size).coerceAtLeast(0))
        Prefs.bubbleX = targetX
        Prefs.bubbleY = lp.y
        if (animate) {
            ValueAnimator.ofInt(lp.x, targetX).apply {
                duration = 180
                addUpdateListener {
                    lp.x = it.animatedValue as Int
                    if (b.isAttachedToWindow) wm.updateViewLayout(b, lp)
                }
                start()
            }
        } else {
            lp.x = targetX
            if (b.isAttachedToWindow) wm.updateViewLayout(b, lp)
        }
    }

    // ------------------------------------------------------------------ dock menu

    private fun toggleDock() {
        if (dock != null) hideDock() else showDock()
    }

    private fun hideDock() {
        handler.removeCallbacks(hideDockRunnable)
        dock?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        dock = null
    }

    private fun showDock() {
        val blp = bubbleLp ?: return
        val features = ArrayList<Triple<String, String, Int>>()
        if (Prefs.featSearch) features.add(Triple("search", "Search", R.drawable.ic_search))
        if (Prefs.featTranslate) features.add(Triple("translate", "Translate", R.drawable.ic_translate))
        if (Prefs.featGallery) features.add(Triple("gallery", "Gallery", R.drawable.ic_gallery))
        if (features.isEmpty()) {
            toast("Semua fitur menu dimatikan. Aktifkan di pengaturan.")
            return
        }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.background = getDrawable(R.drawable.bg_dock)
        row.setPadding(dp(8), dp(6), dp(8), dp(6))

        val iconPx = dp(Prefs.menuDp)
        for ((id, label, icon) in features) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER
            item.setPadding(dp(10), dp(8), dp(10), dp(8))
            item.setOnClickListener { onFeature(id) }

            val iv = ImageView(this)
            iv.setImageResource(icon)
            iv.setColorFilter(Color.WHITE)
            item.addView(iv, LinearLayout.LayoutParams(iconPx, iconPx))

            if (Prefs.showLabels) {
                val tv = TextView(this)
                tv.text = label
                tv.setTextColor(Color.WHITE)
                tv.textSize = 10f
                tv.gravity = Gravity.CENTER
                item.addView(tv, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            row.addView(item)
        }

        row.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val w = row.measuredWidth
        val h = row.measuredHeight
        val s = screenSize()
        val bubbleOnLeft = blp.x + blp.width / 2 < s.x / 2

        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        val rawX = if (bubbleOnLeft) blp.x + blp.width + dp(6) else blp.x - w - dp(6)
        lp.x = rawX.coerceIn(0, (s.x - w).coerceAtLeast(0))
        lp.y = (blp.y + blp.height / 2 - h / 2).coerceIn(0, (s.y - h).coerceAtLeast(0))

        wm.addView(row, lp)
        dock = row
        handler.postDelayed(hideDockRunnable, 8000)
    }

    private fun onFeature(id: String) {
        hideDock()
        when (id) {
            "gallery" -> openGallery()
            else -> startSelection(id)
        }
    }

    private fun openGallery() {
        val i = Intent(this, GalleryPickerActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast("Tidak bisa membuka galeri")
        }
    }

    // ------------------------------------------------------------------ screen selection

    private fun setOverlaysVisible(visible: Boolean) {
        bubble?.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        result?.setVisible(visible)
    }

    private fun startSelection(mode: String) {
        val svc = ChanAccessibilityService.instance
        if (svc == null) {
            toast("Aktifkan \"Floating Chan Service\" di Pengaturan Aksesibilitas dulu")
            return
        }
        if (Build.VERSION.SDK_INT < 30) {
            toast("Pilih area layar membutuhkan Android 11 ke atas. Gunakan fitur Gallery.")
            return
        }
        setOverlaysVisible(false)
        handler.postDelayed({
            svc.captureScreen { bmp ->
                setOverlaysVisible(true)
                if (bmp == null) {
                    toast("Gagal mengambil tangkapan layar")
                } else {
                    showSelection(bmp, mode)
                }
            }
        }, 250)
    }

    private fun makeButton(text: String, bg: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(Color.WHITE)
        t.textSize = 14f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(20), dp(12), dp(20), dp(12))
        t.background = getDrawable(bg)
        return t
    }

    private fun showSelection(shot: Bitmap, mode: String) {
        removeSelection()
        val root = FrameLayout(this)
        val sv = SelectionView(this, shot)
        root.addView(sv, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val hint = TextView(this)
        hint.text = "Geser atau tarik bingkai ke area yang ingin dicari"
        hint.setTextColor(Color.WHITE)
        hint.textSize = 13f
        hint.setPadding(dp(16), dp(8), dp(16), dp(8))
        hint.background = getDrawable(R.drawable.bg_dock)
        val hp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        hp.topMargin = dp(56)
        root.addView(hint, hp)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER
        bar.setPadding(dp(10), dp(8), dp(10), dp(8))
        bar.background = getDrawable(R.drawable.bg_dock)

        val cancel = makeButton("Batal", R.drawable.bg_btn_outline)
        val go = makeButton(if (mode == "translate") "Terjemahkan" else "Cari Google", R.drawable.bg_btn)
        val cp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        cp.rightMargin = dp(8)
        bar.addView(cancel, cp)
        bar.addView(go)
        val bp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        bp.bottomMargin = dp(64)
        root.addView(bar, bp)

        cancel.setOnClickListener { removeSelection() }
        go.setOnClickListener {
            val crop = sv.cropSelection()
            removeSelection()
            if (crop == null) toast("Area terlalu kecil") else processBitmap(crop, mode)
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(root, lp)
        selection = root
    }

    private fun removeSelection() {
        selection?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        selection = null
    }

    // ------------------------------------------------------------------ OCR + hasil

    private fun handleImage(path: String) {
        val bmp = BitmapFactory.decodeFile(path)
        if (bmp == null) {
            toast("Gagal membaca gambar")
            return
        }
        processBitmap(bmp, "search")
    }

    private fun processBitmap(bmp: Bitmap, mode: String) {
        toast("Membaca teks…")
        OcrHelper.recognize(bmp) { text ->
            if (text.isNullOrBlank()) {
                toast("Teks tidak terdeteksi di area tersebut")
            } else {
                openResult(text, mode)
            }
        }
    }

    private fun openResult(text: String, mode: String) {
        val q = text.replace(Regex("\\s+"), " ").trim().take(400)
        val enc = URLEncoder.encode(q, "UTF-8")
        val title: String
        val url: String
        if (mode == "translate") {
            title = "Terjemahan"
            url = "https://translate.google.com/?sl=auto&tl=id&text=$enc&op=translate"
        } else {
            title = "Google Search"
            url = "https://www.google.com/search?q=$enc"
        }
        result?.close()
        val rw = ResultWindow(this, wm, overlayType, screenSize(), Prefs.panelPct) { result = null }
        result = rw
        rw.show(title, url)
    }
}
