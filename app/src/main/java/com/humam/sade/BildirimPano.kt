package com.humam.sade

import android.app.Activity
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bildirimlerin tek görünümü (Bildirimler ve Bugün sayfası): mesajlar önde, öteki uygulamalar birer satır, toplananlar raf raf.
 * Her satır aynı kalıptadır; ayrıntı yalnız dokununca açılır.
 */
class BildirimPano(private val a: Activity, private val yer: LinearLayout, private val yenile: () -> Unit) {
    companion object { /** Açık bırakılan satırlar (süreç içinde) */ val acik = HashSet<String>() }
    private class X(val h: NotifService.Held, val panel: Boolean)
    private val saat = SimpleDateFormat("HH:mm", Dil.yerel)
    private fun sil(l: List<X>) { l.forEach { if (it.panel) NotifService.dismiss(it.h.key) else NotifService.remove(it.h) }; yenile() }
    private fun ac(x: X) { if (x.panel) NotifService.dismiss(x.h.key) else NotifService.remove(x.h); a.openHeld(x.h); yenile() }

    /** Dönüş: gösterilecek bir şey var mı */
    fun ciz(panel: List<NotifService.Held>, tutulan: List<NotifService.Held>): Boolean {
        val gor = tutulan.map { it.key }.toHashSet(); val l = panel.filter { it.key !in gor }.map { X(it, true) } + tutulan.map { X(it, false) }; if (l.isEmpty()) return false
        val (rafta, onde) = l.partition { it.h.raf.isNotEmpty() }; val (mesaj, oteki) = onde.sortedByDescending { it.h.time }.partition { Kapi.isMsg(it.h.pkg) && Toplu.raf(it.h.pkg) == "iletisim" }
        val (sus, sonra) = rafta.sortedByDescending { it.h.time }.partition { it.h.raf != "grup" && Toplu.kova(it.h.pkg) == Toplu.SUS }
        if (mesaj.isNotEmpty()) { val k = kutu("Mesajlar", bekleyen(mesaj), mesaj); val hep = "mesaj" in acik; val n = if (hep) mesaj.size else 5
            mesaj.take(n).forEachIndexed { i, x -> if (i > 0) k.cizgi(); k.tekil(x, true) }; if (mesaj.size > n) { k.cizgi(); k.bag("${mesaj.size - n} mesaj daha  ›") { acik += "mesaj"; yenile() } } }
        if (oteki.isNotEmpty()) { val k = kutu(if (mesaj.isEmpty()) "Bildirimler" else "Diğer", bekleyen(oteki), oteki); oteki.groupBy { it.h.pkg }.entries.forEachIndexed { i, (p, g) -> if (i > 0) k.cizgi(); k.uygulama(p, g) } }
        if (sonra.isNotEmpty()) { val k = kutu(if (Toplu.kip == "namaz") "Namazlardan sonra" else "Toplananlar", "Sıradaki ${saat.format(Date(Toplu.sonraki(System.currentTimeMillis())))}", sonra)
            sonra.groupBy { it.h.raf }.entries.sortedByDescending { it.value.size }.forEachIndexed { i, (r, g) -> if (i > 0) k.cizgi(); k.rafSatiri(r, g) } }
        if (sus.isNotEmpty()) { val k = "sus"; val on = k in acik
            yer.addView(a.label((if (on) "▾" else "▸") + "  " + Dil.t("Susturulanlar") + "  ${sus.size}", 14f, Look.gray).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setPadding(a.dp(4), a.dp(8), 0, 0); setOnClickListener { a.buzz(); cevir(k) } })
            if (on) { val c = kart(); sus.groupBy { it.h.pkg }.entries.forEachIndexed { i, (p, g) -> if (i > 0) c.cizgi(); c.uygulama(p, g) } } }
        return true
    }
    /** Moddan dolayı panele düşmeyenler */
    private fun bekleyen(l: List<X>) = l.count { !it.panel }.let { if (it > 0) "$it tanesi mod bitince panele düşer" else "" }
    private fun cevir(k: String) { if (!acik.remove(k)) acik += k; yenile() }

    private fun kart() = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.cardBg(18); setPadding(a.dp(16), a.dp(4), a.dp(8), a.dp(4)) }.also { yer.addView(it, LinearLayout.LayoutParams(-1, -2)) }
    /** Başlık kartın dışında: solda adı, sağda küçük bilgi ve temizle */
    private fun kutu(ad: String, sag: String, l: List<X>): LinearLayout {
        yer.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(4), a.dp(14), 0, 0)
            addView(a.label(ad, 15f).apply { typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) }); addView(a.label(sag, 12.5f, Look.gray).apply { setPadding(a.dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(a.label("temizle", 13f, Look.gray).apply { gravity = Gravity.CENTER; minHeight = a.dp(44); setPadding(a.dp(14), 0, a.dp(8), 0); setOnClickListener { a.buzz(); sil(l) } }) })
        return kart() }
    private fun LinearLayout.cizgi() = addView(View(a).apply { setBackgroundColor(Look.cardStroke) }, LinearLayout.LayoutParams(-1, maxOf(1, a.dp(1) / 2)).apply { rightMargin = a.dp(8) })
    private fun LinearLayout.bag(t: String, c: Int = Look.gray, f: () -> Unit) = addView(a.label(t, 14f, c).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(44); setOnClickListener { a.buzz(); f() } })

    /** Tek kalıp: simge · başlık ve altında bir satır · sağda küçük bilgi */
    private fun LinearLayout.satir(pkg: String?, bas: String, alt: String, sag: String, altSatir: Int = 1, uzun: (() -> Unit)? = null, f: () -> Unit) = addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = a.dp(58); setPadding(0, a.dp(9), 0, a.dp(9))
        if (pkg != null) Apps.cache.firstOrNull { it.pkg == pkg }?.takeIf { Look.colored }?.let { Apps.icon(a, it) }?.let { ic -> addView(ImageView(a).apply { setImageDrawable(ic) }, LinearLayout.LayoutParams(a.dp(26), a.dp(26)).apply { rightMargin = a.dp(14) }) }
        addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
            addView(a.label("", 16f).apply { text = bas; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            if (alt.isNotEmpty()) addView(a.label("", 13.5f, Look.gray).apply { text = alt; maxLines = altSatir; ellipsize = TextUtils.TruncateAt.END; setPadding(0, a.dp(2), 0, 0); setLineSpacing(0f, 1.1f) }) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(a.label("", 12.5f, Look.gray).apply { text = sag; gravity = Gravity.RIGHT; setPadding(a.dp(12), 0, a.dp(8), 0) })
        setOnClickListener { a.buzz(); f() }; if (uzun != null) setOnLongClickListener { a.buzz(); uzun(); true } })

    private fun LinearLayout.tekil(x: X, simge: Boolean) = satir(if (simge) x.h.pkg else null, x.h.title.ifEmpty { Apps.labelOf(a, x.h.pkg) }, x.h.text, saat.format(Date(x.h.time)), 2,
        { a.choose(x.h.title.ifEmpty { Apps.labelOf(a, x.h.pkg) }, listOf("Sil", "Bu uygulamanın bildirimleri…")) { w -> if (w == 0) sil(listOf(x)) else Toplu.sor(a, x.h.pkg, Apps.labelOf(a, x.h.pkg), yenile) } }) { ac(x) }

    private fun LinearLayout.uygulama(p: String, g: List<X>) { val ad = Apps.labelOf(a, p); val k = "app:$p"; val on = k in acik && g.size > 1; val s = g[0].h
        satir(p, ad, if (on) "" else listOf(s.title.takeIf { it != ad } ?: "", s.text).filter { it.isNotEmpty() }.joinToString(": "), if (g.size > 1) "${g.size}  ${if (on) "▾" else "›"}" else saat.format(Date(s.time)), 1,
            { a.choose(ad, listOf("Hepsini sil", "Bu uygulamanın bildirimleri…")) { w -> if (w == 0) sil(g) else Toplu.sor(a, p, ad, yenile) } }) { if (g.size == 1) ac(g[0]) else cevir(k) }
        if (on) for (x in g.take(12)) { cizgi(); tekil(x, false) } }

    private fun LinearLayout.rafSatiri(r: String, g: List<X>) { val k = "raf:$r"; val on = k in acik; val app = g.groupBy { it.h.pkg }.entries.sortedByDescending { it.value.size }
        satir(null, Dil.t(Toplu.rafAdi(r)), if (on) "" else app.joinToString(", ") { "${Apps.labelOf(a, it.key)} ${it.value.size}" }, "${g.size}  ${if (on) "▾" else "›"}", 1,
            { a.choose(Toplu.rafAdi(r), listOf("Bu rafı temizle", "Bu raf hemen gelsin") + if (r == "grup") emptyList() else listOf("Bu raf hep sussun")) { w -> when (w) { 0 -> sil(g); 2 -> { Toplu.rafYaz(r, Toplu.SUS); yenile() }; else -> { if (r == "grup") Toplu.grup = false else Toplu.rafYaz(r, Toplu.HEMEN); yenile() } } } }) { cevir(k) }
        if (on) { for ((p, x) in app) { cizgi(); uygulama(p, x) }; cizgi(); bag("Bu rafı temizle") { sil(g) } } }
}
