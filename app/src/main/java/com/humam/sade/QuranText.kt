package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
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
    private lateinit var charsBefore: IntArray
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
            charsBefore = IntArray(ar.size + 1).also { c -> for (i in ar.indices) c[i + 1] = c[i] + ar[i].length }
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

    /** Yaklaşık mushaf sayfası (1–604): her cüz 20 sayfa, cüz içinde yazı miktarına göre */
    fun page(g: Int): Int {
        val j = juz(g) - 1
        val a0 = juzStart[j]; val a1 = if (j + 1 < juzStart.size) juzStart[j + 1] else ar.size
        val frac = (charsBefore[g] - charsBefore[a0]).toFloat() / (charsBefore[a1] - charsBefore[a0]).coerceAtLeast(1)
        return (j * 20 + 2 + (frac * 20).toInt()).coerceIn(1, 604).let { if (g == 0) 1 else it }
    }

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

/** Kur'an sayfasının metin görünümü */
class QuranText(private val a: Activity, private val toPdf: () -> Unit) {

    companion object {
        /** Ezberden ya da başka yerden gelince açılacak ayet (genel sıra) */
        var jumpTo = -1
        private const val POS = "qtPos"
    }

    val view = FrameLayout(a)
    private val ui = Handler(Looper.getMainLooper())
    private var sure = 1
    private var list: ListView? = null
    private var titleTv: TextView? = null
    private var footTv: TextView? = null
    private var results: List<Int>? = null      // arama sonucu gösteriliyorsa
    private var lastQuery = ""
    private val opened = HashSet<Int>()          // meali tek tek açılan ayetler

    private var mealOn: Boolean
        get() = Db.flag("qtMeal", true)
        set(v) = Db.setFlag("qtMeal", v)
    private var arSize: Int
        get() = Db.flagInt("qtSize").takeIf { it > 0 } ?: 26
        set(v) = Db.setFlagInt("qtSize", v)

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
        if (!Quran.ready || list == null) return
        if (jumpTo >= 0) { val j = jumpTo; jumpTo = -1; results = null; go(j) }
    }

    // ================================================================ kurulum

    private fun build() {
        view.removeAllViews()
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(16), a.dp(30), a.dp(8), a.dp(4)) }
        titleTv = a.label("", 18f).apply {
            typeface = Typeface.create(Look.font, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, a.dp(8), a.dp(8), a.dp(8)); setOnClickListener { a.buzz(); if (results != null) { results = null; go(Quran.g(sure, 1)) } else sureList() }
        }
        bar.addView(titleTv, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(a.label("Ara", 15f, Look.gray).apply { setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8)); setOnClickListener { a.buzz(); askSearch() } })
        bar.addView(a.label("Tr", 16f, if (mealOn) Look.accent else Look.gray).apply {
            setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8))
            setOnClickListener { a.buzz(); mealOn = !mealOn; opened.clear(); setTextColor(if (mealOn) Look.accent else Look.gray); notifyList() }
        })
        bar.addView(a.label("⋯", 20f, Look.gray).apply { setPadding(a.dp(10), a.dp(6), a.dp(8), a.dp(6)); setOnClickListener { menu() } })
        root.addView(bar)

        val lv = ListView(a).apply {
            divider = null; isVerticalScrollBarEnabled = false; selector = android.graphics.drawable.ColorDrawable(0)
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView, s: Int) { if (s == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) onIdle() }
                override fun onScroll(v: AbsListView, f: Int, n: Int, t: Int) {}
            })
        }
        list = lv
        root.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))

        val foot = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(10)) }
        foot.addView(a.label("‹ önceki", 15f, Look.gray).apply { setOnClickListener { if (sure > 1) { results = null; go(Quran.g(sure - 1, 1)) } } })
        footTv = a.label("", 13f, Look.gray).apply { gravity = Gravity.CENTER; setOnClickListener { askSearch() } }
        foot.addView(footTv, LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(a.label("sonraki ›", 15f, Look.accent).apply { setOnClickListener { if (sure < 114) { results = null; go(Quran.g(sure + 1, 1)) } } })
        root.addView(foot)
        view.addView(root, FrameLayout.LayoutParams(-1, -1))
    }

    // ================================================================ liste

    /** Liste satırları: sure görünümünde 0 = başlık, sonra ayetler; aramada sonuçlar */
    private inner class Adapter : BaseAdapter() {
        override fun getCount(): Int = results?.size ?: (Quran.sures[sure - 1].count + 1)
        override fun getItem(p: Int): Any = p
        override fun getItemId(p: Int): Long = p.toLong()
        override fun getViewTypeCount(): Int = 2
        override fun getItemViewType(p: Int): Int = if (results == null && p == 0) 0 else 1
        override fun getView(p: Int, cv: View?, parent: ViewGroup): View {
            if (getItemViewType(p) == 0) return header()
            val row = (cv as? LinearLayout) ?: newRow()
            val g = results?.get(p) ?: (Quran.sures[sure - 1].start + p - 1)
            bind(row, g)
            return row
        }
    }

    private fun header(): View {
        val s = Quran.sures[sure - 1]
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(10))
            addView(TextView(a).apply {
                text = "سُورَةُ ${s.arName}"; textSize = 28f; setTextColor(Look.accent); gravity = Gravity.CENTER; Quran.font?.let { typeface = it }
            })
            addView(a.label("${s.no}. ${s.name} · ${s.count} ayet · cüz ${Quran.juz(s.start)}", 13f, Look.gray).apply { gravity = Gravity.CENTER })
            if (s.no != 1 && s.no != 9) addView(TextView(a).apply {
                text = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّح۪يمِ"; textSize = arSize.toFloat(); setTextColor(Look.fg); gravity = Gravity.CENTER
                Quran.font?.let { typeface = it }; setPadding(0, a.dp(12), 0, 0)
            })
        }
    }

    private fun newRow(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(a.dp(18), a.dp(10), a.dp(18), a.dp(12))
        addView(a.label("", 12f, Look.gray).apply { visibility = View.GONE })   // aramada yer bilgisi
        addView(TextView(a).apply {
            textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.END; setTextColor(Look.fg)
            setLineSpacing(0f, 1.25f); Quran.font?.let { typeface = it }
        })
        addView(a.label("", 15f, Look.gray).apply { setLineSpacing(0f, 1.25f); setPadding(0, a.dp(6), 0, 0) })
    }

    private fun bind(row: LinearLayout, g: Int) {
        val s = Quran.sureOf(g); val n = g - s.start + 1
        val loc = row.getChildAt(0) as TextView
        val arTv = row.getChildAt(1) as TextView
        val trTv = row.getChildAt(2) as TextView
        if (results != null) { loc.visibility = View.VISIBLE; loc.text = "${s.name} $n · cüz ${Quran.juz(g)}" } else loc.visibility = View.GONE
        arTv.textSize = arSize.toFloat()
        arTv.text = "${Quran.ar[g]} ۝${Quran.arDigits(n)}".let { if (Quran.font != null) "${Quran.ar[g]} ﴿${Quran.arDigits(n)}﴾" else it }
        val showTr = mealOn || g in opened || results != null
        trTv.visibility = if (showTr) View.VISIBLE else View.GONE
        trTv.textSize = 15f * Look.scale
        if (showTr) trTv.text = "$n. ${Quran.tr[g]}"
        row.setOnClickListener {
            if (results != null) { a.buzz(); results = null; go(g); return@setOnClickListener }
            if (!mealOn) { if (!opened.add(g)) opened.remove(g); notifyList() }
        }
        row.setOnLongClickListener { a.buzz(); ayetMenu(g); true }
    }

    private fun notifyList() { (list?.adapter as? BaseAdapter)?.notifyDataSetChanged() }

    /** Genel sıradaki ayete git (sure görünümü) */
    private fun go(g: Int) {
        val gg = g.coerceIn(0, Quran.ar.size - 1)
        val s = Quran.sureOf(gg)
        sure = s.no; opened.clear()
        list?.adapter = Adapter()
        val idx = gg - s.start + 1
        list?.setSelection(if (idx <= 1) 0 else idx)
        titleTv?.text = "${s.no}. ${s.name}  ▾"
        lastFirst = -1
        updateFoot(gg)
        savePos(gg)
    }

    private fun showResults(q: String, hits: List<Int>) {
        results = hits
        list?.adapter = Adapter()
        titleTv?.text = "‹ “$q” · ${hits.size}${if (hits.size >= 300) "+" else ""} sonuç"
        footTv?.text = "Sonuca dokun: o ayete git"
    }

    private fun updateFoot(g: Int) {
        val today = dayPages().size
        footTv?.text = "cüz ${Quran.juz(g)} · s.≈${Quran.page(g)} · bugün $today sayfa"
    }

    private fun savePos(g: Int) { val s = Quran.sureOf(g); Db.setFlagStr(POS, "${s.no}:${g - s.start + 1}") }

    // ================================================================ okuma sayımı

    /**
     * Ekranda en az 4 sn kalan ayetlerin sayfaları ve ileri doğru kaydırılarak geçilen sayfalar
     * bugün okunmuş sayılır; her yaklaşık sayfa günde bir kez Dava Yolum'a eklenir (hatim de oradan ilerler).
     */
    private var lastFirst = -1
    private var idleGen = 0
    private fun visibleRange(): Pair<Int, Int>? {
        val lv = list ?: return null
        if (results != null) return null
        val st = Quran.sures[sure - 1].start
        val f = (lv.firstVisiblePosition - 1).coerceAtLeast(0); val l = (lv.lastVisiblePosition - 1).coerceAtLeast(0)
        return (st + f).coerceAtMost(st + Quran.sures[sure - 1].count - 1) to (st + l).coerceAtMost(st + Quran.sures[sure - 1].count - 1)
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
        for (g in g0..g1) set += Quran.page(g)
        val add = set.size - before
        if (add > 0) {
            Db.setFlagStr("qtDay", Db.today() + "|" + set.joinToString(","))
            Yol.addKuran(add)
        }
        updateFoot(g0)
    }

    // ================================================================ menüler

    private fun ayetMenu(g: Int) {
        val ref = Quran.ref(g)
        val full = "${Quran.ar[g]}\n\n${Quran.tr[g]}\n— $ref"
        val opts = listOf("Türkçesi", "Favorilere ekle", "Paylaş", "Kopyala", "Ezbere ekle", "Buraya kadar okudum")
        a.choose("$ref\ncüz ${Quran.juz(g)} · s.≈${Quran.page(g)}", opts) { w ->
            when (w) {
                0 -> android.app.AlertDialog.Builder(a, Look.dialogTheme).setTitle(ref).setMessage(Quran.tr[g] + "\n\n(Elmalılı Hamdi Yazır meali, sadeleştirilmiş)")
                    .setPositiveButton("Tamam", null).show()
                1 -> { Favs.addText("ayet", "${Quran.ar[g]}\n\n${Quran.tr[g]}", ref); a.toast("Favorilere eklendi") }
                2 -> a.safeStart(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, full), "Paylaş"))
                3 -> { (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("ayet", full)); a.toast("Kopyalandı") }
                4 -> addEzber(g)
                else -> { val s = Quran.sureOf(g); markRead(s.start.coerceAtLeast(g - 40).coerceAtLeast(s.start), g); a.toast("Sayıldı · bugün ${dayPages().size} sayfa") }
            }
        }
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

    private fun sureList() {
        a.choose("Sureler", Quran.sures.map { "${it.no}. ${it.name}   ·  ${it.count}" }) { i -> results = null; go(Quran.sures[i].start) }
    }

    private fun askSearch() {
        a.ask("Ara: kelime (Türkçe/Arapça) ya da yer (2:255, Bakara 255, Yasin)", lastQuery) { q ->
            if (q.isBlank()) return@ask
            lastQuery = q
            Quran.parseRef(q)?.let { results = null; go(it); return@ask }
            val hits = Quran.search(q)
            if (hits.isEmpty()) a.toast("Bulunamadı") else showResults(q, hits)
        }
    }

    private fun menu() {
        val opts = listOf("Sureler", "Cüze git", "Ara / yere git", "Yazı büyüklüğü", "Favoriler", "PDF mushaf görünümü", "Bilgi")
        a.choose("Kur'an-ı Kerim", opts) { w ->
            when (w) {
                0 -> sureList()
                1 -> a.choose("Cüz", (1..30).map { "$it. cüz" }) { j -> results = null; go(Quran.parseRef(jStart(j + 1)) ?: 0) }
                2 -> askSearch()
                3 -> a.choose("Arapça yazı", listOf("Küçük", "Orta", "Büyük", "Çok büyük")) { k -> arSize = listOf(22, 26, 31, 37)[k]; notifyList() }
                4 -> a.startActivity(Intent(a, FavActivity::class.java))
                5 -> toPdf()
                else -> android.app.AlertDialog.Builder(a, Look.dialogTheme).setTitle("Metin ve kaynak")
                    .setMessage("Arapça metin: Türkiye mushafı yazımı (Muhammet Abay hazırlığı).\nMeal: Elmalılı Hamdi Yazır, sadeleştirilmiş.\nYazı tipi: Amiri Quran (SIL Open Font License).\n\nSayfa numaraları yaklaşıktır (her cüz 20 sayfa). Ekranda birkaç saniye kalan ya da ileri doğru kaydırarak geçtiğin sayfalar Dava Yolum'a sayılır, hatim de oradan ilerler.\n\nAyete uzun bas: Türkçesi, favori, paylaş, kopyala, ezber.")
                    .setPositiveButton("Tamam", null).show()
            }
        }
    }

    private val JUZ_REF = listOf("1:1", "2:142", "2:253", "3:93", "4:24", "4:148", "5:82", "6:111", "7:88", "8:41", "9:93", "11:6", "12:53", "15:1", "17:1",
        "18:75", "21:1", "23:1", "25:21", "27:56", "29:46", "33:31", "36:28", "39:32", "41:47", "46:1", "51:31", "58:1", "67:1", "78:1")
    private fun jStart(j: Int) = JUZ_REF[j - 1]
}
