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
 * metni seçip favorilere ekleme (her kitabın kendi bölümü olur), kopyalama, karta çevirme. İnternete çıkmaz:
 * kitabın sayfaları ve resimleri zip'ten doğrudan verilir, dışarıya giden her istek boş döner.
 */
class EpubActivity : BaseActivity() {

    companion object {
        const val EXTRA_FILE = "file"
        /** Açılacak bölüm (favoriden gelince) */
        const val EXTRA_CH = "ch"
        private const val HOST = "kitap.local"
        val THEMES = arrayOf("Açık", "Sepya", "Koyu")
        private val BG = arrayOf("#FBF8F1", "#F4ECD8", "#141414")
        private val FG = arrayOf("#1E1E1E", "#3B2F25", "#DADADA")
    }

    private var book: Epub? = null
    private lateinit var web: Reader
    private lateinit var info: TextView
    private lateinit var foot: View
    private lateinit var selBar: LinearLayout
    private var mode: ActionMode? = null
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
        intent.getIntExtra(EXTRA_CH, -1).takeIf { it in b.chapters.indices && savedInstanceState == null }?.let { if (it != ch) { ch = it; restoreFr = 0.0 } }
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
        top.addView(label("⛶", 18f, Look.gray).apply { contentDescription = Dil.t("Tam ekran"); setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { buzz(); setFull(true) } }, 2)

        web = Reader(this)
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(10)) }
        foot.addView(label("‹ önceki", 15f, Look.gray).apply { setOnClickListener { go(ch - 1, 0.0) } })
        info = label("", 13f, Look.gray).apply { gravity = Gravity.CENTER }
        foot.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(label("sonraki ›", 15f, Look.accent).apply { setOnClickListener { go(ch + 1, 0.0) } })
        // metin seçiliyken alt şeridin yerine geçer (telefonun kendi seçim menüsü farklı davransa da çalışır)
        selBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE; setPadding(dp(8), dp(4), dp(8), dp(8)) }
        fun act(t: String, c: Int, w: Float, go: (String) -> Unit) = selBar.addView(label(t, 15f, c).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(10), dp(8), dp(10)); setOnClickListener { buzz(); withSel(go) } }, LinearLayout.LayoutParams(0, -2, w))
        act("★ Favori", Look.accent, 1.1f) { addFav(it) }
        act("Vurgula", Look.accent, 1f) { highlight(it) }
        act("Kopyala", Look.gray, 1f) { copy(it) }
        act("Karta çevir", Look.gray, 1.1f) { toCard(it) }
        this.foot = foot
        root.addView(android.widget.FrameLayout(this).apply { minimumHeight = dp(50); addView(foot, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL)); addView(selBar, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL)) })
        footBox = root.getChildAt(root.childCount - 1)
        val (mr, mt) = TamEkran.mini(this); mini = mr; miniTv = mt; root.addView(mr, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        paintChrome()
        load()
    }

    override fun onBack() { if (full) setFull(false) else finish() }

    // tam ekran: ortaya dokununca çubuklar gizlenir / gelir
    internal var full = false; private set
    private var footBox: View? = null; private var mini: View? = null; private var miniTv: TextView? = null
    private var modeEnd = 0L
    internal fun setFull(on: Boolean) {
        full = on
        top.visibility = if (on) View.GONE else View.VISIBLE; footBox?.visibility = if (on) View.GONE else View.VISIBLE
        mini?.visibility = if (on) View.VISIBLE else View.GONE
        TamEkran.set(this, on); if (on) TamEkran.tip(this)
    }
    /** Alttaki bilgi hem çubukta hem tam ekranın ince satırında */
    private fun setInfo(t: String) { info.text = t; miniTv?.text = t }

    override fun onResume() { super.onResume(); Devam.clear() }
    override fun onPause() {
        super.onPause(); saveProgress()
        val b = book ?: return
        if (isFinishing) Devam.clear() else Devam.set("epub", "${entry()?.optString("n")?.ifBlank { null } ?: b.title} · Bölüm ${ch + 1}") { it.put("u", b.file.absolutePath) }
    }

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
            "*{-webkit-user-select:text !important;user-select:text !important}img,svg,image{max-width:100% !important;height:auto !important}a{color:$link !important}"
    }

    private fun injectCss() {
        val c = css().replace("'", "\\'")
        web.evaluateJavascript("(function(){var s=document.getElementById('st-css');if(!s){s=document.createElement('style');s.id='st-css';(document.head||document.documentElement).appendChild(s);}s.innerHTML='$c';})()", null)
    }

    /** Seçili metni alır, iş bitince seçimi kapatır (önce kapatılırsa metin kayboluyordu) */
    private fun withSel(go: (String) -> Unit) = web.evaluateJavascript("(function(){return window.getSelection().toString()})()") { v ->
        val t = runCatching { JSONArray("[$v]").getString(0) }.getOrDefault("").trim()
        if (t.isEmpty()) toast("Önce metni seç") else go(t)
        mode?.finish(); web.evaluateJavascript("window.getSelection().removeAllRanges()", null)
    }

    private fun addFav(t: String) {
        val b = book ?: return
        val id = Favs.addBook(t, b.file.absolutePath, entry()?.optString("n")?.ifBlank { null } ?: b.title, "Bölüm ${ch + 1}", ch)
        toast("Favorilere eklendi · ${Favs.kindName(Favs.byId(id)?.kind ?: "")}")
    }
    // ---------------------------------------------------------------- vurgular (kitap kaydında, bölüm bölüm)

    private fun hls(c: Int = ch): List<String> = entry()?.optJSONObject("hl")?.optJSONArray("$c")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    private fun setHls(c: Int, l: List<String>) = update { o ->
        val m = o.optJSONObject("hl") ?: JSONObject().also { o.put("hl", it) }
        if (l.isEmpty()) m.remove("$c") else m.put("$c", JSONArray(l))
    }
    private fun highlight(t: String) {
        if (t.length < 2) return
        setHls(ch, (hls() + t.take(2000)).distinct()); paintHls(); toast("Vurgulandı")
    }
    /** Kayıtlı vurgular metinde aranıp boyanır (seçim birkaç paragrafa yayılsa da) */
    private fun paintHls() {
        val l = hls(); if (l.isEmpty()) return
        val arr = JSONArray(l).toString()
        web.evaluateJavascript("""(function(){var a=$arr;var s=window.getSelection();var y=window.scrollY;document.designMode='on';
            for(var i=0;i<a.length;i++){s.collapse(document.body,0);var n=0;while(n<20&&window.find(a[i],true,false,false,false,false,false)){document.execCommand('hiliteColor',false,'rgba(255,200,60,0.38)');n++;}}
            s.removeAllRanges();document.designMode='off';window.scrollTo(0,y);})()""", null)
    }
    private fun hlMenu() {
        val l = hls()
        if (l.isEmpty()) { toast("Bu bölümde vurgu yok. Metni seç, alttan \u201cVurgula\u201d"); return }
        choose("Bu bölümün vurguları · dokun: sil", l.map { it.take(90) + if (it.length > 90) "…" else "" }) { i ->
            setHls(ch, l.filterIndexed { j, _ -> j != i }); load(); toast("Vurgu silindi")
        }
    }

    private fun copy(t: String) { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("kitap", t)); toast("Kopyalandı") }
    private fun toCard(t: String) { Kart.init(this); Kart.fromText(t, "${book?.title ?: ""} · Bölüm ${ch + 1}"); toast("Kart yapıldı · Kartlar › Kitaplardan") }

    private fun load() {
        val b = book ?: return
        val path = b.chapters[ch]
        val html = b.bytes(path)?.toString(Charsets.UTF_8) ?: "<p>Bu bölüm okunamadı.</p>"
        val dir = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        setInfo("Bölüm ${ch + 1} / ${b.chapters.size}")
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
        choose(book?.title ?: "Kitap", listOf("Okudum (Ahiret Yolum'a say)", "Favorilerim", "Favoriye nasıl eklenir?", "Bu bölümün vurguları")) { w ->
            when (w) {
                0 -> {
                    val sug = Math.round(screensSinceMark).coerceIn(1, 100)
                    stepper("Okudum", "Yaklaşık $sug ekran okudun · Ahiret Yolum › Kitap'a sayfa olarak eklenir", sug, 0, 300, "Kaydet") { n ->
                        if (n > 0) { runCatching { Yol.addKitap(n) }; toast("Bugün +$n sayfa") }
                        screensSinceMark = 0f; saveProgress()
                    }
                }
                1 -> startActivity(android.content.Intent(this, FavActivity::class.java))
                3 -> hlMenu()
                else -> toast("Metne uzun bas, seçimi genişlet, alttan \u201cFavorilere ekle\u201d")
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
                    injectCss(); paintHls()
                    val fr = restoreFr; restoreFr = 0.0
                    if (fr > 0.0) postDelayed({ evaluateJavascript("window.scrollTo(0,(document.documentElement.scrollHeight-innerHeight)*$fr)", null) }, 150)
                }
            }
            setOnScrollChangeListener { _, _, y, _, _ ->
                val h = height.coerceAtLeast(1)
                if (y > lastY) screensSinceMark += (y - lastY).toFloat() / h
                lastY = y
                val total = (contentHeight * resources.displayMetrics.density - h).coerceAtLeast(1f)
                setInfo("Bölüm ${ch + 1} / ${book?.chapters?.size ?: 0} · %${(y / total * 100).toInt().coerceIn(0, 100)}")
            }
        }

        // yalın dokunuş (bağlantı değil, seçim kapatmıyor) sayfanın ortasındaysa tam ekranı açar / kapatır
        private val tap = android.view.GestureDetector(ctx, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: android.view.MotionEvent): Boolean {
                val link = hitTestResult.type.let { it == HitTestResult.SRC_ANCHOR_TYPE || it == HitTestResult.SRC_IMAGE_ANCHOR_TYPE }
                if (mode == null && !link && System.currentTimeMillis() - modeEnd > 700 && e.x > width / 4f && e.x < width * 3 / 4f) { buzz(); setFull(!full) }
                return false
            }
        })
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: android.view.MotionEvent): Boolean { tap.onTouchEvent(e); return super.onTouchEvent(e) }

        /** Metin seçilince: telefonun menüsüne "Favorilere ekle" eklenir, altta da kendi şeridimiz çıkar */
        override fun startActionMode(cb: ActionMode.Callback, type: Int): ActionMode? = super.startActionMode(wrap(cb), type)
        override fun startActionMode(cb: ActionMode.Callback): ActionMode? = super.startActionMode(wrap(cb))

        // WebView seçim değişince menüyü silip yeniden kurar: düğme her hazırlıkta yerine konur
        private fun ours(menu: Menu) {
            if (menu.findItem(7701) == null) menu.add(0, 7701, 0, "Favorilere ekle").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            if (menu.findItem(7702) == null) menu.add(0, 7702, 1, "Vurgula").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }

        private fun wrap(cb: ActionMode.Callback): ActionMode.Callback = object : ActionMode.Callback2() {
            override fun onCreateActionMode(m: ActionMode, menu: Menu): Boolean {
                val r = cb.onCreateActionMode(m, menu)
                if (r) { ours(menu); mode = m; selBar.visibility = View.VISIBLE; foot.visibility = View.INVISIBLE; footBox?.visibility = View.VISIBLE }
                return r
            }
            override fun onPrepareActionMode(m: ActionMode, menu: Menu): Boolean { val r = cb.onPrepareActionMode(m, menu); ours(menu); return r }
            override fun onActionItemClicked(m: ActionMode, item: MenuItem): Boolean {
                if (item.itemId == 7701) { withSel { addFav(it) }; return true }
                if (item.itemId == 7702) { withSel { highlight(it) }; return true }
                return cb.onActionItemClicked(m, item)
            }
            override fun onDestroyActionMode(m: ActionMode) { cb.onDestroyActionMode(m); if (mode === m) mode = null; modeEnd = System.currentTimeMillis(); selBar.visibility = View.GONE; foot.visibility = View.VISIBLE; if (full) footBox?.visibility = View.GONE }
            override fun onGetContentRect(m: ActionMode, view: View, outRect: android.graphics.Rect) {
                if (cb is ActionMode.Callback2) cb.onGetContentRect(m, view, outRect) else super.onGetContentRect(m, view, outRect)
            }
        }
    }
}
