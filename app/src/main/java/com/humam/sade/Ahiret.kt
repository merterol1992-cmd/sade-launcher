package com.humam.sade

import org.json.JSONArray
import org.json.JSONObject

/**
 * Ahiret Yolum: kişiye göre kurulan, yavaş yavaş artan plan.
 * Anket (AhiretActivity) profili ve başlangıç parçalarını belirler; kademe motoru haftalık bakar:
 * tutturulduysa bir adım önerir, hiç tutmuyorsa hafifletmeyi önerir. Kullanıcı onaylamadan hiçbir şey değişmez.
 */
object Ahiret {
    val done: Boolean get() = Yol.flag("ayDone", false)
    /** 0 başlangıç · 1 devam · 2 derinleşme (kullanıcıya etiket olarak gösterilmez) */
    val profile: Int get() = Yol.num("ayProfile", 1)
    /** Takip edilen farz vakitleri (bit 0 sabah … bit 4 yatsı) */
    val namazSet: Int get() = Yol.num("namazSet", 31)
    fun vakitOn(i: Int) = namazSet and (1 shl i) != 0

    val HESAP = "Kıyamet gününde kulun hesaba çekileceği ilk ameli onun namazıdır. Eğer namazı düzgün olursa, işi iyi gider ve kazançlı çıkar. Namazı düzgün olmazsa, kaybeder ve zararlı çıkar. Şayet farzlarından bir şey noksan çıkarsa, Rabb'i: 'Kulumun nâfile namazları var mı, bakınız?' der. Farzların eksiği nafilelerle tamamlanır." to "Tirmizî, Mevâkît 188; Ebû Dâvûd, Salât 149"
    val NAFILE = "Farzların eksiği nafilelerle tamamlanır." to "Tirmizî, Mevâkît 188; Ebû Dâvûd, Salât 149"
    val CEMAAT = "Cemaate devam et; kurt, sürüden ayrılan koyunu kapar." to "Ebû Dâvûd, Salât 46 (547)"
    val DEVAM = "Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır." to "Buhârî, Rikâk 18; Müslim, Müsâfirîn 216"
    private val TESBIHAT = "Her namazın ardından 33 sübhânallah, 33 elhamdülillah, 33 Allahu ekber deyip yüzü 'lâ ilâhe illallah…' ile tamamlayanın günahları deniz köpüğü kadar da olsa bağışlanır." to "Müslim, Mesâcid 146 (597)"
    private val GECE = "Farzdan sonra en faziletli namaz gece namazıdır." to "Müslim, Sıyâm 202 (1163)"
    private val PZT = "Ameller pazartesi ve perşembe günleri arz edilir; amelimin oruçluyken arz edilmesini isterim." to "Tirmizî, Savm 44 (747)"
    private val KURAN = "Kur'an okuyun; çünkü o, kıyamet günü okuyanlara şefaatçi olarak gelecektir." to "Müslim, Müsâfirîn 252 (804)"
    private val ZIKIR = "Rabbini anan ile anmayanın durumu, diri ile ölünün durumu gibidir." to "Buhârî, Daavât 66 (6407)"
    private val ILIM = "Kim ilim öğrenmek için bir yola girerse, Allah ona cennete giden yolu kolaylaştırır." to "Müslim, Zikir 38 (2699)"

    /** Ankette sorulan alanlar: anahtar, ad, kısa açıklama */
    val AREAS = listOf(
        Triple("sunnet", "Sünnet namazları", "Farzların yanındaki sünnetler"),
        Triple("tesbihat", "Tesbihat", "Namazdan sonra 33'er"),
        Triple("nafile", "Gece namazı, kuşluk", "Haftada bir iki gece ile başlanır"),
        Triple("meal", "Kur'an meali", "Türkçesinden anlayarak okumak"),
        Triple("kuran", "Kur'an okuma ve hatim", "Arapçasından sayfa sayfa"),
        Triple("ezber", "Ezber", "Sure ve ayet ezberi, aralıklı tekrar"),
        Triple("zikir", "Zikir ve dua", "Günlük tesbih ve dualar"),
        Triple("hadis", "Günün hadisi", "Her gün bir hadis"),
        Triple("sunnetler", "Unutulmuş sünnetler", "Her hafta bir sünneti ihya"),
        Triple("oruc", "Nafile oruç", "Pazartesi-perşembe, sünnet günleri"),
        Triple("infak", "İnfak", "Seçtiğin günlerde yetime, mazluma, ihtiyaç sahibine"),
        Triple("kitap", "Kitap okuma", "Günlük sayfa"),
        Triple("ilgi", "Kardeşlik, hal hatır", "Kimi ne zamandır aramadın"),
        Triple("muhasebe", "Niyet ve muhasebe", "Sabah niyet, akşam kısa muhasebe"),
        Triple("benna", "On Tavsiye", "Hasan el-Bennâ'nın on tavsiyesi, haftada biri"),
        Triple("arapca", "Günün Arapçası", "Bir ifade"),
        Triple("spor", "Spor", "Haftalık hedef"),
    )

    /** Anket cevapları */
    class Answers(
        val namaz: Int,              // 0 düzenli · 1 bazen kaçırıyorum · 2 cuma-bayram · 3 kılmıyorum, başlamak istiyorum
        val startAll: Boolean,       // başlamak isteyen: beş vaktin hepsiyle mi
        val startSet: Int,           // değilse başlanacak vakitler
        val read: Int,               // Kur'an: 0 okuyabiliyorum · 1 öğreniyorum · 2 okuyamıyorum
        val minutes: Int,            // günde ayrılabilecek dakika
        val areas: List<String>,     // seçilen alanlar (sırayla)
    )

    /** Ankete göre plan: (hemen açılanlar, sırası gelince önerilecekler) */
    fun plan(a: Answers): Pair<List<String>, List<String>> {
        val start = ArrayList<String>()
        val later = ArrayList<String>()
        if (a.namaz <= 3) start += "namaz"
        // Kur'an: okuyamayan meal ile başlar
        val readKey = if (a.read == 0) "kuran" else "meal"
        start += readKey
        val cap = when { a.minutes <= 5 -> 2; a.minutes <= 15 -> 3; a.minutes <= 30 -> 5; else -> 99 }
        // namazı oturmamışsa önce namaz: sünnet ve diğerleri sonra
        val order = a.areas.filter { it != readKey }
        for (k in order) {
            val waitNamaz = a.namaz >= 2 && k in listOf("sunnet", "tesbihat", "nafile")
            if (!waitNamaz && start.size < cap) start += k else later += k
        }
        return start to later
    }

    fun profileOf(a: Answers): Int = when {
        a.namaz >= 2 -> 0
        a.namaz == 0 && a.minutes >= 30 && a.areas.size >= 5 -> 2
        else -> 1
    }

    /** Plan uygulanır: parçalar açılır/kapanır, hedefler kurulur, sıradakiler saklanır */
    fun apply(a: Answers) {
        val (start, later) = plan(a)
        val managed = listOf("namaz", "sunnet", "tesbihat", "nafile", "kuran", "meal", "zikir", "hadis", "kitap", "arapca", "oruc", "ezber", "spor", "ilgi", "muhasebe", "benna", "sunnetler", "infak")
        for (k in managed) Yol.setFlag(k, k in start)
        // farz kademeye girmez: beş vakit ilk günden
        Yol.setNum("namazSet", 31)
        for (k in start) Yol.setText("ayAdd_$k", Yol.dayKey())
        val m = a.minutes
        Yol.setNum("kuranGoal", when { m <= 5 -> 1; m <= 15 -> 2; m <= 30 -> 4; else -> 10 })
        Yol.setNum("mealGoal", when { m <= 15 -> 1; m <= 30 -> 2; else -> 5 })
        Yol.setNum("ayProfile", profileOf(a))
        Yol.setNum("ayNamaz", a.namaz); Yol.setNum("ayRead", a.read); Yol.setNum("ayMin", m)
        Yol.setText("ayQueue", JSONArray(later).toString())
        Yol.setText("ayStart", Yol.dayKey()); Yol.setText("ayLastStep", Yol.dayKey())
        Yol.setFlag("ayDone", true)
        Db.featYol = true
    }

    private fun queue(): MutableList<String> = runCatching {
        val arr = JSONArray(Yol.text("ayQueue", "[]")); (0 until arr.length()).map { arr.getString(it) }.toMutableList()
    }.getOrDefault(mutableListOf())
    private fun saveQueue(l: List<String>) = Yol.setText("ayQueue", JSONArray(l).toString())

    // ---------------------------------------------------------------- kademe motoru

    class Sug(val id: String, val up: Boolean, val title: String, val body: String, val soz: Pair<String, String>, val apply: () -> Unit)

    private val fmt = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
    private fun daysSince(key: String): Int {
        val s = runCatching { fmt.parse(key)!!.time }.getOrNull() ?: return 0
        val t = runCatching { fmt.parse(Yol.dayKey())!!.time }.getOrNull() ?: return 0
        return ((t - s + 3_600_000L) / 86_400_000L).toInt()
    }

    private fun recent(n: Int) = (1..n).map { Yol.day(Yol.dayKey(it)) }

    /** Takip edilen vakitlerin hepsi kılınmış gün oranı (son n gün) */
    private fun namazRate(n: Int): Float { val d = recent(n); return d.count { o -> (0..4).filter { vakitOn(it) }.all { o.optBoolean("f$it") } }.toFloat() / n }
    private fun metRate(k: String, n: Int): Float { val d = recent(n); return d.count { Yol.met(k, it) == true }.toFloat() / n }

    private fun rejected(id: String) = daysSince(Yol.text("ayNo_$id", "19700101")) < 14
    fun reject(id: String) = Yol.setText("ayNo_$id", Yol.dayKey())

    private val NAMES = mapOf("sunnet" to "Sünnet namazları", "tesbihat" to "Tesbihat", "nafile" to "Gece namazı (haftada bir iki gece)",
        "meal" to "Kur'an meali", "kuran" to "Kur'an okuma", "ezber" to "Ezber", "zikir" to "Zikir ve dua", "hadis" to "Günün hadisi",
        "sunnetler" to "Unutulmuş sünnetler", "oruc" to "Pazartesi-perşembe orucu", "infak" to "Haftalık infak", "kitap" to "Kitap okuma", "ilgi" to "Hal hatır listesi",
        "muhasebe" to "Niyet ve muhasebe", "benna" to "On Tavsiye", "arapca" to "Günün Arapçası", "spor" to "Spor")
    private fun sozOf(k: String) = when (k) {
        "sunnet" -> NAFILE; "tesbihat" -> TESBIHAT; "nafile" -> GECE; "oruc" -> PZT
        "kuran", "meal", "ezber" -> KURAN; "zikir" -> ZIKIR; "hadis", "kitap", "arapca" -> ILIM
        "sunnetler" -> Sunnetler.IHYA; "ilgi" -> CEMAAT; "infak" -> ("Sadaka malı eksiltmez." to "Müslim, Birr 69 (2588)"); else -> DEVAM
    }

    // ---------------------------------------------------------------- oturma (alışkanlık) ölçüsü
    //
    // Bir amel "oturdu" sayılır, eğer:
    //  1) süreklilik: son 14 günün en az 11'inde yapıldı ve üst üste 2 günden uzun boşluk yok (tek eksik gün sorun değil; Lally 2010)
    //  2) ve şunlardan biri: (a) çoğu gün aynı saatlerde yapılıyor (sabit bir işarete bağlanmış: alışkanlığın şartı)
    //                         (b) kişi haftalık soruda "hatırlatmasız / düşünmeden yapıyorum" dedi (otomatiklik, tek soruya indirilmiş)
    //  3) ve yeni amel en az 21 gün, hedef artışı en az 14 gündür yerinde.
    // Aynı anda en çok iki amel "yerleşmekte" olabilir. Farz namaz kademe dışıdır.

    private val MEASURED = listOf("sunnet", "kuran", "meal", "zikir", "hadis", "kitap", "arapca", "ezber")
    private val GOALS = mapOf("kuran" to "kuranGoal", "meal" to "mealGoal", "kitap" to "kitapGoal")
    private val STEPS = listOf(1, 2, 3, 5, 10, 20)

    private fun ageOf(k: String): Int = daysSince(Yol.text("ayAdd_$k", Yol.text("ayStart", "19700101")))
    private fun goalAge(k: String): Int = daysSince(Yol.text("ayGoal_$k", Yol.text("ayAdd_$k", Yol.text("ayStart", "19700101"))))

    /** Son 14 gün (dün geriye): yapıldı mı */
    private fun hist(k: String): List<Boolean> = recent(14).map { Yol.met(k, it) == true }

    fun continuity(k: String): Boolean {
        val h = hist(k)
        if (h.count { it } < 11) return false
        var run = 0; var worst = 0
        for (x in h) { run = if (x) 0 else run + 1; worst = maxOf(worst, run) }
        return worst <= 2
    }

    /** Çoğu gün aynı saatlerde mi: tamamlanma saatlerinin ortancadan sapması (ortanca) 60 dk'yı geçmiyor */
    fun consistentTime(k: String): Boolean {
        val t = recent(14).mapNotNull { o -> if (Yol.met(k, o) == true && o.has("t_$k")) o.optInt("t_$k") else null }
        if (t.size < 7) return false
        val med = t.sorted()[t.size / 2]
        val dev = t.map { kotlin.math.abs(it - med) }.sorted()[t.size / 2]
        return dev <= 60
    }

    /** Haftalık soru cevabı: 2 evet · 1 çoğu zaman · 0 hayır · -1 yok (14 günden eski cevap sayılmaz) */
    fun auto(k: String): Int = if (daysSince(Yol.text("otoAt_$k", "19700101")) <= 14) Yol.num("oto_$k", -1) else -1
    fun setAuto(k: String, v: Int) { Yol.setNum("oto_$k", v); Yol.setText("otoAt_$k", Yol.dayKey()) }

    fun settled(k: String): Boolean {
        if (!Yol.on(k)) return true
        if (Yol.met(k, Yol.day()) == null) return ageOf(k) >= 21          // ölçülemeyen amel: yalnızca süre
        if (ageOf(k) < 21 || (k in GOALS && goalAge(k) < 14)) return false
        return continuity(k) && (consistentTime(k) || auto(k) >= 1)
    }

    /** Yerleşmekte olan (henüz oturmamış) ölçülen ameller */
    fun settling(): List<String> = MEASURED.filter { Yol.on(it) && !settled(it) }

    /** Haftalık otomatiklik sorusu sorulacak amel: en az 14 gündür var, süreklilik tamam ama saat tutarlılığı yok, 7 günde bir */
    fun autoQuestion(): String? {
        if (!done) return null
        return MEASURED.firstOrNull { k ->
            Yol.on(k) && ageOf(k) >= 14 && !consistentTime(k) && hist(k).count { it } >= 9 &&
                daysSince(Yol.text("otoAt_$k", "19700101")) >= 7
        }
    }

    /** Farz beş vakit ilk günden: eski "birkaç vakitle başla" planları bir kez beş vakte geçer */
    fun migrate() {
        if (Yol.flag("farzAll1", false)) return
        Yol.setFlag("farzAll1", true)
        if (namazSet != 31) Yol.setNum("namazSet", 31)
        for (k in MEASURED) if (Yol.on(k) && Yol.text("ayAdd_$k", "").isEmpty()) Yol.setText("ayAdd_$k", Yol.text("ayStart", Yol.dayKey()))
    }

    /** Bu haftanın önerisi: önce hafifletme, sonra oturmuşsa bir adım. Yoksa null. */
    fun suggestion(): Sug? {
        if (!done || daysSince(Yol.text("ayStart", Yol.dayKey())) < 7) return null
        migrate()
        // ---- hafiflet: son 7 günde yarıdan azı tuttuysa sayısal hedef bir basamak iner (tek eksik gün sayılmaz)
        for ((k, gk) in GOALS) {
            if (!Yol.on(k) || rejected("down$k") || goalAge(k) < 7) continue
            val g = Yol.num(gk, 1)
            if (g > 1 && metRate(k, 7) < 0.5f) {
                val ng = STEPS.lastOrNull { it < g } ?: 1
                return Sug("down$k", false, "${nameOf(k)}: günde $g yerine $ng sayfa",
                    "Bu hafta hedef çoğu gün tutmadı. Tutabileceğin bir hedefle devam edelim; oturunca yeniden artırırız.", DEVAM) {
                    Yol.setNum(gk, ng); Yol.setText("ayGoal_$k", Yol.dayKey())
                }
            }
        }
        // ---- dinlendir: iki haftadır yarıdan azı tutan ölçülen amel, en son ekleneni önce
        MEASURED.filter { it !in GOALS && Yol.on(it) && !rejected("down$it") && ageOf(it) >= 14 && Yol.met(it, Yol.day()) != null && metRate(it, 14) < 0.5f }
            .minByOrNull { ageOf(it) }?.let { k ->
                return Sug("down$k", false, "${nameOf(k)}: biraz dinlendirelim mi?",
                    "İki haftadır yarıdan az tuttu. Önce oturmuş amellerini sağlamlaştıralım; sırası gelince yeniden önereceğim.", DEVAM) {
                    Yol.setFlag(k, false); saveQueue(queue().apply { remove(k); add(0, k) })
                }
            }
        // ---- bir adım: farz önce (son 14 günün %80'i), yerleşmekte olan en çok bir amel, son adımdan en az 7 gün
        if (daysSince(Yol.text("ayLastStep", "19700101")) < 7) return null
        if (Yol.on("namaz") && namazRate(14) < 0.8f) return null
        if (settling().size >= 2) return null
        val q = queue()
        q.firstOrNull { !rejected("q$it") }?.let { k ->
            val why = if (settling().isEmpty()) "Amellerin oturdu: son iki haftada neredeyse her gün ve çoğu gün aynı saatlerde." else "Amellerinin çoğu oturdu."
            return Sug("q$k", true, "Yeni adım: ${NAMES[k] ?: k}", "$why Bir tane daha ekleyelim mi?", sozOf(k)) {
                Yol.setFlag(k, true); Yol.setText("ayAdd_$k", Yol.dayKey()); saveQueue(queue().apply { remove(k) })
            }
        }
        // ---- hedefi büyüt: yalnızca oturmuş sayısal hedef
        for ((k, gk) in GOALS) {
            if (!Yol.on(k) || rejected("up$k") || !settled(k)) continue
            val g = Yol.num(gk, 1)
            val ng = STEPS.firstOrNull { it > g } ?: continue
            return Sug("up$k", true, "${nameOf(k)}: günde $g yerine $ng sayfa", "Hedefin oturdu. Bir basamak artıralım mı?", KURAN) {
                Yol.setNum(gk, ng); Yol.setText("ayGoal_$k", Yol.dayKey())
            }
        }
        return null
    }

    fun accept(s: Sug) { s.apply(); Yol.setText("ayLastStep", Yol.dayKey()); Db.setFlagStr("ayNews", "${Yol.dayKey()}|${s.title}") }

    /** Planın şu anki durumu (Planım/Rapor için): (ad, durum) */
    fun status(): List<Pair<String, String>> = MEASURED.filter { Yol.on(it) }.map { k ->
        k to when {
            settled(k) -> "oturdu"
            ageOf(k) < 21 -> "yerleşiyor · ${ageOf(k)}. gün"
            !continuity(k) -> "süreklilik bekleniyor (14 günde ${hist(k).count { it }})"
            else -> "saat ya da soru bekleniyor"
        }
    }

    /** Mübarek zaman sayfasındaki "Plana ekle"; dönen metin kullanıcıya gösterilir */
    fun planAdd(id: String): String = when (id) {
        "oruc2" -> { Yol.setFlag("oruc", true); Rehber.setGoal(Rehber.Advice("oruc", "Bu hafta oruç", "", PZT.first, PZT.second, 2)); "Haftanın hedefi: 2 gün oruç. Ahiret Yolum'da görünür." }
        "kuran5" -> { Yol.setFlag("kuran", true); Rehber.setGoal(Rehber.Advice("kuran", "Her gün Kur'an", "", KURAN.first, KURAN.second, 5)); "Haftanın hedefi: 5 gün Kur'an." }
        "ramazan" -> {
            Yol.setFlag("kuran", true)
            if (!Yol.flag("ramGoal", false)) { Yol.setNum("kuranGoalOld", Yol.kuranGoal); Yol.setFlag("ramGoal", true) }
            Yol.setNum("kuranGoal", 20); "Ramazan boyunca günde 20 sayfa; bayramda eski hedefine dönülür."
        }
        "tekbir" -> {
            Yol.setFlag("zikir", true)
            val line = "Allâhu ekber, lâ ilâhe illallâh, elhamdülillâh = 100"
            val cur = Yol.text("zikir", Yol.zikirItems().joinToString("\n") { "${it.first} = ${it.second}" })
            if (!cur.contains("Allâhu ekber, lâ ilâhe")) {
                val lines = cur.lines().filter { it.isNotBlank() }.take(4) + line
                Yol.setText("zikir", lines.joinToString("\n"))
            }
            "Zikrine tekbir-tehlil eklendi (100)."
        }
        else -> ""
    }

    /** Henüz sırası gelmemiş adımlar (plan özeti için) */
    fun laterNames(): List<String> = queue().map { NAMES[it] ?: it }
    fun nameOf(k: String) = NAMES[k] ?: k
}
