package com.humam.sade

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Kitapta arama: harf büyüklüğü, şapka ve Türkçe harf farkı aranmaz ("islam" = "İslâm", "omer" = "Ömer") */
object PdfAra {
    class Sonuc(val sayfa: Int, val once: String, val soz: String, val sonra: String)
    private const val A = "çğıİiöşüâîûÂÎÛÇĞÖŞÜ’‘“”\n\t"; private const val B = "cgiiiosuaiuaiucgosu''\"\"  "
    /** Harf sayısı değişmez: bulunan yer asıl metinde aynı sıradadır */
    fun sade(s: String): String = buildString(s.length) { for (c in s) { val i = A.indexOf(c); append(if (i >= 0) B[i] else c.lowercaseChar()) } }
    fun bul(metin: String, soz: String, sayfa: Int, kac: Int = 4): List<Sonuc> {
        val q = sade(soz.trim().replace(Regex("\\s+"), " ")); if (q.length < 2) return emptyList()
        val t = metin.replace(Regex("\\s+"), " "); val d = sade(t); val l = ArrayList<Sonuc>(); var i = d.indexOf(q)
        while (i >= 0 && l.size < kac) {
            val s = i + q.length; var b = (i - 38).coerceAtLeast(0); var e = (s + 60).coerceAtMost(t.length)
            if (b > 0) b = t.indexOf(' ', b).let { if (it in 0 until i) it + 1 else i }; if (e < t.length) e = t.lastIndexOf(' ', e).let { if (it > s) it else s }
            l += Sonuc(sayfa, (if (b > 0) "…" else "") + t.substring(b, i), t.substring(i, s), t.substring(s, e) + (if (e < t.length) "…" else "")); i = d.indexOf(q, s)
        }
        return l
    }
}

/** Tam ekran okurken ortaya dokununca gelen çubuklar */
class PdfCubuk(private val a: Activity, ad: String, private val sayfaSayisi: Int, private val sagdanSola: Boolean) {
    var cik: () -> Unit = {}; var ara: () -> Unit = {}; var gece: () -> Unit = {}; var kalem: () -> Unit = {}; var menu: () -> Unit = {}
    var git: (Int) -> Unit = {}; var sor: () -> Unit = {}; var ayrac: () -> Unit = {}; var don: () -> Unit = {}
    private val Z = Color.argb(244, 24, 25, 29); private val ink = Color.rgb(240, 240, 242)
    private fun tus(cizim: String?, yazi: String, ad: String, f: () -> Unit): View = (if (cizim != null) ImageView(a).apply { setImageDrawable(ToolIcon(a, cizim).apply { color = ink }); scaleType = ImageView.ScaleType.CENTER }
        else a.label(yazi, 20f, ink).apply { gravity = Gravity.CENTER }).apply { contentDescription = ad; minimumWidth = a.dp(46); minimumHeight = a.dp(48); setOnClickListener { a.buzz(); f() } }
    val ust = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; isClickable = true; setBackgroundColor(Z); setPadding(a.dp(4), a.dp(30), a.dp(4), a.dp(4))
        addView(tus(null, "‹", "Tam ekrandan çık") { cik() }); addView(a.label(ad, 15f, ink).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!sagdanSola) addView(tus("ara", "", "Kitapta ara") { ara() })
        addView(tus(null, "☾", "Gece") { gece() }); addView(tus("pen", "", "Kalem") { kalem() }); addView(tus(null, "⋯", "Menü") { menu() }) }
    private val yer: TextView = a.label("", 15f, ink).apply { gravity = Gravity.CENTER; minHeight = a.dp(44); contentDescription = "Sayfaya git"; setOnClickListener { a.buzz(); sor() } }
    private val donT: TextView = a.label("", 14f, Look.SWATCH[1].second).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setOnClickListener { a.buzz(); don() } }
    private val ayracT: TextView = a.label("", 14f, ink).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT; minHeight = a.dp(44); setOnClickListener { a.buzz(); ayrac() } }
    val cubuk = SeekBar(a).apply { max = (sayfaSayisi - 1).coerceAtLeast(1); if (sagdanSola) layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(14)); contentDescription = "Sayfa kaydırıcısı"
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { if (u) yerYaz(v) }
            override fun onStartTrackingTouch(s: SeekBar?) { s?.parent?.requestDisallowInterceptTouchEvent(true) }
            override fun onStopTrackingTouch(s: SeekBar?) { git(progress) } }) }
    val alt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; isClickable = true; setBackgroundColor(Z); setPadding(a.dp(14), a.dp(4), a.dp(14), a.dp(4))
        addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(donT, LinearLayout.LayoutParams(0, -2, 1f)); addView(yer); addView(ayracT, LinearLayout.LayoutParams(0, -2, 1f)) }); addView(cubuk, LinearLayout.LayoutParams(-1, -2)) }
    private fun yerYaz(p: Int) { yer.text = "${p + 1} / $sayfaSayisi · %${(p + 1) * 100 / sayfaSayisi.coerceAtLeast(1)}" }
    /** [geri]: gidilmeden önceki sayfa, yoksa -1 */
    fun goster(p: Int, geri: Int, ayracli: Boolean) { yerYaz(p); cubuk.progress = p; donT.text = if (geri >= 0 && geri != p) "↩ s. ${geri + 1}" else ""; ayracT.text = if (ayracli) "Ayraç ✓" else "Ayraç koy"; ayracT.setTextColor(if (ayracli) Look.SWATCH[3].second else ink) }
}
