package com.humam.sade

import android.content.Context

/**
 * Uygulamanın kullanıcıya hitabı (kurulumda sorulur; Ayarlar › Görünüm'den değişir).
 * Metinlerde {h} = cümle başı hitap ("Canım, "), {,h} = cümle içi (", canım"). Hitapsızsa ikisi de silinir.
 */
object Hitap {
    val OPTIONS = listOf("kardeşim" to "Kardeşim", "canım" to "Canım", "kanka" to "Kanka", "hocam" to "Hocam",
        "ad" to "Adımla", "" to "Hitapsız")

    /** Ham kelime ("canım", "Hümam"); yoksa boş */
    fun word(): String {
        val k = Db.flagStr("hitap")
        return if (k == "ad") Db.flagStr("userName").trim() else k
    }
    fun chosen(): Boolean = Db.flagStr("hitapSet") == "1"
    fun set(key: String, name: String = "") {
        Db.setFlagStr("hitap", key); Db.setFlagStr("hitapSet", "1")
        if (key == "ad") Db.setFlagStr("userName", name.trim())
    }
    fun label(): String = OPTIONS.firstOrNull { it.first == Db.flagStr("hitap") }?.second?.let { if (it == "Adımla") word().ifEmpty { it } else it } ?: "Hitapsız"

    fun fmt(s: String): String {
        val isName = Db.flagStr("hitap") == "ad"; val w = if (isName) word() else Dil.t(word())
        val head = if (w.isEmpty()) "" else w.replaceFirstChar { it.titlecase(Dil.yerel) } + ", "
        val tail = if (w.isEmpty()) "" else ", " + (if (isName) w else w.lowercase(Dil.yerel))
        val out = Dil.t(s).replace("{h}", head).replace("{,h}", tail)
        return out.replaceFirstChar { it.titlecase(Dil.yerel) }
    }
}

/**
 * Bekleme ve engel ekranındaki nasihat kartları. Her seferinde farklı türden bir kart:
 * durum, akıllı uyarı (kişinin kendi sayılarıyla), zaman hesabı, ayet, hadis, dünya-ahiret, sevgi,
 * soru ve (beşte bir) tebessüm. Aynı cümle 14 gün içinde tekrar çıkmaz.
 * Kısa video/kaydırma dili yalnız kısa videosu olan uygulamalarda kullanılır.
 */
object Nasihat {
    enum class T { TUR, DURUM, AKILLI, ZAMAN, AYET, HADIS, AHIRET, SEVGI, SORU, TEBESSUM, BENNA }

    // ---------------------------------------------------------------- sabit havuzlar

    val AYET = listOf(
        "Asra yemin olsun ki insan gerçekten ziyandadır; ancak iman edip salih amel işleyenler, birbirine hakkı ve sabrı tavsiye edenler müstesna.\n— Asr, 103/1-3",
        "Sizi boş yere yarattığımızı ve bize döndürülmeyeceğinizi mi sandınız?\n— Mü'minûn, 23/115",
        "İnsan, başıboş bırakılacağını mı sanır?\n— Kıyâme, 75/36",
        "Bilin ki dünya hayatı bir oyun, bir eğlence, bir süs ve aranızda bir övünme, mal ve evlat çoğaltma yarışından ibarettir.\n— Hadîd, 57/20",
        "Bu dünya hayatı bir eğlence ve oyundan başka bir şey değildir. Asıl hayat ahiret yurdudur; keşke bilselerdi.\n— Ankebût, 29/64",
        "Çoğalma yarışı sizi oyalayıp durdu; ta ki kabirleri ziyaret edinceye kadar.\n— Tekâsür, 102/1-2",
        "Bir işi bitirince diğerine koyul ve yalnız Rabbine yönel.\n— İnşirâh, 94/7-8",
        "Onlar boş ve faydasız şeylerden yüz çevirirler.\n— Mü'minûn, 23/3",
        "Onlar boş şeylere rastladıklarında vakarla geçip giderler.\n— Furkân, 25/72",
        "Bilesiniz ki kalpler ancak Allah'ı anmakla huzur bulur.\n— Ra'd, 13/28",
        "Kulak, göz ve kalp; bunların hepsi yaptıklarından sorumludur.\n— İsrâ, 17/36",
        "Mümin erkeklere söyle: gözlerini haramdan sakınsınlar.\n— Nûr, 24/30",
        "Her nefis yapıp gönderdiğine baksın; yarın için ne hazırladı?\n— Haşr, 59/18",
        "Dünya hayatı aldatıcı bir geçimlikten başka bir şey değildir.\n— Âl-i İmrân, 3/185",
        "İnsan için kendi çalışmasından başka bir şey yoktur.\n— Necm, 53/39",
        "Kim zerre ağırlığınca hayır işlerse onu görür.\n— Zilzâl, 99/7",
        "Beni anın ki ben de sizi anayım.\n— Bakara, 2/152",
        "Kim Allah'tan korkarsa Allah ona bir çıkış yolu açar ve onu ummadığı yerden rızıklandırır.\n— Talâk, 65/2-3",
        "Bizim uğrumuzda gayret edenlere yollarımızı mutlaka gösteririz.\n— Ankebût, 29/69",
        "Allah hiç kimseye gücünün yetmediği bir yük yüklemez.\n— Bakara, 2/286",
        "Allah'ın rahmetinden ümidinizi kesmeyin.\n— Zümer, 39/53",
        "Ey iman edenler! Allah'ı çokça anın.\n— Ahzâb, 33/41"
    )

    val HADIS = listOf(
        "İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit.\n— Buhârî, Rikâk 1",
        "Kişinin kendisini ilgilendirmeyen şeyi bırakması, Müslümanlığının güzelliğindendir.\n— Tirmizî, Zühd 11",
        "Kıyamet günü kul; ömrünü nerede tükettiği, ilmiyle ne yaptığı, malını nereden kazanıp nereye harcadığı ve bedenini nerede yıprattığı sorulmadıkça yerinden ayrılamaz.\n— Tirmizî, Kıyâmet 1",
        "Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır.\n— Buhârî, Rikâk 18; Müslim, Müsâfirîn 218",
        "Güçlü mümin, zayıf müminden daha hayırlı ve Allah'a daha sevimlidir. Sana fayda verene sarıl, Allah'tan yardım iste ve aciz olma.\n— Müslim, Kader 34",
        "Akıllı kişi nefsini hesaba çeken ve ölümden sonrası için çalışandır.\n— Tirmizî, Kıyâmet 25",
        "Allah'a ve ahiret gününe iman eden ya hayır söylesin ya da sussun.\n— Buhârî, Edeb 31; Müslim, Îmân 74",
        "Hayâ imandandır.\n— Buhârî, Îmân 16",
        "Ameller ancak niyetlere göredir.\n— Buhârî, Bed'ü'l-vahy 1",
        "Nerede olursan ol Allah'tan kork. Kötülüğün ardından bir iyilik yap ki onu silsin.\n— Tirmizî, Birr 55",
        "Akşama erdiğinde sabahı bekleme, sabaha erdiğinde akşamı bekleme. Sağlığından hastalığın için, hayatından ölümün için pay ayır.\n— İbn Ömer (r.a.), Buhârî, Rikâk 3",
        "Mümin bir delikten iki defa ısırılmaz.\n— Buhârî, Edeb 83",
        "Güçlü kişi güreşte yenen değil, öfke anında kendine hâkim olandır.\n— Buhârî, Edeb 76",
        "Dünya tatlı ve yeşildir. Allah sizi oraya halef kılıp nasıl davranacağınıza bakacaktır.\n— Müslim, Zikir 99",
        "Lezzetleri yıkan ölümü çokça anın.\n— Tirmizî, Zühd 4",
        "Kim ilim öğrenmek için bir yola girerse, Allah ona cennete giden yolu kolaylaştırır.\n— Müslim, Zikir 38",
        "Sizin en hayırlınız Kur'an'ı öğrenen ve öğretendir.\n— Buhârî, Fezâilü'l-Kur'ân 21",
        "Allah sizin suretlerinize ve mallarınıza bakmaz; kalplerinize ve amellerinize bakar.\n— Müslim, Birr 34",
        "Seni şüpheye düşüreni bırak, şüphe vermeyene bak.\n— Tirmizî, Kıyâmet 60",
        "Kişi sevdiğiyle beraberdir.\n— Buhârî, Edeb 96",
        "Kolaylaştırın, zorlaştırmayın; müjdeleyin, nefret ettirmeyin.\n— Buhârî, İlim 11"
    )

    val AHIRET = listOf(
        "Kabirde \u201cneler izledin\u201d diye değil, \u201cRabbin kim\u201d diye sorulacak. Hazırlık şimdi.",
        "Ekranda geçen saat geri gelmez; amel defterine ya lehine ya aleyhine yazılır.",
        "Ölüm haber vermeden gelir; son açtığın şey bu olsun ister miydin?",
        "Dünya bir köprü; üstüne ev kurulmaz. Geç, ama iyi geç.",
        "Bugün kimse seni izlemiyor gibi; ama iki melek yazıyor.",
        "Bir gün bu telefon başkasının elinde olacak. Senin elinde kalan, yaptıkların.",
        "Ahirette \u201ckeşke\u201d en çok boşa giden vakit için söylenecek.",
        "Ömür bir buz parçası gibi eriyor; erimeden bir işe yarasın.",
        "Akan zamanı durduramazsın, ama içine ne koyacağını seçebilirsin.",
        "Dünya için çalış, orada çok kalacakmış gibi değil; ahiret için çalış, orada ebedî kalacakmışsın gibi."
    )

    val SEVGI = listOf(
        "Seni seviyorum{,h}. Sana güveniyorum; bu kapıdan dönebilirsin.",
        "Senin iyiliğin için hep bunlar{,h}.",
        "İyi ki varsın. Vaktin de sana yakışsın.",
        "{h}kendine bir iyilik yap: gözünü kapat, üç derin nefes al.",
        "Sen bundan daha fazlasısın{,h}. Bunu biliyorum.",
        "{h}yorulduysan dinlen; ama ekran dinlendirmez.",
        "Sana inanıyorum{,h}. Bir adım geri, bir adım ileri demektir.",
        "Sensiz olmaz bu yol. Biraz sabır, gerisi gelir.",
        "Kendine kızma{,h}. Fark etmen bile güzel bir başlangıç.",
        "Bugün kendin için güzel bir şey yap: su iç, dua et, birini ara."
    )

    val TEBESSUM = listOf(
        "Telefon seni değil, sen telefonu açtın. Kim kimi kullanıyor?",
        "Algoritma senin için değil, sen onun için çalışıyorsun. Maaş da yok.",
        "Akış bitmez{,h}. Sen bitmeden kapat.",
        "Bildirimler seni özledi. Bırak biraz daha özlesinler.",
        "Bu uygulama sensiz de dönüyor, inan bana. Dünya da dönüyor.",
        "Ekran parlak, ama senin geleceğin daha parlak olabilir.",
        "Parmakların yoruldu. Onlar da insan, yani… parmak.",
        "Burada beş dakika, yaklaşık bir saat demek. Bunu da biliyorsun.",
        "\u201cSon bir tane\u201d diyen kaç kişi tanıyorsun? Ben hiç tanımıyorum.",
        "Şarjın gidiyor, vaktin gidiyor. Şarj geri geliyor en azından.",
        "Telefonu bırakınca dünya yıkılmaz. Kontrol ettim.",
        "Gözlerin ekrana değil, uzağa bakmak için yaratıldı. Pencereden bir bak.",
        "Bu kapıyı açmak kolay, kapatmak kahramanlık.",
        "Sen buradan çıkınca kimse \u201cnereye gitti\u201d demeyecek. Ama gerçek hayatta diyen var.",
        "Bir hikâye daha izlersen ne olacak? Spoiler: hiçbir şey."
    )

    /** Türe göre sözler: oyuna "kaydırma", tarayıcıya "akış" denmez */
    val OYUN = listOf(
        "Oyun dinlendirir, uzayınca yorar. Kaç dakika oynayacağını şimdi söyle.",
        "\u201cBu bölümü geçeyim, bırakırım.\u201d Sonraki bölüm de aynı cümleyi bekliyor.",
        "Oyunda kaybedince tekrar denersin. Vaktin tekrar hakkı yok.",
        "Oyundaki karakterin seviye atladı. Sen bugün nerede seviye atladın?",
        "Oyun biter, puan silinir; yapılan iyilik silinmez.",
        "Oynamak ayıp değil. Oyunun seni oynatması ayrı mesele.",
        "Günlük ödül seni değil, açılış sayını seviyor.",
        "Namaz vakti yakınsa oyun beklesin; kayıt yerinde durur.",
        "Yanında biri varsa onunla oyna. En iyi oyun yüz yüze olanı.",
        "Hava güzelse top dışarıda da yuvarlanıyor.",
        "Yenilince \u201cbir el daha\u201d, yenince \u201cbir el daha\u201d. Çıkış kapısını baştan seç.",
        "Bugünkü işlerin bittiyse iyi eğlenceler. Bitmediyse önce onlar."
    )

    val VIDEO = listOf(
        "Ne izleyeceğini biliyorsan izle, çık. Bilmiyorsan o seçer.",
        "Sıradaki video kendiliğinden başlar. Durmak ise sana kalmış.",
        "Açmadan önce aradığın şeyin adını içinden söyle.",
        "İzlediğin akılda kalsın istiyorsan bir tane izle, üstüne düşün.",
        "Bir ders videosu mu, bir \u201cönerilen\u201d mi? İkisi aynı kapıdan giriyor."
    )

    val SOSYAL = listOf(
        "Kime bakacaktın? Ona bak, çık.",
        "Başkasının en güzel anını, kendi sıradan anınla kıyaslama.",
        "Merak ettiğin biri varsa ara. Sesi, gönderisinden güzeldir.",
        "Paylaşacağın şey hayırsa paylaş; sonra bekleyip beğeni sayma.",
        "Kimse bir şey kaçırmadı. Sen de kaçırmazsın."
    )

    val YZ = listOf(
        "Sorunu önce bir cümleyle yaz. Yarısı o anda çözülür.",
        "Cevabı alınca kontrol et; kendinden emin konuşur, yanılabilir.",
        "Önce kendin beş dakika düşün. Sonra sor; cevap daha çok işine yarar.",
        "Dert ortağı insandır. Bunu bir soru için aç, sonra bir dosta uğra."
    )

    val TARAYICI = listOf(
        "Ne arıyorsan onu ara, bulunca çık.",
        "Bir şey aramaya girip başka bir şey okurken bulma kendini.",
        "Aradığın şey neydi? Açılınca unutma."
    )

    val MESAJ = listOf(
        "Kime yazacaktın? Yaz, çık.",
        "Uzun yazışma yerine kısa bir telefon bazen daha iyidir.",
        "Cevap hemen gelmeyebilir. Beklerken telefonu elinde tutma."
    )

    val TEBESSUM_KISA = listOf(
        "Kısa videonun kısası olmaz. 3 dakikalık diye girip 40 dakika çıkanlar derneği kuruldu.",
        "Bir video daha… Bunu en son kim söyleyip sözünde durdu? Kimse.",
        "Başparmağının yıllık kaydırma mesafesi bir maratonu geçiyor olabilir. Spor sayılmıyor ama."
    )

    val ZAMAN_SABIT = listOf(
        "Bir sayfa Kur'an yaklaşık 2 dakika. Bir akış turu ortalama 20 dakika.",
        "5 dakika = yaklaşık 300 tesbih. Hangisi daha çok kalır?",
        "Günde 20 dakika okumak, yılda yaklaşık 20 kitap eder.",
        "Günde 30 dakika: bir yılda 182 saat. Yeni bir dil öğrenmeye yeter.",
        "Hayatının sonuna kadar her gün 1 saat ekran: ortalama bir ömürde yaklaşık 2,5 yıl."
    )

    val SORU = listOf(
        "Gerçekten işin var mı, yoksa el alışkanlıkla mı uzandı?",
        "Telefonu eline alırken aslında ne arıyordun?",
        "Beş dakika sonra bu kararından memnun olacak mısın?",
        "Az önce ne yapıyordun? Belki ona dönmek daha hayırlı.",
        "Canın mı sıkıldı, işin mi var? İkisi de olur; yeter ki bil.",
        "Bunu açmasan ne kaybedersin?",
        "Şu an seni bekleyen daha güzel bir iş var mı?",
        "Kalbin şu an neye ihtiyaç duyuyor: ekrana mı, sükûnete mi?",
        "Bu vakit sana emanet. Nereye harcamak istersin?",
        "Açtıktan sonra ne yapacağını biliyor musun?"
    )

    /** Vazgeçince */
    val LEAVE = listOf(
        "Aferin sana{,h}.",
        "Maşallah sana. İrade sağlam.",
        "Seni seviyorum, sana güveniyorum. Sensiz olmaz.",
        "İyi ki varsın{,h}.",
        "Kendine bir iyilik yaptın.",
        "Allah bereket versin. Vaktine sahip çıktın.",
        "Telefon kaybetti, sen kazandın.",
        "Nefis şaşırdı, sen gülümse.",
        "Güzel. Şimdi bir bardak su iç, bir de dua et.",
        "Boşa gitmeyen her dakika hayra yazılır inşallah.",
        "Vazgeçmek de bir ibadet: vakti korumak.",
        "Helal olsun. Bu kararın tadı uzun sürer.",
        "Seni tebrik ediyorum{,h}; bu kolay değildi.",
        "Ben de olsam böyle yapardım."
    )

    private val AKIS = setOf(Auto.SOCIAL, Auto.VIDEO)
    /** Yalnız bazı türlerde anlamı olan genel sözler: başı → söylenebileceği türler. Burada olmayan her yerde söylenir. */
    private val YALNIZ = mapOf(
        "Algoritma senin" to AKIS, "Akış bitmez" to AKIS, "Bir hikâye daha" to setOf(Auto.SOCIAL), "\u201cSon bir tane" to AKIS,
        "Burada beş dakika" to AKIS + Auto.GAME, "Bildirimler seni" to setOf(Auto.SOCIAL, Auto.COMM), "Sen buradan çıkınca" to setOf(Auto.SOCIAL),
        "Kabirde" to AKIS, "Mümin erkeklere söyle" to AKIS + Auto.BROWSER, "Bir sayfa Kur'an yaklaşık" to AKIS,
        "Gerçekten işin var" to AKIS + Auto.BROWSER + Auto.COMM + Auto.NONE, "Canın mı sıkıldı, işin" to AKIS + Auto.BROWSER + Auto.NONE,
        "Açtıktan sonra" to AKIS + Auto.BROWSER + Auto.AI + Auto.NONE, "Parmakların yoruldu" to AKIS + Auto.GAME + Auto.COMM)
    internal fun uyar(s: String, tur: Int): Boolean = YALNIZ.entries.firstOrNull { s.startsWith(it.key) }?.let { tur in it.value } ?: true
    internal fun turSoz(tur: Int): List<String> = when (tur) { Auto.GAME -> OYUN; Auto.VIDEO -> VIDEO; Auto.SOCIAL -> SOSYAL; Auto.AI -> YZ; Auto.BROWSER -> TARAYICI; Auto.COMM -> MESAJ; else -> emptyList() }

    // ---------------------------------------------------------------- durum (engelin sebebine göre)

    private fun durum(reason: String?, tasks: Boolean, short: Boolean, name: String, oyun: Boolean = false): List<String> {
        val m = runCatching { Policy.current().mode }.getOrNull()
        val r = reason ?: ""
        return when {
            r.startsWith("Önce:") -> listOf(
                "Önce o iş. Bitince her şey serbest; söz.",
                "Günün ilk hakkı Rabbimizin. Sonrası zaten bekliyor.",
                "Birkaç dakikalık iş; bitirince içinin rahatlığı da cabası.")
            tasks -> listOf(
                "{h}önce işlerimizi bitirelim, sonra rahat rahat bakarsın.",
                "İş bitmeden açılan uygulama işi bitirmez, uzatır. Hadi, az kaldı.",
                if (short) "Bir iş bitince gelen huzur, bir saatlik kaydırmadan iyidir." else "Bir iş bitince gelen huzur, saatlerce ekrandan iyidir.")
            m != null && m.id == Db.PRAYER_MODE -> listOf(
                "{h}namaz vakti. Önce secde, sonra her şey.",
                "Ezan okundu; ekran bekler, vakit beklemez.",
                "Namazdan sonra hepsi yerinde olacak. Önce O'nun huzuruna.")
            m != null && Policy.isSleep(m) -> listOf(
                "{h}uyku vakti. Bu saatte açılan hiçbir şey sabah namazından kıymetli değil.",
                "Yarınki sana bir iyilik yap: telefonu bırak, gözlerini kapat.",
                if (short) "Gece kaydırması sabahın bereketini yer. Hadi, yatağa." else "Gece ekranı sabahın bereketini yer. Hadi, yatağa.",
                "Uyku da ibadete hazırlıktır; niyet et, yat.")
            m != null && m.id == Db.SILENCE_MODE -> listOf(
                "Sessizlik zamanı. Bu birkaç saat sana ait; kimse seni çekmesin.",
                "Şu an kalbin dinlensin. Ekran sonra da orada.")
            oyun && r.contains("hakkın doldu") -> listOf("Oyun bugünlük bitti. Son el hep yarına kalsın.", "Hakkını kullandın; geri kalan vakit artık senin.", "Az olsun, öz olsun. Yarın görüşürüz{,h}.")
            oyun -> listOf("{h}önce iş, sonra oyun. Sırası gelince daha keyifli olur.", "Oyun kaçmıyor; kaldığın yer kayıtlı.", "Şu an odak zamanı. Serbest vaktin var, onu bekleyelim.", "Az sonra gelecek serbest saat, şimdi çalınan dakikadan tatlıdır.")
            r.contains("hakkın doldu") -> listOf(
                "Bugünlük bu kadar. Yarın yine buradayız.",
                "Hakkını kullandın; geri kalan vakit artık senin.",
                "Az olsun, öz olsun. Yarın görüşürüz{,h}.")
            else -> listOf(
                "{h}önce işlerimizi bitirelim; serbest saatin zaten geliyor.",
                "Şu an odak zamanı. Serbest vaktin var, onu bekleyelim.",
                "Bu saati kendine ayırdın; kendine verdiğin sözü tut.",
                if (short) "Kısa videoları serbest saatine ayır; şimdi değil." else "$name serbest saatinde de orada olacak; şimdi değil.",
                "Az sonra gelecek serbest saat, şimdi çalınan dakikadan tatlıdır.")
        }
    }

    // ---------------------------------------------------------------- kişinin kendi sayıları

    private fun wkAvg(ctx: Context): Int {
        val v = Db.flagStr("nsWk")
        if (v.startsWith(Db.today() + ":")) return v.substringAfter(":").toIntOrNull() ?: 0
        // haftalık ortalama günde bir kez, arka planda hesaplanır (bekleme ekranı beklemesin)
        if (Usage.granted(ctx)) Thread {
            runCatching {
                var sum = 0L; var days = 0
                for (b in 1..7) { val ms = Stats.distractOn(ctx, b); if (ms > 0) { sum += ms; days++ } }
                Db.setFlagStr("nsWk", Db.today() + ":" + (if (days > 0) sum / days / 60_000 else 0))
            }
        }.start()
        return 0
    }

    private fun akilli(ctx: Context, pkg: String?, name: String, wait: Boolean): List<String> {
        if (!Usage.granted(ctx)) return emptyList()
        val out = mutableListOf<String>()
        runCatching {
            val u = Usage.today(ctx)
            val opens = if (pkg != null) u.opens[pkg] ?: 0 else 0
            val appMin = if (pkg != null) ((u.perApp[pkg] ?: 0L) / 60_000).toInt() else 0
            val tries = if (pkg != null) Db.logDay(Db.today()).optInt("blk:$pkg") else 0
            val dist = (Stats.distractToday(ctx) / 60_000).toInt()
            val avg = wkAvg(ctx)
            if (pkg != null && opens >= 5) out += if (Auto.reportKind(pkg) == Auto.GAME) "$name: bugün $opens. açılış. Bölüm bitiyor, oyun bitmiyor." else "$name: bugün $opens. açılış. Her açış, yarım kalan bir iş demek."
            if (wait && tries >= 2) out += "Bugün bu kapıya $tries. gelişin{,h}. Kapı hep aynı kapı."
            if (pkg != null && appMin >= 10) out += "$name: bugün ${Usage.fmt(appMin * 60_000L)}. Bir o kadar daha mı?"
            if (dist >= 20 && avg > 0) out += if (dist > avg) "Bugün dikkat dağıtan uygulamalarda $dist dk. Haftalık ortalaman $avg dk; bugün üstündesin."
                else "Bugün dikkat dağıtan uygulamalarda $dist dk; ortalaman $avg dk. Ortalamanın altındasın, böyle devam."
            if (u.unlocks >= 20) out += "Bugün telefonu ${u.unlocks} kez açtın. Her açış küçük bir kopuş."
            val saved = Stats.savedMinutes()
            if (saved > 0) out += "Bugün vazgeçerek yaklaşık $saved dk kazandın. Bir tane daha?"
        }
        return out
    }

    private fun zaman(ctx: Context): List<String> {
        val out = ZAMAN_SABIT.toMutableList()
        runCatching {
            if (!Usage.granted(ctx)) return@runCatching
            val dist = (Stats.distractToday(ctx) / 60_000).toInt()
            if (dist >= 20) out += "Bugünkü $dist dakika her gün olsa: yılda ${dist * 365 / 60} saat, yani ${dist * 365 / 60 / 24} tam gün."
            val avg = wkAvg(ctx)
            if (avg >= 20) out += "Ortalaman günde $avg dk. On yılda bu ${avg * 3650 / 60 / 24 / 30} ay eder; uyanık geçen aylar."
        }
        return out
    }

    // ---------------------------------------------------------------- seçim

    /**
     * @param wait bekleme ekranı (soru da gelebilir); false: engel ekranı
     * Namaz vaktinde tebessüm yok; ayet ve hadis ağırlıklı.
     */
    fun pick(ctx: Context, pkg: String?, reason: String?, tasks: Boolean, wait: Boolean, soru: Boolean = true): String {
        val name = pkg?.let { runCatching { Apps.labelOf(ctx, it) }.getOrNull() } ?: "Bu uygulama"
        val tur = pkg?.let { Auto.reportKind(it) } ?: Auto.NONE; val short = pkg != null && tur != Auto.GAME && Reels.watched(pkg)
        val m = runCatching { Policy.current().mode }.getOrNull()
        val prayer = m != null && m.id == Db.PRAYER_MODE
        val sleep = m != null && Policy.isSleep(m)

        // kendi sözün varsa bazen onu hatırlat
        if (Math.random() < 0.15) Smart.myWhy().takeIf { it.isNotEmpty() }?.let { return "Kendi sözün: \u201c$it\u201d" }

        val pools = linkedMapOf<T, List<String>>(
            T.TUR to (if (prayer || sleep) emptyList() else turSoz(tur)),
            T.DURUM to (if (wait) emptyList() else durum(reason, tasks, short, name, tur == Auto.GAME)),
            T.AKILLI to akilli(ctx, pkg, name, wait),
            T.ZAMAN to zaman(ctx),
            T.AYET to AYET, T.HADIS to HADIS, T.AHIRET to AHIRET, T.SEVGI to SEVGI,
            T.SORU to (if (wait && soru) SORU else emptyList()),
            // Hasan el-Bennâ'nın On Tavsiyesi (Ahiret Yolum açıksa ve ayarda kapatılmadıysa)
            T.BENNA to (if (Db.featYol && Yol.flag("gateBenna", true)) Yol.BENNA.mapIndexed { i, b -> "$b\n— ${Yol.BENNA_SRC}, ${i + 1}" } else emptyList()),
            T.TEBESSUM to (if (prayer) emptyList() else TEBESSUM + (if (short) TEBESSUM_KISA else emptyList()))
        ).mapValues { (_, l) -> l.filter { uyar(it, tur) } }
        val type: T = if (!prayer && Math.random() < 0.2) T.TEBESSUM else {
            val w = mapOf(
                T.TUR to (if (wait) 6 else 2),
                T.DURUM to 4, T.AKILLI to 3, T.ZAMAN to (if (sleep) 3 else 2),
                T.AYET to (if (prayer) 4 else 2), T.HADIS to (if (prayer) 4 else 2),
                T.AHIRET to 1, T.SEVGI to 2, T.SORU to 3, T.BENNA to 1
            ).filter { pools[it.key]?.isNotEmpty() == true }
            var r = Math.random() * w.values.sum(); var t = w.keys.first()
            for ((k, v) in w) { r -= v; if (r < 0) { t = k; break } }
            t
        }
        return Hitap.fmt(fresh(pools[type] ?: SEVGI))
    }

    fun leave(): String = Hitap.fmt(fresh(LEAVE))

    // ---------------------------------------------------------------- 14 gün tekrar engeli

    private const val DAYS = 14

    private fun fresh(pool: List<String>): String {
        if (pool.isEmpty()) return ""
        val today = (System.currentTimeMillis() / 86_400_000L).toInt()
        val seen = HashMap<String, Int>()
        Db.flagStr("nsSeen").split(';').forEach { e -> val p = e.split(':'); if (p.size == 2) p[1].toIntOrNull()?.let { d -> if (today - d < DAYS) seen[p[0]] = d } }
        fun key(s: String) = Integer.toHexString(s.hashCode())
        val unseen = pool.filter { key(it) !in seen }
        // hepsi görüldüyse en eskisi
        val pick = if (unseen.isNotEmpty()) unseen.random() else pool.minByOrNull { seen[key(it)] ?: 0 }!!
        seen[key(pick)] = today
        Db.setFlagStr("nsSeen", seen.entries.sortedByDescending { it.value }.take(400).joinToString(";") { "${it.key}:${it.value}" })
        return pick
    }
}
