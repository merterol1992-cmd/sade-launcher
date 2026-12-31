package com.humam.sade

import android.annotation.SuppressLint
import android.content.Context
import android.text.Spanned
import android.widget.TextView

/**
 * Dil: kaynak metin Türkçedir ve koddaki yerinde durur; karşılıkları assets/dil/<kod>/ klasöründedir:
 *   metin/<bölüm>.tsv  ekrandaki bütün metinler ("$n dk" → "{0} dk")
 *   sure.txt           sûre adları (quran/sure.txt ile aynı sütunlar)
 *   meal.txt           Kur'an meali: ilk satır "# kaynak", sonra ayet ayet 6236 satır (yoksa Türkçe meal)
 *   arapca.txt         günün Arapçası: okunuş|anlam|ne zaman|tür|kelime kelime (ArapcaGunluk ile aynı sıra)
 *   plan.txt           yapay zekâya verilen hedef planı komutu
 *   kartlar/<ad>.txt   hazır kart desteleri (yoksa o deste gösterilmez)
 * Yeni dil eklemek: [DILLER]'e bir satır, assets/dil/<kod>/ klasörü, res/values-<kod>/strings.xml. Eksikleri tools/dil.py söyler.
 *
 * Çeviri yalnız gösterirken yapılır ([MetinView], toast, [Pencere], bildirim): kararlar, kayıtlar ve karşılaştırmalar hep Türkçe metinle çalışır.
 * Türkçede hiçbir şey yapmaz. Arapça metne dokunmaz. Karşılığı olmayan metin Türkçe kalır ([eksik] testte listelenir).
 */
object Dil {
    class D(val kod: String, val ad: String, val yerel: java.util.Locale)
    private val TR = java.util.Locale("tr")
    val DILLER = listOf(D("tr", "Türkçe", TR), D("en", "English", java.util.Locale.ENGLISH))
    private const val SUS = " \n\t.:›…·,;!?()“”\"✓✕●○◐◇•▸▾→←+−–—-/%"

    @Volatile private var ctx: Context? = null
    @Volatile private var dil = DILLER[0]
    val kod: String get() = dil.kod
    /** Türkçeden başka bir dil seçili mi (çeviri çalışıyor mu)? */
    val ceviri: Boolean get() = dil !== DILLER[0]
    /** Gösterim biçimi (tarih, gün adı, büyük harf, sıralama) */
    val yerel: java.util.Locale get() = dil.yerel

    fun init(c: Context) { ctx = c.applicationContext ?: c
        // ilk açılışta bir kez belirlenir ve yazılır; sonradan kendiliğinden değişmez
        if (secim.isEmpty()) secim = if (Db.flag("setupDone")) "tr" else java.util.Locale.getDefault().language.let { k -> if (DILLER.any { it.kod == k }) k else "en" }
        oku(); if (ceviri) Thread { runCatching { sozluk() } }.start() }
    /** Dilin kodu. İlk açılışta telefonun dilinden belirlenir (bilinmeyen dilde İngilizce); eski kullanıcı Türkçe kalır */
    var secim: String
        get() = Db.flagStr("dilKod")
        set(v) { Db.setFlagStr("dilKod", v); oku() }
    fun oku() {
        val y = DILLER.firstOrNull { it.kod == secim } ?: DILLER[0]
        if (y !== dil) { dil = y; synchronized(son) { son.clear() }; ctx?.let { Quran.dilDegisti(it) } }
    }
    fun ad(k: String = kod): String = DILLER.firstOrNull { it.kod == k }?.ad ?: "Türkçe"
    /** Dilin kendi dosyası (assets/dil/<kod>/…); Türkçede ya da dosya yoksa null */
    fun dosya(c: Context, yol: String): java.io.InputStream? = if (!ceviri) null else runCatching { c.assets.open("dil/$kod/$yol") }.getOrNull()
    /** Dosyanın satırları (boş ve # ile başlayanlar atlanır); yoksa null */
    fun satirlar(c: Context, yol: String): List<String>? = dosya(c, yol)?.bufferedReader(Charsets.UTF_8)?.use { r -> r.readLines().filter { it.isNotBlank() && it[0] != '#' } }
    /** Kullanıcının ya da yapay zekânın yazdığı [s], Türkçe [tr] sözünün kendisi ya da seçili dildeki karşılığı mı */
    fun ayni(s: String, tr: String): Boolean {
        fun d(x: String) = x.trim().lowercase(TR).replace('’', '\'').replace('ı', 'i')
        return d(s) == d(tr) || (ceviri && d(s) == d(t(tr)))
    }
    /** Türkçe ya da başka dildeki metin: dile göre içeriği tümden değişen yerler için */
    fun <T> sec(tr: T, diger: T): T = if (ceviri) diger else tr

    // ---- sözlük
    private class Kalip(re: String, val en: String, val sira: List<Int>, val cekirdek: String, val harf: Int, val tekCumle: Boolean) { val re: Regex by lazy { Regex(re, RegexOption.DOT_MATCHES_ALL) } }
    private class Sozluk(val tam: Map<String, String>, val oz: Map<String, String>, val kalip: List<Kalip>, val kenarli: List<Kalip>, val sure: Map<String, String>)
    private val YER = Regex("\\{(\\d)\\}")
    /** Cümle ve parça sınırları: birleştirilerek kurulan metinler parça parça çevrilir */
    private val AYRAC = Regex("(?<=[.!?:])\\s+|\\s*\\n+\\s*| · | — | \\+ |\\s*\\|\\s*|  +")
    private val KAYNAK = Regex("\\s+— ")
    private val BIRIM = Regex("^ (dk|sn|sa|saat|gün|kez|gece|dakika)\\b")
    private fun oz(s: String) = s.trim { it in SUS }

    private var yuklu: Pair<String, Sozluk>? = null
    private fun sozluk(): Sozluk { yuklu?.let { if (it.first == kod) return it.second }; return synchronized(this) { yuklu?.takeIf { it.first == kod }?.second ?: yukle(kod).also { yuklu = kod to it } } }
    private fun yukle(kod: String): Sozluk {
        val hedef = DILLER.first { it.kod == kod }.yerel
        val tam = HashMap<String, String>(); val oz = HashMap<String, String>(); val k = ArrayList<Kalip>(); val kenarli = ArrayList<Kalip>()
        fun ekle(a: String, b: String, parca: Boolean) {
            if (!parca) tam[a.trim()] = b.trim()
            val o0 = oz(a); if (o0.length < 2) return
            if (parca && (a.count { it == '"' } % 2 != 0 || b.count { it == '"' } % 2 != 0 || o0 == "Sadece Telefon")) return
            if (YER.containsMatchIn(o0)) {
                // baştaki ve sondaki işaretler çeviride değişiyorsa ("%{0} az" → "{0}% less") kırpılmadan karşılaştırılır
                val at = a.trim(); val farkli = b.split('|').any { x -> val y = x.trim(); at.takeWhile { it in SUS } != y.takeWhile { it in SUS } || at.takeLastWhile { it in SUS } != y.takeLastWhile { it in SUS } }
                val o = if (farkli) at else o0; val bz = if (farkli) b.split('|').joinToString("|") { it.trim() } else oz2(b); val liste = if (farkli) kenarli else k
                val sira = YER.findAll(o).map { it.groupValues[1].toInt() }.toList(); val par = o.split(YER)
                val harf = par.sumOf { p -> p.count { it.isLetter() } }; if (harf < 2) return; val sirala = harf * 20 + par.sumOf { it.length }
                // "{1} dk" gibi birimden önce sayı beklenir: yan yana iki değişken karışmasın. Sayı değilse ("1 sa 5 dk") gevşek biçim denenir
                fun re(sayi: Boolean) = par.mapIndexed { i, p -> Regex.escape(p) + if (i == par.size - 1) "" else if (sayi && BIRIM.containsMatchIn(par[i + 1])) "(\\d+)" else "(.+?)" }.joinToString("")
                val cek = par.maxByOrNull { it.length }!!; val tek = !AYRAC.containsMatchIn(o)
                if (re(true) != re(false)) liste += Kalip(re(true), bz, sira, cek, sirala, tek)
                liste += Kalip(re(false), bz, sira, cek, sirala, tek)
            } else {
                val o = o0; val e = oz(b)
                if (o !in oz || !parca) oz[o] = e
                oz.putIfAbsent(o.uppercase(TR), e.uppercase(hedef)); oz.putIfAbsent(o.lowercase(TR), e.lowercase(hedef))
            }
        }
        runCatching {
            val am = ctx!!.assets; for (ds in am.list("dil/$kod/metin").orEmpty().sorted()) am.open("dil/$kod/metin/$ds").bufferedReader().useLines { l -> l.filter { it.isNotEmpty() && it[0] != '#' && '\t' in it }.forEach { s ->
                val a = s.substringBefore('\t').replace("\\n", "\n"); val b = s.substringAfter('\t').replace("\\n", "\n"); ekle(a, b, false)
                // "söz — kaynak" ve "ad (27)": parçaları tek başına da gösterilir
                if ("— " in a) { val x = a.split(KAYNAK); val y = b.split(KAYNAK); if (x.size == y.size) x.indices.forEach { i -> if ('{' !in x[i]) ekle(x[i], y[i], true) } }
                if (a.endsWith(")") && b.endsWith(")") && " (" in a && " (" in b && '{' !in a) ekle(a.substringBefore(" ("), b.substringBefore(" ("), true)
                val pa = a.trim().split(AYRAC); val pb = b.trim().split(AYRAC)
                if (pa.size > 1 && pa.size == pb.size && '|' !in b) pa.indices.forEach { i -> if (YER.findAll(pa[i]).map { it.value }.toSet() == YER.findAll(pb[i]).map { it.value }.toSet()) ekle(pa[i], pb[i], true) }
            } }
        }
        // sûre adları: "Bakara 5", "Mülk suresi", "Bakara 2/255"
        val sure = HashMap<String, String>()
        runCatching { fun ad(y: String) = ctx!!.assets.open(y).bufferedReader().use { r -> r.readLines().filter { it.isNotEmpty() }.map { it.split('\t')[1] } }
            ad("quran/sure.txt").zip(ad("dil/$kod/sure.txt")).forEach { (a, b) -> sure[a] = b; oz.putIfAbsent(a, b) } }
        return Sozluk(tam, oz, k.sortedByDescending { it.harf }, kenarli.sortedByDescending { it.harf }, sure)
    }
    /** Tekil|çoğul biçimlerin her ikisi de kırpılır */
    private fun oz2(b: String) = b.split('|').joinToString("|") { oz(it) }

    private val son = object : LinkedHashMap<String, String>(256, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 1500 }
    /** Testler için: karşılığı bulunamayan metinler */
    val eksik = LinkedHashSet<String>(); @Volatile var izle = false

    private fun harfli(s: String) = s.any { it.isLetter() }
    private fun arapca(s: String) = s.any { it in '\u0600'..'\u06ff' }

    private val SURE_YER = Regex("^([^\\d,]+?),? (\\d[\\d/:–\\-, ]*)$")
    private fun sureYeri(s: String): String? { val z = sozluk().sure; if (z.isEmpty()) return null
        SURE_YER.matchEntire(s)?.let { m -> z[m.groupValues[1]]?.let { return it + " " + m.groupValues[2].replace('/', ':') } }
        for (son in arrayOf(" suresi", " sûresi")) if (s.endsWith(son)) z[s.dropLast(son.length)]?.let { return "Surah $it" }
        return null }

    /** "%80" → "80%" */
    private val YUZDE = Regex("(?<![\\d%])%(\\d{1,3})(?![\\d%])")
    private fun yuzde(s: String) = if ('%' in s) YUZDE.replace(s, "$1%") else s
    /** Bağlama göre karşılığı değişen kısa söz: "Sabah" namazda Fajr, gün içinde Morning. Sözlükte "Sabah [gün]" */
    fun b(s: String, baglam: String): String = if (ceviri) t("$s [$baglam]") else s
    private val SURE_BICIM = Regex("\\b\\d+ sa \\d+ dk\\b")
    fun t(s: String): String {
        if (!ceviri || s.length < 2) return s
        if (!harfli(s)) return yuzde(s)
        synchronized(son) { son[s] }?.let { return it }
        // süre önce kendi biçimine çevrilir: "1 sa 5 dk kaldı" → "1 h 5 min kaldı" → "1 h 5 min left"
        val g = if (" sa " in s && s.trim() !in sozluk().tam) SURE_BICIM.replace(s) { m -> cevir(m.value, 0) ?: m.value } else s
        fun dene(x: String) = if (arapca(x)) parcala(x, 0) else cevir(x, 0)
        val r = yuzde(dene(g) ?: (if (g != s) dene(s) else null) ?: s.also { if (izle) synchronized(eksik) { eksik += s } })
        synchronized(son) { son[s] = r; if (r != s && r !in son) son[r] = r }     // çevrilmiş metin yeniden gelirse dokunulmaz
        return r
    }
    fun c(s: CharSequence?): CharSequence? = if (!ceviri || s == null || s is Spanned) s else t(s.toString())

    private fun sar(s: String, f: (String) -> String?): String? {
        val a = s.indexOfFirst { it !in SUS }; if (a < 0) return s
        val b = s.indexOfLast { it !in SUS } + 1
        return f(s.substring(a, b))?.let { s.substring(0, a) + it + s.substring(b) }
    }

    private fun kalip(o: String, derin: Int, gevsek: Boolean, liste: List<Kalip> = sozluk().kalip): String? {
        for (k in liste) {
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
        val z = sozluk()
        z.tam[s.trim()]?.let { b -> if (!YER.containsMatchIn(b)) return s.takeWhile { it.isWhitespace() } + b + s.takeLastWhile { it.isWhitespace() } }
        kalip(s.trim(), derin, false, z.kenarli)?.let { return s.takeWhile { it.isWhitespace() } + it + s.takeLastWhile { it.isWhitespace() } }
        sar(s) { o -> z.oz[o] ?: sureYeri(o) ?: kalip(o, derin, false) }?.let { if (it != s) return it }
        parcala(s, derin)?.let { return it }
        sar(s) { o -> kalip(o, derin, true) }?.takeIf { it != s }?.let { return it }
        // BÜYÜK HARFLE yazılmış başlık: aslı bulunup yeniden büyütülür
        if (derin < 3 && s.count { it.isLetter() } > 3 && s == s.uppercase(TR)) { val k = s.lowercase(TR)
            (cevir(k.replaceFirstChar { it.titlecase(TR) }, 3) ?: cevir(k, 3))?.let { return it.uppercase(yerel) } }
        return null
    }
    /** Birleştirilerek kurulmuş metin: her parça ayrı çevrilir; Arapça parçalara dokunulmaz */
    private fun parcala(s: String, derin: Int): String? {
        val ay = AYRAC.findAll(s).toList(); if (ay.isEmpty()) return null
        val z = sozluk(); val bas = IntArray(ay.size + 1) { if (it == 0) 0 else ay[it - 1].range.last + 1 }; val son = IntArray(ay.size + 1) { if (it == ay.size) s.length else ay[it].range.first }
        val sb = StringBuilder(); var i = 0; var oldu = false
        while (i <= ay.size) {
            // önce en uzun bilinen parça: birkaç cümlelik metinler de bütün olarak çevrilir
            var j = minOf(ay.size, i + 14); var e: String? = null
            while (j > i) { val p = s.substring(bas[i], son[j]); if (!arapca(p)) { e = z.tam[p.trim()]?.takeIf { !YER.containsMatchIn(it) } ?: sar(p) { z.oz[it] }?.takeIf { it != p }; if (e != null) break }; j-- }
            // sonra satırın bütünü (içinde ayraç olan kalıplar), sonra tek parça
            if (e == null && derin < 2 && (i == 0 || '\n' in ay[i - 1].value)) { j = i; while (j < ay.size && '\n' !in ay[j].value) j++
                if (j > i && (i > 0 || j < ay.size)) { val p = s.substring(bas[i], son[j]); if (!arapca(p)) e = kalip(p.trim(), derin + 1, false, z.kenarli) ?: sar(p) { kalip(it, derin + 1, false) }?.takeIf { it != p } } }
            if (e == null) { j = i; val p = s.substring(bas[i], son[i]); if (harfli(p) && !arapca(p)) { e = cevir(p, derin + 1); if (e == null && izle) synchronized(eksik) { eksik += p } }; if (e == null) { sb.append(p); if (i < ay.size) sb.append(ay[i].value); i++; continue } }
            oldu = true; sb.append(e); if (j < ay.size) sb.append(ay[j].value); i = j + 1
        }
        return if (oldu) sb.toString() else null
    }
}

/** Uygulamanın yazı görünümü: verilen Türkçe metni seçili dilde gösterir */
@SuppressLint("AppCompatCustomView")
class MetinView(ctx: Context) : TextView(ctx) {
    override fun setText(t: CharSequence?, type: BufferType?) = super.setText(Dil.c(t), type)
    override fun setContentDescription(t: CharSequence?) = super.setContentDescription(Dil.c(t))
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i)
        // seçili olmak ayrıca söylenir; dokunulan yazı "düğme" diye okunur
        val s = Okunur.soz(contentDescription ?: text ?: "", isClickable); if (s.ad.isNotEmpty() && s.ad != text?.toString()) i.contentDescription = s.ad
        if (s.secili) { i.isCheckable = true; i.isChecked = true }
        if (isClickable) i.className = "android.widget.Button" }
}

/** Ekran okuyucu (TalkBack) için: yalnız simgeden oluşan düğmelere ad, satır başı ve sonundaki süs işaretlerini atma */
object Okunur {
    class Soz(val ad: String, val secili: Boolean)
    private val AD = mapOf("✕" to "Kapat", "×" to "Kapat", "✖" to "Kapat", "‹" to "Geri", "←" to "Geri", "›" to "İleri", "→" to "İleri", "+" to "Ekle", "−" to "Azalt", "-" to "Azalt", "–" to "Azalt", "⋯" to "Seçenekler", "⋮" to "Seçenekler",
        "⚙" to "Ayarlar", "?" to "Nasıl kullanılır?", "✎" to "Düzenle", "≡" to "Sırala", "▲" to "Yukarı", "▼" to "Aşağı", "↑" to "Yukarı", "↓" to "Aşağı", "★" to "Favori, seçili", "☆" to "Favori", "✓" to "Tamam", "♡" to "Beğen", "♥" to "Beğenildi", "⌕" to "Ara", "↩" to "Geri dön", "⟲" to "Yenile", "↻" to "Yenile")
    private val BAS = charArrayOf('✓', '●', '○', '☑', '☐', '•', '▾', '▸', '›', '‹', ' ')
    fun soz(t: CharSequence, tiklanir: Boolean): Soz { val s = t.toString().trim()
        AD[s]?.let { return if (tiklanir) Soz(Dil.t(it), false) else Soz("", false) }
        return Soz(s.trimStart(*BAS).trimEnd('›', '▾', '▸', ' ').ifEmpty { s }, tiklanir && (s.startsWith("✓") || s.startsWith("●") || s.startsWith("☑"))) }
}
