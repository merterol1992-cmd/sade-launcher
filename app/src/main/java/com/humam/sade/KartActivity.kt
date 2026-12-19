package com.humam.sade

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Tekrar kartları: desteler, kart ekleme ve günlük tekrar.
 * EXTRA_REVIEW ile açılınca doğrudan bugünkü tekrara başlar (bekleme ekranından "Kart tekrarı").
 */
class KartActivity : BaseActivity() {

    companion object { const val EXTRA_REVIEW = "review" }

    private lateinit var body: LinearLayout
    private var queue = ArrayList<Pair<Kart.Deck, Kart.Card>>()
    private var done = 0
    private var reviewDeck: Kart.Deck? = null
    private var openDeck: Kart.Deck? = null
    private var inReview = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Kart.init(this)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(24)) }
        setContentView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(body) })
        if (intent.getBooleanExtra(EXTRA_REVIEW, false) && Kart.dueCount() > 0) startReview(null) else home()
    }

    override fun onBack() {
        when {
            inReview -> { inReview = false; if (openDeck != null) deck(openDeck!!) else home() }
            openDeck != null -> { openDeck = null; home() }
            else -> finish()
        }
    }

    private fun confirm(title: String, msg: String, ok: () -> Unit) {
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle(title).setMessage(msg)
            .setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> ok() }.show()
    }

    private fun h1(t: String) = body.addView(label(t, 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
    private fun p(t: String, c: Int = Look.gray) = body.addView(label(t, 14f, c).apply { setPadding(0, dp(4), 0, dp(10)); setLineSpacing(0f, 1.2f) })
    private fun btn(t: String, primary: Boolean = true, click: () -> Unit) = label(t, 17f, if (primary) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(20), dp(13), dp(20), dp(13))
        background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); if (primary) setColor(Look.accent) else setStroke(dp(1), Look.cardStroke) }
        setOnClickListener { buzz(); click() }
    }
    private fun row(t: String, sub: String, click: () -> Unit, long: (() -> Unit)? = null) = body.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = cardBg(14)
        addView(label(t, 17f).apply { maxLines = 2 })
        if (sub.isNotEmpty()) addView(label(sub, 13f, Look.gray))
        setOnClickListener { buzz(); click() }
        long?.let { l -> setOnLongClickListener { l(); true } }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

    // ---------------------------------------------------------------- desteler

    private fun home() {
        body.removeAllViews(); openDeck = null; inReview = false
        h1("Kartlarım")
        p("Ezber, kelime, terim: ne öğrenmek istiyorsan kart yap. İyi bildiğin kart seyrek, zorlandığın sık gelir; günde birkaç dakika yeter.")
        val due = Kart.dueCards()
        if (due.isNotEmpty()) body.addView(btn("Bugünkü tekrar · ${due.size} kart") { startReview(null) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(8) })
        else if (Kart.decks.isNotEmpty()) p("Bugünlük tekrar bitti. Elinden geleni yaptın.", Look.accent)
        for (d in Kart.decks) {
            val dn = Kart.dueCards(d).size
            val learned = d.cards.count { !it.isNew }
            row(d.name, "${d.cards.size} kart · $learned öğrenildi" + (if (dn > 0) " · bugün $dn" else ""), { deck(d) }) {
                choose(d.name, listOf("Adını değiştir", "Desteyi sil")) { w ->
                    if (w == 0) ask("Deste adı", d.name) { n -> if (n.isNotBlank()) { d.name = n.trim(); Kart.save(); home() } }
                    else confirm("${d.name} silinsin mi?", "${d.cards.size} kart birlikte silinir.") { Kart.decks.remove(d); Kart.save(); home() }
                }
            }
        }
        body.addView(label("+ Yeni deste", 17f, Look.accent).apply {
            setPadding(0, dp(22), 0, dp(8))
            setOnClickListener { buzz(); ask("Deste adı (ör. Anatomi, Arapça kelimeler)", "") { n -> if (n.isNotBlank()) deck(Kart.newDeck(n.trim())) } }
        })
        val ready = Kart.READY.filter { !Kart.hasReady(it.first) }
        if (ready.isNotEmpty()) {
            body.addView(label("Hazır desteler", 13f, Look.gray).apply { setPadding(0, dp(16), 0, dp(2)) })
            for ((k, n) in ready) body.addView(label("+ $n", 16f).apply {
                setPadding(0, dp(10), 0, dp(4))
                setOnClickListener { buzz(); Kart.addReady(k)?.let { toast("${it.cards.size} kart eklendi") }; home() }
            })
        }
    }

    private fun deck(d: Kart.Deck) {
        body.removeAllViews(); openDeck = d; inReview = false
        body.addView(label("‹ Kartlarım", 15f, Look.gray).apply { setPadding(0, 0, 0, dp(8)); setOnClickListener { home() } })
        h1(d.name)
        val dn = Kart.dueCards(d).size
        p("${d.cards.size} kart" + if (dn > 0) " · bugün $dn tekrar" else " · bugünlük tekrar yok")
        if (dn > 0) body.addView(btn("Tekrar et · $dn") { startReview(d) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        body.addView(btn("+ Kart ekle", primary = false) { editCard(d, null) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
        val t = Kart.today()
        for (c in d.cards.sortedBy { if (it.isNew) Int.MAX_VALUE else it.due }) {
            val when_ = when { c.isNew -> "yeni"; c.due <= t -> "bugün"; c.due - t == 1 -> "yarın"; else -> "${c.due - t} gün sonra" }
            row(c.f, when_, { editCard(d, c) }) {
                confirm("Kart silinsin mi?", c.f.take(80)) { d.cards.remove(c); Kart.save(); deck(d) }
            }
        }
    }

    private fun editCard(d: Kart.Deck, c: Kart.Card?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        fun field(hint: String, v: String) = styleField(EditText(this)).apply {
            this.hint = hint; setText(v); minLines = 2
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val f = field("Ön yüz: soru, kelime, ayet başı", c?.f ?: "")
        val b = field("Arka yüz: cevap, anlam", c?.b ?: "")
        box.addView(f); box.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val dlg = android.app.AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle(if (c == null) "Yeni kart" else "Kartı düzenle")
            .setView(box)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton(if (c == null) "Ekle" else "Kaydet", null)
            .apply { if (c == null) setNeutralButton("Ekle, yenisi", null) }
            .create()
        dlg.setOnShowListener {
            fun ok(again: Boolean) {
                val ft = f.text.toString(); val bt = b.text.toString()
                if (ft.isBlank() || bt.isBlank()) { toast("İki yüzü de yaz"); return }
                if (c == null) Kart.addCard(d, ft, bt) else { c.f = ft.trim(); c.b = bt.trim(); Kart.save() }
                if (again) { f.setText(""); b.setText(""); f.requestFocus(); toast("Eklendi") } else { dlg.dismiss(); deck(d) }
            }
            dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { ok(false) }
            dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { ok(true) }
        }
        dlg.setOnDismissListener { if (c == null) deck(d) }
        dlg.show()
    }

    // ---------------------------------------------------------------- tekrar

    private fun startReview(d: Kart.Deck?) {
        reviewDeck = d
        queue = ArrayList(Kart.dueCards(d))
        done = 0
        if (queue.isEmpty()) { toast("Bugünlük tekrar yok"); if (d != null) deck(d) else home(); return }
        inReview = true
        showCard(false)
    }

    private fun showCard(back: Boolean) {
        body.removeAllViews()
        val (d, c) = queue.firstOrNull() ?: run { finishReview(); return }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("✕", 20f, Look.gray).apply { setPadding(0, dp(4), dp(16), dp(4)); setOnClickListener { onBack() } })
        top.addView(label("${d.name} · $done bitti, ${queue.size} kaldı", 13f, Look.gray), LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(top)
        // ilerleme çizgisi
        val total = (done + queue.size).coerceAtLeast(1)
        body.addView(View(this).apply { background = GradientDrawable().apply { setColor(Look.accent); cornerRadius = dp(2).toFloat() } },
            LinearLayout.LayoutParams((resources.displayMetrics.widthPixels - dp(44)) * done / total + dp(4), dp(4)).apply { topMargin = dp(8); bottomMargin = dp(24) })
        val front = label(c.f, if (Kart.isArabic(c.f)) 34f else 24f).apply {
            gravity = Gravity.CENTER; setLineSpacing(0f, 1.25f); setPadding(dp(8), dp(28), dp(8), dp(28))
            if (Kart.isArabic(c.f)) { textDirection = View.TEXT_DIRECTION_RTL; Quran.font?.let { typeface = it } }
        }
        body.addView(front)
        if (!back) {
            body.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            body.addView(btn("Cevabı göster") { showCard(true) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
            body.addView(label("Önce kendin hatırlamaya çalış", 12f, Look.dim).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
            return
        }
        body.addView(View(this).apply { setBackgroundColor(Look.cardStroke) }, LinearLayout.LayoutParams(-1, dp(1)))
        body.addView(label(c.b, 18f).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.3f); setPadding(dp(8), dp(22), dp(8), dp(22)) })
        body.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        body.addView(label("Ne kadar hatırladın?", 13f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(6)) })
        val g = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cols = intArrayOf(Look.red, Look.amber, Look.accent, Look.areaColor("ilim"))
        for (i in 0..3) {
            g.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(4), dp(10), dp(4), dp(10))
                background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setStroke(dp(2), cols[i]) }
                addView(label(Kart.GRADES[i], 15f, cols[i]).apply { gravity = Gravity.CENTER })
                addView(label(Kart.preview(c, i), 11f, Look.gray).apply { gravity = Gravity.CENTER })
                setOnClickListener { buzz(); grade(i) }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        body.addView(g)
    }

    private fun grade(g: Int) {
        val (d, c) = queue.removeAt(0)
        val again = Kart.answer(c, g)
        if (again) queue.add(minOf(queue.size, 3), d to c)   // birkaç kart sonra yeniden
        else done++
        showCard(false)
    }

    private fun finishReview() {
        inReview = false
        body.removeAllViews()
        body.addView(View(this), LinearLayout.LayoutParams(1, dp(80)))
        body.addView(label("Bugünlük bu kadar.", 28f).apply { gravity = Gravity.CENTER; typeface = Look.thin })
        body.addView(label("$done kart tekrar edildi. Az ama her gün: kalıcı olan böyle olur.", 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(30)) })
        body.addView(btn("Tamam") { if (reviewDeck != null) deck(reviewDeck!!) else home() })
    }
}
