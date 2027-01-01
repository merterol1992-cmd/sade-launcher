package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Kartlar sayfası: üstte bugünün tekrarı (tek düğme), altında desteler.
 * Ana ekranda Okuma'nın yanında bir sayfa; KartActivity de aynı görünümü kullanır.
 */
class KartPage(private val a: Activity) {
    private val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(28), a.dp(20), a.dp(48)) }
    val view: View = ScrollView(a).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(col) }

    companion object {
        /** Destenin rengi: sırasına göre, her temada aynı */
        fun tone(d: Kart.Deck): Int = Look.SWATCH[Math.floorMod(when (d.src) { "arapca" -> 1; "hadis" -> 0; "bennaa" -> 6; "alinti" -> 3; else -> 2 + Kart.decks.indexOf(d) }, 8)].second
        fun soft(c: Int, a: Int = 38) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
        fun round(ctx: Context, r: Int, fill: Int = 0, stroke: Int = 0, w: Int = 1) = GradientDrawable().apply {
            cornerRadius = ctx.dp(r).toFloat(); setColor(fill); if (stroke != 0) setStroke(ctx.dp(w), stroke)
        }
        fun glyph(d: Kart.Deck) = when { d.kind == Kart.ARAPCA -> "ع"; d.kind == Kart.HADIS -> "❝"; d.src == "bennaa" -> "10"; d.src == "ezber" -> "۝"; d.src == "sozler" -> "✦"
            d.src == "a:matematik" -> "π"; d.src == "a:ingilizce" -> "En"; d.src == "a:tarih" || d.src == "a:siyer" -> "⌛"
            else -> d.name.trim().take(1).uppercase(java.util.Locale("tr")).ifEmpty { "·" } }

        /** Yeni deste: önce ad, sonra tür (tür, kart eklerken çıkan alanları belirler) */
        fun newDeck(a: Activity, done: (Kart.Deck) -> Unit) = a.ask("Deste adı (ör. Anatomi, 5. sınıf Arapça)", "") { n ->
            if (n.isNotBlank()) a.choose("Ne tür kartlar olacak?", Kart.KINDS) { k -> done(Kart.newDeck(n.trim(), kind = k)) }
        }
    }

    private fun open(d: Kart.Deck?) = a.startActivity(Intent(a, KartActivity::class.java).apply { if (d != null) putExtra(KartActivity.EXTRA_DECK, d.id) })
    private fun review() = a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_REVIEW, true))
    private fun mode(m: String) = a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_MODE, m))

    private var showArchive = false
    private val KART_NAMES = linkedMapOf("hero" to "Bugünün tekrarı", "desteler" to "Destelerim", "arsiv" to "Arşiv", "hazir" to "Hazır desteler")

    fun refresh() {
        Kart.init(a)
        col.removeAllViews()
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(a.pageTitle("Kartlar"), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(a.yardim("kart"))
        head.addView(a.label("+ Deste", 15f, Look.accent).apply {
            setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8)); background = round(a, 18, 0, Look.accent)
            setOnClickListener { a.buzz(); newDeck(a) { refresh(); a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_DECK, it.id).putExtra(KartActivity.EXTRA_ADD, true)) } }
        })
        head.addView(Gosterge.editButton(a, "Kartlar", "kartOrd", "kart", KART_NAMES.toList(), emptySet()) { refresh() })
        col.addView(head)
        // yapay zekâya gidilip yarım kalan hazırlık: tek dokunuşla geri
        KartTaslak.pending()?.let { t -> col.addView(a.label("Hazırlığın yarım kaldı: ${KartTaslak.title(t)}\nCevabı yapıştır  ›", 15f, Look.accent).apply {
            setPadding(a.dp(16), a.dp(13), a.dp(16), a.dp(13)); setLineSpacing(0f, 1.2f); background = round(a, 16, soft(Look.accent, 28), Look.accent)
            setOnClickListener { a.buzz(); KartEkleActivity.resume(a) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(16) }) }
        // bölümler ve eklenen göstergeler (Düzenle: sağ üstte)
        Gosterge.layout(a, col, "kartOrd", "kart", "Kartlar", linkedMapOf(
            "hero" to { col.addView(hero(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(18) }) },
            "desteler" to {
        // desteler: ikişer ikişer
        val pay = Kart.shares(); val tiles = Kart.active().map { deckTile(it, pay) }
        if (Kart.active().isEmpty()) col.addView(a.label("Başlamak için hazır bir deste ekle ya da kendi desteni yap.", 14f, Look.gray).apply { setPadding(a.dp(2), a.dp(18), 0, 0) })
        tiles.chunked(2).forEachIndexed { i, pair ->
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 2) {
                val v = pair.getOrNull(k) ?: View(a)
                row.addView(v, LinearLayout.LayoutParams(0, a.dp(148), 1f).apply { if (k == 0) marginEnd = a.dp(6) else marginStart = a.dp(6) })
            }
            col.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(if (i == 0) 18 else 12) })
        }
            },
            "arsiv" to {
        // arşiv: kapalı durur, dokununca açılır
        val arch = Kart.archivedDecks()
        if (arch.isNotEmpty()) {
            col.addView(a.label((if (showArchive) "▾  " else "▸  ") + "Arşiv (${arch.size}) · günlük tekrara ve karışığa girmez", 13f, Look.gray).apply {
                setPadding(a.dp(2), a.dp(26), 0, a.dp(2)); setOnClickListener { a.buzz(); showArchive = !showArchive; refresh() }
            })
            if (showArchive) arch.chunked(2).forEach { pair ->
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; alpha = 0.6f }
                for (k in 0 until 2) {
                    val v = pair.getOrNull(k)?.let { deckTile(it) } ?: View(a)
                    row.addView(v, LinearLayout.LayoutParams(0, a.dp(120), 1f).apply { if (k == 0) marginEnd = a.dp(6) else marginStart = a.dp(6) })
                }
                col.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(10) })
            }
        }
            },
            "hazir" to {
        // hazır desteler: küçük kutular; dokununca önce önizleme
        val ready = Kart.READY.filter { !Kart.hasReady(it.first) }
        if (ready.isNotEmpty()) {
            col.addView(a.label("Hazır desteler · dokun, önce bak", 13f, Look.gray).apply { setPadding(a.dp(2), a.dp(26), 0, a.dp(2)) })
            ready.chunked(2).forEach { pair ->
                val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
                for (k in 0 until 2) {
                    val v = pair.getOrNull(k)?.let { (key, n) -> readyTile(key, n) } ?: View(a)
                    row.addView(v, LinearLayout.LayoutParams(0, a.dp(76), 1f).apply { if (k == 0) marginEnd = a.dp(6) else marginStart = a.dp(6) })
                }
                col.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(10) })
            }
        }
            }), KART_NAMES, emptySet()) { refresh() }
        Kisayol.satir(a, "kart")?.let { col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(10) }) }
    }

    private fun hero(): View {
        val due = Kart.dueCount(); val done = Kart.doneToday()
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(20), a.dp(20), a.dp(20)); background = a.cardBg(22) }
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(RingView(a, if (due + done == 0) 0f else done.toFloat() / (due + done), if (due > 0) "$due" else if (done > 0) "✓" else "0"), LinearLayout.LayoutParams(a.dp(84), a.dp(84)))
        val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(18), 0, 0, 0) }
        txt.addView(a.label(if (due > 0) "Bugün $due kart" else if (done > 0) "Bugünlük bitti" else "Bugün tekrar yok", 21f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        txt.addView(a.label(if (due > 0) "yaklaşık ${((due * 12 + 59) / 60).coerceAtLeast(1)} dakika" + (if (done > 0) " · $done bitti" else "") else if (done > 0) "$done kart tekrar ettin" else "Kart ekledikçe burada çıkar", 14f, Look.gray).apply { setPadding(0, a.dp(3), 0, 0) })
        top.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(top)
        if (due > 0) box.addView(a.label("Tekrara başla", 18f, Look.bg).apply {
            gravity = Gravity.CENTER; setPadding(0, a.dp(14), 0, a.dp(14)); background = round(a, 16, Look.accent)
            setOnClickListener { a.buzz(); review() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(18) })
        // bugünlük bitse de çalışmak isteyene: karışık çalışma, bilemediklerim, ek yeni kart
        val total = Kart.active().sumOf { it.cards.size }; val weak = Kart.weakCards().size
        if (total > 0) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            fun tile(t: String, sub: String, c: Int, primary: Boolean, click: () -> Unit) = row.addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(a.dp(8), a.dp(12), a.dp(8), a.dp(12))
                background = round(a, 16, if (primary) Look.accent else soft(c, 30), if (primary) 0 else c)
                addView(a.label(t, 16f, if (primary) Look.bg else c).apply { gravity = Gravity.CENTER })
                addView(a.label(sub, 12f, if (primary) Look.bg else Look.gray).apply { gravity = Gravity.CENTER; alpha = if (primary) 0.85f else 1f })
                setOnClickListener { a.buzz(); click() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = a.dp(5); marginStart = a.dp(5) })
            val mix = Kart.mixDecks()
            tile("Karışık çalış", if (mix.size == Kart.active().size) "$total kart" else "${mix.size} deste · ${mix.sumOf { it.cards.size }} kart", Look.accent, due == 0) { mode("mix") }
            if (weak > 0) tile("Bilemediklerim", "$weak kart", Look.red, false) { mode("weak") }
            box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(if (due > 0) 10 else 18); marginStart = -a.dp(5); marginEnd = -a.dp(5) })
            if (due == 0 && Kart.newLeft() > 0) box.addView(a.label("+10 yeni kart aç  ›", 14f, Look.accent).apply {
                gravity = Gravity.CENTER; setPadding(0, a.dp(14), 0, 0)
                setOnClickListener { a.buzz(); Kart.addBonus(10); review() }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        // son 7 gün
        val days = (6 downTo 0).map { Db.logDay(Gun.key(it)).optInt("kart") }
        if (days.any { it > 0 }) {
            val max = days.max()
            val w = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
            days.forEachIndexed { i, n ->
                w.addView(View(a).apply { background = round(a, 3, if (n == 0) Look.cardStroke else if (i == 6) Look.accent else soft(Look.accent, 120)) },
                    LinearLayout.LayoutParams(0, if (n == 0) a.dp(4) else a.dp(6) + a.dp(26) * n / max, 1f).apply { marginStart = a.dp(3); marginEnd = a.dp(3) })
            }
            box.addView(w, LinearLayout.LayoutParams(-1, a.dp(34)).apply { topMargin = a.dp(18) })
            box.addView(a.label("son 7 gün · ${days.sum()} tekrar", 12f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(6), 0, 0) })
        }
        return box
    }

    private fun badge(t: String, c: Int) = a.label(t, 19f, Look.textFor(c)).apply {
        gravity = Gravity.CENTER; background = round(a, 12, soft(c, 46))
    }

    /** Desteye basılı tutunca: içine girmeden yapılacak işler */
    private fun deckMenu(d: Kart.Deck) {
        val acts = ArrayList<Pair<String, () -> Unit>>()
        val due = Kart.dueIn(d)
        if (due > 0) acts += "Tekrar et · $due" to { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_DECK, d.id).putExtra(KartActivity.EXTRA_REVIEW, true)) }
        acts += "Kart ekle" to { a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_DECK, d.id).putExtra(KartActivity.EXTRA_ADD, true)) }
        acts += "Adını değiştir" to { a.ask("Deste adı", d.name) { n -> if (n.isNotBlank()) { d.name = n.trim(); Kart.save(); refresh() } } }
        acts += if (d.archived) "Arşivden çıkar" to { Kart.unarchive(d); a.toast("Arşivden çıktı, kaldığı yerden devam"); refresh() }
            else "Arşivle" to { Kart.archive(d); a.toast("Arşivlendi: günlük tekrara girmez"); refresh() }
        acts += "Sil" to {
            Pencere(a).setTitle("${d.name} silinsin mi?").setMessage("${d.cards.size} kart ve tekrar geçmişi birlikte silinir. Yalnız ara vermek istiyorsan arşivle.")
                .setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> Kart.decks.remove(d); Kart.save(); refresh() }.show(); Unit }
        a.choose("${d.name}\n${d.cards.size} kart", acts.map { it.first }) { acts[it].second() }
    }

    private fun deckTile(d: Kart.Deck, pay: Map<Long, Int> = Kart.shares()): View {
        val c = tone(d); val due = Kart.dueIn(d, pay)
        val v = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14)); background = a.cardBg(18) }
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(badge(glyph(d), c), LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
        top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        if (due > 0) top.addView(a.label("bugün $due", 12f, Look.textFor(c)).apply { setPadding(a.dp(9), a.dp(4), a.dp(9), a.dp(4)); background = round(a, 11, soft(c)) })
        v.addView(top)
        v.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        v.addView(a.label(d.name, 16f).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        val l = Kart.learned(d)
        v.addView(a.label(if (d.cards.isEmpty()) "boş · kart ekle" else "$l / ${d.cards.size} yerleşti", 12f, Look.gray).apply { setPadding(0, a.dp(2), 0, a.dp(7)) })
        v.addView(Bar(a, if (d.cards.isEmpty()) 0f else l.toFloat() / d.cards.size, c), LinearLayout.LayoutParams(-1, a.dp(4)))
        v.setOnClickListener { a.buzz(); open(d) }
        v.setOnLongClickListener { a.buzz(); deckMenu(d); true }
        return v
    }

    private fun readyTile(key: String, name: String): View {
        val v = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(14), a.dp(10), a.dp(12), a.dp(10))
            background = GradientDrawable().apply { cornerRadius = a.dp(16).toFloat(); setStroke(a.dp(1), Look.dim, a.dp(5).toFloat(), a.dp(4).toFloat()) } }
        v.addView(a.label(name.substringBefore(" ("), 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        v.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        v.addView(a.label((if (name.contains("(")) name.substringAfter("(").removeSuffix(")") + " kart · " else "") + "önizle  ›", 12f, Look.accent))
        // önce önizleme: kartlar çevrilerek görülür, beğenilirse eklenir
        v.setOnClickListener { a.buzz(); a.startActivity(Intent(a, KartActivity::class.java).putExtra(KartActivity.EXTRA_READY, key)) }
        return v
    }

    /** İlerleme halkası, ortasında sayı */
    private class RingView(ctx: Context, private val f: Float, private val t: String) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Look.fg; typeface = Look.font }
        override fun onDraw(c: Canvas) {
            val w = context.dp(7).toFloat(); p.strokeWidth = w
            val r = RectF(w, w, width - w, height - w)
            p.color = Look.cardStroke; c.drawOval(r, p)
            p.color = Look.accent; if (f > 0f) c.drawArc(r, -90f, 360f * f, false, p)
            tp.textSize = height * 0.32f
            c.drawText(Dil.t(t), width / 2f, height / 2f - (tp.ascent() + tp.descent()) / 2, tp)
        }
    }
}

/** İnce ilerleme çizgisi */
class Bar(ctx: Context, private val f: Float, private val tone: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val r = height / 2f
        p.color = Look.cardStroke; c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
        if (f > 0f) { p.color = tone; c.drawRoundRect(0f, 0f, (width * f).coerceAtLeast(height.toFloat()), height.toFloat(), r, r, p) }
    }
}

/** Satıra sığmayınca alta geçen dizi; rtl: sağdan sola (Arapça kelimeler) */
class FlowLayout(ctx: Context, private val rtl: Boolean, private val gap: Int, private val start: Boolean = false) : ViewGroup(ctx) {
    private fun rows(w: Int): List<List<View>> {
        val out = ArrayList<ArrayList<View>>(); var x = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (out.isEmpty() || x + v.measuredWidth > w) { out += arrayListOf<View>(); x = 0 }
            out.last() += v; x += v.measuredWidth + gap
        }
        return out
    }
    override fun onMeasure(wm: Int, hm: Int) {
        val w = MeasureSpec.getSize(wm)
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        val r = rows(w)
        setMeasuredDimension(w, r.sumOf { row -> row.maxOf { it.measuredHeight } } + gap * (r.size - 1).coerceAtLeast(0))
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var y = 0; val w = r - l
        for (row in rows(w)) {
            val h = row.maxOf { it.measuredHeight }; val rw = row.sumOf { it.measuredWidth } + gap * (row.size - 1)
            var x = if (rtl) (w + rw) / 2 else if (start) 0 else (w - rw) / 2
            for (v in row) {
                if (rtl) { v.layout(x - v.measuredWidth, y, x, y + h); x -= v.measuredWidth + gap }
                else { v.layout(x, y, x + v.measuredWidth, y + h); x += v.measuredWidth + gap }
            }
            y += h + gap
        }
    }
}
