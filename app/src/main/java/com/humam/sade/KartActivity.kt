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

    companion object {
        const val EXTRA_REVIEW = "review"; const val EXTRA_DECK = "deck"
        /** Hazır destenin önizlemesi: kartlar eklenmeden çevrilerek görülür */
        const val EXTRA_READY = "ready"
        /** "mix": bütün kartlardan karışık serbest çalışma · "weak": bilemediklerim */
        const val EXTRA_MODE = "mode"
        private const val PICK_TEXT = 7710
    }
    /** Serbest tekrar / önizleme: zamanlama değişmez */
    private var practice = false
    private var previewKey: String? = null
    private var previewDeck: Kart.Deck? = null
    private var practiceTitle = "Serbest tekrar"
    /** Oturumda gösterilen ve ilk gösterimde bilinemeyen kartlar (kimlik ile) */
    private val shown = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Kart.Card, Boolean>())
    private val missed = ArrayList<Pair<Kart.Deck, Kart.Card>>()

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
        intent.getStringExtra(EXTRA_READY)?.let { key -> direct = true; previewReady(key); return }
        when (intent.getStringExtra(EXTRA_MODE)) {
            "mix" -> { direct = true; home(); mixDialog(null); return }
            "weak" -> { direct = true; home(); startWeak(null); return }
        }
        when {
            intent.getBooleanExtra(EXTRA_REVIEW, false) && Kart.dueCount() > 0 -> { direct = true; startReview(null) }
            d != null -> { direct = true; deck(d) }
            else -> home()
        }
    }

    override fun onBack() {
        if (previewKey != null) { finish(); return }
        if (practice) { practice = false; inReview = false; val d = openDeck; if (d != null) { deck(d); return } }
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
        val due = Kart.dueCards(d).size; val l = Kart.learned(d); val weak = Kart.weakCards(d).size
        col.addView(label("${d.cards.size} kart" + (if (due > 0) " · bugün $due" else " · bugünlük bitti") + (if (d.shuffle) " · karışık" else " · sırayla"), 14f, Look.gray).apply { setPadding(0, dp(4), 0, dp(10)) })
        col.addView(Bar(this, if (d.cards.isEmpty()) 0f else l.toFloat() / d.cards.size, tone), LinearLayout.LayoutParams(-1, dp(5)))
        // durum: yeni / öğreniliyor / yerleşti / bilemediklerim (dokununca çalışılır)
        if (d.cards.isNotEmpty()) {
            val st = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
            fun stat(n: Int, t: String, c: Int, click: (() -> Unit)? = null) = st.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
                background = KartPage.round(this@KartActivity, 12, if (click != null && n > 0) KartPage.soft(c, 34) else 0, if (click != null && n > 0) c else Look.cardStroke)
                addView(label("$n", 18f, if (n > 0) c else Look.dim).apply { gravity = Gravity.CENTER })
                addView(label(t, 11f, Look.gray).apply { gravity = Gravity.CENTER })
                if (click != null && n > 0) setOnClickListener { buzz(); click() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
            stat(Kart.fresh(d), "yeni", Look.fg); stat(Kart.learning(d), "öğreniliyor", Look.fg); stat(l, "yerleşti", Look.textFor(Look.SWATCH[0].second))
            stat(weak, "bilemediklerim", Look.red) { startWeak(d) }
            col.addView(st)
        }
        if (d.archived) col.addView(btn("Arşivde · tekrar günleri donuk  ·  Arşivden çıkar", Look.card, Look.fg, Look.accent) {
            Kart.unarchive(d); toast("Arşivden çıktı, kaldığı yerden devam"); deck(d) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        val acts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (due > 0) acts.addView(btn("Tekrar et · $due", Look.accent, Look.bg) { startReview(d) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })
        else if (d.cards.isNotEmpty()) acts.addView(btn("Karışık çalış", Look.card, Look.fg, Look.accent) { mixDialog(d) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(10) })
        acts.addView(btn("+ Kart", Look.card, Look.fg, Look.cardStroke) { editCard(d, null) }, LinearLayout.LayoutParams(0, -2, 0.6f))
        col.addView(acts, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        // toplu ekleme: metinden/dosyadan, yapay zekâ komutu; dışa aktarma
        val links = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun link(t: String, click: () -> Unit) = links.addView(label(t, 14f, Look.accent).apply { setPadding(0, dp(12), dp(18), dp(4)); setOnClickListener { buzz(); click() } })
        link("İçe aktar") { importDialog(d) }
        link("Yapay zekâ ile hazırla") { promptDialog(d) }
        if (d.cards.isNotEmpty()) link("Dışa aktar") { exportDeck(d) }
        col.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(links) })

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
            choose(c.f.take(60), listOf("Düzenle", "Önizle", "Başka desteye taşı", "Sil")) { k0 ->
                val k = if (k0 >= 1) k0 - 1 else -1
                when {
                    k0 == 0 -> editCard(d, c)
                    k0 == 1 -> startPractice(listOf(d to c), null)
                    k == 1 -> { val o = Kart.decks.filter { it !== d }
                        if (o.isEmpty()) toast("Başka deste yok") else choose("Hangi desteye?", o.map { it.name }) { i -> d.cards.remove(c); o[i].cards.add(c); Kart.save(); again() } }
                    else -> confirm("Kart silinsin mi?", c.f.take(80)) { d.cards.remove(c); Kart.save(); again() }
                }
            }
            true
        }
        return v
    }

    private fun deckMenu(d: Kart.Deck) = choose(d.name, listOf("Serbest çalış (tekrar günleri değişmez)", "İçe aktar", "Yapay zekâ ile kart hazırla", "Dışa aktar",
        "Adını değiştir", "Kart türü: ${Kart.KINDS[d.kind].substringBefore(":")}", if (d.shuffle) "Sıra: karışık  ›  sıraya koy" else "Sıra: sırayla  ›  karıştır", if (d.archived) "Arşivden çıkar" else "Arşivle", "Desteyi sil")) { w ->
        when (w) {
            0 -> if (d.cards.isEmpty()) toast("Deste boş") else mixDialog(d)
            6 -> { d.shuffle = !d.shuffle; Kart.save(); toast(if (d.shuffle) "Kartlar karışık gelecek" else "Kartlar eklendiği sırayla gelecek"); deck(d) }
            1 -> importDialog(d)
            2 -> promptDialog(d)
            3 -> exportDeck(d)
            4 -> ask("Deste adı", d.name) { n -> if (n.isNotBlank()) { d.name = n.trim(); Kart.save(); deck(d) } }
            7 -> if (d.archived) { Kart.unarchive(d); toast("Arşivden çıktı, kaldığı yerden devam"); deck(d) }
                else confirm("${d.name} arşivlensin mi?", "Günlük tekrara ve karışık çalışmaya girmez. Tekrar günleri donar; arşivden çıkarınca kaldığı yerden devam eder.") {
                    Kart.archive(d); toast("Arşivlendi"); if (direct) finish() else home() }
            5 -> choose("Kart türü\nKart eklerken çıkan alanları belirler; mevcut kartlar değişmez.", Kart.KINDS) { k -> d.kind = k; Kart.save(); deck(d) }
            else -> confirm("${d.name} silinsin mi?", "${d.cards.size} kart ve tekrar geçmişi birlikte silinir.") { Kart.decks.remove(d); Kart.save(); if (direct) finish() else home() }
        }
    }

    // ---------------------------------------------------------------- içe / dışa aktarma

    private var importField: EditText? = null

    /** Metin yapıştır ya da dosya seç: her satır bir kart ("ön | arka") */
    private fun importDialog(d: Kart.Deck) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(8)) }
        box.addView(label("Her satır bir kart:\n${Kart.formatHelp(d.kind)}", 14f, Look.gray).apply { setPadding(dp(2), dp(4), 0, dp(8)); setLineSpacing(0f, 1.2f) })
        val clip = runCatching { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull() ?: ""
        val countTv = label("", 13f, Look.accent).apply { setPadding(dp(2), dp(6), 0, 0) }
        val et = styleField(EditText(this)).apply {
            hint = "kitâb | kitap\nqalam | kalem"
            minLines = 6; maxLines = 14; gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            if (Kart.parse(clip, d.kind).isNotEmpty()) setText(clip)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) { val n = Kart.parse(s?.toString() ?: "", d.kind).size; countTv.text = if (n > 0) "$n kart okunuyor" else "" }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        importField = et
        box.addView(et, LinearLayout.LayoutParams(-1, -2)); box.addView(countTv)
        countTv.text = Kart.parse(et.text.toString(), d.kind).size.let { if (it > 0) "$it kart okunuyor" else "" }
        box.addView(label("Dosyadan seç (.txt, .csv)  ›", 15f, Look.accent).apply {
            setPadding(dp(2), dp(14), 0, dp(4))
            setOnClickListener {
                buzz()
                val i = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("text/*")
                    .putExtra(android.content.Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/csv", "text/comma-separated-values", "text/tab-separated-values"))
                @Suppress("DEPRECATION") runCatching { startActivityForResult(i, PICK_TEXT) }.onFailure { toast("Dosya seçici açılamadı") }
            }
        })
        box.addView(label("Yapay zekâ ile hazırla  ›", 15f, Look.accent).apply { setPadding(dp(2), dp(10), 0, dp(4)); setOnClickListener { buzz(); promptDialog(d) } })
        android.app.AlertDialog.Builder(this, Look.dialogTheme)
            .setTitle("İçe aktar · ${d.name}")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("Vazgeç") { _, _ -> importField = null }
            .setPositiveButton("Ekle") { _, _ ->
                val n = Kart.import(d, et.text.toString()); importField = null
                toast(if (n > 0) "$n kart eklendi" else "Kart okunamadı: satırlar \"ön | arka\" biçiminde olmalı")
                deck(d)
            }
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: android.content.Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(req, res, data)
        if (req != PICK_TEXT || res != RESULT_OK) return
        val uri = data?.data ?: return
        val t = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: run { toast("Dosya okunamadı"); return }
        importField?.setText(t.removePrefix("\uFEFF"))
    }

    /** Hazır komut: yapay zekâya ver, çıkan satırları içe aktar */
    private fun promptDialog(d: Kart.Deck) {
        ask("Hangi konu? (ör. kalp anatomisi, Yasin suresindeki kelimeler)", "") { topic ->
            if (topic.isBlank()) return@ask
            val p = Kart.prompt(d.kind, topic.trim())
            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("komut", p))
            android.app.AlertDialog.Builder(this, Look.dialogTheme)
                .setTitle("Komut kopyalandı")
                .setMessage("$p\n\n1. ChatGPT, Claude ya da Gemini'ye yapıştır.\n2. Çıkan satırların hepsini kopyala.\n3. Buraya dönüp \"İçe aktar\" de; kopyaladığın metin kendiliğinden gelir.\n\nYapay zekâ hata yapabilir: özellikle ayet, hadis ve harekeleri kontrol et.")
                .setNegativeButton("Tamam", null)
                .setPositiveButton("İçe aktar") { _, _ -> importDialog(d) }
                .show()
        }
    }

    /** Desteyi metin olarak paylaş (WhatsApp, e-posta, dosya); aynı biçimle geri içe aktarılır */
    private fun exportDeck(d: Kart.Deck) {
        val t = Kart.export(d)
        val f = java.io.File(ShareProvider.dir(this), "${d.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "kartlar" }}.txt")
        runCatching { f.writeText(t) }
        val uri = ShareProvider.uriFor(f)
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_STREAM, uri).putExtra(android.content.Intent.EXTRA_TEXT, t.take(60000))
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = android.content.ClipData.newRawUri("kartlar", uri) }
        runCatching { startActivity(android.content.Intent.createChooser(i, "${d.name} · ${d.cards.size} kart")) }
    }

    // ---------------------------------------------------------------- serbest tekrar ve önizleme

    /** Zamanlamayı değiştirmeden çevirerek bakmak: önizleme, bugünlük bitince yine de tekrar */
    /** Karışık çalışma: bütün destelerden (ya da bir desteden), destelerin büyüklüğü oranında */
    private fun mixDialog(d: Kart.Deck?) {
        if (d == null) { pickDecks(); return }
        sizeDialog(d.cards.map { d to it }, "${d.name} · karışık çalış", "${d.name} · karışık")
    }

    /** Karışık çalışma için deste seçimi: seçim hatırlanır, arşivdekiler listede yok */
    private fun pickDecks() {
        val act = Kart.active().filter { it.cards.isNotEmpty() }
        if (act.isEmpty()) { toast("Henüz kart yok"); return }
        val sel = Kart.mixDecks().toMutableSet()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(6), dp(20), dp(4)) }
        val sum = label("", 14f, Look.accent).apply { setPadding(dp(2), dp(4), 0, dp(10)) }
        val checks = ArrayList<android.widget.CheckBox>()
        fun upd() { val s = act.filter { it in sel }; sum.text = if (s.isEmpty()) "Deste seç" else "${s.size} deste · ${s.sumOf { it.cards.size }} kart" }
        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun q(t: String, all: Boolean) = quick.addView(label(t, 14f, Look.accent).apply {
            setPadding(dp(2), dp(4), dp(22), dp(8)); setOnClickListener { buzz(); sel.clear(); if (all) sel += act; checks.forEachIndexed { i, c -> c.isChecked = act[i] in sel }; upd() } })
        q("Hepsi", true); q("Hiçbiri", false)
        box.addView(quick); box.addView(sum)
        for (x in act) box.addView(android.widget.CheckBox(this).apply {
            text = "${x.name}  ·  ${x.cards.size}"; textSize = 16f; setTextColor(Look.fg); isChecked = x in sel
            buttonTintList = android.content.res.ColorStateList.valueOf(KartPage.tone(x)); setPadding(dp(6), dp(10), 0, dp(10))
            setOnCheckedChangeListener { _, v -> if (v) sel += x else sel -= x; upd() }
            checks += this
        })
        upd()
        val arch = Kart.archivedDecks().size
        if (arch > 0) box.addView(label("Arşivdeki $arch deste burada yok.", 12f, Look.gray).apply { setPadding(dp(2), dp(10), 0, 0) })
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Karışık çalış")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("Vazgeç") { _, _ -> if (direct && !inReview) finish() }
            .setPositiveButton("Devam") { _, _ ->
                val s = act.filter { it in sel }
                if (s.isEmpty()) { toast("En az bir deste seç"); pickDecks(); return@setPositiveButton }
                Kart.setMixDecks(s)
                sizeDialog(s.flatMap { x -> x.cards.map { x to it } }, "Kaç kart?\nSeçtiğin desteler büyüklükleri oranında karışık gelir; tekrar günleri değişmez.", "Karışık çalışma")
            }.show()
    }

    private fun sizeDialog(all: List<Pair<Kart.Deck, Kart.Card>>, title: String, sessionTitle: String) {
        if (all.isEmpty()) { toast("Henüz kart yok"); return }
        val sizes = listOf(20, 50).filter { it < all.size }
        val opts = sizes.map { "$it kart" } + "Hepsi · ${all.size} kart"
        choose(title, opts) { w ->
            val n = sizes.getOrNull(w) ?: all.size
            loading { startPractice(Kart.order(all).take(n), null, sessionTitle) }
        }
    }

    private fun startWeak(d: Kart.Deck?) {
        val w = Kart.weakCards(d)
        if (w.isEmpty()) { toast("Bilemediğin kart yok"); return }
        loading { startPractice(Kart.order(w), null, "Bilemediklerim") }
    }

    /** Kısa bir "karıştırılıyor" ekranı: ne olduğunu gösterir, gecikme hissettirmez */
    private fun loading(then: () -> Unit) {
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(android.widget.ProgressBar(this@KartActivity), LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(label("Kartlar karıştırılıyor…", 15f, Look.gray).apply { setPadding(0, dp(14), 0, 0) })
        })
        handler.postDelayed({ if (!isFinishing) then() }, 350)
    }

    private fun startPractice(cards: List<Pair<Kart.Deck, Kart.Card>>, previewOf: String?, title: String = "Serbest tekrar") {
        if (cards.isEmpty()) { toast("Kart yok"); return }
        practice = true; previewKey = previewOf; practiceTitle = title; shown.clear(); missed.clear()
        reviewDeck = cards.first().first.takeIf { d -> cards.all { it.first === d } && d.id != previewDeck?.id }
        queue = ArrayList(cards); done = 0
        inReview = true
        showCard()
    }

    private fun previewReady(key: String) {
        toast("Hazırlanıyor…")
        Thread {
            val d = runCatching { Kart.buildReady(this, key) }.getOrNull()
            runOnUiThread {
                if (d == null || d.cards.isEmpty()) {
                    toast(if (key == "ezber") "Önce Ahiret Yolum › Ezber'e Kur'an'dan ayet ekle" else "Deste hazırlanamadı"); finish(); return@runOnUiThread
                }
                previewDeck = d
                startPractice((if (d.shuffle) d.cards.shuffled() else d.cards).take(12).map { d to it }, key)
            }
        }.start()
    }

    private fun addPreviewed() {
        val key = previewKey ?: return
        Kart.addReady(key, this)?.let { toast("${it.cards.size} kart eklendi") }
        previewKey = null; finish()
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
        practice = false; previewKey = null; shown.clear(); missed.clear()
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
        if (previewKey != null) top.addView(label("Desteyi ekle", 14f, Look.bg).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6)); background = KartPage.round(this@KartActivity, 14, Look.accent)
            setOnClickListener { buzz(); addPreviewed() }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
        root.addView(top)
        if (practice) root.addView(label(if (previewKey != null) "Önizleme · ${previewDeck?.cards?.size ?: 0} karttan ${done + queue.size}" else "$practiceTitle · tekrar günleri değişmez", 12f, Look.gray).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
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
            addView(label(if (practice) (if (g == 0) "birazdan yine" else "sıradaki") else if (g == 0) "birazdan yine" else Kart.preview(c, g) + " sonra", 12f, Look.gray).apply { gravity = Gravity.CENTER })
            setOnClickListener { buzz(); grade(g) }
        }, LinearLayout.LayoutParams(0, dp(64), 1f).apply { if (end) marginStart = dp(6) else marginEnd = dp(6) })
        big("Bilemedim", 0, Look.red, false); big("Bildim", 2, Look.SWATCH[0].second.let { Look.textFor(it) }, true)
        foot.addView(row)
        if (practice) return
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
        val first = shown.add(c)
        if (first && g <= 1) missed += d to c
        val again = when {
            previewKey != null -> g == 0
            practice -> { Kart.practiced(c, g, first); g == 0 }
            else -> Kart.answer(c, g, first)
        }
        if (again) queue.add(minOf(queue.size, 3), d to c)   // birkaç kart sonra yeniden
        else done++
        showCard()
    }

    private fun finishReview() {
        inReview = false
        if (practice) {
            val wasPreview = previewKey != null
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(28), dp(28), dp(28)) }
            col.addView(label(if (wasPreview) "Önizleme bitti" else "$practiceTitle bitti", 26f).apply { gravity = Gravity.CENTER })
            col.addView(label(if (wasPreview) "Destede ${previewDeck?.cards?.size ?: 0} kart var. Eklersen her gün birkaçı tekrar için gelir."
                else "${shown.size} kart · ilk seferde ${shown.size - missed.size} bildin" + (if (missed.isNotEmpty()) " · ${missed.size} bilemedin" else "") +
                    "\nBilemediklerin \"Bilemediklerim\"e eklendi ve yarın tekrar gelir; ilk seferde bildiklerin listeden çıktı.", 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(30)); setLineSpacing(0f, 1.25f) })
            if (!wasPreview && missed.isNotEmpty()) {
                val again = ArrayList(missed)
                col.addView(btn("Bilemediklerini hemen tekrar et · ${again.size}", Look.accent, Look.bg) { startPractice(Kart.order(again), null, "Bilemediklerim") }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            }
            if (wasPreview) {
                col.addView(btn("Desteyi ekle", Look.accent, Look.bg) { addPreviewed() }, LinearLayout.LayoutParams(-1, -2))
                col.addView(btn("Vazgeç", Look.card, Look.fg, Look.cardStroke) { finish() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            } else col.addView(btn("Tamam", if (missed.isEmpty()) Look.accent else Look.card, if (missed.isEmpty()) Look.bg else Look.fg, if (missed.isEmpty()) 0 else Look.cardStroke) { practice = false; val d = reviewDeck ?: openDeck; if (d != null) deck(d) else if (direct) finish() else home() }, LinearLayout.LayoutParams(-1, -2))
            setContentView(col); return
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(28), dp(28), dp(28)) }
        col.addView(label("✓", 44f, Look.SWATCH[0].second.let { Look.textFor(it) }).apply { gravity = Gravity.CENTER; background = KartPage.round(this@KartActivity, 48, KartPage.soft(Look.SWATCH[0].second)) }, LinearLayout.LayoutParams(dp(96), dp(96)))
        col.addView(label("Bugünlük bu kadar", 26f).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, 0) })
        col.addView(label("$done kart tekrar edildi" + (if (missed.isNotEmpty()) ", ${missed.size} tanesini ilk seferde bilemedin" else "") + ". Az ama her gün: kalıcı olan böyle olur.", 15f, Look.gray).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(26)); setLineSpacing(0f, 1.2f) })
        // devam etmek isteyene: bilemediklerim, karışık çalışma, ek yeni kart
        val weak = Kart.weakCards(reviewDeck).size
        if (weak > 0) col.addView(btn("Bilemediklerim · $weak", Look.card, Look.fg, Look.red) { startWeak(reviewDeck) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        col.addView(btn("Karışık çalış", Look.card, Look.fg, Look.cardStroke) { mixDialog(reviewDeck) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        if ((reviewDeck?.let { Kart.fresh(it) } ?: Kart.newLeft()) > 0) col.addView(btn("+10 yeni kart aç", Look.card, Look.fg, Look.cardStroke) {
            Kart.addBonus(10); startReview(reviewDeck)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        col.addView(btn("Tamam", Look.accent, Look.bg) { if (reviewDeck != null) deck(reviewDeck!!) else if (direct) finish() else home() }, LinearLayout.LayoutParams(-1, -2))
        setContentView(col)
    }
}
