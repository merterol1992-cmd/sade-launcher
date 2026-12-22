package com.humam.sade

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/**
 * Yarım kalan kart hazırlığı: yapay zekâ uygulamasına gidip dönünce kaldığı yerden sürer.
 * Ana ekran (launcher) öne gelince Android üstündeki sayfaları kapatır; bu yüzden durum burada saklanır.
 */
object KartTaslak {
    private const val KEY = "kartTaslak"
    /** deck: deste kimliği (liste için -1) · liste: Liste.HADIS / ARAPCA / SOZ ya da boş · step: 0 komut, 1 cevap */
    class T(val deck: Long, val liste: String, var topic: String = "", var n: Int = 20, var level: Int = 0, var step: Int = 0, var text: String = "", var at: Long = System.currentTimeMillis())

    fun save(t: T) { t.at = System.currentTimeMillis()
        Db.setFlagStr(KEY, JSONObject().put("d", t.deck).put("l", t.liste).put("t", t.topic).put("n", t.n).put("v", t.level).put("s", t.step).put("x", t.text).put("at", t.at).toString()) }
    fun load(): T? = runCatching {
        val o = JSONObject(Db.flagStr(KEY).ifEmpty { return null })
        T(o.getLong("d"), o.optString("l"), o.optString("t"), o.optInt("n", 20), o.optInt("v"), o.optInt("s"), o.optString("x"), o.optLong("at"))
    }.getOrNull()
    fun clear() = Db.setFlagStr(KEY, "")
    /** Yapay zekâya gidilmiş, cevap henüz eklenmemiş (son iki gün) */
    fun pending(): T? = load()?.takeIf { it.step == 1 && System.currentTimeMillis() - it.at < 48 * 3_600_000L }
    fun title(t: T) = t.topic.trim().lineSequence().firstOrNull().orEmpty().let { if (it.length > 28) it.take(27).trimEnd() + "…" else it }.ifEmpty { "yarım kalan" }
}

/**
 * Kart ekleme: tek sayfa, iki adım. 1) konuyu yaz, komutla yapay zekâya git · 2) cevabı yapıştır, gör, ekle.
 * Metin ya da dosyadan ekleme doğrudan ikinci adımdır. Desteler ve hazır listeler (hadis, Arapça, söz) aynı sayfayı kullanır.
 * Kendi görevinde açılır (manifest: taskAffinity): son uygulamalarda ayrı kart olarak durur, ana ekrana dönmek onu kapatmaz.
 */
class KartEkleActivity : BaseActivity() {

    companion object {
        const val EXTRA_DECK = "deck"; const val EXTRA_LISTE = "liste"; const val EXTRA_PASTE = "paste"
        private const val PICK_TEXT = 7730
        val COUNTS = listOf(10, 20, 30, 50)

        fun open(ctx: Context, deck: Long = -1, liste: String = "", paste: Boolean = false) = ctx.startActivity(
            Intent(ctx, KartEkleActivity::class.java).putExtra(EXTRA_DECK, deck).putExtra(EXTRA_LISTE, liste).putExtra(EXTRA_PASTE, paste).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        /** Yarım kalan hazırlığa dön */
        fun resume(ctx: Context) = ctx.startActivity(Intent(ctx, KartEkleActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

        private val AI = listOf("com.openai.chatgpt" to "ChatGPT", "com.google.android.apps.bard" to "Gemini", "com.anthropic.claude" to "Claude",
            "com.deepseek.chat" to "DeepSeek", "com.microsoft.copilot" to "Copilot", "ai.perplexity.app.android" to "Perplexity", "ai.x.grok" to "Grok")
    }

    private var t = KartTaslak.T(-1, "")
    /** Doğrudan yapıştırma ile açıldı: geri basınca komut adımına değil, çıkışa gider */
    private var pasteOnly = false
    private var answer: EditText? = null
    private val skipped = HashSet<Int>()
    private var redraw: (() -> Unit)? = null

    private val deck get() = Kart.decks.firstOrNull { it.id == t.deck }
    private val kind get() = if (t.liste.isNotEmpty()) Liste.kind(t.liste) else deck?.kind ?: Kart.GENEL
    private val unit get() = if (t.liste.isNotEmpty()) Liste.unit(t.liste) else "kart"
    private val target get() = if (t.liste.isNotEmpty()) Liste.title(t.liste) else deck?.name ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Kart.init(this)
        // Android sayfayı kapatıp yeniden kurduysa eldeki niyet eskidir: saklanan durum geçerli
        start(if (savedInstanceState != null) null else intent)
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); keep(); start(i) }

    private fun start(i: Intent?) {
        val d = i?.getLongExtra(EXTRA_DECK, -1) ?: -1; val l = i?.getStringExtra(EXTRA_LISTE) ?: ""
        val old = KartTaslak.load()
        if (d < 0 && l.isEmpty()) {
            if (old == null) { finishAndRemoveTask(); return }
            t = old; pasteOnly = false
        } else {
            // aynı deste için yarım kalan varsa kaldığı yerden
            pasteOnly = i!!.getBooleanExtra(EXTRA_PASTE, false)
            t = old?.takeIf { it.deck == d && it.liste == l && !pasteOnly } ?: KartTaslak.T(d, l)
            if (pasteOnly) t.step = 1
        }
        if (t.liste.isEmpty() && deck == null) { KartTaslak.clear(); toast("Deste bulunamadı"); finishAndRemoveTask(); return }
        skipped.clear(); render()
    }

    override fun onPause() { keep(); super.onPause() }

    private fun keep() {
        if (isFinishing) return
        answer?.let { t.text = it.text.toString() }
        if (!pasteOnly && (t.topic.isNotBlank() || t.step == 1)) KartTaslak.save(t)
    }

    /** Yapay zekâdan dönüş: kopyalanan cevap kendiliğinden gelir (pano yalnız ekran öndeyken okunabilir) */
    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        val e = answer ?: return
        if (!has || t.step != 1 || e.text.isNotBlank()) return
        val c = clip()
        if (looksLikeAnswer(c)) e.setText(c)
    }

    private fun clip(): String = runCatching { (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull() ?: ""
    /** Panoda hâlâ bizim komutumuz duruyorsa o cevap değildir */
    private fun looksLikeAnswer(c: String) = c.isNotBlank() && !Kart.isPrompt(c) && Kart.parse(c, kind).isNotEmpty()

    override fun onBack() {
        if (t.step == 1 && !pasteOnly) { answer?.let { t.text = it.text.toString() }; t.step = 0; render(); return }
        if (!pasteOnly) KartTaslak.clear()
        finishAndRemoveTask()
    }

    // ---------------------------------------------------------------- görünüm

    private fun render() { answer = null; redraw = null; if (t.step == 0) stepAsk() else stepAnswer() }

    private fun page(title: String, sub: String): Pair<LinearLayout, LinearLayout> {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(10), dp(20), 0) }
        head.addView(label("‹", 28f, Look.gray).apply { contentDescription = "Geri"; setPadding(0, dp(2), dp(18), dp(6)); setOnClickListener { onBack() } })
        head.addView(label(target, 14f, Look.gray).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!pasteOnly) for (i in 0..1) head.addView(View(this).apply { background = KartPage.round(this@KartEkleActivity, 3, if (i <= t.step) Look.accent else Look.dim) },
            LinearLayout.LayoutParams(dp(22), dp(5)).apply { marginStart = dp(5) })
        root.addView(head)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(24)); isFocusableInTouchMode = true }
        col.addView(label(title, 26f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        if (sub.isNotEmpty()) col.addView(label(sub, 14f, Look.gray).apply { setPadding(0, dp(4), 0, 0); setLineSpacing(0f, 1.2f) })
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(14)) }
        root.addView(foot)
        setContentView(root)
        return col to foot
    }

    private fun head(c: LinearLayout, s: String) = c.addView(label(s, 13f, Look.gray).apply { setPadding(dp(2), dp(20), 0, dp(8)) })
    private fun btn(s: String, primary: Boolean, click: () -> Unit) = label(s, 17f, if (primary) Look.bg else Look.fg).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(15), dp(12), dp(15))
        background = KartPage.round(this@KartEkleActivity, 16, if (primary) Look.accent else Look.card, if (primary) 0 else Look.cardStroke)
        setOnClickListener { buzz(); click() }
    }
    private fun chips(c: LinearLayout, names: List<String>, sel: () -> Int, pick: (Int) -> Unit) {
        val row = FlowLayout(this, false, dp(8), start = true); val vs = ArrayList<TextView>()
        fun paint() = vs.forEachIndexed { i, v -> val on = i == sel(); v.setTextColor(if (on) Look.bg else Look.fg)
            v.background = KartPage.round(this, 18, if (on) Look.fg else 0, if (on) 0 else Look.cardStroke) }
        names.forEachIndexed { i, n -> row.addView(label(n, 15f).apply { setPadding(dp(15), dp(9), dp(15), dp(9)); setOnClickListener { buzz(); pick(i); paint() } }.also { vs += it }) }
        paint(); c.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    private fun watch(e: EditText, f: (String) -> Unit) = e.addTextChangedListener(object : android.text.TextWatcher {
        override fun afterTextChanged(s: android.text.Editable?) = f(s?.toString() ?: "")
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })

    // ---------------------------------------------------------------- 1. adım: ne istiyorsun

    private fun stepAsk() {
        val (c, foot) = page("Ne çalışacaksın?", "Bir konu yaz ya da ders notunu olduğu gibi yapıştır.")
        val e = styleField(EditText(this)).apply {
            hint = when { t.liste == Liste.SOZ -> "ör. zaman, tevekkül, gençlik"; kind == Kart.ARAPCA -> "ör. sabır ve şükür, okul eşyaları"; kind == Kart.HADIS -> "ör. komşuluk, kalp temizliği"; else -> "ör. kalbin yapısı, Osmanlı'nın kuruluşu" }
            minLines = 3; maxLines = 9; gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(t.topic); setSelection(text.length)
        }
        c.addView(e, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        val note = label("", 13f, Look.accent).apply { setPadding(dp(2), dp(6), 0, 0) }
        c.addView(note)
        fun upd() { val isNote = Kart.isNote(t.topic); note.text = if (isNote) "Not olarak kullanılacak: sorular yalnız bu metinden çıkar" else ""; note.visibility = if (isNote) View.VISIBLE else View.GONE }
        watch(e) { t.topic = it; upd() }; upd()
        head(c, "Kaç $unit")
        chips(c, COUNTS.map { "$it" }, { COUNTS.indexOf(t.n) }) { t.n = COUNTS[it] }
        if (t.liste.isEmpty() && kind != Kart.HADIS) { head(c, "Seviye"); chips(c, Kart.LEVELS, { t.level }) { t.level = it } }

        fun go(pkg: String?) {
            t.topic = e.text.toString()
            if (t.topic.isBlank()) { toast("Önce konuyu yaz"); e.requestFocus(); return }
            val p = prompt()
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("komut", p))
            t.step = 1; t.text = ""; KartTaslak.save(t); skipped.clear(); render()
            if (pkg == null) { toast("Komut kopyalandı: yapay zekâya yapıştır"); return }
            // metni doğrudan kabul eden uygulamada komut hazır gelir; etmeyende panodan yapıştırılır
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, p).setPackage(pkg)
            val i = if (send.resolveActivity(packageManager) != null) send else { toast("Komut kopyalandı: yazı alanına yapıştır"); packageManager.getLaunchIntentForPackage(pkg) }
            if (i != null) safeStart(i) else toast("Uygulama açılamadı; komut kopyalandı")
        }
        val apps = AI.filter { packageManager.getLaunchIntentForPackage(it.first) != null }
        val last = Db.flagStr("kartAi"); val first = apps.firstOrNull { it.first == last } ?: apps.firstOrNull()
        if (first != null) {
            foot.addView(btn("${first.second} ile hazırla", true) { go(first.first) })
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            fun link(s: String, f: () -> Unit) = row.addView(label(s, 14f, Look.accent).apply { setPadding(dp(12), dp(12), dp(12), dp(4)); setOnClickListener { buzz(); f() } })
            if (apps.size > 1) link("Başka uygulama") { choose("Hangisiyle?", apps.map { it.second }) { k -> Db.setFlagStr("kartAi", apps[k].first); go(apps[k].first) } }
            link("Yalnız komutu kopyala") { go(null) }
            foot.addView(row)
        } else foot.addView(btn("Komutu kopyala", true) { go(null) })
    }

    private fun prompt(): String = if (t.liste.isNotEmpty()) Liste.prompt(t.liste, t.topic.trim(), t.n)
        else Kart.prompt(kind, t.topic.trim(), t.n, t.level, deck?.cards?.map { if (kind == Kart.HADIS) it.b else it.f } ?: emptyList())

    // ---------------------------------------------------------------- 2. adım: cevabı ekle

    private fun stepAnswer() {
        val (c, foot) = page(if (pasteOnly) "Metinden ekle" else "Cevabı getir",
            if (pasteOnly) "Her satır bir $unit: ${if (t.liste.isNotEmpty()) Liste.format(t.liste) else Kart.formatHelp(kind)}"
            else "Yapay zekânın cevabını kopyalayıp buraya dön; kendiliğinden gelir.")
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val add = btn("", true) { addAll() }
        val state = label("", 14f).apply { setPadding(dp(2), dp(14), 0, dp(2)); setLineSpacing(0f, 1.2f) }
        val e = styleField(EditText(this)).apply {
            hint = "Cevap burada görünecek"; minLines = 3; maxLines = 6; gravity = Gravity.TOP or Gravity.START; textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(t.text)
        }
        answer = e
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("Yapıştır", false) { val s = clip(); when {
            s.isBlank() -> toast("Kopyalanmış bir şey yok")
            Kart.isPrompt(s) -> toast("Panoda hâlâ komut var: önce yapay zekânın cevabını kopyala")
            else -> e.setText(s) } }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        row.addView(btn("Dosya seç", false) { pick() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5) })
        c.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        c.addView(e, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        c.addView(state); c.addView(list)
        foot.addView(add)

        fun show() {
            val p = Kart.parse(e.text.toString(), kind); val have = known()
            list.removeAllViews()
            val fresh = p.indices.filter { key(p[it]) !in have }
            val n = fresh.count { it !in skipped }
            state.setTextColor(if (p.isEmpty() && e.text.isNotBlank()) Look.red else Look.gray)
            state.text = when {
                e.text.isBlank() -> ""
                p.isEmpty() -> "Bu metinde $unit bulunamadı. Satırlar şöyle olmalı:\n${if (t.liste.isNotEmpty()) Liste.format(t.liste) else Kart.formatHelp(kind)}"
                else -> "$n $unit eklenecek" + (if (p.size > fresh.size) " · ${p.size - fresh.size} tanesi zaten var" else "") + "\nİstemediğine dokun. Yapay zekâ yanılabilir: ayet, hadis ve harekeleri kontrol et."
            }
            for (i in fresh.take(60)) list.addView(preview(p[i], i in skipped) { if (!skipped.add(i)) skipped.remove(i); redraw?.invoke() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            if (fresh.size > 60) list.addView(label("ve ${fresh.size - 60} $unit daha", 13f, Look.gray).apply { setPadding(dp(2), dp(10), 0, 0) })
            add.text = if (n > 0) "$n $unit ekle" else "Ekle"; add.alpha = if (n > 0) 1f else 0.4f; add.isEnabled = n > 0
        }
        redraw = { show() }
        watch(e) { skipped.clear(); show() }
        show()
    }

    private fun key(a: Array<String>) = Kart.sameKey(if (kind == Kart.HADIS) a[1] else a[0])
    private fun known(): Set<String> = if (t.liste.isNotEmpty()) (Liste.builtin(t.liste) + Liste.items(t.liste)).map { key(it) }.toSet()
        else deck?.cards?.map { Kart.sameKey(if (kind == Kart.HADIS) it.b else it.f) }?.toSet() ?: emptySet()

    private fun preview(a: Array<String>, off: Boolean, click: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(11), dp(14), dp(11)); background = cardBg(14); alpha = if (off) 0.35f else 1f
        val ar = Kart.isArabic(a[0])
        val front = if (kind == Kart.HADIS) a[1] else a[0]
        addView(label((if (off) "✕  " else "") + front, if (ar) 20f else 15f).apply { if (ar) { textDirection = View.TEXT_DIRECTION_RTL; Kelime.font(this@KartEkleActivity)?.let { typeface = it } } }, LinearLayout.LayoutParams(-1, -2))
        val sub = if (kind == Kart.HADIS) a[3].ifEmpty { "Kaynak yok" } else a[1]
        addView(label(sub, 14f, if (kind == Kart.HADIS && a[3].isEmpty()) Look.red else Look.gray).apply { setPadding(0, dp(3), 0, 0) })
        setOnClickListener { buzz(); click() }
    }

    private fun addAll() {
        val have = known().toHashSet()
        val sel = Kart.parse(answer?.text?.toString() ?: "", kind).filterIndexed { i, a -> i !in skipped && have.add(key(a)) }
        if (sel.isEmpty()) return
        val n = if (t.liste.isNotEmpty()) Liste.add(t.liste, sel.joinToString("\n") { Liste.line(t.liste, it) }) else deck?.let { Kart.addParsed(it, sel) } ?: 0
        KartTaslak.clear(); answer = null
        toast("$n $unit eklendi")
        // gelinen sayfa ana ekrana dönüşte kapandıysa yeniden açılır
        if (t.liste.isEmpty() && !KartActivity.alive) startActivity(Intent(this, KartActivity::class.java).putExtra(KartActivity.EXTRA_DECK, t.deck).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else if (t.liste.isNotEmpty() && !ListeActivity.alive) startActivity(Intent(this, ListeActivity::class.java).putExtra(ListeActivity.EXTRA_KIND, t.liste).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
    }

    // ---------------------------------------------------------------- dosya

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/csv", "text/comma-separated-values", "text/tab-separated-values"))
        @Suppress("DEPRECATION") runCatching { startActivityForResult(i, PICK_TEXT) }.onFailure { toast("Dosya seçici açılamadı") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(req, res, data)
        if (req != PICK_TEXT || res != RESULT_OK) return
        val uri = data?.data ?: return
        val s = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: run { toast("Dosya okunamadı"); return }
        answer?.setText(s.removePrefix("\uFEFF"))
    }
}
