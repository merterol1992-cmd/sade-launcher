package com.humam.sade

import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Yıl hedefleri: "Bu yıl nasıl bir kul olmak istiyorum?" ve kulluğun dalları. Yıl aya, ay haftaya, hafta bugüne iner.
 * Ay ve hafta adımı kendi dönemine yazılır; dönem değişince boş gelir ve yeniden sorulur, eskisi silinmez.
 */
object Hedef {
    /** kur: seçilince günlük takibe girecekler ("kuran=2", "nafile", "zikir:Estağfirullah=100"); boşsa yalnız hedef olarak yazılır */
    class Secenek(val ad: String, val ay: String, val hafta: String, vararg val kur: String)
    class Dal(val k: String, val ad: String, val alt: String, val yil: String, val ay: String, val hafta: String, val sec: List<Secenek>)
    val DALLAR = listOf(
        Dal("rab", "Rabbimle", "Namazım, Kur'an'ım, gecem", "Beş vakti vaktinde kılmak", "Sabah namazından sonra bir sayfa", "Üç gece iki rekât", listOf(
            Secenek("Beş vakti vaktinde kılmak", "Her vakti ilk yarım saatte kılmak", "Sabah namazını yedi gün vaktinde kılmak"),
            Secenek("Her gün Kur'an okumak", "Sabah namazından sonra iki sayfa", "Beş gün iki sayfa", "kuran=2"),
            Secenek("Kur'an'ı mealiyle bitirmek", "Her gün iki sayfa meal", "Beş gün iki sayfa meal", "meal=2"),
            Secenek("Gece namazına alışmak", "Haftada iki gece, iki rekât", "Bir gece iki rekât", "nafile"),
            Secenek("Sünnetleri tamamlamak", "Sabahın ve akşamın sünnetini bırakmamak", "Sabahın sünnetini yedi gün kılmak", "sunnet"),
            Secenek("Zikri günüme yerleştirmek", "Akşam namazından sonra yüz istiğfar", "Beş gün yüz istiğfar", "zikir:Estağfirullah=100"))),
        Dal("ilim", "İlim", "Ne öğreneceğim, ne okuyacağım", "Bir siyer, bir akaid kitabı bitirmek", "Kitabın ilk yarısı", "Hafta içi yatmadan üç sayfa", listOf(
            Secenek("Bir siyer kitabı bitirmek", "Siyerin ilk yarısı", "Yatmadan önce on sayfa", "kitap=10"),
            Secenek("İlmihalimi öğrenmek", "Abdest ve namaz bölümleri", "Yatmadan önce beş sayfa", "kitap=5"),
            Secenek("Her gün bir hadis öğrenmek", "Öğle namazından sonra bir hadis", "Beş gün bir hadis", "hadis"),
            Secenek("Yeni sureler ezberlemek", "Bir kısa sure", "Her gün bir ayet", "ezber"),
            Secenek("Arapçaya başlamak", "Her gün bir ifade", "Beş ifade", "arapca"),
            Secenek("Bir hocanın dersine devam etmek", "Dersi ve gününü bulmak", "Bir derse gitmek", "toplum"))),
        Dal("nefs", "Nefsim", "Bırakmak, düzeltmek istediğim. Yalnız sende kalır", "Adını yazmasan da olur", "Onu tetikleyen saati bilmek", "O saatte abdestli olmak", listOf(
            Secenek("İçimdeki o alışkanlığı bırakmak", "Onu tetikleyen saati bilmek", "O saatte abdestli olmak"),
            Secenek("Gözümü korumak", "Telefonu gece başka odada bırakmak", "Yatakta telefon kullanmamak"),
            Secenek("Dilimi gıybetten korumak", "Söz oraya gelince konuyu değiştirmek", "Akşam kendime bir kez sormak", "muhasebe"),
            Secenek("Öfkeme sahip olmak", "Kızınca susup oturmak", "Bir mesajı ertesi güne bırakmak"),
            Secenek("Telefonda vakit öldürmemek", "Akşam yemeğinden sonra telefonsuz bir saat", "Üç akşam telefonsuz bir saat"),
            Secenek("Kibir ve gösterişten arınmak", "Kimsenin bilmediği bir iyilik", "Bir iyiliği gizli yapmak"))),
        Dal("aile", "Ailem", "Eşim, çocuklarım, annem babam", "Sofrada telefonsuz bir ev", "Haftada bir akşam yalnız onlara", "Cuma akşamı birlikte Kur'an", listOf(
            Secenek("Sofrada telefonsuz bir ev", "Akşam yemeğinde telefonlar başka odada", "Üç akşam telefonsuz sofra"),
            Secenek("Annemi babamı ihmal etmemek", "Haftada iki kez aramak", "Bir kez aramak, bir kez uğramak", "ilgi"),
            Secenek("Evde birlikte Kur'an okumak", "Haftada bir akşam, on dakika", "Cuma akşamı birlikte Kur'an"),
            Secenek("Evde cemaatle namaz", "Haftada iki yatsı birlikte", "Bir yatsıyı birlikte kılmak"),
            Secenek("Eşime vakit ayırmak", "Haftada bir akşam yalnız ona", "Bir akşam çay, telefonsuz"),
            Secenek("Çocuklarımla ilgilenmek", "Her gece on dakika hikâye", "Üç gece hikâye"))),
        Dal("kardes", "Kardeşlerim ve ümmet", "Komşu, akraba, yetim, dava", "Her ay bir yetime el uzatmak", "Küs olduğum biriyle barışmak", "Bir hasta ziyareti", listOf(
            Secenek("Bir yetime el uzatmak", "Bir yetimin ihtiyacını karşılamak", "Bir yetim ailesini sormak", "infak"),
            Secenek("Akrabamı ve dostlarımı aramak", "Haftada iki kişi", "Uzun süredir aramadığım birini aramak", "ilgi"),
            Secenek("Kırgın olduğumla barışmak", "İlk adımı ben atmak", "Bir mesaj ya da bir selam"),
            Secenek("Hasta ve yaşlı ziyareti", "Ayda iki ziyaret", "Bir ziyaret"),
            Secenek("Gizli sadaka vermek", "Her hafta küçük bir miktar", "Bir kez, kimse bilmeden", "infak"),
            Secenek("Cemaate ve sohbete devam etmek", "Haftada bir sohbet", "Bu haftaki sohbete gitmek", "toplum"))),
        Dal("beden", "Bedenim ve rızkım", "Sağlık, uyku, helal kazanç", "Erken yatıp erken kalkmak", "23:00'te yatakta olmak", "Üç gün yürüyüş", listOf(
            Secenek("Erken yatıp erken kalkmak", "23:00'te yatakta olmak", "Dört gece 23:00'te yatmak"),
            Secenek("Haftada üç gün yürümek", "Üç gün yarım saat", "İki gün yarım saat", "spor=3"),
            Secenek("Pazartesi perşembe orucu", "Ayda dört gün", "Bir gün oruç", "oruc"),
            Secenek("Ölçülü ve helal yemek", "Akşam sofradan doymadan kalkmak", "Üç akşam ölçülü yemek"),
            Secenek("İşimi hakkıyla yapmak", "Sabah ilk işi ertelemeden bitirmek", "Beş sabah önce en önemli iş"),
            Secenek("Borcumu kapatmak", "Borçları bir kâğıda yazmak", "En küçüğünden başlamak"))))

    // ---------------------------------------------------------------- hedefi günlük takibe bağlama

    private val SAYFA = mapOf("kuran" to "Kur'an", "meal" to "meal", "kitap" to "kitap")
    /** "kuran=2" → "Her gün 2 sayfa Kur'an" */
    fun anlat(t: String): String { val k = t.substringBefore('='); val n = t.substringAfterLast('=', "").toIntOrNull() ?: 0
        return when { k in SAYFA -> "Her gün $n sayfa ${SAYFA[k]}"; k.startsWith("zikir:") -> "${k.drop(6)}, günde $n"; k == "spor" -> "Haftada $n gün spor"; k == "toplum" -> "Cemaat ve sohbet hatırlatması"; else -> Ahiret.nameOf(k) } }
    private fun simdiki(k: String) = when (k) { "kuran" -> Yol.kuranGoal; "meal" -> Yol.mealGoal; "kitap" -> Yol.kitapGoal; else -> Yol.sporGoal }
    /** Zaten bu hâliyle takipteyse yeniden sorulmaz */
    fun takipte(t: String): Boolean { val k = t.substringBefore('='); val n = t.substringAfterLast('=', "").toIntOrNull() ?: 0
        return if (k.startsWith("zikir:")) Yol.on("zikir") && Zikirler.yeri(k.drop(6)) >= 0 else Yol.on(k) && (k !in SAYFA && k != "spor" || simdiki(k) >= n) }
    /** Sayfa hedefini küçültüyor mu */
    fun azaltir(t: String): Boolean { val k = t.substringBefore('='); return k in SAYFA && Yol.on(k) && (t.substringAfter('=').toIntOrNull() ?: 99) < simdiki(k) }
    fun kur(t: String) { val k = t.substringBefore('='); val n = t.substringAfterLast('=', "").toIntOrNull() ?: 0
        if (k.startsWith("zikir:")) { val i = Zikirler.yeri(k.drop(6)); if (i < 0) Zikirler.ekle(k.drop(6), n) else { if (n > 0) Zikirler.hedefKoy(i, n); if (!Yol.on("zikir")) Ahiret.ekle("zikir") } }
        else { if (k == "spor" && n > 0) Yol.setNum("sporGoal", n); Ahiret.ekle(k, n) } }

    /** Günde bir hatırlatma: 0 sabah … 4 yatsı namazından sonra; -1 kapalı */
    var vakit: Int
        get() = Yol.num("hedefVakit", -1)
        set(v) = Yol.setNum("hedefVakit", v)
    val VAKIT = listOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")
    /** Hatırlatmada yazacaklar: bu haftanın adımları ve bugün eksik kalan okuma, zikir */
    fun hatirlat(): List<String> { val o = Yol.day()
        return (adimlar("hafta").filter { it.first.k != "nefs" }.map { it.second } + listOf("kuran", "meal", "kitap").filter { Yol.on(it) && Yol.met(it, o) == false }.map { anlat("$it=${simdiki(it)}") } +
            (if (Yol.on("zikir") && Yol.met("zikir", o) == false) listOf("Zikrini tamamlamak") else emptyList())).distinct().take(4) }

    /** Aralık ayında gelecek yıl, yoksa bu yıl */
    fun yil(c: Calendar = Calendar.getInstance()): Int = c.get(Calendar.YEAR) + if (c.get(Calendar.MONTH) == Calendar.DECEMBER) 1 else 0
    fun ayKey(c: Calendar = Calendar.getInstance()): String = String.format(Locale.US, "%d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    fun ayAd(c: Calendar = Calendar.getInstance()): String = java.text.SimpleDateFormat("LLLL", Dil.yerel).format(c.time)
    /** Haftanın pazartesisi */
    fun haftaKey(c0: Calendar = Calendar.getInstance()): String { val c = c0.clone() as Calendar; c.add(Calendar.DAY_OF_MONTH, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7)); return String.format(Locale.US, "%d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) }

    private fun oku(y: Int = yil()): JSONObject = runCatching { JSONObject(Yol.text("hedef_$y")) }.getOrDefault(JSONObject())
    private fun yaz(f: (JSONObject) -> Unit) { val o = oku(); f(o); Yol.setText("hedef_${yil()}", o.toString()) }

    var cumle: String
        get() = oku().optString("cumle")
        set(v) = yaz { it.put("cumle", v.trim()) }
    /** kat: "yil", "ay", "hafta" */
    private fun anahtar(dal: String, kat: String) = when (kat) { "ay" -> "$dal|ay|${ayKey()}"; "hafta" -> "$dal|hafta|${haftaKey()}"; else -> "$dal|yil" }
    fun al(dal: String, kat: String): String = oku().optString(anahtar(dal, kat))
    fun koy(dal: String, kat: String, v: String) = yaz { val k = anahtar(dal, kat); if (v.isBlank()) it.remove(k) else it.put(k, v.trim()) }
    fun dolu(): List<Dal> = DALLAR.filter { al(it.k, "yil").isNotEmpty() }
    /** Bu dönemin adımları: (dal, metin) */
    fun adimlar(kat: String): List<Pair<Dal, String>> = DALLAR.mapNotNull { d -> al(d.k, kat).takeIf { it.isNotEmpty() }?.let { d to it } }
    /** Yıl hedefi var ama bu ay için adım yazılmamış dallar */
    fun ayBekleyen(): List<Dal> = dolu().filter { al(it.k, "ay").isEmpty() }

    fun sayi(k: String, d: Int): Int = oku().optInt("n_$k", d)
    fun sayiKoy(k: String, v: Int) = yaz { it.put("n_$k", v) }

    /** Sayfa hedefini güne indirir: hafta içi n, hafta sonu 2n. Dönüş: (hafta içi sayfa, kaç hafta pay kalır) */
    fun bol(toplam: Int, haftaIci: Int, haftaSonu: Int): Pair<Int, Int> {
        val birim = (haftaIci + 2 * haftaSonu).coerceAtLeast(1)
        val n = ((toplam + birim - 1) / birim).coerceAtLeast(1)
        return n to ((n * birim - toplam) / (n * 9)).coerceAtLeast(0)
    }
    /** Hedef yılında kalan hafta içi ve hafta sonu günleri */
    fun gunler(c0: Calendar = Calendar.getInstance()): Pair<Int, Int> {
        val y = yil(c0); val c = (c0.clone() as Calendar); if (c.get(Calendar.YEAR) < y) c.set(y, Calendar.JANUARY, 1)
        var a = 0; var b = 0
        while (c.get(Calendar.YEAR) == y) { if (c.get(Calendar.DAY_OF_WEEK).let { it == Calendar.SATURDAY || it == Calendar.SUNDAY }) b++ else a++; c.add(Calendar.DAY_OF_MONTH, 1) }
        return a to b
    }

    // ---------------------------------------------------------------- yapay zekâ ile bölme (komut kopyalanır, cevap yapıştırılır)

    const val ISARET = "HEDEF PLANI"
    val SURE = listOf(10, 20, 40, 60)
    val ZAMAN = listOf("Sabah erken", "Öğle arası", "Akşam saatleri", "Yatmadan önce", "Hafta sonu")
    val TEMPO = listOf("Yeni başlıyorum", "Bazen yapıyorum, aksıyor", "Düzenliyim, artırmak istiyorum")
    /** Yapay zekânın plana ekleyebileceği ameller: cevaptaki adı → anahtar */
    private val EKLENIR = linkedMapOf("Sünnet namazlar" to "sunnet", "Tesbihat" to "tesbihat", "Gece namazı" to "nafile", "Günün hadisi" to "hadis", "Ezber" to "ezber", "Günün Arapçası" to "arapca",
        "Nafile oruç" to "oruc", "İnfak" to "infak", "Hal hatır" to "ilgi", "Akşam muhasebesi" to "muhasebe")
    private val GUNLUK = linkedMapOf("Kur'an" to "kuran", "Meal" to "meal", "Kitap" to "kitap")

    /** Yarım kalan plan hazırlığı. step: 0 sorular · 1 cevabı bekle · 2 önizleme */
    class Taslak(var step: Int = 0, var sure: Int = 1, var zaman: Set<Int> = setOf(2), var tempo: Int = 1, var not: String = "", var cevap: String = "", var at: Long = System.currentTimeMillis())
    fun taslakYaz(t: Taslak?) = Db.setFlagStr("planTaslak", if (t == null) "" else JSONObject().put("s", t.step).put("d", t.sure).put("z", t.zaman.joinToString(",")).put("p", t.tempo).put("n", t.not).put("c", t.cevap).put("at", t.at).toString())
    fun taslak(): Taslak? = runCatching { val o = JSONObject(Db.flagStr("planTaslak").ifEmpty { return null })
        Taslak(o.optInt("s"), o.optInt("d", 1), o.optString("z").split(',').mapNotNull { it.toIntOrNull() }.toSet(), o.optInt("p", 1), o.optString("n"), o.optString("c"), o.optLong("at")) }.getOrNull()
    /** Komut verilmiş, plan henüz kurulmamış (iki gün) */
    fun bekleyen(): Taslak? = taslak()?.takeIf { it.step >= 1 && System.currentTimeMillis() - it.at < 48 * 3_600_000L }

    /** Komuta girecek hedefler; "Nefsim" dalı hiç girmez */
    fun komutDallari() = dolu().filter { it.k != "nefs" }
    fun komut(t: Taslak = Taslak()): String {
        val d = komutDallari(); val dk = SURE[t.sure.coerceIn(0, 3)]
        val simdi = GUNLUK.filter { Yol.on(it.value) }.map { (ad, k) -> "- $ad: günde ${simdiki(k)} sayfa; son 14 günde ${(1..14).count { Yol.met(k, Yol.day(Yol.dayKey(it))) == true }} gün tuttu" } +
            (if (Yol.on("zikir")) listOf("- Zikir: " + Yol.zikirItems().joinToString(", ") { "${Dil.t(it.first)} ${it.second}" }) else emptyList())
        if (Dil.ceviri) komutDil(d, dk, t, simdi)?.let { return it }
        return """Sen, insanı tanıyan, sabırlı bir planlama danışmanısın. Benim için ${yil()} hedeflerimi güne indiren, gerçekten tutabileceğim bir plan kur.

BENİ TANI
- Bu yıl olmak istediğim kişi: ${cumle.ifEmpty { "(yazmadım)" }}
- Bu işlere ayırabileceğim süre: günde en çok $dk dakika
- Uygun vaktim: ${t.zaman.sorted().mapNotNull { ZAMAN.getOrNull(it) }.joinToString(", ").ifEmpty { "belli değil" }}
- Durumum: ${TEMPO[t.tempo.coerceIn(0, 2)]}${if (t.not.isNotBlank()) "\n- Bilmen gereken: ${t.not.trim()}" else ""}

HEDEFLERİM
${d.joinToString("\n") { x -> "- ${x.ad}: ${al(x.k, "yil")}" + (al(x.k, "ay").takeIf { it.isNotEmpty() }?.let { " (bu ay düşündüğüm: $it)" } ?: "") }}

ŞU AN TAKİP ETTİKLERİM
${simdi.joinToString("\n").ifEmpty { "- Henüz yok" }}

NASIL DÜŞÜN
1. Önce süreyi hesapla: Kur'an 1 sayfa 3 dk, meal 1 sayfa 2 dk, kitap 1 sayfa 2 dk, 100 zikir 5 dk. Günlük toplam $dk dakikayı geçmesin; sığmıyorsa azalt.
2. Az ama devamlı olsun. Aksayan bir şeyi artırma, küçült. İlk ay kolay gelsin.
3. Her adım somut olsun: ne, ne zaman, ne kadar. "Daha çok okumak" yazma; "Akşam namazından sonra 2 sayfa meal" yaz.
4. Adımları var olan bir alışkanlığa bağla (bir namazdan sonra, sofradan kalkınca, yatmadan önce).
5. Bu haftanın adımı, bu ayın adımının ilk küçük parçası olsun; en yoğun günümde bile yapabileyim.
6. Yeni ameli en çok 2 tane ekle. Ayet, hadis, fetva yazma; bana soru sorma.

CEVABIN
Yalnız aşağıdaki satırları yaz. Başına, sonuna açıklama koyma; tablo, yıldız, numara kullanma. Köşeli parantezleri doldur.
$ISARET
${d.joinToString("\n") { "ADIM | ${it.ad} | [bu ayın adımı, en çok 9 kelime] | [bu haftanın adımı, en çok 9 kelime]" }}
GÜNLÜK | Kur'an | [sayfa sayısı ya da 0]
GÜNLÜK | Meal | [sayfa sayısı ya da 0]
GÜNLÜK | Kitap | [sayfa sayısı ya da 0]
ZİKİR | [şunlardan biri: Estağfirullah, Sübhanallahi ve bihamdihî, Salavat, Lâ ilâhe illallâh] | [günlük sayı]
EKLE | [gerekirse şunlardan biri: ${EKLENIR.keys.joinToString(", ")}]
HATIRLAT | [Sabah, Öğle, İkindi, Akşam ya da Yatsı]
BUGÜN | [bugün yapacağım tek küçük iş, en çok 8 kelime]"""
    }

    /** Komutun seçili dildeki hâli (assets/dil/<kod>/plan.txt): {ad} yerlerine değerler konur. Cevapta aranan sözler sözlükten geldiği için cevap da okunur */
    private fun komutDil(d: List<Dal>, dk: Int, t: Taslak, simdi: List<String>): String? {
        var s = Dil.dosya(Db.appCtx, "plan.txt")?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return null
        fun e(x: String) = Dil.t(x)
        for ((k, v) in listOf("yil" to yil().toString(), "cumle" to cumle.ifEmpty { "–" }, "dk" to "$dk", "zaman" to t.zaman.sorted().mapNotNull { ZAMAN.getOrNull(it) }.joinToString(", ") { e(it) }.ifEmpty { "–" },
            "tempo" to e(TEMPO[t.tempo.coerceIn(0, 2)]), "not" to t.not.trim().ifEmpty { "–" },
            "hedefler" to d.joinToString("\n") { x -> "- ${e(x.ad)}: ${al(x.k, "yil")}" + (al(x.k, "ay").takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: "") },
            "simdi" to simdi.joinToString("\n") { e(it) }.ifEmpty { "–" }, "tani" to e(TANI), "isaret" to e(ISARET),
            "adimlar" to d.joinToString("\n") { "${e("ADIM")} | ${e(it.ad)} | [1] | [2]" }, "gunluk" to e("GÜNLÜK"), "kuran" to e("Kur'an"), "meal" to e("Meal"), "kitap" to e("Kitap"),
            "zikir" to e("ZİKİR"), "zikirler" to listOf("Estağfirullah", "Sübhanallahi ve bihamdihî", "Salavat", "Lâ ilâhe illallâh").joinToString(", ") { e(it) },
            "ekle" to e("EKLE"), "eklenir" to EKLENIR.keys.joinToString(", ") { e(it) }, "hatirlat" to e("HATIRLAT"), "vakitler" to VAKIT.joinToString(", ") { e(it) }, "bugun" to e("BUGÜN"))) s = s.replace("{$k}", v)
        return s.trim() }
    private const val TANI = "BENİ TANI"
    /** Panodaki metin bizim komutumuz mu */
    fun komutMu(s: String) = TANI in s || Dil.t(TANI) in s

    /** Cevaptaki plan. kur: günlük takip satırları ("kuran=2") */
    class Plan(val adim: Map<String, Pair<String, String>>, val kur: List<String>, val vakit: Int, val bugun: String)
    private val ETIKET = listOf("adım", "günlük", "zikir", "ekle", "hatırlat", "bugün")
    private fun duz(s: String) = s.lowercase(Locale("tr")).replace('’', '\'').replace('‘', '\'').trim()
    private fun parca(l: String) = l.trim().trim('|', '`', '*', '-', '•', ' ').split('|').map { it.trim().trim('*', '`', '-', '•', '[', ']', ' ') }
    /** Doldurulmadan bırakılmış kalıp satırı */
    private fun bos(l: String) = l.contains('[') && (l.contains("en çok") || l.contains("ya da") || l.contains("şunlardan") || l.contains("günlük sayı") || (Dil.ceviri && Regex("\\[[^\\]]{12,}\\]|\\[[12]\\]").containsMatchIn(l)))
    fun plan(s: String): Plan {
        val adim = coz(s); val kur = ArrayList<String>(); var v = -1; var bugun = ""
        for (l in s.lines()) { val p = parca(l); if (p.size < 2 || bos(l)) continue; val n = Regex("\\d+").find(p.getOrElse(2) { "" })?.value?.toIntOrNull() ?: 0
            when (ETIKET.firstOrNull { Dil.ayni(p[0], it) }) {
                "günlük" -> GUNLUK.entries.firstOrNull { Dil.ayni(p[1], it.key) }?.let { e -> if (n > 0) kur += "${e.value}=${n.coerceAtMost(if (e.value == "kitap") 60 else 20)}" }
                "zikir" -> Zikirler.bul(p[1])?.let { z -> kur += "zikir:${z.ad}=${(if (n > 0) n else z.hedef).coerceAtMost(1000)}" }
                "ekle" -> p[1].split(',').forEach { x -> EKLENIR.entries.firstOrNull { Dil.ayni(x, it.key) }?.let { kur += it.value } }
                "hatırlat" -> v = VAKIT.indexOfFirst { duz(p[1]).startsWith(duz(it)) || (Dil.ceviri && p[1].trim().startsWith(Dil.t(it), true)) }
                "bugün" -> bugun = p[1].take(90)
            } }
        // en çok iki yeni amel, üç zikir: ağır ağır
        val yeni = kur.filter { '=' !in it }.distinct().take(2); val z = kur.filter { it.startsWith("zikir:") }.distinctBy { it.substringBefore('=') }.take(3)
        return Plan(adim, kur.filter { '=' in it && !it.startsWith("zikir:") }.distinctBy { it.substringBefore('=') } + z + yeni, v, bugun)
    }
    fun cevapMi(s: String) = !komutMu(s) && !s.contains("Hedeflerim:") && (s.contains(ISARET) || Dil.t(ISARET) in s || s.lines().count { val p = parca(it); p.size >= 3 && ETIKET.take(3).any { e -> Dil.ayni(p[0], e) } } >= 2) && coz(s).isNotEmpty()
    /** dal → (ay, hafta) */
    fun coz(s: String): Map<String, Pair<String, String>> = s.lines().mapNotNull { l ->
        val p = parca(l).let { if (Dil.ayni(it[0], "adım")) it.drop(1) else it }
        val d = p.firstOrNull()?.let { a -> DALLAR.firstOrNull { Dil.ayni(a, it.ad) } }
        if (d == null || d.k == "nefs" || p.size < 3 || p[1].isEmpty() || bos(l)) null else d.k to (p[1].take(110) to p[2].take(110))
    }.toMap()
}
