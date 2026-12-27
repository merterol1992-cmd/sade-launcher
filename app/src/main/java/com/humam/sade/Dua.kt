package com.humam.sade

import org.json.JSONArray
import org.json.JSONObject

/** Dua defteri kayıtları ve dua metni hazırlatma komutu. Kayıt: t başlık, m uzun metin (isteğe bağlı), o okunuş, a anlam, k kaynak, ok kabul */
object Dua {
    fun list(): MutableList<JSONObject> = runCatching { val a = JSONArray(Yol.text("duaDefter", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.toMutableList() }.getOrDefault(mutableListOf())
    fun save(l: List<JSONObject>) = Yol.setText("duaDefter", JSONArray().apply { l.forEach { put(it) } }.toString())

    /** id >= 0: var olan duanın metni değişir */
    fun put(id: Long, title: String, text: String) {
        Yol.setFlag("duaDefter", true)
        val l = list(); val o = l.firstOrNull { it.optLong("id") == id } ?: JSONObject().put("id", System.currentTimeMillis()).put("at", Yol.dayKey()).also { l += it }
        o.put("t", title.trim().take(200)).put("m", text.trim()); save(l)
    }

    /** Duanın içinde olabilecekler: (düğme, komuttaki karşılığı) */
    val ICERIK = listOf(
        "Tövbe ve istiğfar" to "günahları itiraf edip bağışlanma dileme",
        "Şükür" to "verilen nimetler için şükür",
        "Anne baba" to "anne baba için dua",
        "Aile ve çocuklar" to "eş, çocuklar ve aile için dua",
        "Hastalara şifa" to "hastalar için şifa isteme",
        "Vefat edenler" to "vefat eden müminler için rahmet isteme",
        "Mazlumlar ve ümmet" to "zulüm görenler ve bütün müminler için dua",
        "İlim ve hidayet" to "faydalı ilim, hidayet ve istikamet isteme",
        "Rızık ve bereket" to "helal, bereketli rızık isteme",
        "Ahiret" to "güzel son, kabir ve ahiret için dua",
        "Kur'an'dan bir dua" to "Kur'an'daki dua ayetlerinden birinin Türkçe meali (sûre adı ve ayet numarasıyla)")
    val BOY = listOf("Kısa" to "60-90 kelime", "Orta" to "120-180 kelime", "Uzun" to "250-350 kelime")

    private const val MARK = "DUA METNİ İSTEĞİ"
    fun isPrompt(s: String) = MARK in s || Dil.t(MARK) in s

    fun prompt(konu: String, sec: Set<Int>, boy: Int): String = buildString {
        fun yaz(s: String) { append(Dil.t(s)) }
        yaz(MARK); yaz("\nBenim için Türkçe bir dua metni yaz. Bunu kendim okuyacağım.\n\n")
        yaz("Ne için dua ediyorum: "); append(konu.trim()).append('\n')
        if (sec.isNotEmpty()) { yaz("İçinde şunlar da olsun: "); append(sec.sorted().joinToString("; ") { Dil.t(ICERIK[it].second) }).append('\n') }
        yaz("Uzunluk: "); yaz(BOY[boy.coerceIn(0, 2)].second); append("\n\n")
        yaz("""Usul (bu sırayla):
1. Besmele, ardından Allah'a hamd ve O'nu güzel isimleriyle övme (konuya uygun bir iki isim).
2. Peygamberimize salavat.
3. Kusurunu itiraf ve kısa bir istiğfar.
4. İstekler: önce kendim, sonra yakınlarım, sonra bütün müminler.
5. Sonunda yine salavat, hamd ve "Âmin".

Kurallar:
- Yalnız Allah'tan iste; samimi, sade ve birinci tekil şahısla yaz. Süslü, ağdalı söz kullanma.
- İsteği kararlı söyle; "dilersen ver" deme. Sonucu Allah'ın takdirine ve hayırlısına bırak.
- Beddua, günah ya da akrabalık bağını koparacak bir istek yazma.
- "Peygamberimiz böyle dua ederdi" gibi bir iddia yazma, hadis uydurma. Ayet meali kullanırsan sûre adını ve ayet numarasını yaz; emin değilsen hiç kullanma.
- Belli sayıda okunursa kabul olur gibi vaatler yazma.

Cevapta açıklama, madde işareti ve kalın yazı olmasın. İlk satır "BAŞLIK: " ile başlayan 2-5 kelimelik bir başlık, sonraki satırlar yalnız dua metni olsun.""")
    }

    /** Cevap: (başlık, metin). Başlık satırı yoksa boş gelir. Kod bloğu, kalın yazı ve # işaretleri atılır. */
    fun parse(s: String): Pair<String, String> {
        val lines = s.replace("**", "").lines().map { it.trim().trimStart('#', '>').trim() }.filterNot { it.startsWith("```") }
        val i = lines.indexOfFirst { ':' in it && (it.uppercase(java.util.Locale("tr")).startsWith("BAŞLIK") || Dil.ayni(it.substringBefore(':'), "BAŞLIK")) }
        val t = if (i >= 0) lines[i].substringAfter(':').trim().trim('"', '“', '”') else ""
        // başlıktan önceki "Elbette, işte duan:" gibi giriş cümleleri de atılır
        return t to (if (i >= 0) lines.drop(i + 1) else lines).joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Kopyalanan metin istediğimiz cevap mı (rastgele bir pano içeriği kendiliğinden yapışmasın) */
    fun looksLikeAnswer(s: String) = !isPrompt(s) && s.length > 40 && parse(s).first.isNotEmpty()

    // ---------------------------------------------------------------- yarım kalan hazırlık (yapay zekâya gidilince sayfa kapanabilir)
    class Taslak(var konu: String = "", var sec: Set<Int> = setOf(0), var boy: Int = 0, var step: Int = 0)
    fun taslak(): Taslak? = runCatching { JSONObject(Db.flagStr("duaTaslak").ifEmpty { return null }).let { o ->
        if (System.currentTimeMillis() - o.optLong("at") > 48 * 3_600_000L) return null
        Taslak(o.optString("k"), o.optString("s").split(',').mapNotNull { it.toIntOrNull() }.filter { it in ICERIK.indices }.toSet(), o.optInt("b"), o.optInt("p")) } }.getOrNull()
    fun taslak(t: Taslak?) = Db.setFlagStr("duaTaslak", if (t == null || t.konu.isBlank()) "" else
        JSONObject().put("k", t.konu).put("s", t.sec.joinToString(",")).put("b", t.boy).put("p", t.step).put("at", System.currentTimeMillis()).toString())
}
