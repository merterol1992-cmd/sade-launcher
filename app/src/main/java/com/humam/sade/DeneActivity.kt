package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Bekleme ekranını deneyerek öğrenmek: gerçeğinin sade bir örneği. İzin istemez, hiçbir sayaca yazmaz.
 * Üç an: dur (5 sn) → vazgeç ya da daireye dokun → süre seç. Her dokunuşta ne olduğu tek cümleyle söylenir.
 */
class DeneActivity : BaseActivity() {
    companion object { fun open(a: Activity) = a.startActivity(Intent(a, DeneActivity::class.java)) }
    private lateinit var col: LinearLayout
    private var kalan = 5; private var iki = 0      // iki: 1 vazgeçmeyi gördü, 2 devam etmeyi gördü (bit)
    private val h = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate(b: Bundle?) { super.onCreate(b)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(28), dp(24), dp(28)) }
        setContentView(col); dur() }
    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun yazi(t: String, s: Float, c: Int = Look.fg, ust: Int = 0) = label(t, s, c).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.22f); setPadding(0, dp(ust), 0, 0) }
    private fun dugme(t: String, dolu: Boolean, f: () -> Unit) = label(t, 19f, if (dolu) Look.bg else Look.fg).apply { gravity = Gravity.CENTER; minHeight = dp(58)
        background = if (dolu) KartPage.round(this@DeneActivity, 18, Look.accent) else KartPage.round(this@DeneActivity, 18, Look.card, Look.cardStroke); setOnClickListener { buzz(); f() } }
    private fun ekle(v: View, ust: Int = 0) = col.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ust) })
    /** Anlatan kutu: ne olduğunu ve ne yapacağını söyler */
    private fun kutu(t: String) = yazi(t, 16.5f).apply { setPadding(dp(16), dp(14), dp(16), dp(14)); background = KartPage.round(this@DeneActivity, 16, KartPage.soft(Look.accent, 28), Look.accent); announceForAccessibility(text) }
    private fun bas(ad: String) { h.removeCallbacksAndMessages(null); col.removeAllViews(); ekle(yazi("DENEME", 12f, Look.gray)); ekle(yazi(ad, 28f).apply { typeface = Look.thin }, 4) }

    private fun dur() { bas("Instagram"); kalan = 5
        val k = kutu("Bir uygulamayı açtın diyelim. Önce karşına bu ekran gelir. Birkaç saniye dur."); ekle(k, 14)
        val halka = Halka(this); val sayi = yazi("$kalan", 54f).apply { typeface = Look.thin }
        val orta = FrameLayout(this).apply { addView(halka, FrameLayout.LayoutParams(-1, -1)); addView(sayi, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)); contentDescription = Dil.t("Devam etmek için daire") }
        col.addView(orta, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10); bottomMargin = dp(10) })
        orta.setOnClickListener { buzz(); if (kalan > 0) toast("Önce geri sayım bitsin") else sure() }
        ekle(dugme("Vazgeç", true) { vazgec() })
        fun tik() { sayi.textSize = 54f * Look.scale; sayi.text = "$kalan"; if (kalan > 0) { h.postDelayed({ kalan--; tik() }, 1000) } else { halka.hazir = true; halka.invalidate(); sayi.textSize = 17f * Look.scale; sayi.text = "Devam etmek\niçin dokun"
            k.text = if (iki == 1) "Bu sefer daireye dokun, devam etmeyi gör." else "Şimdi seçim senin. İşin yoksa “Vazgeç”. Gerçekten gerekiyorsa daireye dokun." } }
        tik() }

    private fun vazgec() { iki = iki or 1; bas("Vazgeçtin"); col.addView(yazi("✓", 64f, Look.areaColor("ibadet")), LinearLayout.LayoutParams(-1, 0, 1f))
        ekle(kutu("İşte bu kadar. Ana ekranına dönersin. Her vazgeçişin sayılır, akşam ne kadar vakit kazandığını görürsün.")); son() }

    private fun sure() { iki = iki or 2; bas("Ne kadar?"); ekle(kutu("Süreyi sen seçersin. Süre dolunca haber verir, uygulamadan çıkarır."), 14)
        col.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f)); for (m in intArrayOf(2, 5, 15)) ekle(dugme("$m dk", false) { secti(m) }, 10); ekle(dugme("Vazgeç", true) { vazgec() }, 18) }

    private fun secti(m: Int) { bas("$m dakikan var"); col.addView(yazi("$m:00", 60f, Look.accent).apply { typeface = Look.thin }, LinearLayout.LayoutParams(-1, 0, 1f))
        ekle(kutu("Uygulama açılır, süren sayılır. $m dakika sonra bu ekran yine gelir ve yeniden seçersin.")); son() }

    private fun son() { if (iki != 3) ekle(dugme(if (iki == 1) "Devam etmeyi de göster" else "Vazgeçmeyi de göster", false) { dur() }, 16)
        ekle(dugme("Anladım", true) { Db.setFlag("denendi", true); setResult(RESULT_OK); finish() }, 12) }

    private class Halka(a: Activity) : View(a) { var hazir = false; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = a.resources.displayMetrics.density; private val renk = Look.areaColor("ibadet")
        override fun onDraw(c: Canvas) { val m = minOf(width / 2f, height / 2f, 112 * d) - 4 * d; val r = if (hazir) m * .86f else m * (.66f + .16f * kotlin.math.sin(android.os.SystemClock.uptimeMillis() / 1270.0).toFloat())
            p.color = renk; p.style = Paint.Style.STROKE; p.strokeWidth = d; p.alpha = 50; c.drawCircle(width / 2f, height / 2f, m, p); p.style = Paint.Style.FILL; p.alpha = if (hazir) 70 else 34; c.drawCircle(width / 2f, height / 2f, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; p.alpha = 210; c.drawCircle(width / 2f, height / 2f, r, p); if (!hazir && android.animation.ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(33) } }
}
