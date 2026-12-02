package com.floatingchan.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/** Penyimpanan pengaturan sederhana (SharedPreferences). */
object Prefs {
    const val DEFAULT_COLOR = "#38BDF8"

    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) {
            sp = ctx.applicationContext.getSharedPreferences("floating_chan", Context.MODE_PRIVATE)
        }
    }

    private fun p(): SharedPreferences = sp!!
    private fun getI(k: String, d: Int) = p().getInt(k, d)
    private fun putI(k: String, v: Int) = p().edit().putInt(k, v).apply()
    private fun getB(k: String, d: Boolean) = p().getBoolean(k, d)
    private fun putB(k: String, v: Boolean) = p().edit().putBoolean(k, v).apply()

    /** 0 = lingkaran, 1 = kotak, 2 = bulat (rounded square), 3 = segitiga */
    var shape: Int
        get() = getI("shape", 0)
        set(v) = putI("shape", v)

    var colorHex: String
        get() = p().getString("color", DEFAULT_COLOR) ?: DEFAULT_COLOR
        set(v) = p().edit().putString("color", v).apply()

    val colorInt: Int
        get() = try {
            Color.parseColor(colorHex)
        } catch (e: Exception) {
            Color.parseColor(DEFAULT_COLOR)
        }

    /** Transparansi bubble 10..100 (%) */
    var alphaPct: Int
        get() = getI("alpha", 100)
        set(v) = putI("alpha", v)

    /** Skala ukuran bubble 20..150 (%) */
    var scalePct: Int
        get() = getI("scale", 100)
        set(v) = putI("scale", v)

    /** Ukuran ikon menu 10..30 (dp) */
    var menuDp: Int
        get() = getI("menu_dp", 22)
        set(v) = putI("menu_dp", v)

    var showLabels: Boolean
        get() = getB("labels", false)
        set(v) = putB("labels", v)

    /** Skala panel floating window 50..100 (%) */
    var panelPct: Int
        get() = getI("panel", 100)
        set(v) = putI("panel", v)

    /** Jarak tepi dalam dp, negatif = sebagian bubble tersembunyi di tepi layar */
    var edgeDp: Int
        get() = getI("edge", 0)
        set(v) = putI("edge", v)

    var featSearch: Boolean
        get() = getB("f_search", true)
        set(v) = putB("f_search", v)

    var featTranslate: Boolean
        get() = getB("f_translate", true)
        set(v) = putB("f_translate", v)

    var featGallery: Boolean
        get() = getB("f_gallery", true)
        set(v) = putB("f_gallery", v)

    var bubbleX: Int
        get() = getI("bx", Int.MIN_VALUE)
        set(v) = putI("bx", v)

    var bubbleY: Int
        get() = getI("by", -1)
        set(v) = putI("by", v)
}
