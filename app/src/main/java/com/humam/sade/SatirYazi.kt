package com.humam.sade

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray

/**
 * Panonun satırlarına yazılan metin (defter gibi): her panoda tek akış, "metin" türünde bir öğe; satırlar zemindeki çizgilere oturur.
 * Yerleşim hep aynı iç ölçüde (satır = [L] px) hesaplanır, sonra büyütülür: yazarken, bakarken ve yazdırırken satırlar aynı yerden bölünür.
 * Biçimler BItem.file içinde durur: [["k",baş,son,değer],…]
 */
object Satir {
    const val TUR = "metin"
    const val L = 64
    private const val SOL = .06f; private const val SAG = .03f

    // ---- biçimler: k kalın, i eğik, u altı çizili, b başlık, r renk (değer: kalem rengi), h hiza (1 orta, 2 son)
    interface Bicim { val tur: String; val deger: Int }
    class Kalin : StyleSpan(Typeface.BOLD), Bicim { override val tur get() = "k"; override val deger get() = 0 }
    class Egik : StyleSpan(Typeface.ITALIC), Bicim { override val tur get() = "i"; override val deger get() = 0 }
    class Alti : UnderlineSpan(), Bicim { override val tur get() = "u"; override val deger get() = 0 }
    class Renk(override val deger: Int, paper: Boolean) : ForegroundColorSpan(Boards.penColor(deger, paper)), Bicim { override val tur get() = "r" }
    class Hiza(override val deger: Int) : AlignmentSpan.Standard(if (deger == 1) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_OPPOSITE), Bicim { override val tur get() = "h" }
    class Baslik : MetricAffectingSpan(), Bicim { override val tur get() = "b"; override val deger get() = 0
        private fun f(p: TextPaint) { p.textSize *= 1.22f; p.isFakeBoldText = true }
        override fun updateMeasureState(p: TextPaint) = f(p); override fun updateDrawState(p: TextPaint) = f(p) }
    fun span(t: String, v: Int, paper: Boolean): Bicim? = when (t) { "k" -> Kalin(); "i" -> Egik(); "u" -> Alti(); "b" -> Baslik(); "r" -> Renk(v, paper); "h" -> Hiza(v); else -> null }
    /** Harf ne kadar uzun olursa olsun (Arapça hareke, başlık) satır yüksekliği değişmez */
    private class SabitSatir(val a: Int, val d: Int) : LineHeightSpan { override fun chooseHeight(t: CharSequence?, s: Int, e: Int, v: Int, h: Int, fm: Paint.FontMetricsInt) { fm.ascent = a; fm.top = a; fm.descent = d; fm.bottom = d } }

    // ---- ölçüler
    fun punto(b: Board) = L * (if (b.desen == Desen.KILAVUZ) .42f else .7f)
    /** Yazının oturduğu çizgi: satırın üstünden oranla. Çizgili ve kareli zeminde alttaki çizginin hemen üstü, güzel yazıda kırmızı çizgi */
    private fun taban(b: Board) = if (b.desen == Desen.KILAVUZ) .6f else .84f
    fun adim(b: Board) = if (b.desen == Desen.NOKTA || b.desen == Desen.DUZ) .06f else Desen.adim(b)
    fun boya(b: Board) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = punto(b); typeface = Typeface.SANS_SERIF; color = Boards.penColor(0, b.paper) }
    fun ek(p: Paint): Float = L - p.fontMetricsInt.let { it.descent - it.ascent }.toFloat()
    /** İç ölçüde yukarıdan kayma: yazı çizgiye otursun */
    fun kayma(b: Board, p: Paint) = taban(b) * L + p.fontMetricsInt.ascent
    fun sol() = SOL
    fun en(b: Board) = (Boards.fixedDims(b)?.first ?: 1f) - SOL - SAG
    fun enPx(b: Board) = Math.round(en(b) / adim(b) * L)
    /** Sabit sayfada sığan satır; uzayan panoda sınır yok */
    fun enCok(b: Board): Int = Boards.fixedDims(b)?.let { Math.floor((it.second / adim(b) + .02f).toDouble()).toInt() } ?: 4000
    fun bul(b: Board): BItem? = b.items.firstOrNull { it.type == TUR }

    fun metin(it: BItem, b: Board): SpannableStringBuilder { val s = SpannableStringBuilder(it.text)
        runCatching { val a = JSONArray(it.file.ifEmpty { "[]" }); for (i in 0 until a.length()) { val x = a.getJSONArray(i); val bas = x.getInt(1).coerceIn(0, s.length); val son = x.getInt(2).coerceIn(bas, s.length); if (son > bas) span(x.getString(0), x.optInt(3), b.paper)?.let { sp -> s.setSpan(sp, bas, son, Spanned.SPAN_EXCLUSIVE_INCLUSIVE) } } }
        return s }
    fun satirla(s: SpannableStringBuilder, p: Paint) { for (o in s.getSpans(0, s.length, SabitSatir::class.java)) s.removeSpan(o); val m = p.fontMetricsInt; s.setSpan(SabitSatir(m.ascent, m.descent), 0, s.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE) }
    fun bicimYaz(s: Spanned, son: Int = s.length): String { val a = JSONArray()
        for (o in s.getSpans(0, son, Bicim::class.java)) { val x = s.getSpanStart(o); val y = s.getSpanEnd(o).coerceAtMost(son); if (y > x) a.put(JSONArray().put(o.tur).put(x).put(y).put(o.deger)) }
        return if (a.length() == 0) "" else a.toString() }
    private fun yerlesim(b: Board, it: BItem): StaticLayout { val p = boya(b); val s = metin(it, b); satirla(s, p)
        return StaticLayout.Builder.obtain(s, 0, s.length, p, enPx(b)).setIncludePad(false).setLineSpacing(ek(p), 1f).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build() }
    private val onbellek = java.util.WeakHashMap<BItem, Pair<String, StaticLayout>>()
    private fun hazir(b: Board, it: BItem): StaticLayout { val k = "${b.desen}/${b.aralik}/${b.size}/${b.paper}/${it.file}/${it.text}"; onbellek[it]?.let { (x, l) -> if (x == k) return l }; return yerlesim(b, it).also { l -> onbellek[it] = k to l } }
    /** Kapladığı yer: pano uzasın, dışa aktarınca kesilmesin */
    fun olc(b: Board) { val it = bul(b) ?: return; it.x = SOL; it.y = 0f; it.w = en(b); it.h = hazir(b, it).lineCount * adim(b) }
    /** Yazılırken pano aynı metni bir de kendisi çizmesin */
    var duzenlenen: BItem? = null
    fun ciz(c: Canvas, b: Board, it: BItem, u: Float) { if (it === duzenlenen || it.text.isEmpty()) return
        val l = hazir(b, it); val k = adim(b) * u / L; c.save(); c.translate(SOL * u, kayma(b, l.paint) * k); c.scale(k, k); l.draw(c); c.restore() }

    // ---- biçim aç / kapat
    /** Aralığa biçimi koyar ya da kaldırır; dışarıda kalan parçalar yerinde durur */
    fun uygula(s: Editable, bas: Int, son: Int, tur: String, yeni: Bicim?) {
        for (o in s.getSpans(bas, son, Bicim::class.java)) { if (o.tur != tur) continue; val x = s.getSpanStart(o); val y = s.getSpanEnd(o)
            if (bas == son) { if (yeni == null || o.deger != yeni.deger) { if (x == y) s.removeSpan(o) else if (y == bas) s.setSpan(o, x, y, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) else if (x < bas) { s.setSpan(o, x, bas, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); kopya(o)?.let { k -> s.setSpan(k, bas, y, Spanned.SPAN_EXCLUSIVE_INCLUSIVE) } } }; continue }
            s.removeSpan(o); if (x < bas) kopya(o)?.let { k -> s.setSpan(k, x, bas, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }; if (y > son) kopya(o)?.let { k -> s.setSpan(k, son, y, Spanned.SPAN_EXCLUSIVE_INCLUSIVE) } }
        if (yeni != null) s.setSpan(yeni, bas, son, if (bas == son) Spanned.SPAN_INCLUSIVE_INCLUSIVE else Spanned.SPAN_EXCLUSIVE_INCLUSIVE)
    }
    private fun kopya(o: Bicim): Bicim? = when (o) { is Kalin -> Kalin(); is Egik -> Egik(); is Alti -> Alti(); is Baslik -> Baslik(); is Hiza -> Hiza(o.deger); is Renk -> RenkKopya(o); else -> null }
    private class RenkKopya(o: Renk) : ForegroundColorSpan(o.foregroundColor), Bicim { override val deger = o.deger; override val tur get() = "r" }
    /** İmlecin (ya da seçimin tamamının) biçimi; yoksa null */
    fun deger(s: Spanned, bas: Int, son: Int, tur: String): Int? = s.getSpans(bas, son, Bicim::class.java).firstOrNull { o -> if (o.tur != tur) return@firstOrNull false; val x = s.getSpanStart(o); val y = s.getSpanEnd(o); val f = s.getSpanFlags(o) and Spanned.SPAN_POINT_MARK_MASK
        if (bas < son) x <= bas && y >= son else x < bas && (y > bas || y == bas && f != Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) || x == bas && y == bas || tur == "h" && x == bas && y >= bas }?.deger
    fun paragraf(s: CharSequence, bas: Int, son: Int): Pair<Int, Int> { val x = s.lastIndexOf('\n', bas - 1) + 1; val y = s.indexOf('\n', son).let { if (it < 0) s.length else it }; return x to y }
    private val MADDE = Regex("^(\\s*)(•|-|(\\d{1,3})([.)])) ")
    /** Enter'a basınca bir alttaki satırın başına gelecek işaret; boş maddede "" (madde biter), yoksa null */
    fun siradaki(satir: String): String? { val m = MADDE.find(satir) ?: return null; if (satir.substring(m.value.length).isBlank()) return ""; val n = m.groupValues[3].toIntOrNull(); return m.groupValues[1] + (if (n != null) "${n + 1}${m.groupValues[4]}" else m.groupValues[2]) + " " }
}

/** Panonun üstünde satırlara yazma: yazı alanı tam çizgilerin üstünde durur, pano kayınca ve yakınlaşınca onunla gider */
@android.annotation.SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class SatirKat(private val a: Activity, private val b: Board, private val cv: BoardView, private val degisti: () -> Unit, private val doldu: () -> Unit) : FrameLayout(a) {
    private val p = Satir.boya(b); private val once = cv.durum(); private val s get() = Satir.adim(b)
    private val it = Satir.bul(b) ?: BItem(Goals.newId(), Satir.TUR, Satir.sol(), 0f, Satir.en(b), Satir.adim(b)).also { y -> b.items.add(0, y) }
    /** İmleç ya da seçim değişti: biçim düğmeleri yenilensin */
    var secim: () -> Unit = {}
    inner class Alan : EditText(a) { override fun onSelectionChanged(x: Int, y: Int) { super.onSelectionChanged(x, y); if (hazir) { secim(); post { imlecGorunsun() } } }
        // klavye açılınca alan kısalıp metni kendi içinde kaydırmasın: hep metnin boyunda durur, yalnız pano kayar; yazı çizgilerden kopmaz
        override fun onMeasure(ws: Int, hs: Int) = super.onMeasure(ws, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        override fun scrollTo(x: Int, y: Int) {} }
    private var hazir = false; private var atla = false
    val et: EditText = Alan().apply {
        background = null; setPadding(0, 0, 0, 0); includeFontPadding = false; gravity = Gravity.TOP or Gravity.START; setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Satir.punto(b)); typeface = Typeface.SANS_SERIF; setTextColor(p.color)
        paint.flags = paint.flags or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG; setLineSpacing(Satir.ek(p), 1f); breakStrategy = Layout.BREAK_STRATEGY_SIMPLE; hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT; setHorizontallyScrolling(false); minHeight = 0; minimumHeight = 0
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN; contentDescription = Dil.c("Satır yazısı"); highlightColor = Color.argb(90, 77, 141, 255); pivotX = 0f; pivotY = 0f
        if (android.os.Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = false
    }
    init {
        clipChildren = true; Satir.duzenlenen = it
        et.setText(Satir.metin(it, b).also { x -> Satir.satirla(x, p) }, TextView.BufferType.EDITABLE)
        addView(et, LayoutParams(Satir.enPx(b), LayoutParams.WRAP_CONTENT)); et.addTextChangedListener(Izle()); hazir = true; cv.onBakis = { yerles() }; yerles()
    }
    private fun olcek() = s * cv.width * cv.zoomNow / Satir.L
    private fun yerles() { if (cv.width == 0) return; val k = olcek(); val x = cv.ekranX(Satir.sol()); val y = cv.screenY(0f) + Satir.kayma(b, p) * k
        if (et.scaleX != k) { et.scaleX = k; et.scaleY = k }; if (et.translationX != x) et.translationX = x; if (et.translationY != y) et.translationY = y }

    private inner class Izle : android.text.TextWatcher {
        private var bas = 0; private var silinen: CharSequence = ""; private var eklenen = 0
        override fun beforeTextChanged(c: CharSequence, st: Int, n: Int, y: Int) { bas = st; silinen = SpannableStringBuilder(c, st, st + n); eklenen = y }
        override fun onTextChanged(c: CharSequence?, st: Int, o: Int, n: Int) {}
        override fun afterTextChanged(e: Editable) { if (atla) return
            val l = et.layout
            if (l != null && l.lineCount > Satir.enCok(b) && eklenen > 0) { atla = true; e.replace(bas, (bas + eklenen).coerceAtMost(e.length), silinen); atla = false; doldu(); return }
            // madde işareti ve numara Enter'dan sonra sürer; boş maddede Enter listeyi bitirir
            if (eklenen == 1 && silinen.isEmpty() && bas < e.length && e[bas] == '\n') { val x = e.lastIndexOf('\n', bas - 1) + 1; val m = Satir.siradaki(e.substring(x, bas))
                if (m != null) { atla = true; if (m.isEmpty()) e.delete(x, bas + 1) else e.insert(bas + 1, m); atla = false } }
            isle(); degisti() }
    }
    /** Metni panoya işler (diske yazmak çağırana kalır) */
    private fun isle() { val e = et.text; it.text = e.toString(); it.file = Satir.bicimYaz(e); it.h = ((et.layout?.lineCount ?: 1).coerceAtLeast(1)) * s; it.w = Satir.en(b); cv.invalidate() }

    /** Dokunulan satır (birim): altta boşsa araya satır açılır, imleç oraya gelir */
    fun git(x: Float, y: Float) { val l = et.layout; if (l == null) { et.post { if (et.layout != null) git(x, y) }; return }
        val n = Math.floor((y / s).toDouble()).toInt().coerceIn(0, Satir.enCok(b) - 1)
        if (n >= l.lineCount) { val e = et.text; e.append("\n".repeat((n - l.lineCount + 1).coerceAtMost(200))); et.setSelection(e.length) }
        else et.setSelection(l.getOffsetForHorizontal(n, (x - Satir.sol()) / s * Satir.L)) }
    fun imlecGorunsun() { val l = et.layout ?: return; val o = et.selectionEnd.coerceIn(0, et.text.length); val n = l.getLineForOffset(o); val x = Satir.sol() + l.getPrimaryHorizontal(o) / Satir.L * s; cv.gorun(x, n * s, (n + 1.4f) * s) }

    fun bicim(tur: String, v: Int = 0) { val e = et.text; var x = minOf(et.selectionStart, et.selectionEnd).coerceAtLeast(0); var y = maxOf(et.selectionStart, et.selectionEnd).coerceAtLeast(0)
        if (tur == "h" || tur == "b") Satir.paragraf(e, x, y).let { (q, w) -> x = q; y = w }
        val simdi = Satir.deger(e, x, y, tur); val yeni = if (simdi == null || tur == "r" && v != simdi || tur == "h" && v != 0) (if (tur == "h" && v == 0) null else Satir.span(tur, v, b.paper)) else null
        Satir.uygula(e, x, y, tur, yeni); isle(); degisti(); et.invalidate(); et.requestLayout(); secim() }
    fun acik(tur: String): Int? { val e = et.text; var x = minOf(et.selectionStart, et.selectionEnd).coerceAtLeast(0); var y = maxOf(et.selectionStart, et.selectionEnd).coerceAtLeast(0); if (tur == "h" || tur == "b") Satir.paragraf(e, x, y).let { (q, w) -> x = q; y = w }; return Satir.deger(e, x, y, tur) }
    /** Bulunulan satırlara madde işareti koyar ya da kaldırır */
    fun madde() { val e = et.text; val (x, y) = Satir.paragraf(e, minOf(et.selectionStart, et.selectionEnd), maxOf(et.selectionStart, et.selectionEnd)); val bas = ArrayList<Int>(); var i = x; while (true) { bas += i; val k = e.indexOf('\n', i); if (k < 0 || k >= y) break; i = k + 1 }
        val hepsi = bas.all { e.startsWith("• ", it) }; for (k in bas.reversed()) if (hepsi) e.delete(k, k + 2) else if (!e.startsWith("• ", k)) e.insert(k, "• ") }
    fun geri(ileri: Boolean) { et.onTextContextMenuItem(if (ileri) android.R.id.redo else android.R.id.undo) }

    /** Biter: sondaki boş satırlar gider, yazı yoksa öğe de kalkar, değişiklik panonun "geri al"ına tek adım olarak girer */
    fun bitir() { cv.onBakis = null; Satir.duzenlenen = null; val e = et.text; var n = e.length; while (n > 0 && e[n - 1].isWhitespace()) n--
        it.file = Satir.bicimYaz(e, n); it.text = e.substring(0, n); if (n == 0) b.items.remove(it) else Satir.olc(b)
        if (cv.durum() != once) cv.gecmiseKoy(once); cv.invalidate() }

    // ---- dokunma: tek parmak yazıya, sürükleme panoyu kaydırır, iki parmak yakınlaştırır
    private val slop = android.view.ViewConfiguration.get(a).scaledTouchSlop; private var x0 = 0f; private var y0 = 0f; private var t0 = 0L; private var sx = 0f; private var sy = 0f; private var kay = false; private var iki = false
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true); x0 = e.x; y0 = e.y; sx = e.x; sy = e.y; t0 = e.eventTime; kay = false; iki = false }
        MotionEvent.ACTION_POINTER_DOWN -> { iki = true; cv.yakinlastir(e); return true }
        MotionEvent.ACTION_MOVE -> if (e.eventTime - t0 < 420 && Math.hypot((e.x - x0).toDouble(), (e.y - y0).toDouble()) > slop) { kay = true; sx = e.x; sy = e.y; return true } }
        return false }
    override fun requestDisallowInterceptTouchEvent(d: Boolean) { parent?.requestDisallowInterceptTouchEvent(d) }      // yazı alanı kaydırmayı kapatamasın
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (iki || e.actionMasked == MotionEvent.ACTION_POINTER_DOWN) { iki = true; cv.yakinlastir(e); return true }
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> { if (!kay && Math.hypot((e.x - x0).toDouble(), (e.y - y0).toDouble()) > slop) { kay = true; sx = e.x; sy = e.y }; if (kay) { cv.kaydirBakis(e.x - sx, e.y - sy); sx = e.x; sy = e.y } }
            MotionEvent.ACTION_UP -> if (!kay) { git(cv.birimX(e.x), cv.birimY(e.y)); klavye() } }
        return true }
    fun klavye() { et.requestFocus(); (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(et, 0) }
    fun klavyeKapat() { (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(et.windowToken, 0) }

    /** Klavyenin üstündeki biçim çubuğu */
    fun cubuk(renkSec: (View, (Int) -> Unit) -> Unit, bitti: () -> Unit): View { val row = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(6), a.dp(3), a.dp(6), a.dp(3)) }; val boyanan = ArrayList<() -> Unit>()
        fun tus(t: CharSequence, ad: String, on: () -> Boolean = { false }, f: (View) -> Unit) { val v = a.label("", 17f).apply { text = t; contentDescription = Dil.c(ad); gravity = Gravity.CENTER; minWidth = a.dp(42); minHeight = a.dp(42); setPadding(a.dp(8), 0, a.dp(8), 0); setOnClickListener { a.buzz(); f(this); secim() } }; row.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, a.dp(42)).apply { marginEnd = a.dp(2) })
            boyanan += { val o = on(); v.background = if (o) KartPage.round(a, 12, Look.accent, 0) else null; v.setTextColor(if (o) Look.bg else Look.fg) } }
        fun st(t: String, vararg sp: Any) = SpannableStringBuilder(t).apply { for (x in sp) setSpan(x, 0, length, 0) }
        tus("↶", "Geri al") { geri(false) }; tus("↷", "İleri al") { geri(true) }
        tus(st("K", StyleSpan(Typeface.BOLD)), "Kalın", { acik("k") != null }) { bicim("k") }; tus(st("E", StyleSpan(Typeface.ITALIC)), "Eğik", { acik("i") != null }) { bicim("i") }; tus(st("A", UnderlineSpan()), "Altı çizili", { acik("u") != null }) { bicim("u") }
        tus("Başlık", "Başlık", { acik("b") != null }) { bicim("b") }
        val renk = object : View(a) { private val q = Paint(Paint.ANTI_ALIAS_FLAG); override fun onDraw(c: Canvas) { q.style = Paint.Style.FILL; q.color = Boards.penColor(acik("r") ?: 0, b.paper); c.drawCircle(width / 2f, height / 2f, a.dp(11).toFloat(), q); q.style = Paint.Style.STROKE; q.strokeWidth = a.dp(2).toFloat(); q.color = Look.dim; c.drawCircle(width / 2f, height / 2f, a.dp(11).toFloat(), q) } }.apply { contentDescription = Dil.c("Yazı rengi"); setOnClickListener { v -> a.buzz(); renkSec(v) { bicim("r", it) } } }
        row.addView(renk, LinearLayout.LayoutParams(a.dp(42), a.dp(42))); boyanan += { renk.invalidate() }
        tus("•", "Madde işareti") { madde() }; tus("Ortala", "Ortala", { acik("h") == 1 }) { bicim("h", if (acik("h") == 1) 0 else 1) }
        secim = { boyanan.forEach { it() } }; secim()
        return LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; isClickable = true; contentDescription = Dil.c("Yazı biçimi"); background = KartPage.round(a, 18, Look.card, Look.cardStroke)
            addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(a.dp(24)); addView(row) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(a.label("Bitti", 16f, Look.accent).apply { contentDescription = Dil.c("Yazmayı bitir"); gravity = Gravity.CENTER; minHeight = a.dp(44); setPadding(a.dp(12), 0, a.dp(16), 0); setOnClickListener { a.buzz(); bitti() } }) } }
}
