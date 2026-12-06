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
 * Kur'an sayfasının metin görünümü. Üç görünüm:
 *  0 Mushaf: sayfa sayfa (Türkiye mushafı sayfa düzeni), sayfa ekrana sığar; sağa kaydır: sonraki sayfa
 *  1 Mealli: sure sure, her ayet Arapça + altında Türkçe
 *  2 Meal: sure sure, sadece Türkçe
 * Zemin: krem / siyah / uygulama teması. Ayete dokun: meali ve işlemler.
 */
class QuranText(private val a: Activity, private val toPdf: () -> Unit) {

    companion object {
        /** Ezberden ya da başka yerden gelince açılacak ayet (genel sıra) */
        var jumpTo = -1
        private const val POS = "qtPos"
        val MODES = listOf("Mushaf · sayfa sayfa", "Mealli · Arapça ve altında Türkçe", "Meal · sadece Türkçe")
        val MODE_SHORT = listOf("Mushaf", "Mealli", "Meal")
        val BGS = listOf("Krem", "Siyah", "Uygulamanın teması")
        const val BESMELE = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحٖيمِ"
    }

    val view = FrameLayout(a)
    private val ui = Handler(Looper.getMainLooper())
    private var sure = 1
    private var curPage = 1
    private var body: FrameLayout? = null
    private var list: ListView? = null
    private var titleTv: TextView? = null
    private var footTv: TextView? = null
    private var results: List<Int>? = null      // arama sonucu gösteriliyorsa
    private var lastQuery = ""
    /** Listedeki her satırın ayeti (genel sıra); başlık satırı -1 */
    private var items: List<Int> = emptyList()

    private var mode: Int
        get() = Db.flagInt("qtMode").coerceIn(0, 2)
        set(v) = Db.setFlagInt("qtMode", v)
    /** 1 krem, 2 siyah, 3 tema; ilk açılışta temaya göre krem/siyah */
    private var bgMode: Int
        get() = Db.flagInt("qtBg").takeIf { it in 1..3 }?.minus(1) ?: if (Look.light) 0 else 1
        set(v) = Db.setFlagInt("qtBg", v + 1)
    private var arSize: Int
        get() = Db.flagInt("qtSize").takeIf { it > 0 } ?: 26
        set(v) = Db.setFlagInt("qtSize", v)

    private var cBg = 0; private var cFg = 0; private var cSub = 0; private var cAcc = 0; private var cHl = 0
    private fun palette() {
        when (bgMode) {
            0 -> { cBg = Color.rgb(246, 238, 218); cFg = Color.rgb(38, 30, 20); cSub = Color.rgb(112, 96, 72); cAcc = Color.rgb(150, 100, 40); cHl = Color.rgb(234, 216, 172) }
            1 -> { cBg = Color.BLACK; cFg = Color.rgb(236, 228, 210); cSub = Color.rgb(150, 142, 126); cAcc = Color.rgb(204, 166, 98); cHl = Color.rgb(48, 40, 24) }
            else -> { cBg = Look.bg; cFg = Look.fg; cSub = Look.gray; cAcc = Look.accent; cHl = Color.argb(60, Color.red(Look.accent), Color.green(Look.accent), Color.blue(Look.accent)) }
        }
    }

    /** Ana ekranın sayfa kaydırmasını burada tutar mı? Mushaf sayfasında evet; ekran kenarından kaydırma ana ekrana kalır */
    fun holdsTouch(rawX: Float): Boolean {
        if (!Quran.ready || body == null || mode != 0 || results != null) return false
        val edge = a.dp(28); val w = a.resources.displayMetrics.widthPixels
        return rawX > edge && rawX < w - edge
    }

    init {
        view.addView(a.label("Kur'an yükleniyor…", 15f, Look.gray).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
        Thread { Quran.load(a); ui.post { start() } }.start()
    }

    private fun start() {
        val p = Db.flagStr(POS).split(":").mapNotNull { it.toIntOrNull() }
        val g0 = if (jumpTo >= 0) jumpTo.also { jumpTo = -1 } else if (p.size == 2 && p[0] in 1..114) runCatching { Quran.g(p[0], p[1]) }.getOrDefault(0) else 0
        build()
        go(g0)
    }

    /** Dışarıdan (ezber) gelen atlama */
    fun refresh() {
        if (!Quran.ready || body == null) return
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; results = null; go(j) }
    }

    // ================================================================ kurulum

    private fun build() {
        palette()
        view.removeAllViews()
        view.setBackgroundColor(cBg)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(16), a.dp(30), a.dp(8), a.dp(0)) }
        titleTv = a.label("", 17f, cFg).apply {
            typeface = Typeface.create(Look.font, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); if (results != null) { val g = lastG; results = null; go(g) } else sureList() }
        }
        bar.addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(a.label("Ara", 15f, cSub).apply { setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); askSearch() } })
        bar.addView(a.label(MODE_SHORT[mode], 15f, cAcc).apply { setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); viewMenu() } })
        bar.addView(a.label("⋯", 20f, cSub).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        val b = FrameLayout(a)
        body = b
        root.addView(b, LinearLayout.LayoutParams(-1, 0, 1f))
        list = null

        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(4), a.dp(14), a.dp(10)) }
        // mushaf sağdan sola: sonraki solda
        foot.addView(a.label("‹ sonraki", 15f, cAcc).apply { setPadding(0, a.dp(6), a.dp(10), a.dp(6)); setOnClickListener { a.buzz(); step(1) } })
        footTv = a.label("", 13f, cSub).apply { gravity = Gravity.CENTER; setOnClickListener { askGo() } }
        foot.addView(footTv, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(a.label("önceki ›", 15f, cSub).apply { setPadding(a.dp(10), a.dp(6), 0, a.dp(6)); setOnClickListener { a.buzz(); step(-1) } })
        root.addView(foot)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
    }

    private var lastG = 0

    /** Sonraki/önceki: mushafta sayfa, diğerlerinde sure */
    private fun step(dir: Int) {
        if (results != null) return
        if (mode == 0) { val p = (curPage + dir).coerceIn(1, Quran.pages); if (p != curPage) showPage(p) }
        else { val s = (sure + dir).coerceIn(1, 114); if (s != sure) go(Quran.sures[s - 1].start) }
    }

    /** Görünüm/zemin değişince yerinde kal */
    private fun rebuild() {
        val g = currentG()
        val r = results
        build()
        if (r != null) showResults(lastQuery, r) else go(g)
    }

    private fun currentG(): Int = when {
        mode == 0 && list == null -> Quran.pageFirst(curPage)
        else -> visibleRange()?.first ?: lastG
    }

    // ================================================================ gezinme

    /** Genel sıradaki ayete git */
    private fun go(g: Int) {
        val gg = g.coerceIn(0, Quran.ar.size - 1)
        lastG = gg
        if (mode == 0) { showPage(Quran.page(gg), gg); return }
        showSure(gg)
    }

    private fun updateFoot(g: Int) {
        val p = Quran.page(g)
        footTv?.text = "s.$p · cüz ${Quran.juz(g)} · bugün ${dayPages().size} sayfa"
    }

    private fun savePos(g: Int) { lastG = g; val s = Quran.sureOf(g); Db.setFlagStr(POS, "${s.no}:${g - s.start + 1}") }

    // ================================================================ mushaf: sayfa sayfa

    private var pageGen = 0
    private val sized = ArrayList<Pair<TextView, Float>>()

    private fun showPage(p: Int, mark: Int = -1) {
        val b = body ?: return
        results = null; list = null
        curPage = p
        val g0 = Quran.pageFirst(p); val g1 = Quran.pageLast(p)
        sure = Quran.sureOf(g0).no
        titleTv?.text = "${Quran.sureOf(g0).name}" + (if (Quran.sureOf(g1).no != sure) " – ${Quran.sureOf(g1).name}" else "") + "  ▾"
        savePos(g0); updateFoot(g0)

        sized.clear()
        val content = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(16), a.dp(6), a.dp(16), a.dp(6)) }
        // mushaf başlığı: sağda sure, solda cüz
        content.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(a.label("cüz ${Quran.juz(g0)}", 11f, cSub), LinearLayout.LayoutParams(0, -2, 1f))
            addView(a.label(Quran.sureOf(g0).name, 11f, cSub))
            setPadding(a.dp(4), 0, a.dp(4), a.dp(4))
        })
        var g = g0
        while (g <= g1) {
            val s = Quran.sureOf(g)
            if (g == s.start) {
                val h = TextView(a).apply {
                    text = "سُورَةُ ${s.arName}"; setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                    setPadding(a.dp(10), a.dp(2), a.dp(10), a.dp(6))
                    background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(10).toFloat(); setStroke(a.dp(1), cAcc); setColor(cHl) }
                }
                content.addView(h, LinearLayout.LayoutParams(-1, -2).apply { topMargin = a.dp(6); bottomMargin = a.dp(2) })
                sized += h to 0.95f
                if (s.no != 1 && s.no != 9) {
                    val bs = TextView(a).apply { text = BESMELE; setTextColor(cFg); gravity = Gravity.CENTER; Quran.font?.let { typeface = it } }
                    content.addView(bs); sized += bs to 1f
                }
            }
            val end = minOf(g1, s.start + s.count - 1)
            val tv = flowView()
            fillFlow(tv, g, end)
            content.addView(tv)
            sized += tv to 1f
            g = end + 1
        }
        content.addView(a.label(Quran.arDigits(p) + "  ·  " + p, 11f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(6), 0, 0) })

        val sc = android.widget.ScrollView(a).apply { isVerticalScrollBarEnabled = false; isFillViewport = true; addView(content) }
        val frame = SwipeFrame(a).apply { onSwipe = { dir -> a.buzz(); step(dir) } }   // sağa kaydır: sonraki (sağdan sola mushaf)
        frame.addView(sc, FrameLayout.LayoutParams(-1, -1))
        b.removeAllViews()
        b.addView(frame, FrameLayout.LayoutParams(-1, -1))

        // sayfayı ekrana sığdır: sığan en büyük yazı (en çok seçilen büyüklüğün 1,4 katı, en az 15)
        val gen = ++pageGen
        b.post {
            if (gen != pageGen) return@post
            val w = b.width; val h = b.height
            if (w <= 0 || h <= 0) return@post
            fun fits(sz: Float): Boolean {
                sized.forEach { (t, f) -> t.textSize = sz * f }
                content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                return content.measuredHeight <= h
            }
            var lo = 15f; var hi = arSize * 1.4f
            if (fits(hi)) lo = hi else repeat(7) { val m = (lo + hi) / 2; if (fits(m)) lo = m else hi = m }
            sized.forEach { (t, f) -> t.textSize = lo * f }
            content.requestLayout()
            if (mark >= 0) flash(mark)
        }
        // birkaç saniye açık kalan sayfa okunmuş sayılır
        ui.postDelayed({ if (gen == pageGen && curPage == p && list == null) markRead(g0, g1) }, 6000)
    }

    /** Aramadan/ezberden gelinen ayeti kısa süre vurgula */
    private fun flash(g: Int) {
        val content = ((body?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ViewGroup ?: return
        for (i in 0 until content.childCount) {
            val tv = content.getChildAt(i) as? TextView ?: continue
            val f = tv.tag as? Flow ?: continue
            val k = g - f.first
            if (k !in f.starts.indices) continue
            val sp = tv.text as? android.text.Spannable ?: return
            val hl = android.text.style.BackgroundColorSpan(cHl)
            sp.setSpan(hl, f.starts[k], f.ends[k], 0)
            ui.postDelayed({ sp.removeSpan(hl) }, 2500)
            return
        }
    }

    // ---- ayetler art arda akan Arapça metin
    private var lastX = 0f; private var lastY = 0f
    private fun arTv(): TextView = TextView(a).apply {
        textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.RIGHT; setTextColor(cFg)
        justificationMode = android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
        Quran.font?.let { typeface = it }
    }

    private fun flowView(): TextView = arTv().apply {
        setLineSpacing(0f, 1.18f)
        setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_DOWN) { lastX = e.x; lastY = e.y }; false }
        setOnClickListener { v -> ayetAt(v as TextView)?.let { ayetSheet(it, v) } }
        setOnLongClickListener { v -> ayetAt(v as TextView)?.let { a.buzz(); ayetSheet(it, v) }; true }
    }

    private class Flow(val first: Int, val starts: IntArray, val ends: IntArray)

    private fun fillFlow(tv: TextView, g0: Int, g1: Int) {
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
            if (i < n - 1) sb.append(" ")
        }
        tv.setText(sb, TextView.BufferType.SPANNABLE)
        tv.tag = Flow(g0, starts, ends)
    }

    private fun ayetAt(tv: TextView): Int? {
        val f = tv.tag as? Flow ?: return null
        val off = tv.getOffsetForPosition(lastX, lastY)
        for (i in f.starts.indices) if (off <= f.ends[i]) return f.first + i
        return f.first + f.starts.size - 1
    }

    // ================================================================ mealli / meal: sure sure liste

    private fun ensureList(): ListView {
        list?.let { return it }
        val lv = ListView(a).apply {
            divider = null; isVerticalScrollBarEnabled = false; selector = android.graphics.drawable.ColorDrawable(0); cacheColorHint = cBg
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView, s: Int) { if (s == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) onIdle() }
                override fun onScroll(v: AbsListView, f: Int, n: Int, t: Int) {}
            })
        }
        list = lv
        body?.removeAllViews(); body?.addView(lv, FrameLayout.LayoutParams(-1, -1))
        return lv
    }

    private fun showSure(gg: Int) {
        val s = Quran.sureOf(gg)
        sure = s.no
        items = listOf(-1) + (s.start until s.start + s.count).toList()
        val lv = ensureList()
        results = null
        lv.adapter = Adapter()
        lv.setSelection(if (gg == s.start) 0 else gg - s.start + 1)
        titleTv?.text = "${s.no}. ${s.name}  ▾"
        lastFirst = -1
        updateFoot(gg); savePos(gg)
    }

    private fun showResults(q: String, hits: List<Int>) {
        results = hits
        val lv = ensureList()
        lv.adapter = Adapter()
        titleTv?.text = "‹ “$q” · ${hits.size}${if (hits.size >= 300) "+" else ""} sonuç"
        footTv?.text = "Sonuca dokun: o ayete git"
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount(): Int = results?.size ?: items.size
        override fun getItem(p: Int): Any = p
        override fun getItemId(p: Int): Long = p.toLong()
        override fun getViewTypeCount(): Int = 3
        override fun getItemViewType(p: Int): Int = when {
            results != null -> 1
            p == 0 -> 0
            mode == 2 -> 2
            else -> 1
        }
        override fun getView(p: Int, cv: View?, parent: ViewGroup): View = when (getItemViewType(p)) {
            0 -> header()
            2 -> ((cv as? TextView) ?: mealView()).also { bindMeal(it, items[p]) }
            else -> ((cv as? LinearLayout) ?: newRow()).also { bind(it, results?.get(p) ?: items[p]) }
        }
    }

    private fun header(): View {
        val s = Quran.sures[sure - 1]
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(18), a.dp(12), a.dp(18), a.dp(6))
            addView(TextView(a).apply {
                text = "سُورَةُ ${s.arName}"; textSize = 26f; setTextColor(cAcc); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
                setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(10))
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = a.dp(10).toFloat(); setStroke(a.dp(1), cAcc); setColor(cHl) }
            }, LinearLayout.LayoutParams(-1, -2))
            addView(a.label("${s.no}. ${s.name} · ${s.count} ayet · cüz ${Quran.juz(s.start)} · s.${Quran.page(s.start)}", 12f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(6), 0, 0) })
            if (s.no != 1 && s.no != 9 && mode != 2) addView(TextView(a).apply {
                text = BESMELE; textSize = arSize.toFloat(); setTextColor(cFg); gravity = Gravity.CENTER
                Quran.font?.let { typeface = it }; setPadding(0, a.dp(10), 0, 0)
            })
            if (s.no != 1 && s.no != 9 && mode == 2) addView(a.label("Rahmân ve Rahîm olan Allah'ın adıyla", 15f, cSub).apply { gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, 0) })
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
        tv.setOnClickListener { ayetSheet(g, null) }
        tv.setOnLongClickListener { a.buzz(); ayetSheet(g, null); true }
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
        if (results != null) { loc.visibility = View.VISIBLE; loc.text = "${s.name} $n · s.${Quran.page(g)} · cüz ${Quran.juz(g)}" } else loc.visibility = View.GONE
        arT.textSize = arSize.toFloat()
        val sb = android.text.SpannableStringBuilder(Quran.ar[g]).append(" ")
        val m0 = sb.length
        sb.append("﴿${Quran.arDigits(n)}﴾")
        sb.setSpan(android.text.style.ForegroundColorSpan(cAcc), m0, sb.length, 0)
        arT.text = sb
        trT.textSize = 15f * Look.scale
        trT.text = "$n. ${Quran.tr[g]}"
        row.setOnClickListener { if (results != null) { a.buzz(); results = null; go(g) } else ayetSheet(g, null) }
        row.setOnLongClickListener { a.buzz(); ayetSheet(g, null); true }
    }

    // ================================================================ okuma sayımı

    /**
     * Mushafta: 6 sn açık kalan sayfa okunmuş sayılır. Listede: 4 sn ekranda kalan ayetler ve ileri kaydırılarak
     * geçilenler. Her sayfa günde bir kez Dava Yolum'a eklenir (hatim de oradan ilerler).
     */
    private var lastFirst = -1
    private var idleGen = 0
    private fun visibleRange(): Pair<Int, Int>? {
        val lv = list ?: return null
        if (results != null || items.isEmpty()) return null
        val s = Quran.sures[sure - 1]
        val f = items.getOrNull(lv.firstVisiblePosition)?.takeIf { it >= 0 } ?: s.start
        val l = items.getOrNull(lv.lastVisiblePosition.coerceAtMost(items.size - 1))?.takeIf { it >= 0 } ?: s.start
        return f to l.coerceAtLeast(f)
    }

    private fun onIdle() {
        val r = visibleRange() ?: return
        savePos(r.first); updateFoot(r.first)
        val gen = ++idleGen
        val prev = lastFirst
        ui.postDelayed({
            if (gen != idleGen) return@postDelayed
            val now = visibleRange() ?: return@postDelayed
            val from = if (prev in 0..now.first && now.first - prev <= 60) prev else now.first
            markRead(from, now.second)
            lastFirst = now.first
        }, 4000)
    }

    private fun dayPages(): MutableSet<Int> {
        val v = Db.flagStr("qtDay").split("|")
        return if (v.size == 2 && v[0] == Db.today()) v[1].split(",").mapNotNull { it.toIntOrNull() }.toMutableSet() else mutableSetOf()
    }

    private fun markRead(g0: Int, g1: Int) {
        if (!Quran.ready || g1 < g0) return
        val set = dayPages(); val before = set.size
        for (p in Quran.page(g0)..Quran.page(g1)) set += p
        val add = set.size - before
        if (add > 0) {
            Db.setFlagStr("qtDay", Db.today() + "|" + set.joinToString(","))
            Yol.addKuran(add)
        }
        updateFoot(if (mode == 0 && list == null) Quran.pageFirst(curPage) else g0)
    }

    // ================================================================ ayet penceresi

    private fun ayetSheet(g: Int, flowTv: TextView?) {
        val ref = Quran.ref(g)
        var hl: Any? = null
        (flowTv?.tag as? Flow)?.let { f ->
            val i = g - f.first
            val sp = flowTv.text as? android.text.Spannable
            if (sp != null && i in f.starts.indices) { hl = android.text.style.BackgroundColorSpan(cHl); sp.setSpan(hl, f.starts[i], f.ends[i], 0) }
        }
        val d = android.app.Dialog(a)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                val r = a.dp(22).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f); setColor(cBg)
            }
        }
        col.addView(a.label("$ref  ·  s.${Quran.page(g)} · cüz ${Quran.juz(g)}", 14f, cAcc))
        val bodyCol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        if (mode == 2) bodyCol.addView(arTv().apply { text = Quran.ar[g]; textSize = (arSize - 2).toFloat(); setLineSpacing(a.dp(2).toFloat(), 1.3f); setPadding(0, a.dp(10), 0, 0) })
        bodyCol.addView(a.label(Quran.tr[g], 17f, cFg).apply { setLineSpacing(0f, 1.35f); setPadding(0, a.dp(10), 0, a.dp(4)) })
        bodyCol.addView(a.label("Elmalılı Hamdi Yazır meali (sadeleştirilmiş)", 11f, cSub))
        col.addView(android.widget.ScrollView(a).apply { addView(bodyCol) }, LinearLayout.LayoutParams(-1, -2))
        val acts = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, a.dp(12), 0, a.dp(4)) }
        fun act(t: String, f: () -> Unit) = acts.addView(a.label(t, 15f, cAcc).apply {
            gravity = Gravity.CENTER; setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { a.buzz(); d.dismiss(); f() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val full = "${Quran.ar[g]}\n\n${Quran.tr[g]}\n— $ref"
        act("Favori") { Favs.addText("ayet", "${Quran.ar[g]}\n\n${Quran.tr[g]}", ref); a.toast("Favorilere eklendi") }
        act("Paylaş") { a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, full), "Paylaş")) }
        act("Kopyala") { (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("ayet", full)); a.toast("Kopyalandı") }
        act("Ezber") { addEzber(g) }
        if (mode != 0) act("Mushafta") { mode = 0; rebuild(); go(g) }
        col.addView(acts)
        d.setContentView(col)
        d.setOnDismissListener { hl?.let { (flowTv?.text as? android.text.Spannable)?.removeSpan(it) } }
        d.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            w.setLayout(-1, -2); w.setGravity(Gravity.BOTTOM)
            w.attributes = w.attributes.apply { dimAmount = 0.3f }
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
            if (w < 3) { val g = currentG(); mode = w; build(); go(g) }
            else a.choose("Zemin", BGS.mapIndexed { i, t -> (if (i == bgMode) "✓ " else "    ") + t }) { b -> bgMode = b; rebuild() }
        }
    }

    private fun sureList() {
        a.choose("Sureler", Quran.sures.map { "${it.no}. ${it.name}   ·  s.${Quran.page(it.start)}" }) { i -> results = null; go(Quran.sures[i].start) }
    }

    private fun askGo() {
        if (results != null) return
        a.ask("Sayfaya git (1–${Quran.pages}) · ya da 2:255, Bakara 255", if (mode == 0) curPage.toString() else "") { q ->
            val t = q.trim()
            val g = t.toIntOrNull()?.let { Quran.pageFirst(it.coerceIn(1, Quran.pages)) } ?: Quran.parseRef(t)
            if (g == null) a.toast("Anlaşılmadı") else { results = null; go(g) }
        }
    }

    private fun askSearch() {
        a.ask("Ara: kelime (Türkçe/Arapça) ya da yer (2:255, Bakara 255, s.300)", lastQuery) { q ->
            if (q.isBlank()) return@ask
            lastQuery = q
            Quran.parseRef(q)?.let { results = null; go(it); return@ask }
            val hits = Quran.search(q)
            if (hits.isEmpty()) a.toast("Bulunamadı") else showResults(q, hits)
        }
    }

    private fun menu() {
        val opts = listOf("Sureler", "Cüze git", "Sayfaya git", "Ara", "Görünüm ve zemin", "Yazı büyüklüğü", "Favoriler", "PDF mushaf görünümü", "Bilgi")
        a.choose("Kur'an-ı Kerim", opts) { w ->
            when (w) {
                0 -> sureList()
                1 -> a.choose("Cüz", (1..30).map { "$it. cüz" }) { j -> results = null; go(Quran.parseRef(JUZ_REF[j]) ?: 0) }
                2 -> askGo()
                3 -> askSearch()
                4 -> viewMenu()
                5 -> a.choose("Arapça yazı (mushafta sayfaya sığdırılır)", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> arSize = listOf(22, 26, 31, 37)[k]; rebuild() }
                6 -> a.startActivity(Intent(a, FavActivity::class.java))
                7 -> toPdf()
                else -> android.app.AlertDialog.Builder(a, Look.dialogTheme).setTitle("Metin ve kaynak")
                    .setMessage("Arapça metin ve sayfa düzeni: Türkiye mushafı (Muhammet Abay hazırlığı).\nMeal: Elmalılı Hamdi Yazır, sadeleştirilmiş.\nYazı tipi: Amiri Quran (SIL Open Font License).\n\nMushafta sağa kaydır: sonraki sayfa, sola: önceki. Ana ekrana geçmek için ekranın kenarından kaydır.\nAyete dokun: meali, favori, paylaş, kopyala, ezber.\n\n6 sn açık kalan sayfa Dava Yolum'a sayılır, hatim de oradan ilerler.")
                    .setPositiveButton("Tamam", null).show()
            }
        }
    }

    private val JUZ_REF = listOf("1:1", "2:142", "2:253", "3:93", "4:24", "4:148", "5:82", "6:111", "7:88", "8:41", "9:93", "11:6", "12:53", "15:1", "17:1",
        "18:75", "21:1", "23:1", "25:21", "27:56", "29:46", "33:31", "36:28", "39:32", "41:47", "46:1", "51:31", "58:1", "67:1", "78:1")
}
