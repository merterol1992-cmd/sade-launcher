package com.humam.sade

import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Kart oyunu, kolaydan zora beşer kart: eşleştir → doğru cevabı seç → şıksız hatırla.
 * İlk iki adım alıştırmadır, kaydedilmez; yalnız sonuncusu serbest çalışma sayılır (tanımak hatırlamaktan kolaydır).
 */
object Oyun {
    const val GRUP = 5
    private val tr = java.util.Locale("tr")

    private fun kes(s: String, n: Int): String = if (s.length <= n) s else s.take(n + 1).substringBeforeLast(' ').trimEnd(',', ';', ':', ' ') + "…"

    /** Kutuya sığan cevap: ilk paragrafın başı. Hadiste ön yüz metnin başını gösterdiği için sonu alınır. */
    fun cevap(d: Kart.Deck, c: Kart.Card, n: Int = 70): String {
        val p = c.b.trim().substringBefore("\n\n").replace('\n', ' ').trim()
        if (d.kind == Kart.HADIS) { val s = c.b.replace('\n', ' ').trim(); return if (s.length <= n) s else "… " + s.takeLast(n).substringAfter(' ') }
        // cevap cümleyle bitiyorsa ilk cümle yeter ("Hz. Ömer." bölünmesin diye kısa parçada durulmaz)
        val i = Regex("(?<=[^.\\s]{3})[.!?]\\s+(?=\\p{Lu})").find(p)?.range?.first ?: -1
        return kes((if (i in 12..n) p.take(i) else p).trimEnd('.'), n)
    }
    fun soru(c: Kart.Card, n: Int = 90) = kes(c.f.replace('\n', ' ').trim(), n)
    private fun key(s: String) = s.lowercase(tr).filter { it.isLetterOrDigit() }

    /** Eşleştirme çiftleri: cevabı aynı olan iki kart birlikte gelmez; az kart varsa aynı desteden tamamlanır (en az 3) */
    fun esles(l: List<Pair<Kart.Deck, Kart.Card>>, rnd: java.util.Random = java.util.Random()): List<Pair<Kart.Deck, Kart.Card>> {
        val out = ArrayList<Pair<Kart.Deck, Kart.Card>>(); val a = HashSet<String>(); val q = HashSet<String>()
        fun add(x: Pair<Kart.Deck, Kart.Card>) { val k = key(cevap(x.first, x.second)); val s = key(soru(x.second)); if (k.isNotEmpty() && k !in a && s !in q) { a += k; q += s; out += x } }
        l.forEach(::add)
        if (out.size in 1..3) for (x in l.map { it.first }.distinct().flatMap { d -> d.cards.map { d to it } }.shuffled(rnd)) { if (out.size >= 4) break; add(x) }
        return if (out.size >= 3) out.take(GRUP) else emptyList()
    }

    /** Şıklar: doğru + en çok 3 yanlış. Önce aynı desteden, yetmezse aynı türden; uzunluğu doğruya yakın olanlar (uzunluktan belli olmasın) */
    fun siklar(d: Kart.Deck, c: Kart.Card, rnd: java.util.Random = java.util.Random()): List<String> {
        val ok = cevap(d, c, 110); val seen = hashSetOf(key(ok)); val out = ArrayList<String>()
        fun from(l: List<Pair<Kart.Deck, Kart.Card>>) {
            for (x in l.shuffled(rnd).map { cevap(it.first, it.second, 110) }.take(60).sortedBy { Math.abs(it.length - ok.length) / 12 }) { if (out.size >= 3) return; if (key(x).isNotEmpty() && seen.add(key(x))) out += x }
        }
        // aynı soruyu soran başka kartın cevabı da doğru olabilir: şık yapılmaz
        val q = key(c.f); fun uygun(x: Kart.Deck) = x.cards.filter { it !== c && key(it.f) != q }.map { x to it }
        from(uygun(d)); if (out.size < 3) from(Kart.active().filter { it !== d && it.kind == d.kind }.flatMap(::uygun))
        return if (out.isEmpty()) emptyList() else (out + ok).shuffled(rnd)
    }
}

class OyunActivity : BaseActivity() {
    companion object {
        /** Oynanacak kartlar bellekte taşınır (aynı kart nesneleri işaretlensin diye); sayfa sıfırdan açılırsa bilemediklerim gelir */
        private var pending: List<Pair<Kart.Deck, Kart.Card>>? = null
        fun start(ctx: Context, l: List<Pair<Kart.Deck, Kart.Card>>) { pending = l; ctx.startActivity(Intent(ctx, OyunActivity::class.java)) }
    }
    private val h = Handler(Looper.getMainLooper())
    private var all: List<Pair<Kart.Deck, Kart.Card>> = emptyList()
    private var at = 0
    private var group: List<Pair<Kart.Deck, Kart.Card>> = emptyList()
    private var pairs: List<Pair<Kart.Deck, Kart.Card>> = emptyList()
    private var stage = 0
    private var i = 0
    private var bildi = 0
    private var busy = false
    private val green get() = Look.textFor(Look.SWATCH[0].second)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Kart.init(this)
        all = pending ?: Kart.orderWeak(Kart.weakCards()); pending = null
        if (all.isEmpty()) { toast("Çalışılacak kart yok"); finish(); return }
        begin()
    }
    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
    private fun later(ms: Long, f: () -> Unit) { h.postDelayed({ if (!isFinishing) f() }, ms) }

    private fun begin() { group = all.drop(at).take(Oyun.GRUP); pairs = Oyun.esles(group); bildi = 0; stage = if (pairs.isEmpty()) 1 else 0; i = 0; show() }
    private fun show() { busy = false; when (stage) { 0 -> match(); 1 -> choose1(); 2 -> recall(false); else -> end() } }
    private fun next() { i++; if (i >= group.size) { stage++; i = 0 }; show() }

    private fun btn(t: String, primary: Boolean, click: () -> Unit) = label(t, 17f, if (primary) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(15), dp(12), dp(15)); setOnClickListener { buzz(); click() }
        background = KartPage.round(this@OyunActivity, 16, if (primary) Look.accent else Look.card, if (primary) 0 else Look.cardStroke) }
    private fun arabic(v: TextView, s: String) { if (Kart.isArabic(s)) { v.textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this)?.let { v.typeface = it } } }

    /** Üstte kapatma, üç adımın çubuğu ve adımın adı; gövde ve alt alan döner */
    private fun shell(title: String, sub: String, frac: Float): Pair<LinearLayout, LinearLayout> {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; rootBg(); setPadding(dp(18), dp(12), dp(18), dp(16)) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("✕", 20f, Look.gray).apply { contentDescription = Dil.t("Kapat"); setPadding(dp(4), dp(6), dp(16), dp(6)); setOnClickListener { finish() } })
        for (k in 0..2) top.addView(Bar(this, if (k < stage) 1f else if (k == stage) frac else 0f, Look.accent), LinearLayout.LayoutParams(0, dp(6), 1f).apply { if (k > 0) marginStart = dp(6) })
        root.addView(top)
        root.addView(label(title, 24f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(dp(4), dp(16), 0, 0) })
        root.addView(label(sub, 14f, Look.gray).apply { setPadding(dp(4), dp(4), 0, dp(14)) })
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f)); root.addView(foot)
        setContentView(root); return body to foot
    }

    // ---------------------------------------------------------------- 1. eşleştir

    private fun match() {
        val (body, _) = shell("Eşleştir", "Soldakine, sonra sağdaki karşılığına dokun", 0f)
        var sel = -1; var left = pairs.size
        val right = pairs.indices.shuffled().let { if (it == pairs.indices.toList()) it.reversed() else it }
        val l = ArrayList<TextView>(); val r = ArrayList<TextView>(); val done = HashSet<Int>()
        fun paint(v: TextView, state: Int) { val c = when (state) { 1 -> Look.accent; 2 -> green; 3 -> Look.red; else -> Look.cardStroke }
            v.background = KartPage.round(this, 14, if (state == 0) Look.card else KartPage.soft(c, 40), c) }
        fun box(s: String, desc: String) = label(s, if (Kart.isArabic(s)) 20f else 14f).apply { gravity = Gravity.CENTER; setPadding(dp(9), dp(8), dp(9), dp(8)); maxLines = 5; ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(0f, if (Kart.isArabic(s)) 0.85f else 1.12f); arabic(this, s); tag = desc; paint(this, 0) }
        for ((k, p) in pairs.withIndex()) l += box(Oyun.soru(p.second), "sol$k").apply { setOnClickListener { if (k in done || busy) return@setOnClickListener; buzz(); if (sel >= 0) paint(l[sel], 0); sel = k; paint(this, 1) } }
        for (k in right) r += box(Oyun.cevap(pairs[k].first, pairs[k].second), "sag$k").apply { setOnClickListener {
            if (k in done || busy) return@setOnClickListener
            buzz()
            if (sel < 0) { toast("Önce soldan birini seç"); return@setOnClickListener }
            val s = sel; val v = this; sel = -1
            if (s == k) { done += k; left--; for (x in listOf(l[s], v)) { paint(x, 2); x.animate().alpha(0.35f).setDuration(350).start() }
                if (left == 0) { busy = true; later(650) { stage = 1; i = 0; show() } } }
            else { busy = true; paint(l[s], 3); paint(v, 3); ObjectAnimator.ofFloat(v, "translationX", 0f, 14f, -14f, 8f, 0f).setDuration(260).start()
                later(500) { paint(l[s], 0); paint(v, 0); busy = false } }
        } }
        // satır yüksekliği iki sütunda eşit
        for (k in pairs.indices) body.addView(LinearLayout(this).apply {
            addView(l[k], LinearLayout.LayoutParams(0, -1, 1f)); addView(r[k], LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(12) }); minimumHeight = dp(84)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    // ---------------------------------------------------------------- 2. doğru cevabı seç

    private fun choose1() {
        val (d, c) = group[i]
        val opts = Oyun.siklar(d, c)
        if (opts.isEmpty()) { next(); return }          // destede başka kart yok
        val ok = Oyun.cevap(d, c, 110)
        val (body, foot) = shell("Doğrusunu seç", "${i + 1} / ${group.size} · ${d.name}", i.toFloat() / group.size)
        body.addView(question(c.f), LinearLayout.LayoutParams(-1, 0, 1f))
        var answered = false; val vs = ArrayList<TextView>()
        for (o in opts) vs += label(o, 16f).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(13), dp(16), dp(13)); setLineSpacing(0f, 1.15f); background = KartPage.round(this@OyunActivity, 14, Look.card, Look.cardStroke)
            setOnClickListener {
                if (answered) return@setOnClickListener
                answered = true; buzz()
                fun mark(v: TextView, col: Int) { v.setTextColor(col); v.background = KartPage.round(this@OyunActivity, 14, KartPage.soft(col, 40), col) }
                vs.forEachIndexed { k, v -> if (opts[k] == ok) mark(v, green) else if (v !== this) v.alpha = 0.45f }
                // yanlışta doğruyu okuyacak vakit kişinin
                if (o == ok) later(750) { next() } else { mark(this, Look.red); foot.addView(btn("Devam", true) { next() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }
            }
            body.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
    }

    private fun question(s: String) = label(s, if (Kart.isArabic(s)) 32f else if (s.length > 110) 19f else 23f).apply { gravity = Gravity.CENTER; setLineSpacing(0f, if (Kart.isArabic(s)) 0.85f else 1.25f); setPadding(dp(8), dp(12), dp(8), dp(20)); arabic(this, s) }

    // ---------------------------------------------------------------- 3. şıksız hatırla

    private fun recall(open: Boolean) {
        val (d, c) = group[i]
        val (body, foot) = shell("Şimdi şıksız", "${i + 1} / ${group.size} · ${if (open) "Aklındaki buna uyuyor muydu?" else "Önce içinden söyle"}", i.toFloat() / group.size)
        body.gravity = Gravity.CENTER
        if (!open || d.kind != Kart.HADIS) body.addView(question(c.f), LinearLayout.LayoutParams(-1, -2))
        if (!open) { foot.addView(btn("Cevabı göster", true) { recall(true) }, LinearLayout.LayoutParams(-1, -2)); return }
        if (c.okunus.isNotEmpty()) body.addView(label(c.okunus, 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(14)); typeface = Typeface.create(Look.font, Typeface.ITALIC) })
        body.addView(label(c.b, if (c.b.length > 220) 17f else 20f, Look.accent).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.28f) }, LinearLayout.LayoutParams(-1, -2))
        if (c.src.isNotEmpty()) body.addView(label(c.src, 13f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
        fun big(t: String, g: Int, col: Int) = label(t, 17f, col).apply { gravity = Gravity.CENTER; setPadding(0, dp(17), 0, dp(17)); background = KartPage.round(this@OyunActivity, 16, KartPage.soft(col, 40), col)
            setOnClickListener { if (busy) return@setOnClickListener; busy = true; buzz(); Kart.practiced(c, g); if (g > 0) bildi++; next() } }
        foot.addView(LinearLayout(this).apply { addView(big("Bilemedim", 0, Look.red), LinearLayout.LayoutParams(0, -2, 1f)); addView(big("Bildim", 2, green), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) }) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun end() {
        val rest = all.size - at - group.size
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; rootBg(); setPadding(dp(28), dp(28), dp(28), dp(28)) }
        col.addView(label("$bildi / ${group.size}", 52f, green).apply { gravity = Gravity.CENTER; typeface = Typeface.create(Look.font, Typeface.BOLD) })
        col.addView(label("kartı şıksız hatırladın", 18f).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
        col.addView(label("Bugün bilemediğin kart, bugün bilsen de Bilemediklerim'de kalır; başka bir gün bilince çıkar.", 14f, Look.gray).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.25f); setPadding(0, dp(14), 0, dp(28)) })
        if (rest > 0) col.addView(btn("Sıradaki ${minOf(rest, Oyun.GRUP)} kart", true) { at += group.size; begin() }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        col.addView(btn("Tamam", rest <= 0) { finish() }, LinearLayout.LayoutParams(-1, -2))
        setContentView(col)
    }
}
