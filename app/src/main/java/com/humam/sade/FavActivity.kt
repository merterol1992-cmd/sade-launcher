package com.humam.sade

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** Favoriler: türe göre süzülür; dokun → büyük görünüm ve paylaş / not / tür / kaynağa git / sil. */
class FavActivity : BaseActivity() {

    private lateinit var list: LinearLayout
    private lateinit var chips: LinearLayout
    private var filter: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(10)) }
        Favs.migrateQuotes()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(12)) }
        head.addView(label("Favoriler", 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(label("Kategoriler", 15f, Look.accent).apply { setPadding(dp(12), dp(8), 0, dp(8)); setOnClickListener { buzz(); editKinds() } })
        root.addView(head)
        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(24)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
    }

    override fun onBack() = finish()

    private fun chip(t: String, on: Boolean, click: () -> Unit) = label(t, 14f, if (on) android.graphics.Color.WHITE else Look.fg).apply {
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(16).toFloat(); if (on) setColor(Look.accent) else { setColor(Look.card); setStroke(dp(1), Look.cardStroke) } }
        setOnClickListener { buzz(); click() }
    }

    private fun render() {
        val all = Favs.all()
        chips.removeAllViews()
        chips.addView(chip("Hepsi ${all.size}", filter == null) { filter = null; render() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        val kinds = Favs.kinds()
        if (filter != null && kinds.none { it.key == filter }) { filter = null; render(); return }
        for (k in kinds) {
            val c = all.count { it.kind == k.key }
            // boş hazır kategoriler yer kaplamasın; kendi açtıkların boşken de görünür
            if (c > 0 || filter == k.key || k.key.startsWith("k")) chips.addView(chip((if (k.book.isNotEmpty()) "▤ " else "") + k.name.take(26) + " $c", filter == k.key) { filter = k.key; render() },
                LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        }
        list.removeAllViews()
        val shown = all.filter { filter == null || it.kind == filter }
        if (shown.isEmpty()) { list.addView(label(if (filter != null) "Bu kategori boş." else "Henüz favori yok. Kitap okurken yazıya uzun bas › Favorilere ekle; ana ekrandaki söz kartına uzun basarak da eklenir.", 15f, Look.gray).apply { setPadding(0, dp(20), 0, 0) }); return }
        for (f in shown) list.addView(card(f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun card(f: Favs.Fav): View {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = cardBg(14) }
        if (f.img.isNotEmpty()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = runCatching { BitmapFactory.decodeFile(File(Favs.dir(this), f.img).path, opts) }.getOrNull()
            c.addView(ImageView(this).apply { adjustViewBounds = true; setImageBitmap(bmp) }, LinearLayout.LayoutParams(-1, -2))
        }
        if (f.text.isNotEmpty()) c.addView(label(f.text, 16f).apply { setLineSpacing(0f, 1.3f); maxLines = 8; ellipsize = android.text.TextUtils.TruncateAt.END })
        val meta = listOfNotNull(Favs.kindName(f.kind).takeIf { !f.src.startsWith(it) }, f.src.takeIf { it.isNotEmpty() }, f.note.takeIf { it.isNotEmpty() }).joinToString(" · ")
        c.addView(label(meta, 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
        c.setOnClickListener { buzz(); actions(f) }
        return c
    }

    private fun actions(f: Favs.Fav) {
        val opts = mutableListOf("Paylaş", "Kategorisini değiştir", "Not yaz")
        if (f.text.isNotEmpty()) { opts += "Kopyala"; opts += "Karta çevir"; opts += "Yazıyı düzelt" }
        if (f.img.isNotEmpty()) opts += "Google Lens'te aç (yazıya çevir, tercüme)"
        if (f.doc == "kuran" && f.page >= 0) opts += "Mushafta aç (s.${f.page + 1})"
        else if (f.doc.isNotEmpty() && f.page >= 0 && hasBook(f.doc)) opts += "Kitapta aç"
        opts += "Sil"
        choose(listOfNotNull(Favs.kindName(f.kind), f.src.takeIf { it.isNotEmpty() }).distinct().joinToString(" · "), opts) { w ->
            when {
                opts[w] == "Paylaş" -> share(f)
                opts[w] == "Not yaz" -> ask("Not", f.note) { f.note = it; Favs.update(f); render() }
                opts[w] == "Kategorisini değiştir" -> pickKind("Hangi kategoriye?") { k -> f.kind = k; Favs.update(f); render() }
                opts[w] == "Karta çevir" -> { Kart.init(this); Kart.fromText(f.text, f.src); toast("Kart yapıldı · Kartlar › Kitaplardan") }
                opts[w] == "Yazıyı düzelt" -> editText(f.text) { f.text = it; Favs.update(f); render() }
                opts[w].startsWith("Google Lens") -> Yazi.lens(this, BitmapFactory.decodeFile(File(Favs.dir(this), f.img).path)) { t ->
                    editText(t, "Okunan yazı · düzeltebilirsin") { f.text = it; Favs.update(f); render(); toast("Yazı favoriye eklendi") }
                }
                opts[w].startsWith("Mushafta aç") -> { ReaderPage.jumpTo = f.page; startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_KURAN)); finish() }
                opts[w] == "Kitapta aç" -> {
                    if (f.doc.endsWith(".epub", true)) startActivity(Intent(this, EpubActivity::class.java).putExtra(EpubActivity.EXTRA_FILE, f.doc).putExtra(EpubActivity.EXTRA_CH, f.page))
                    else { ReaderPage.openBook = f.doc to f.page; startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_OKU)); finish() }
                }
                opts[w] == "Kopyala" -> {
                    (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("favori", Dil.t(fullText(f)))); toast("Kopyalandı")
                }
                opts[w] == "Sil" -> { Favs.remove(this, f.id); render() }
            }
        }
    }

    private fun hasBook(doc: String) = runCatching { val a = org.json.JSONArray(Db.flagStr("readerBooks")); (0 until a.length()).any { a.getJSONObject(it).optString("u") == doc } }.getOrDefault(false)

    private fun editText(t: String, title: String = "Yazı", done: (String) -> Unit) = favText(t, title, "Kaydet", done)

    /** Kategoriler: ad, sıra, sil, yeni */
    private fun editKinds() {
        val l = Favs.kinds()
        choose("Kategoriler\nDüzenlemek için birine dokun.", l.map { k -> (if (k.book.isNotEmpty()) "▤  " else "") + k.name } + "+ Yeni kategori") { w ->
            if (w == l.size) { ask("Kategori adı", "") { n -> if (n.isNotBlank()) { Favs.addKind(n); render(); editKinds() } }; return@choose }
            val k = l[w]; val n = Favs.all().count { it.kind == k.key }
            val o = mutableListOf("Adını değiştir"); if (w > 0) o += "Yukarı al"; if (w < l.size - 1) o += "Aşağı al"; if (l.size > 1) o += "Sil"
            choose("${k.name} · $n favori", o) { i ->
                when (o[i]) {
                    "Adını değiştir" -> ask("Kategori adı", k.name) { t -> if (t.isNotBlank()) { k.name = t.trim(); Favs.saveKinds(l) }; render(); editKinds() }
                    "Yukarı al" -> { l.add(w - 1, l.removeAt(w)); Favs.saveKinds(l); render(); editKinds() }
                    "Aşağı al" -> { l.add(w + 1, l.removeAt(w)); Favs.saveKinds(l); render(); editKinds() }
                    else -> if (n == 0) { Favs.removeKind(k.key, ""); render(); editKinds() } else {
                        val rest = l.filter { it.key != k.key }
                        choose("$n favori nereye taşınsın?\nFavoriler silinmez.", rest.map { it.name }) { r -> Favs.removeKind(k.key, rest[r].key); render(); editKinds() }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) Yazi.lensBack(this) }

    private fun fullText(f: Favs.Fav) = listOfNotNull(f.text.takeIf { it.isNotEmpty() }, f.src.takeIf { it.isNotEmpty() }?.let { "— $it" }, f.note.takeIf { it.isNotEmpty() })
        .joinToString("\n")

    /** Yazı: düz metin. Resim: dosya olarak (Google Lens'e gönderilirse yazıya çevirip tercüme eder). */
    private fun share(f: Favs.Fav) {
        if (f.img.isEmpty()) { Paylas.sor(this, listOfNotNull(f.text.takeIf { it.isNotEmpty() }, f.note.takeIf { it.isNotEmpty() }, f.src.takeIf { it.isNotEmpty() }?.let { "— $it" }).joinToString("\n")); return }
        val i = Intent(Intent.ACTION_SEND)
        if (f.img.isNotEmpty()) {
            val uri = androidx_uri(File(Favs.dir(this), f.img))
            i.setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            fullText(f).takeIf { it.isNotEmpty() }?.let { i.putExtra(Intent.EXTRA_TEXT, Dil.t(it)) }
        } else i.setType("text/plain").putExtra(Intent.EXTRA_TEXT, Dil.t(fullText(f)))
        safeStart(Intent.createChooser(i, Dil.t("Paylaş")))
    }

    private fun androidx_uri(file: File) = FavProvider.uriFor(this, file)
}

/** Uzun yazı düzenleme kutusu (Lens'ten gelen ya da favorideki yazı) */
fun android.app.Activity.favText(t: String, title: String, ok: String, done: (String) -> Unit) {
    val et = styleField(android.widget.EditText(this)).apply {
        setText(t); minLines = 3; maxLines = 12; gravity = Gravity.TOP or Gravity.START
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
    Pencere(this).setTitle(title).setView(fieldBox(et)).setNegativeButton("Vazgeç", null)
        .setPositiveButton(ok) { _, _ -> et.text.toString().trim().let { if (it.isNotEmpty()) done(it) } }.show()
}
