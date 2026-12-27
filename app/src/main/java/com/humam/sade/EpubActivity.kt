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
 * EPUB okuyucu: ekrana sığan sayfalar parmakla çevrilir (istenirse aşağı kaydırılır), arama, ayraç, yazı büyür/küçülür, açık/sepya/koyu zemin, içindekiler, kaldığın yer,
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
        ortu = ZoomView(this).apply { visibility = View.GONE; ilerYon = -1; onCevrildi = { cevrildi() }; onDondu = { dondu() } }
        root.addView(android.widget.FrameLayout(this).apply { addView(web, android.widget.FrameLayout.LayoutParams(-1, -1)); addView(ortu, android.widget.FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(10)) }
        foot.addView(label("‹ önceki", 15f, Look.gray).apply { setOnClickListener { if (sayfali) cevirTus(-1) else go(ch - 1, 0.0) } })
        info = label("", 13f, Look.gray).apply { gravity = Gravity.CENTER; setOnClickListener { buzz(); setFull(true); cubukAc() } }
        foot.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(label("sonraki ›", 15f, Look.accent).apply { setOnClickListener { if (sayfali) cevirTus(1) else go(ch + 1, 0.0) } })
        // metin seçiliyken alt şeridin yerine geçer (telefonun kendi seçim menüsü farklı davransa da çalışır)
        selBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE; setPadding(dp(8), dp(4), dp(8), dp(8)) }
        fun act(t: String, c: Int, w: Float, go: (String) -> Unit) = selBar.addView(label(t, 15f, c).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(10), dp(8), dp(10)); setOnClickListener { buzz(); withSel(go) } }, LinearLayout.LayoutParams(0, -2, w))
        act("★ Favori", Look.accent, 1.1f) { addFav(it) }
        act("Vurgula", Look.accent, 1f) { highlight(it) }
        act("Kopyala", Look.gray, 1f) { copy(it) }
        act("Karta çevir", Look.gray, 1.1f) { toCard(it) }
        this.foot = foot
        root.addView(android.widget.FrameLayout(this).apply { minimumHeight = dp(50); addView(foot, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL)) }, LinearLayout.LayoutParams(-1, -2))
        footBox = root.getChildAt(root.childCount - 1)
        val (mr, mt) = TamEkran.mini(this); mini = mr; miniTv = mt; root.addView(mr, LinearLayout.LayoutParams(-1, -2))
        // seçim şeridi ve çubuklar sayfanın üstünde durur: sayfanın boyu değişip yazı yeniden dizilmesin
        selBar.minimumHeight = dp(50); kok = android.widget.FrameLayout(this).apply { addView(root, android.widget.FrameLayout.LayoutParams(-1, -1)); addView(selBar, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)) }
        setContentView(kok)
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
        TamEkran.set(this, on); if (on) TamEkran.tip(this, if (sayfali) "Sayfayı parmağınla çevir · arama ve çıkış için ortaya dokun" else "Arama ve çıkış için ortaya dokun")
        cubukKapat()
    }
    /** Alttaki bilgi hem çubukta hem tam ekranın ince satırında */
    private fun setInfo(t: String) { info.text = t; miniTv?.text = t }

    override fun onResume() { super.onResume(); Devam.clear() }
    override fun onPause() {
        super.onPause(); saveProgress()
        val b = book ?: return
        if (isFinishing) Devam.clear() else Devam.set("epub", "${entry()?.optString("n")?.ifBlank { null } ?: b.title} · Bölüm ${ch + 1}") { it.put("u", b.file.absolutePath) }
    }

    override fun onDestroy() { super.onDestroy(); AraPencere.iptal(); havuz.shutdownNow(); book?.close() }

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
        if (sayfali) { if (yuklendi) update { it.put("ch", ch).put("fr", simdi()).put("chs", book?.chapters?.size ?: 0).put("sm", screensSinceMark.toDouble()) }; return }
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
        web.setBackgroundColor(bg); if (::selBar.isInitialized) selBar.setBackgroundColor(bg)
    }

    private fun css(): String {
        val link = if (theme == 2) "#8AB4F8" else "#2A5DB0"
        return EpubSayfa.renkler(BG[theme], FG[theme], link) +
            (if (sayfali) EpubSayfa.css(cssW, cssH, font) else "body{font-size:$font% !important;line-height:1.65 !important;padding:6px 20px 80px !important;margin:0 !important;word-wrap:break-word;-webkit-text-size-adjust:none}img,svg,image{max-width:100% !important;height:auto !important}") +
            "::selection{background:rgba(255,176,32,.45)}*{-webkit-user-select:text !important;user-select:text !important}"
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
        web.evaluateJavascript("""(function(){var a=$arr;var s=window.getSelection();var y=window.scrollY,x=window.scrollX;document.designMode='on';
            for(var i=0;i<a.length;i++){s.collapse(document.body,0);var n=0;while(n<20&&window.find(a[i],true,false,false,false,false,false)){document.execCommand('hiliteColor',false,'rgba(255,200,60,0.38)');n++;}}
            s.removeAllRanges();document.designMode='off';window.scrollTo(x,y);})()""", null)
    }
    private fun hlMenu() {
        val l = hls()
        if (l.isEmpty()) { toast("Bu bölümde vurgu yok. Metni seç, alttan \u201cVurgula\u201d"); return }
        choose("Bu bölümün vurguları · dokun: sil", l.map { it.take(90) + if (it.length > 90) "…" else "" }) { i ->
            setHls(ch, l.filterIndexed { j, _ -> j != i }); if (sayfali) { bekSayfa = sayfa }; load(); toast("Vurgu silindi")
        }
    }

    private fun copy(t: String) { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("kitap", t)); toast("Kopyalandı") }
    private fun toCard(t: String) { Kart.init(this); Kart.fromText(t, "${book?.title ?: ""} · Bölüm ${ch + 1}"); toast("Kart yapıldı · Kartlar › Kitaplardan") }

    private var yukNo = 0; private var bekleme = 0
    private fun load() {
        val b = book ?: return
        // sayfa ölçüsü bilinmeden yüklenmez (stil yazıyla birlikte girer)
        if (web.width == 0 && bekleme++ < 100) { web.postDelayed({ if (!isFinishing) load() }, 16); return }
        bekleme = 0
        val path = b.chapters[ch]
        val html = b.bytes(path)?.toString(Charsets.UTF_8) ?: "<p>Bu bölüm okunamadı.</p>"
        val dir = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        yuklendi = false
        if (!sayfali) setInfo("Bölüm ${ch + 1} / ${b.chapters.size}")
        lastY = 0
        web.loadDataWithBaseURL("https://$HOST/$dir", EpubSayfa.hazirla(html, css(), ++yukNo), "text/html", "utf-8", null)
    }

    /** Bölüme gider; [id]: bölümün içindeki başlık ya da dipnot */
    private fun go(n: Int, fr: Double, id: String = "") {
        val b = book ?: return
        if (n < 0 || n >= b.chapters.size) { toast(if (n < 0) "Kitabın başı" else "Kitabın sonu"); return }
        buzz(); saveProgress(); if (gecerken) ortuKapat(); araKapat()
        git(n, -3, fr, id) {}
    }

    // ---------------------------------------------------------------- sayfa sayfa okuma

    /** Ekrana sığan sayfalar (standart) ya da aşağı kaydırarak */
    private val sayfali get() = !Db.flag("epubAkis")
    private lateinit var kok: android.widget.FrameLayout
    private lateinit var ortu: ZoomView                       // geçiş sırasında sayfanın resmi
    private var sayfa = 0; private var sayfaN = 1; private var yuklendi = false
    private var bekSayfa = -3; private var capa = ""; private var hazirIs: (() -> Unit)? = null
    private val cssW get() = (web.width / resources.displayMetrics.density).toInt().coerceAtLeast(120)
    private val cssH get() = (web.height / resources.displayMetrics.density).toInt().coerceAtLeast(160)
    /** Bölümün neresinde: 0 başı, 1 sonu */
    private fun simdi(): Double = if (sayfaN > 1) sayfa.toDouble() / (sayfaN - 1) else 0.0

    private fun oku(v: String?): Boolean { val l = runCatching { JSONArray(v) }.getOrNull() ?: return false; if (l.length() < 2) return false; sayfa = l.optInt(0); sayfaN = l.optInt(1, 1).coerceAtLeast(1); bilgi(); return true }
    /** Yazı ekrana çizildikten sonra */
    private fun cizilince(f: () -> Unit) { web.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() { override fun onComplete(id: Long) { if (!isFinishing) f() } }) }
    /** Stili koyar, sayfaları sayar, istenen yere gider. s: sayfa, -1 son, -2 ekrandaki yazıda kal, -3 orana ya da başlığa */
    private fun kur(s: Int, fr: Double = 0.0, id: String = "", sonra: () -> Unit = {}) {
        if (web.width == 0) { web.post { if (web.width > 0) kur(s, fr, id, sonra) }; return }
        web.evaluateJavascript("__k.kur(${JSONObject.quote(css())},$cssW,$cssH,$s,$fr,${JSONObject.quote(id)})") { v -> if (oku(v)) { yuklendi = true; cizilince(sonra) } }
    }
    private fun git(c: Int, s: Int, fr: Double = 0.0, id: String = "", sonra: () -> Unit) {
        if (sayfali && c == ch && yuklendi) { if (s == -3) kur(-3, fr, id, sonra) else web.evaluateJavascript("__k.git($s)") { v -> if (oku(v)) cizilince(sonra) }; return }
        ch = c; bekSayfa = s; restoreFr = fr; capa = id; hazirIs = sonra; load()
    }
    private fun sayfaGeldi() {
        val fr = restoreFr; restoreFr = 0.0; val id = capa; capa = ""; val s = bekSayfa; bekSayfa = -3; val is0 = hazirIs; hazirIs = null
        if (sayfali) { paintHls(); kur(s, fr, id) { is0?.invoke() }; return }
        paintHls(); yuklendi = true
        if (id.isNotEmpty()) web.postDelayed({ web.evaluateJavascript("(function(){var e=document.getElementById(${JSONObject.quote(id)});if(e)e.scrollIntoView()})()", null); is0?.invoke() }, 150)
        else if (fr > 0.0) web.postDelayed({ web.evaluateJavascript("window.scrollTo(0,(document.documentElement.scrollHeight-innerHeight)*$fr)", null); is0?.invoke() }, 150) else is0?.invoke()
    }
    /** Yazı boyu ya da zemin değişti */
    private fun yenile() { paintChrome(); if (sayfali) kur(-2) else injectCss() }

    private fun komsu(yon: Int): Pair<Int, Int>? { val n = book?.chapters?.size ?: 0
        return if (yon > 0) (if (sayfa < sayfaN - 1) ch to sayfa + 1 else if (ch < n - 1) ch + 1 to 0 else null) else if (sayfa > 0) ch to sayfa - 1 else if (ch > 0) ch - 1 to -1 else null }
    // Geçiş: ekrandaki sayfanın resmi üste konur, alttaki gerçek sayfa hemen istenen yere gider; üstteki yaprak parmakla çekilir.
    // Alttan görünen hep canlı sayfadır: numara ile görünen sayfa ayrışamaz, eski ya da renksiz bir resim kalamaz.
    private var gecerken = false; private var nesil = 0; private var hedefHazir = false; private var sonuc = 0; private var donus = 0 to 0; private var beklenen: (() -> Unit)? = null
    private var ortuHazir = false; private var bekDx = 0f; private var bekBirak: Float? = null
    private fun yazilim(): android.graphics.Bitmap? = runCatching { android.graphics.Bitmap.createBitmap(web.width, web.height, android.graphics.Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); c.drawColor(Color.parseColor(BG[theme])); c.translate(-web.scrollX.toFloat(), -web.scrollY.toFloat()); web.draw(c) } }.getOrNull()
    /** Ekranda o an ne görünüyorsa o */
    private fun yakala(f: (android.graphics.Bitmap?) -> Unit) { runCatching { val b = android.graphics.Bitmap.createBitmap(web.width, web.height, android.graphics.Bitmap.Config.ARGB_8888); val l = IntArray(2); web.getLocationInWindow(l)
        android.view.PixelCopy.request(window, android.graphics.Rect(l[0], l[1], l[0] + web.width, l[1] + web.height), b, { r -> f(if (r == android.view.PixelCopy.SUCCESS) b else yazilim()) }, handler) }.onFailure { f(yazilim()) } }

    private fun cevirBasla(yon: Int): Boolean {
        if (gecerken || !yuklendi || mode != null) return false
        val k = komsu(yon); if (k == null) { toast(if (yon < 0) "Kitabın başı" else "Kitabın sonu"); return false }
        val bg = Color.parseColor(BG[theme]); val g = ++nesil
        gecerken = true; hedefHazir = false; sonuc = 0; donus = ch to sayfa; beklenen = null; ortuHazir = false; bekDx = 0f; bekBirak = null
        yakala { b -> if (g != nesil || isFinishing) return@yakala
            if (b == null) { git(k.first, k.second) { if (g == nesil) ortuKapat() }; return@yakala }
            // hangi yöne çekilirse çekilsin üstteki yaprak o yana gider
            ortu.ilerYon = -yon; ortu.kagit = bg; ortu.background = null; ortu.altCanli = false; ortu.cevir = SayfaGecis.tur.coerceAtLeast(1); ortu.setBitmap(b); ortu.sonrakiY = null; ortu.oncekiY = null; ortu.varSonraki = true; ortu.varOnceki = false
            ortu.visibility = View.VISIBLE; ortuHazir = true; if (bekDx != 0f) ortu.kaydir(bekDx); bekBirak?.let { ortu.birak(it) }
            ortu.postOnAnimation { if (g == nesil) git(k.first, k.second) { if (g != nesil) return@git; hedefHazir = true; if (sonuc == 1) ortuKapat() else { ortu.altCanli = true; beklenen?.let { f -> beklenen = null; f() } } } } }
        // sayfa hazırlanamazsa ekran örtülü kalmasın
        ortu.postDelayed({ if (g == nesil && gecerken) ortuKapat() }, 5_000L)
        return true
    }
    private fun cek(dx: Float) { if (ortuHazir) ortu.kaydir(dx) else bekDx += dx }
    private fun birak(v: Float) { if (ortuHazir) ortu.birak(v) else bekBirak = v }
    private fun cevrildi() { sonuc = 1; screensSinceMark += 1f; if (hedefHazir) ortuKapat() else ortu.setBackgroundColor(Color.parseColor(BG[theme])) }
    private fun dondu() { sonuc = -1; val g = ++nesil; git(donus.first, donus.second) { if (g == nesil) ortuKapat() }; ortu.postDelayed({ if (g == nesil && gecerken) ortuKapat() }, 5_000L) }
    private fun ortuKapat() { nesil++; gecerken = false; ortuHazir = false; beklenen = null; ortu.visibility = View.GONE; ortu.background = null; ortu.altCanli = false; ortu.setBitmap(null); saveProgress(); cubukYaz() }
    /** Kenara dokununca ya da alttaki düğmeyle */
    private fun cevirTus(yon: Int) { val k = komsu(yon); if (k == null) { toast(if (yon < 0) "Kitabın başı" else "Kitabın sonu"); return }; if (gecerken || !yuklendi) return; buzz()
        if (SayfaGecis.tur == 0) { if (yon > 0) screensSinceMark += 1f; git(k.first, k.second) { saveProgress() }; return }
        if (!cevirBasla(yon)) return; val g = nesil; val f = { if (g == nesil && ortuHazir) ortu.cevirYap(1); Unit }; beklenen = f; ortu.postDelayed({ if (beklenen === f) { beklenen = null; f() } }, 500L) }

    // ---------------------------------------------------------------- çubuklar, arama, ayraç

    private val havuz = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var cubuk: PdfCubuk? = null; private var geri: Pair<Int, Double>? = null
    private fun binde(c: Int = ch, fr: Double = simdi()) = (EpubSayfa.oran(book?.boylar ?: emptyList(), c, fr) * 1000).toInt()
    private fun bilgi() { if (sayfali) setInfo("Bölüm ${ch + 1} · s. ${sayfa + 1} / $sayfaN · %${binde() / 10}"); if (!gecerken) cubukYaz() }
    private fun cubukKapat() { cubuk?.let { k -> kok.removeView(k.ust); kok.removeView(k.alt) }; cubuk = null }
    private fun cubukAc() { val b = book ?: return; cubukKapat(); araKapat()
        val k = PdfCubuk(this, entry()?.optString("n")?.ifBlank { null } ?: b.title, 1001, false, epub = true) { p -> val (c, _) = EpubSayfa.yer(b.boylar, p / 1000.0); "Bölüm ${c + 1} · %${p / 10}" }; cubuk = k
        k.cik = { setFull(false) }; k.ara = { araAc() }; k.icindekiler = { tocMenu() }; k.yazi = { textMenu() }; k.menu = { moreMenu() }; k.sor = { tocMenu() }
        k.git = { p -> val (c, fr) = EpubSayfa.yer(b.boylar, p / 1000.0); uzaga(c, fr) }; k.don = { geri?.let { (c, fr) -> uzaga(c, fr) } }; k.ayrac = { ayracKoy() }
        kok.addView(k.ust, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); kok.addView(k.alt, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); yerAl { cubukYaz() }
        for (v in listOf(k.ust, k.alt)) { v.alpha = 0f; v.animate().alpha(1f).setDuration(160).start() } }
    private var sonFr = 0.0
    /** Kaydırarak okurken yer sayfadan sorulur */
    private fun yerAl(f: () -> Unit) { if (sayfali) { sonFr = simdi(); f() } else web.evaluateJavascript("(function(){var h=document.documentElement.scrollHeight-innerHeight;return h>0?scrollY/h:0})()") { v -> sonFr = v?.toDoubleOrNull() ?: 0.0; f() } }
    private fun cubukYaz() { val k = cubuk ?: return; if (sayfali) sonFr = simdi(); k.goster(binde(ch, sonFr), geri?.let { (c, fr) -> if (c == ch && Math.abs(fr - sonFr) < .001) "" else "↩ %${binde(c, fr) / 10}" } ?: "", ayracSira() >= 0) }
    private fun uzaga(c: Int, fr: Double, id: String = "") = yerAl { if (gecerken) ortuKapat(); geri = ch to sonFr; buzz(); saveProgress(); git(c, -3, fr, id) { saveProgress(); yerAl { cubukYaz() } } }
    private fun ayraclar(): List<JSONObject> = entry()?.optJSONArray("ay")?.let { x -> (0 until x.length()).map { x.getJSONObject(it) } } ?: emptyList()
    private fun ayracSira(): Int = ayraclar().indexOfFirst { it.optInt("c") == ch && (if (sayfali) Math.round(it.optDouble("fr") * (sayfaN - 1)).toInt() == sayfa else Math.abs(it.optDouble("fr") - sonFr) < .02) }
    private fun ayracKoy() = yerAl { val i = ayracSira(); val l = ayraclar().toMutableList()
        if (i >= 0) { l.removeAt(i); update { it.put("ay", JSONArray(l)) }; cubukYaz() }
        else web.evaluateJavascript("window.__k?__k.soz():''") { v -> val t = runCatching { JSONArray("[$v]").getString(0) }.getOrDefault("")
            l += JSONObject().put("c", ch).put("fr", sonFr).put("t", t.take(70)); update { it.put("ay", JSONArray(l.sortedBy { o -> o.optInt("c") + o.optDouble("fr") })) }; cubukYaz() } }
    private fun ayracListe() = yerAl { val l = ayraclar(); val burada = ayracSira() >= 0
        choose("Ayraçlar", l.map { "%${binde(it.optInt("c"), it.optDouble("fr")) / 10} · ${it.optString("t").ifBlank { "Bölüm ${it.optInt("c") + 1}" }}" } + (if (burada) "Buradaki ayracı kaldır" else "Buraya ayraç koy")) { i -> if (i < l.size) uzaga(l[i].optInt("c"), l[i].optDouble("fr")) else ayracKoy() } }

    private var araSoz = ""; private var araL: List<PdfAra.Sonuc> = emptyList(); private var araBar: View? = null
    private fun araKapat() { araBar?.let { kok.removeView(it); web.evaluateJavascript("getSelection().removeAllRanges()", null) }; araBar = null }
    private fun araAc() { val b = book ?: return
        AraPencere.ac(this, araSoz, b.chapters.size, havuz, "Bölüm", "Kitapta aranacak yazı yok.", 40, { b.metin(it) }, { if (full) TamEkran.set(this, true) }) { q, l, i -> araSoz = q; araL = l; cubukKapat(); yerAl { geri = ch to sonFr; araGit(i) } } }
    private fun araGit(i: Int) { val s = araL.getOrNull(i) ?: return
        // aynı bölümde aynı sözün kaçıncı geçişi
        val k = araL.take(i).count { it.sayfa == s.sayfa && it.soz == s.soz }
        val bul = { web.evaluateJavascript("__k.bul(${JSONObject.quote(s.soz)},$k)") { v -> if (sayfali) { oku(v); saveProgress() } } }
        if (s.sayfa == ch && yuklendi) bul() else git(s.sayfa, 0) { bul() }
        araBar?.let { kok.removeView(it) }; araBar = AraPencere.cubuk(this, araSoz, i, araL.size, { araGit(it) }, { araKapat(); araAc() }) { araKapat() }.also { kok.addView(it, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)) } }

    private fun textMenu() {
        val o = mutableListOf("Yazıyı büyüt  A+", "Yazıyı küçült  A−", "Zemin: ${THEMES[theme]} › ${THEMES[(theme + 1) % 3]}", "Okuma: " + if (sayfali) "sayfa sayfa" else "aşağı kaydırarak"); if (sayfali) o += "Sayfa geçişi: ${SayfaGecis.AD[SayfaGecis.tur]}"
        choose("Yazı ve sayfa", o) { w ->
            when (w) {
                0 -> Db.setFlagInt("epubFont", (font + 10).coerceAtMost(220))
                1 -> Db.setFlagInt("epubFont", (font - 10).coerceAtLeast(70))
                2 -> Db.setFlagInt("epubTheme", (theme + 1) % 3)
                3 -> { yerAl { if (gecerken) ortuKapat(); Db.setFlag("epubAkis", sayfali); bekSayfa = -3; restoreFr = sonFr; capa = ""; load(); toast(if (sayfali) "Sayfalar parmağınla çevrilir" else "Bölüm aşağı doğru kayar") }; return@choose }
                else -> { SayfaGecis.sec(this) { SayfaGecis.tur = it }; return@choose }
            }
            yenile()
            if (w < 2) textMenu()
        }
    }

    private fun tocMenu() {
        val b = book ?: return
        val toc = b.toc.filter { b.chapterOf(it.second) >= 0 }
        if (toc.isEmpty()) {
            choose("Bölümler", b.chapters.indices.map { "Bölüm ${it + 1}" + if (it == ch) "  ·  buradasın" else "" }) { uzaga(it, 0.0) }
            return
        }
        choose("İçindekiler", toc.map { it.first + if (b.chapterOf(it.second) == ch) "  ·" else "" }) { w -> uzaga(b.chapterOf(toc[w].second), 0.0, toc[w].second.substringAfter('#', "")) }
    }

    private fun moreMenu() {
        val o = listOf("Okudum (Ahiret Yolum'a say)", "Favorilerim", "Favoriye nasıl eklenir?", "Bu bölümün vurguları", "Kitapta ara", "Ayraçlar"); val sira = listOf(4, 5, 0, 3, 1, 2)
        choose(book?.title ?: "Kitap", sira.map { o[it] }) { x ->
            when (sira[x]) {
                4 -> araAc()
                5 -> ayracListe()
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
                        if (n >= 0) uzaga(n, 0.0, u.fragment ?: "")
                    } else toast("Dış bağlantılar açılmaz")
                    return true
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    // yarıda bırakılan eski yüklemenin bitişi yenisinin yerine geçmesin
                    evaluateJavascript("window.__g||0") { v -> if (v?.toIntOrNull() == yukNo && !yuklendi) sayfaGeldi() }
                }
            }
            setOnScrollChangeListener { _, _, y, _, _ ->
                if (sayfali) return@setOnScrollChangeListener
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
                if (mode != null || link || System.currentTimeMillis() - modeEnd < 700) return false
                val orta = e.x > width / 4f && e.x < width * 3 / 4f
                if (cubuk != null) cubukKapat() else if (orta) { buzz(); if (full) cubukAc() else setFull(true) } else if (sayfali) cevirTus(if (e.x < width / 2f) -1 else 1)
                return false
            }
        })
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
            if (sayfali && sayfaTouch(e)) return true
            tap.onTouchEvent(e); return super.onTouchEvent(e)
        }
        private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop; private var x0 = 0f; private var y0 = 0f; private var sonX = 0f; private var cekiyor = false; private var duz = false; private var yoksay = false; private var hiz: android.view.VelocityTracker? = null
        /** Yatay sürükleme sayfayı çevirir; dokunma, bağlantı ve yazı seçme sayfaya kalır */
        private fun sayfaTouch(e: android.view.MotionEvent): Boolean {
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { ortu.gecisiBitir(); x0 = e.x; y0 = e.y; cekiyor = false; duz = false; yoksay = gecerken; hiz?.recycle(); hiz = android.view.VelocityTracker.obtain().apply { addMovement(e) }; return yoksay }
                android.view.MotionEvent.ACTION_MOVE -> { if (yoksay) return true; hiz?.addMovement(e)
                    if (!cekiyor && !duz) { if (mode != null || e.pointerCount > 1 || Math.abs(e.x - x0) < slop * 1.2f || Math.abs(e.x - x0) < Math.abs(e.y - y0) * 1.2f) return false
                        if (SayfaGecis.tur == 0) duz = true else if (cevirBasla(if (e.x < x0) 1 else -1)) cekiyor = true else yoksay = true
                        cubukKapat(); val c = android.view.MotionEvent.obtain(e).apply { action = android.view.MotionEvent.ACTION_CANCEL }; tap.onTouchEvent(c); super.onTouchEvent(c); c.recycle(); sonX = e.x }
                    if (cekiyor) { cek(e.x - sonX); sonX = e.x }; return true }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { if (yoksay) return true; if (!cekiyor && !duz) return false
                    val v = hiz?.let { it.addMovement(e); it.computeCurrentVelocity(1000); it.xVelocity } ?: 0f
                    if (cekiyor) this@EpubActivity.birak(if (e.actionMasked == android.view.MotionEvent.ACTION_UP) v else 0f) else if (Math.abs(e.x - x0) > width * .12f) cevirTus(if (e.x < x0) 1 else -1)
                    cekiyor = false; duz = false; return true }
            }
            return yoksay || cekiyor || duz
        }
        private val boyDegisti = Runnable { if (sayfali && yuklendi && !gecerken && mode == null) kur(-2) }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); if (ow > 0 && (w != ow || h != oh)) { removeCallbacks(boyDegisti); postDelayed(boyDegisti, 90) } }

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
                if (r) { ours(menu); mode = m; selBar.visibility = View.VISIBLE; cubukKapat() }
                return r
            }
            override fun onPrepareActionMode(m: ActionMode, menu: Menu): Boolean { val r = cb.onPrepareActionMode(m, menu); ours(menu); return r }
            override fun onActionItemClicked(m: ActionMode, item: MenuItem): Boolean {
                if (item.itemId == 7701) { withSel { addFav(it) }; return true }
                if (item.itemId == 7702) { withSel { highlight(it) }; return true }
                return cb.onActionItemClicked(m, item)
            }
            override fun onDestroyActionMode(m: ActionMode) { cb.onDestroyActionMode(m); if (mode === m) mode = null; modeEnd = System.currentTimeMillis(); selBar.visibility = View.GONE; if (sayfali && yuklendi && !gecerken) evaluateJavascript("__k.git($sayfa)", null) }
            override fun onGetContentRect(m: ActionMode, view: View, outRect: android.graphics.Rect) {
                if (cb is ActionMode.Callback2) cb.onGetContentRect(m, view, outRect) else super.onGetContentRect(m, view, outRect)
            }
        }
    }
}
