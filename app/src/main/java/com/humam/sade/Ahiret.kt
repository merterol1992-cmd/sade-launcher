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
        Yol.setNum("namazSet", if (a.namaz >= 2 && !a.startAll) a.startSet.coerceIn(1, 31) else 31)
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

    /** Bu haftanın önerisi: önce hafifletme, sonra bir adım. Yoksa null. */
    fun suggestion(): Sug? {
        if (!done || daysSince(Yol.text("ayStart", Yol.dayKey())) < 7) return null
        // ---- hafiflet: iki haftadır neredeyse hiç tutmayan sayısal hedef
        for ((k, gk, name) in listOf(Triple("kuran", "kuranGoal", "Kur'an"), Triple("meal", "mealGoal", "Meal"), Triple("kitap", "kitapGoal", "Kitap"))) {
            if (!Yol.on(k) || rejected("down$k")) continue
            val g = Yol.num(gk, 1)
            if (g > 1 && metRate(k, 14) <= 0.25f) {
                val ng = (g / 2).coerceAtLeast(1)
                return Sug("down$k", false, "$name: günde $g yerine $ng sayfa",
                    "İki haftadır bu hedef çoğu gün tutmadı. Tutamadığın hedef seni yorar; tutabileceğin bir hedefle devam edelim.", DEVAM) {
                    Yol.setNum(gk, ng)
                }
            }
        }
        for (k in listOf("zikir", "hadis", "arapca", "ezber", "sunnetler")) {
            if (!Yol.on(k) || rejected("down$k") || Yol.met(k, Yol.day()) == null && k != "sunnetler") continue
            if (k != "sunnetler" && metRate(k, 14) <= 0.1f) {
                return Sug("down$k", false, "${NAMES[k]}: şimdilik kenara alalım mı?",
                    "İki haftadır neredeyse hiç işaretlenmedi. Önce oturan adımları sağlamlaştıralım; sonra yeniden önereceğim.", DEVAM) {
                    Yol.setFlag(k, false); saveQueue(queue().apply { remove(k); add(0, k) })
                }
            }
        }
        // ---- bir adım: son bir hafta iyi geçtiyse ve son adımdan bu yana en az 7 gün olduysa
        if (daysSince(Yol.text("ayLastStep", "19700101")) < 7) return null
        val namazOk = !Yol.on("namaz") || namazRate(7) >= 0.8f
        val readOk = listOf("kuran", "meal").filter { Yol.on(it) }.all { metRate(it, 7) >= 0.7f }
        if (!namazOk) return null
        // eksik vakit
        if (Yol.on("namaz") && namazSet != 31 && !rejected("vakit")) {
            val next = (0..4).first { !vakitOn(it) }
            return Sug("vakit", true, "Bir vakit daha: ${Rehber.VAKIT[next]}",
                "Takip ettiğin vakitler bir haftadır tamam. Beş vakit de farzdır; sıradaki vakti de ekleyelim.", HESAP) {
                Yol.setNum("namazSet", namazSet or (1 shl next))
            }
        }
        if (!readOk) return null
        // sıradaki alan
        val q = queue()
        q.firstOrNull { !rejected("q$it") && !(it in listOf("sunnet", "tesbihat", "nafile") && namazSet != 31) }?.let { k ->
            return Sug("q$k", true, "Yeni adım: ${NAMES[k] ?: k}", "Bir haftadır adımların yerinde. Bir tane daha ekleyelim mi?", sozOf(k)) {
                Yol.setFlag(k, true); saveQueue(queue().apply { remove(k) })
            }
        }
        // hedefi büyüt
        for ((k, gk, name) in listOf(Triple("kuran", "kuranGoal", "Kur'an"), Triple("meal", "mealGoal", "Meal"))) {
            if (!Yol.on(k) || rejected("up$k")) continue
            val g = Yol.num(gk, 1)
            val steps = listOf(1, 2, 3, 5, 10, 20)
            val ng = steps.firstOrNull { it > g } ?: continue
            if (metRate(k, 7) >= 0.85f) return Sug("up$k", true, "$name: günde $g yerine $ng sayfa", "Bir haftadır hedefin tutuyor. Biraz artıralım mı?", KURAN) { Yol.setNum(gk, ng) }
        }
        return null
    }

    fun accept(s: Sug) { s.apply(); Yol.setText("ayLastStep", Yol.dayKey()) }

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

/** Unutulmuş sünnetler: haftada biri öne çıkar; hepsi sahih ya da hasen rivayete dayanır */
object Sunnetler {
    val IHYA = "Kim İslam'da güzel bir çığır açarsa, onun sevabı ve ondan sonra onunla amel edenlerin sevabı kendisine yazılır." to "Müslim, Zekât 69 (1017)"

    /** (sünnet, nasıl, hadis, kaynak) */
    val LIST = listOf(
        listOf("Selamı yaymak", "Tanıdığın tanımadığın herkese önce sen selam ver.", "Size bir şey söyleyeyim mi, yaptığınızda birbirinizi seversiniz: Aranızda selamı yayın.", "Müslim, Îmân 93 (54)"),
        listOf("Besmeleyle, sağ elle, önünden yemek", "Her yemekte üçünü birden.", "Allah'ın adını an, sağ elinle ye, önünden ye.", "Buhârî, Et'ime 2; Müslim, Eşribe 108"),
        listOf("Yemekten sonra hamd", "Her yemek ve içecekten sonra \"Elhamdülillah\".", "Allah, kulunun bir lokma yiyip hamd etmesinden, bir yudum içip hamd etmesinden razı olur.", "Müslim, Zikir 89 (2734)"),
        listOf("Oturarak içmek", "Suyu oturarak, besmeleyle iç.", "Hiçbiriniz ayakta su içmesin.", "Müslim, Eşribe 116 (2026)"),
        listOf("Misvak", "Namazlardan önce dişlerini misvakla temizle.", "Ümmetime zor gelmeseydi her namazda misvak kullanmalarını emrederdim.", "Buhârî, Cuma 8; Müslim, Tahâret 42"),
        listOf("Abdestli ve sağ tarafa yatmak", "Yatmadan önce abdest al, sağ tarafına yat.", "Yatağına gireceğin zaman namaz abdesti gibi abdest al, sonra sağ tarafına yat.", "Buhârî, Vudû 75; Müslim, Zikir 56"),
        listOf("Yatarken Âyetü'l-Kürsî", "Uyumadan önce Âyetü'l-Kürsî'yi oku.", "Yatağına girdiğinde Âyetü'l-Kürsî'yi oku; sabaha kadar Allah tarafından bir koruyucu seninle olur.", "Buhârî, Vekâle 10 (2311)"),
        listOf("Abdestten sonra iki rekât", "Abdest aldıktan sonra iki rekât namaz.", "Hz. Bilâl'in cennette ayak seslerinin duyulmasına vesile olan amel: abdest aldıkça kıldığı namaz.", "Buhârî, Teheccüd 17; Müslim, Fezâilü's-sahâbe 108"),
        listOf("Mescide girince iki rekât", "Camiye girince oturmadan iki rekât.", "Biriniz mescide girdiğinde oturmadan önce iki rekât namaz kılsın.", "Buhârî, Salât 60; Müslim, Müsâfirîn 69"),
        listOf("Kuşluk namazı", "Güneş yükseldikten sonra en az iki rekât.", "Her birinizin eklemleri için sadaka gerekir… Kuşluk vakti kılınan iki rekât bunların hepsine yeter.", "Müslim, Müsâfirîn 84 (720)"),
        listOf("Ezanı tekrarlamak", "Ezanı duyunca müezzinin dediğini tekrarla, sonra salavat getir.", "Müezzini duyduğunuzda onun dediğinin benzerini söyleyin, sonra bana salavat getirin.", "Müslim, Salât 11 (384)"),
        listOf("Hasta ziyareti", "Bu hafta bir hastayı ziyaret et.", "Hasta bir Müslüman kardeşini ziyaret eden, dönünceye kadar cennet bahçesindedir.", "Müslim, Birr 39 (2568)"),
        listOf("Gülümsemek", "Kardeşlerine güler yüzle karşılık ver.", "Kardeşinin yüzüne gülümsemen senin için sadakadır.", "Tirmizî, Birr 36 (1956)"),
        listOf("Hapşırana dua", "Hapşırıp \"Elhamdülillah\" diyene \"Yerhamükellah\" de.", "Biriniz hapşırıp Elhamdülillah derse, onu işiten her Müslümanın Yerhamükellah demesi hakkıdır.", "Buhârî, Edeb 126 (6223)"),
        listOf("Ayakkabıyı sağdan giymek", "Giyerken sağdan, çıkarırken soldan başla.", "Biriniz ayakkabı giyince sağdan başlasın, çıkarınca soldan başlasın.", "Buhârî, Libâs 39; Müslim, Libâs 67"),
        listOf("Cuma hazırlığı", "Cuma günü gusül, misvak ve güzel koku.", "Cuma günü gusül her ergene gereklidir; misvak kullanması ve bulabildiği güzel kokuyu sürünmesi de.", "Buhârî, Cuma 3; Müslim, Cuma 7"),
        listOf("Hurma ya da suyla iftar", "Orucunu hurmayla, yoksa suyla aç.", "Biriniz oruç açacağı zaman hurma ile açsın; bulamazsa su ile açsın, çünkü o temizdir.", "Ebû Dâvûd, Savm 21; Tirmizî, Savm 10"),
        listOf("Kardeşine gıyabında dua", "Bugün birinin adını anarak, o bilmeden dua et.", "Kardeşine gıyabında dua eden kişiye melek: 'Sana da onun benzeri olsun' der.", "Müslim, Zikir 86 (2732)"),
        listOf("Üç kez izin istemek", "Bir yere girerken izin iste; üç kez cevap gelmezse dön.", "İzin istemek üç defadır; izin verilirse girersin, verilmezse dönersin.", "Buhârî, İsti'zân 13; Müslim, Âdâb 33"),
        listOf("Hediyeleşmek", "Bu hafta birine küçük bir hediye ver.", "Hediyeleşin, birbirinizi seversiniz.", "Buhârî, el-Edebü'l-müfred 594"),
        listOf("Eve girerken Allah'ı anmak", "Eve girerken ve yemekte besmele.", "Kişi evine girerken ve yemek yerken Allah'ı anarsa şeytan: 'Burada size kalacak yer de akşam yemeği de yok' der.", "Müslim, Eşribe 103 (2018)"),
    )

    /** Bu haftanın sünneti (yıl içinde sırayla döner; kullanıcı değiştirebilir) */
    fun weekIndex(): Int {
        val c = java.util.Calendar.getInstance()
        val base = c.get(java.util.Calendar.WEEK_OF_YEAR) + c.get(java.util.Calendar.YEAR) * 53
        return Math.floorMod(base + Yol.num("sunShift", 0), LIST.size)
    }
}
