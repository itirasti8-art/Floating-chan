package com.floatingchan.app

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var overlayText: TextView
    private lateinit var colorPreview: View
    private lateinit var hexInput: EditText

    private val chipIds = intArrayOf(R.id.chip0, R.id.chip1, R.id.chip2, R.id.chip3)
    private val presets = listOf(
        "#38BDF8", "#F472B6", "#EC4899", "#A78BFA",
        "#4C1D95", "#FBBF24", "#E11D48", "#FFFFFF"
    )
    private var minimized = false
    private var maximized = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun notifyService() { OverlayService.instance?.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_main)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        setupWindowControls()
        setupStatus()
        setupShapes()
        setupColor()
        setupSliders()
        setupFeatures()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    // ------------------------------------------------------------ window controls

    private fun setupWindowControls() {
        val root = findViewById<View>(R.id.root)
        val card = findViewById<View>(R.id.card)
        val scroll = findViewById<View>(R.id.scroll)

        findViewById<View>(R.id.btnMin).setOnClickListener {
            minimized = !minimized
            scroll.visibility = if (minimized) View.GONE else View.VISIBLE
            val lp = card.layoutParams as LinearLayout.LayoutParams
            if (minimized) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.weight = 0f
            } else {
                lp.height = 0
                lp.weight = 1f
            }
            card.layoutParams = lp
        }
        findViewById<View>(R.id.btnMax).setOnClickListener {
            maximized = !maximized
            val p = if (maximized) 0 else dp(12)
            root.setPadding(p, p, p, p)
            if (minimized) findViewById<View>(R.id.btnMin).performClick()
        }
        findViewById<View>(R.id.btnClose).setOnClickListener { finish() }
    }

    // ------------------------------------------------------------ status + bubble

    private fun setupStatus() {
        statusDot = findViewById(R.id.statusDot)
        statusText = findViewById(R.id.statusText)
        overlayText = findViewById(R.id.overlayText)

        findViewById<View>(R.id.btnAccess).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (e: Exception) {
                toast("Tidak bisa membuka pengaturan aksesibilitas")
            }
        }
        findViewById<View>(R.id.btnShow).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                toast("Izinkan \"Tampil di atas aplikasi lain\" untuk Floating Chan")
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
                return@setOnClickListener
            }
            if (!isAccessibilityOn()) {
                toast("Aksesibilitas belum aktif: Search/Translate butuh ini")
            }
            OverlayService.start(this, OverlayService.ACTION_SHOW)
        }
        findViewById<View>(R.id.btnHide).setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
        }
    }

    private fun isAccessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(this, ChanAccessibilityService::class.java)
        val sp = TextUtils.SimpleStringSplitter(':')
        sp.setString(enabled)
        while (sp.hasNext()) {
            val cn = ComponentName.unflattenFromString(sp.next())
            if (cn != null && cn == me) return true
        }
        return false
    }

    private fun updateStatus() {
        val on = isAccessibilityOn()
        (statusDot.background.mutate() as GradientDrawable)
            .setColor(Color.parseColor(if (on) "#4ADE80" else "#F87171"))
        statusText.text = if (on) "Floating Chan Service: AKTIF" else "Floating Chan Service: NONAKTIF"
        overlayText.text = if (Settings.canDrawOverlays(this))
            "Izin overlay: sudah diberikan" else "Izin overlay: belum diberikan"
    }

    // ------------------------------------------------------------ shape + color

    private fun setupShapes() {
        chipIds.forEachIndexed { i, id ->
            findViewById<BubbleView>(id).setOnClickListener {
                Prefs.shape = i
                refreshChips()
                notifyService()
            }
        }
        refreshChips()
    }

    private fun refreshChips() {
        chipIds.forEachIndexed { i, id ->
            val v = findViewById<BubbleView>(id)
            v.shape = i
            v.fillColor = Prefs.colorInt
            v.highlighted = (Prefs.shape == i)
        }
    }

    private fun normalizeHex(input: String): String? {
        var s = input.trim()
        if (!s.startsWith("#")) s = "#$s"
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(s)) s.uppercase() else null
    }

    private fun applyColor(hex: String) {
        val norm = normalizeHex(hex)
        if (norm == null) {
            toast("Kode hex tidak valid, contoh: #38BDF8")
            return
        }
        Prefs.colorHex = norm
        hexInput.setText(norm)
        hexInput.setSelection(hexInput.text.length)
        (colorPreview.background.mutate() as GradientDrawable).setColor(Color.parseColor(norm))
        refreshChips()
        notifyService()
    }

    private fun setupColor() {
        colorPreview = findViewById(R.id.colorPreview)
        hexInput = findViewById(R.id.hexInput)
        hexInput.setText(Prefs.colorHex)
        (colorPreview.background.mutate() as GradientDrawable).setColor(Prefs.colorInt)

        hexInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                applyColor(hexInput.text.toString())
                true
            } else false
        }
        findViewById<View>(R.id.btnReset).setOnClickListener { applyColor(Prefs.DEFAULT_COLOR) }

        val row = findViewById<LinearLayout>(R.id.presetRow)
        for (hex in presets) {
            val b = BubbleView(this)
            b.shape = 0
            b.fillColor = Color.parseColor(hex)
            val lp = LinearLayout.LayoutParams(dp(40), dp(40))
            lp.rightMargin = dp(6)
            b.layoutParams = lp
            b.setOnClickListener { applyColor(hex) }
            row.addView(b)
        }
    }

    // ------------------------------------------------------------ sliders + switches

    private fun addSlider(
        container: LinearLayout, title: String, min: Int, max: Int, cur: Int,
        fmt: (Int) -> String, onChange: (Int) -> Unit
    ) {
        val v = layoutInflater.inflate(R.layout.item_slider, container, false)
        val titleTv = v.findViewById<TextView>(R.id.sliderTitle)
        val valueTv = v.findViewById<TextView>(R.id.sliderValue)
        val sb = v.findViewById<SeekBar>(R.id.sliderSeek)
        titleTv.text = title
        sb.max = max - min
        sb.progress = cur.coerceIn(min, max) - min
        valueTv.text = fmt(cur.coerceIn(min, max))
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val x = progress + min
                valueTv.text = fmt(x)
                if (fromUser) onChange(x)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        container.addView(v)
    }

    private fun addSwitch(
        container: LinearLayout, icon: Int, title: String, checked: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val v = layoutInflater.inflate(R.layout.item_switch, container, false)
        v.findViewById<ImageView>(R.id.swIcon).setImageResource(icon)
        v.findViewById<TextView>(R.id.swTitle).text = title
        val sw = v.findViewById<Switch>(R.id.swSwitch)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        container.addView(v)
    }

    private fun setupSliders() {
        val c = findViewById<LinearLayout>(R.id.sliderContainer)
        addSlider(c, "Transparansi", 10, 100, Prefs.alphaPct, { "$it%" }) {
            Prefs.alphaPct = it; notifyService()
        }
        addSlider(c, "Skala ukuran bubble", 20, 150, Prefs.scalePct, { "$it%" }) {
            Prefs.scalePct = it; notifyService()
        }
        addSlider(c, "Ukuran menu (ikon)", 10, 30, Prefs.menuDp, { "${it}dp" }) {
            Prefs.menuDp = it; notifyService()
        }
        addSwitch(c, R.drawable.ic_star, "Tampilkan nama fitur di menu", Prefs.showLabels) {
            Prefs.showLabels = it; notifyService()
        }
        addSlider(c, "Ukuran panel", 50, 100, Prefs.panelPct, { "$it%" }) {
            Prefs.panelPct = it
        }
        addSlider(c, "Jarak tepi (negatif = sebagian bubble tersembunyi)", -20, 40, Prefs.edgeDp, { "${it}dp" }) {
            Prefs.edgeDp = it; notifyService()
        }
    }

    private fun setupFeatures() {
        val c = findViewById<LinearLayout>(R.id.featureContainer)
        addSwitch(c, R.drawable.ic_search, "Google Search", Prefs.featSearch) {
            Prefs.featSearch = it; notifyService()
        }
        addSwitch(c, R.drawable.ic_translate, "Translate", Prefs.featTranslate) {
            Prefs.featTranslate = it; notifyService()
        }
        addSwitch(c, R.drawable.ic_gallery, "Gallery", Prefs.featGallery) {
            Prefs.featGallery = it; notifyService()
        }
    }
}
