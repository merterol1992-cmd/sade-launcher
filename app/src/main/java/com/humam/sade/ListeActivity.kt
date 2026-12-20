package com.humam.sade

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

/** Hazır listeye ekleme: tek tek, içe aktarma (yapıştır / dosya), yapay zekâ komutu, dışa aktarma. EXTRA_KIND: Liste.HADIS / ARAPCA / SOZ */
class ListeActivity : BaseActivity() {

    companion object { const val EXTRA_KIND = "k"; private const val PICK_TEXT = 7720 }

    private val k by lazy { intent.getStringExtra(EXTRA_KIND)?.takeIf { it in Liste.ALL } ?: Liste.HADIS }
    private lateinit var list: LinearLayout
    private var showBuiltin = false
    private var importField: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), 0) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(30)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(list) }, LinearLayout.LayoutParams(-1, -1))
        setContentView(root)
        render()
    }

    override fun onBack() = finish()

    private fun btn(t: String, primary: Boolean, click: () -> Unit) = label(t, 15f, if (primary) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(10), dp(13), dp(10), dp(13))
        background = KartPage.round(this@ListeActivity, 14, if (primary) Look.accent else Look.card, if (primary) 0 else Look.cardStroke)
        setOnClickListener { buzz(); click() }
    }

    private fun arabic(s: String, size: Float) = label(s, size).apply {
        gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@ListeActivity)?.let { typeface = it }
    }

    private fun render() {
        list.removeAllViews()
        val mine = Liste.items(k); val base = Liste.builtin(k)
        list.addView(label(Liste.title(k), 28f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        list.addView(label("Uygulamada ${base.size} ${Liste.unit(k)} hazır · senin eklediğin ${mine.size}\nEklediklerin hazır listeye katılır, her gün karışık sırayla gelir.", 13f, Look.gray).apply {
            setPadding(0, dp(4), 0, dp(16)); setLineSpacing(0f, 1.2f)
        })
        fun row(a: View, b: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(a, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
            addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5) })
        }
        list.addView(row(btn("Yapay zekâ ile hazırla", true) { promptDialog() }, btn("İçe aktar", false) { importDialog() }))
        list.addView(row(btn("Tek tek ekle", false) { addOne() }, btn("Dışa aktar", false) { exportList() }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        list.addView(label(if (mine.isEmpty()) "Henüz eklediğin yok." else "Eklediklerin · dokun: sil", 13f, Look.accent).apply { setPadding(dp(2), dp(24), 0, dp(6)) })
        mine.forEachIndexed { i, a -> list.addView(item(a) { confirmDelete(i) }) }
        if (mine.size > 1) list.addView(label("Eklediklerimin hepsini sil", 14f, Look.gray).apply {
            setPadding(dp(2), dp(12), 0, dp(4))
            setOnClickListener { buzz(); android.app.AlertDialog.Builder(this@ListeActivity, Look.dialogTheme).setTitle("${mine.size} ${Liste.unit(k)} silinsin mi?")
                .setMessage("Uygulamanın hazır listesi kalır.").setNegativeButton("Vazgeç", null).setPositiveButton("Sil") { _, _ -> Liste.clear(k); render() }.show() }
        })

        list.addView(label((if (showBuiltin) "▾  " else "▸  ") + "Uygulamanın hazır listesi (${base.size})", 13f, Look.accent).apply {
            setPadding(dp(2), dp(26), 0, dp(6)); setOnClickListener { buzz(); showBuiltin = !showBuiltin; render() }
        })
        if (showBuiltin) base.forEach { list.addView(item(it, null)) }
    }

    private fun item(a: Array<String>, click: (() -> Unit)?): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = cardBg(14)
        if (k == Liste.ARAPCA) {
            addView(arabic(a[0], 22f), LinearLayout.LayoutParams(-1, -2))
            if (a[2].isNotEmpty()) addView(label(a[2], 14f).apply { setTypeface(typeface, Typeface.ITALIC) })
            addView(label(a[1], 14f, Look.gray))
            val w = Kart.wordsOf(a[0], a.getOrElse(4) { "" })
            if (w.isNotEmpty()) addView(label(w.joinToString("  ·  ") { "${it.first} ${it.second}" }, 12f, Look.dim).apply { setPadding(0, dp(4), 0, 0) })
        } else addView(label(a[1], 15f).apply { setLineSpacing(0f, 1.2f) })
        if (a[3].isNotEmpty()) addView(label("— ${a[3]}", 12f, Look.gray).apply { setPadding(0, dp(4), 0, 0) })
        if (click != null) setOnClickListener { buzz(); click() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
    }

    private fun confirmDelete(i: Int) {
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Silinsin mi?").setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ -> Liste.remove(k, i); render() }.show()
    }

    private fun field(box: LinearLayout, name: String, hint: String, lines: Int = 1, ar: Boolean = false): EditText {
        box.addView(label(name, 13f, Look.gray).apply { setPadding(dp(2), dp(12), 0, dp(4)) })
        return styleField(EditText(this)).apply {
            this.hint = hint; minLines = lines; maxLines = 8
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or (if (ar) InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            if (ar) { textSize = 22f; textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@ListeActivity)?.let { typeface = it } }
            box.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun addOne() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(8)) }
        val ar = k == Liste.ARAPCA
        val f0 = if (ar) field(box, "Arapça (harekeli)", "رَبِّ زِدْنِي عِلْمًا", ar = true) else null
        val f1 = field(box, if (ar) "Anlamı" else if (k == Liste.HADIS) "Hadis metni" else "Söz", "", if (ar) 1 else 3)
        val f2 = if (ar) field(box, "Okunuşu", "Rabbi zidnî ilmâ") else null
        val f3 = field(box, "Kaynak", if (ar) "Tâhâ 20/114" else if (k == Liste.HADIS) "Buhârî, Rikâk 3" else "Hz. Ali")
        val f4 = if (ar) field(box, "Kelime kelime anlam (sırayla, / ile)", "Rabbim / bana artır / ilim") else null
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Ekle · ${Liste.title(k)}")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Ekle") { _, _ ->
                val a = arrayOf(f0?.text?.toString() ?: "", f1.text.toString(), f2?.text?.toString() ?: "", f3.text.toString(), f4?.text?.toString() ?: "")
                if ((ar && a[0].isBlank()) || a[1].isBlank()) { toast("Boş bırakılamaz"); return@setPositiveButton }
                toast(if (Liste.add(k, Liste.line(k, a)) > 0) "Eklendi" else "Bu zaten listede"); render()
            }.show()
    }

    private fun clip(): String = runCatching { (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull() ?: ""

    private fun importDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(8)) }
        box.addView(label("Her satır bir ${Liste.unit(k)}:\n${Liste.format(k)}", 14f, Look.gray).apply { setPadding(dp(2), dp(4), 0, dp(8)); setLineSpacing(0f, 1.2f) })
        val countTv = label("", 13f, Look.accent).apply { setPadding(dp(2), dp(6), 0, 0) }
        fun count(s: String) { val n = Kart.parse(s, Liste.kind(k)).size; countTv.text = if (n > 0) "$n ${Liste.unit(k)} okunuyor" else "" }
        val et = styleField(EditText(this)).apply {
            hint = if (k == Liste.ARAPCA) "رَبِّ زِدْنِي عِلْمًا | Rabbim, ilmimi artır. | Rabbi zidnî ilmâ | Tâhâ 20/114 | Rabbim / bana artır / ilim" else "metin | kaynak"
            minLines = 6; maxLines = 14; gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            clip().let { if (Kart.parse(it, Liste.kind(k)).isNotEmpty()) setText(it) }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = count(s?.toString() ?: "")
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        importField = et
        box.addView(et, LinearLayout.LayoutParams(-1, -2)); box.addView(countTv); count(et.text.toString())
        box.addView(label("Dosyadan seç (.txt, .csv)  ›", 15f, Look.accent).apply {
            setPadding(dp(2), dp(14), 0, dp(4))
            setOnClickListener {
                buzz()
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/csv", "text/comma-separated-values", "text/tab-separated-values"))
                @Suppress("DEPRECATION") runCatching { startActivityForResult(i, PICK_TEXT) }.onFailure { toast("Dosya seçici açılamadı") }
            }
        })
        box.addView(label("Yapay zekâ ile hazırla  ›", 15f, Look.accent).apply { setPadding(dp(2), dp(10), 0, dp(4)); setOnClickListener { buzz(); promptDialog() } })
        android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("İçe aktar · ${Liste.title(k)}")
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("Vazgeç") { _, _ -> importField = null }
            .setPositiveButton("Ekle") { _, _ ->
                val total = Kart.parse(et.text.toString(), Liste.kind(k)).size
                val n = Liste.add(k, et.text.toString()); importField = null
                toast(when { total == 0 -> "Okunamadı: satırlar \"${Liste.format(k).substringBefore(" (")}\" biçiminde olmalı"; n < total -> "$n eklendi · ${total - n} zaten listedeydi"; else -> "$n ${Liste.unit(k)} eklendi" })
                render()
            }.show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(req, res, data)
        if (req != PICK_TEXT || res != RESULT_OK) return
        val uri = data?.data ?: return
        val t = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: run { toast("Dosya okunamadı"); return }
        importField?.setText(t.removePrefix("\uFEFF"))
    }

    private fun promptDialog() {
        val ex = when (k) { Liste.ARAPCA -> "dua, sabır, şükür"; Liste.HADIS -> "kalp temizliği, komşuluk"; else -> "zaman, tevekkül, gençlik" }
        ask("Hangi konu? (ör. $ex)", "") { topic ->
            if (topic.isBlank()) return@ask
            val p = Liste.prompt(k, topic.trim())
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("komut", p))
            android.app.AlertDialog.Builder(this, Look.dialogTheme).setTitle("Komut kopyalandı")
                .setMessage("$p\n\n1. ChatGPT, Claude ya da Gemini'ye yapıştır.\n2. Kod bloğundaki \"Kopyala\" düğmesiyle satırları kopyala.\n3. Buraya dönüp \"İçe aktar\" de; kopyaladığın metin kendiliğinden gelir.\n\n" +
                    "Yapay zekâ hata yapabilir: hadis kaynaklarını, ayet numaralarını ve harekeleri eklemeden önce kontrol et.")
                .setNegativeButton("Tamam", null).setPositiveButton("İçe aktar") { _, _ -> importDialog() }.show()
        }
    }

    private fun exportList() {
        val mine = Liste.items(k).size
        val opts = listOf("Sadece eklediklerim ($mine)", "Hazır liste dahil hepsi (${Liste.builtin(k).size + mine})")
        choose("Dışa aktar", opts) { w ->
            if (w == 0 && mine == 0) { toast("Henüz eklediğin yok"); return@choose }
            val t = Liste.export(k, w == 1)
            val f = java.io.File(ShareProvider.dir(this), "${Liste.title(k).replace(Regex("[^\\p{L}\\p{N} _-]"), "")}.txt")
            runCatching { f.writeText(t) }
            val uri = ShareProvider.uriFor(f)
            val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, t.take(60000))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("liste", uri) }
            runCatching { startActivity(Intent.createChooser(i, Liste.title(k))) }
        }
    }
}
