package com.humam.sade

import android.annotation.SuppressLint
import android.content.Context
import android.text.Spanned
import android.widget.TextView

/**
 * Dil: kaynak metin Türkçedir ve koddaki yerinde durur; İngilizce karşılığı assets/dil/en.tsv'dedir ("$n dk" → "{0} dk").
 * Çeviri yalnız gösterirken yapılır ([MetinView], toast, [Pencere], bildirim): kararlar, kayıtlar ve karşılaştırmalar hep Türkçe metinle çalışır.
 * Türkçede hiçbir şey yapmaz. Arapça metne dokunmaz. Karşılığı olmayan metin Türkçe kalır ([eksik] testte listelenir).
 */
object Dil {
    val AD = listOf("Türkçe", "English")
    private const val SUS = " \n\t.:›…·,;!?()“”\"✓✕●○◐→←+−–—-/%"
    private val TR = java.util.Locale("tr")

    @Volatile private var ctx: Context? = null
    @Volatile var en = false; private set
    /** Gösterim biçimi (tarih, gün adı) */
    val yerel: java.util.Locale get() = if (en) java.util.Locale.ENGLISH else TR

    fun init(c: Context) { ctx = c.applicationContext ?: c; oku() }
    /** 0 seçilmedi, 1 Türkçe, 2 İngilizce. Seçilmediyse yalnız İngilizce deneme paketi İngilizce açılır. */
    var secim: Int
        get() = Db.flagInt("dil")
        set(v) { Db.setFlagInt("dil", v); oku() }
    fun oku() { en = when (secim) { 1 -> false; 2 -> true; else -> BuildConfig.APPLICATION_ID.endsWith(".en") }; synchronized(son) { son.clear() } }

    // ---- sözlük
    private class Kalip(val re: Regex, val en: String, val sira: List<Int>, val cekirdek: String, val harf: Int, val tekCumle: Boolean)
    private class Sozluk(val tam: Map<String, String>, val oz: Map<String, String>, val kalip: List<Kalip>)
    private val YER = Regex("\\{(\\d)\\}")
    /** Cümle ve parça sınırları: birleştirilerek kurulan metinler parça parça çevrilir */
    private val AYRAC = Regex("(?<=[.!?:])\\s+|\\s*\\n+\\s*| · | \\+ |  +")
    private val BIRIM = Regex("^ (dk|sn|sa|saat|gün|kez|gece|dakika)\\b")
    private fun oz(s: String) = s.trim { it in SUS }

    private val sozluk: Sozluk by lazy {
        val tam = HashMap<String, String>(); val oz = HashMap<String, String>(); val k = ArrayList<Kalip>()
        fun ekle(a: String, b: String, parca: Boolean) {
            if (!parca) tam[a.trim()] = b.trim()
            val o = oz(a); if (o.length < 2) return
            if (YER.containsMatchIn(o)) {
                val sira = YER.findAll(o).map { it.groupValues[1].toInt() }.toList(); val par = o.split(YER)
                val harf = par.sumOf { p -> p.count { it.isLetter() } }; if (harf < 2) return
                // "{1} dk" gibi birimden önce sayı beklenir: yan yana iki değişken karışmasın. Sayı değilse ("1 sa 5 dk") gevşek biçim denenir
                fun re(sayi: Boolean) = par.mapIndexed { i, p -> Regex.escape(p) + if (i == par.size - 1) "" else if (sayi && BIRIM.containsMatchIn(par[i + 1])) "(\\d+)" else "(.+?)" }.joinToString("")
                val cek = par.maxByOrNull { it.length }!!; val tek = !AYRAC.containsMatchIn(o)
                if (re(true) != re(false)) k += Kalip(Regex(re(true), RegexOption.DOT_MATCHES_ALL), oz2(b), sira, cek, harf, tek)
                k += Kalip(Regex(re(false), RegexOption.DOT_MATCHES_ALL), oz2(b), sira, cek, harf, tek)
            } else {
                val e = oz(b)
                if (o !in oz || !parca) oz[o] = e
                oz.putIfAbsent(o.uppercase(TR), e.uppercase(java.util.Locale.ENGLISH)); oz.putIfAbsent(o.lowercase(TR), e.lowercase(java.util.Locale.ENGLISH))
            }
        }
        runCatching {
            ctx!!.assets.open("dil/en.tsv").bufferedReader().useLines { l -> l.filter { it.isNotEmpty() && it[0] != '#' && '\t' in it }.forEach { s ->
                val a = s.substringBefore('\t').replace("\\n", "\n"); val b = s.substringAfter('\t').replace("\\n", "\n"); ekle(a, b, false)
                val pa = a.trim().split(AYRAC); val pb = b.trim().split(AYRAC)
                if (pa.size > 1 && pa.size == pb.size && '|' !in b) pa.indices.forEach { i -> if (YER.findAll(pa[i]).map { it.value }.toSet() == YER.findAll(pb[i]).map { it.value }.toSet()) ekle(pa[i], pb[i], true) }
            } }
        }
        Sozluk(tam, oz, k.sortedByDescending { it.harf })
    }
    /** Tekil|çoğul biçimlerin her ikisi de kırpılır */
    private fun oz2(b: String) = b.split('|').joinToString("|") { oz(it) }

    private val son = object : LinkedHashMap<String, String>(256, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 1500 }
    /** Testler için: karşılığı bulunamayan metinler */
    val eksik = LinkedHashSet<String>(); @Volatile var izle = false

    private fun harfli(s: String) = s.any { it.isLetter() }
    private fun arapca(s: String) = s.any { it in '\u0600'..'\u06ff' }

    fun t(s: String): String {
        if (!en || s.length < 2 || !harfli(s) || arapca(s)) return s
        synchronized(son) { son[s] }?.let { return it }
        val r = cevir(s, 0) ?: s.also { if (izle) synchronized(eksik) { eksik += s } }
        synchronized(son) { son[s] = r }
        return r
    }
    fun c(s: CharSequence?): CharSequence? = if (!en || s == null || s is Spanned) s else t(s.toString())

    private fun sar(s: String, f: (String) -> String?): String? {
        val a = s.indexOfFirst { it !in SUS }; if (a < 0) return s
        val b = s.indexOfLast { it !in SUS } + 1
        return f(s.substring(a, b))?.let { s.substring(0, a) + it + s.substring(b) }
    }

    private fun kalip(o: String, derin: Int, gevsek: Boolean): String? {
        for (k in sozluk.kalip) {
            if (k.cekirdek !in o) continue
            val m = k.re.matchEntire(o) ?: continue
            val v = m.groupValues.drop(1)
            // kısa kalıp ("{0} dk") uzun bir metnin tamamını yutmasın
            if (!gevsek && k.tekCumle && v.any { AYRAC.containsMatchIn(it) }) continue
            val bicim = k.en.split('|').let { if (it.size > 1 && v[k.sira.indexOf(0).coerceAtLeast(0)].trim() != "1") it[1] else it[0] }
            return YER.replace(bicim) { g -> val x = v[k.sira.indexOf(g.groupValues[1].toInt())]; Regex.escapeReplacement(if (derin < 3 && harfli(x)) cevir(x, derin + 1) ?: x else x).replace("\\$", "$").replace("\\\\", "\\") }
        }
        return null
    }

    /** Karşılığı; hiçbir parçası bulunamazsa null */
    private fun cevir(s: String, derin: Int): String? {
        val z = sozluk
        z.tam[s.trim()]?.let { b -> if (!YER.containsMatchIn(b)) return s.takeWhile { it.isWhitespace() } + b + s.takeLastWhile { it.isWhitespace() } }
        sar(s) { o -> z.oz[o] ?: kalip(o, derin, false) }?.let { if (it != s) return it }
        // parça parça
        val ay = AYRAC.findAll(s).toList()
        if (ay.isNotEmpty()) {
            val sb = StringBuilder(); var i = 0; var oldu = false
            fun parca(p: String) { val e = if (harfli(p) && !arapca(p)) cevir(p, derin + 1) else null; if (e != null) oldu = true else if (izle && harfli(p) && !arapca(p)) synchronized(eksik) { eksik += p }; sb.append(e ?: p) }
            for (m in ay) { parca(s.substring(i, m.range.first)); sb.append(m.value); i = m.range.last + 1 }
            parca(s.substring(i)); if (oldu) return sb.toString()
        }
        return sar(s) { o -> kalip(o, derin, true) }?.takeIf { it != s }
    }
}

/** Uygulamanın yazı görünümü: verilen Türkçe metni seçili dilde gösterir */
@SuppressLint("AppCompatCustomView")
class MetinView(ctx: Context) : TextView(ctx) {
    override fun setText(t: CharSequence?, type: BufferType?) = super.setText(Dil.c(t), type)
    override fun setContentDescription(t: CharSequence?) = super.setContentDescription(Dil.c(t))
}
