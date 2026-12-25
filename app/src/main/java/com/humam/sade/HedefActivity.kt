package com.humam.sade

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Yıl hedefleri: niçin yaratıldım, bu yıl kim olmak istiyorum, kulluğun dalları; kitap ve hatmi güne indirme, yapay zekâyla bölme */
class HedefActivity : BaseActivity() {
    private lateinit var bahce: BahceView
    private lateinit var sv: ScrollView
    private var acik = ""
    private var bekle = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val v = Vakit.simdi(); sahneZemin(v)
        bahce = BahceView(this).apply { Avlu.donat(this); goster(v); derin = .7f }; sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true }
        setContentView(FrameLayout(this).apply { addView(bahce, FrameLayout.LayoutParams(-1, -1)); addView(sv, FrameLayout.LayoutParams(-1, -1)) }); ciz()
    }
    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has); if (!has || !bekle) return
        val s = YapayZeka.clip(this); if (Hedef.cevapMi(s)) { bekle = false; onizle(s) }
    }

    private fun yazdir(t: String, cur: String, ornek: String, f: (String) -> Unit) {
        val et = styleField(EditText(this)).apply { setText(cur); setSelection(cur.length); hint = ornek; minLines = 2; gravity = Gravity.TOP or Gravity.START; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        Pencere(this).setTitle(t).setView(fieldBox(et)).setNegativeButton("Vazgeç", null).setPositiveButton("Kaydet") { _, _ -> f(et.text.toString().trim()); ciz() }.show()
    }

    private fun ciz() {
        val y = sv.scrollY; sv.removeAllViews(); val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(6), dp(24), dp(40)) }
        c.addView(hz("‹ Geri", 15f, Hz.SOFT).apply { minHeight = dp(46); minWidth = dp(72); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { finish() } }, LinearLayout.LayoutParams(-2, -2))
        c.addView(hz("${Hedef.yil()}", 46f, Hz.INK, true)); val x = Huzur.KAPI.first { it.sure == 51 }
        c.addView(hzAr(x.ar, 24f).apply { gravity = Gravity.RIGHT; setPadding(0, dp(8), 0, dp(2)) }, LinearLayout.LayoutParams(-1, -2)); c.addView(hz(x.meal, 18f, Hz.INK, true)); c.addView(hz("${x.kaynak} · meâlen", 13.5f, Hz.SOFT))
        bas(c, "Bu yıl nasıl bir kul olmak istiyorum?")
        val s = Hedef.cumle; c.addView(hz(s.ifEmpty { "Dokun, tek cümleyle yaz" }, 23f, if (s.isEmpty()) Hz.SOFT else Hz.INK, true).apply { setPadding(0, dp(4), 0, dp(6)); setOnClickListener { buzz(); yazdir("Bu yıl nasıl bir kul olmak istiyorum?", s, "ör. Sözü az, Kur'an'ı çok, evinde huzurlu bir kul") { Hedef.cumle = it } } })

        bas(c, "Kulluğumun dalları")
        c.addView(hz("Hepsini doldurma. En çok üç dal seç; az ama devamlı.", 14.5f, Hz.SOFT).apply { setPadding(0, 0, 0, dp(8)) })
        for (d in Hedef.DALLAR) dal(c, d)
        if (Hedef.dolu().size > 3) c.addView(hz("${Hedef.dolu().size} dal birden ağır gelebilir. Bu ay hangileri beklesin?", 14.5f, Hz.ALTIN).apply { setPadding(0, dp(10), 0, 0) })

        bas(c, "Güne indir")
        val (hi, hs) = Hedef.gunler()
        val k = Hedef.sayi("kitap", 5); val sf = Hedef.sayi("sayfa", 250); sayac(c, "Bu yıl kitap", k, 1, 60, "kitap", 1); sayac(c, "Bir kitap, sayfa", sf, 50, 900, "sayfa", 50)
        val (n, pay) = Hedef.bol(k * sf, hi, hs); sonuc(c, "Hafta içi $n, hafta sonu ${n * 2} sayfa." + (if (pay > 0) " $pay hafta pay kalır." else ""), "Günlük kitap hedefim olsun: $n sayfa") { Yol.setFlag("kitap", true); Yol.setNum("kitapGoal", n) }
        val h = Hedef.sayi("hatim", 1); sayac(c, "Bu yıl hatim", h, 1, 24, "hatim", 1)
        val (m, pay2) = Hedef.bol(h * 604, hi, hs); sonuc(c, "Hafta içi $m, hafta sonu ${m * 2} sayfa Kur'an." + (if (pay2 > 0) " $pay2 hafta pay kalır." else ""), "Günlük Kur'an hedefim olsun: $m sayfa") { Yol.setFlag("kuran", true); Yol.setNum("hatimEnd", 0); Yol.setNum("kuranGoal", m) }

        if (Hedef.dolu().any { it.k != "nefs" }) {
            bas(c, "Yapay zekâ bölsün")
            c.addView(hz("Hedeflerini bu aya ve bu haftaya böler. Komut kopyalanır, kendi yapay zekâ uygulamanda açılır; cevabı kopyalayıp dönünce buraya gelir. \"Nefsim\" hiç gönderilmez.", 14.5f, Hz.SOFT))
            satir(c, "Komutu hazırla ve aç") { YapayZeka.with(this) { p -> bekle = true; YapayZeka.open(this, p, Hedef.komut()) } }
            satir(c, "Kopyaladığım cevabı al") { val t = YapayZeka.clip(this); if (Hedef.cevapMi(t)) onizle(t) else toast("Kopyalanan metin bir hedef planı değil") }
        }
        sv.addView(c); sv.post { sv.scrollTo(0, y) }
    }
    private fun cizgi(c: LinearLayout) = c.addView(View(this).apply { setBackgroundColor(Hz.CIZGI) }, LinearLayout.LayoutParams(-1, dp(1)))
    private fun bas(c: LinearLayout, t: String) = c.addView(hz(t, 15.5f, Hz.ALTIN).apply { setPadding(0, dp(30), 0, dp(6)) })
    private fun satir(c: LinearLayout, t: String, f: () -> Unit) { c.addView(hz("$t  ›", 18f, Hz.INK, true).apply { minHeight = dp(52); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); f() } }); cizgi(c) }

    private fun dal(c: LinearLayout, d: Hedef.Dal) {
        val y = Hedef.al(d.k, "yil"); cizgi(c)
        c.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(13), 0, dp(13)); addView(hz(d.ad, 21f, Hz.INK, true)); addView(hz(y.ifEmpty { d.alt }, 15.5f, if (y.isEmpty()) Hz.SOFT else Hz.INK).apply { setPadding(0, dp(2), 0, 0) })
            setOnClickListener { buzz(); if (y.isEmpty()) yazdir(d.ad, "", "ör. ${d.yil}") { v -> Hedef.koy(d.k, "yil", v); acik = d.k } else { acik = if (acik == d.k) "" else d.k; ciz() } } })
        if (acik != d.k || y.isEmpty()) return
        for ((kat, ad, or) in listOf(Triple("yil", "Yıl", d.yil), Triple("ay", "Bu ay", d.ay), Triple("hafta", "Bu hafta", d.hafta))) { val v = Hedef.al(d.k, kat)
            c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(48); setPadding(dp(14), dp(4), 0, dp(4)); addView(hz(ad, 14.5f, Hz.ALTIN), LinearLayout.LayoutParams(dp(80), -2)); addView(hz(v.ifEmpty { "ör. $or" }, 16.5f, if (v.isEmpty()) Hz.SOFT else Hz.INK, true), LinearLayout.LayoutParams(0, -2, 1f))
                setOnClickListener { buzz(); yazdir("${d.ad} · $ad", v, "ör. $or") { t -> Hedef.koy(d.k, kat, t) } } }) }
        val hft = Hedef.al(d.k, "hafta"); if (hft.isNotEmpty()) c.addView(hz("Bugünün niyeti yap", 15f, Hz.ALTIN).apply { setPadding(dp(14), dp(8), 0, dp(14)); minHeight = dp(46); setOnClickListener { buzz(); Yol.edit { it.put("niyet", hft) }; toast("Bugünün niyeti: $hft") } })
    }
    private fun sayac(c: LinearLayout, t: String, v: Int, mn: Int, mx: Int, k: String, ad: Int) = c.addView(LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5)); addView(hz(t, 16.5f), LinearLayout.LayoutParams(0, -2, 1f))
        fun b(s: String, d: Int) = addView(hz(s, 22f).apply { gravity = Gravity.CENTER; contentDescription = "$t ${if (d < 0) "azalt" else "artır"}"; background = KartPage.round(context, 22, 0, Hz.KENAR); setOnClickListener { buzz(); Hedef.sayiKoy(k, (v + d).coerceIn(mn, mx)); ciz() } }, LinearLayout.LayoutParams(dp(44), dp(44)))
        b("−", -ad); addView(hz("$v", 21f, Hz.INK, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(64), -2)); b("+", ad) })
    private fun sonuc(c: LinearLayout, t: String, tus: String, f: () -> Unit) { c.addView(hz(t, 19f, Hz.INK, true).apply { setPadding(0, dp(8), 0, 0) }); c.addView(hz(tus, 15.5f, Hz.ALTIN).apply { minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { buzz(); f(); toast("Ayarlandı") } }); cizgi(c) }

    private fun onizle(s: String) {
        val m = Hedef.coz(s)
        Pencere(this).setTitle("Böyle olsun mu?").setMessage(m.entries.joinToString("\n\n") { (k, v) -> "${Hedef.DALLAR.first { it.k == k }.ad}\nBu ay: ${v.first}" + if (v.second.isNotEmpty()) "\nBu hafta: ${v.second}" else "" })
            .setNegativeButton("Vazgeç", null).setPositiveButton("Kaydet") { _, _ -> for ((k, v) in m) { Hedef.koy(k, "ay", v.first); if (v.second.isNotEmpty()) Hedef.koy(k, "hafta", v.second) }; ciz() }.show()
    }
}
