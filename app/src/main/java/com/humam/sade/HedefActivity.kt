package com.humam.sade

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Bu yılki hedefim: tek cümle, kulluğun dalları (hazır seçenekler ya da kendi sözün), bugün ve bu hafta, hatırlatma; planı kurma PlanYazActivity'de */
class HedefActivity : BaseActivity() {
    private lateinit var bahce: BahceView
    private lateinit var sv: ScrollView
    private var acik = ""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val v = Vakit.simdi(); sahneZemin(v)
        bahce = BahceView(this).apply { Avlu.donat(this); goster(v); derin = .7f }; sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true }
        setContentView(FrameLayout(this).apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(sv, FrameLayout.LayoutParams(-1, -1)) })
    }
    override fun onResume() { super.onResume(); ciz() }

    private fun yazdir(t: String, cur: String, ornek: String, f: (String) -> Unit) {
        val et = styleField(EditText(this)).apply { setText(cur); setSelection(cur.length); hint = Dil.c(ornek); minLines = 2; gravity = Gravity.TOP or Gravity.START; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        Pencere(this).setTitle(t).setView(fieldBox(et)).setNegativeButton("Vazgeç", null).setPositiveButton("Kaydet") { _, _ -> f(et.text.toString().trim()); ciz() }.show()
    }

    private fun ciz() {
        val y = sv.scrollY; sv.removeAllViews(); val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(6), dp(24), dp(40)) }
        c.addView(hz("‹ Geri", 15f, Hz.SOFT).apply { minHeight = dp(46); minWidth = dp(72); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { finish() } }, LinearLayout.LayoutParams(-2, -2))
        c.addView(hz("Bu yılki hedefim", 31f, Hz.INK, true)); c.addView(hz("${Hedef.yil()}", 14.5f, Hz.SOFT))
        val s = Hedef.cumle; c.addView(hz(s.ifEmpty { "Bu yıl nasıl bir kul olmak istiyorum?" }, 22f, if (s.isEmpty()) Hz.SOFT else Hz.INK, true).apply { setPadding(0, dp(12), 0, dp(4)); setOnClickListener { buzz(); yazdir("Bu yıl nasıl bir kul olmak istiyorum?", s, "ör. Sözü az, Kur'an'ı çok, evinde huzurlu bir kul") { Hedef.cumle = it } } })
        if (Hedef.bekleyen() != null) serit(c, "Planın yarım kaldı", "Devam et") { PlanYazActivity.open(this) }

        val hf = Hedef.adimlar("hafta"); val ny = Yol.niyet(Yol.day())
        if (hf.isNotEmpty() || ny.isNotEmpty()) {
            bas(c, "Bugün"); c.addView(hz(ny.ifEmpty { "Tek bir niyet seç" }, 20f, if (ny.isEmpty()) Hz.SOFT else Hz.INK, true).apply { minHeight = dp(44); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); Avlu.niyetSor(this@HedefActivity) { ciz() } } })
            if (hf.isNotEmpty()) { bas(c, "Bu hafta"); c.addView(hz(hf.joinToString("\n") { it.second }, 18f, Hz.INK, true)) }
        }
        bas(c, "En çok üç dal seç; az ama devamlı")
        for (d in Hedef.DALLAR) dal(c, d)
        if (Hedef.dolu().size > 3) c.addView(hz("${Hedef.dolu().size} dal birden ağır gelebilir. Bu ay hangileri beklesin?", 14.5f, Hz.ALTIN).apply { setPadding(0, dp(10), 0, 0) })
        if (Hedef.komutDallari().isNotEmpty()) {
            c.addView(hz("Planımı kur", 17f, android.graphics.Color.rgb(33, 23, 10)).apply { gravity = Gravity.CENTER; typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD); setPadding(dp(20), dp(14), dp(20), dp(14)); background = KartPage.round(context, 28, Hz.ALTIN); setOnClickListener { buzz(); PlanYazActivity.open(context) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
            c.addView(hz("Yapay zekâ hedeflerini vaktine göre bu aya, bu haftaya ve güne böler. Sen görmeden hiçbir şey değişmez.", 14f, Hz.SOFT).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(6)) })
        }
        satir(c, if (Hedef.vakit < 0) "Hatırlatma: kapalı" else "Hatırlatma: ${Hedef.VAKIT[Hedef.vakit]} namazından sonra") {
            choose("Günde bir kez, hangi namazdan sonra?" + if (!Db.hasLocation) "\nVakti bilmem için Ayarlar › Namaz'da konum seçili olmalı." else "", Hedef.VAKIT + "Hatırlatma olmasın") { w -> Hedef.vakit = if (w == 5) -1 else w; ciz() } }

        bas(c, "Güne indir")
        val (hi, hs) = Hedef.gunler()
        val k = Hedef.sayi("kitap", 5); val sf = Hedef.sayi("sayfa", 250); sayac(c, "Bu yıl kitap", k, 1, 60, "kitap", 1); sayac(c, "Bir kitap, sayfa", sf, 50, 900, "sayfa", 50)
        val (n, pay) = Hedef.bol(k * sf, hi, hs); sonuc(c, "Hafta içi $n, hafta sonu ${n * 2} sayfa." + (if (pay > 0) " $pay hafta pay kalır." else ""), "Günlük kitap hedefim olsun: $n sayfa") { Ahiret.ekle("kitap", n) }
        val h = Hedef.sayi("hatim", 1); sayac(c, "Bu yıl hatim", h, 1, 24, "hatim", 1)
        val (m, pay2) = Hedef.bol(h * 604, hi, hs); sonuc(c, "Hafta içi $m, hafta sonu ${m * 2} sayfa Kur'an." + (if (pay2 > 0) " $pay2 hafta pay kalır." else ""), "Günlük Kur'an hedefim olsun: $m sayfa") { Ahiret.ekle("kuran", m) }

        sv.addView(c); sv.post { sv.scrollTo(0, y) }
    }
    private fun cizgi(c: LinearLayout) = c.addView(View(this).apply { setBackgroundColor(Hz.CIZGI) }, LinearLayout.LayoutParams(-1, dp(1)))
    private fun bas(c: LinearLayout, t: String) = c.addView(hz(t, 15.5f, Hz.ALTIN).apply { setPadding(0, dp(30), 0, dp(6)) })
    private fun satir(c: LinearLayout, t: String, f: () -> Unit) { c.addView(hz("$t  ›", 18f, Hz.INK, true).apply { minHeight = dp(52); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); f() } }); cizgi(c) }

    private fun dal(c: LinearLayout, d: Hedef.Dal) {
        val y = Hedef.al(d.k, "yil"); cizgi(c)
        c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(13), 0, dp(13)); addView(hz(d.ad, 21f, Hz.INK, true)); addView(hz(y.ifEmpty { d.alt }, 15.5f, if (y.isEmpty()) Hz.SOFT else Hz.INK).apply { setPadding(0, dp(2), 0, 0) })
            setOnClickListener { buzz(); if (y.isEmpty()) secenek(d) else { acik = if (acik == d.k) "" else d.k; ciz() } } })
        if (acik != d.k || y.isEmpty()) return
        for ((kat, ad, or) in listOf(Triple("yil", "Yıl", d.yil), Triple("ay", "Bu ay", d.ay), Triple("hafta", "Bu hafta", d.hafta))) { val v = Hedef.al(d.k, kat)
            c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(48); setPadding(dp(14), dp(4), 0, dp(4)); addView(hz(ad, 14.5f, Hz.ALTIN), LinearLayout.LayoutParams(dp(80), -2)); addView(hz(v.ifEmpty { "ör. $or" }, 16.5f, if (v.isEmpty()) Hz.SOFT else Hz.INK, true), LinearLayout.LayoutParams(0, -2, 1f))
                setOnClickListener { buzz(); yazdir("${d.ad} · $ad", v, "ör. $or") { t -> Hedef.koy(d.k, kat, t) } } }) }
        c.addView(hz("Hazır seçenekler", 15f, Hz.ALTIN).apply { setPadding(dp(14), dp(8), 0, 0); minHeight = dp(46); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); secenek(d) } })
        val hft = Hedef.al(d.k, "hafta"); if (hft.isNotEmpty()) c.addView(hz("Bugünün niyeti yap", 15f, Hz.ALTIN).apply { setPadding(dp(14), dp(8), 0, dp(14)); minHeight = dp(46); setOnClickListener { buzz(); Yol.edit { it.put("niyet", hft) }; toast("Bugünün niyeti: $hft") } })
    }
    /** Hazır hedefler; seçilince ay ve hafta adımı da gelir, istenirse günlük takibe girer */
    private fun secenek(d: Hedef.Dal) = choose(d.ad, d.sec.map { it.ad } + "Kendim yazayım") { i ->
        val once = Hedef.al(d.k, "yil")
        if (i == d.sec.size) { yazdir(d.ad, once, "ör. ${d.yil}") { v -> Hedef.koy(d.k, "yil", v); acik = d.k }; return@choose }
        val s = d.sec[i]
        fun yaz(ekle: Boolean) {
            for ((kat, v) in listOf("yil" to s.ad, "ay" to s.ay, "hafta" to s.hafta)) { val e = Hedef.al(d.k, kat); Hedef.koy(d.k, kat, if (ekle && e.isNotEmpty()) "$e · $v" else v) }
            acik = d.k; ciz(); val kur = s.kur.filterNot { Hedef.takipte(it) }; if (kur.isEmpty()) return
            Pencere(this).setTitle("Günlük takibe de ekleyeyim mi?").setMessage(kur.joinToString("\n") { Hedef.anlat(it) }).setNegativeButton("Yalnız hedef kalsın", null).setPositiveButton("Ekle") { _, _ -> kur.forEach { Hedef.kur(it) }; toast("Takibe eklendi"); ciz() }.show()
        }
        if (once.isEmpty() || once == s.ad) yaz(false) else if (once.split(" · ").contains(s.ad)) toast("Bu zaten hedefinde") else choose("Önceki hedefin: $once", listOf("Yanına ekle", "Onun yerine koy")) { w -> yaz(w == 0) }
    }
    private fun serit(c: LinearLayout, t: String, tus: String, f: () -> Unit) = c.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = KartPage.round(context, 16, 0x550C1A22, Hz.KENAR); setPadding(dp(16), dp(4), dp(8), dp(4)); addView(hz(t, 16f), LinearLayout.LayoutParams(0, -2, 1f)); addView(hz(tus, 16f, Hz.ALTIN).apply { gravity = Gravity.CENTER; minHeight = dp(46); setPadding(dp(10), 0, dp(10), 0) }); setOnClickListener { buzz(); f() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
    private fun sayac(c: LinearLayout, t: String, v: Int, mn: Int, mx: Int, k: String, ad: Int) = c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)); addView(hz(t, 16.5f), LinearLayout.LayoutParams(0, -2, 1f))
        fun b(s: String, d: Int) = addView(hz(s, 22f).apply { gravity = Gravity.CENTER; contentDescription = Dil.c("$t ${if (d < 0) "azalt" else "artır"}"); background = KartPage.round(context, 22, 0, Hz.KENAR); setOnClickListener { buzz(); Hedef.sayiKoy(k, (v + d).coerceIn(mn, mx)); ciz() } }, LinearLayout.LayoutParams(dp(44), dp(44)))
        b("−", -ad); addView(hz("$v", 21f, Hz.INK, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(64), -2)); b("+", ad) })
    private fun sonuc(c: LinearLayout, t: String, tus: String, f: () -> Unit) { c.addView(hz(t, 19f, Hz.INK, true).apply { setPadding(0, dp(8), 0, 0) }); c.addView(hz(tus, 15.5f, Hz.ALTIN).apply { minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); f(); toast("Ayarlandı") } }); cizgi(c) }
}
