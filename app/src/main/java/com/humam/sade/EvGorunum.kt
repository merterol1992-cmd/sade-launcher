package com.humam.sade

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Kurulumda "Ana ekranın nasıl görünsün?": üstte kişinin kendi uygulamalarıyla küçük bir önizleme, altında üç diziliş ve ekranda başka ne duracağı.
 * Başlangıç en sade hâldir; seçilmeyen hiçbir şey ilk gün ekranda belirmez.
 */
object EvGorunum {
    class Stil(val ad: String, val alt: String, val dizilis: Int, val simge: Int)
    val STILLER = listOf(Stil("Yalnız adlar", "Önerilen. En sade hâli: renkli simge yok.", 2, 2), Stil("Simgeler", "Alıştığın gibi: küçük simgeler, altında adları.", 1, 1), Stil("Kartlar", "Büyük kutular; altında bugünkü durumu yazar.", 0, 1))
    private const val SECILDI = "evSecildi"
    val secildi: Boolean get() = Db.flag(SECILDI)
    /** İlk kez gelindi: en sade hâl; önceki seçime dokunulmaz */
    fun basla() { if (secildi) return; Db.setFlag(SECILDI, true); sec(STILLER[0]); Ev.setAcik("vakit", true); Ev.setAcik("gorev", true); Ev.setAcik("soz", false) }
    fun sec(s: Stil) { Db.favStyleRaw = s.dizilis; Db.setFlagInt("iconMode", s.simge) }
    fun secili(): Int = STILLER.indexOfFirst { it.dizilis == Look.favStyle }.coerceAtLeast(0)

    private fun kutu(on: Boolean, r: Int, a: Activity) = GradientDrawable().apply { cornerRadius = a.dp(r).toFloat(); setColor(if (on) Look.card else 0); setStroke(a.dp(if (on) 2 else 1), if (on) Look.accent else Look.dim) }

    /** Seçenekler üstte, örnek altında: dokununca değişen hep gözün önünde, tek ekran */
    fun sayfa(a: Activity, l: List<AppEntry>): View = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
        fun sira(n: Int, hap: (Int) -> View) = addView(LinearLayout(a).apply { isBaselineAligned = false; for (i in 0 until n) addView(hap(i), LinearLayout.LayoutParams(0, a.dp(50), 1f).apply { if (i > 0) leftMargin = a.dp(8) }) }, LinearLayout.LayoutParams(-1, -2))
        fun hap(t: String, on: Boolean, b: Float, f: () -> Unit) = a.label(t, b, if (on) Look.fg else Look.gray).apply { gravity = Gravity.CENTER; maxLines = 2; setPadding(a.dp(6), 0, a.dp(6), 0); background = kutu(on, 14, a); isSelected = on; setOnClickListener { a.buzz(); f() } }
        fun ciz() { removeAllViews(); val c = secili()
            sira(STILLER.size) { i -> hap(STILLER[i].ad, i == c, 15f) { sec(STILLER[i]); ciz() } }
            addView(a.label(STILLER[c].alt, 14f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, a.dp(10)) }, LinearLayout.LayoutParams(-1, -2))
            addView(onizleme(a, l), LinearLayout.LayoutParams(a.dp(216), a.dp(290)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(a.label("Başka ne dursun?", 14f, Look.accent).apply { setPadding(0, a.dp(14), 0, a.dp(8)) })
            val ek = listOf("vakit" to "Namaz vakti", "gorev" to "Görev", "soz" to "Ayet ve söz")
            sira(ek.size) { i -> val on = Ev.acik(ek[i].first); hap((if (on) "✓ " else "") + ek[i].second, on, 13.5f) { Ev.setAcik(ek[i].first, !on); ciz() } } }
        ciz() }

    /** Ana ekranın küçültülmüş hâli; dokunulmaz, yalnız gösterir */
    fun onizleme(a: Activity, apps: List<AppEntry>): View = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(12)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val cer = GradientDrawable().apply { cornerRadius = a.dp(22).toFloat(); setColor(if (Db.theme >= 7) 0 else Look.bg); setStroke(a.dp(2), Look.dim) }; val r = a.dp(22).toFloat()
        background = if (Look.bahce) LayerDrawable(arrayOf(roundWall(BahceZemin.ornek(a), r), cer)) else if (Db.theme == 7) LayerDrawable(arrayOf(roundWall(Wall.preview(a, Wall.preset), r), cer)) else cer
        fun yazi(t: String, b: Float, c: Int = Look.fg) = a.label(t, b, c).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        addView(yazi("09:24", 32f).apply { typeface = Look.thin })
        if (Ev.acik("vakit")) addView(yazi("İkindi 15:24", 11f))
        if (Ev.acik("gorev")) addView(yazi("○  Markete uğra", 11f).apply { setPadding(a.dp(8), a.dp(6), a.dp(8), a.dp(6)); background = a.cardBg(8) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(6) })
        addView(View(a), LinearLayout.LayoutParams(-1, 0, 1f))
        val l = apps.ifEmpty { null }?.map { it.label to it } ?: listOf("Telefon", "Mesajlar", "Harita", "Takvim").map { it to null }
        fun simge(x: AppEntry?, ad: String, s: Int): View = (if (Look.icons) x?.let { Apps.icon(a, it) } else null)?.let { d -> ImageView(a).apply { setImageDrawable(Look.styleIcon(d)) } } ?: yazi(ad.take(1), s * .45f).apply { gravity = Gravity.CENTER; background = a.cardBg(s / 3) }
        when (Look.favStyle) {
            2 -> l.take(5).forEach { (ad, _) -> addView(yazi(ad, 15f).apply { setPadding(a.dp(4), a.dp(4), 0, a.dp(4)) }) }
            1 -> l.take(8).chunked(4).forEach { s -> addView(LinearLayout(a).apply { for (i in 0 until 4) { val x = s.getOrNull(i); addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                if (x != null) { addView(simge(x.second, x.first, 30), LinearLayout.LayoutParams(a.dp(30), a.dp(30))); addView(yazi(x.first, 8f).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(3), 0, 0) }) } }, LinearLayout.LayoutParams(0, -2, 1f)) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(8) }) }
            else -> l.take(4).chunked(2).forEach { s -> addView(LinearLayout(a).apply { for (i in 0 until 2) { val x = s.getOrNull(i); addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
                if (x != null) { setPadding(a.dp(8), a.dp(7), a.dp(8), a.dp(7)); background = a.cardBg(10); addView(simge(x.second, x.first, 20), LinearLayout.LayoutParams(a.dp(20), a.dp(20))); addView(yazi(x.first, 11f).apply { setPadding(0, a.dp(4), 0, 0) }); addView(yazi("açık", 8f, Look.gray)) } },
                LinearLayout.LayoutParams(0, -2, 1f).apply { if (i == 1) leftMargin = a.dp(6) }) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(6) }) }
        }
        addView(View(a), LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = a.dp(5) })
        if (Ev.acik("soz")) addView(a.label("Günün ayeti, hadisi ya da sözü", 10.5f).apply { setPadding(a.dp(9), a.dp(6), a.dp(9), a.dp(6)); background = a.cardBg(10) }, LinearLayout.LayoutParams(-1, -2))
        addView(yazi("Uygulamalar için yukarı çek", 8.5f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, 0) }) }
}
