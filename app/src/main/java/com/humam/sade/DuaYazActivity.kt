package com.humam.sade

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Dua yazma: 1) ne için dua edeceğini yaz, içinde neler olsun seç, yapay zekâya hazırlat · 2) cevabı oku, düzelt, deftere ekle.
 * Kendi görevinde açılır: yapay zekâ uygulamasına gidip dönünce sayfa durur.
 */
class DuaYazActivity : BaseActivity() {
    companion object {
        const val EXTRA_ID = "id"
        fun open(ctx: Context, id: Long = -1) = ctx.startActivity(Intent(ctx, DuaYazActivity::class.java).putExtra(EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    private var t = Dua.Taslak()
    /** Defterdeki bir dua düzenleniyor (ya da elle uzun dua): yapay zekâ adımı yok */
    private var id = -1L
    private var titleEt: EditText? = null
    private var textEt: EditText? = null

    override fun onCreate(b: Bundle?) { super.onCreate(b); Yol.init(this); start(intent) }
    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); keep(); start(i) }
    private fun start(i: Intent?) { id = i?.getLongExtra(EXTRA_ID, -1) ?: -1; t = Dua.taslak() ?: Dua.Taslak(); render() }
    override fun onPause() { keep(); super.onPause() }
    private fun keep() { if (id < 0 && !isFinishing) Dua.taslak(t) }

    override fun onBack() {
        if (id < 0 && t.step == 1) { t.step = 0; render(); return }
        if (id < 0) Dua.taslak(null)
        finishAndRemoveTask()
    }

    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        if (!has || id >= 0 || t.step != 1 || textEt?.text?.isNotBlank() != false) return
        YapayZeka.clip(this).let { if (Dua.looksLikeAnswer(it)) fill(it) }
    }
    private fun fill(s: String) { val (h, m) = Dua.parse(s); if (h.isNotEmpty()) titleEt?.setText(h); textEt?.setText(m) }

    private fun render() {
        titleEt = null; textEt = null
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; rootBg() }
        root.addView(label("‹  Dua defterim", 15f, Look.gray).apply { setPadding(dp(20), dp(18), dp(20), dp(8)); setOnClickListener { onBack() } })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(4), dp(20), dp(24)); isFocusableInTouchMode = true }
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(14)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f)); root.addView(foot)
        if (id < 0 && t.step == 0) ask(col, foot) else answer(col, foot)
        setContentView(root)
    }

    private fun head(c: LinearLayout, s: String) = c.addView(label(s, 13f, Look.gray).apply { setPadding(dp(2), dp(20), 0, dp(8)) })
    private fun btn(s: String, primary: Boolean, click: () -> Unit) = label(s, 17f, if (primary) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(15), dp(12), dp(15)); setOnClickListener { buzz(); click() }
        background = KartPage.round(this@DuaYazActivity, 16, if (primary) Look.accent else Look.card, if (primary) 0 else Look.cardStroke) }
    private fun field(h: String, lines: Int) = styleField(EditText(this)).apply { hint = Dil.c(h); minLines = lines; gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or (if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0) }
    private fun chips(c: LinearLayout, names: List<String>, on: (Int) -> Boolean, pick: (Int) -> Unit) {
        val row = FlowLayout(this, false, dp(8), start = true); val vs = ArrayList<TextView>()
        fun paint() = vs.forEachIndexed { i, v -> v.setTextColor(if (on(i)) Look.bg else Look.fg); v.background = KartPage.round(this, 18, if (on(i)) Look.fg else 0, if (on(i)) 0 else Look.cardStroke) }
        names.forEachIndexed { i, n -> vs += label(n, 15f).apply { setPadding(dp(14), dp(9), dp(14), dp(9)); setOnClickListener { buzz(); pick(i); paint() } }.also { row.addView(it) } }
        paint(); c.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    private fun links(foot: LinearLayout, vararg l: Pair<String, () -> Unit>) = foot.addView(LinearLayout(this).apply { gravity = Gravity.CENTER
        for ((s, f) in l) addView(label(s, 14f, Look.accent).apply { setPadding(dp(12), dp(12), dp(12), dp(4)); setOnClickListener { buzz(); f() } }) })

    private fun ask(c: LinearLayout, foot: LinearLayout) {
        c.addView(label("Ne için dua edeceksin?", 26f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        val e = field("ör. sınavım, annemin şifası, evladım olması, içimin daralması", 3).apply { setText(t.konu); maxLines = 8
            addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(s: android.text.Editable?) { t.konu = s.toString() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {} }) }
        c.addView(e, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        head(c, "İçinde neler olsun?")
        chips(c, Dua.ICERIK.map { it.first }, { it in t.sec }) { i -> t.sec = if (i in t.sec) t.sec - i else t.sec + i }
        head(c, "Uzunluk"); chips(c, Dua.BOY.map { it.first }, { it == t.boy }) { t.boy = it }
        c.addView(label("Usulüne göre yazılır: hamd ve salavatla başlar (Ebû Dâvûd, Vitir 23), istiğfarla sürer, isteklerin gelir, salavat ve âminle biter.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(dp(2), dp(20), 0, 0) })
        c.addView(label("Yazdıkların seçtiğin yapay zekâ uygulamasına gider. İsim ve mahrem ayrıntı yazma.", 13f, Look.amber).apply { setLineSpacing(0f, 1.25f); setPadding(dp(2), dp(10), 0, 0) })
        fun go(f: (String) -> Unit) {
            if (t.konu.isBlank()) { toast("Önce ne için dua edeceğini yaz"); e.requestFocus(); return }
            f(Dua.prompt(t.konu, t.sec, t.boy))
        }
        fun next() { t.step = 1; Dua.taslak(t); render() }
        fun ai(sor: Boolean) = go { p -> YapayZeka.with(this, sor) { pkg -> next(); YapayZeka.open(this, pkg, p) } }
        foot.addView(btn("Yapay zekâ ile hazırla", true) { ai(false) })
        links(foot, "Uygulama seç" to { ai(true) }, "Komutu kopyala" to { go { p -> YapayZeka.copy(this, p); next(); toast("Komut kopyalandı: yapay zekâya yapıştır") } })
    }

    private fun answer(c: LinearLayout, foot: LinearLayout) {
        val d = if (id >= 0) Dua.list().firstOrNull { it.optLong("id") == id } else null
        c.addView(label(if (d != null) "Duanı düzenle" else "Duan", 26f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        if (d == null) {
            c.addView(label("Yapay zekânın cevabını kopyalayıp dön; kendiliğinden gelir.", 14f, Look.gray).apply { setPadding(0, dp(4), 0, dp(12)) })
            c.addView(btn("Yapıştır", false) { val s = YapayZeka.clip(this); when { s.isBlank() -> toast("Kopyalanmış bir şey yok"); Dua.isPrompt(s) -> toast("Panoda hâlâ komut var: önce cevabı kopyala"); else -> fill(s) } }, LinearLayout.LayoutParams(-1, -2))
        }
        head(c, "Başlık"); titleEt = field("ör. Sınavım için", 1).apply { setText(d?.optString("t") ?: ""); c.addView(this, LinearLayout.LayoutParams(-1, -2)) }
        head(c, "Dua"); textEt = field("Dua metni burada görünecek", 6).apply { setText(d?.optString("m") ?: ""); setLineSpacing(0f, 1.3f); c.addView(this, LinearLayout.LayoutParams(-1, -2)) }
        c.addView(label("Oku ve içine sinmeyen yeri değiştir. Yapay zekâ yanılabilir: ayet ve hadis geçiyorsa kontrol et.", 13f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(dp(2), dp(12), 0, 0) })
        foot.addView(btn(if (d != null) "Kaydet" else "Deftere ekle", true) {
            val m = textEt!!.text.toString(); val h = titleEt!!.text.toString().ifBlank { t.konu.lineSequence().first().take(60) }
            if (m.isBlank()) { toast("Dua metni boş"); return@btn }
            Dua.put(id, h.ifBlank { "Duam" }, m); if (d == null) Dua.taslak(null)
            toast(if (d != null) "Kaydedildi" else "Defterine eklendi")
            // yapay zekâdan dönülürken alttaki sayfa kapanmış olabilir
            if (d == null) startActivity(Intent(this, IcerikActivity::class.java).putExtra(IcerikActivity.TOPIC, "defter").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finishAndRemoveTask()
        })
    }
}
