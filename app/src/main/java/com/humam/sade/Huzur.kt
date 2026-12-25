package com.humam.sade

/**
 * Ahiret Yolum'un (yol ve bahçe görünümü) içeriği. Ayetlerin Arapçası uygulamanın mushafından harfi harfine alınır (HuzurTest denetler);
 * Türkçeleri meâlen, kısa ve sade söyleyiştir. Hadislerin yanında kaynağı durur.
 */
object Huzur {
    class Ayet(val sure: Int, val no: Int, val ar: String, val meal: String, val kaynak: String, val son: Int = 0, val not: String = "")
    /** is: dokununca açılan yer; boşsa telefonun dışında yapılacak iş */
    class Yap(val ad: String, val iste: String)
    class Hal(val k: String, val ad: String, val ayet: List<Ayet>, val hadis: List<Pair<String, String>>, val yap: List<Yap>)

    /** Günün ilk açılışında karşılayan ayetler: her gün biri */
    val KAPI = listOf(
        Ayet(81, 26, "فَاَيْنَ تَذْهَبُونَ", "Nereye bu gidiş?\n(Nereye kadar?)", "Tekvîr 26"),
        Ayet(89, 28, "اِرْجِعٖٓي اِلٰى رَبِّكِ رَاضِيَةً مَرْضِيَّةً", "Dön Rabbine:\nsen O'ndan razı, O senden razı.", "Fecr 28"),
        Ayet(75, 20, "كَلَّا بَلْ تُحِبُّونَ الْعَاجِلَةَ", "Siz şu gelip geçen dünyayı seviyorsunuz…\n(ahireti bırakıp)", "Kıyâme 20"),
        Ayet(57, 16, "اَلَمْ يَاْنِ لِلَّذٖينَ اٰمَنُٓوا اَنْ تَخْشَعَ قُلُوبُهُمْ لِذِكْرِ اللّٰهِ", "Kalplerin, Allah'ı anarak yumuşayacağı vakit\nhâlâ gelmedi mi?", "Hadîd 16"),
        Ayet(51, 56, "وَمَا خَلَقْتُ الْجِنَّ وَالْاِنْسَ اِلَّا لِيَعْبُدُونِ", "Ben cinleri ve insanları yalnız bana kulluk etsinler diye yarattım.", "Zâriyât 56"),
        Ayet(23, 115, "اَفَحَسِبْتُمْ اَنَّمَا خَلَقْنَاكُمْ عَبَثًا وَاَنَّكُمْ اِلَيْنَا لَا تُرْجَعُونَ", "Sizi boşuna yarattığımızı, bize dönmeyeceğinizi mi sandınız?", "Mü'minûn 115"),
        Ayet(59, 18, "وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ", "Herkes baksın: yarın için önden ne gönderdi?", "Haşr 18"),
        Ayet(6, 162, "اِنَّ صَلَاتٖي وَنُسُكٖي وَمَحْيَايَ وَمَمَاتٖي لِلّٰهِ رَبِّ الْعَالَمٖينَ", "Namazım, ibadetim, hayatım ve ölümüm\nâlemlerin Rabbi Allah içindir.", "En'âm 162"),
        Ayet(87, 17, "وَالْاٰخِرَةُ خَيْرٌ وَاَبْقٰى", "Ahiret daha hayırlı ve daha kalıcıdır.", "A'lâ 17"),
        Ayet(20, 124, "وَمَنْ اَعْرَضَ عَنْ ذِكْرٖي فَاِنَّ لَهُ مَعٖيشَةً ضَنْكًا", "Kim beni anmaktan yüz çevirirse, ona daracık bir hayat vardır.", "Tâhâ 124"),
        Ayet(29, 69, "وَالَّذٖينَ جَاهَدُوا فٖينَا لَنَهْدِيَنَّهُمْ سُبُلَنَا", "Bizim uğrumuzda çabalayanları yollarımıza ulaştırırız.", "Ankebût 69"))

    val HAL = listOf(
        Hal("daralmis", "Daralmış", listOf(
            Ayet(94, 1, "اَلَمْ نَشْرَحْ لَكَ صَدْرَكَۙ وَوَضَعْنَا عَنْكَ وِزْرَكَۙ اَلَّذٖٓي اَنْقَضَ ظَهْرَكَۙ وَرَفَعْنَا لَكَ ذِكْرَكَ", "Göğsünü açıp ferahlatmadık mı? Belini büken yükünü üzerinden kaldırmadık mı? Senin adını yüceltmedik mi?", "İnşirah 1-4", 4, "Mekke'nin en ağır yıllarında, Peygamberimiz'i ﷺ teselli için indi."),
            Ayet(93, 1, "وَالضُّحٰىۙ وَالَّيْلِ اِذَا سَجٰىۙ مَا وَدَّعَكَ رَبُّكَ وَمَا قَلٰى", "Kuşluk vaktine ve dindiğinde geceye andolsun: Rabbin seni bırakmadı, sana darılmadı da.", "Duhâ 1-3", 3, "Vahiy bir süre kesilmiş, müşrikler \"Rabbin seni terk etti\" demişti. (Buhârî, Tefsîr 93; Müslim, Cihâd 114)"),
            Ayet(15, 97, "وَلَقَدْ نَعْلَمُ اَنَّكَ يَضٖيقُ صَدْرُكَ بِمَا يَقُولُونَۙ فَسَبِّحْ بِحَمْدِ رَبِّكَ وَكُنْ مِنَ السَّاجِدٖينَ", "Biliyoruz, söyledikleri yüzünden göğsün daralıyor. Sen Rabbini hamd ile an ve secde edenlerden ol.", "Hicr 97-98", 98, "Alaya alınan Peygamberimiz'e ﷺ verilen çare: zikir ve secde."),
            Ayet(74, 1, "يَٓا اَيُّهَا الْمُدَّثِّرُۙ قُمْ فَاَنْذِرْۙ وَرَبَّكَ فَكَبِّرْ", "Ey örtüsüne bürünen! Kalk ve uyar. Rabbini yücelt.", "Müddessir 1-3", 3, "İlk vahyin sarsıntısıyla evine dönüp \"Beni örtün\" dediğinde. (Buhârî, Bed'ü'l-vahy 3; Müslim, Îmân 255)"),
            Ayet(73, 1, "يَٓا اَيُّهَا الْمُزَّمِّلُۙ قُمِ الَّيْلَ اِلَّا قَلٖيلًا", "Ey örtünüp bürünen! Gecenin birazı dışında kalk, namaz kıl.", "Müzzemmil 1-2", 2, "Ağır bir yük gelirken ilk hazırlık gece namazıydı."),
            Ayet(52, 48, "وَاصْبِرْ لِحُكْمِ رَبِّكَ فَاِنَّكَ بِاَعْيُنِنَا", "Rabbinin hükmüne sabret; sen gözümüzün önündesin.", "Tûr 48"),
            Ayet(2, 214, "مَتٰى نَصْرُ اللّٰهِۜ اَلَٓا اِنَّ نَصْرَ اللّٰهِ قَرٖيبٌ", "\"Allah'ın yardımı ne zaman?\" dediler. Bilin ki Allah'ın yardımı yakındır.", "Bakara 214", 0, "Önceki müminler de sarsılmış, peygamberleriyle birlikte bunu sormuşlardı."),
            Ayet(3, 139, "وَلَا تَهِنُوا وَلَا تَحْزَنُوا وَاَنْتُمُ الْاَعْلَوْنَ اِنْ كُنْتُمْ مُؤْمِنٖينَ", "Gevşemeyin, üzülmeyin. İnanıyorsanız üstün olan sizsiniz.", "Âl-i İmrân 139", 0, "Uhud'da yetmiş şehit verildikten sonra indi.")),
            listOf("Peygamberimiz ﷺ bir şey kendisini üzdüğünde namaza dururdu." to "Ebû Dâvûd, Tatavvu 22 (1319)", "Bil ki zafer sabırla, ferahlık sıkıntıyla, kolaylık da zorlukla beraberdir." to "Ahmed b. Hanbel, Müsned, I, 307"),
            listOf(Yap("Secde et; söyleyecek söz bulamasan da kal", ""), Yap("Gece kalk, iki rekât kıl", ""), Yap("Rabbini an: beş dakika otur", "otur"), Yap("Derdini O'na aç", "dua"))),
        Hal("huzursuz", "Huzursuz", listOf(
            Ayet(13, 28, "اَلَا بِذِكْرِ اللّٰهِ تَطْمَئِنُّ الْقُلُوبُ", "Bilin ki kalpler ancak Allah'ı anmakla huzur bulur.", "Ra'd 28"),
            Ayet(48, 4, "هُوَ الَّذٖٓي اَنْزَلَ السَّكٖينَةَ فٖي قُلُوبِ الْمُؤْمِنٖينَ لِيَزْدَادُٓوا اٖيمَانًا مَعَ اٖيمَانِهِمْ", "İmanları artsın diye müminlerin kalplerine huzuru indiren O'dur.", "Fetih 4"),
            Ayet(94, 6, "اِنَّ مَعَ الْعُسْرِ يُسْرًا", "Gerçekten, zorlukla beraber bir kolaylık vardır.", "İnşirah 6")),
            listOf("Peygamberimiz ﷺ bir şey kendisini üzdüğünde namaza dururdu." to "Ebû Dâvûd, Tatavvu 22 (1319)", "Rabbini anan ile anmayanın durumu, diri ile ölünün durumu gibidir." to "Buhârî, Daavât 66 (6407)"),
            listOf(Yap("Abdest al, iki rekât namaz kıl", ""), Yap("Secdede kal; acele etme, içinden geçeni söyle", ""), Yap("Beş dakika otur, yalnız O'nu an", "otur"), Yap("İçini Rabbine yaz", "yaz"))),
        Hal("yorgun", "Yorgun", listOf(
            Ayet(2, 286, "لَا يُكَلِّفُ اللّٰهُ نَفْسًا اِلَّا وُسْعَهَا", "Allah kimseye gücünün yettiğinden fazlasını yüklemez.", "Bakara 286"),
            Ayet(94, 5, "فَاِنَّ مَعَ الْعُسْرِ يُسْرًا", "Demek ki zorluğun yanında bir kolaylık var.", "İnşirah 5")),
            listOf("Din kolaylıktır." to "Buhârî, Îmân 29 (39)", "Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır." to "Buhârî, Rikâk 18; Müslim, Müsâfirîn 216"),
            listOf(Yap("Bugün bir işi eksilt; yarına kalması günah değil", ""), Yap("Yatarken 33 sübhânallah, 33 elhamdülillah, 34 Allahu ekber", ""), Yap("Gözünü kapat, dinle", "dinle"), Yap("Erken yat; sabah namazı seni dinlendirsin", ""))),
        Hal("yalniz", "Yalnız", listOf(
            Ayet(2, 186, "وَاِذَا سَاَلَكَ عِبَادٖي عَنّٖي فَاِنّٖي قَرٖيبٌ", "Kullarım sana beni sorarsa: Ben çok yakınım.", "Bakara 186"),
            Ayet(50, 16, "وَنَحْنُ اَقْرَبُ اِلَيْهِ مِنْ حَبْلِ الْوَرٖيدِ", "Biz ona şah damarından daha yakınız.", "Kâf 16"),
            Ayet(57, 4, "وَهُوَ مَعَكُمْ اَيْنَ مَا كُنْتُمْ", "Nerede olursanız olun, O sizinle beraberdir.", "Hadîd 4")),
            listOf("Allah buyurur: Kulum beni andığında ben onunla beraberim." to "Buhârî, Tevhîd 15 (7405); Müslim, Zikir 2 (2675)"),
            listOf(Yap("O'nunla konuş; kelimelerin düzgün olması gerekmez", "dua"), Yap("Bir dostunu ara, sesini duy", "ara"), Yap("Bugün bir vakti camide, cemaatle kıl", ""), Yap("Rabbine yaz", "yaz"))),
        Hal("uzgun", "Üzgün", listOf(
            Ayet(93, 3, "مَا وَدَّعَكَ رَبُّكَ وَمَا قَلٰى", "Rabbin seni bırakmadı, sana darılmadı da.", "Duhâ 3"),
            Ayet(93, 5, "وَلَسَوْفَ يُعْطٖيكَ رَبُّكَ فَتَرْضٰى", "Rabbin sana verecek, sen de razı olacaksın.", "Duhâ 5"),
            Ayet(9, 40, "لَا تَحْزَنْ اِنَّ اللّٰهَ مَعَنَا", "Üzülme, Allah bizimle beraber.", "Tevbe 40")),
            listOf("Müminin işine şaşılır: her hâli hayırdır. Sevinirse şükreder, darlığa düşerse sabreder; ikisi de onun için hayırdır." to "Müslim, Zühd 64 (2999)", "Müslümana dokunan yorgunluk, hastalık, keder, hatta ayağına batan diken bile günahlarına kefaret olur." to "Buhârî, Merdâ 1 (5641); Müslim, Birr 52"),
            listOf(Yap("Ağlamak ayıp değil. Secdede ağla", ""), Yap("Derdini Rabbine aç", "dua"), Yap("Güvendiğin birine anlat", "ara"), Yap("Beş dakika otur", "otur"))),
        Hal("kaygili", "Kaygılı", listOf(
            Ayet(65, 3, "وَمَنْ يَتَوَكَّلْ عَلَى اللّٰهِ فَهُوَ حَسْبُهُ", "Kim Allah'a dayanırsa, O ona yeter.", "Talâk 3"),
            Ayet(9, 51, "لَنْ يُصٖيبَنَٓا اِلَّا مَا كَتَبَ اللّٰهُ لَنَاۚ هُوَ مَوْلٰينَا", "Başımıza ancak Allah'ın bizim için yazdığı gelir; O bizim sahibimizdir.", "Tevbe 51"),
            Ayet(3, 173, "حَسْبُنَا اللّٰهُ وَنِعْمَ الْوَكٖيلُ", "Allah bize yeter; O ne güzel vekildir.", "Âl-i İmrân 173")),
            listOf("Allah'ım! Kederden ve üzüntüden, âcizlikten ve tembellikten sana sığınırım." to "Buhârî, Daavât 36 (6369)"),
            listOf(Yap("\"Hasbünallâhu ve ni'mel vekîl\" de; anlamını düşünerek", ""), Yap("Elinden geleni yaz, gerisini O'na bırak", "yaz"), Yap("Kur'an'ı aç, bir sayfa oku", "kuran"), Yap("İki rekât namaz, sonra dua", "dua"))),
        Hal("pisman", "Pişman", listOf(
            Ayet(39, 53, "لَا تَقْنَطُوا مِنْ رَحْمَةِ اللّٰهِ", "Allah'ın rahmetinden ümit kesmeyin.", "Zümer 53"),
            Ayet(4, 110, "وَمَنْ يَعْمَلْ سُٓوءًا اَوْ يَظْلِمْ نَفْسَهُ ثُمَّ يَسْتَغْفِرِ اللّٰهَ يَجِدِ اللّٰهَ غَفُورًا رَحٖيمًا", "Kim kötülük eder, sonra Allah'tan bağışlanma dilerse, O'nu bağışlayan ve merhamet eden bulur.", "Nisâ 110"),
            Ayet(25, 70, "فَاُو۬لٰٓئِكَ يُبَدِّلُ اللّٰهُ سَيِّـَٔاتِهِمْ حَسَنَاتٍ", "Allah onların kötülüklerini iyiliğe çevirir.", "Furkân 70")),
            listOf("Âdemoğlunun her biri hata eder; hata edenlerin en hayırlısı tövbe edenlerdir." to "Tirmizî, Kıyâmet 49 (2499)"),
            listOf(Yap("Bırak, pişman ol, bir daha dönmemeye niyet et", ""), Yap("Abdest al, iki rekât tövbe namazı kıl", ""), Yap("Bağışlanma dile", "otur"), Yap("Kul hakkı varsa bugün helallik iste", "ara"))),
        Hal("daginik", "Dağınık", listOf(
            Ayet(59, 18, "وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ", "Herkes baksın: yarın için önden ne gönderdi?", "Haşr 18"),
            Ayet(63, 9, "لَا تُلْهِكُمْ اَمْوَالُكُمْ وَلَٓا اَوْلَادُكُمْ عَنْ ذِكْرِ اللّٰهِ", "Mallarınız ve çocuklarınız sizi Allah'ı anmaktan alıkoymasın.", "Münâfikûn 9")),
            listOf("İki nimet vardır ki insanların çoğu onda aldanır: sağlık ve boş vakit." to "Buhârî, Rikâk 1 (6412)"),
            listOf(Yap("Bir dakika dur, tek soru", "dusun"), Yap("Bugün için tek iş seç, gerisini yarına yaz", "hedef"), Yap("Telefonu başka odaya koy, yarım saat", ""), Yap("Bir sayfa Kur'an", "kuran"))),
        Hal("ofkeli", "Öfkeli", listOf(
            Ayet(3, 134, "وَالْكَاظِمٖينَ الْغَيْظَ وَالْعَافٖينَ عَنِ النَّاسِۜ وَاللّٰهُ يُحِبُّ الْمُحْسِنٖينَ", "Onlar öfkelerini yutar, insanları affederler. Allah iyilik edenleri sever.", "Âl-i İmrân 134"),
            Ayet(41, 34, "اِدْفَعْ بِالَّتٖي هِيَ اَحْسَنُ", "Kötülüğü en güzel olanla karşıla.", "Fussilet 34")),
            listOf("Biriniz öfkelendiğinde ayaktaysa otursun; geçmezse uzansın." to "Ebû Dâvûd, Edeb 4 (4782)", "Güçlü, güreşte yenen değil; öfkelendiğinde kendine sahip olandır." to "Buhârî, Edeb 76 (6114); Müslim, Birr 107"),
            listOf(Yap("Sus. Otur. Abdest al", ""), Yap("Mesajı şimdi gönderme; yaz, yarın bak", "yaz"), Yap("Onun için bir hayır dua et", "dua"))),
        Hal("kararsiz", "Kararsız", listOf(
            Ayet(3, 159, "فَاِذَا عَزَمْتَ فَتَوَكَّلْ عَلَى اللّٰهِ", "Karar verdin mi, artık Allah'a dayan.", "Âl-i İmrân 159"),
            Ayet(2, 216, "وَعَسٰٓى اَنْ تَكْرَهُوا شَيْـًٔا وَهُوَ خَيْرٌ لَكُمْ", "Hoşunuza gitmeyen bir şey sizin için hayırlı olabilir.", "Bakara 216"),
            Ayet(28, 24, "رَبِّ اِنّٖي لِمَٓا اَنْزَلْتَ اِلَيَّ مِنْ خَيْرٍ فَقٖيرٌ", "Rabbim! Bana indireceğin her hayra muhtacım.", "Kasas 24")),
            listOf("Biriniz bir işe niyetlenince farz dışında iki rekât namaz kılsın, sonra istihare duasını okusun." to "Buhârî, Daavât 48 (6382)"),
            listOf(Yap("İstihare: iki rekât ve duası", "istihare"), Yap("Bilen birine danış", "ara"), Yap("İki yolu da yaz, yan yana gör", "yaz"))),
        Hal("sukur", "Şükür dolu", listOf(
            Ayet(14, 7, "لَئِنْ شَكَرْتُمْ لَاَزٖيدَنَّكُمْ", "Şükrederseniz, elbette artırırım.", "İbrahim 7"),
            Ayet(55, 13, "فَبِاَيِّ اٰلَٓاءِ رَبِّكُمَا تُكَذِّبَانِ", "Rabbinizin hangi nimetini inkâr edebilirsiniz?", "Rahmân 13"),
            Ayet(16, 18, "وَاِنْ تَعُدُّوا نِعْمَةَ اللّٰهِ لَا تُحْصُوهَا", "Allah'ın nimetlerini saymaya kalksanız, bitiremezsiniz.", "Nahl 18")),
            listOf("İnsanlara teşekkür etmeyen, Allah'a da şükretmez." to "Ebû Dâvûd, Edeb 11 (4811); Tirmizî, Birr 35"),
            listOf(Yap("Şükür secdesi yap", ""), Yap("Bugünkü nimeti bir cümleyle yaz", "yaz"), Yap("Birine teşekkür et", "ara"), Yap("Küçük de olsa bir sadaka", ""))))
    fun hal(k: String): Hal? = HAL.firstOrNull { it.k == k }

    /** Avludaki soru, vakte göre: 0 gece · 1 sabah · 2 öğle · 3 ikindi · 4 akşam */
    val SORU = listOf(
        listOf("Herkes uyurken içinden ne geçiyor?", "Günü nasıl bir kalple kapatıyorsun?", "Kalbin nasıl?", "Bu gece Rabbine ne götürüyorsun?", "Uyumadan önce kalbin nerede?"),
        listOf("Güne nasıl bir kalple başlıyorsun?", "Bugün kalbinde ne var?", "Uyandığında ilk ne düşündün?", "Kalbin nasıl?", "Bu sabah içinden ne geçiyor?"),
        listOf("Telaşın arasında kalbin nerede?", "Günün ortasında nasılsın?", "Kalbin nasıl?", "Şu an içinde ne ağır basıyor?"),
        listOf("Gün eksiliyor. Kalbin nasıl?", "Bugünden geriye ne kaldı?", "Kalbin nasıl?", "İkindi oldu; içinden ne geçiyor?"),
        listOf("Bugün seni ne yordu?", "Eve nasıl bir kalple döndün?", "Kalbin nasıl?", "Güneş battı. İçinde ne kaldı?", "Bugün kalbin neye takıldı?"))
    /** Vaktin en olası hâlleri önce görünür */
    private val ONCE = listOf(
        listOf("daralmis", "huzursuz", "pisman", "yalniz", "sukur"), listOf("sukur", "yorgun", "kaygili", "daginik", "huzursuz"),
        listOf("daginik", "yorgun", "ofkeli", "daralmis", "sukur"), listOf("yorgun", "daginik", "huzursuz", "kararsiz", "sukur"),
        listOf("yorgun", "daralmis", "huzursuz", "sukur", "pisman"))
    fun haller(v: Int): List<Hal> = ONCE[v].mapNotNull { hal(it) }.let { it + HAL.filter { h -> h !in it } }

    /** Tefekkür soruları (vakte göre değil, sırayla; her gün başka) */
    val DUSUN = listOf("Bugün hangi nimeti fark etmeden kullandın?", "Kimin gönlünü almadan uyuyorsun?", "Bu telefonu eline aldığında ne arıyordun?", "Yarın sorulsa, bugünden neyi gösterirdin?",
        "Seni yaratan, seni bugün nerede gördü?", "Bir yıl ömrün kalsa neyi bırakırdın?", "Sabah uyanman sana neden verildi?", "En son ne zaman yalnız Allah için bir şey yaptın?",
        "Kalbini en çok ne meşgul ediyor?", "Hangi duan kabul oldu da fark etmedin?", "Annen baban için bugün ne yaptın?", "Neyi kaybetmekten korkuyorsun? O sana kimin emaneti?",
        "Gökyüzüne en son ne zaman baktın?", "Kimse görmese de yapacağın iyilik ne?", "Hangi alışkanlığın seni Rabbinden uzaklaştırıyor?", "Bugün kimin yükünü hafiflettin?",
        "Namazda aklın en çok nereye gidiyor?", "Bir ağaç tesbih ediyorsa, sen bugün ne kadar andın?", "Dünyadan götürebileceğin ne biriktirdin?", "Seni üzen kişiyi affetsen ne hafifler?",
        "Şu nefesi kim veriyor?", "Bugün sana gülümseyen kimdi?", "Neyin peşinde koşuyorsun, sonunda ne var?", "Kabre girerken yanında ne olsun isterdin?")

    /** Oturma ve dua bitince: hüküm vermeden, hadisin kendisi */
    val SONRA = listOf(
        "Kulum bana bir karış yaklaşırsa ben ona bir arşın yaklaşırım; bana yürüyerek gelirse ben ona koşarak gelirim." to "Kudsî hadis · Buhârî, Tevhîd 15 (7405); Müslim, Zikir 2",
        "Kulum beni kendi içinde anarsa, ben de onu kendi katımda anarım." to "Kudsî hadis · Buhârî, Tevhîd 15 (7405); Müslim, Zikir 2",
        "Dile hafif, mizanda ağır, Rahmân'a sevgili iki söz: Sübhânallâhi ve bihamdihî, sübhânallâhi'l-azîm." to "Buhârî, Daavât 65 (6406); Müslim, Zikir 31",
        "Kim \"Sübhânallâhi'l-azîm ve bihamdihî\" derse, onun için cennette bir hurma ağacı dikilir." to "Tirmizî, Daavât 59 (3464)")

    /** Dua konuları: başlangıç sözü ve Peygamberimizin ﷺ ya da Kur'an'ın bir duası (okunuş, anlam, kaynak) */
    class Konu(val ad: String, val soz: String, val okunus: String, val anlam: String, val kaynak: String)
    val DUA = listOf(
        Konu("Ailem", "Yâ Rabbi, evimize huzur ver. Annemi, babamı, eşimi, çocuklarımı…", "Rabbena'ğfir lî ve li-vâlideyye ve li'l-mü'minîne yevme yekûmü'l-hisâb.", "Rabbimiz! Hesap günü beni, annemi babamı ve müminleri bağışla.", "İbrahim 41"),
        Konu("Ahiretim", "Yâ Rabbi, beni ateşten koru. Ailemle birlikte cennetinde…", "Rabbenâ âtinâ fi'd-dünyâ haseneten ve fi'l-âhirati haseneten ve kınâ azâbe'n-nâr.", "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver, bizi ateşten koru.", "Bakara 201; Buhârî, Daavât 55"),
        Konu("Kalbim", "Yâ Rabbi, kalbimi sana çevir. Beni sensiz bırakma…", "Yâ mukallibe'l-kulûb, sebbit kalbî alâ dînik.", "Ey kalpleri çeviren! Kalbimi dinin üzere sabit kıl.", "Tirmizî, Kader 7 (2140)"),
        Konu("Günahım", "Yâ Rabbi, biliyorsun. Affet beni…", "Allâhümme inneke afüvvün tühibbü'l-afve fa'fu annî.", "Allah'ım! Sen affedicisin, affetmeyi seversin; beni affet.", "Tirmizî, Daavât 84 (3513)"),
        Konu("İlmim, vaktim", "Yâ Rabbi, zamanıma bereket ver. Öğrendiğimi faydalı kıl…", "Rabbi zidnî ilmâ.", "Rabbim! İlmimi artır.", "Tâhâ 114"),
        Konu("Sağlığım, rızkım", "Yâ Rabbi, beni kimseye muhtaç etme. Helalinden ver…", "Allâhümme innî es'elüke'l-hüdâ ve't-tükâ ve'l-afâfe ve'l-ğınâ.", "Allah'ım! Senden hidayet, takva, iffet ve gönül zenginliği isterim.", "Müslim, Zikir 72 (2721)"),
        Konu("Dostlarım", "Yâ Rabbi, şu kardeşime… (adını söyle)", "", "Müslümanın, yanında olmayan kardeşi için ettiği dua kabul olur; melek de \"Sana da aynısı\" der.", "Müslim, Zikir 88 (2733)"),
        Konu("Ümmet", "Yâ Rabbi, zulüm altındakilere yetiş. Açlara, yetimlere…", "Rabbena'ğfir lenâ ve li-ihvânine'llezîne sebekûnâ bi'l-îmân.", "Rabbimiz! Bizi ve bizden önce iman etmiş kardeşlerimizi bağışla.", "Haşr 10"),
        Konu("Bugünkü derdim", "Yâ Rabbi, bugün içimde şu var…", "Hasbünallâhu ve ni'me'l-vekîl.", "Allah bize yeter; O ne güzel vekildir.", "Âl-i İmrân 173"))
}
