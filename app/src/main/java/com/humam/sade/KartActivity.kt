package com.humam.sade

import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Tekrar kartları: deste (kart ekle, düzenle, sil, ara) ve tam ekran tekrar (kart dokununca döner).
 * EXTRA_REVIEW: doğrudan bugünkü tekrar. EXTRA_DECK: o deste.
 */
class KartActivity : BaseActivity() {

    companion object { const val EXTRA_REVIEW = "review"; const val EXTRA_DECK = "deck" }

    private var queue = ArrayList<Pair<Kart.Deck, Kart.Card>>()
    private var done = 0
    private var reviewDeck: Kart.Deck? = null
    private var openDeck: Kart.Deck? = null
    private var inReview = false
    /** Geri basınca: doğrudan açılan deste ya da tekrar, geldiği yere döner */
    private var direct = false
    private val homePage by lazy { KartPage(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Kart.init(this)
        val d = Kart.decks.firstOrNull { it.id == intent.getLongExtra(EXTRA_DECK, -1) }
        when {
            intent.getBooleanExtra(EXTRA_REVIEW, false) && Kart.dueCount() > 0 -> { direct = true; startReview(null) }
            d != null -> { direct = true; deck(d) }
            else -> home()
        }
    }

    override fun onBack() {
        when {
            inReview && openDeck != null -> { inReview = false; deck(openDeck!!) }
            direct -> finish()
            inReview || openDeck != null -> home()
            else -> finish()
        }
    }

    private fun home() { openDeck = null; inReview = false; homePage.refresh(); setContentView(homePage.view) }
    override fun onResume() { super.onResume(); if (!inReview && openDeck == null) homePage.refresh() }

    private fun confirm(title: String, msg: String, ok: () -> Unit) {
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle(title).setMessage(msg)
            .setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> ok() }.show()
    }

    private fun btn(t: String, fill: Int, text: Int, stroke: Int = 0, size: Float = 17f, click: () -> Unit) = label(t, size, text).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(14), dp(12), dp(14)); background = KartPage.round(this@KartActivity, 16, fill, stroke)
        setOnClickListener { buzz(); click() }
    }

    // ---------------------------------------------------------------- deste

    private fun deck(d: Kart.Deck, keepQuery: String = "") {
        openDeck = d; inReview = false
        val tone = KartPage.tone(d)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(40)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("‹", 28f, Look.gray).apply { setPadding(0, 0, dp(18), dp(4)); setOnClickListener { onBack() } })
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(label("⋯", 24f, Look.gray).apply { setPadding(dp(16), 0, dp(2), dp(4)); setOnClickListener { buzz(); deckMenu(d) } })
        col.addView(top)
        col.addView(label(d.name, 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        val due = Kart.dueCards(d).size; val l = Kart.learned(d)
        col.addView(label("${d.cards.size} kart · $l yerleşti" + (if (due > 0) " · bugün $due" else ""), 14f, Look.gray).apply { setPadding(0, dp(4), 0, dp(10)) })
        col.addView(Bar(this, if (d.cards.isEmpty()) 0f else l.toFloat() / d.cards.size, tone), LinearLayout.LayoutParams(-1, dp(5)))
        val acts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (due > 0) acts.addView(btn("Tekrar et · $due", Look.accent, Look.bg) { startReview(d) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })
        acts.addView(btn("+ Kart", Look.card, Look.fg, Look.cardStroke) { editCard(d, null) }, LinearLayout.LayoutParams(0, -2, if (due > 0) 0.6f else 1f))
        col.addView(acts, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun fill(q: String) {
            list.removeAllViews()
            val n = fold(q)
            val shown = d.cards.filter { n.isEmpty() || fold(it.f).contains(n) || fold(it.b).contains(n) || fold(it.okunus).contains(n) || fold(it.src).contains(n) }
            for (c in shown) list.addView(cardRow(d, c, tone) { deck(d, q) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            if (shown.isEmpty()) list.addView(label(if (d.cards.isEmpty()) "Bu deste boş. İlk kartını ekle." else "Bulunamadı.", 15f, Look.gray).apply { setPadding(0, dp(20), 0, 0) })
        }
        if (d.cards.size > 8) col.addView(styleField(EditText(this)).apply {
            hint = "Destede ara"; isSingleLine = true; setText(keepQuery)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = fill(s?.toString() ?: "")
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        col.addView(list)
        fill(keepQuery)
        col.isFocusableInTouchMode = true
        setContentView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(col) })
    }

    /** Arama: harf büyüklüğü ve Arapça harekeler fark etmez */
    private fun fold(s: String) = s.lowercase(java.util.Locale("tr")).filter { it !in '\u064B'..'\u0652' && it != '\u0670' }.trim()

    private fun cardRow(d: Kart.Deck, c: Kart.Card, tone: Int, again: () -> Unit): View {
        val t = Kart.today()
        val ar = Kart.isArabic(c.f)
        val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(13), dp(16), dp(13)); background = cardBg(16) }
        v.addView(label(if (d.kind == Kart.HADIS) c.b else c.f, if (ar) 21f else 16f).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
            if (ar) { textDirection = View.TEXT_DIRECTION_RTL; includeFontPadding = false; setLineSpacing(0f, 0.8f); Kelime.font(this@KartActivity)?.let { typeface = it } }
        }, LinearLayout.LayoutParams(-1, -2))
        val second = if (d.kind == Kart.HADIS) c.src else c.b.substringBefore('\n')
        if (second.isNotEmpty()) v.addView(label(second, 14f, Look.gray).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(3), 0, 0) })
        val w = when { c.isNew -> "yeni"; c.due <= t -> "bugün"; c.due - t == 1 -> "yarın"; else -> "${c.due - t} gün sonra" }
        v.addView(label(w, 12f, if (!c.isNew && c.due <= t) Look.textFor(tone) else Look.dim).apply { setPadding(0, dp(4), 0, 0) })
        v.setOnClickListener { buzz(); editCard(d, c) }
        v.setOnLongClickListener {
            choose(c.f.take(60), listOf("Düzenle", "Başka desteye taşı", "Sil")) { k ->
                when (k) {
                    0 -> editCard(d, c)
                    1 -> { val o = Kart.decks.filter { it !== d }
                        if (o.isEmpty()) toast("Başka deste yok") else choose("Hangi desteye?", o.map { it.name }) { i -> d.cards.remove(c); o[i].cards.add(c); Kart.save(); again() } }
                    else -> confirm("Kart silinsin mi?", c.f.take(80)) { d.cards.remove(c); Kart.save(); again() }
                }
            }
            true
        }
        return v
    }

    private fun deckMenu(d: Kart.Deck) = choose(d.name, listOf("Adını değiştir", "Kart türü: ${Kart.KINDS[d.kind].substringBefore(":")}", "Desteyi sil")) { w ->
        when (w) {
            0 -> ask("Deste adı", d.name) { n -> if (n.isNotBlank()) { d.name = n.trim(); Kart.save(); deck(d) } }
            1 -> choose("Kart türü\nKart eklerken çıkan alanları belirler; mevcut kartlar değişmez.", Kart.KINDS) { k -> d.kind = k; Kart.save(); deck(d) }
            else -> confirm("${d.name} silinsin mi?", "${d.cards.size} kart ve tekrar geçmişi birlikte silinir.") { Kart.decks.remove(d); Kart.save(); if (direct) finish() else home() }
        }
    }

    // ---------------------------------------------------------------- kart düzenleme

    /** Alanlar destenin türüne göre: genel (ön/arka), Arapça (ifade, okunuş, anlam, kelimeler, yer), hadis (metin, kaynak, hatırlatıcı) */
    private fun editCard(d: Kart.Deck, c: Kart.Card?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(8)) }
        fun field(name: String, v: String, hint: String = "", lines: Int = 1, arabic: Boolean = false): EditText {
            box.addView(label(name, 13f, Look.gray).apply { setPadding(dp(2), dp(12), 0, dp(4)) })
            return styleField(EditText(this)).apply {
                this.hint = hint; setText(v); minLines = lines; maxLines = 12
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or (if (arabic) InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
                if (arabic) { textSize = 22f; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@KartActivity)?.let { typeface = it } }
                box.addView(this, LinearLayout.LayoutParams(-1, -2))
            }
        }
        val arabic = d.kind == Kart.ARAPCA; val hadis = d.kind == Kart.HADIS
        val f: EditText; val b: EditText; var ok: EditText? = null; var src: EditText? = null
        val words = ArrayList<Pair<String, EditText>>()
        if (hadis) {
            b = field("Hadis", c?.b ?: "", "Hadisin metni", 4)
            src = field("Kaynak", c?.src ?: "", "ör. Buhârî, Îmân 4")
            f = field("Ön yüzde görünen hatırlatıcı", c?.f ?: "", "Boş bırakırsan hadisin başı yazılır")
        } else {
            f = field(if (arabic) "Arapça" else "Ön yüz", c?.f ?: "", if (arabic) "" else "Soru, kelime, terim", 1, arabic)
            if (arabic) ok = field("Okunuş", c?.okunus ?: "", "İstersen")
            b = field(if (arabic) "Anlam" else "Arka yüz", c?.b ?: "", if (arabic) "Türkçesi" else "Cevap, anlam", 2)
            if (arabic) {
                val wb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                fun current() = words.map { it.first to it.second.text.toString().trim() }
                fun rows(l: List<Pair<String, String>>) {
                    wb.removeAllViews(); words.clear()
                    for ((ar, tr) in l) {
                        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        val e = styleField(EditText(this)).apply { setText(tr); hint = "anlamı"; isSingleLine = true; textSize = 15f; setPadding(dp(12), dp(8), dp(12), dp(8)) }
                        r.addView(e, LinearLayout.LayoutParams(0, -2, 1f))
                        r.addView(label(ar, 20f).apply { gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@KartActivity)?.let { typeface = it } }, LinearLayout.LayoutParams(dp(112), -2))
                        wb.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
                        words += ar to e
                    }
                }
                box.addView(label("Kelime kelime", 13f, Look.gray).apply { setPadding(dp(2), dp(14), 0, dp(2)) })
                box.addView(wb)
                box.addView(label("Arapçayı kelimelere ayır", 15f, Look.accent).apply {
                    setPadding(dp(2), dp(10), 0, dp(6))
                    setOnClickListener { buzz(); if (f.text.isBlank()) toast("Önce Arapçayı yaz") else rows(Kelime.resplit(f.text.toString(), current())) }
                })
                rows(c?.words ?: emptyList())
            }
            src = field("Kaynak", c?.src ?: "", if (arabic) "ör. Bakara 2/152" else "İstersen")
        }
        val dlg = android.app.AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle(if (c == null) "Yeni kart" else "Kartı düzenle")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton(if (c == null) "Ekle" else "Kaydet", null)
            .setNeutralButton(if (c == null) "Ekle, yenisi" else "Sil", null)
            .create()
        fun save(): Boolean {
            val bt = b.text.toString().trim()
            val ft = f.text.toString().trim().ifEmpty { if (hadis && bt.isNotEmpty()) Kart.hint(bt) else "" }
            if (ft.isEmpty() || bt.isEmpty()) { toast(if (hadis) "Hadisi yaz" else if (arabic) "Arapçayı ve anlamını yaz" else "İki yüzü de yaz"); return false }
            val k = c ?: Kart.addCard(d, ft, bt)
            k.f = ft; k.b = bt
            ok?.let { k.okunus = it.text.toString().trim() }
            k.src = src?.text?.toString()?.trim() ?: ""
            // Arapça değiştiyse kelimeler de yenilenir; yazılan karşılıklar kalır. Hepsi boşsa kaydedilmez.
            if (arabic) k.words = Kelime.resplit(ft, words.map { it.first to it.second.text.toString().trim() }).takeIf { l -> l.any { it.second.isNotEmpty() } } ?: emptyList()
            Kart.save(); return true
        }
        dlg.setOnShowListener {
            dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { if (save()) { dlg.dismiss(); deck(d) } }
            dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if (c == null) { if (save()) { dlg.dismiss(); toast("Eklendi"); deck(d); editCard(d, null) } }
                else confirm("Kart silinsin mi?", c.f.take(80)) { d.cards.remove(c); Kart.save(); dlg.dismiss(); deck(d) }
            }
        }
        dlg.show()
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    // ---------------------------------------------------------------- tekrar

    private fun startReview(d: Kart.Deck?) {
        reviewDeck = d
        queue = ArrayList(Kart.dueCards(d))
        done = 0
        if (queue.isEmpty()) { toast("Bugünlük tekrar yok"); return }
        inReview = true
        showCard()
    }

    private lateinit var cardBox: FrameLayout
    private lateinit var foot: LinearLayout

    private fun showCard() {
        val (d, c) = queue.firstOrNull() ?: run { finishReview(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(16)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("✕", 20f, Look.gray).apply { setPadding(dp(2), dp(6), dp(16), dp(6)); setOnClickListener { onBack() } })
        top.addView(Bar(this, done.toFloat() / (done + queue.size), Look.accent), LinearLayout.LayoutParams(0, dp(6), 1f))
        top.addView(label("${queue.size}", 15f, Look.gray).apply { setPadding(dp(14), 0, dp(2), 0) })
        root.addView(top)
        cardBox = FrameLayout(this).apply { cameraDistance = 12000 * resources.displayMetrics.density }
        root.addView(cardBox, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(16); bottomMargin = dp(16) })
        foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(foot, LinearLayout.LayoutParams(-1, dp(118)))
        face(d, c, false)
        setContentView(root)
        cardBox.alpha = 0f; cardBox.translationY = dp(18).toFloat()
        cardBox.animate().alpha(1f).translationY(0f).setDuration(180).start()
    }

    /** Kartın bir yüzü: ön yalnız soru; arkada anlam, okunuş, kelime kelime meal ve kaynak */
    private fun face(d: Kart.Deck, c: Kart.Card, back: Boolean) {
        val tone = KartPage.tone(d)
        val ar = Kart.isArabic(c.f)
        cardBox.removeAllViews()
        cardBox.background = KartPage.round(this, 26, Look.card, if (back) KartPage.soft(tone, 170) else Look.cardStroke)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(22), dp(48), dp(22), dp(26)) }
        // hadiste arka yüz metnin tamamıdır; hatırlatıcı tekrar yazılmaz
        if (!back || d.kind != Kart.HADIS) inner.addView(label(c.f, if (ar) (if (back) 27f else 36f) else if (back) 18f else 25f, if (back && !ar) Look.gray else Look.fg).apply {
            gravity = Gravity.CENTER; setLineSpacing(0f, if (ar) 0.82f else 1.25f)
            if (ar) { textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@KartActivity)?.let { typeface = it } }
        }, LinearLayout.LayoutParams(-1, -2))
        if (back) {
            if (c.okunus.isNotEmpty()) inner.addView(label(c.okunus, 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0); typeface = Typeface.create(Look.font, Typeface.ITALIC) })
            if (d.kind != Kart.HADIS) inner.addView(View(this).apply { setBackgroundColor(KartPage.soft(tone, 150)) }, LinearLayout.LayoutParams(dp(36), dp(2)).apply { topMargin = dp(18); bottomMargin = dp(18) })
            inner.addView(label(c.b, if (c.b.length > 220) 17f else 20f).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.28f) })
            if (c.words.isNotEmpty()) inner.addView(wordFlow(c.words, tone), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
            if (c.src.isNotEmpty()) inner.addView(label(c.src, 13f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0) })
        }
        cardBox.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(inner)
            if (!back) inner.setOnClickListener { flip(d, c) } }, FrameLayout.LayoutParams(-1, -1))
        cardBox.addView(label(d.name, 12f, Look.textFor(tone)).apply { setPadding(dp(11), dp(5), dp(11), dp(5)); background = KartPage.round(this@KartActivity, 12, KartPage.soft(tone)) },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(16) })

        foot.removeAllViews()
        if (!back) {
            foot.addView(btn("Cevabı göster", Look.accent, Look.bg, size = 18f) { flip(d, c) }, LinearLayout.LayoutParams(-1, dp(60)))
            foot.addView(label("Önce kendin hatırlamaya çalış", 13f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
            return
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun big(t: String, g: Int, col: Int, end: Boolean) = row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = KartPage.round(this@KartActivity, 16, KartPage.soft(col, 40), col)
            addView(label(t, 17f, col).apply { gravity = Gravity.CENTER })
            addView(label(if (g == 0) "birazdan yine" else Kart.preview(c, g) + " sonra", 12f, Look.gray).apply { gravity = Gravity.CENTER })
            setOnClickListener { buzz(); grade(g) }
        }, LinearLayout.LayoutParams(0, dp(64), 1f).apply { if (end) marginStart = dp(6) else marginEnd = dp(6) })
        big("Bilemedim", 0, Look.red, false); big("Bildim", 2, Look.SWATCH[0].second.let { Look.textFor(it) }, true)
        foot.addView(row)
        val small = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun mini(t: String, g: Int) = small.addView(label("$t · ${Kart.preview(c, g)}", 14f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(10)); setOnClickListener { buzz(); grade(g) } }, LinearLayout.LayoutParams(0, -2, 1f))
        mini("Zor bildim", 1); mini("Çok kolay", 3)
        foot.addView(small)
    }

    /** Kelimeler sağdan sola; her kutuda üstte Arapça, altta karşılığı */
    private fun wordFlow(words: List<Pair<String, String>>, tone: Int) = FlowLayout(this, rtl = true, gap = dp(7)).apply {
        for ((ar, tr) in words) addView(LinearLayout(this@KartActivity).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(11), dp(5), dp(11), dp(8))
            background = KartPage.round(this@KartActivity, 12, KartPage.soft(tone, 26))
            addView(label(ar, 20f).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@KartActivity)?.let { typeface = it } })
            addView(label(tr.ifEmpty { "·" }, 13f, Look.gray).apply { gravity = Gravity.CENTER })
        })
    }

    private var flipping = false
    private fun flip(d: Kart.Deck, c: Kart.Card) {
        if (flipping) return
        flipping = true; buzz()
        cardBox.animate().rotationY(90f).setDuration(130).withEndAction {
            face(d, c, true); cardBox.rotationY = -90f
            cardBox.animate().rotationY(0f).setDuration(150).withEndAction { flipping = false }.start()
        }.start()
    }

    private fun grade(g: Int) {
        if (flipping || queue.isEmpty()) return
        val (d, c) = queue.removeAt(0)
        val again = Kart.answer(c, g)
        if (again) queue.add(minOf(queue.size, 3), d to c)   // birkaç kart sonra yeniden
        else done++
        showCard()
    }

    private fun finishReview() {
        inReview = false
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(28), dp(28), dp(28)) }
        col.addView(label("✓", 44f, Look.SWATCH[0].second.let { Look.textFor(it) }).apply { gravity = Gravity.CENTER; background = KartPage.round(this@KartActivity, 48, KartPage.soft(Look.SWATCH[0].second)) }, LinearLayout.LayoutParams(dp(96), dp(96)))
        col.addView(label("Bugünlük bu kadar", 26f).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, 0) })
        col.addView(label("$done kart tekrar edildi. Az ama her gün: kalıcı olan böyle olur.", 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(34)); setLineSpacing(0f, 1.2f) })
        col.addView(btn("Tamam", Look.accent, Look.bg) { if (reviewDeck != null) deck(reviewDeck!!) else if (direct) finish() else home() }, LinearLayout.LayoutParams(-1, -2))
        setContentView(col)
    }
}
