package com.humam.sade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * EPUB okuyucu: yazı büyür/küçülür, açık/sepya/koyu zemin, içindekiler, kaldığın yer,
 * metni seçip "Alıntıla" (Alıntılarım'da toplanır, karta çevrilebilir). İnternete çıkmaz:
 * kitabın sayfaları ve resimleri zip'ten doğrudan verilir, dışarıya giden her istek boş döner.
 */
class EpubActivity : BaseActivity() {

    companion object {
        const val EXTRA_FILE = "file"
        private const val HOST = "kitap.local"
        val THEMES = arrayOf("Açık", "Sepya", "Koyu")
        private val BG = arrayOf("#FBF8F1", "#F4ECD8", "#141414")
        private val FG = arrayOf("#1E1E1E", "#3B2F25", "#DADADA")

        fun quotes(): JSONArray = runCatching { JSONArray(Db.flagStr("alintilar").ifEmpty { "[]" }) }.getOrDefault(JSONArray())

        fun addQuote(text: String, book: String, ch: String) {
            val a = quotes()
            a.put(JSONObject().put("t", text.trim()).put("b", book).put("c", ch).put("d", Db.today()))
            Db.setFlagStr("alintilar", a.toString())
        }

        /** Alıntılarım: dokun › kopyala / karta çevir / sil */
        fun showQuotes(a: Activity) {
            val q = quotes()
            if (q.length() == 0) { a.toast("Henüz alıntı yok: okurken metni seç › Alıntıla"); return }
            val items = (q.length() - 1 downTo 0).map { i -> val o = q.getJSONObject(i); "\u201c${o.optString("t").take(140)}\u201d\n— ${o.optString("b")}" to i }
            a.choose("Alıntılarım (${q.length()})", items.map { it.first }) { w ->
                val i = items[w].second; val o = q.getJSONObject(i)
                a.choose("Alıntı", listOf("Kopyala", "Karta çevir", "Sil")) { k ->
                    when (k) {
                        0 -> { (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                            .setPrimaryClip(android.content.ClipData.newPlainText("alıntı", "\u201c${o.optString("t")}\u201d — ${o.optString("b")}")); a.toast("Kopyalandı") }
                        1 -> {
                            Kart.init(a)
                            val d = Kart.decks.firstOrNull { it.src == "alinti" } ?: Kart.newDeck("Alıntılar", "alinti")
                            val t = o.optString("t")
                            Kart.addCard(d, (t.split(' ').take(6).joinToString(" ") + " …"), "$t\n— ${o.optString("b")}")
                            a.toast("Kart yapıldı · Kartlarım › Alıntılar")
                        }
                        else -> { val out = JSONArray(); for (j in 0 until q.length()) if (j != i) out.put(q.get(j)); Db.setFlagStr("alintilar", out.toString()); a.toast("Silindi") }
                    }
                }
            }
        }
    }

    private var book: Epub? = null
    private lateinit var web: Reader
    private lateinit var info: TextView
    private lateinit var top: LinearLayout
    private var ch = 0
    private var restoreFr = 0.0
    private var lastY = 0
    private var screensSinceMark = 0f
    private val theme get() = Db.flagInt("epubTheme").coerceIn(0, 2)
    private val font get() = Db.flagInt("epubFont").takeIf { it in 70..220 } ?: 110

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(EXTRA_FILE) ?: run { finish(); return }
        val b = Epub.open(File(path)) ?: run { toast("Kitap açılamadı"); finish(); return }
        book = b
        val d = entry()
        ch = (d?.optInt("ch") ?: 0).coerceIn(0, b.chapters.size - 1)
        restoreFr = d?.optDouble("fr", 0.0) ?: 0.0
        screensSinceMark = (d?.optDouble("sm", 0.0) ?: 0.0).toFloat()
        update { it.put("at", System.currentTimeMillis()).put("chs", b.chapters.size) }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(28), dp(8), dp(4)) }
        top.addView(label("‹", 24f, Look.gray).apply { setPadding(dp(6), dp(2), dp(14), dp(2)); setOnClickListener { finish() } })
        top.addView(label(b.title, 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("Aa", 17f, Look.gray).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { buzz(); textMenu() } })
        top.addView(label("☰", 19f, Look.gray).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { buzz(); tocMenu() } })
        top.addView(label("⋯", 20f, Look.gray).apply { setPadding(dp(10), dp(6), dp(8), dp(6)); setOnClickListener { buzz(); moreMenu() } })
        root.addView(top)

        web = Reader(this)
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(10)) }
        foot.addView(label("‹ önceki", 15f, Look.gray).apply { setOnClickListener { go(ch - 1, 0.0) } })
        info = label("", 13f, Look.gray).apply { gravity = Gravity.CENTER }
        foot.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(label("sonraki ›", 15f, Look.accent).apply { setOnClickListener { go(ch + 1, 0.0) } })
        root.addView(foot)
        setContentView(root)
        paintChrome()
        load()
    }

    override fun onBack() = finish()

    override fun onPause() { super.onPause(); saveProgress() }

    override fun onDestroy() { super.onDestroy(); book?.close() }

    // ---------------------------------------------------------------- kayıt

    private fun books(): JSONArray = runCatching { JSONArray(Db.flagStr("readerBooks").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
    private fun entry(): JSONObject? {
        val a = books(); val f = book?.file?.absolutePath ?: return null
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("u") == f) return a.getJSONObject(i)
        return null
    }
    private fun update(fn: (JSONObject) -> Unit) {
        val a = books(); val f = book?.file?.absolutePath ?: return
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("u") == f) { fn(a.getJSONObject(i)); Db.setFlagStr("readerBooks", a.toString()); return }
    }

    private fun saveProgress() {
        if (!::web.isInitialized) return
        web.evaluateJavascript("(function(){var h=document.documentElement.scrollHeight-innerHeight;return h>0?scrollY/h:0})()") { v ->
            val fr = v?.toDoubleOrNull() ?: return@evaluateJavascript
            update { it.put("ch", ch).put("fr", fr).put("chs", book?.chapters?.size ?: 0).put("sm", screensSinceMark.toDouble()) }
        }
    }

    // ---------------------------------------------------------------- görünüm

    private fun paintChrome() {
        val bg = Color.parseColor(BG[theme])
        window.decorView.setBackgroundColor(bg)
        (top.parent as? View)?.setBackgroundColor(bg)
        web.setBackgroundColor(bg)
    }

    private fun css(): String {
        val link = if (theme == 2) "#8AB4F8" else "#2A5DB0"
        return "html,body{background:${BG[theme]} !important;color:${FG[theme]} !important}" +
            "body{font-size:$font% !important;line-height:1.65 !important;padding:6px 20px 80px !important;margin:0 !important;word-wrap:break-word;-webkit-text-size-adjust:none}" +
            "p,div,span,li,h1,h2,h3,h4,h5,blockquote{color:inherit !important;background:transparent !important}" +
            "img,svg,image{max-width:100% !important;height:auto !important}a{color:$link !important}"
    }

    private fun injectCss() {
        val c = css().replace("'", "\\'")
        web.evaluateJavascript("(function(){var s=document.getElementById('st-css');if(!s){s=document.createElement('style');s.id='st-css';(document.head||document.documentElement).appendChild(s);}s.innerHTML='$c';})()", null)
    }

    private fun load() {
        val b = book ?: return
        val path = b.chapters[ch]
        val html = b.bytes(path)?.toString(Charsets.UTF_8) ?: "<p>Bu bölüm okunamadı.</p>"
        val dir = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        info.text = "Bölüm ${ch + 1} / ${b.chapters.size}"
        lastY = 0
        web.loadDataWithBaseURL("https://$HOST/$dir", html, "text/html", "utf-8", null)
    }

    private fun go(n: Int, fr: Double) {
        val b = book ?: return
        if (n < 0 || n >= b.chapters.size) { toast(if (n < 0) "Kitabın başı" else "Kitabın sonu"); return }
        buzz(); saveProgress()
        ch = n; restoreFr = fr; load()
    }

    private fun textMenu() {
        choose("Yazı ve zemin", listOf("Yazıyı büyüt  A+", "Yazıyı küçült  A−", "Zemin: ${THEMES[theme]} › ${THEMES[(theme + 1) % 3]}")) { w ->
            when (w) {
                0 -> Db.setFlagInt("epubFont", (font + 10).coerceAtMost(220))
                1 -> Db.setFlagInt("epubFont", (font - 10).coerceAtLeast(70))
                else -> Db.setFlagInt("epubTheme", (theme + 1) % 3)
            }
            paintChrome(); injectCss()
            if (w < 2) textMenu()
        }
    }

    private fun tocMenu() {
        val b = book ?: return
        val toc = b.toc.filter { b.chapterOf(it.second) >= 0 }
        if (toc.isEmpty()) {
            choose("Bölümler", b.chapters.indices.map { "Bölüm ${it + 1}" + if (it == ch) "  ·  buradasın" else "" }) { go(it, 0.0) }
            return
        }
        choose("İçindekiler", toc.map { it.first + if (b.chapterOf(it.second) == ch) "  ·" else "" }) { w -> go(b.chapterOf(toc[w].second), 0.0) }
    }

    private fun moreMenu() {
        choose(book?.title ?: "Kitap", listOf("Okudum (Ahiret Yolum'a say)", "Alıntılarım", "Alıntı nasıl alınır?")) { w ->
            when (w) {
                0 -> {
                    val sug = Math.round(screensSinceMark).coerceIn(1, 100)
                    stepper("Okudum", "Yaklaşık $sug ekran okudun · Ahiret Yolum › Kitap'a sayfa olarak eklenir", sug, 0, 300, "Kaydet") { n ->
                        if (n > 0) { runCatching { Yol.addKitap(n) }; toast("Bugün +$n sayfa") }
                        screensSinceMark = 0f; saveProgress()
                    }
                }
                1 -> showQuotes(this)
                else -> toast("Metne uzun bas, seçimi genişlet, açılan menüden \u201cAlıntıla\u201d")
            }
        }
    }

    // ---------------------------------------------------------------- WebView

    @SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
    private inner class Reader(ctx: Context) : WebView(ctx) {
        init {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.builtInZoomControls = false
            settings.textZoom = 100
            isVerticalScrollBarEnabled = false
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                    val u = req.url
                    if (u.host != HOST) return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))   // dışarı çıkış yok
                    val p = Epub.norm(u.path ?: "")
                    val data = book?.bytes(p) ?: ByteArray(0)
                    val ext = p.substringAfterLast('.').lowercase()
                    val mime = when (ext) { "css" -> "text/css"; "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "gif" -> "image/gif"; "svg" -> "image/svg+xml"
                        "webp" -> "image/webp"; "ttf", "otf", "woff", "woff2" -> "font/$ext"; else -> "text/html" }
                    return WebResourceResponse(mime, "utf-8", java.io.ByteArrayInputStream(data))
                }
                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                    val u = req.url
                    if (u.host == HOST) {
                        val n = book?.chapterOf(Epub.norm(u.path ?: "")) ?: -1
                        if (n >= 0) go(n, 0.0)
                    } else toast("Dış bağlantılar açılmaz")
                    return true
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    injectCss()
                    val fr = restoreFr; restoreFr = 0.0
                    if (fr > 0.0) postDelayed({ evaluateJavascript("window.scrollTo(0,(document.documentElement.scrollHeight-innerHeight)*$fr)", null) }, 150)
                }
            }
            setOnScrollChangeListener { _, _, y, _, _ ->
                val h = height.coerceAtLeast(1)
                if (y > lastY) screensSinceMark += (y - lastY).toFloat() / h
                lastY = y
                val total = (contentHeight * resources.displayMetrics.density - h).coerceAtLeast(1f)
                info.text = "Bölüm ${ch + 1} / ${book?.chapters?.size ?: 0} · %${(y / total * 100).toInt().coerceIn(0, 100)}"
            }
        }

        /** Metin seçilince açılan menüye "Alıntıla" eklenir */
        override fun startActionMode(cb: ActionMode.Callback, type: Int): ActionMode? = super.startActionMode(wrap(cb), type)
        override fun startActionMode(cb: ActionMode.Callback): ActionMode? = super.startActionMode(wrap(cb))

        private fun wrap(cb: ActionMode.Callback): ActionMode.Callback = object : ActionMode.Callback2() {
            override fun onCreateActionMode(m: ActionMode, menu: Menu): Boolean { val r = cb.onCreateActionMode(m, menu); menu.add(0, 7701, 0, "Alıntıla"); return r }
            override fun onPrepareActionMode(m: ActionMode, menu: Menu) = cb.onPrepareActionMode(m, menu)
            override fun onActionItemClicked(m: ActionMode, item: MenuItem): Boolean {
                if (item.itemId == 7701) {
                    evaluateJavascript("window.getSelection().toString()") { v ->
                        val t = runCatching { JSONArray("[$v]").getString(0) }.getOrDefault("").trim()
                        if (t.length >= 3) { addQuote(t, book?.title ?: "", "Bölüm ${ch + 1}"); toast("Alıntılarım'a eklendi") }
                    }
                    m.finish(); return true
                }
                return cb.onActionItemClicked(m, item)
            }
            override fun onDestroyActionMode(m: ActionMode) = cb.onDestroyActionMode(m)
            override fun onGetContentRect(m: ActionMode, view: View, outRect: android.graphics.Rect) {
                if (cb is ActionMode.Callback2) cb.onGetContentRect(m, view, outRect) else super.onGetContentRect(m, view, outRect)
            }
        }
    }
}
