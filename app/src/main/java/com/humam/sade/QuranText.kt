package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.text.Normalizer
import java.util.Locale

/**
 * Metin Kur'an: Arapça (Türkiye mushafı yazımı, M. Abay) + Türkçe meal (Elmalılı, sadeleştirilmiş).
 * Veri uygulamanın içinde (assets/quran): ar.txt / tr.txt her satır bir ayet, sırayla 6236 satır.
 */
object Quran {
    class Sure(val no: Int, val name: String, val arName: String, val count: Int, val start: Int) {
        /** Seçili dildeki adı (kayıtlarda hep Türkçe [name] durur) */
        val ad: String get() = adlar?.getOrNull(no - 1) ?: name
    }
    /** Başka dildeki sûre adları ve mealin kaynağı; Türkçede null */
    @Volatile private var adlar: List<String>? = null; @Volatile private var adDil = "tr"
    var mealAd: String = ""; private set
    private fun adYukle(c: Context) { if (adDil != Dil.kod) { adlar = Dil.satirlar(c, "sure.txt")?.map { it.split("\t")[1] }; adDil = Dil.kod } }
    private fun mealYukle(c: Context) {
        val m = Dil.satirlar(c, "meal.txt")?.takeIf { it.size == ar.size }
        mealAd = if (m == null) "" else Dil.dosya(c, "meal.txt")!!.bufferedReader().use { it.readLine() }.removePrefix("#").trim()
        tr = (m ?: c.assets.open("quran/tr.txt").bufferedReader(Charsets.UTF_8).use { r -> r.readLines().filter { it.isNotEmpty() } }).toTypedArray()
        trPlain = Array(tr.size) { plainTr(tr[it]) }
    }
    /** Dil değişince: yüklüyse meal ve sûre adları da değişir */
    fun dilDegisti(c: Context) { synchronized(lock) { if (suresOrNull != null) adYukle(c); if (ready) mealYukle(c) } }
    private fun sadeAd(s: String) = plainTr(s).filter { it in 'a'..'z' }
    /** Adından sûre: Türkçe ya da seçili dildeki adı ("bakara", "al-baqarah", "baqarah") */
    fun sureBul(q: String): Sure? { val k = sadeAd(q); if (k.isEmpty()) return null
        return sures.firstOrNull { sadeAd(it.name) == k } ?: if (adlar == null) null else sures.firstOrNull { sadeAd(it.ad) == k || sadeAd(it.ad.substringAfter('-')) == k } }

    @Volatile var ready = false; private set
    /**
     * Sure listesi küçük (114 satır): ağır metinler yüklenmeden de ilk ihtiyaçta hemen okunur.
     * (Soğuk açılışta ezber satırı Kur'an yüklenmeden çiziliyordu → çökme, 1.1.53)
     */
    @Volatile private var suresOrNull: List<Sure>? = null
    val sures: List<Sure> get() = suresOrNull ?: loadIndex()
    private fun parseSures(lines: List<String>): List<Sure> { var st = 0
        return lines.map { l -> val p = l.split("\t"); Sure(p[0].toInt(), p[1], p[2], p[3].toInt(), st).also { st += it.count } } }
    private fun loadIndex(): List<Sure> = synchronized(lock) {
        suresOrNull ?: parseSures(Db.appCtx.assets.open("quran/sure.txt").bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotEmpty() })
            .also { suresOrNull = it; adYukle(Db.appCtx) }
    }
    /** Test için: soğuk açılışı taklit eder */
    internal fun resetForTest() = synchronized(lock) { ready = false; suresOrNull = null }
    lateinit var ar: Array<String>; private set
    lateinit var tr: Array<String>; private set
    private lateinit var arPlain: Array<String>
    private lateinit var trPlain: Array<String>
    /** Sayfa başları (genel ayet sırası); pageStart[0] = 1. sayfa. Türkiye mushafı sayfa düzeni (M. Abay) */
    lateinit var pageStart: IntArray; private set
    val pages get() = pageStart.size
    var font: Typeface? = null; private set

    /** Cüz başları (sure, ayet) */
    private val JUZ = arrayOf(1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
        9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56,
        29 to 46, 33 to 31, 36 to 28, 39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1)
    private lateinit var juzStart: IntArray

    private val lock = Any()
    fun load(ctx: Context) {
        if (ready) return
        synchronized(lock) {
            if (ready) return
            val am = ctx.assets
            fun lines(f: String) = am.open("quran/$f").bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotEmpty() }
            if (suresOrNull == null) suresOrNull = parseSures(lines("sure.txt")); adYukle(ctx)
            ar = lines("ar.txt").toTypedArray()
            arPlain = Array(ar.size) { plainAr(ar[it]) }
            mealYukle(ctx)
            pageStart = lines("page.txt").map { it.trim().toInt() }.toIntArray()
            juzStart = IntArray(JUZ.size) { g(JUZ[it].first, JUZ[it].second) }
            font = runCatching { Typeface.createFromAsset(am, "quran/AmiriQuran.ttf") }.getOrNull()
            ready = true
        }
    }

    /** Genel ayet sırası (0..6235) */
    fun g(s: Int, a: Int): Int = sures[s - 1].start + a - 1
    fun sureOf(g: Int): Sure { var lo = 0; var hi = sures.size - 1
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (sures[m].start <= g) lo = m else hi = m - 1 }
        return sures[lo] }
    fun ref(g: Int): String { val s = sureOf(g); return "${s.name} ${g - s.start + 1}" }
    fun juz(g: Int): Int { var j = 0; while (j + 1 < juzStart.size && juzStart[j + 1] <= g) j++; return j + 1 }

    /** Ayetin bulunduğu mushaf sayfası (1'den) */
    fun page(g: Int): Int { var lo = 0; var hi = pageStart.size - 1
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (pageStart[m] <= g) lo = m else hi = m - 1 }
        return lo + 1 }
    fun pageFirst(p: Int): Int = pageStart[(p - 1).coerceIn(0, pageStart.size - 1)]
    fun pageLast(p: Int): Int = if (p >= pageStart.size) ar.size - 1 else pageStart[p] - 1

    fun arDigits(n: Int): String = n.toString().map { '٠' + (it - '0') }.joinToString("")

    private fun plainAr(s: String): String = buildString {
        for (c in s) {
            if (c in 'ً'..'ٟ' || c == 'ٰ' || c in 'ۖ'..'ۭ' || c == 'ـ') continue
            append(when (c) { 'أ', 'إ', 'آ', 'ٱ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; else -> c })
        }
    }
    fun plainTr(s: String): String = Normalizer.normalize(s.lowercase(Locale("tr")), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace('ı', 'i').replace("’", "'")

    class Hit(val g: Int)

    /** "2:255", "bakara 255", "bakara" → doğrudan yer; yoksa mealde ve Arapçada arar */
    fun parseRef(q: String): Int? {
        val t = plainTr(q.trim())
        Regex("^(s|sayfa|sf)\\.?\\s*(\\d{1,3})$").find(t)?.let { m -> return pageFirst(m.groupValues[2].toInt().coerceIn(1, pages)) }
        Regex("^(\\d{1,3})\\s*[:/. ]\\s*(\\d{1,3})$").find(t)?.let { m ->
            val s = m.groupValues[1].toInt(); val a = m.groupValues[2].toInt()
            if (s in 1..114 && a in 1..sures[s - 1].count) return g(s, a)
        }
        val m = Regex("^([a-z' -]+?)\\s*(\\d{1,3})?$").find(t) ?: return null
        val su = sureBul(m.groupValues[1]) ?: return null
        val a = m.groupValues[2].toIntOrNull() ?: 1
        return g(su.no, a.coerceIn(1, su.count))
    }

    fun search(q: String, max: Int = 300): List<Int> {
        val out = ArrayList<Int>()
        val arabic = q.any { it in '؀'..'ۿ' }
        val key = if (arabic) plainAr(q.trim()) else plainTr(q.trim())
        if (key.length < 2) return out
        val src = if (arabic) arPlain else trPlain
        for (i in src.indices) if (src[i].contains(key)) { out += i; if (out.size >= max) break }
        return out
    }
}

/** Sayfa çevirme: yatay kaydırmayı yakalar; dikey kaydırma ve dokunmalar içerideki görünümlere kalır */
class SwipeFrame(ctx: Context) : FrameLayout(ctx) {
    var onSwipe: ((Int) -> Unit)? = null
    private var x0 = 0f; private var y0 = 0f; private var swiping = false
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop

    override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; swiping = false }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0; val dy = e.y - y0
                if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.5f) { swiping = true; return true }
            }
        }
        return false
    }

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; swiping = false }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0
                if (!swiping && Math.abs(dx) > slop * 2) swiping = true
                if (swiping) getChildAt(0)?.translationX = dx * 0.35f
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val dx = e.x - x0
                getChildAt(0)?.animate()?.translationX(0f)?.setDuration(120)?.start()
                if (swiping && e.actionMasked == android.view.MotionEvent.ACTION_UP && Math.abs(dx) > width / 6f) onSwipe?.invoke(if (dx > 0) 1 else -1)
                swiping = false
            }
        }
        return true
    }
}

/**
 * Kur'an sayfası (metin). Üç görünüm, üçü de mushaf sayfası sayfa:
 *  0 Mushaf: sayfa sabit bir resim gibi çizilir (ekran dönse de yazı akmaz); iki parmakla yakınlaşır, sürükleyerek gezilir
 *  1 Mealli: sayfadaki ayetler, Arapça ve altında Türkçe
 *  2 Meal: sayfadaki ayetlerin sadece Türkçesi
 * Ayete uzun bas: meali ve işlemler. Sayfa yalnızca oklarla çevrilir. Okunan sayfa otomatik sayılmaz: ayraç ileri taşınınca sorulur.
 */
class QuranText(private val a: Activity, private val toPdf: () -> Unit) {

    companion object {
        /** Ezberden ya da başka yerden gelince açılacak ayet (genel sıra) */
        var jumpTo = -1
        /** Ahiret Yolum'dan "kaldığın yerden oku": görünüm (0 mushaf, 2 meal) ve ayraç sayfası */
        var openMode = -1
        /** "Devam et": ayraç değil, bırakılan sayfa */
        var openPage = -1
        private const val POS = "qtPage"
        /** Serbest ayraç renkleri; Kur'an yeşil, meal turuncu */
        val C_KURAN = Color.rgb(46, 160, 90); val C_MEAL = Color.rgb(235, 140, 40)
        val C_FREE = intArrayOf(Color.rgb(60, 120, 220), Color.rgb(210, 60, 70), Color.rgb(150, 80, 200))
        val MODES = listOf("Mushaf · Arapça sayfa", "Mealli · Arapça ve altında Türkçe", "Meal · sadece Türkçe")
        val MODE_SHORT = listOf("Mushaf", "Mealli", "Meal")
        val BGS = listOf("Krem", "Siyah", "Uygulamanın teması")
        const val BESMELE = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحٖيمِ"
        /** Mushaf sayfası resmi: sabit genişlik (piksel) */
        private const val PW = 1440
    }

    val view = FrameLayout(a)
    private val ui = Handler(Looper.getMainLooper())
    private var curPage = 1
    private var body: FrameLayout? = null
    private var list: ListView? = null
    private var zoom: ZoomView? = null
    private var pageContent: LinearLayout? = null
    private var titleTv: TextView? = null
    private var footTv: TextView? = null
    private var results: List<Int>? = null      // arama sonucu gösteriliyorsa
    private var lastQuery = ""
    /** Liste satırları: ayet (genel sıra) ya da -sureNo (sure başlığı) */
    private var items: List<Int> = emptyList()

    private var mode: Int
        get() = Db.flagInt("qtMode").coerceIn(0, 2)
        set(v) = Db.setFlagInt("qtMode", v)
    /** 1 krem, 2 siyah, 3 tema; ilk açılışta temaya göre krem/siyah */
    private var bgMode: Int
        get() = Db.flagInt("qtBg").takeIf { it in 1..3 }?.minus(1) ?: if (Look.light) 0 else 1
        set(v) = Db.setFlagInt("qtBg", v + 1)
    /** Mealli görünümde Arapça yazı (sp) */
    private var arSize: Int
        get() = Db.flagInt("qtSize").takeIf { it > 0 } ?: 26
        set(v) = Db.setFlagInt("qtSize", v)
    /** Mushaf sayfasında yazı (sayfa resminde piksel); büyüdükçe sayfa uzar */
    private var mPx: Int
        get() = Db.flagInt("qtPx").takeIf { it > 0 } ?: 62
        set(v) = Db.setFlagInt("qtPx", v)

    /** Meal yazısı (sp) */
    private var mealSize: Int
        get() = Db.flagInt("qtMeal").takeIf { it > 0 } ?: 17
        set(v) = Db.setFlagInt("qtMeal", v)
    /** Tam ekran okuma: üst ve alt çubuk ile sistem çubukları gizli */
    private var full = false

    private var cBg = 0; private var cFg = 0; private var cSub = 0; private var cAcc = 0; private var cHl = 0
    /** Ezberdeki ayetler: numarası yeşil (Ahiret Yolum › Ezber ile aynı liste) */
    private var ezSet: Set<Int> = emptySet()
    private val cEz = Color.rgb(46, 150, 90)
    private fun palette() {
        when (bgMode) {
            0 -> { cBg = Color.rgb(246, 238, 218); cFg = Color.rgb(38, 30, 20); cSub = Color.rgb(112, 96, 72); cAcc = Color.rgb(150, 100, 40); cHl = Color.rgb(234, 214, 166) }
            1 -> { cBg = Color.BLACK; cFg = Color.rgb(236, 228, 210); cSub = Color.rgb(150, 142, 126); cAcc = Color.rgb(204, 166, 98); cHl = Color.rgb(58, 48, 26) }
            else -> { cBg = Look.bg; cFg = Look.fg; cSub = Look.gray; cAcc = Look.accent; cHl = Color.argb(70, Color.red(Look.accent), Color.green(Look.accent), Color.blue(Look.accent)) }
        }
    }

    /** Ana ekranın sayfa kaydırmasını burada tut (sayfa çevirme/yakınlaştırma); ekranın kenarından kaydırma ana ekrana kalır */
    fun holdsTouch(rawX: Float): Boolean {
        if (!Quran.ready || body == null || results != null) return false
        return (zoom?.scaleNow ?: 1f) > 1.02f
    }

    init {
        view.addView(a.label("Kur'an yükleniyor…", 15f, Look.gray).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
        Thread { Quran.load(a); ui.post { start() } }.start()
    }

    private fun start() {
        if (openMode >= 0) { mode = openMode; openMode = -1 }
        build()
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; go(j); return }
        if (openPage > 0) { val p = openPage; openPage = -1; showPage(p.coerceIn(1, Quran.pages)); return }
        // açılışta hatimde kaldığın yer (görünüme göre Kur'an ya da meal ayracı)
        val bm = ayrac(mode == 2)
        showPage((if (bm > 0) bm else Db.flagInt(POS).takeIf { it > 0 } ?: legacyPage()).coerceIn(1, Quran.pages))
    }

    /** Eski sürümde kayıtlı "sure:ayet" yeri */
    private fun legacyPage(): Int {
        val p = Db.flagStr("qtPos").split(":").mapNotNull { it.toIntOrNull() }
        return if (p.size == 2 && p[0] in 1..114) runCatching { Quran.page(Quran.g(p[0], p[1])) }.getOrDefault(1) else 1
    }

    /** Dışarıdan (ezber) gelen atlama */
    fun refresh() {
        if (!Quran.ready || body == null) return
        if (openMode >= 0) {
            mode = openMode; openMode = -1; build()
            if (openPage > 0) { val p = openPage; openPage = -1; showPage(p.coerceIn(1, Quran.pages)); return }
            val bm = ayrac(mode == 2); showPage(if (bm > 0) bm else curPage); return
        }
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; go(j) }
    }

    // ================================================================ ayraçlar

    /** Kur'an/meal ayracının sayfası (0: yok). Ahiret Yolum'daki hatim sayfasıyla aynıdır. */
    private fun ayrac(meal: Boolean): Int = Yol.num(if (meal) "hatimMPage" else "hatimPage", 0)

    private class Free(val p: Int, val name: String)
    private fun frees(): MutableList<Free> = runCatching {
        val arr = org.json.JSONArray(Db.flagStr("qtFree").ifEmpty { "[]" })
        (0 until arr.length()).map { arr.getJSONObject(it) }.map { Free(it.optInt("p"), it.optString("n")) }.toMutableList()
    }.getOrDefault(mutableListOf())
    private fun saveFrees(l: List<Free>) {
        val arr = org.json.JSONArray(); l.forEach { arr.put(org.json.JSONObject().put("p", it.p).put("n", it.name)) }
        Db.setFlagStr("qtFree", arr.toString())
    }

    /** Bu sayfadaki ayraçların renkleri */
    private fun ribbons(p: Int): List<Int> {
        val out = ArrayList<Int>()
        if (ayrac(false) == p) out += C_KURAN
        if (ayrac(true) == p) out += C_MEAL
        frees().forEachIndexed { i, f -> if (f.p == p) out += C_FREE[i % C_FREE.size] }
        return out
    }

    /** Sayfanın sağ üst köşesinde renkli kurdeleler */
    private fun ribbonView(p: Int): View? {
        val cols = ribbons(p)
        if (cols.isEmpty()) return null
        return object : View(a) {
            val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: android.graphics.Canvas) {
                val w = a.dp(14).toFloat(); val h = a.dp(40).toFloat(); val gap = a.dp(4).toFloat()
                cols.forEachIndexed { i, col ->
                    val x = width - (i + 1) * (w + gap)
                    pt.color = col
                    val path = android.graphics.Path().apply {
                        moveTo(x, 0f); lineTo(x + w, 0f); lineTo(x + w, h); lineTo(x + w / 2, h - w / 2); lineTo(x, h); close()
                    }
                    c.drawPath(path, pt)
                }
            }
        }.apply { layoutParams = FrameLayout.LayoutParams(a.dp(120), a.dp(44), Gravity.TOP or Gravity.END).apply { rightMargin = a.dp(10) } }
    }

    private fun ayracMenu() {
        val p = curPage
        val km = ayrac(false); val mm = ayrac(true)
        val fl = frees()
        val here = fl.indexOfFirst { it.p == p }
        val opts = ArrayList<Pair<String, () -> Unit>>()
        val kOpt = ("● Kur'an ayracını buraya koy" + (if (km > 0) "  (şu an s.$km)" else "")) to { moveAyrac(false) }
        val mOpt = ("● Meal ayracını buraya koy" + (if (mm > 0) "  (şu an s.$mm)" else "")) to { moveAyrac(true) }
        if (mode == 2) { opts += mOpt; opts += kOpt } else { opts += kOpt; opts += mOpt }
        if (here >= 0) opts += "Serbest ayracı kaldır: ${fl[here].name.ifEmpty { "s.$p" }}" to { fl.removeAt(here); saveFrees(fl); showPage(p) }
        else if (fl.size < 3) opts += "Serbest ayraç ekle (ezber, tefsir…)" to {
            a.ask("Ayraç adı (boş bırakabilirsin)", "") { n -> fl += Free(p, n.take(24)); saveFrees(fl); a.toast("Ayraç kondu"); showPage(p) }
        }
        else opts += "Serbest ayraçlar dolu (3) · birini kaldır" to { gotoMenu() }
        opts += "Ayraçlara git" to { gotoMenu() }
        a.choose("Ayraç · sayfa $p", opts.map { it.first }) { opts[it].second() }
    }

    /** Ayracı bu sayfaya taşı; ileri gidildiyse okunan sayfa sayısı sayaçla onaylanır */
    private fun moveAyrac(meal: Boolean) {
        val p = curPage
        val old = ayrac(meal)
        val name = if (meal) "Meal" else "Kur'an"
        if (p <= old) {
            Yol.setAyrac(meal, p, 0); a.toast("$name ayracı s.$p · geri alındığı için sayılmadı"); showPage(p); return
        }
        val sug = (p - old).coerceIn(1, 100)
        val last = p >= Quran.pages
        a.stepper("$name ayracı: " + (if (old > 0) "s.$old → " else "") + "s.$p", "Bugün kaç sayfa okudun? Hatim ve Ahiret Yolum'a eklenir.", sug, 0, 200, "Kaydet") { n ->
            val done = Yol.setAyrac(meal, if (last) Yol.HATIM else p, n)
            a.toast(if (done) "$name hatmi tamamlandı. Allah kabul etsin." else "$name: bugün ${Yol.day().optInt(if (meal) "meal" else "kuran")} sayfa")
            showPage(p)
        }
    }

    private fun gotoMenu() {
        val opts = ArrayList<Pair<String, () -> Unit>>()
        ayrac(false).takeIf { it > 0 }?.let { opts += "● Kur'an ayracı · s.$it" to { showPage(it) } }
        ayrac(true).takeIf { it > 0 }?.let { opts += "● Meal ayracı · s.$it" to { showPage(it) } }
        val fl = frees()
        fl.forEachIndexed { i, f -> opts += "● ${f.name.ifEmpty { "Ayraç ${i + 1}" }} · s.${f.p}" to { showPage(f.p) } }
        // ezberler: her biri bir ayraç gibi (yeni ezber eklenince kendiliğinden)
        for (e in Yol.ezberler()) EzberUi.range(e)?.let { r -> opts += "◆ Ezber: ${e.name} · s.${Quran.page(r.first)}" to { go(r.first) } }
        if (opts.isEmpty()) { a.toast("Henüz ayraç yok"); return }
        a.choose("Ayraçlar", opts.map { it.first }) { opts[it].second() }
    }

    // ================================================================ kurulum

    private fun build() {
        palette()
        view.removeAllViews()
        view.setBackgroundColor(cBg)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(16), a.dp(30), a.dp(8), 0) }
        titleTv = a.label("", 17f, cFg).apply {
            typeface = Typeface.create(Look.font, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); if (results != null) showPage(curPage) else sureList() }
        }
        bar.addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f))
        // hızlı ayarlar: yazı küçült/büyüt, gece/gündüz zemini, tam ekran (Ara ⋯ menüsünde)
        fun tool(t: String, size: Float, c: Int, f: () -> Unit) = bar.addView(a.label(t, size, c).apply {
            gravity = Gravity.CENTER; setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); f() }
        })
        tool("A−", 14f, cSub) { size(-1) }
        tool("A+", 17f, cSub) { size(+1) }
        tool(when (bgMode) { 0 -> "☀"; 1 -> "☾"; else -> "◐" }, 18f, cAcc) { bgMode = (bgMode + 1) % 3; a.toast("Zemin: ${BGS[bgMode]}"); rebuild() }
        tool("⛶", 18f, cSub) { setFull(true) }
        bar.addView(a.label(MODE_SHORT[mode], 15f, cAcc).apply { setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); viewMenu() } })
        bar.addView(a.label("⋯", 20f, cSub).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        val b = FrameLayout(a)
        body = b; list = null; zoom = null
        root.addView(b, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(6), 0, a.dp(6), a.dp(6)) }
        // mushaf sağdan sola: sonraki solda
        fun arrow(t: String, dir: Int) = a.label(t, 34f, cAcc).apply {
            gravity = Gravity.CENTER; setPadding(a.dp(22), a.dp(2), a.dp(22), a.dp(6))
            setOnClickListener { a.buzz(); step(dir) }
            setOnLongClickListener { a.buzz(); step(dir * 10); true }
        }
        foot.addView(arrow("‹", 1))
        footTv = a.label("", 14f, cFg).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { a.buzz(); askGo() } }
        foot.addView(footTv, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(a.label("Ayraç", 15f, cAcc).apply { setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10)); setOnClickListener { a.buzz(); ayracMenu() } })
        foot.addView(arrow("›", -1))
        root.addView(foot)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
        if (full) {
            bar.visibility = View.GONE; foot.visibility = View.GONE
            // sayfa çevirme: sol kenar sonraki, sağ kenar önceki (mushaf sağdan sola)
            fun edge(g: Int, dir: Int) = view.addView(View(a).apply { setOnClickListener { a.buzz(); step(dir) } },
                FrameLayout.LayoutParams(a.dp(56), -1, g).apply { topMargin = a.dp(70) })
            edge(Gravity.START, 1); edge(Gravity.END, -1)
            // tam ekrandan çıkış: köşede küçük düğme
            view.addView(a.label("✕", 16f, cSub).apply {
                gravity = Gravity.CENTER; alpha = 0.7f
                background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Color.argb(90, Color.red(cBg) / 2, Color.green(cBg) / 2, Color.blue(cBg) / 2)) }
                setOnClickListener { a.buzz(); setFull(false) }
            }, FrameLayout.LayoutParams(a.dp(40), a.dp(40), Gravity.TOP or Gravity.END).apply { topMargin = a.dp(14); rightMargin = a.dp(14) })
        }
    }

    /** Yazı büyüklüğü bir basamak: görünüme göre mushaf sayfası, Arapça ya da meal */
    private fun size(d: Int) {
        when (mode) {
            0 -> mPx = (mPx + d * 6).coerceIn(44, 104)
            1 -> arSize = (arSize + d * 2).coerceIn(18, 46)
            else -> mealSize = (mealSize + d).coerceIn(13, 26)
        }
        rebuild()
    }

    private fun setFull(on: Boolean) {
        full = on
        TamEkran.set(a, on)
        if (on) a.toast("Tam ekran: sol kenara dokun sonraki, sağ kenara önceki sayfa; çıkmak için köşedeki ✕")
        rebuild()
    }

    /** Sayfadan ayrılınca tam ekran kapanır (ana ekranda sistem çubukları gizli kalmasın) */
    fun exitFull(): Boolean { if (!full) return false; setFull(false); return true }
    /** Yarıda bırakılan yer: görünüm ve sayfa */
    fun yer(): Pair<Int, Int>? = if (Quran.ready && body != null) mode to curPage else null

    private fun step(dir: Int) {
        if (results != null) return
        val p = (curPage + dir).coerceIn(1, Quran.pages)
        if (p != curPage) showPage(p)
    }

    private fun rebuild() { val r = results; build(); if (r != null) showResults(lastQuery, r) else showPage(curPage) }

    /** Ayete git: bulunduğu sayfa açılır, ayet kısa süre vurgulanır */
    private fun go(g: Int) { val gg = g.coerceIn(0, Quran.ar.size - 1); showPage(Quran.page(gg), gg) }

    private fun showPage(p: Int, mark: Int = -1) {
        ezSet = runCatching { EzberUi.ayetSet() }.getOrDefault(emptySet())
        results = null
        curPage = p
        Db.setFlagInt(POS, p)
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        val s0 = Quran.sureOf(g0); val s1 = Quran.sureOf(g1)
        titleTv?.text = s0.ad + (if (s1.no != s0.no) " – ${s1.ad}" else "") + "  ▾"
        val rb = ribbons(p)
        val ft = android.text.SpannableStringBuilder(Dil.t("s.$p · cüz ${Quran.juz(g0)}"))
        for (col in rb) { val i0 = ft.length; ft.append("  ●"); ft.setSpan(android.text.style.ForegroundColorSpan(col), i0, ft.length, 0) }
        footTv?.text = ft
        if (mode == 0) showMushaf(p, mark) else showList(p, mark)
        ribbonView(p)?.let { body?.addView(it) }
        view.removeCallbacks(okudu); view.postDelayed(okudu, 20_000L)
    }
    /** Sayfada yirmi saniye duran ayet okumuş sayılır: o gün bahçe için dolu gündür (sayfa hedefine eklenmez) */
    private val okudu = Runnable { val r = android.graphics.Rect(); if (view.isShown && view.hasWindowFocus() && view.getGlobalVisibleRect(r) && r.width() > view.width / 2 && !Yol.day().optBoolean("ayet")) Yol.edit { it.put("ayet", true) } }

    // ================================================================ mushaf: sabit sayfa resmi

    private fun pageView(p: Int, hl: Int): LinearLayout {
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        val px = mPx.toFloat()
        val unit = android.util.TypedValue.COMPLEX_UNIT_PX
        val content = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(70, 50, 70, 40); gravity = Gravity.CENTER_VERTICAL }
        content.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(MetinView(a).apply { text = "cüz ${Quran.juz(g0)}"; setTextSize(unit, px * 0.42f); setTextColor(cSub) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(MetinView(a).apply { text = Quran.sureOf(g0).ad; setTextSize(unit, px * 0.42f); setTextColor(cSub) })
            setPadding(0, 0, 0, 16)
        })
        var g = g0
        while (g <= g1) {
            val s = Quran.sureOf(g)
            if (g == s.start) {
                content.addView(MetinView(a).apply {
                    text = "سُورَةُ ${s.arName}"; setTextSize(unit, px * 0.95f); setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                    setPadding(20, 4, 20, 14)
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 18f; setStroke(3, cAcc); setColor(cHl) }
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14; bottomMargin = 4 })
                if (s.no != 1 && s.no != 9) content.addView(MetinView(a).apply {
                    text = BESMELE; setTextSize(unit, px); setTextColor(cFg); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                })
            }
            val end = minOf(g1, s.start + s.count - 1)
            content.addView(arTv().apply { setTextSize(unit, px); setLineSpacing(0f, 1.12f); fillFlow(this, g, end, hl) })
            g = end + 1
        }
        content.addView(MetinView(a).apply { text = Quran.arDigits(p); setTextSize(unit, px * 0.5f); setTextColor(cSub); gravity = Gravity.CENTER; setPadding(0, 18, 0, 0) })
        val minH = (PW * 1.45f).toInt()
        content.measure(View.MeasureSpec.makeMeasureSpec(PW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val h = maxOf(content.measuredHeight, minH)
        content.measure(View.MeasureSpec.makeMeasureSpec(PW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        content.layout(0, 0, PW, h)
        return content
    }

    private fun drawPage(content: View): android.graphics.Bitmap? = runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(content.width, content.height, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(cBg)
        // çift çizgili sayfa çerçevesi
        val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; color = cAcc }
        pt.strokeWidth = 4f; c.drawRoundRect(24f, 20f, content.width - 24f, content.height - 20f, 22f, 22f, pt)
        pt.strokeWidth = 1.5f; c.drawRoundRect(38f, 34f, content.width - 38f, content.height - 34f, 16f, 16f, pt)
        content.draw(c)
        bmp
    }.getOrNull()

    private fun showMushaf(p: Int, mark: Int) {
        val b = body ?: return
        list = null
        b.removeAllViews()
        val zv = (zoom ?: ZoomView(a).also { z ->
            zoom = z
            // sayfa yalnızca alttaki oklarla çevrilir; kaydırma ana ekranın
            z.onLongAt = { x, y -> pageAyetAt(x, y)?.let { g -> a.buzz(); markAyet(g); ayetSheet(g) { markAyet(-1) } } }
        }).also { b.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        val content = pageView(p, mark)
        pageContent = content
        zv.setBitmap(drawPage(content))
        if (mark >= 0) ui.postDelayed({ if (curPage == p && mode == 0) markAyet(-1) }, 2500)
    }

    /** Sayfa resmindeki ayeti vurgula (-1: vurguyu kaldır); yakınlaştırma korunur */
    private fun markAyet(g: Int) {
        val z = zoom ?: return
        val content = pageView(curPage, g)
        pageContent = content
        drawPage(content)?.let { z.swapBitmap(it) }
    }

    private fun pageAyetAt(x: Float, y: Float): Int? {
        val c = pageContent ?: return null
        for (i in 0 until c.childCount) {
            val tv = c.getChildAt(i) as? TextView ?: continue
            val f = tv.tag as? Flow ?: continue
            if (y < tv.top || y > tv.bottom) continue
            val off = tv.getOffsetForPosition(x - tv.left, y - tv.top)
            for (k in f.starts.indices) if (off <= f.ends[k]) return f.first + k
            return f.first + f.starts.size - 1
        }
        return null
    }

    private fun arTv(): TextView = MetinView(a).apply {
        textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.RIGHT; setTextColor(cFg)
        justificationMode = android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
        Quran.font?.let { typeface = it }
    }

    private class Flow(val first: Int, val starts: IntArray, val ends: IntArray)

    private fun fillFlow(tv: TextView, g0: Int, g1: Int, hl: Int = -1) {
        val sb = android.text.SpannableStringBuilder()
        val n = g1 - g0 + 1
        val starts = IntArray(n); val ends = IntArray(n)
        val s = Quran.sureOf(g0)
        for (i in 0 until n) {
            val g = g0 + i
            starts[i] = sb.length
            sb.append(Quran.ar[g]).append(" ")
            val m0 = sb.length
            sb.append("﴿${Quran.arDigits(g - s.start + 1)}﴾")
            sb.setSpan(android.text.style.ForegroundColorSpan(if (g in ezSet) cEz else cAcc), m0, sb.length, 0)
            ends[i] = sb.length
            if (g == hl) sb.setSpan(android.text.style.BackgroundColorSpan(cHl), starts[i], ends[i], 0)
            if (i < n - 1) sb.append(" ")
        }
        tv.text = sb
        tv.tag = Flow(g0, starts, ends)
    }

    // ================================================================ mealli / meal: sayfadaki ayetler

    private fun ensureList(): ListView {
        list?.let { return it }
        val lv = ListView(a).apply { divider = null; isVerticalScrollBarEnabled = false; selector = android.graphics.drawable.ColorDrawable(0); cacheColorHint = cBg }
        zoom = null; pageContent = null
        list = lv
        body?.removeAllViews(); body?.addView(lv, FrameLayout.LayoutParams(-1, -1))
        return lv
    }

    private var markG = -1
    private fun showList(p: Int, mark: Int) {
        list?.let { lv -> if (lv.parent == null) list = null }
        body?.removeAllViews(); list = null
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        val out = ArrayList<Int>()
        for (g in g0..g1) { val s = Quran.sureOf(g); if (g == s.start) out += -s.no; out += g }
        items = out
        markG = mark
        val lv = ensureList()
        lv.adapter = Adapter()
        lv.setSelection(if (mark >= 0) out.indexOf(mark).coerceAtLeast(0) else 0)
        if (mark >= 0) ui.postDelayed({ if (markG == mark) { markG = -1; notifyList() } }, 2500)
    }

    private fun notifyList() { (list?.adapter as? BaseAdapter)?.notifyDataSetChanged() }

    private fun showResults(q: String, hits: List<Int>) {
        results = hits
        val lv = ensureList()
        lv.adapter = Adapter()
        titleTv?.text = "‹ “$q” · ${hits.size}${if (hits.size >= 300) "+" else ""} sonuç"
        footTv?.text = "Sonuca dokun: o sayfaya git"
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount(): Int = results?.size ?: (items.size + 1)
        override fun getItem(p: Int): Any = p
        override fun getItemId(p: Int): Long = p.toLong()
        override fun getViewTypeCount(): Int = 4
        override fun getItemViewType(p: Int): Int = when {
            results != null -> 1
            p == items.size -> 3          // sayfa sonu
            items[p] < 0 -> 0             // sure başı
            mode == 2 -> 2
            else -> 1
        }
        override fun getView(p: Int, cv: View?, parent: ViewGroup): View = when (getItemViewType(p)) {
            0 -> sureHeader(-items[p])
            3 -> a.label("— ${Quran.arDigits(curPage)} · sayfa $curPage —", 12f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(14), 0, a.dp(30)) }
            2 -> ((cv as? TextView) ?: mealView()).also { bindMeal(it, items[p]) }
            else -> ((cv as? LinearLayout) ?: newRow()).also { bind(it, results?.get(p) ?: items[p]) }
        }
    }

    private fun sureHeader(no: Int): View {
        val s = Quran.sures[no - 1]
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(6))
            addView(MetinView(a).apply {
                text = "سُورَةُ ${s.arName}"; textSize = 24f; setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(8))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(10).toFloat(); setStroke(a.dp(1), cAcc); setColor(cHl) }
            }, LinearLayout.LayoutParams(-1, -2))
            addView(a.label("${s.no}. ${s.ad} · ${s.count} ayet", 12f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(6), 0, 0) })
            if (s.no != 1 && s.no != 9) {
                if (mode == 2) addView(a.label("Rahmân ve Rahîm olan Allah'ın adıyla", 15f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, 0) })
                else addView(MetinView(a).apply { text = BESMELE; textSize = arSize.toFloat(); setTextColor(cFg); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }; setPadding(0, a.dp(10), 0, 0) })
            }
        }
    }

    private fun mealView(): TextView = a.label("", mealSize.toFloat(), cFg).apply { setLineSpacing(0f, 1.35f); setPadding(a.dp(20), a.dp(8), a.dp(20), a.dp(8)) }
    private fun bindMeal(tv: TextView, g: Int) {
        val n = g - Quran.sureOf(g).start + 1
        val sb = android.text.SpannableStringBuilder("$n  ")
        sb.setSpan(android.text.style.ForegroundColorSpan(if (g in ezSet) cEz else cAcc), 0, sb.length, 0)
        sb.setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, sb.length, 0)
        sb.append(Quran.tr[g])
        tv.text = sb; tv.setTextColor(cFg); tv.textSize = mealSize * Look.scale
        tv.setBackgroundColor(if (g == markG) cHl else 0)
        tv.setOnClickListener(null)
        tv.setOnLongClickListener { a.buzz(); tv.setBackgroundColor(cHl); ayetSheet(g) { tv.setBackgroundColor(0) }; true }
    }

    private fun newRow(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(a.dp(18), a.dp(10), a.dp(18), a.dp(14))
        addView(a.label("", 12f, cSub).apply { visibility = View.GONE })   // aramada yer bilgisi
        addView(arTv().apply { setLineSpacing(a.dp(2).toFloat(), 1.3f) })
        addView(a.label("", 15f, cSub).apply { setLineSpacing(0f, 1.3f); setPadding(0, a.dp(6), 0, 0) })
    }

    private fun bind(row: LinearLayout, g: Int) {
        val s = Quran.sureOf(g); val n = g - s.start + 1
        val loc = row.getChildAt(0) as TextView
        val arT = row.getChildAt(1) as TextView
        val trT = row.getChildAt(2) as TextView
        if (results != null) { loc.visibility = View.VISIBLE; loc.text = "${s.ad} $n · sayfa ${Quran.page(g)} · cüz ${Quran.juz(g)}" } else loc.visibility = View.GONE
        arT.textSize = arSize.toFloat()
        val sb = android.text.SpannableStringBuilder(Quran.ar[g]).append(" ")
        val m0 = sb.length
        sb.append("﴿${Quran.arDigits(n)}﴾")
        sb.setSpan(android.text.style.ForegroundColorSpan(if (g in ezSet) cEz else cAcc), m0, sb.length, 0)
        arT.text = sb
        trT.textSize = 15f * Look.scale
        trT.text = "$n. ${Quran.tr[g]}"
        row.setBackgroundColor(if (g == markG && results == null) cHl else 0)
        if (results != null) {
            row.setOnClickListener { a.buzz(); go(g) }
            row.setOnLongClickListener { a.buzz(); ayetSheet(g, null); true }
        } else {
            row.setOnClickListener(null)
            row.setOnLongClickListener { a.buzz(); row.setBackgroundColor(cHl); ayetSheet(g) { row.setBackgroundColor(0) }; true }
        }
    }

    // ================================================================ ayet penceresi

    /**
     * Ayete uzun basınca. Görünüme göre: Meal'de Arapça gösterilmez (istenirse açılır), Mushaf'ta meali gösterilir,
     * Mealli'de ikisi zaten ekranda. Öne çıkanlar: paylaş, kopyala, favori; sonra ezber, ayet aralığı, diğer görünüm.
     */
    private fun ayetSheet(g: Int, onClose: (() -> Unit)?) {
        val ref = Quran.ref(g)
        val d = android.app.Dialog(a)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                val r = a.dp(22).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f); setColor(cBg)
            }
        }
        col.addView(a.label("$ref  ·  sayfa ${Quran.page(g)} · cüz ${Quran.juz(g)}", 14f, cAcc))
        val showAr = results != null
        val bodyCol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val arTv = arTv().apply { text = Quran.ar[g]; textSize = minOf(arSize - 4, 24).toFloat(); setLineSpacing(a.dp(2).toFloat(), 1.3f); setPadding(0, a.dp(10), 0, 0); visibility = if (showAr) View.VISIBLE else View.GONE }
        when (mode) {
            0 -> bodyCol.addView(a.label(Quran.tr[g], 17f, cFg).apply { setLineSpacing(0f, 1.35f); setPadding(0, a.dp(10), 0, a.dp(2)) })
            2 -> bodyCol.addView(a.label(Quran.tr[g], 16f, cSub).apply { setLineSpacing(0f, 1.3f); maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, a.dp(8), 0, 0) })
        }
        bodyCol.addView(arTv)
        val scroll = android.widget.ScrollView(a).apply { addView(bodyCol) }
        col.addView(scroll, LinearLayout.LayoutParams(-1, -2))

        // ana işlemler: büyük
        val main = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(14), 0, 0) }
        fun big(t: String, f: () -> Unit) = main.addView(a.label(t, 16f, cFg).apply {
            gravity = Gravity.CENTER; setPadding(0, a.dp(13), 0, a.dp(13))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(14).toFloat(); setColor(cHl) }
            setOnClickListener { a.buzz(); d.dismiss(); f() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = a.dp(4); rightMargin = a.dp(4) })
        big("Paylaş") { shareMenu(g, g) }
        big("Kopyala") { copyMenu(g, g) }
        big("Favori") { Favs.addText("ayet", "${Quran.ar[g]}\n\n${Quran.tr[g]}", ref); a.toast("Favorilere eklendi"); a.offerFavOnHome() }
        col.addView(main)

        // ikincil: küçük
        val more = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(8), 0, 0) }
        fun small(t: String, keepOpen: Boolean = false, f: (TextView) -> Unit) = more.addView(a.label(t, 14f, cAcc).apply {
            gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, a.dp(10))
            setOnClickListener { a.buzz(); if (!keepOpen) d.dismiss(); f(this) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        small("Ezbere ekle") { addEzber(g) }
        small("Ayet aralığı") { rangeMenu(g) }
        if (mode == 2 && !showAr) small("Arapçası", keepOpen = true) { tv -> arTv.visibility = if (arTv.visibility == View.VISIBLE) View.GONE else View.VISIBLE; tv.text = if (arTv.visibility == View.VISIBLE) "Gizle" else "Arapçası" }
        if (mode != 0) small("Mushafta") { mode = 0; build(); go(g) }
        else small("Mealli") { mode = 1; build(); go(g) }
        col.addView(more)

        d.setContentView(col)
        d.setOnDismissListener { onClose?.invoke() }
        d.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            w.setLayout(-1, -2); w.setGravity(Gravity.BOTTOM)
            w.attributes = w.attributes.apply { dimAmount = 0.25f }
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        // uzun metinde düğmeler ekranın dışına düşmesin: metin alanı en çok ekranın %40'ı
        val maxBody = (a.resources.displayMetrics.heightPixels * 0.4).toInt()
        scroll.post { if (bodyCol.height > maxBody) scroll.layoutParams = scroll.layoutParams.apply { height = maxBody } }
        d.show()
    }

    // ---------------------------------------------------------------- paylaşım

    private fun rangeRef(g0: Int, g1: Int): String {
        val s = Quran.sureOf(g0); val a0 = g0 - s.start + 1; val a1 = g1 - s.start + 1
        return if (g1 > g0) "${s.name} $a0–$a1" else "${s.name} $a0"
    }

    /** ar/tr: hangi dil; birden çok ayette numaralar eklenir */
    private fun textOf(g0: Int, g1: Int, ar: Boolean, tr: Boolean): String {
        val s = Quran.sureOf(g0); val multi = g1 > g0
        val sb = StringBuilder()
        if (ar) { sb.append((g0..g1).joinToString(" ") { Quran.ar[it] + " ﴿" + Quran.arDigits(it - s.start + 1) + "﴾" }) }
        if (ar && tr) sb.append("\n\n")
        if (tr) sb.append((g0..g1).joinToString(if (multi) "\n" else "") { (if (multi) "${it - s.start + 1}. " else "") + Quran.tr[it] })
        sb.append("\n— ${Dil.t(rangeRef(g0, g1))}" + if (tr) " (" + Quran.mealAd.ifEmpty { "Elmalılı meali" } + ")" else "")
        return sb.toString()
    }

    /** Meal görünümünde önce Türkçe; diğerlerinde önce Arapça + Türkçe */
    private fun formats(): List<Pair<String, Int>> {
        val l = listOf("Türkçesi" to 0, "Arapçası ve Türkçesi" to 1, "Sadece Arapçası" to 2)
        return if (mode == 2) l else listOf(l[1], l[0], l[2])
    }

    private fun shareMenu(g0: Int, g1: Int) {
        val f = listOf("Bahçemle birlikte" to 4) + formats() + ("Resim kartı olarak" to 3)
        a.choose("Paylaş · ${rangeRef(g0, g1)}", f.map { it.first }) { w ->
            when (val k = f[w].second) {
                3 -> shareImage(g0, g1)
                4 -> Paylas.bahceyle(a, textOf(g0, g1, true, true))
                else -> a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, textOf(g0, g1, k != 0, k != 2)), "Paylaş"))
            }
        }
    }

    private fun copyMenu(g0: Int, g1: Int) {
        val f = formats()
        a.choose("Kopyala · ${rangeRef(g0, g1)}", f.map { it.first }) { w ->
            val k = f[w].second
            (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("ayet", textOf(g0, g1, k != 0, k != 2)))
            a.toast("Kopyalandı")
        }
    }

    /** Aynı surede birden çok ayet: kaçıncı ayete kadar, sonra paylaş/kopyala/favori */
    private fun rangeMenu(g: Int) {
        val s = Quran.sureOf(g); val n = g - s.start + 1
        if (n >= s.count) { a.toast("Surenin son ayeti"); return }
        a.stepper("${s.ad} $n'den itibaren", "Kaçıncı ayete kadar?", (n + 4).coerceAtMost(s.count), n + 1, s.count, "Seç") { e ->
            val g1 = s.start + e - 1
            a.choose(rangeRef(g, g1), listOf("Paylaş", "Kopyala", "Favorilere ekle", "Ezbere ekle")) { w ->
                when (w) {
                    0 -> shareMenu(g, g1)
                    1 -> copyMenu(g, g1)
                    2 -> { Favs.addText("ayet", textOf(g, g1, true, false).substringBefore("\n—") + "\n\n" + textOf(g, g1, false, true).substringBefore("\n—"), rangeRef(g, g1)); a.toast("Favorilere eklendi") }
                    else -> {
                        EzberUi.askLearned(a, EzberUi.rangeName(g..g1)) { learned ->
                            EzberUi.save(Yol.Ezber(System.currentTimeMillis(), EzberUi.rangeName(g..g1), learned, 0, if (learned) Yol.dayKey() else "", "kuran", "", g, g1))
                            a.toast("Ezbere eklendi · ayet numaraları yeşil"); showPage(curPage)
                        }
                    }
                }
            }
        }
    }

    /** Ayet(ler)i krem zeminli bir kart resmi olarak paylaş */
    private fun shareImage(g0: Int, g1: Int) {
        val W = 1080
        val unit = android.util.TypedValue.COMPLEX_UNIT_PX
        val bg = Color.rgb(246, 238, 218); val fg = Color.rgb(38, 30, 20); val acc = Color.rgb(150, 100, 40)
        val v = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(80, 90, 80, 70); setBackgroundColor(bg)
            addView(MetinView(a).apply {
                text = textOf(g0, g1, true, false).substringBefore("\n—"); setTextSize(unit, if (g1 - g0 > 3) 46f else 58f); setTextColor(fg)
                textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.CENTER
                Quran.font?.let { typeface = it }; setLineSpacing(0f, 1.15f)
            })
            addView(View(a).apply { setBackgroundColor(acc) }, LinearLayout.LayoutParams(160, 3).apply { topMargin = 40; bottomMargin = 40; gravity = Gravity.CENTER_HORIZONTAL })
            addView(MetinView(a).apply { text = textOf(g0, g1, false, true).substringBefore("\n—"); setTextSize(unit, if (g1 - g0 > 3) 34f else 40f); setTextColor(fg); setLineSpacing(0f, 1.3f); gravity = Gravity.CENTER })
            addView(MetinView(a).apply { text = rangeRef(g0, g1); setTextSize(unit, 36f); setTextColor(acc); setPadding(0, 36, 0, 0); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER })
            addView(MetinView(a).apply { text = Quran.mealAd.ifEmpty { "Elmalılı Hamdi Yazır meali" }; setTextSize(unit, 26f); setTextColor(Color.rgb(140, 125, 100)); setPadding(0, 8, 0, 0); gravity = Gravity.CENTER })
        }
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, W, v.measuredHeight)
        val f = runCatching {
            val bmp = android.graphics.Bitmap.createBitmap(W, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            java.io.File(Favs.dir(a), "paylas_ayet.png").also { out -> out.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }.getOrNull() ?: run { a.toast("Resim oluşturulamadı"); return }
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, FavProvider.uriFor(a, f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        a.safeStart(Intent.createChooser(i, Dil.t("Paylaş")))
    }

    private fun addEzber(g: Int) {
        val s = Quran.sureOf(g); val n = g - s.start + 1
        a.ask("Ezber: ${s.ad} $n'den itibaren · kaça kadar? (boş: tek ayet)", "") { t ->
            val end = (t.trim().toIntOrNull() ?: n).coerceIn(n, s.count)
            val r = g..(s.start + end - 1)
            EzberUi.askLearned(a, EzberUi.rangeName(r)) { learned ->
                EzberUi.save(Yol.Ezber(System.currentTimeMillis(), EzberUi.rangeName(r), learned, 0, if (learned) Yol.dayKey() else "", "kuran", "", r.first, r.last))
                a.toast("Ezbere eklendi · ayet numaraları yeşil"); showPage(curPage)
            }
        }
    }

    // ================================================================ menüler

    private fun viewMenu() {
        val opts = MODES.mapIndexed { i, t -> (if (i == mode) "✓ " else "    ") + t } + "Zemin: ${BGS[bgMode]}  ›"
        a.choose("Görünüm", opts) { w ->
            if (w < 3) { mode = w; rebuild() }
            else a.choose("Zemin", BGS.mapIndexed { i, t -> (if (i == bgMode) "✓ " else "    ") + t }) { b -> bgMode = b; rebuild() }
        }
    }

    private fun sureList() {
        a.choose("Sureler", Quran.sures.map { "${it.no}. ${it.ad}   ·  s.${Quran.page(it.start)}" }) { i -> go(Quran.sures[i].start) }
    }

    /** Sayfaya git: sayaçla; ayraçlara, sure/cüze ve aramaya kısayol */
    private fun askGo() {
        if (results != null) return
        val ex = ArrayList<Pair<String, () -> Unit>>()
        ayrac(false).takeIf { it > 0 }?.let { ex += "● Kur'an ayracı · s.$it" to { showPage(it) } }
        ayrac(true).takeIf { it > 0 }?.let { ex += "● Meal ayracı · s.$it" to { showPage(it) } }
        if (frees().isNotEmpty()) ex += "Diğer ayraçlar" to { gotoMenu() }
        ex += "Sure seç" to { sureList() }
        ex += "Cüz seç" to { a.choose("Cüz", (1..30).map { "$it. cüz" }) { j -> showPage(Quran.page(Quran.parseRef(JUZ_REF[j]) ?: 0)) } }
        ex += "Ayet ara (2:255, Bakara 255)" to { askSearch() }
        a.stepper("Sayfaya git", "1–${Quran.pages} · basılı tut: 5 kat", curPage, 1, Quran.pages, "Git", ex) { showPage(it) }
    }

    private fun askSearch() {
        a.ask("Ara: kelime (Türkçe/Arapça) ya da yer (2:255, Bakara 255, s.300)", lastQuery) { q ->
            if (q.isBlank()) return@ask
            lastQuery = q
            Quran.parseRef(q)?.let { go(it); return@ask }
            val hits = Quran.search(q)
            if (hits.isEmpty()) a.toast("Bulunamadı") else showResults(q, hits)
        }
    }

    private fun menu() {
        val opts = listOf("Ayraç (Kur'an / meal hatmi)", "Sureler", "Cüze git", "Sayfaya git", "Ara", "Görünüm ve zemin", "Yazı büyüklüğü", "Favoriler", "PDF mushaf görünümü", "Bilgi") + listOfNotNull("Ana ekrana ekle".takeIf { Kisayol.gorunur(a, "kuran") })
        a.choose("Kur'an-ı Kerim", opts) { w ->
            if (w == 10) { Kisayol.bolum(a, "kuran"); return@choose }
            when (w) {
                0 -> ayracMenu()
                1 -> sureList()
                2 -> a.choose("Cüz", (1..30).map { "$it. cüz" }) { j -> showPage(Quran.page(Quran.parseRef(JUZ_REF[j]) ?: 0)) }
                3 -> askGo()
                4 -> askSearch()
                5 -> viewMenu()
                6 -> if (mode == 0) a.choose("Mushaf yazısı (sayfa uzar, iki parmakla da yakınlaşır)", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> mPx = listOf(54, 62, 74, 88)[k]; rebuild() }
                     else a.choose("Arapça yazı", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> arSize = listOf(22, 26, 31, 37)[k]; rebuild() }
                7 -> a.startActivity(Intent(a, FavActivity::class.java))
                8 -> toPdf()
                else -> Pencere(a).setTitle("Kullanım ve kaynak")
                    .setMessage("Mushaf: sayfa sabit bir resim gibidir. İki parmakla yakınlaş, sürükleyerek gez, çift dokun: yakınlaş/geri.\nSayfa alttaki oklarla çevrilir (‹ sonraki, › önceki; basılı tut: 10 sayfa). Sayfa numarasına dokun: sayaçla git.\n\nAyraç: Kur'an (yeşil) ve meal (turuncu) hatmi ayrı; ayracı ileri taşıyınca okuduğun sayfa sayısı sorulur ve Ahiret Yolum'a eklenir. Kur'an açılınca ayracın olduğu sayfa gelir. 3 serbest ayraç da koyabilirsin.\n\nAyete uzun bas: meali, favori, paylaş, kopyala, ezber.\n\nArapça metin ve sayfa düzeni: Türkiye mushafı (Muhammet Abay hazırlığı).\nMeal: Elmalılı Hamdi Yazır, sadeleştirilmiş.\nYazı tipi: Amiri Quran (SIL Open Font License).")
                    .setPositiveButton("Tamam", null).show()
            }
        }
    }

    private val JUZ_REF = listOf("1:1", "2:142", "2:253", "3:93", "4:24", "4:148", "5:82", "6:111", "7:88", "8:41", "9:93", "11:6", "12:53", "15:1", "17:1",
        "18:75", "21:1", "23:1", "25:21", "27:56", "29:46", "33:31", "36:28", "39:32", "41:47", "46:1", "51:31", "58:1", "67:1", "78:1")
}
