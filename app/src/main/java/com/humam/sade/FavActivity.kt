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
        root.addView(label("Favoriler", 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        root.addView(label("Söz kartına uzun bas ya da okurken sayfaya uzun bas › \"Kes ve favorilere ekle\".", 13f, Look.gray).apply { setPadding(0, dp(4), 0, dp(10)) })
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
        for ((k, n) in Favs.KINDS) {
            val c = all.count { it.kind == k }
            if (c > 0 || filter == k) chips.addView(chip("$n $c", filter == k) { filter = k; render() }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
        }
        list.removeAllViews()
        val shown = all.filter { filter == null || it.kind == filter }
        if (shown.isEmpty()) { list.addView(label("Henüz favori yok.", 15f, Look.gray).apply { setPadding(0, dp(20), 0, 0) }); return }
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
        val meta = listOfNotNull(Favs.KINDS[f.kind], f.src.takeIf { it.isNotEmpty() }, f.note.takeIf { it.isNotEmpty() }).joinToString(" · ")
        c.addView(label(meta, 12f, Look.gray).apply { setPadding(0, dp(6), 0, 0) })
        c.setOnClickListener { buzz(); actions(f) }
        return c
    }

    private fun actions(f: Favs.Fav) {
        val opts = mutableListOf("Paylaş", "Not yaz", "Türünü değiştir")
        if (f.doc == "kuran" && f.page >= 0) opts += "Mushafta aç (s.${f.page + 1})"
        if (f.text.isNotEmpty()) opts += "Kopyala"
        opts += "Sil"
        choose(listOfNotNull(Favs.KINDS[f.kind], f.src.takeIf { it.isNotEmpty() }).joinToString(" · "), opts) { w ->
            when {
                opts[w] == "Paylaş" -> share(f)
                opts[w] == "Not yaz" -> ask("Not", f.note) { f.note = it; Favs.update(f); render() }
                opts[w] == "Türünü değiştir" -> {
                    val keys = Favs.KINDS.keys.toList()
                    choose("Tür", Favs.KINDS.values.toList()) { k -> f.kind = keys[k]; Favs.update(f); render() }
                }
                opts[w].startsWith("Mushafta aç") -> { ReaderPage.jumpTo = f.page; startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_KURAN)); finish() }
                opts[w] == "Kopyala" -> {
                    (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("favori", fullText(f))); toast("Kopyalandı")
                }
                opts[w] == "Sil" -> { Favs.remove(this, f.id); render() }
            }
        }
    }

    private fun fullText(f: Favs.Fav) = listOfNotNull(f.text.takeIf { it.isNotEmpty() }, f.src.takeIf { it.isNotEmpty() }?.let { "— $it" }, f.note.takeIf { it.isNotEmpty() })
        .joinToString("\n")

    /** Yazı: düz metin. Resim: dosya olarak (Google Lens'e gönderilirse yazıya çevirip tercüme eder). */
    private fun share(f: Favs.Fav) {
        val i = Intent(Intent.ACTION_SEND)
        if (f.img.isNotEmpty()) {
            val uri = androidx_uri(File(Favs.dir(this), f.img))
            i.setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            fullText(f).takeIf { it.isNotEmpty() }?.let { i.putExtra(Intent.EXTRA_TEXT, it) }
        } else i.setType("text/plain").putExtra(Intent.EXTRA_TEXT, fullText(f))
        safeStart(Intent.createChooser(i, "Paylaş"))
    }

    private fun androidx_uri(file: File) = FavProvider.uriFor(this, file)
}
