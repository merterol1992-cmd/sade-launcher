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
    class Sure(val no: Int, val name: String, val arName: String, val count: Int, val start: Int)

    @Volatile var ready = false; private set
    lateinit var sures: List<Sure>; private set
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
            var st = 0
            sures = lines("sure.txt").map { l -> val p = l.split("\t"); Sure(p[0].toInt(), p[1], p[2], p[3].toInt(), st).also { st += it.count } }
            ar = lines("ar.txt").toTypedArray()
            tr = lines("tr.txt").toTypedArray()
            arPlain = Array(ar.size) { plainAr(ar[it]) }
            trPlain = Array(tr.size) { plainTr(tr[it]) }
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
        val nm = m.groupValues[1].replace("'", "").replace(" ", "").replace("-", "")
        val su = sures.firstOrNull { plainTr(it.name).replace("'", "").replace(" ", "").replace("-", "") == nm } ?: return null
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
 * Ayete uzun bas: meali ve işlemler. Okunan sayfa otomatik sayılmaz: "Okudum" ile Kur'an ya da meal hatmine eklenir.
 */
class QuranText(private val a: Activity, private val toPdf: () -> Unit) {

    companion object {
        /** Ezberden ya da başka yerden gelince açılacak ayet (genel sıra) */
        var jumpTo = -1
        private const val POS = "qtPage"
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

    private var cBg = 0; private var cFg = 0; private var cSub = 0; private var cAcc = 0; private var cHl = 0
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
        if ((zoom?.scaleNow ?: 1f) > 1.02f) return true
        val edge = a.dp(28); val w = a.resources.displayMetrics.widthPixels
        return rawX > edge && rawX < w - edge
    }

    init {
        view.addView(a.label("Kur'an yükleniyor…", 15f, Look.gray).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
        Thread { Quran.load(a); ui.post { start() } }.start()
    }

    private fun start() {
        build()
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; go(j) }
        else showPage((Db.flagInt(POS).takeIf { it > 0 } ?: legacyPage()).coerceIn(1, Quran.pages))
    }

    /** Eski sürümde kayıtlı "sure:ayet" yeri */
    private fun legacyPage(): Int {
        val p = Db.flagStr("qtPos").split(":").mapNotNull { it.toIntOrNull() }
        return if (p.size == 2 && p[0] in 1..114) runCatching { Quran.page(Quran.g(p[0], p[1])) }.getOrDefault(1) else 1
    }

    /** Dışarıdan (ezber) gelen atlama */
    fun refresh() {
        if (!Quran.ready || body == null) return
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; go(j) }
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
        bar.addView(a.label("Ara", 15f, cSub).apply { setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); askSearch() } })
        bar.addView(a.label(MODE_SHORT[mode], 15f, cAcc).apply { setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); viewMenu() } })
        bar.addView(a.label("⋯", 20f, cSub).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        val b = FrameLayout(a)
        body = b; list = null; zoom = null
        root.addView(b, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(2), a.dp(14), a.dp(8)) }
        // mushaf sağdan sola: sonraki solda
        foot.addView(a.label("‹ sonraki", 15f, cAcc).apply { setPadding(0, a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); step(1) } })
        footTv = a.label("", 13f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(8), 0, a.dp(8)); setOnClickListener { askGo() } }
        foot.addView(footTv, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(a.label("Okudum", 14f, cAcc).apply { setPadding(a.dp(8), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); readDone() } })
        foot.addView(a.label("önceki ›", 15f, cSub).apply { setPadding(a.dp(8), a.dp(8), 0, a.dp(8)); setOnClickListener { a.buzz(); step(-1) } })
        root.addView(foot)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
    }

    private fun step(dir: Int) {
        if (results != null) return
        val p = (curPage + dir).coerceIn(1, Quran.pages)
        if (p != curPage) showPage(p)
    }

    private fun rebuild() { val r = results; build(); if (r != null) showResults(lastQuery, r) else showPage(curPage) }

    /** Ayete git: bulunduğu sayfa açılır, ayet kısa süre vurgulanır */
    private fun go(g: Int) { val gg = g.coerceIn(0, Quran.ar.size - 1); showPage(Quran.page(gg), gg) }

    private fun showPage(p: Int, mark: Int = -1) {
        results = null
        curPage = p
        Db.setFlagInt(POS, p)
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        val s0 = Quran.sureOf(g0); val s1 = Quran.sureOf(g1)
        titleTv?.text = s0.name + (if (s1.no != s0.no) " – ${s1.name}" else "") + "  ▾"
        footTv?.text = "s.$p · cüz ${Quran.juz(g0)}"
        if (mode == 0) showMushaf(p, mark) else showList(p, mark)
    }

    // ================================================================ mushaf: sabit sayfa resmi

    private fun pageView(p: Int, hl: Int): LinearLayout {
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        val px = mPx.toFloat()
        val unit = android.util.TypedValue.COMPLEX_UNIT_PX
        val content = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(70, 50, 70, 40); gravity = Gravity.CENTER_VERTICAL }
        content.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(TextView(a).apply { text = "cüz ${Quran.juz(g0)}"; setTextSize(unit, px * 0.42f); setTextColor(cSub) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(a).apply { text = Quran.sureOf(g0).name; setTextSize(unit, px * 0.42f); setTextColor(cSub) })
            setPadding(0, 0, 0, 16)
        })
        var g = g0
        while (g <= g1) {
            val s = Quran.sureOf(g)
            if (g == s.start) {
                content.addView(TextView(a).apply {
                    text = "سُورَةُ ${s.arName}"; setTextSize(unit, px * 0.95f); setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                    setPadding(20, 4, 20, 14)
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 18f; setStroke(3, cAcc); setColor(cHl) }
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14; bottomMargin = 4 })
                if (s.no != 1 && s.no != 9) content.addView(TextView(a).apply {
                    text = BESMELE; setTextSize(unit, px); setTextColor(cFg); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                })
            }
            val end = minOf(g1, s.start + s.count - 1)
            content.addView(arTv().apply { setTextSize(unit, px); setLineSpacing(0f, 1.12f); fillFlow(this, g, end, hl) })
            g = end + 1
        }
        content.addView(TextView(a).apply { text = Quran.arDigits(p); setTextSize(unit, px * 0.5f); setTextColor(cSub); gravity = Gravity.CENTER; setPadding(0, 18, 0, 0) })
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
        val zv = zoom ?: ZoomView(a).also { z ->
            zoom = z
            b.removeAllViews(); b.addView(z, FrameLayout.LayoutParams(-1, -1))
            // kenara dokun: sayfa çevir (sol: sonraki); yatay savur: sağa sonraki
            z.onTapX = { fx -> if (fx < 0.22f) { a.buzz(); step(1) } else if (fx > 0.78f) { a.buzz(); step(-1) } }
            z.onFlingX = { dir -> a.buzz(); step(dir) }
            z.onLongAt = { x, y -> pageAyetAt(x, y)?.let { g -> a.buzz(); markAyet(g); ayetSheet(g) { markAyet(-1) } } }
        }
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

    private fun arTv(): TextView = TextView(a).apply {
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
            sb.setSpan(android.text.style.ForegroundColorSpan(cAcc), m0, sb.length, 0)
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
        val frame = SwipeFrame(a).apply { onSwipe = { dir -> if (results == null) { a.buzz(); step(dir) } } }   // sağa kaydır: sonraki
        frame.addView(lv, FrameLayout.LayoutParams(-1, -1))
        zoom = null; pageContent = null
        list = lv
        body?.removeAllViews(); body?.addView(frame, FrameLayout.LayoutParams(-1, -1))
        return lv
    }

    private var markG = -1
    private fun showList(p: Int, mark: Int) {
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
            addView(TextView(a).apply {
                text = "سُورَةُ ${s.arName}"; textSize = 24f; setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(8))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(10).toFloat(); setStroke(a.dp(1), cAcc); setColor(cHl) }
            }, LinearLayout.LayoutParams(-1, -2))
            addView(a.label("${s.no}. ${s.name} · ${s.count} ayet", 12f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(6), 0, 0) })
            if (s.no != 1 && s.no != 9) {
                if (mode == 2) addView(a.label("Rahmân ve Rahîm olan Allah'ın adıyla", 15f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, 0) })
                else addView(TextView(a).apply { text = BESMELE; textSize = arSize.toFloat(); setTextColor(cFg); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }; setPadding(0, a.dp(10), 0, 0) })
            }
        }
    }

    private fun mealView(): TextView = a.label("", 17f, cFg).apply { setLineSpacing(0f, 1.35f); setPadding(a.dp(20), a.dp(8), a.dp(20), a.dp(8)) }
    private fun bindMeal(tv: TextView, g: Int) {
        val n = g - Quran.sureOf(g).start + 1
        val sb = android.text.SpannableStringBuilder("$n  ")
        sb.setSpan(android.text.style.ForegroundColorSpan(cAcc), 0, sb.length, 0)
        sb.setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, sb.length, 0)
        sb.append(Quran.tr[g])
        tv.text = sb; tv.setTextColor(cFg); tv.textSize = 17f * Look.scale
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
        if (results != null) { loc.visibility = View.VISIBLE; loc.text = "${s.name} $n · sayfa ${Quran.page(g)} · cüz ${Quran.juz(g)}" } else loc.visibility = View.GONE
        arT.textSize = arSize.toFloat()
        val sb = android.text.SpannableStringBuilder(Quran.ar[g]).append(" ")
        val m0 = sb.length
        sb.append("﴿${Quran.arDigits(n)}﴾")
        sb.setSpan(android.text.style.ForegroundColorSpan(cAcc), m0, sb.length, 0)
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

    // ================================================================ okuma kaydı (elle)

    /**
     * Okuduğun sayfa sayısını kendin girersin; Kur'an (Arapça) ve meal ayrı tutulur.
     * Önerilen sayı: hatimde kaldığın sayfadan bu sayfaya kadar.
     */
    private fun readDone() {
        val opts = listOf("Kur'an okudum (Arapça)", "Meal okudum")
        val pick = { w: Int ->
            val meal = w == 1
            val hp = Yol.num(if (meal) "hatimMPage" else "hatimPage", 0)
            val sug = (curPage - hp).takeIf { it in 1..60 } ?: 1
            a.ask((if (meal) "Meal" else "Kur'an") + ": kaç sayfa okudun?\nHatimde kaldığın: s.$hp · şu an: s.$curPage", sug.toString()) { t ->
                val n = t.trim().toIntOrNull()?.coerceIn(0, 604) ?: return@ask
                if (n <= 0) return@ask
                if (meal) Yol.addMeal(n) else Yol.addKuran(n)
                val o = Yol.day()
                a.toast((if (meal) "Meal" else "Kur'an") + ": bugün ${o.optInt(if (meal) "meal" else "kuran")} sayfa · hatim s.${Yol.num(if (meal) "hatimMPage" else "hatimPage", 0)}")
            }
        }
        // görünüme göre öneri: Mushaf → Kur'an, Meal → meal; Mealli → sor
        when (mode) { 0 -> a.choose("Okudum", opts) { pick(it) }; 2 -> a.choose("Okudum", opts.reversed()) { pick(1 - it) }; else -> a.choose("Okudum", opts) { pick(it) } }
    }

    // ================================================================ ayet penceresi

    private fun ayetSheet(g: Int, onClose: (() -> Unit)?) {
        val ref = Quran.ref(g)
        val d = android.app.Dialog(a)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                val r = a.dp(22).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f); setColor(cBg)
            }
        }
        col.addView(a.label("$ref  ·  sayfa ${Quran.page(g)} · cüz ${Quran.juz(g)}", 14f, cAcc))
        val bodyCol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        if (mode == 2 || results != null) bodyCol.addView(arTv().apply { text = Quran.ar[g]; textSize = (arSize - 2).toFloat(); setLineSpacing(a.dp(2).toFloat(), 1.3f); setPadding(0, a.dp(10), 0, 0) })
        if (mode != 1 || results != null) bodyCol.addView(a.label(Quran.tr[g], 17f, cFg).apply { setLineSpacing(0f, 1.35f); setPadding(0, a.dp(10), 0, a.dp(4)) })
        if (mode != 1) bodyCol.addView(a.label("Elmalılı Hamdi Yazır meali (sadeleştirilmiş)", 11f, cSub))
        col.addView(android.widget.ScrollView(a).apply { addView(bodyCol) }, LinearLayout.LayoutParams(-1, -2))
        val acts = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(12), 0, a.dp(4)) }
        fun act(t: String, f: () -> Unit) = acts.addView(a.label(t, 15f, cAcc).apply {
            gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { a.buzz(); d.dismiss(); f() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val full = "${Quran.ar[g]}\n\n${Quran.tr[g]}\n— $ref"
        act("Favori") { Favs.addText("ayet", "${Quran.ar[g]}\n\n${Quran.tr[g]}", ref); a.toast("Favorilere eklendi"); a.offerFavOnHome() }
        act("Paylaş") { a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, full), "Paylaş")) }
        act("Kopyala") { (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("ayet", full)); a.toast("Kopyalandı") }
        act("Ezber") { addEzber(g) }
        col.addView(acts)
        d.setContentView(col)
        d.setOnDismissListener { onClose?.invoke() }
        d.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            w.setLayout(-1, -2); w.setGravity(Gravity.BOTTOM)
            w.attributes = w.attributes.apply { dimAmount = 0.25f }
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val maxH = (a.resources.displayMetrics.heightPixels * 0.6).toInt()
            col.post { if (col.height > maxH) w.setLayout(-1, maxH) }
        }
        d.show()
    }

    private fun addEzber(g: Int) {
        val s = Quran.sureOf(g); val n = g - s.start + 1
        a.ask("Ezber: ${s.name} $n'den itibaren · kaça kadar? (boş: tek ayet)", "") { t ->
            val end = t.trim().toIntOrNull()?.coerceIn(n, s.count)
            val name = "${s.name} $n" + (if (end != null && end > n) "–$end" else "") + " · Kur'an ${s.no}:$n"
            val l = Yol.ezberler()
            l += Yol.Ezber(System.currentTimeMillis(), name, false, 0, "")
            Yol.saveEzber(l)
            a.toast("Ezbere eklendi · Dava Yolum › Ezber")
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
        a.choose("Sureler", Quran.sures.map { "${it.no}. ${it.name}   ·  s.${Quran.page(it.start)}" }) { i -> go(Quran.sures[i].start) }
    }

    private fun askGo() {
        if (results != null) return
        a.ask("Sayfaya git (1–${Quran.pages}) · ya da 2:255, Bakara 255", curPage.toString()) { q ->
            val t = q.trim()
            val g = t.toIntOrNull()?.let { Quran.pageFirst(it.coerceIn(1, Quran.pages)) } ?: Quran.parseRef(t)
            if (g == null) a.toast("Anlaşılmadı") else if (t.toIntOrNull() != null) showPage(Quran.page(g)) else go(g)
        }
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
        val opts = listOf("Okudum (Kur'an / meal hatmi)", "Sureler", "Cüze git", "Sayfaya git", "Ara", "Görünüm ve zemin", "Yazı büyüklüğü", "Favoriler", "PDF mushaf görünümü", "Bilgi")
        a.choose("Kur'an-ı Kerim", opts) { w ->
            when (w) {
                0 -> readDone()
                1 -> sureList()
                2 -> a.choose("Cüz", (1..30).map { "$it. cüz" }) { j -> showPage(Quran.page(Quran.parseRef(JUZ_REF[j]) ?: 0)) }
                3 -> askGo()
                4 -> askSearch()
                5 -> viewMenu()
                6 -> if (mode == 0) a.choose("Mushaf yazısı (sayfa uzar, iki parmakla da yakınlaşır)", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> mPx = listOf(54, 62, 74, 88)[k]; rebuild() }
                     else a.choose("Arapça yazı", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> arSize = listOf(22, 26, 31, 37)[k]; rebuild() }
                7 -> a.startActivity(Intent(a, FavActivity::class.java))
                8 -> toPdf()
                else -> android.app.AlertDialog.Builder(a, Look.dialogTheme).setTitle("Kullanım ve kaynak")
                    .setMessage("Mushaf: sayfa sabit bir resim gibidir. İki parmakla yakınlaş, sürükleyerek gez, çift dokun: yakınlaş/geri.\nSağa kaydır ya da sol kenara dokun: sonraki sayfa. Sola kaydır ya da sağ kenara dokun: önceki.\nAna ekrana geçmek için ekranın en kenarından kaydır.\n\nAyete uzun bas: meali, favori, paylaş, kopyala, ezber.\n\nOkuduğun sayfalar kendiliğinden sayılmaz: \"Okudum\" ile Kur'an ya da meal hatmine eklersin, ikisi ayrı tutulur (Dava Yolum › Kur'an).\n\nArapça metin ve sayfa düzeni: Türkiye mushafı (Muhammet Abay hazırlığı).\nMeal: Elmalılı Hamdi Yazır, sadeleştirilmiş.\nYazı tipi: Amiri Quran (SIL Open Font License).")
                    .setPositiveButton("Tamam", null).show()
            }
        }
    }

    private val JUZ_REF = listOf("1:1", "2:142", "2:253", "3:93", "4:24", "4:148", "5:82", "6:111", "7:88", "8:41", "9:93", "11:6", "12:53", "15:1", "17:1",
        "18:75", "21:1", "23:1", "25:21", "27:56", "29:46", "33:31", "36:28", "39:32", "41:47", "46:1", "51:31", "58:1", "67:1", "78:1")
}
