package com.humam.sade

import android.app.Activity
import android.content.Intent
import org.json.JSONObject

/**
 * Yarıda bırakılan iş: kitap, Kur'an, pano ya da kart açıkken ana ekrana dönülürse ana ekranda "Devam et" satırı çıkar.
 * Yalnız en son bırakılan tutulur. Geri tuşuyla bilerek kapatılan ya da × ile kaldırılan görünmez; bir günde kendiliğinden düşer.
 */
object Devam {
    private const val K = "devam"
    private const val OMUR = 24 * 3_600_000L

    fun set(tip: String, ad: String, fn: (JSONObject) -> Unit = {}) =
        Db.setFlagStr(K, JSONObject().put("t", tip).put("n", ad).put("at", System.currentTimeMillis()).also(fn).toString())
    fun clear() { if (Db.flagStr(K).isNotEmpty()) Db.setFlagStr(K, "") }
    fun get(now: Long = System.currentTimeMillis()): JSONObject? =
        runCatching { JSONObject(Db.flagStr(K)) }.getOrNull()?.takeIf { now - it.optLong("at") in 0..OMUR }

    /** Kendi ekranı olanları açar; ana ekranın sayfası olanlar (PDF, Kur'an) için false döner */
    fun open(a: Activity, d: JSONObject): Boolean {
        val i = when (d.optString("t")) {
            "epub" -> Intent(a, EpubActivity::class.java).putExtra(EpubActivity.EXTRA_FILE, d.optString("u"))
            "pano" -> Intent(a, BoardActivity::class.java).putExtra("id", d.optLong("id"))
            "kart" -> Intent(a, KartActivity::class.java).apply {
                if (d.has("id")) putExtra(KartActivity.EXTRA_DECK, d.optLong("id"))
                if (d.optBoolean("rev")) putExtra(KartActivity.EXTRA_REVIEW, true)
            }
            else -> return false
        }
        a.startActivity(i); return true
    }
}

/** Sistem çubuklarını gizler / getirir */
object TamEkran {
    private var old: Pair<android.view.View, android.graphics.drawable.Drawable?>? = null
    /** Kamera şeridi de dahil bütün ekranın zemini: kitabın kâğıt rengi. null: eskisi geri gelir */
    fun paper(a: Activity, color: Int?) {
        val c = a.findViewById<android.view.View>(android.R.id.content) ?: return
        if (color != null) { if (old?.first !== c) old = c to c.background; c.setBackgroundColor(color) }
        else old?.let { (v, d) -> if (v === c) v.background = d; old = null }
    }

    fun set(a: Activity, on: Boolean) { (a as? MainActivity)?.tamEkran(on); if (!on) paper(a, null); runCatching {
        val w = a.window
        // varsayılan kipte çubuklar gizlenince kamera hizası siyah şerit kalıyordu
        if (android.os.Build.VERSION.SDK_INT >= 28) w.attributes = w.attributes.apply { layoutInDisplayCutoutMode =
            if (on) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val c = w.insetsController ?: return
            if (on) { c.hide(android.view.WindowInsets.Type.systemBars()); c.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
            else c.show(android.view.WindowInsets.Type.systemBars())
        } else {
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = if (on) (android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) else 0
        }
    } }

    /** Tam ekranda altta kalan ince satır: sayfa bilgisi ve saat */
    fun mini(a: Activity, color: Int = Look.gray): Pair<android.widget.LinearLayout, android.widget.TextView> {
        val tv = a.label("", 12f, color)
        val row = android.widget.LinearLayout(a).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER; visibility = android.view.View.GONE
            setPadding(a.dp(16), a.dp(3), a.dp(16), a.dp(8)); addView(tv); addView(a.label("  ·  ", 12f, color))
            addView(android.widget.TextClock(a).apply { format24Hour = "HH:mm"; format12Hour = "HH:mm"; textSize = 12f * Look.scale; setTextColor(color); typeface = Look.font })
        }
        return row to tv
    }

    fun tip(a: Activity, t: String = "Çıkmak için ortaya dokun") { if (Db.flagInt("tamTip") < 3) { Db.setFlagInt("tamTip", Db.flagInt("tamTip") + 1); a.toast(t) } }
}
