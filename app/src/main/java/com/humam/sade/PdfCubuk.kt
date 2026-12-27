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
class PdfCubuk(private val a: Activity, ad: String, private val sayfaSayisi: Int, private val sagdanSola: Boolean, epub: Boolean = false, private val etiket: ((Int) -> String)? = null) {
    var icindekiler: () -> Unit = {}; var yazi: () -> Unit = {}
    var cik: () -> Unit = {}; var ara: () -> Unit = {}; var gece: () -> Unit = {}; var kalem: () -> Unit = {}; var menu: () -> Unit = {}
    var git: (Int) -> Unit = {}; var sor: () -> Unit = {}; var ayrac: () -> Unit = {}; var don: () -> Unit = {}
    private val Z = Color.argb(244, 24, 25, 29); private val ink = Color.rgb(240, 240, 242)
    private fun tus(cizim: String?, yazi: String, ad: String, f: () -> Unit): View = (if (cizim != null) ImageView(a).apply { setImageDrawable(ToolIcon(a, cizim).apply { color = ink }); scaleType = ImageView.ScaleType.CENTER }
        else a.label(yazi, 20f, ink).apply { gravity = Gravity.CENTER }).apply { contentDescription = Dil.c(ad); minimumWidth = a.dp(46); minimumHeight = a.dp(48); setOnClickListener { a.buzz(); f() } }
    val ust = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; isClickable = true; setBackgroundColor(Z); setPadding(a.dp(4), a.dp(30), a.dp(4), a.dp(4))
        addView(tus(null, "‹", "Tam ekrandan çık") { cik() }); addView(a.label(ad, 15f, ink).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!sagdanSola) addView(tus("ara", "", "Kitapta ara") { ara() })
        if (epub) { addView(tus(null, "☰", "İçindekiler") { icindekiler() }); addView(tus(null, "Aa", "Yazı ve zemin") { yazi() }) } else { addView(tus(null, "☾", "Gece") { gece() }); addView(tus("pen", "", "Kalem") { kalem() }) }
        addView(tus(null, "⋯", "Menü") { menu() }) }
    private val yer: TextView = a.label("", 15f, ink).apply { gravity = Gravity.CENTER; minHeight = a.dp(44); contentDescription = Dil.c("Sayfaya git"); setOnClickListener { a.buzz(); sor() } }
    private val donT: TextView = a.label("", 14f, Look.SWATCH[1].second).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setOnClickListener { a.buzz(); don() } }
    private val ayracT: TextView = a.label("", 14f, ink).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT; minHeight = a.dp(44); setOnClickListener { a.buzz(); ayrac() } }
    val cubuk = SeekBar(a).apply { max = (sayfaSayisi - 1).coerceAtLeast(1); if (sagdanSola) layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(14)); contentDescription = Dil.c("Sayfa kaydırıcısı")
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { if (u) yerYaz(v) }
            override fun onStartTrackingTouch(s: SeekBar?) { s?.parent?.requestDisallowInterceptTouchEvent(true) }
            override fun onStopTrackingTouch(s: SeekBar?) { git(progress) } }) }
    val alt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; isClickable = true; setBackgroundColor(Z); setPadding(a.dp(14), a.dp(4), a.dp(14), a.dp(4))
        addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(donT, LinearLayout.LayoutParams(0, -2, 1f)); addView(yer); addView(ayracT, LinearLayout.LayoutParams(0, -2, 1f)) }); addView(cubuk, LinearLayout.LayoutParams(-1, -2)) }
    private fun yerYaz(p: Int) { yer.text = etiket?.invoke(p) ?: "${p + 1} / $sayfaSayisi · %${(p + 1) * 100 / sayfaSayisi.coerceAtLeast(1)}" }
    /** [geri]: gidilmeden önceki sayfa, yoksa -1 */
    fun goster(p: Int, geri: Int, ayracli: Boolean) = goster(p, if (geri >= 0 && geri != p) "↩ s. ${geri + 1}" else "", ayracli)
    fun goster(p: Int, geri: String, ayracli: Boolean) { yerYaz(p); cubuk.progress = p; donT.text = geri; ayracT.text = if (ayracli) "Ayraç ✓" else "Ayraç koy"; ayracT.setTextColor(if (ayracli) Look.SWATCH[3].second else ink) }
}

/** "Kitapta ara" penceresi: parça parça arar, sonuçlar geldikçe listelenir. PDF'te parça sayfa, EPUB'da bölümdür */
object AraPencere {
    private var gen = 0
    fun iptal() { gen++ }
    fun ac(a: Activity, ilk: String, n: Int, havuz: java.util.concurrent.Executor, parca: String, bosUyari: String, kac: Int, metin: (Int) -> String, kapandi: () -> Unit, secildi: (String, List<PdfAra.Sonuc>, Int) -> Unit) {
        val ui = android.os.Handler(android.os.Looper.getMainLooper()); var soz = ilk
        val dlg = android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar); val sonuc = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; val durum = a.label("", 13f, Look.gray).apply { setPadding(0, a.dp(8), 0, a.dp(4)) }
        val et = a.styleField(android.widget.EditText(a)).apply { hint = Dil.c("Kitapta ara"); setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH; setText(ilk); setSelection(text.length) }
        val bulunan = ArrayList<PdfAra.Sonuc>()
        fun satir(s: PdfAra.Sonuc) { val i = bulunan.size; bulunan += s; if (i < 200) sonuc.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, a.dp(10), 0, a.dp(10))
            addView(a.label("$parca ${s.sayfa + 1}", 13f, Look.accent)); addView(a.label("", 15f).apply { text = android.text.SpannableStringBuilder(s.once + s.soz + s.sonra).apply { setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), s.once.length, s.once.length + s.soz.length, 0); setSpan(android.text.style.ForegroundColorSpan(Look.amber), s.once.length, s.once.length + s.soz.length, 0) }; setLineSpacing(0f, 1.2f) })
            setOnClickListener { a.buzz(); val l = bulunan.toList(); dlg.dismiss(); secildi(soz, l, i) } }) }
        fun basla() { val q = et.text.toString().trim(); if (PdfAra.sade(q).length < 2) { durum.text = "En az iki harf yaz"; return }
            soz = q; val g = ++gen; bulunan.clear(); sonuc.removeAllViews(); durum.text = "Aranıyor…"
            (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0)
            var yazi = 0
            fun bak(p: Int) { if (g != gen) return; havuz.execute { if (g != gen) return@execute; val m = metin(p); if (m.length > 20) yazi++; val l = PdfAra.bul(m, q, p, kac)
                ui.post { if (g != gen) return@post; l.forEach(::satir); val son = p + 1 >= n || bulunan.size >= 200
                    durum.text = if (!son) "$parca ${p + 1} / $n · ${bulunan.size} sonuç" else if (yazi == 0) bosUyari else if (bulunan.isEmpty()) "Bulunamadı" else if (bulunan.size >= 200) "İlk 200 sonuç" else "${bulunan.size} sonuç"
                    if (!son) bak(p + 1) } } }
            bak(0) }
        et.setOnEditorActionListener { _, _, _ -> basla(); true }
        dlg.setContentView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (Look.light) Color.WHITE else Color.rgb(14, 15, 18)); setPadding(a.dp(20), a.dp(30), a.dp(20), 0)
            addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(a.label("‹", 24f).apply { contentDescription = Dil.c("Kapat"); gravity = Gravity.CENTER; minWidth = a.dp(40); minHeight = a.dp(48); setOnClickListener { dlg.dismiss() } }); addView(et, LinearLayout.LayoutParams(0, -2, 1f)); addView(a.label("Ara", 16f, Look.accent).apply { gravity = Gravity.CENTER; minWidth = a.dp(56); minHeight = a.dp(48); setOnClickListener { a.buzz(); basla() } }) })
            addView(durum); addView(android.widget.ScrollView(a).apply { addView(sonuc) }, LinearLayout.LayoutParams(-1, 0, 1f)) })
        dlg.setOnDismissListener { gen++; kapandi() }
        dlg.window?.setSoftInputMode(if (ilk.isEmpty()) android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE else android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        dlg.show(); et.requestFocus(); if (ilk.isNotEmpty()) basla()
    }
    /** Sonuçlar arasında gezinme çubuğu */
    fun cubuk(a: Activity, soz: String, i: Int, n: Int, git: (Int) -> Unit, liste: () -> Unit, kapat: () -> Unit): View = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; isClickable = true; contentDescription = Dil.c("Arama sonuçları"); setPadding(a.dp(16), a.dp(4), a.dp(6), a.dp(4)); setBackgroundColor(Color.argb(244, 24, 25, 29))
        addView(a.label("“$soz” · ${i + 1} / $n", 14f, Color.WHITE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        fun tus(t: String, ad: String, c: Int, f: () -> Unit) = addView(a.label(t, 16f, c).apply { gravity = Gravity.CENTER; contentDescription = Dil.c(ad); minWidth = a.dp(42); minHeight = a.dp(46); setOnClickListener { a.buzz(); f() } })
        tus("‹", "Önceki sonuç", if (i > 0) Color.WHITE else Color.DKGRAY) { if (i > 0) git(i - 1) }; tus("›", "Sonraki sonuç", if (i < n - 1) Color.WHITE else Color.DKGRAY) { if (i < n - 1) git(i + 1) }
        tus("Liste", "Sonuç listesi", Look.SWATCH[1].second) { liste() }; tus("✕", "Aramayı kapat", Color.LTGRAY) { kapat() } }
}
