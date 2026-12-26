package com.humam.sade

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Okuma sayfaları: Kur'an (kendi mushaf PDF'in, hatim takibiyle) ve Okuma (PDF kitaplığı).
 * Telefonla oyalanma isteği geldiğinde Reels yerine buraya geçilsin diye ana ekranın bir kaydırma ötesinde.
 * Çubuklar açıkken yatay kaydırma ana ekranın sayfa geçişidir; tam ekranda kitabın sayfası parmakla çevrilir.
 * Okunan her yeni sayfa Ahiret Yolum'a (Kur'an / Kitap) sayılır.
 */
class ReaderPage(private val a: Activity, private val quran: Boolean) {

    companion object {
        const val PICK_QURAN = 7101
        const val PICK_BOOK = 7102
        private const val KEY_Q = "readerQuran"
        private const val KEY_B = "readerBooks"
        private const val KEY_M = "readerMeal"
        const val PICK_MEAL = 7103
        /** Ahiret Yolum'daki ezberden gelince açılacak mushaf sayfası */
        var jumpTo = -1
        /** Favorilerden "Kitapta aç": kitabın adresi ve sayfası */
        var openBook: Pair<String, Int>? = null
    }

    val view = FrameLayout(a)
    /** Çizilmiş sayfa: görüntü, yazının kutusu, kâğıt rengi, PDF genişliği */
    private class Cizili(val b: Bitmap, val kutu: android.graphics.RectF?, val kagit: Int, val w: Float)
    /** Açık sayfa ve tam ekranda iki komşusu (yalnız ana iş parçacığında; init'ten önce kurulmalı) */
    private val cizili = HashMap<Int, Cizili>()
    private val ui = Handler(Looper.getMainLooper())
    private var doc: JSONObject? = null           // açık belge {u, n, p, c, max}
    private var renderer: PdfRenderer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var zoom: ZoomView? = null
    private var cropBarView: View? = null
    /** Kur'an: metin (mealli) görünüm varsayılan; PDF mushaf isteğe bağlı */
    private var text: QuranText? = null

    private fun startCrop() {
        zoom?.cropMode = true
        cropBarView?.visibility = View.VISIBLE
        a.toast("Tek parmak: seç, köşe ve kenarlardan boyutlandır, içinden taşı · İki parmak: yakınlaş ve kaydır")
    }

    private var undoView: View? = null
    private fun dropBar() { undoView?.let { (it.parent as? ViewGroup)?.removeView(it) }; undoView = null }
    /** Favoriye ekledikten sonra 8 sn: nereye eklendiği, kategori değiştir, not, geri al */
    private fun savedBar(id: Long) {
        val frame = cropBarView?.parent as? FrameLayout ?: run { a.toast("Favorilere eklendi"); return }
        dropBar()
        val name = a.label("", 14f, Color.WHITE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        fun paint() { name.text = "✓ " + Favs.kindName(Favs.byId(id)?.kind ?: "") }
        paint()
        val bar = bottomBar()
        bar.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        barBtn(bar, "Kategori") { a.pickKind("Hangi kategoriye?") { k -> Favs.byId(id)?.let { it.kind = k; Favs.update(it) }; paint() } }
        barBtn(bar, "Not") { a.ask("Not", Favs.byId(id)?.note ?: "") { n -> Favs.byId(id)?.let { it.note = n; Favs.update(it) } } }
        barBtn(bar, "Geri al", Color.LTGRAY) { Favs.remove(a, id); dropBar(); a.toast("Geri alındı") }
        undoView = bar
        frame.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        bar.postDelayed({ if (undoView === bar) dropBar() }, 8000)
    }

    private fun bottomBar() = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; isClickable = true
        setPadding(a.dp(16), a.dp(8), a.dp(8), a.dp(8)); setBackgroundColor(Color.argb(242, 24, 25, 29))
    }
    private fun barBtn(bar: LinearLayout, t: String, c: Int = Look.SWATCH[1].second, click: () -> Unit) = a.label(t, 15f, c).apply {
        setPadding(a.dp(10), a.dp(9), a.dp(10), a.dp(9)); setOnClickListener { a.buzz(); click() }
    }.also { bar.addView(it) }

    // ---------------------------------------------------------------- PDF'te yazı seçme

    private var pdfText: PdfYazi? = null
    private val textPool = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var pageW = 1f                       // sayfanın genişliği (PDF noktası)
    private var sel: PdfYazi.Sel? = null
    private var selBar: View? = null
    private var selGen = 0

    /** Görüntü pikseli ↔ PDF noktası */
    private fun k() = pageW / (zoom?.imageW ?: 1).coerceAtLeast(1)

    private fun longAt(x: Float, y: Float) {
        val d = doc ?: return
        val t = pdfText
        if (t == null || x < 0) { pageMenu(); return }
        val pt = android.graphics.PointF(x * k(), y * k()); val p = d.optInt("p"); val g = ++selGen
        textPool.execute {
            val s = t.select(p, pt, pt)
            // boş yere basınca en yakın kelime gelebilir: parmağın altında yazı yoksa sayfa menüsü
            val near = s != null && s.rects.any { r -> android.graphics.RectF(r).apply { inset(-14f, -12f) }.contains(pt.x, pt.y) }
            ui.post { if (g == selGen && doc?.optInt("p") == p) { if (near) showSel(s!!) else pageMenu() } }
        }
    }

    private fun showSel(s: PdfYazi.Sel) {
        sel = s
        val f = 1f / k()
        zoom?.setSel(s.rects.map { android.graphics.RectF(it.left * f, it.top * f, it.right * f, it.bottom * f) })
        if (selBar != null) return
        dropBar()
        val frame = cropBarView?.parent as? FrameLayout ?: return
        val bar = bottomBar()
        barBtn(bar, "★ Favorilere ekle") {
            val c = sel ?: return@barBtn; val d = doc ?: return@barBtn; val p = d.optInt("p")
            val id = Favs.addBook(c.text, if (quran) "kuran" else d.optString("u"), if (quran) "Kur'an" else d.optString("n"), "s.${p + 1}", p)
            clearSel(); savedBar(id)
        }
        barBtn(bar, "Kopyala") { sel?.let { c -> (a.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("kitap", c.text)); a.toast("Kopyalandı") }; clearSel() }
        barBtn(bar, "Karta çevir") { sel?.let { c -> Kart.init(a); Kart.fromText(c.text, "${doc?.optString("n")} · s.${(doc?.optInt("p") ?: 0) + 1}"); a.toast("Kart yapıldı · Kartlar › Kitaplardan") }; clearSel() }
        barBtn(bar, "Diğer", Color.LTGRAY) { clearSel(); pageMenu() }
        val sc = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; setBackgroundColor(Color.argb(242, 24, 25, 29)); addView(bar) }
        selBar = sc
        frame.addView(sc, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }

    private fun clearSel() { selGen++; sel = null; zoom?.setSel(emptyList()); selBar?.let { (it.parent as? ViewGroup)?.removeView(it) }; selBar = null }

    /** Uç sürüklenince (x, y: görüntü pikseli) seçim o noktaya kadar uzar ya da kısalır */
    private fun dragSel(startEnd: Boolean, x: Float, y: Float) {
        val s = sel ?: return; val t = pdfText ?: return; val p = doc?.optInt("p") ?: return
        val pt = android.graphics.PointF(x * k(), y * k()); val g = ++selGen
        textPool.execute {
            if (g != selGen) return@execute            // parmak çoktan ilerledi: ara noktalar atlanır
            val n = (if (startEnd) t.select(p, pt, s.end) else t.select(p, s.start, pt)) ?: return@execute
            ui.post { if (sel != null && doc?.optInt("p") == p) showSel(n) }
        }
    }

    /** Kitapta okunan sayfa kendiliğinden sayılmaz: "Okudum" ile Ahiret Yolum'a eklenir */
    private fun markRead() {
        val d = doc ?: return
        val p = d.optInt("p") + 1
        val last = d.optInt("cnt", 0)
        val sug = (p - last).takeIf { it in 1..100 } ?: 1
        a.stepper("Okudum", "${d.optString("n")} · s.$p" + (if (last > 0) " · son işaret s.$last" else "") + "\nAhiret Yolum › Kitap'a eklenir", sug, 0, 300, "Kaydet") { n ->
            if (n > 0) {
                runCatching { Yol.addKitap(n) }
                val today = Db.today()
                if (d.optString("day") != today) d.put("day", today).put("today", 0)
                d.put("today", d.optInt("today") + n)
            }
            d.put("cnt", p); persist(d); render()
            if (n > 0) a.toast("Bugün ${d.optInt("today")} sayfa")
        }
    }

    private fun endCrop() { zoom?.cropMode = false; cropBarView?.visibility = View.GONE }

    /** Kesilen bölge kendi kitabının bölümüne gider (mushafta Ayetler); kategori ve not sonradan, alttaki şeritten */
    private fun saveCrop() {
        val bmp = zoom?.cropped() ?: run { a.toast("Önce bir bölge çerçevele"); return }
        val d = doc ?: return
        val page = d.optInt("p"); val u = d.optString("u")
        val id = if (quran) Favs.addImage(a, "ayet", bmp, "Kur'an s.${page + 1}", "", "kuran", page)
            else Favs.addImage(a, Favs.bookKind(u, d.optString("n")).key, bmp, "${d.optString("n")} · s.${page + 1}", "", u, page)
        endCrop(); savedBar(id)
    }

    /** Kesilen bölge Google Lens'e: yazıyı seçme, tercüme. Metin kopyalanıp dönülürse favoriye yazı olarak eklenir. */
    private fun lensCrop() {
        val bmp = zoom?.cropped() ?: run { a.toast("Önce bir bölge çerçevele"); return }
        val d = doc ?: return; val page = d.optInt("p"); val u = d.optString("u"); val n = d.optString("n")
        endCrop()
        Yazi.lens(a, bmp) { t -> a.favText(t, "Okunan yazı · düzeltebilirsin", "Favorilere ekle") { x ->
            savedBar(Favs.addBook(x, if (quran) "kuran" else u, if (quran) "Kur'an" else n, "s.${page + 1}", page))
        } }
    }
    private var pageTv: TextView? = null

    /** Yakınlaştırılmışken ana ekranın yatay kaydırması devre dışı */
    fun zoomed(): Boolean = (zoom?.scaleNow ?: 1f) > 1.02f
    /** Ana ekran kaydırması burada mı tutulsun (yakınlaştırılmış PDF ya da mushaf sayfası) */
    fun selecting(): Boolean = sel != null
    fun holdsTouch(rawX: Float): Boolean = (!quran || entered) && (full || zoomed() || zoom?.busy == true || (textMode && text?.holdsTouch(rawX) == true))

    /** Kur'an sayfasına her girişte önce seçim ekranı: "Devam et" ya da görünüm seçimi */
    private var entered = false
    fun onLeave() { exitFull(); if (quran) entered = false }

    // tam ekran okuma: ortaya dokununca çubuklar gizlenir / gelir
    private var full = false
    private var topBar: View? = null; private var footBar: View? = null; private var mini: View? = null; private var miniTv: TextView? = null
    private fun setFull(on: Boolean) {
        full = on
        if (on) setInk(0)
        topBar?.visibility = if (on) View.GONE else View.VISIBLE; footBar?.visibility = if (on) View.GONE else View.VISIBLE
        mini?.visibility = if (on) View.VISIBLE else View.GONE
        TamEkran.set(a, on); if (on) TamEkran.tip(a, "Sayfayı parmağınla çevir · arama ve çıkış için ortaya dokun")
        zoom?.trimOn = on; paintPaper(); cubukKapat(); zoom?.cevir = if (on) gecis else 0; if (on) komsular()
    }
    /** Tam ekranda zemin kâğıt renginde: sayfanın bittiği yer belli olmaz, duvar kâğıdı araya girmez */
    private var paper = Color.WHITE
    private var trimW = 0f
    private fun paintPaper() {
        val c = if (!full) null else if (night) Color.rgb(255 - Color.red(paper), 255 - Color.green(paper), 255 - Color.blue(paper)) else paper
        readRoot?.setBackgroundColor(c ?: Color.TRANSPARENT)
        TamEkran.paper(a, c)
        val soft = if (c != null && Color.luminance(c) > 0.4f) Color.rgb(110, 110, 110) else Color.rgb(150, 150, 150)
        (mini as? ViewGroup)?.let { g -> for (i in 0 until g.childCount) (g.getChildAt(i) as? TextView)?.setTextColor(soft) }
    }
    private var readRoot: View? = null
    fun exitFull(): Boolean { if (full) { setFull(false); return true }; return text?.exitFull() == true }

    /** Ana ekrana dönülürken açık olan okuma "Devam et" satırına yazılır */
    fun devamYaz() {
        val d = doc
        if (quran && entered && textMode) text?.yer()?.let { (m, p) -> Devam.set("kuran", "${if (m == 2) "Meal" else "Kur'an"} · s. $p") { it.put("m", m).put("p", p) } }
        else if (d != null && (!quran || entered)) Devam.set(if (quran) "kuranpdf" else "pdf", "${d.optString("n")} · s. ${d.optInt("p") + 1}") { it.put("u", d.optString("u")).put("p", d.optInt("p")) }
    }

    private fun titleRow(t: String, bottom: Int) = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, a.dp(bottom))
        addView(a.pageTitle(t), LinearLayout.LayoutParams(0, -2, 1f)); addView(a.yardim("kuran"))
    }

    private fun startScreen() {
        view.removeAllViews()
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(28), a.dp(32), a.dp(28), a.dp(32)) }
        col.addView(titleRow("Kur'an-ı Kerim", 20))
        val pdf = Db.flag("kuranPdf") && quranDoc() != null
        val m = Db.flagInt("qtMode").coerceIn(0, 2)
        val p = Db.flagInt("qtPage").coerceAtLeast(1)
        val sure = if (Quran.ready) runCatching { " · " + Quran.sureOf(Quran.pageStart[(p - 1).coerceIn(0, Quran.pages - 1)]).name }.getOrDefault("") else ""
        val sub = if (pdf) "PDF mushaf · s. ${(quranDoc()?.optInt("p") ?: 0) + 1}" else "${QuranText.MODE_SHORT[m]} · s. $p$sure"
        col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.areaBg("kuran", 18)
            setPadding(a.dp(20), a.dp(18), a.dp(20), a.dp(18))
            addView(a.label("Kaldığın yerden devam et", 20f, Look.areaColor("kuran")))
            addView(a.label(sub, 14f, Look.gray).apply { setPadding(0, a.dp(4), 0, 0) })
            setOnClickListener { a.buzz(); entered = true; show() ; if (textMode) text?.refresh() }
        }, LinearLayout.LayoutParams(-1, -2))
        col.addView(a.label("YA DA", 11f, Look.dim).apply { letterSpacing = 0.15f; setPadding(0, a.dp(24), 0, a.dp(4)) })
        fun opt(t: String, d: String, go: () -> Unit) = col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, a.dp(10), 0, a.dp(10))
            addView(a.label("$t  ›", 18f))
            addView(a.label(d, 13f, Look.gray))
            setOnClickListener { a.buzz(); entered = true; go() }
        })
        QuranText.MODES.forEachIndexed { i, d ->
            opt(QuranText.MODE_SHORT[i], d.substringAfter("· ")) { Db.setFlag("kuranPdf", false); QuranText.openMode = i; show(); text?.refresh() }
        }
        opt("PDF mushaf", if (quranDoc() != null) "kendi yüklediğin mushaf" else "kendi mushaf PDF'ini seç") { Db.setFlag("kuranPdf", true); text = null; show() }
        view.addView(ScrollView(a).apply { isFillViewport = true; addView(col) }, FrameLayout.LayoutParams(-1, -1))
    }
    // ---------------------------------------------------------------- tam ekran çubukları, arama, ayraç
    /** Sayfa geçişi: 1 kayarak, 2 kıvrılarak, 0 düz */
    private var gecis: Int
        get() = if (Db.flagStr("pdfGecis").isEmpty()) 1 else Db.flagInt("pdfGecisN").coerceIn(0, 2)
        set(v) { Db.setFlagStr("pdfGecis", "1"); Db.setFlagInt("pdfGecisN", v); zoom?.cevir = if (full) v else 0 }
    private var cubuk: PdfCubuk? = null
    private var geriP = -1                       // kaydırıcı, arama ya da ayraçla gidilmeden önceki sayfa
    private fun cubukKapat() { cubuk?.let { k -> for (v in listOf(k.ust, k.alt)) (v.parent as? ViewGroup)?.removeView(v) }; cubuk = null }
    private fun cubukAc() {
        val d = doc ?: return; val f = cropBarView?.parent as? FrameLayout ?: return; cubukKapat(); clearSel(); dropBar()
        val k = PdfCubuk(a, d.optString("n"), d.optInt("c").coerceAtLeast(1), quran); cubuk = k
        k.cik = { setFull(false) }; k.ara = { araAc() }; k.gece = { night = !night; render() }; k.kalem = { cubukKapat(); setInk(1) }; k.menu = { menu() }
        k.git = { git(it) }; k.sor = { goTo() }; k.don = { val g = geriP; if (g >= 0) git(g) }; k.ayrac = { ayracKoy() }
        f.addView(k.ust, FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); f.addView(k.alt, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); cubukYaz()
        for (v in listOf(k.ust, k.alt)) { v.alpha = 0f; v.animate().alpha(1f).setDuration(160).start() }
    }
    private fun cubukYaz() { val d = doc ?: return; cubuk?.goster(d.optInt("p"), geriP, d.optInt("p") in ayraclar(d)) }
    private fun ayraclar(d: JSONObject): List<Int> = d.optJSONArray("ay")?.let { x -> (0 until x.length()).map { x.optInt(it) } } ?: emptyList()
    private fun ayracKoy() { val d = doc ?: return; val p = d.optInt("p"); val l = ayraclar(d); d.put("ay", JSONArray(if (p in l) l - p else (l + p).sorted())); persist(d); cubukYaz() }
    private fun ayracListe() { val d = doc ?: return; val l = ayraclar(d)
        if (l.isEmpty()) a.choose("Ayraçlar", listOf("Bu sayfaya ayraç koy")) { ayracKoy(); a.toast("Ayraç kondu") }
        else a.choose("Ayraçlar", l.map { "Sayfa ${it + 1}" } + (if (d.optInt("p") in l) "Bu sayfadakini kaldır" else "Bu sayfaya ayraç koy")) { i -> if (i < l.size) git(l[i]) else ayracKoy() } }
    /** Uzak bir sayfaya gider; geldiği yer çubukta "↩" olarak durur */
    private fun git(p: Int) { val d = doc ?: return; val n = p.coerceIn(0, (d.optInt("c") - 1).coerceAtLeast(0)); if (n == d.optInt("p")) { cubukYaz(); return }
        geriP = d.optInt("p"); d.put("p", n); if (n > d.optInt("max", -1)) d.put("max", n); persist(d); render() }

    private var araGen = 0; private var araSoz = ""; private var araL: List<PdfAra.Sonuc> = emptyList(); private var araI = -1; private var araBar: View? = null
    private fun araAc() {
        val d = doc ?: return; val t = pdfText
        if (t == null) { Pencere(a).setTitle("Bu telefonda PDF içinde aranamıyor").setMessage("Arama Android'in kendi PDF altyapısını kullanır: Android 12 ve üstü, güncel sistem bileşenleri gerekir (Ayarlar › Google Play sistem güncellemesi).").setPositiveButton("Tamam", null).show(); return }
        val dlg = android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar); val sonuc = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; val durum = a.label("", 13f, Look.gray).apply { setPadding(0, a.dp(8), 0, a.dp(4)) }
        val et = a.styleField(android.widget.EditText(a)).apply { hint = "Kitapta ara"; setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH; setText(araSoz); setSelection(text.length) }
        val c = d.optInt("c"); val bulunan = ArrayList<PdfAra.Sonuc>()
        fun satir(s: PdfAra.Sonuc) { val i = bulunan.size; bulunan += s; if (i < 200) sonuc.addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, a.dp(10), 0, a.dp(10))
            addView(a.label("Sayfa ${s.sayfa + 1}", 13f, Look.accent)); addView(a.label("", 15f).apply { text = android.text.SpannableStringBuilder(s.once + s.soz + s.sonra).apply { setSpan(android.text.style.StyleSpan(Typeface.BOLD), s.once.length, s.once.length + s.soz.length, 0); setSpan(android.text.style.ForegroundColorSpan(Look.amber), s.once.length, s.once.length + s.soz.length, 0) }; setLineSpacing(0f, 1.2f) })
            setOnClickListener { a.buzz(); araL = bulunan.toList(); dlg.dismiss(); cubukKapat(); araGit(i) } }) }
        fun basla() { val q = et.text.toString().trim(); if (PdfAra.sade(q).length < 2) { durum.text = "En az iki harf yaz"; return }
            araSoz = q; val g = ++araGen; bulunan.clear(); sonuc.removeAllViews(); durum.text = "Aranıyor…"
            (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0)
            var yazi = 0
            fun sayfa(p: Int) { if (g != araGen) return; textPool.execute { if (g != araGen) return@execute; val m = t.metin(p); if (m.length > 20) yazi++; val l = PdfAra.bul(m, q, p)
                ui.post { if (g != araGen) return@post; l.forEach(::satir); val son = p + 1 >= c || bulunan.size >= 200
                    durum.text = if (!son) "Sayfa ${p + 1} / $c · ${bulunan.size} sonuç" else if (yazi == 0) "Bu PDF taranmış resimlerden oluşuyor; içinde yazı aranamaz." else if (bulunan.isEmpty()) "Bulunamadı" else if (bulunan.size >= 200) "İlk 200 sonuç" else "${bulunan.size} sonuç"
                    if (!son) sayfa(p + 1) } } }
            sayfa(0) }
        et.setOnEditorActionListener { _, _, _ -> basla(); true }
        dlg.setContentView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (Look.light) Color.WHITE else Color.rgb(14, 15, 18)); setPadding(a.dp(20), a.dp(30), a.dp(20), 0)
            addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(a.label("‹", 24f).apply { contentDescription = "Kapat"; gravity = Gravity.CENTER; minWidth = a.dp(40); minHeight = a.dp(48); setOnClickListener { dlg.dismiss() } }); addView(et, LinearLayout.LayoutParams(0, -2, 1f)); addView(a.label("Ara", 16f, Look.accent).apply { gravity = Gravity.CENTER; minWidth = a.dp(56); minHeight = a.dp(48); setOnClickListener { a.buzz(); basla() } }) })
            addView(durum); addView(ScrollView(a).apply { addView(sonuc) }, LinearLayout.LayoutParams(-1, 0, 1f)) })
        dlg.setOnDismissListener { araGen++; if (full) TamEkran.set(a, true) }
        dlg.window?.setSoftInputMode(if (araSoz.isEmpty()) android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE else android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        dlg.show(); et.requestFocus(); if (araSoz.isNotEmpty()) basla()
    }
    private fun araGit(i: Int) { val s = araL.getOrNull(i) ?: return; val d = doc ?: return; araI = i; if (s.sayfa != d.optInt("p")) git(s.sayfa) else vurgula()
        araBar?.let { (it.parent as? ViewGroup)?.removeView(it) }; val f = cropBarView?.parent as? FrameLayout ?: return; dropBar(); val bar = bottomBar()
        bar.addView(a.label("“$araSoz” · ${i + 1} / ${araL.size}", 14f, Color.WHITE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        barBtn(bar, "‹", if (i > 0) Color.WHITE else Color.DKGRAY) { araGit(i - 1) }; barBtn(bar, "›", if (i < araL.size - 1) Color.WHITE else Color.DKGRAY) { araGit(i + 1) }; barBtn(bar, "Liste") { araKapat(); araAc() }; barBtn(bar, "✕", Color.LTGRAY) { araKapat() }
        araBar = bar; f.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)) }
    private fun araKapat() { araBar?.let { (it.parent as? ViewGroup)?.removeView(it) }; araBar = null; araI = -1; zoom?.vurgu = emptyList() }
    private fun vurgula() { val s = araL.getOrNull(araI); val p = doc?.optInt("p") ?: return; val t = pdfText; zoom?.vurgu = emptyList(); if (s == null || s.sayfa != p || t == null) return
        textPool.execute { val l = t.kutular(p, s.soz); ui.post { if (doc?.optInt("p") == p && araI >= 0) { val f = 1f / k(); zoom?.vurgu = l.map { android.graphics.RectF(it.left * f, it.top * f, it.right * f, it.bottom * f) } } } } }

    private var night: Boolean
        get() = Db.flag("readerNight", !Look.light)
        set(v) = Db.setFlag("readerNight", v)

    init { show() }

    // ================================================================ veri

    private fun books(): JSONArray = runCatching { JSONArray(Db.flagStr(KEY_B).ifEmpty { "[]" }) }.getOrDefault(JSONArray())
    private fun saveBooks(a2: JSONArray) = Db.setFlagStr(KEY_B, a2.toString())
    private fun quranDoc(): JSONObject? = runCatching { JSONObject(Db.flagStr(KEY_Q)) }.getOrNull()

    private fun persist(d: JSONObject) {
        if (quran) { Db.setFlagStr(KEY_Q, d.toString()); return }
        val arr = books()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("u") == d.optString("u")) { arr.put(i, d); saveBooks(arr); return }
        arr.put(d); saveBooks(arr)
    }

    /** Seçilen meal PDF'i */
    fun onMealPicked(uri: Uri) {
        runCatching { a.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        Db.setFlagStr(KEY_M, JSONObject().put("u", uri.toString()).put("off", 0).toString())
        a.toast("Meal bağlandı: sayfaya uzun bas › Türkçesi")
    }

    /** Seçilen PDF (MainActivity.onActivityResult'tan) */
    fun onPicked(uri: Uri) {
        runCatching { a.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val raw = runCatching {
            a.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: ""
        // EPUB: uygulamanın içine kopyalanır (dosya yerinden oynasa da açılsın), kendi okuyucusunda açılır
        if (!quran && (raw.endsWith(".epub", true) || a.contentResolver.getType(uri) == "application/epub+zip")) {
            val f = java.io.File(java.io.File(a.filesDir, "kitaplar").apply { mkdirs() }, "${System.currentTimeMillis()}.epub")
            val ok = runCatching { a.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } } }.isSuccess
            val title = if (ok) Epub.open(f)?.title else null
            if (!ok || title == null) { f.delete(); a.toast("EPUB açılamadı (kilitli/DRM'li kitaplar açılmaz)"); return }
            val d = JSONObject().put("u", f.absolutePath).put("t", "epub").put("n", title.ifBlank { raw.removeSuffix(".epub") }).put("ch", 0).put("fr", 0.0)
            persist(d); show()
            a.startActivity(Intent(a, EpubActivity::class.java).putExtra(EpubActivity.EXTRA_FILE, f.absolutePath))
            return
        }
        val name = raw.ifEmpty { "Belge" }.removeSuffix(".pdf").removeSuffix(".PDF")
        val d = JSONObject().put("u", uri.toString()).put("n", if (quran) "Kur'an-ı Kerim" else name).put("p", 0).put("max", 0)
        persist(d)
        open(d)
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .apply { if (quran) setType("application/pdf") else { setType("*/*"); putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "application/epub+zip")) } }
        @Suppress("DEPRECATION")
        try { a.startActivityForResult(i, if (quran) PICK_QURAN else PICK_BOOK) } catch (_: Exception) { a.toast("Dosya seçici açılamadı") }
    }

    // ================================================================ ekranlar

    fun refresh() {
        if (quran && !entered) {
            // dışarıdan belirli bir yere gidiliyorsa (ezber, Ahiret Yolu) seçim ekranı atlanır
            if (jumpTo >= 0 || QuranText.jumpTo >= 0 || QuranText.openMode >= 0) entered = true
            else { if (!Quran.ready) Thread { Quran.load(a); ui.post { if (!entered) startScreen() } }.start(); startScreen(); return }
        }
        // eski (PDF sayfası) ezberden geliyorsa PDF görünümüne geç
        if (textMode && jumpTo >= 0 && quranDoc() != null) { Db.setFlag("kuranPdf", true); text = null; show() }
        if (textMode) { if (text == null || text?.view?.parent == null) showText(); text?.refresh(); return }
        if (!quran) openBook?.let { (u, p) ->
            openBook = null
            val arr = books()
            (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.optString("u") == u }?.let { it.put("p", p); open(it); return }
        }
        if (quran && jumpTo >= 0) {
            val q = doc ?: quranDoc()
            if (q != null) { q.put("p", jumpTo); persist(q); jumpTo = -1; if (doc == null) open(q) else render(); return }
            jumpTo = -1
        }
        if (doc == null) show()
    }

    /** Ekran döndü: yeni genişliğe göre yeniden çiz */
    fun onRotate() { if (doc != null) { cizili.clear(); render() } }

    private val textMode get() = quran && !Db.flag("kuranPdf")

    private fun showText() {
        close(); doc = null
        view.removeAllViews()
        val t = text ?: QuranText(a) { Db.setFlag("kuranPdf", true); text = null; show() }.also { text = it }
        (t.view.parent as? android.view.ViewGroup)?.removeView(t.view)
        view.addView(t.view, FrameLayout.LayoutParams(-1, -1))
    }

    private fun show() {
        if (full) setFull(false)
        if (textMode) { showText(); return }
        close()
        view.removeAllViews()
        if (quran) {
            val q = quranDoc()
            if (q != null) { open(q); return }
            empty("Kur'an-ı Kerim", "Elindeki mushaf PDF'ini bir kez seç: kaldığın sayfa, günlük okuman ve hatmin takip edilir; okuduğun her sayfa Ahiret Yolum'a sayılır.\n\nMushaf PDF'in yoksa Diyanet'in Kur'an-ı Kerim sitesinden indirebilirsin.", "Mushaf PDF'ini seç")
            view.getChildAt(0)?.let { col -> (col as? LinearLayout)?.addView(a.label("Metin görünümüne dön  ›", 16f, Look.gray).apply { setPadding(0, a.dp(6), 0, a.dp(10)); setOnClickListener { Db.setFlag("kuranPdf", false); show() } }) }
        } else library()
    }

    private fun empty(title: String, body: String, btn: String) {
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(28), a.dp(40), a.dp(28), a.dp(40)) }
        col.addView(a.label(title, 30f).apply { typeface = Typeface.create(Look.font, Typeface.BOLD) })
        col.addView(a.label(body, 15f, Look.gray).apply { setLineSpacing(0f, 1.3f); setPadding(0, a.dp(12), 0, a.dp(24)) })
        col.addView(a.label("$btn  ›", 18f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { a.buzz(); pick() } })
        view.addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    private fun library() {
        val list = books()
        if (list.length() == 0) {
            empty("Okuma", "Kitaplarını PDF ya da EPUB olarak ekle. Telefonu elinde boş boş çevirmek istediğinde Reels yerine buraya geç: kaldığın yerden devam edersin, okuduğun sayfalar Ahiret Yolum'a sayılır. PDF'in üstüne kalemle not alabilirsin; EPUB'da yazı büyür, küçülür. Beğendiğin yere uzun basıp favorilere ekle: her kitabın kendi bölümü açılır.", "Kitap ekle")
            return
        }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(24), a.dp(36), a.dp(24), a.dp(24)) }
        col.addView(titleRow("Okuma", 12))
        for (i in 0 until list.length()) {
            val d = list.getJSONObject(i)
            val c = d.optInt("c"); val p = d.optInt("p")
            val epub = d.optString("t") == "epub"
            col.addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14)); background = a.cardBg(14)
                addView(a.label(d.optString("n"), 18f).apply { maxLines = 2 })
                addView(a.label(if (epub) (if (d.optInt("chs") > 0) "EPUB · bölüm ${d.optInt("ch") + 1} / ${d.optInt("chs")}" else "EPUB · başlanmadı")
                    else if (c > 0) "Sayfa ${p + 1} / $c · %${(p + 1) * 100 / c}" else "Başlanmadı", 13f, Look.gray))
                setOnClickListener { a.buzz(); if (epub) a.startActivity(Intent(a, EpubActivity::class.java).putExtra(EpubActivity.EXTRA_FILE, d.optString("u"))) else open(d) }
                setOnLongClickListener {
                    a.choose(d.optString("n"), listOf("Listeden kaldır")) {
                        val arr = books(); val out = JSONArray()
                        for (j in 0 until arr.length()) if (j != i) out.put(arr.get(j))
                        saveBooks(out)
                        if (epub) runCatching { java.io.File(d.optString("u")).delete() }
                        show()
                    }
                    true
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(10) })
        }
        col.addView(a.label("+ Kitap ekle (PDF, EPUB)", 17f, Look.accent).apply { setPadding(0, a.dp(20), 0, a.dp(10)); setOnClickListener { a.buzz(); pick() } })
        col.addView(a.label("Favoriler  ›", 17f, Look.gray).apply { setPadding(0, a.dp(6), 0, a.dp(10)); setOnClickListener { a.buzz(); a.startActivity(Intent(a, FavActivity::class.java)) } })
        view.addView(ScrollView(a).apply { isVerticalScrollBarEnabled = false; addView(col) }, FrameLayout.LayoutParams(-1, -1))
    }

    // ================================================================ okuyucu

    private fun open(d: JSONObject) {
        close()
        val uri = Uri.parse(d.optString("u"))
        val r = runCatching {
            pfd = a.contentResolver.openFileDescriptor(uri, "r")
            PdfRenderer(pfd!!)
        }.getOrNull()
        if (r == null) {
            a.toast("PDF açılamadı; dosya taşınmış ya da silinmiş olabilir")
            if (quran) Db.setFlagStr(KEY_Q, "") else {
                val arr = books(); val out = JSONArray()
                for (j in 0 until arr.length()) if (arr.getJSONObject(j).optString("u") != d.optString("u")) out.put(arr.get(j))
                saveBooks(out)
            }
            doc = null; show(); return
        }
        renderer = r
        // mushaf PDF'lerinde Arapça metin çoğunlukla bozuk çıkar: yazı seçme yalnız kitaplarda
        pdfText = if (quran) null else PdfYazi.open(a, uri)
        d.put("c", r.pageCount).put("at", System.currentTimeMillis())
        doc = d
        persist(d)
        view.removeAllViews()

        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        readRoot = root; trimW = 0f; paper = Color.WHITE
        // üst şerit
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(30), a.dp(10), a.dp(4)) }
        if (!quran) bar.addView(a.label("‹ Kitaplar", 15f, Look.gray).apply { setPadding(0, a.dp(8), a.dp(12), a.dp(8)); setOnClickListener { doc = null; show() } })
        bar.addView(a.label(d.optString("n"), 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(a.label("⛶", 18f, Look.gray).apply { contentDescription = "Tam ekran"
            setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6)); setOnClickListener { a.buzz(); setFull(true) } })
        bar.addView(a.label("☾", 18f, if (night) Look.accent else Look.gray).apply {
            setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6)); setOnClickListener { night = !night; render() }
        })
        bar.addView(a.label("✎", 19f, Look.gray).apply {
            setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(6))
            setOnClickListener { a.buzz(); setInk(if ((zoom?.inkMode ?: 0) == 0) 1 else 0) }
        })
        bar.addView(a.label("⋯", 20f, Look.gray).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        // sayfa: iki parmakla yakınlaştır, sürükleyerek gez; kenara dokun: sayfa çevir; uzun bas: ezber / meal
        val zv = ZoomView(a)
        zoom = zv
        // mushafta sayfalar sağdan sola ilerler: sola dokun = sonraki
        val leftDir = if (quran) 1 else -1
        zv.onTapX = { fx -> if (cubuk != null) cubukKapat() else if (fx < 1f / 3) turn(leftDir) else if (fx > 2f / 3) turn(-leftDir) else { a.buzz(); if (full) cubukAc() else setFull(true) } }
        // tam ekranda ana ekranın sayfaları kaymaz: sayfa parmağı izler; geçiş "düz" ise savurmak çevirir
        zv.onFlingX = { dir -> if (full) turn(if (quran) dir else -dir) }
        zv.ilerYon = if (quran) 1 else -1; zv.onCevrildi = { yon -> turnNow(yon) }; geriP = -1; araBar = null; araI = -1; cubuk = null
        zv.onLongAt = { x, y -> longAt(x, y) }
        zv.onSelDrag = { st, x, y -> dragSel(st, x, y) }
        zv.onSelClear = { clearSel() }
        zv.onFocus = { Yazi.lensBack(a) }
        sel = null; selBar = null; undoView = null
        val frame = FrameLayout(a)
        frame.addView(zv, FrameLayout.LayoutParams(-1, -1))
        // kesme modu şeridi
        val cropBar = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE
            setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12)); setBackgroundColor(Color.argb(230, 20, 20, 22))
            addView(a.label("İptal", 15f, Color.LTGRAY).apply { setPadding(0, a.dp(6), a.dp(12), a.dp(6)); setOnClickListener { endCrop() } })
            addView(a.label("Bölgeyi çerçevele", 13f, Color.LTGRAY).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(a.label("Google Lens", 15f, Color.WHITE).apply { setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6)); setOnClickListener { a.buzz(); lensCrop() } })
            addView(a.label("★ Kaydet", 15f, Look.accent).apply { setPadding(a.dp(12), a.dp(6), 0, a.dp(6)); setOnClickListener { saveCrop() } })
        }
        cropBarView = cropBar
        frame.addView(cropBar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        zv.onInk = { saveInk() }

        // kalemle not şeridi (✎ ile açılır)
        val ib = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE; setPadding(a.dp(10), a.dp(6), a.dp(10), a.dp(2)) }
        inkBar = ib
        fun tool(t: String, m: Int) = a.label(t, 14f).apply {
            setPadding(a.dp(10), a.dp(7), a.dp(10), a.dp(7)); tag = m
            setOnClickListener { a.buzz(); setInk(m) }
        }.also { inkTools += it; ib.addView(it) }
        tool("Kalem", 1); tool("Fosforlu", 2); tool("Silgi", 3)
        for (ci in intArrayOf(0, 2, 1, 3, 4)) ib.addView(View(a).apply {
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Boards.penColor(ci, true)); setStroke(a.dp(1), Look.cardStroke) }
            setOnClickListener { a.buzz(); zv.inkColor = ci; Db.setFlagInt("readInkColor", ci + 1); if (zv.inkMode == 3 || zv.inkMode == 0) setInk(1) else paintInk() }
        }, LinearLayout.LayoutParams(a.dp(24), a.dp(24)).apply { marginStart = a.dp(6) })
        ib.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        ib.addView(a.label("↶", 20f).apply { setPadding(a.dp(10), a.dp(4), a.dp(6), a.dp(4)); setOnClickListener { if (zv.undoInk()) a.buzz() } })
        ib.addView(a.label("Bitti", 15f, Look.accent).apply { setPadding(a.dp(10), a.dp(6), a.dp(4), a.dp(6)); setOnClickListener { setInk(0) } })
        zv.inkColor = (Db.flagInt("readInkColor") - 1).coerceAtLeast(0)
        root.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(ib) })

        // alt şerit
        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(10)) }
        val prev = a.label(if (quran) "sonraki ›" else "‹ önceki", 15f, Look.gray)
        val next = a.label(if (quran) "‹ sonraki" else "sonraki ›", 15f, Look.accent)
        // Kur'an'da "sonraki" solda (sağdan sola), kitapta sağda
        if (quran) { foot.addView(next.apply { setOnClickListener { turn(1) } }); foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)) }
        else { foot.addView(prev.apply { setOnClickListener { turn(-1) } }); foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)) }
        pageTv = a.label("", 14f, Look.gray).apply { gravity = Gravity.CENTER; setOnClickListener { goTo() } }
        foot.addView(pageTv)
        foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        if (quran) foot.addView(a.label("önceki ›", 15f, Look.gray).apply { setOnClickListener { turn(-1) } })
        else foot.addView(next.apply { setOnClickListener { turn(1) } })
        root.addView(foot)
        val (mr, mt) = TamEkran.mini(a); mini = mr; miniTv = mt; topBar = bar; footBar = foot
        root.addView(mr, LinearLayout.LayoutParams(-1, -2))
        if (full) setFull(true)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
        render()
    }

    private fun turn(dir: Int) { if (zoom?.cevirYap(dir) != true) turnNow(dir) }
    private fun turnNow(dir: Int) {
        val d = doc ?: return
        val c = d.optInt("c"); val p = d.optInt("p")
        val np = (p + dir).coerceIn(0, (c - 1).coerceAtLeast(0))
        if (np == p) return
        a.buzz()
        d.put("p", np)
        // sayfa çevirmek okunmuş saymaz (atlanan sayfalar olur); kitapta "Okudum" ile sayılır
        if (np > d.optInt("max", -1)) d.put("max", np)
        persist(d)
        render()
    }

    private fun goTo() {
        val d = doc ?: return
        a.ask("Sayfa (1–${d.optInt("c")})", (d.optInt("p") + 1).toString()) { t ->
            val n = t.trim().toIntOrNull() ?: return@ask
            git(n - 1)
        }
    }

    private fun menu() {
        val d = doc ?: return
        val gec = "Sayfa geçişi: " + listOf("düz", "kayarak", "kıvrılarak")[gecis]
        val opts = mutableListOf("Sayfaya git", "Ayraçlar", gec)
        if (!quran) opts.add(0, "Kitapta ara")
        if (quran) { opts += "Bu sayfayı ezbere ekle"; opts += if (Db.flagStr(KEY_M).isEmpty()) "Meal PDF'i bağla" else "Türkçesi (meal)"; opts += "Meal sayfa farkı"; opts += "Başka mushaf PDF'i seç"; opts += "Metin görünümü (mealli)" }
        else { opts.add(0, "Okudum (Ahiret Yolum'a say)"); opts += "Bölge kes: favori ya da Google Lens"; opts += "Favoriler"; opts += "Kitaplara dön" }
        a.choose(d.optString("n"), opts) { w ->
            when (opts[w]) {
                "Sayfaya git" -> goTo()
                "Kitapta ara" -> araAc()
                "Ayraçlar" -> ayracListe()
                gec -> a.choose("Sayfa geçişi (tam ekranda)", listOf("Kayarak", "Kıvrılarak (kitap yaprağı gibi)", "Düz")) { i -> gecis = listOf(1, 2, 0)[i]; if (full) komsular() }
                "Okudum (Ahiret Yolum'a say)" -> markRead()
                "Başka mushaf PDF'i seç" -> pick()
                "Metin görünümü (mealli)" -> { Db.setFlag("kuranPdf", false); show() }
                "Bölge kes: favori ya da Google Lens" -> startCrop()
                "Favoriler" -> a.startActivity(Intent(a, FavActivity::class.java))
                "Kitaplara dön" -> { doc = null; show() }
                "Bu sayfayı ezbere ekle" -> addEzber()
                "Meal PDF'i bağla" -> pickMeal()
                "Türkçesi (meal)" -> showMeal()
                "Meal sayfa farkı" -> mealOffset()
            }
        }
    }

    /** Sayfaya uzun basınca */
    private fun pageMenu() {
        if (!quran) {
            a.choose("Sayfa ${(doc?.optInt("p") ?: 0) + 1}", listOf("Okudum (Ahiret Yolum'a say)", "Bölge kes: favori ya da Google Lens", "Favoriler", "Diğer…")) { w ->
                when (w) { 0 -> markRead(); 1 -> startCrop(); 2 -> a.startActivity(Intent(a, FavActivity::class.java)); else -> menu() }
            }
            return
        }
        val hasMeal = Db.flagStr(KEY_M).isNotEmpty()
        val opts = listOf("Bölge kes: favori ya da Google Lens", if (hasMeal) "Türkçesi (meal)" else "Türkçesi: meal PDF'i bağla", "Bu sayfayı ezbere ekle", "Favoriler", "Diğer…")
        a.choose("Sayfa ${(doc?.optInt("p") ?: 0) + 1}", opts) { w ->
            when (w) { 0 -> startCrop(); 1 -> if (hasMeal) showMeal() else pickMeal(); 2 -> addEzber(); 3 -> a.startActivity(Intent(a, FavActivity::class.java)); else -> menu() }
        }
    }

    private fun pickMeal() {
        a.toast("Mealli Kur'an PDF'ini seç (sayfa düzeni mushafınla aynı olan en iyisi)")
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")
        @Suppress("DEPRECATION")
        try { a.startActivityForResult(i, PICK_MEAL) } catch (_: Exception) { a.toast("Dosya seçici açılamadı") }
    }

    private fun mealOffset() {
        val m = runCatching { JSONObject(Db.flagStr(KEY_M)) }.getOrNull() ?: run { pickMeal(); return }
        a.ask("Meal PDF'inde aynı sayfa kaç sayfa ileride? (geride ise eksi)", m.optInt("off").toString()) { t ->
            m.put("off", t.trim().toIntOrNull() ?: 0); Db.setFlagStr(KEY_M, m.toString())
        }
    }

    /** Mushaf sayfasının meal karşılığı, tam ekran pencerede */
    private fun showMeal() {
        val m = runCatching { JSONObject(Db.flagStr(KEY_M)) }.getOrNull() ?: run { pickMeal(); return }
        val p = (doc?.optInt("p") ?: 0) + m.optInt("off")
        val f = runCatching { a.contentResolver.openFileDescriptor(Uri.parse(m.optString("u")), "r") }.getOrNull()
        if (f == null) { a.toast("Meal PDF'i açılamadı; yeniden bağla"); Db.setFlagStr(KEY_M, ""); return }
        val r = runCatching { PdfRenderer(f) }.getOrNull() ?: run { f.close(); a.toast("Meal PDF'i açılamadı"); return }
        val pg = p.coerceIn(0, r.pageCount - 1)
        val zv = ZoomView(a)
        val d = android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (Look.light) Color.WHITE else Color.BLACK) }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(8)) }
        bar.addView(a.label("Meal · sayfa ${pg + 1}", 15f, Look.gray), LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(a.label("Kapat", 16f, Look.accent).apply { setOnClickListener { d.dismiss() } })
        col.addView(bar)
        col.addView(zv, LinearLayout.LayoutParams(-1, 0, 1f))
        d.setContentView(col)
        d.setOnDismissListener { runCatching { r.close() }; runCatching { f.close() } }
        d.show()
        val w = (a.resources.displayMetrics.widthPixels * 1.6f).toInt().coerceAtMost(2600)
        Thread {
            val bmp = runCatching { synchronized(r) { r.openPage(pg).use { page ->
                Bitmap.createBitmap(w, (w.toFloat() * page.height / page.width).toInt(), Bitmap.Config.ARGB_8888).also { b ->
                    b.eraseColor(Color.WHITE); page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } } }.getOrNull()
            ui.post { zv.setBitmap(bmp) }
        }.start()
    }

    /** Bu sayfayı Ahiret Yolum'daki ezber listesine ekler; oradan dokununca bu sayfa açılır */
    private fun addEzber() {
        val p = (doc?.optInt("p") ?: 0) + 1
        a.ask("Ne ezberliyorsun? (ör. Bakara 255 / Âyetü'l-Kürsî)", "") { n ->
            val l = Yol.ezberler()
            l += Yol.Ezber(System.currentTimeMillis(), (if (n.isBlank()) "" else "$n · ") + "Kur'an s.$p", false, 0, "")
            Yol.saveEzber(l)
            a.toast("Ezbere eklendi · Ahiret Yolum › Ezber")
        }
    }

    private var renderGen = 0
    private fun sayfaCiz(r: PdfRenderer, p: Int): Cizili? = runCatching {
        // yakınlaştırınca net görünsün diye ekran genişliğinin 1,6 katı
        val w = (a.resources.displayMetrics.widthPixels * 1.6f).toInt().coerceAtMost(2600); var pw = 1f
        val b = synchronized(r) { r.openPage(p).use { pg -> pw = pg.width.toFloat()
            Bitmap.createBitmap(w, (w.toFloat() * pg.height / pg.width).toInt(), Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE); pg.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } } }
        val k = runCatching { metinKutusu(b) }.getOrNull(); Cizili(b, k?.first, k?.second ?: Color.WHITE, pw)
    }.getOrNull()
    /** Yazı boyu sayfadan sayfaya oynamasın: kitapta görülen en geniş satır ölçü alınır */
    private fun kirp(y: Cizili): android.graphics.RectF? = y.kutu?.let { k -> trimW = maxOf(trimW, k.width()); val add = (trimW - k.width()) / 2
        android.graphics.RectF(k).apply { inset(-add, 0f); if (left < 0f) offset(-left, 0f); if (right > y.b.width) offset(y.b.width - right, 0f) } }

    private fun render() {
        clearSel()
        val d = doc ?: return
        val r = renderer ?: return
        val p = d.optInt("p").coerceIn(0, (r.pageCount - 1).coerceAtLeast(0))
        val c = r.pageCount
        val todayN = if (d.optString("day") == Db.today()) d.optInt("today") else 0
        pageTv?.text = if (quran) "${p + 1} / $c · cüz ${p / 20 + 1} · bugün $todayN" else "${p + 1} / $c" + if (todayN > 0) " · bugün $todayN" else ""
        miniTv?.text = "${p + 1} / $c"
        cubukYaz()
        val gen = ++renderGen
        cizili.keys.retainAll { it in p - 1..p + 1 }
        cizili[p]?.let { goster(p, it); return }
        zoom?.sonrakiY = null; zoom?.oncekiY = null
        Thread {
            val y = sayfaCiz(r, p)
            ui.post { if (gen != renderGen) return@post; if (y != null) cizili[p] = y; goster(p, y) }
        }.start()
    }
    private fun goster(p: Int, y: Cizili?) {
        // gece: renkleri ters çevir (siyah zemin, açık yazı)
        zoom?.filter = if (night) ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))) else null
        y?.let { paper = it.kagit; pageW = it.w }
        zoom?.trimOn = full; zoom?.kagit = paper; zoom?.setBitmap(y?.b, y?.let { kirp(it) }); paintPaper()
        zoom?.ink = loadInk(p); komsular(); if (araI >= 0) vurgula()
    }
    /** Tam ekranda önceki ve sonraki sayfa önceden çizilir: parmakla çekince altından hazır çıkar */
    private fun komsular() {
        val z = zoom ?: return; val r = renderer ?: return; val p = doc?.optInt("p") ?: return; val c = r.pageCount
        z.varSonraki = p < c - 1; z.varOnceki = p > 0
        fun yaprak(n: Int) = cizili[n]?.let { ZoomView.Yaprak(it.b, kirp(it), it.kagit, loadInk(n)) }
        z.sonrakiY = yaprak(p + 1); z.oncekiY = yaprak(p - 1)
        if (!full || gecis == 0) { if (!full) cizili.keys.retainAll { it == p }; return }
        val eksik = listOf(p + 1, p - 1).filter { it in 0 until c && it !in cizili }; if (eksik.isEmpty()) return
        val gen = renderGen
        Thread { for (n in eksik) { if (gen != renderGen) return@Thread; val y = sayfaCiz(r, n) ?: continue
            ui.post { if (gen == renderGen && full) { cizili[n] = y; if (n > p) zoom?.sonrakiY = yaprak(n) else zoom?.oncekiY = yaprak(n) } } } }.start()
    }

    // ---------------------------------------------------------------- kalemle not

    private var inkBar: View? = null
    private val inkTools = ArrayList<android.widget.TextView>()
    private val inkSp by lazy { a.getSharedPreferences("okuma_ink", 0) }
    private fun inkKey(p: Int) = "${doc?.optString("u")?.hashCode()}_$p"
    private fun loadInk(p: Int): MutableList<Stroke> = runCatching { Board.strokesFrom(JSONArray(inkSp.getString(inkKey(p), "[]"))).toMutableList() }.getOrDefault(mutableListOf())
    private fun saveInk() {
        val p = doc?.optInt("p") ?: return
        val l = zoom?.ink ?: return
        inkSp.edit().apply { if (l.isEmpty()) remove(inkKey(p)) else putString(inkKey(p), Board.strokesJson(l, 100000.0).toString()) }.apply()
    }

    /** 0: kapalı (sayfa çevrilir), 1 kalem, 2 fosforlu, 3 silgi */
    private fun setInk(m: Int) {
        if (m > 0) clearSel()
        zoom?.inkMode = m
        inkBar?.visibility = if (m > 0) View.VISIBLE else View.GONE
        if (m > 0 && Db.flagInt("readInkTip") < 2) { Db.setFlagInt("readInkTip", Db.flagInt("readInkTip") + 1); a.toast("Tek parmak yazar, iki parmak yakınlaştırır · Bitti: sayfa çevirmeye dön") }
        paintInk()
    }

    private fun paintInk() {
        val m = zoom?.inkMode ?: 0
        val pc = Boards.penColor(zoom?.inkColor ?: 0, true)
        for (t in inkTools) {
            val on = t.tag == m
            t.setTextColor(if (on) Look.bg else Look.fg)
            t.background = if (on) android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(14).toFloat(); setColor(if (t.tag == 3) Look.fg else pc) } else null
        }
    }

    private fun close() {
        renderGen++; cizili.clear(); araGen++
        runCatching { renderer?.close() }; renderer = null
        runCatching { pfd?.close() }; pfd = null
        pdfText?.let { t -> textPool.execute { t.close() } }; pdfText = null
        zoom = null
    }
}


/** Sayfa görüntüsü: genişliğe sığar, dikey gezilir; iki parmakla 1–5x yakınlaşır; çift dokun: 2,5x / geri. */
class ZoomView(ctx: android.content.Context) : View(ctx) {
    private var bmp: Bitmap? = null
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    var filter: android.graphics.ColorFilter? = null
        set(v) { field = v; paint.colorFilter = v; invalidate() }
    private var scale = 1f          // genişliğe sığdırmaya göre ek çarpan
    private var tx = 0f; private var ty = 0f
    val scaleNow get() = scale
    var onTapX: ((Float) -> Unit)? = null
    var onLong: (() -> Unit)? = null
    val imageW get() = bmp?.width ?: 1
    /** Dokunuş bu sayfada kalmalı (yazarken, keserken, yazı seçiliyken sola-sağa kayınca ana ekran sayfası değişmesin) */
    val busy get() = cropMode || inkMode > 0 || selR.isNotEmpty()
    var onFocus: (() -> Unit)? = null
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) post { onFocus?.invoke() } }

    // ---- yazı seçimi: satır kutuları (görüntü koordinatı) ve iki uç tutamacı
    private var selR: List<android.graphics.RectF> = emptyList()
    fun setSel(l: List<android.graphics.RectF>) { selR = l; if (l.isEmpty()) selDrag = 0; invalidate() }
    /** true: baş ucu; x, y görüntü koordinatı */
    var onSelDrag: ((Boolean, Float, Float) -> Unit)? = null
    var onSelClear: (() -> Unit)? = null
    private var selDrag = 0                 // 1 baş, 2 son
    private val selPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var selDx = 0f; private var selDy = 0f
    private fun selTouch(e: android.view.MotionEvent): Boolean {
        val f = selR.firstOrNull() ?: return false; val l = selR.last()
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                val d = resources.displayMetrics.density
                val da = Math.hypot((e.x - sx(f.left)).toDouble(), (e.y - sy(f.bottom) - 9 * d).toDouble())
                val db = Math.hypot((e.x - sx(l.right)).toDouble(), (e.y - sy(l.bottom) - 9 * d).toDouble())
                selDrag = if (minOf(da, db) > 34 * d) 0 else if (da < db) 1 else 2
                if (selDrag == 0) return false
                // tutamaç satırın altında: parmak ile satır arasındaki fark korunur
                selDx = (if (selDrag == 1) sx(f.left) else sx(l.right)) - e.x
                selDy = (if (selDrag == 1) sy(f.centerY()) else sy(l.centerY())) - e.y
            }
            android.view.MotionEvent.ACTION_MOVE -> if (selDrag > 0) onSelDrag?.invoke(selDrag == 1, ix(e.x + selDx), iy(e.y + selDy))
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> if (selDrag > 0) { selDrag = 0; return true }
        }
        return selDrag > 0
    }

    /** Uzun basılan nokta, görüntü koordinatında */
    var onLongAt: ((Float, Float) -> Unit)? = null
    /** Yakınlaştırılmamışken yatay savurma: +1 sağa, -1 sola */
    var onFlingX: ((Int) -> Unit)? = null

    /** Tam ekran: sayfanın boş kenarları dışarıda kalır, yazı ekrana göre büyür */
    var trimOn = false
        set(v) { if (field != v) { field = v; scale = 1f; tx = 0f; ty = 0f; invalidate() } }
    private var trim: android.graphics.RectF? = null
    private val whole = android.graphics.RectF()
    private fun region(b: Bitmap) = trim?.takeIf { trimOn } ?: whole.apply { set(0f, 0f, b.width.toFloat(), b.height.toFloat()) }

    // ---- tam ekranda sayfa çevirme: sayfa parmağı izler, altından komşusu çıkar
    class Yaprak(val b: Bitmap, val box: android.graphics.RectF?, val kagit: Int, val ink: MutableList<Stroke>)
    /** 0 yok, 1 kayarak, 2 kıvrılarak */
    var cevir = 0
        set(v) { field = v; if (v == 0) { gecisAnim?.cancel(); gecisAnim = null; kay = 0f; yatay = false; invalidate() } }
    /** Parmak hangi yöne gidince sonraki sayfa gelir: kitapta sola (-1), mushafta sağa (+1) */
    var ilerYon = -1
    var sonrakiY: Yaprak? = null; var oncekiY: Yaprak? = null; var varSonraki = false; var varOnceki = false
    var kagit = Color.WHITE
    /** +1 sonraki, -1 önceki sayfaya geçildi */
    var onCevrildi: ((Int) -> Unit)? = null
    /** Arama sonucu kutuları (görüntü koordinatı) */
    var vurgu: List<android.graphics.RectF> = emptyList()
        set(v) { field = v; invalidate() }
    internal var kay = 0f; private var yatay = false; private var eksen = 0; private var gecisAnim: android.animation.ValueAnimator? = null
    private val yerP = android.graphics.Paint(); private val golgeP = android.graphics.Paint()
    private fun yonu(k: Float) = if ((k > 0) == (ilerYon > 0)) 1 else -1
    private fun varMi(yon: Int) = if (yon > 0) varSonraki else varOnceki
    private fun kaydir(dx: Float) { val n = kay + dx; kay = if (n == 0f || varMi(yonu(n))) n.coerceIn(-width.toFloat(), width.toFloat()) else n.coerceIn(-width * .1f, width * .1f); invalidate() }
    private fun birak(v: Float) { yatay = false; if (kay == 0f) return
        val ok = varMi(yonu(kay)) && !(v * kay < 0 && Math.abs(v) > 400) && (Math.abs(kay) > width * .28f || (v * kay > 0 && Math.abs(v) > 400)); bitir(ok) }
    private fun bitir(ok: Boolean) { val yon = yonu(kay); val hedef = if (ok) Math.signum(kay) * width else 0f; gecisAnim?.cancel()
        val an = android.animation.ValueAnimator.ofFloat(kay, hedef); gecisAnim = an; an.duration = (90 + 230 * Math.abs(hedef - kay) / width.coerceAtLeast(1)).toLong(); an.interpolator = android.view.animation.DecelerateInterpolator(1.4f)
        var iptal = false
        an.addUpdateListener { kay = it.animatedValue as Float; invalidate() }
        an.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationCancel(x: android.animation.Animator) { iptal = true }
            override fun onAnimationEnd(x: android.animation.Animator) { if (gecisAnim === an) gecisAnim = null; if (iptal) return; kay = 0f
                if (ok) { val y = if (yon > 0) sonrakiY else oncekiY; bmp = y?.b; trim = y?.box; if (y != null) { kagit = y.kagit; ink = y.ink }; sonrakiY = null; oncekiY = null; vurgu = emptyList(); scale = 1f; tx = 0f; ty = 0f; undoInk.clear(); onCevrildi?.invoke(yon) }
                invalidate() } })
        an.start() }
    /** Kenara dokununca aynı geçişle çevirir; geçiş kapalıysa false */
    fun cevirYap(yon: Int): Boolean { if (cevir == 0 || width == 0 || scale > 1.02f) return false; if (!varMi(yon)) return true; if (gecisAnim != null || kay != 0f) return true
        kay = ilerYon * yon * 1f; bitir(true); return true }
    /** Bütün ekranı kaplayan bir yaprak: kâğıt, sayfa, kalem notları */
    private fun yaprakCiz(c: android.graphics.Canvas, b: Bitmap?, box: android.graphics.RectF?, kg: Int, notlar: List<Stroke>, acik: Boolean) {
        yerP.color = kg; yerP.colorFilter = filter; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), yerP); if (b == null) return
        val rg = box?.takeIf { trimOn } ?: android.graphics.RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()); val s = base(b, box)
        val x = if (acik) tx else (width - rg.width() * s) / 2 - rg.left * s; val y = if (acik) ty else if (rg.height() * s <= height + .5f) (height - rg.height() * s) / 2 - rg.top * s else -rg.top * s
        c.save(); c.clipRect(0f, 0f, width.toFloat(), height.toFloat()); c.translate(x, y); c.scale(s, s); c.drawBitmap(b, 0f, 0f, paint); for (st in notlar) Boards.drawStroke(c, st, b.width.toFloat(), inkPaint, true); c.restore()
    }
    private fun golge(c: android.graphics.Canvas, x0: Float, x1: Float, koyu: Int) { golgeP.shader = android.graphics.LinearGradient(x0, 0f, x1, 0f, Color.argb(koyu, 0, 0, 0), 0, android.graphics.Shader.TileMode.CLAMP); c.drawRect(minOf(x0, x1), 0f, maxOf(x0, x1), height.toFloat(), golgeP); golgeP.shader = null }
    private fun gecisCiz(c: android.graphics.Canvas) {
        val w = width.toFloat(); val d = resources.displayMetrics.density; val ileri = yonu(kay) > 0; val y = if (ileri) sonrakiY else oncekiY
        // üstteki yaprağın ne kadarı gitti: 0 yerinde, 1 tamamen çekildi. Geri dönerken önceki sayfa üstüne gelir
        val u = (if (ileri) Math.abs(kay) / w else 1f - Math.abs(kay) / w).coerceIn(0f, 1f); val m = ilerYon > 0
        val simdi = { k: android.graphics.Canvas -> yaprakCiz(k, bmp, trim, kagit, ink, true) }; val oteki = { k: android.graphics.Canvas -> yaprakCiz(k, y?.b, y?.box, y?.kagit ?: kagit, y?.ink ?: emptyList(), false) }
        val ust = if (ileri) simdi else oteki; val alt = if (ileri) oteki else simdi
        alt(c); c.drawColor(Color.argb((70 * (1 - u)).toInt(), 0, 0, 0))
        fun X(v: Float) = if (m) w - v else v
        if (cevir != 2) { val off = if (m) w * u else -w * u; c.save(); c.translate(off, 0f); ust(c); c.restore(); val k = X(w - w * u); golge(c, k, k + (if (m) -18 else 18) * d, 110); return }
        // kıvrılma: kat yeri sayfanın dış kenarından sırta yürür, kalkan kısmın arkası görünür
        val f = w * (1 - u); val en = minOf(w - f, w * .2f)
        c.save(); c.clipRect(minOf(X(0f), X(f)), 0f, maxOf(X(0f), X(f)), height.toFloat()); ust(c); c.restore()
        golge(c, X(f), X(f + 22 * d), 120); golge(c, X(f - en), X(f - en - 14 * d), 70)
        val l = minOf(X(f - en), X(f)); val r = maxOf(X(f - en), X(f)); if (r - l < 1f) return
        c.save(); c.clipRect(l, 0f, r, height.toFloat()); val kg = if (ileri) kagit else y?.kagit ?: kagit; yerP.color = kg; yerP.colorFilter = filter; c.drawRect(l, 0f, r, height.toFloat(), yerP)
        // arka yüzde yazının izi
        val n = c.saveLayerAlpha(l, 0f, r, height.toFloat(), 26); c.translate(2 * X(f), 0f); c.scale(-1f, 1f); ust(c); c.restoreToCount(n)
        golgeP.shader = android.graphics.LinearGradient(X(f - en), 0f, X(f), 0f, intArrayOf(Color.argb(60, 0, 0, 0), Color.argb(38, 255, 255, 255), Color.argb(10, 0, 0, 0), Color.argb(96, 0, 0, 0)), floatArrayOf(0f, .35f, .6f, 1f), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(l, 0f, r, height.toFloat(), golgeP); golgeP.shader = null; c.restore()
    }

    fun setBitmap(b: Bitmap?, box: android.graphics.RectF? = null) { if (kay != 0f) { gecisAnim?.cancel(); gecisAnim = null; kay = 0f; yatay = false }; vurgu = emptyList(); bmp = b; trim = box; scale = 1f; tx = 0f; ty = 0f; crop = null; invalidate() }

    // ---- kalemle not: sayfanın üstüne yazılır (koordinatlar sayfa genişliğine göre, 0..1)
    /** 0 kapalı, 1 kalem, 2 fosforlu, 3 silgi */
    var inkMode = 0
        set(v) { field = v; invalidate() }
    var inkColor = 0
    var ink: MutableList<Stroke> = mutableListOf()
        set(v) { field = v; invalidate() }
    var onInk: (() -> Unit)? = null
    private var inkCur: ArrayList<Float>? = null
    private val inkPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    private val undoInk = ArrayList<List<Stroke>>()
    fun undoInk(): Boolean { val l = undoInk.removeLastOrNull() ?: return false; ink = l.toMutableList(); onInk?.invoke(); return true }

    private fun inkTouch(e: android.view.MotionEvent) {
        val b = bmp ?: return
        val bw = b.width.toFloat()
        val x = ix(e.x) / bw; val y = iy(e.y) / bw
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                if (inkMode == 3) { undoInk += ink.toList(); eraseAt(x, y) } else inkCur = arrayListOf(x, y)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (inkMode == 3) { eraseAt(x, y); return }
                val l = inkCur ?: return
                for (h in 0 until e.historySize) { l += ix(e.getHistoricalX(h)) / bw; l += iy(e.getHistoricalY(h)) / bw }
                l += x; l += y; invalidate()
            }
            android.view.MotionEvent.ACTION_UP -> {
                if (inkMode == 3) { onInk?.invoke(); return }
                val l = inkCur ?: return; inkCur = null
                if (l.size < 2) return
                undoInk += ink.toList()
                ink.add(Stroke(inkColor, if (inkMode == 2) 0.018f else 0.0035f, if (inkMode == 2) 90 else 255, l.toFloatArray()))
                onInk?.invoke(); invalidate()
            }
            android.view.MotionEvent.ACTION_CANCEL -> { inkCur = null; invalidate() }
        }
    }

    private fun eraseAt(x: Float, y: Float) {
        val r = 0.02f / scale
        if (ink.removeAll { s -> var hit = false; var i = 0
                while (i + 1 < s.pts.size) { if (Math.hypot((s.pts[i] - x).toDouble(), (s.pts[i + 1] - y).toDouble()) < r + s.width / 2) { hit = true; break }; i += 2 }
                hit }) invalidate()
    }
    /** Görüntüyü yakınlaştırma ve konumu koruyarak değiştirir (vurgulama için) */
    fun swapBitmap(b: Bitmap?) { bmp = b; invalidate() }

    // ---- kesme: parmakla dikdörtgen çiz
    var cropMode = false
        set(v) { field = v; crop = null; invalidate() }
    private var crop: android.graphics.RectF? = null
    private var cx0 = 0f; private var cy0 = 0f
    private var dragMode = 0
    private var startRect: android.graphics.RectF? = null
    private val handlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Look.accent }
    private val cropPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 4f; color = Look.accent }
    private val dimPaint = android.graphics.Paint().apply { color = Color.argb(110, 0, 0, 0) }

    /** Seçilen bölge, sayfa görüntüsünden kesilmiş olarak (seçim görüntü koordinatında tutulur) */
    fun cropped(): Bitmap? {
        val b = bmp ?: return null; val r = crop ?: return null
        val l = r.left.toInt().coerceIn(0, b.width - 1); val t = r.top.toInt().coerceIn(0, b.height - 1)
        val rr = r.right.toInt().coerceIn(l + 1, b.width); val bb = r.bottom.toInt().coerceIn(t + 1, b.height)
        if (rr - l < 20 || bb - t < 20) return null
        return Bitmap.createBitmap(b, l, t, rr - l, bb - t)
    }

    // ekran <-> görüntü
    private fun ix(x: Float) = (x - tx) / (base() * scale)
    private fun iy(y: Float) = (y - ty) / (base() * scale)
    private fun sx(x: Float) = tx + x * base() * scale
    private fun sy(y: Float) = ty + y * base() * scale
    private var multi = false
    private var fx0 = 0f; private var fy0 = 0f

    private fun base(): Float = bmp?.let { base(it, trim) } ?: 1f
    private fun base(b: Bitmap, box: android.graphics.RectF?): Float {
        val w = width.toFloat() / b.width
        if (!trimOn || box == null) return w
        // yazı ekranın enine sığana kadar büyür; sayfa bir bakışta görünsün diye boyu da sığmalı
        val r = box; return minOf(width / r.width(), height / r.height(), w * 1.6f).coerceAtLeast(w)
    }

    private fun clamp() {
        val b = bmp ?: return
        val s = base() * scale
        val r = region(b); val cw = r.width() * s; val ch = r.height() * s; val l = r.left * s; val t = r.top * s
        tx = if (cw <= width + 0.5f) (width - cw) / 2 - l else tx.coerceIn(width - cw - l, -l)
        ty = if (ch <= height + 0.5f) (height - ch) / 2 - t else ty.coerceIn(height - ch - t, -t)
    }

    private val sgd = android.view.ScaleGestureDetector(ctx, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: android.view.ScaleGestureDetector): Boolean {
            val ns = (scale * d.scaleFactor).coerceIn(1f, 5f)
            val f = ns / scale
            tx = d.focusX - (d.focusX - tx) * f; ty = d.focusY - (d.focusY - ty) * f
            scale = ns; clamp(); invalidate()
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
    })
    private val gd = android.view.GestureDetector(ctx, object : android.view.GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: android.view.MotionEvent) = true
        override fun onScroll(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, dx: Float, dy: Float): Boolean {
            if (cevir > 0 && scale <= 1.02f && e2.pointerCount == 1) {
                if (eksen == 0) eksen = if (Math.abs(e2.x - (e1?.x ?: (e2.x + dx))) > Math.abs(e2.y - (e1?.y ?: (e2.y + dy)))) 1 else 2
                if (eksen == 1) { yatay = true; kaydir(-dx); return true }
            }
            if (scale > 1.02f) tx -= dx
            ty -= dy; clamp(); invalidate(); return true
        }
        override fun onSingleTapConfirmed(e: android.view.MotionEvent): Boolean { if (selR.isNotEmpty()) { onSelClear?.invoke(); return true }; if (scale <= 1.02f) onTapX?.invoke(e.x / width); return true }
        override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
            val ns = if (scale > 1.02f) 1f else 2.5f
            val f = ns / scale
            tx = e.x - (e.x - tx) * f; ty = e.y - (e.y - ty) * f
            scale = ns; clamp(); invalidate(); return true
        }
        override fun onLongPress(e: android.view.MotionEvent) {
            onLong?.invoke()
            val s = base() * scale
            onLongAt?.invoke((e.x - tx) / s, (e.y - ty) / s)
        }
        override fun onFling(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, vx: Float, vy: Float): Boolean {
            if (yatay) { birak(vx); return true }
            if (scale <= 1.02f && Math.abs(vx) > 700 && Math.abs(vx) > Math.abs(vy) * 1.3f) { onFlingX?.invoke(if (vx > 0) 1 else -1); return true }
            return false
        }
    })

    /**
     * Kesme: tek parmak seçer, köşeden/kenardan boyutlandırır, içinden taşır;
     * iki parmak yakınlaştırır ve kaydırır (seçim görüntüye bağlı kalır).
     */
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (inkMode > 0 && !cropMode) {
            // kalem: tek parmak yazar, iki parmak yakınlaştırır ve kaydırır
            parent?.requestDisallowInterceptTouchEvent(true)
            if (e.pointerCount >= 2 || multi) {
                if (!multi) { multi = true; inkCur = null }
                sgd.onTouchEvent(e)
                if (e.pointerCount >= 2) {
                    val fx = (e.getX(0) + e.getX(1)) / 2; val fy = (e.getY(0) + e.getY(1)) / 2
                    if (e.actionMasked == android.view.MotionEvent.ACTION_POINTER_DOWN) { fx0 = fx; fy0 = fy }
                    else if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE) { tx += fx - fx0; ty += fy - fy0; fx0 = fx; fy0 = fy; clamp() }
                }
                if (e.actionMasked == android.view.MotionEvent.ACTION_UP || e.actionMasked == android.view.MotionEvent.ACTION_CANCEL) multi = false
                invalidate(); return true
            }
            inkTouch(e); return true
        }
        if (cropMode) {
            parent?.requestDisallowInterceptTouchEvent(true)
            val b = bmp ?: return true
            // iki parmak: yakınlaştır ve kaydır
            if (e.pointerCount >= 2 || multi) {
                if (!multi) { multi = true; dragMode = -1 }
                sgd.onTouchEvent(e)
                if (e.pointerCount >= 2) {
                    val fx = (e.getX(0) + e.getX(1)) / 2; val fy = (e.getY(0) + e.getY(1)) / 2
                    if (e.actionMasked == android.view.MotionEvent.ACTION_POINTER_DOWN) { fx0 = fx; fy0 = fy }
                    else if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE) { tx += fx - fx0; ty += fy - fy0; fx0 = fx; fy0 = fy; clamp() }
                }
                if (e.actionMasked == android.view.MotionEvent.ACTION_UP || e.actionMasked == android.view.MotionEvent.ACTION_CANCEL) multi = false
                invalidate(); return true
            }
            val r = crop
            val s = base() * scale
            val bx = ix(e.x).coerceIn(0f, b.width.toFloat()); val by = iy(e.y).coerceIn(0f, b.height.toFloat())
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    cx0 = bx; cy0 = by
                    val hs = 64f / s            // tutma payı: ekranda ~64 px
                    fun near(a: Float, b2: Float) = Math.abs(a - b2) < hs
                    dragMode = when {
                        r == null -> 0
                        near(bx, r.left) && near(by, r.top) -> 1
                        near(bx, r.right) && near(by, r.top) -> 2
                        near(bx, r.left) && near(by, r.bottom) -> 3
                        near(bx, r.right) && near(by, r.bottom) -> 4
                        near(bx, r.left) && by in r.top..r.bottom -> 6
                        near(bx, r.right) && by in r.top..r.bottom -> 7
                        near(by, r.top) && bx in r.left..r.right -> 8
                        near(by, r.bottom) && bx in r.left..r.right -> 9
                        r.contains(bx, by) -> 5
                        else -> 10               // dışarı: sürüklenirse yeni seçim, dokunmaysa eskisi kalır
                    }
                    startRect = r?.let { android.graphics.RectF(it) }
                    if (dragMode == 0) crop = android.graphics.RectF(bx, by, bx, by)
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val sr = startRect
                    val dx = bx - cx0; val dy = by - cy0
                    if (dragMode == 10) {
                        if (Math.hypot(dx.toDouble(), dy.toDouble()) * s < 24) return true
                        dragMode = 0
                    }
                    crop = when {
                        dragMode == 0 || sr == null -> android.graphics.RectF(minOf(cx0, bx), minOf(cy0, by), maxOf(cx0, bx), maxOf(cy0, by))
                        dragMode == 5 -> android.graphics.RectF(sr).apply {
                            offset(dx.coerceIn(-sr.left, b.width - sr.right), dy.coerceIn(-sr.top, b.height - sr.bottom))
                        }
                        else -> {
                            var l = sr.left; var t = sr.top; var rr = sr.right; var bb = sr.bottom
                            when (dragMode) {
                                1 -> { l += dx; t += dy }; 2 -> { rr += dx; t += dy }; 3 -> { l += dx; bb += dy }; 4 -> { rr += dx; bb += dy }
                                6 -> l += dx; 7 -> rr += dx; 8 -> t += dy; 9 -> bb += dy
                            }
                            android.graphics.RectF(minOf(l, rr), minOf(t, bb), maxOf(l, rr), maxOf(t, bb)).apply {
                                left = left.coerceAtLeast(0f); top = top.coerceAtLeast(0f); right = right.coerceAtMost(b.width.toFloat()); bottom = bottom.coerceAtMost(b.height.toFloat())
                            }
                        }
                    }
                    // seçim ekran kenarına gelince sayfa kendiliğinden kaysın (uzun bölge seçerken)
                    if (e.y > height - 60) { ty -= 18f; clamp() } else if (e.y < 60) { ty += 18f; clamp() }
                }
            }
            postInvalidateOnAnimation(); return true
        }
        if (selR.isNotEmpty()) { parent?.requestDisallowInterceptTouchEvent(true); if (e.pointerCount == 1 && selTouch(e)) return true }
        if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) { eksen = 0; gecisAnim?.end() }     // geçiş sürerken dokunuldu: hemen tamamla
        if (e.actionMasked == android.view.MotionEvent.ACTION_POINTER_DOWN && yatay) { yatay = false; eksen = 2; kay = 0f; invalidate() }
        sgd.onTouchEvent(e)
        if (!sgd.isInProgress) gd.onTouchEvent(e)
        if (yatay && (e.actionMasked == android.view.MotionEvent.ACTION_UP || e.actionMasked == android.view.MotionEvent.ACTION_CANCEL)) birak(0f)
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { clamp() }

    override fun onDraw(c: android.graphics.Canvas) {
        if (kay != 0f && cevir > 0) { clamp(); gecisCiz(c); return }
        val b = bmp ?: return
        clamp()
        val s = base() * scale
        c.save(); c.translate(tx, ty); c.scale(s, s); c.drawBitmap(b, 0f, 0f, paint)
        // kalem notları (sayfayla birlikte yakınlaşır)
        val bw = b.width.toFloat()
        for (st in ink) Boards.drawStroke(c, st, bw, inkPaint, true)
        inkCur?.let { l -> if (l.size >= 2) Boards.drawStroke(c, Stroke(inkColor, if (inkMode == 2) 0.018f else 0.0035f, if (inkMode == 2) 90 else 255, l.toFloatArray()), bw, inkPaint, true) }
        if (vurgu.isNotEmpty()) { selPaint.color = Color.rgb(255, 176, 32); selPaint.alpha = 110; for (q in vurgu) c.drawRect(q, selPaint) }
        if (selR.isNotEmpty()) { selPaint.color = Look.accent; selPaint.alpha = 85; for (r in selR) c.drawRect(r, selPaint) }
        c.restore()
        if (selR.isNotEmpty()) {
            // uç tutamaçları: satırın altında, ekran boyutunda
            val d = resources.displayMetrics.density; selPaint.alpha = 255
            fun knob(x: Float, top: Float, bottom: Float) { c.drawRect(x - 1 * d, top, x + 1 * d, bottom, selPaint); c.drawCircle(x, bottom + 8 * d, 9 * d, selPaint) }
            knob(sx(selR.first().left), sy(selR.first().top), sy(selR.first().bottom)); knob(sx(selR.last().right), sy(selR.last().top), sy(selR.last().bottom))
        }
        if (cropMode) {
            val r0 = crop
            val r = r0?.let { android.graphics.RectF(sx(it.left), sy(it.top), sx(it.right), sy(it.bottom)) }
            if (r == null) c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            else {
                c.drawRect(0f, 0f, width.toFloat(), r.top, dimPaint); c.drawRect(0f, r.bottom, width.toFloat(), height.toFloat(), dimPaint)
                c.drawRect(0f, r.top, r.left, r.bottom, dimPaint); c.drawRect(r.right, r.top, width.toFloat(), r.bottom, dimPaint)
                c.drawRect(r, cropPaint)
                for ((x, y) in listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom)) c.drawCircle(x, y, 20f, handlePaint)
                // kenar ortalarında küçük tutamaklar
                for ((x, y) in listOf(r.centerX() to r.top, r.centerX() to r.bottom, r.left to r.centerY(), r.right to r.centerY())) c.drawCircle(x, y, 12f, handlePaint)
            }
        }
    }
}

/**
 * Sayfadaki yazının sardığı kutu (az payla) ve kâğıdın rengi. Boş sayfada kutu null.
 * Kâğıt rengi dört köşenin ortancasıdır; ondan belirgin farklı pikseller yazı sayılır.
 */
fun metinKutusu(b: Bitmap): Pair<android.graphics.RectF?, Int> {
    fun lum(c: Int) = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
    val m = (minOf(b.width, b.height) / 60).coerceAtLeast(1)
    val paper = listOf(b.getPixel(m, m), b.getPixel(b.width - 1 - m, m), b.getPixel(m, b.height - 1 - m), b.getPixel(b.width - 1 - m, b.height - 1 - m)).sortedBy(::lum)[2]
    val step = (b.width / 500).coerceAtLeast(1); val row = IntArray(b.width); val col = IntArray(b.width / step + 1); val pl = lum(paper)
    var top = -1; var bottom = -1
    for (y in 0 until b.height step step) {
        b.getPixels(row, 0, b.width, 0, y, b.width, 1)
        var n = 0
        for (x in 0 until b.width step step) if (Math.abs(lum(row[x]) - pl) > 60) { n++; col[x / step]++ }
        if (n >= 2) { if (top < 0) top = y; bottom = y }
    }
    val l = col.indexOfFirst { it >= 2 }; val r = col.indexOfLast { it >= 2 }
    if (top < 0 || l < 0) return null to paper
    val pad = b.width * 0.035f
    return android.graphics.RectF((l * step - pad).coerceAtLeast(0f), (top - pad).coerceAtLeast(0f), (r * step + pad).coerceAtMost(b.width.toFloat()), (bottom + pad).coerceAtMost(b.height.toFloat())) to paper
}
