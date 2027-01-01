package com.humam.sade

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Yeni kuranın ilk dakikası: ana ekranın hareketleri gerçek ana ekranda, yaparak öğrenilir. Beş adım: yukarı çek, klasörler ve arama, aşağı çek, yana kaydır, basılı tut.
 * Dokunuşlar alttaki ana ekrana geçer; hareketi yapınca sıradaki adım gelir, "Geç" ile kapanır. Ayarlar › Yardım'dan yeniden açılır.
 */
class IlkDers(private val a: MainActivity, private val bitti: () -> Unit) : FrameLayout(a) {
    companion object {
        const val CEKMECE = "cekmece"; const val KAPANDI = "kapandi"; const val ASAGI = "asagi"; const val SAYFA = "sayfa"
        fun gerekli() = Db.flag("setupDone") && (Koruma.ev || Db.flag("dersIste")) && !Db.flag("evDers")
        /** iste: kişi kendisi açtı; ana ekranı başka uygulama olsa da ders gelir */
        fun bastan(iste: Boolean = true) { Db.setFlag("dersIste", iste); Db.setFlagInt("dersAdim", 0); Db.setFlag("evDers", false) }
        /** "Yukarı çek" satırı: listeyi beş kez kendisi açana kadar ana ekranın altında durur */
        const val CEK = 5
        fun ipucu() = Gestures.action(Gestures.UP) == Gestures.APPS && Db.flagInt("cekN") < CEK
    }
    private class Adim(val baslik: String, val metin: String, val yon: Int, val dugme: String)
    // yön: 1 yukarı, 2 aşağı, 3 yana, 4 basılı tut, 0 parmak yok
    private val adimlar = listOf(
        Adim("Uygulamaların burada", if (Gestures.action(Gestures.UP) == Gestures.APPS) "Parmağını ekranda yukarı çek: bütün uygulamaların açılır. Şimdi dene." else "Alttaki noktalara dokun: bütün uygulamaların açılır. Şimdi dene.", 1, "İleri"),
        Adim("Klasörler ve arama", "Üstteki klasörlere dokun: İletişim, Banka, Alışveriş… Kutuya yazarsan uygulamalar da kişiler de bulunur; kişiyi oradan ararsın.", 0, "İleri"),
        Adim("Bildirimlerin burada", if (Gestures.action(Gestures.DOWN) == Gestures.NOTIF) "Ana ekranda parmağını aşağı çek: bildirimlerin iner." else "Ekranın en üst kenarından aşağı çek: bildirimlerin iner.", 2, "İleri"),
        Adim("Öteki sayfalar", "Sağa ya da sola kaydır: Görevler, Bugün, Kur'an ve ötekiler. Ana ekran tuşu seni buraya döndürür.", 3, "İleri"),
        Adim("Basılı tut", "Uygulamaya basılı tut: günlük süresi, klasörü, neden kapalı olduğu. Boş yere basılı tut: ana ekranı kendine göre düzenle.", 4, "Anladım"))
    private var i = Db.flagInt("dersAdim").coerceIn(0, adimlar.size - 1)
    private val parmak = Parmak(a)
    private val sayac: TextView; private val baslik: TextView; private val metin: TextView; private val ileri: TextView; private val kart: LinearLayout

    init {
        addView(parmak, LayoutParams(-1, -1))
        kart = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(16), a.dp(12), a.dp(8)); isClickable = true
            background = KartPage.round(a, 20, Look.card or (0xFF shl 24), Look.accent); elevation = a.dp(8).toFloat() }
        sayac = a.label("", 13f, Look.gray); baslik = a.label("", 21f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD); setPadding(0, a.dp(4), 0, 0) }
        metin = a.label("", 16f).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(6), a.dp(8), 0) }
        ileri = a.label("", 16f, Look.accent)
        kart.addView(sayac); kart.addView(baslik); kart.addView(metin)
        kart.addView(LinearLayout(a).apply { gravity = Gravity.END
            fun dugme(v: TextView, f: () -> Unit) = addView(v.apply { gravity = Gravity.CENTER; minHeight = a.dp(48); minWidth = a.dp(64); setPadding(a.dp(12), 0, a.dp(12), 0); setOnClickListener { a.buzz(); f() } })
            dugme(a.label("Geç", 16f, Look.gray)) { kapat() }; dugme(ileri) { sonraki() } }, LinearLayout.LayoutParams(-1, -2))
        addView(kart, LayoutParams(-1, -2, Gravity.BOTTOM)); yaz()
    }

    private fun yaz() { val x = adimlar[i]; Db.setFlagInt("dersAdim", i)
        sayac.text = "${i + 1} / ${adimlar.size}"; baslik.text = x.baslik; metin.text = x.metin; ileri.text = x.dugme; parmak.yon = x.yon
        // çekmecede klavye açık: kart en alta iner; ana ekranda alt şerit ve noktalar görünür kalır
        (kart.layoutParams as LayoutParams).apply { leftMargin = a.dp(14); rightMargin = a.dp(14); bottomMargin = a.dp(if (i == 1) 10 else 84) }; kart.requestLayout()
        kart.announceForAccessibility(kart.contentDescription ?: "${baslik.text}. ${metin.text}") }
    private fun git(n: Int) { if (n >= adimlar.size) kapat() else { i = n; yaz(); visibility = View.VISIBLE } }
    private fun sonraki() { if (i == 0) { a.dersListe(true); return }; if (i == 1) { a.dersListe(false); return }; git(i + 1) }
    private fun kapat() { Db.setFlag("evDers", true); Db.setFlag("dersIste", false); parmak.dur(); if (i == 1) { i = 0; a.dersListe(false) }; bitti() }

    /** Ana ekranda bir hareket oldu */
    fun olay(o: String) { if (Db.flag("evDers")) return
        when (o) {
            CEKMECE -> if (i <= 1) git(1) else visibility = View.GONE
            KAPANDI -> if (i == 1) git(2) else visibility = View.VISIBLE
            ASAGI -> if (i == 2) postDelayed({ if (i == 2) git(3) }, 900)
            SAYFA -> if (i == 3) git(4) } }

    override fun onDetachedFromWindow() { parmak.dur(); super.onDetachedFromWindow() }

    /** Hareketi gösteren parmak; dokunuş almaz */
    private class Parmak(a: MainActivity) : View(a) {
        var yon = 0; set(v) { field = v; if (v == 0) dur() else oynat(); invalidate() }
        private var t = .5f; private var an: ValueAnimator? = null; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = a.resources.displayMetrics.density
        private fun oynat() { if (an != null || !ValueAnimator.areAnimatorsEnabled()) return
            an = ValueAnimator.ofFloat(0f, 1f).apply { duration = 1900; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator(); addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() } }
        fun dur() { an?.cancel(); an = null }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); if (yon != 0) oynat() }
        override fun onDraw(c: Canvas) { if (yon == 0) return
            val k = (t / .7f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val s = if (t > .7f) 1f - (t - .7f) / .3f else (t / .12f).coerceAtMost(1f)
            val x0 = width / 2f; val y0 = height * .42f; val yol = 90 * d
            fun nokta(q: Float, r: Float, al: Float) { val x = if (yon == 3) x0 + yol - 2 * yol * q else x0; val y = when (yon) { 1 -> y0 + yol - 2 * yol * q; 2 -> y0 - yol + 2 * yol * q; else -> y0 }
                p.style = Paint.Style.FILL; p.color = Look.accent; p.alpha = (255 * al * s).toInt().coerceIn(0, 255); c.drawCircle(x, y, r, p) }
            if (yon == 4) { nokta(0f, (16 + 22 * k) * d, .22f); nokta(0f, 14 * d, .9f); return }
            for (n in 1..7) nokta((k - n * .045f).coerceAtLeast(0f), (14 - n * 1.2f) * d, .16f)
            nokta(k, 15 * d, .9f) } }
}
