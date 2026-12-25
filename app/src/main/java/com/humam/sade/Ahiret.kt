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

    val ICTEN = "Allah'a, kabul edileceğine kesin inanarak dua edin. Bilin ki Allah, gafil ve oyalanan bir kalpten gelen duayı kabul etmez." to "Tirmizî, Daavât 65 (3479)"
    private val KEHF = "Kim Cuma günü Kehf sûresini okursa, iki Cuma arası onun için bir nurla aydınlatılır." to "Hâkim, el-Müstedrek; Beyhakî, es-Sünenü'l-kübrâ"
    private val EMR = "Sizden kim bir kötülük görürse onu eliyle düzeltsin; gücü yetmezse diliyle; ona da gücü yetmezse kalbiyle buğzetsin." to "Müslim, Îmân 78 (49)"

    /** Seviyeler: plan temposu ve öncelik buna göre */
    val LEVELS = listOf(
        "Yeni başlıyorum" to "Namazı düzenli kılmıyorum; önce beş vakit",
        "Kılıyorum, eksiklerim var" to "Bazı vakitleri kaçırıyorum",
        "Beş vakit kılıyorum" to "Düzenli kılıyorum, gelişmek istiyorum",
        "Derinleşmek istiyorum" to "Farzlar ve birçok sünnet oturdu; ilim, ihya, hizmet",
    )
    /** 0..3; eski planlarda namaz cevabından türetilir */
    val level: Int get() = Yol.num("ayLevel", when (Yol.num("ayNamaz", 1)) { 0 -> 2; 1 -> 1; else -> 0 })
    /** Aynı anda yerleşmekte olabilecek yeni amel sayısı */
    private fun pace() = intArrayOf(1, 1, 2, 3)[level.coerceIn(0, 3)]
    /** Kaza takibi: yeni başlayana beş vakit oturunca açılır (kayıt arka planda tutulur) */
    val kazaOn: Boolean get() = !done || level >= 1

    /** Yolun parçası: anahtar, ad, açıklama, grup, haftalık mı */
    class Item(val key: String, val title: String, val sub: String, val group: String, val weekly: Boolean = false)

    /** Yolun tamamı (anketteki sırayla). Farz namaz burada yok: o ilk günden, herkes için. */
    val ITEMS = listOf(
        Item("sunnet", "Müekked sünnetler", "Farzların yanında, Peygamberimizin ﷺ devam ettiği sünnetler", "Namazın yanında"),
        Item("tesbihat", "Tesbihat", "Farzdan sonra 33'er", "Namazın yanında"),
        Item("meal", "Kur'an meali", "Türkçesinden anlayarak, günde birkaç sayfa", "Kur'an ve ilim"),
        Item("kuran", "Kur'an okuma ve hatim", "Arapçasından sayfa sayfa", "Kur'an ve ilim"),
        Item("hadis", "Günün hadisi", "Her gün bir hadis", "Kur'an ve ilim"),
        Item("ezber", "Ezber", "Sure ve ayet ezberi, aralıklı tekrar", "Kur'an ve ilim"),
        Item("kitap", "Kitap okuma", "Günlük sayfa", "Kur'an ve ilim"),
        Item("arapca", "Günün Arapçası", "Bir ifade", "Kur'an ve ilim"),
        Item("zikir", "Zikir", "Günlük tesbih hedefi", "Zikir ve dua"),
        Item("icten", "İçten dua", "Dilinle değil kalbinle: ne istediğini bilerek, kabulüne inanarak", "Zikir ve dua"),
        Item("nafile", "Gece namazı, kuşluk", "Haftada bir iki geceyle başlar", "Nafile"),
        Item("oruc", "Nafile oruç", "Pazartesi-perşembe, eyyâm-ı bîz", "Nafile", true),
        Item("kehf", "Cuma Kehf sûresi", "Her Cuma", "Haftalık", true),
        Item("toplum", "Cemaat, sohbet, iyiliği tavsiye", "Haftada bir hatırlatma ve soru; puanlanmaz", "Haftalık", true),
        Item("infak", "İnfak", "Seçtiğin günlerde; tutar sorulmaz", "Haftalık", true),
        Item("sunnetler", "Unutulmuş sünnetler", "Her hafta bir sünneti ihya", "Haftalık", true),
        Item("benna", "On Tavsiye", "Hasan el-Bennâ'nın on tavsiyesi, haftada biri", "Haftalık", true),
        Item("muhasebe", "Niyet ve muhasebe", "Sabah niyet, akşam kısa muhasebe", "Kendin ve kardeşlerin"),
        Item("ilgi", "Hal hatır", "Kimi ne zamandır aramadın", "Kendin ve kardeşlerin", true),
        Item("spor", "Spor", "Haftalık hedef; beden emanettir", "Kendin ve kardeşlerin", true),
    )
    /** Sıradakilerin önceliği: farza yakın olan önce, sonra Kur'an ve zikir, sonra nafile ve hizmet */
    private val PRIORITY = listOf("sunnet", "tesbihat", "meal", "kuran", "zikir", "icten", "hadis", "ezber", "nafile", "kehf", "oruc",
        "toplum", "muhasebe", "sunnetler", "infak", "ilgi", "kitap", "arapca", "benna", "spor")
    /** Yeni adım neye bağlanır: alışkanlık var olan bir ibadetin ardına eklenince tutar */
    val ANCHOR = mapOf(
        "sunnet" to "Farzla birlikte: sabahın ve öğlenin öncesi, akşamın ve yatsının sonrası",
        "tesbihat" to "Her farzın ardından, kalkmadan",
        "meal" to "Sabah namazından sonra",
        "kuran" to "Sabah namazından sonra, mealden önce",
        "zikir" to "Akşam namazından sonra",
        "icten" to "Yatsıdan sonra ya da secdede",
        "hadis" to "Öğle namazından sonra",
        "ezber" to "Ezberini sünnet namazlarında oku",
        "kitap" to "Yatmadan önce",
        "arapca" to "Kahvaltıda",
        "nafile" to "Yatsıdan sonra iki rekât; alışınca teheccüd",
        "oruc" to "Pazar ve çarşamba akşamı niyet, sahur",
        "kehf" to "Cuma, öğle namazından önce",
        "toplum" to "Cuma namazı ve haftalık sohbet",
        "muhasebe" to "Sabah namazından sonra niyet, yatmadan muhasebe",
        "infak" to "Seçtiğin günde, sabah",
        "sunnetler" to "Haftanın başında bir sünnet seç",
        "ilgi" to "Cuma akşamı bir arama",
        "benna" to "Haftanın başında",
        "spor" to "Sabah ya da ikindiden sonra",
    )

    /** Anket cevapları. status: 0 zaten yapıyorum · 1 henüz değil (sıraya girer) · 2 şimdilik dışarıda */
    class Answers(val level: Int, val read: Int, val status: Map<String, Int>, val goals: Map<String, Int>)

    class Plan(val base: List<String>, val queue: List<String>, val out: List<String>)

    fun plan(a: Answers): Plan {
        val st = { k: String -> a.status[k] ?: 1 }
        return Plan(
            ITEMS.map { it.key }.filter { st(it) == 0 },
            PRIORITY.filter { st(it) == 1 },
            PRIORITY.filter { st(it) == 2 })
    }

    /** Plan uygulanır: yapılanlar ilk günden açık ve korunur; gerisi sırayla, kişinin temposunda */
    fun apply(a: Answers) {
        val p = plan(a)
        Yol.setFlag("namaz", true)
        for (it in ITEMS) Yol.setFlag(it.key, it.key in p.base)
        Yol.setNum("namazSet", 31)
        // seçilen hedefler bugünden başlar; 3 hafta devam edince "oturdu" sayılır (beyana değil davranışa bakılır)
        for (k in p.base) Yol.setText("ayAdd_$k", Yol.dayKey())
        for ((k, gk) in GOALS) Yol.setNum(gk, if (k in p.base) a.goals[k] ?: if (k == "kitap") 10 else 2 else if (k == "kitap") 5 else 1)
        for (k in GOALS.keys) Yol.setText("ayGoal_$k", Yol.dayKey())
        Yol.setNum("ayLevel", a.level); Yol.setText("ayLvlAt", Yol.dayKey())
        Yol.setNum("ayProfile", minOf(a.level, 2)); Yol.setNum("ayRead", a.read)
        Yol.setNum("ayNamaz", when (a.level) { 0 -> 3; 1 -> 1; else -> 0 })
        Yol.setText("ayBase", JSONArray(p.base).toString())
        Yol.setText("ayQueue", JSONArray(p.queue).toString())
        Yol.setText("ayOut", JSONArray(p.out).toString())
        Yol.setText("ayStart", Yol.dayKey()); Yol.setText("ayLastStep", Yol.dayKey()); Yol.setText("ayOutAsk", Yol.dayKey())
        Yol.setFlag("farzAll1", true)
        Yol.setFlag("ayDone", true)
        Db.featYol = true
    }

    private fun list(key: String): MutableList<String> = runCatching {
        val arr = JSONArray(Yol.text(key, "[]")); (0 until arr.length()).map { arr.getString(it) }.toMutableList()
    }.getOrDefault(mutableListOf())
    private fun queue() = list("ayQueue")
    private fun saveQueue(l: List<String>) = Yol.setText("ayQueue", JSONArray(l).toString())
    fun base(): List<String> = list("ayBase")
    fun out(): MutableList<String> = list("ayOut")
    private fun isBase(k: String) = k in base()
    /** Sıraya önceliğine göre yerleştir */
    private fun enqueue(k: String) {
        val q = queue().apply { remove(k) }
        val pk = PRIORITY.indexOf(k)
        val at = q.indexOfFirst { PRIORITY.indexOf(it) > pk }.let { if (it < 0) q.size else it }
        q.add(at, k); saveQueue(q)
    }

    /** Kişinin hedefinden seçtiği amel plana girer: sıradan düşer, bugünden sayılır. hedef: günlük sayfa (0: dokunma) */
    fun ekle(k: String, hedef: Int = 0) {
        val once = Yol.on(k)
        if (!once) { Yol.setFlag(k, true); Yol.setText("ayAdd_$k", Yol.dayKey()) }
        saveQueue(queue().apply { remove(k) }); Yol.setText("ayOut", JSONArray(out().apply { remove(k) }).toString())
        val gk = GOALS[k] ?: return
        if (hedef > 0 && (!once || Yol.num(gk, if (k == "kitap") 10 else 1) != hedef)) { if (k == "kuran") Yol.setNum("hatimEnd", 0); Yol.setNum(gk, hedef); Yol.setText("ayGoal_$k", Yol.dayKey()) }
    }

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
    private fun namazRate(n: Int): Float { val d = valid("namaz", n); return if (d.isEmpty()) 0f else d.count { Yol.met("namaz", it) == true }.toFloat() / d.size }
    /** Ölçülebilen son n gün: mazeretli günler atlanır, yerine öncekiler gelir */
    private fun valid(k: String, n: Int) = recent(n + 16).filter { Yol.met(k, it) != null }.take(n)
    /**
     * Hedefi hafifletme kararı için oran: hiç işaretleme yapılmamış gün "yapmadı" sayılmaz (unutulmuş olabilir).
     * Yeterli kayıt yoksa 1: kanıt yokken hafifletme önerilmez.
     */
    internal fun metRate(k: String, n: Int): Float { val d = valid(k, n).filter { Yol.touched(it) }; return if (d.size < n / 2) 1f else d.count { Yol.met(k, it) == true }.toFloat() / d.size }

    private fun rejected(id: String) = daysSince(Yol.text("ayNo_$id", "19700101")) < 14
    fun reject(id: String) { if (id.startsWith("out")) outSeen() else Yol.setText("ayNo_$id", Yol.dayKey()) }

    private val NAMES: Map<String, String> get() = ITEMS.associate { it.key to it.title } + mapOf("nafile" to "Gece namazı (haftada bir iki gece)", "oruc" to "Pazartesi-perşembe orucu")
    private fun sozOf(k: String) = when (k) {
        "sunnet" -> NAFILE; "tesbihat" -> TESBIHAT; "nafile" -> GECE; "oruc" -> PZT
        "kuran", "meal", "ezber" -> KURAN; "zikir" -> ZIKIR; "hadis", "kitap", "arapca" -> ILIM
        "sunnetler" -> Sunnetler.IHYA; "ilgi" -> CEMAAT; "icten" -> ICTEN; "kehf" -> KEHF; "toplum" -> EMR; "infak" -> ("Sadaka malı eksiltmez." to "Müslim, Birr 69 (2588)"); else -> DEVAM
    }

    // ---------------------------------------------------------------- oturma (alışkanlık) ölçüsü
    //
    // Bir amel "oturdu" sayılır, eğer:
    //  1) süreklilik: son 14 günün en az 11'inde yapıldı ve üst üste 2 günden uzun boşluk yok (tek eksik gün sorun değil; Lally 2010)
    //  2) ve şunlardan biri: (a) çoğu gün aynı saatlerde yapılıyor (sabit bir işarete bağlanmış: alışkanlığın şartı)
    //                         (b) kişi haftalık soruda "hatırlatmasız / düşünmeden yapıyorum" dedi (otomatiklik, tek soruya indirilmiş)
    //  3) ve yeni amel en az 21 gün, hedef artışı en az 14 gündür yerinde.
    // Aynı anda en çok iki amel "yerleşmekte" olabilir. Farz namaz kademe dışıdır.

    private val MEASURED = listOf("sunnet", "kuran", "meal", "zikir", "icten", "hadis", "kitap", "arapca", "ezber")
    private val GOALS = mapOf("kuran" to "kuranGoal", "meal" to "mealGoal", "kitap" to "kitapGoal")
    private val STEPS = listOf(1, 2, 3, 5, 10, 20)

    private fun ageOf(k: String): Int = daysSince(Yol.text("ayAdd_$k", Yol.text("ayStart", "19700101")))
    private fun goalAge(k: String): Int = daysSince(Yol.text("ayGoal_$k", Yol.text("ayAdd_$k", Yol.text("ayStart", "19700101"))))

    /** Son 14 gün (dün geriye): yapıldı mı */
    private fun hist(k: String): List<Boolean> = valid(k, 14).map { Yol.met(k, it) == true }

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
        if (k !in MEASURED) return ageOf(k) >= 21          // ölçülemeyen amel: yalnızca süre
        if (ageOf(k) < 21 || (k in GOALS && goalAge(k) < 14)) return false
        return continuity(k) && (consistentTime(k) || auto(k) >= 1)
    }

    /** Yerleşmekte olan (henüz oturmamış) ölçülen ameller */
    fun settling(): List<String> = MEASURED.filter { Yol.on(it) && !isBase(it) && !settled(it) }

    /** Zaten yapılan amel aksıyor mu: önce o korunur, yeni adım eklenmez */
    fun lapsing(): List<String> = if (daysSince(Yol.text("ayStart", Yol.dayKey())) < 14) emptyList()
        else MEASURED.filter { Yol.on(it) && isBase(it) && metRate(it, 14) < 0.6f }

    private fun settledCount() = MEASURED.count { Yol.on(it) && settled(it) }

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

    /** Bu haftanın önerisi: seviye, hafifletme, dışarıdakileri hatırlatma, sonra bir adım. Yoksa null. */
    fun suggestion(): Sug? {
        if (!done || daysSince(Yol.text("ayStart", Yol.dayKey())) < 7) return null
        migrate()
        // ---- seviye: tempo kendiliğinden artmaz, önerilir
        val lvAge = daysSince(Yol.text("ayLvlAt", Yol.text("ayStart", Yol.dayKey())))
        val nr = namazRate(14)
        val up = when (level) {
            0 -> lvAge >= 21 && nr >= 0.85f
            1 -> lvAge >= 21 && nr >= 0.93f && (!Yol.on("sunnet") || settled("sunnet")) && settledCount() >= 2
            2 -> lvAge >= 45 && nr >= 0.93f && settledCount() >= 5
            else -> false
        }
        if (up && !rejected("lvl$level")) {
            val nl = level + 1
            val extra = when (nl) {
                1 -> " Kaza takibini de açıyorum: kaçırdıkların sayılır, kıldıkça düşersin."
                3 -> " Artık aynı anda üç amel yerleşebilir."
                else -> " Artık aynı anda iki amel yerleşebilir."
            }
            return Sug("lvl$level", true, "Yeni seviye: ${LEVELS[nl].first}",
                "Son iki haftada beş vaktin neredeyse hepsi kılındı ve amellerin oturdu.$extra", DEVAM) {
                Yol.setNum("ayLevel", nl); Yol.setText("ayLvlAt", Yol.dayKey()); Yol.setNum("ayProfile", minOf(nl, 2))
            }
        }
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
        // ---- dinlendir: sonradan eklenmiş, iki haftadır yarıdan azı tutan amel (zaten yaptıkların dinlendirilmez, korunur)
        MEASURED.filter { it !in GOALS && Yol.on(it) && !isBase(it) && !rejected("down$it") && ageOf(it) >= 14 && metRate(it, 14) < 0.5f }
            .minByOrNull { ageOf(it) }?.let { k ->
                return Sug("down$k", false, "${nameOf(k)}: biraz dinlendirelim mi?",
                    "İki haftadır yarıdan az tuttu. Önce oturmuş amellerini sağlamlaştıralım; sırası gelince yeniden önereceğim.", DEVAM) {
                    Yol.setFlag(k, false); saveQueue(queue().apply { remove(k); add(0, k) })
                }
            }
        // ---- haftada bir: şimdilik dışarıda bıraktıklarından birini hatırlat
        val o = out()
        if (o.isNotEmpty() && daysSince(Yol.text("ayOutAsk", "19700101")) >= 7) {
            val k = o[Yol.num("ayOutIdx", 0) % o.size]
            return Sug("out$k", true, "Şimdilik dışarıda: ${nameOf(k)}",
                "Dışarıda bıraktıklarını haftada bir hatırlatıyorum. Sıraya alayım mı? Sırası gelince, oturmuş amellerinin yanına eklenir.", sozOf(k)) {
                Yol.setText("ayOut", JSONArray(out().apply { remove(k) }).toString()); enqueue(k)
            }
        }
        // ---- bir adım: farz önce (son 14 günün %80'i), zaten yaptıkların aksamıyor, yerleşmekte olan tempoyu aşmıyor
        if (daysSince(Yol.text("ayLastStep", "19700101")) < (if (level >= 3) 5 else 7)) return null
        if (Yol.on("namaz") && nr < 0.8f) return null
        if (lapsing().isNotEmpty()) return null
        if (settling().size >= pace()) return null
        val q = queue()
        q.firstOrNull { !rejected("q$it") }?.let { k ->
            val why = if (settling().isEmpty()) "Amellerin oturdu: son iki haftada neredeyse her gün ve çoğu gün aynı saatlerde." else "Amellerinin çoğu oturdu."
            val anc = ANCHOR[k]?.let { "\n\nNe zaman: $it." } ?: ""
            return Sug("q$k", true, "Yeni adım: ${NAMES[k] ?: k}", "$why Bir tane daha ekleyelim mi?$anc", sozOf(k)) {
                Yol.setFlag(k, true); Yol.setText("ayAdd_$k", Yol.dayKey()); saveQueue(queue().apply { remove(k) })
                if (k in GOALS) { Yol.setNum(GOALS.getValue(k), if (k == "kitap") 5 else 1); Yol.setText("ayGoal_$k", Yol.dayKey()) }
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

    private fun outSeen() { Yol.setText("ayOutAsk", Yol.dayKey()); Yol.setNum("ayOutIdx", Yol.num("ayOutIdx", 0) + 1) }

    fun accept(s: Sug) {
        s.apply()
        if (s.id.startsWith("out")) { outSeen(); return }
        if (!s.id.startsWith("lvl")) Yol.setText("ayLastStep", Yol.dayKey())
        Db.setFlagStr("ayNews", "${Yol.dayKey()}|${s.title}")
    }

    /** Planın şu anki durumu (Planım/Rapor için): (ad, durum) */
    fun status(): List<Pair<String, String>> = MEASURED.filter { Yol.on(it) }.map { k ->
        k to when {
            isBase(k) -> if (k in lapsing()) "aksıyor; önce bu" else "zaten yapıyorsun · korunuyor"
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
                val lines = cur.lines().filter { it.isNotBlank() } + line
                Yol.setText("zikir", lines.joinToString("\n"))
            }
            "Zikrine tekbir-tehlil eklendi (100)."
        }
        else -> ""
    }

    /** Henüz sırası gelmemiş adımlar (plan özeti için) */
    fun laterNames(): List<String> = queue().map { NAMES[it] ?: it }
    fun outNames(): List<String> = out().map { NAMES[it] ?: it }
    fun nameOf(k: String) = NAMES[k] ?: k
}
