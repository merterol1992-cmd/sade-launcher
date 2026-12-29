package com.humam.sade

/**
 * Ahiret Yolum'un (yol ve bahçe görünümü) içeriği. Ayetlerin Arapçası uygulamanın mushafından harfi harfine alınır (HuzurTest denetler);
 * Türkçeleri Diyanet meallerinin ifadesine yakın, kısa söyleyiştir (26 Aralık 2026'da karşılaştırıldı). Hadislerin yanında kaynağı durur.
 */
object Huzur {
    class Ayet(val sure: Int, val no: Int, val ar: String, val meal: String, val kaynak: String, val son: Int = 0, val not: String = "")
    /** is: dokununca açılan yer; boşsa telefonu bıraktıran sakin ekran, "niyet" ise bugün için niyet. [soz]: o ekrandaki tek cümle ve kaynağı */
    class Yap(val ad: String, val iste: String, val soz: String = "", val kaynak: String = "") { /** Çarkta görünen kısa ad */ val kisa: String get() = KISA[ad] ?: ad }
    class Hal(val k: String, val ad: String, val ayet: List<Ayet>, val hadis: List<Pair<String, String>>, val yap: List<Yap>, /** İyi hâlde sayfayı bitiren tek soru */ val soru: String = "") { val iyi: Boolean get() = soru.isNotEmpty() }

    /** Ahiret Yolum'a girerken karşılayan ayetler: her girişte sıradaki */
    val KAPI = listOf(
        Ayet(81, 26, "فَاَيْنَ تَذْهَبُونَ", "Öyleyse nereye gidiyorsunuz?", "Tekvîr 26"),
        Ayet(89, 28, "اِرْجِعٖٓي اِلٰى رَبِّكِ رَاضِيَةً مَرْضِيَّةً", "Sen O'ndan razı, O senden razı olarak\nRabbine dön.", "Fecr 28"),
        Ayet(75, 20, "كَلَّا بَلْ تُحِبُّونَ الْعَاجِلَةَۙ وَتَذَرُونَ الْاٰخِرَةَ", "Hayır! Siz çabucak geçen dünyayı seviyor,\nahireti bırakıyorsunuz.", "Kıyâme 20-21", 21),
        Ayet(57, 16, "اَلَمْ يَاْنِ لِلَّذٖينَ اٰمَنُٓوا اَنْ تَخْشَعَ قُلُوبُهُمْ لِذِكْرِ اللّٰهِ", "İman edenlerin kalplerinin Allah'ı anmakla ürpereceği zaman\nhâlâ gelmedi mi?", "Hadîd 16"),
        Ayet(51, 56, "وَمَا خَلَقْتُ الْجِنَّ وَالْاِنْسَ اِلَّا لِيَعْبُدُونِ", "Ben cinleri ve insanları ancak bana kulluk etsinler diye yarattım.", "Zâriyât 56"),
        Ayet(23, 115, "اَفَحَسِبْتُمْ اَنَّمَا خَلَقْنَاكُمْ عَبَثًا وَاَنَّكُمْ اِلَيْنَا لَا تُرْجَعُونَ", "Sizi boş yere yarattığımızı ve bize döndürülmeyeceğinizi mi sandınız?", "Mü'minûn 115"),
        Ayet(59, 18, "وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ", "Herkes, yarına ne hazırladığına baksın.", "Haşr 18"),
        Ayet(6, 162, "اِنَّ صَلَاتٖي وَنُسُكٖي وَمَحْيَايَ وَمَمَاتٖي لِلّٰهِ رَبِّ الْعَالَمٖينَ", "Şüphesiz benim namazım, ibadetim, hayatım ve ölümüm\nâlemlerin Rabbi Allah içindir.", "En'âm 162"),
        Ayet(87, 17, "وَالْاٰخِرَةُ خَيْرٌ وَاَبْقٰى", "Oysa ahiret daha hayırlı ve daha kalıcıdır.", "A'lâ 17"),
        Ayet(20, 124, "وَمَنْ اَعْرَضَ عَنْ ذِكْرٖي فَاِنَّ لَهُ مَعٖيشَةً ضَنْكًا", "Kim beni anmaktan yüz çevirirse, şüphesiz onun sıkıntılı bir hayatı olur.", "Tâhâ 124"),
        Ayet(29, 69, "وَالَّذٖينَ جَاهَدُوا فٖينَا لَنَهْدِيَنَّهُمْ سُبُلَنَا", "Bizim uğrumuzda çabalayanları elbette yollarımıza ulaştırırız.", "Ankebût 69"),
        Ayet(82, 6, "يَٓا اَيُّهَا الْاِنْسَانُ مَا غَرَّكَ بِرَبِّكَ الْكَرٖيمِ", "Ey insan! İhsanı bol Rabbine karşı seni aldatan nedir?", "İnfitâr 6"),
        Ayet(51, 50, "فَفِرُّٓوا اِلَى اللّٰهِ", "O hâlde Allah'a koşun.", "Zâriyât 50"),
        Ayet(21, 1, "اِقْتَرَبَ لِلنَّاسِ حِسَابُهُمْ وَهُمْ فٖي غَفْلَةٍ مُعْرِضُونَ", "İnsanların hesaba çekilecekleri gün yaklaştı.\nOnlar ise gaflet içinde yüz çeviriyorlar.", "Enbiyâ 1"),
        Ayet(102, 1, "اَلْهٰيكُمُ التَّكَاثُرُۙ حَتّٰى زُرْتُمُ الْمَقَابِرَ", "Çokluk yarışı sizi oyaladı,\nta kabirlere varıncaya kadar.", "Tekâsür 1-2", 2),
        Ayet(29, 64, "وَمَا هٰذِهِ الْحَيٰوةُ الدُّنْيَٓا اِلَّا لَهْوٌ وَلَعِبٌۜ وَاِنَّ الدَّارَ الْاٰخِرَةَ لَهِيَ الْحَيَوَانُۢ", "Bu dünya hayatı ancak bir eğlence ve oyundan ibarettir.\nAhiret yurduna gelince, işte asıl hayat odur.", "Ankebût 64"),
        Ayet(55, 26, "كُلُّ مَنْ عَلَيْهَا فَانٍۚ وَيَبْقٰى وَجْهُ رَبِّكَ ذُو الْجَلَالِ وَالْاِكْرَامِ", "Yeryüzünde bulunan herkes fânidir.\nYalnız azamet ve ikram sahibi Rabbinin zatı bâki kalacaktır.", "Rahmân 26-27", 27),
        Ayet(35, 15, "يَٓا اَيُّهَا النَّاسُ اَنْتُمُ الْفُقَرَٓاءُ اِلَى اللّٰهِ", "Ey insanlar! Allah'a muhtaç olan sizsiniz.", "Fâtır 15"),
        Ayet(9, 38, "اَرَضٖيتُمْ بِالْحَيٰوةِ الدُّنْيَا مِنَ الْاٰخِرَةِ", "Ahiretten vazgeçip dünya hayatına mı razı oldunuz?", "Tevbe 38"),
        Ayet(35, 5, "فَلَا تَغُرَّنَّكُمُ الْحَيٰوةُ الدُّنْيَا", "Sakın dünya hayatı sizi aldatmasın.", "Fâtır 5"),
        Ayet(24, 22, "اَلَا تُحِبُّونَ اَنْ يَغْفِرَ اللّٰهُ لَكُمْ", "Allah'ın sizi bağışlamasını istemez misiniz?", "Nûr 22"),
        Ayet(28, 88, "كُلُّ شَيْءٍ هَالِكٌ اِلَّا وَجْهَهُۜ لَهُ الْحُكْمُ وَاِلَيْهِ تُرْجَعُونَ", "O'nun zatından başka her şey yok olacaktır.\nHüküm O'nundur ve O'na döndürüleceksiniz.", "Kasas 88"))

    /** Yazılar çekilince bahçenin üstünden geçen, yatıştıran ayetler */
    val GECEN = listOf(
        Ayet(94, 1, "اَلَمْ نَشْرَحْ لَكَ صَدْرَكَ", "Biz senin göğsünü açıp genişletmedik mi?", "İnşirah 1"),
        Ayet(94, 2, "وَوَضَعْنَا عَنْكَ وِزْرَكَۙ اَلَّذٖٓي اَنْقَضَ ظَهْرَكَ", "Belini büken yükünü üzerinden almadık mı?", "İnşirah 2-3", 3),
        Ayet(94, 4, "وَرَفَعْنَا لَكَ ذِكْرَكَ", "Senin şanını yüceltmedik mi?", "İnşirah 4"),
        Ayet(94, 5, "فَاِنَّ مَعَ الْعُسْرِ يُسْرًا", "Elbette zorlukla beraber bir kolaylık vardır.", "İnşirah 5"),
        Ayet(94, 6, "اِنَّ مَعَ الْعُسْرِ يُسْرًا", "Şüphesiz ki zorlukla beraber bir kolaylık vardır.", "İnşirah 6"),
        Ayet(93, 3, "مَا وَدَّعَكَ رَبُّكَ وَمَا قَلٰى", "Rabbin seni bırakmadı, sana darılmadı da.", "Duhâ 3"),
        Ayet(93, 5, "وَلَسَوْفَ يُعْطٖيكَ رَبُّكَ فَتَرْضٰى", "Şüphesiz Rabbin sana verecek, sen de razı olacaksın.", "Duhâ 5"),
        Ayet(2, 186, "وَاِذَا سَاَلَكَ عِبَادٖي عَنّٖي فَاِنّٖي قَرٖيبٌۜ اُجٖيبُ دَعْوَةَ الدَّاعِ اِذَا دَعَانِ", "Kullarım sana beni sorarsa, şüphesiz ben çok yakınım.\nBana dua edenin duasına karşılık veririm.", "Bakara 186"),
        Ayet(50, 16, "وَنَحْنُ اَقْرَبُ اِلَيْهِ مِنْ حَبْلِ الْوَرٖيدِ", "Biz ona şah damarından daha yakınız.", "Kâf 16"),
        Ayet(57, 4, "وَهُوَ مَعَكُمْ اَيْنَ مَا كُنْتُمْ", "Nerede olursanız olun, O sizinle beraberdir.", "Hadîd 4"),
        Ayet(2, 222, "اِنَّ اللّٰهَ يُحِبُّ التَّوَّابٖينَ وَيُحِبُّ الْمُتَطَهِّرٖينَ", "Şüphesiz Allah çok tövbe edenleri sever, temizlenenleri de sever.", "Bakara 222"),
        Ayet(11, 90, "اِنَّ رَبّٖي رَحٖيمٌ وَدُودٌ", "Şüphesiz Rabbim çok merhametlidir, çok sever.", "Hûd 90"),
        Ayet(53, 39, "وَاَنْ لَيْسَ لِلْاِنْسَانِ اِلَّا مَا سَعٰى", "İnsan için ancak çalıştığının karşılığı vardır.", "Necm 39"),
        Ayet(17, 70, "وَلَقَدْ كَرَّمْنَا بَنٖٓي اٰدَمَ", "Andolsun, biz insanoğlunu şerefli kıldık.", "İsrâ 70"),
        Ayet(2, 115, "فَاَيْنَمَا تُوَلُّوا فَثَمَّ وَجْهُ اللّٰهِ", "Nereye dönerseniz Allah'ın yüzü (zatı) oradadır.", "Bakara 115"),
        Ayet(6, 59, "وَمَا تَسْقُطُ مِنْ وَرَقَةٍ اِلَّا يَعْلَمُهَا", "O'nun bilgisi dışında bir yaprak bile düşmez.", "En'âm 59"),
        Ayet(13, 28, "اَلَا بِذِكْرِ اللّٰهِ تَطْمَئِنُّ الْقُلُوبُ", "Bilin ki kalpler ancak Allah'ı anmakla huzur bulur.", "Ra'd 28"))
    /** Dünyanın küçüklüğünü, ahiretin önceliğini hatırlatanlar: ağır geçmeyen günlerde yatıştıranlarla dönüşümlü geçer */
    val DUNYA = listOf(
        Ayet(57, 20, "اِعْلَمُٓوا اَنَّمَا الْحَيٰوةُ الدُّنْيَا لَعِبٌ وَلَهْوٌ وَزٖينَةٌ وَتَفَاخُرٌ بَيْنَكُمْ وَتَكَاثُرٌ فِي الْاَمْوَالِ وَالْاَوْلَادِ", "Bilin ki dünya hayatı ancak bir oyun, bir eğlence, bir süs, aranızda bir övünme\nve daha çok mal ve evlat sahibi olma yarışından ibarettir.", "Hadîd 20"),
        Ayet(87, 16, "بَلْ تُؤْثِرُونَ الْحَيٰوةَ الدُّنْيَاۘ وَالْاٰخِرَةُ خَيْرٌ وَاَبْقٰى", "Fakat siz dünya hayatını tercih ediyorsunuz.\nOysa ahiret daha hayırlı ve daha kalıcıdır.", "A'lâ 16-17", 17),
        Ayet(3, 185, "وَمَا الْحَيٰوةُ الدُّنْيَٓا اِلَّا مَتَاعُ الْغُرُورِ", "Dünya hayatı, aldatıcı bir faydadan başka bir şey değildir.", "Âl-i İmrân 185"),
        Ayet(76, 27, "اِنَّ هٰٓؤُ۬لَٓاءِ يُحِبُّونَ الْعَاجِلَةَ وَيَذَرُونَ وَرَٓاءَهُمْ يَوْمًا ثَقٖيلًا", "Şu insanlar çabucak geçen dünyayı seviyor,\nönlerindeki ağır bir günü ihmal ediyorlar.", "İnsân 27"),
        Ayet(16, 96, "مَا عِنْدَكُمْ يَنْفَدُ وَمَا عِنْدَ اللّٰهِ بَاقٍ", "Sizin yanınızdaki tükenir, Allah katındaki ise kalıcıdır.", "Nahl 96"),
        Ayet(6, 32, "وَمَا الْحَيٰوةُ الدُّنْيَٓا اِلَّا لَعِبٌ وَلَهْوٌۜ وَلَلدَّارُ الْاٰخِرَةُ خَيْرٌ لِلَّذٖينَ يَتَّقُونَۜ اَفَلَا تَعْقِلُونَ", "Dünya hayatı bir oyun ve eğlenceden başka bir şey değildir.\nSakınanlar için ahiret yurdu elbette daha hayırlıdır. Hâlâ akıl etmiyor musunuz?", "En'âm 32"),
        Ayet(79, 46, "كَاَنَّهُمْ يَوْمَ يَرَوْنَهَا لَمْ يَلْبَثُٓوا اِلَّا عَشِيَّةً اَوْ ضُحٰيهَا", "Kıyameti gördükleri gün, dünyada sadece\nbir akşam ya da bir kuşluk vakti kadar kaldıklarını sanırlar.", "Nâziât 46"),
        Ayet(28, 60, "وَمَٓا اُو۫تٖيتُمْ مِنْ شَيْءٍ فَمَتَاعُ الْحَيٰوةِ الدُّنْيَا وَزٖينَتُهَاۚ وَمَا عِنْدَ اللّٰهِ خَيْرٌ وَاَبْقٰى", "Size verilen şeyler, dünya hayatının geçimliği ve süsüdür.\nAllah katında olan ise daha hayırlı ve daha kalıcıdır.", "Kasas 60"),
        Ayet(13, 26, "وَمَا الْحَيٰوةُ الدُّنْيَا فِي الْاٰخِرَةِ اِلَّا مَتَاعٌ", "Oysa ahiretin yanında dünya hayatı,\ngeçici bir faydadan başka bir şey değildir.", "Ra'd 26"),
        Ayet(17, 19, "وَمَنْ اَرَادَ الْاٰخِرَةَ وَسَعٰى لَهَا سَعْيَهَا وَهُوَ مُؤْمِنٌ فَاُو۬لٰٓئِكَ كَانَ سَعْيُهُمْ مَشْكُورًا", "Kim ahireti ister ve inanmış olarak onun için gereği gibi çalışırsa,\nişte onların çalışması makbuldür.", "İsrâ 19"),
        Ayet(4, 77, "قُلْ مَتَاعُ الدُّنْيَا قَلٖيلٌۚ وَالْاٰخِرَةُ خَيْرٌ لِمَنِ اتَّقٰى", "De ki: Dünyanın geçimliği azdır.\nSakınan için ahiret daha hayırlıdır.", "Nisâ 77"),
        Ayet(40, 39, "اِنَّمَا هٰذِهِ الْحَيٰوةُ الدُّنْيَا مَتَاعٌۘ وَاِنَّ الْاٰخِرَةَ هِيَ دَارُ الْقَرَارِ", "Şüphesiz bu dünya hayatı geçici bir faydadır.\nAhiret ise asıl kalınacak yurttur.", "Mü'min 39"),
        Ayet(23, 112, "قَالَ كَمْ لَبِثْتُمْ فِي الْاَرْضِ عَدَدَ سِنٖينَ قَالُوا لَبِثْنَا يَوْمًا اَوْ بَعْضَ يَوْمٍ", "\"Yeryüzünde kaç yıl kaldınız?\" der.\n\"Bir gün ya da günün bir kısmı kadar kaldık\" derler.", "Mü'minûn 112-113", 113),
        Ayet(18, 46, "اَلْمَالُ وَالْبَنُونَ زٖينَةُ الْحَيٰوةِ الدُّنْيَاۚ وَالْبَاقِيَاتُ الصَّالِحَاتُ خَيْرٌ عِنْدَ رَبِّكَ ثَوَابًا وَخَيْرٌ اَمَلًا", "Mal ve evlat dünya hayatının süsüdür.\nKalıcı olan salih ameller ise Rabbinin katında sevapça da umutça da daha hayırlıdır.", "Kehf 46"),
        Ayet(30, 7, "يَعْلَمُونَ ظَاهِرًا مِنَ الْحَيٰوةِ الدُّنْيَاۚ وَهُمْ عَنِ الْاٰخِرَةِ هُمْ غَافِلُونَ", "Onlar dünya hayatının görünen yüzünü bilirler,\nahiretten ise habersizdirler.", "Rûm 7")) + KAPI.filter { it.kaynak in setOf("Ankebût 64", "Kıyâme 20-21", "Fâtır 5", "Tevbe 38", "Haşr 18") }
    /** Sıradaki geçen ayet; [agir] günde yalnız yatıştıranlar */
    fun gecen(n: Int, agir: Boolean): Ayet = if (agir) GECEN[Math.floorMod(n, GECEN.size)] else Math.floorDiv(n, 2).let { m -> if (n % 2 == 0) GECEN[Math.floorMod(m, GECEN.size)] else DUNYA[Math.floorMod(m, DUNYA.size)] }
    val GECE = listOf(
        Ayet(73, 6, "اِنَّ نَاشِئَةَ الَّيْلِ هِيَ اَشَدُّ وَطْـًٔا وَاَقْوَمُ قٖيلًا", "Şüphesiz gece kalkışı daha tesirli, okumak da daha elverişlidir.", "Müzzemmil 6"),
        Ayet(17, 79, "وَمِنَ الَّيْلِ فَتَهَجَّدْ بِهٖ نَافِلَةً لَكَۗ عَسٰٓى اَنْ يَبْعَثَكَ رَبُّكَ مَقَامًا مَحْمُودًا", "Gecenin bir kısmında uyan, sana mahsus fazladan namaz kıl.\nBelki Rabbin seni övülmüş bir makama yükseltir.", "İsrâ 79"),
        Ayet(32, 16, "تَتَجَافٰى جُنُوبُهُمْ عَنِ الْمَضَاجِعِ يَدْعُونَ رَبَّهُمْ خَوْفًا وَطَمَعًا", "Vücutları yataklardan uzak kalır; korkuyla ve umutla Rablerine yalvarırlar.", "Secde 16"))

    /** Hâle göre Peygamberimizin ve Kur'an'ın duaları: Icerik.DUA başlıkları (kaynakları orada) */
    val HAL_DUA = mapOf(
        "daralmis" to listOf("Sıkıntı anında", "Hz. Yûnus'un duası", "Beni nefsime bırakma"), "huzursuz" to listOf("Kalp sebatı", "Tasa ve üzüntüden sığınma", "Kalbimizi eğriltme"),
        "yorgun" to listOf("Tasa ve üzüntüden sığınma", "Hz. Fâtıma tesbihi", "Yâ Hayyu yâ Kayyûm"), "yalniz" to listOf("Hz. Zekeriyyâ'nın duası", "Senin sevgini isterim", "Beni nefsime bırakma"),
        "uzgun" to listOf("Hüzün ve keder", "Musibet anında", "Hz. Eyyûb'un duası"), "kaygili" to listOf("Hasbünallâh", "Tasa ve üzüntüden sığınma", "Hasbiyallâh (yedi kez)"),
        "pisman" to listOf("Seyyidü'l-istiğfâr", "Hz. Ebû Bekir'e öğrettiği", "Hz. Âdem'in duası"), "daginik" to listOf("Zikir, şükür, güzel ibadet", "Faydasız ilimden sığınma", "Beni nefsime bırakma"),
        "ofkeli" to listOf("Öfkelenince", "Hatalarımı bağışla", "Kalpte kin bırakma"), "kararsiz" to listOf("İstihare", "Hz. Mûsâ'nın duası", "Mağaradaki gençlerin duası"), "sukur" to listOf("Zikir, şükür, güzel ibadet", "Hz. Süleyman'ın duası", "Nimetin gitmesinden sığınma"),
        "huzurlu" to listOf("Nimetin gitmesinden sığınma", "Kalbimizi eğriltme", "Senin sevgini isterim"), "sevincli" to listOf("Hz. Süleyman'ın duası", "Zikir, şükür, güzel ibadet", "Nimetin gitmesinden sığınma"), "umutlu" to listOf("Hidayet ve takva", "En çok yaptığı dua", "Dinimi, dünyamı, ahiretimi düzelt"))
    /** Dua konusunun yanına, sırayla */
    val KONU_DUA = mapOf(
        "Ailem" to listOf("Aile için"), "Ahiretim" to listOf("Azabından koru (üç kez)", "Dinimi, dünyamı, ahiretimi düzelt"), "Kalbim" to listOf("Senin sevgini isterim", "Zikir, şükür, güzel ibadet", "Beni nefsime bırakma"),
        "Günahım" to listOf("Seyyidü'l-istiğfâr", "Hz. Ebû Bekir'e öğrettiği", "Hatalarımı bağışla", "Hz. Âdem'in duası"), "İlmim, vaktim" to listOf("Sabah namazından sonra", "Faydasız ilimden sığınma"),
        "Sağlığım, rızkım" to listOf("Âfiyet (üç kez)", "Borçtan kurtulmak", "Ağrı ve hastalıkta"), "Bugünkü derdim" to listOf("Sıkıntı anında", "Hüzün ve keder", "Yâ Hayyu yâ Kayyûm", "Hz. Yûnus'un duası"), "Ümmet" to listOf("Bana yardım et"))
    fun dualar(l: List<String>): List<Icerik.Item> = l.mapNotNull { t -> Icerik.DUA.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.title == t } } }
    /** Hâlin zikri (Zikirler listesindeki adıyla) */
    val HAL_ZIKIR = mapOf("daralmis" to "Yâ Hayyu yâ Kayyûm, bi-rahmetike estağîs", "huzursuz" to "Lâ ilâhe illallâh", "yorgun" to "Lâ havle ve lâ kuvvete illâ billâh", "yalniz" to "Salavat", "uzgun" to "Lâ ilâhe illâ ente sübhâneke innî küntü mine'z-zâlimîn",
        "kaygili" to "Hasbünallâhu ve ni'me'l-vekîl", "pisman" to "Rabbi'ğfir lî ve tüb aleyye inneke ente't-tevvâbü'r-rahîm", "daginik" to "Estağfirullah", "ofkeli" to "Estağfirullah", "kararsiz" to "Yâ mukallibe'l-kulûb, sebbit kalbî alâ dînik", "sukur" to "Sübhânallâhi velhamdülillâhi ve lâ ilâhe illallâhu vallâhu ekber", "huzurlu" to "Elhamdülillâh", "sevincli" to "Elhamdülillâh", "umutlu" to "Lâ havle ve lâ kuvvete illâ billâh")

    val HAL = listOf(
        Hal("daralmis", "Daralmış", listOf(
            Ayet(94, 1, "اَلَمْ نَشْرَحْ لَكَ صَدْرَكَۙ وَوَضَعْنَا عَنْكَ وِزْرَكَۙ اَلَّذٖٓي اَنْقَضَ ظَهْرَكَۙ وَرَفَعْنَا لَكَ ذِكْرَكَ", "Biz senin göğsünü açıp genişletmedik mi? Belini büken yükünü üzerinden almadık mı? Senin şanını yüceltmedik mi?", "İnşirah 1-4", 4, "Mekke'nin en ağır yıllarında, Peygamberimiz'i ﷺ teselli için indi."),
            Ayet(93, 1, "وَالضُّحٰىۙ وَالَّيْلِ اِذَا سَجٰىۙ مَا وَدَّعَكَ رَبُّكَ وَمَا قَلٰى", "Andolsun kuşluk vaktine ve sükûna erdiğinde geceye: Rabbin seni bırakmadı, sana darılmadı da.", "Duhâ 1-3", 3, "Vahiy bir süre kesilmiş, müşrikler \"Rabbin seni terk etti\" demişti. (Buhârî, Tefsîr 93; Müslim, Cihâd 114)"),
            Ayet(15, 97, "وَلَقَدْ نَعْلَمُ اَنَّكَ يَضٖيقُ صَدْرُكَ بِمَا يَقُولُونَۙ فَسَبِّحْ بِحَمْدِ رَبِّكَ وَكُنْ مِنَ السَّاجِدٖينَ", "Andolsun, söyledikleri yüzünden göğsünün daraldığını biliyoruz. Sen Rabbini hamd ile tesbih et ve secde edenlerden ol.", "Hicr 97-98", 98, "Alaya alınan Peygamberimiz'e ﷺ verilen çare: zikir ve secde."),
            Ayet(74, 1, "يَٓا اَيُّهَا الْمُدَّثِّرُۙ قُمْ فَاَنْذِرْۙ وَرَبَّكَ فَكَبِّرْ", "Ey örtüsüne bürünen! Kalk ve uyar. Rabbini yücelt.", "Müddessir 1-3", 3, "İlk vahyin sarsıntısıyla evine dönüp \"Beni örtün\" dediğinde. (Buhârî, Bed'ü'l-vahy 3; Müslim, Îmân 255)"),
            Ayet(73, 1, "يَٓا اَيُّهَا الْمُزَّمِّلُۙ قُمِ الَّيْلَ اِلَّا قَلٖيلًا", "Ey örtünüp bürünen! Birazı hariç, geceleyin kalk namaz kıl.", "Müzzemmil 1-2", 2, "Ağır bir yük gelirken ilk hazırlık gece namazıydı."),
            Ayet(52, 48, "وَاصْبِرْ لِحُكْمِ رَبِّكَ فَاِنَّكَ بِاَعْيُنِنَا", "Rabbinin hükmüne sabret; şüphesiz sen gözümüzün önündesin.", "Tûr 48"),
            Ayet(2, 214, "مَتٰى نَصْرُ اللّٰهِۜ اَلَٓا اِنَّ نَصْرَ اللّٰهِ قَرٖيبٌ", "\"Allah'ın yardımı ne zaman?\" dediler. Bilin ki Allah'ın yardımı şüphesiz yakındır.", "Bakara 214", 0, "Önceki müminler de sarsılmış, peygamberleriyle birlikte bunu sormuşlardı."),
            Ayet(3, 139, "وَلَا تَهِنُوا وَلَا تَحْزَنُوا وَاَنْتُمُ الْاَعْلَوْنَ اِنْ كُنْتُمْ مُؤْمِنٖينَ", "Gevşemeyin, üzülmeyin. İnanmışsanız, üstün olan sizsiniz.", "Âl-i İmrân 139", 0, "Uhud'da yetmiş şehit verildikten sonra indi.")),
            listOf("Peygamberimiz ﷺ sıkıntılı bir işle karşılaşınca namaz kılardı." to "Ebû Dâvûd, Tatavvu 22 (1319)", "Bil ki zafer sabırla, ferahlık sıkıntıyla, kolaylık da zorlukla beraberdir." to "Ahmed b. Hanbel, Müsned, I, 307", "Kim bir müminin dünya sıkıntılarından birini giderirse, Allah da onun ahiret sıkıntılarından birini giderir. Kul kardeşine yardım ettikçe Allah da ona yardım eder." to "Müslim, Zikir 38 (2699)"),
            listOf(Yap("İki rekât kıl, secdesinde uzun kal", "", "Kulun Rabbine en yakın olduğu an secde hâlidir; secdede duayı çoğaltın.", "Müslim, Salât 215 (482)"), Yap("Gece kalk, iki rekât kıl", "gece"), Yap("Rabbini an: beş dakika otur", "otur"), Yap("Derdini O'na aç", "dua"))),
        Hal("huzursuz", "Huzursuz", listOf(
            Ayet(13, 28, "اَلَا بِذِكْرِ اللّٰهِ تَطْمَئِنُّ الْقُلُوبُ", "Bilin ki kalpler ancak Allah'ı anmakla huzur bulur.", "Ra'd 28"),
            Ayet(48, 4, "هُوَ الَّذٖٓي اَنْزَلَ السَّكٖينَةَ فٖي قُلُوبِ الْمُؤْمِنٖينَ لِيَزْدَادُٓوا اٖيمَانًا مَعَ اٖيمَانِهِمْ", "İmanlarına iman katsınlar diye müminlerin kalplerine huzur ve güven indiren O'dur.", "Fetih 4"),
            Ayet(94, 6, "اِنَّ مَعَ الْعُسْرِ يُسْرًا", "Şüphesiz ki zorlukla beraber bir kolaylık vardır.", "İnşirah 6"),
            Ayet(41, 30, "اِنَّ الَّذٖينَ قَالُوا رَبُّنَا اللّٰهُ ثُمَّ اسْتَقَامُوا تَتَنَزَّلُ عَلَيْهِمُ الْمَلٰٓئِكَةُ اَلَّا تَخَافُوا وَلَا تَحْزَنُوا وَاَبْشِرُوا بِالْجَنَّةِ الَّتٖي كُنْتُمْ تُوعَدُونَ", "\"Rabbimiz Allah'tır\" deyip sonra dosdoğru yolda yürüyenlere melekler iner: Korkmayın, üzülmeyin, size söz verilen cennetle sevinin!", "Fussilet 30"),
            Ayet(48, 18, "فَعَلِمَ مَا فٖي قُلُوبِهِمْ فَاَنْزَلَ السَّكٖينَةَ عَلَيْهِمْ", "Kalplerinde olanı bildi, onlara huzur ve güven indirdi.", "Fetih 18", 0, "Hudeybiye'de, ağacın altında Peygamberimize söz verenler hakkında."),
            Ayet(10, 62, "اَلَٓا اِنَّ اَوْلِيَٓاءَ اللّٰهِ لَا خَوْفٌ عَلَيْهِمْ وَلَا هُمْ يَحْزَنُونَ", "Bilin ki Allah'ın dostlarına korku yoktur; onlar üzülmeyecekler de.", "Yûnus 62")),
            listOf("Peygamberimiz ﷺ sıkıntılı bir işle karşılaşınca namaz kılardı." to "Ebû Dâvûd, Tatavvu 22 (1319)", "Rabbini anan ile anmayanın durumu, diri ile ölünün durumu gibidir." to "Buhârî, Daavât 66 (6407)", "Allah'ın evlerinden birinde toplanıp Allah'ın kitabını okuyan ve aralarında müzakere edenlerin üzerine huzur iner, onları rahmet kaplar." to "Müslim, Zikir 38 (2699)"),
            listOf(Yap("Abdest al, iki rekât namaz kıl", "", "Peygamberimiz ﷺ sıkıntılı bir işle karşılaşınca namaz kılardı.", "Ebû Dâvûd, Tatavvu 22 (1319)"), Yap("Kur'an'ı aç, bir sayfa oku", "kuran"), Yap("Beş dakika otur, yalnız O'nu an", "otur"), Yap("İçini Rabbine yaz", "yaz"))),
        Hal("yorgun", "Yorgun", listOf(
            Ayet(2, 286, "لَا يُكَلِّفُ اللّٰهُ نَفْسًا اِلَّا وُسْعَهَا", "Allah kimseye gücünün yettiğinden fazlasını yüklemez.", "Bakara 286"),
            Ayet(94, 5, "فَاِنَّ مَعَ الْعُسْرِ يُسْرًا", "Elbette zorlukla beraber bir kolaylık vardır.", "İnşirah 5"),
            Ayet(65, 7, "سَيَجْعَلُ اللّٰهُ بَعْدَ عُسْرٍ يُسْرًا", "Allah bir güçlükten sonra bir kolaylık yaratacaktır.", "Talâk 7"),
            Ayet(4, 28, "يُرٖيدُ اللّٰهُ اَنْ يُخَفِّفَ عَنْكُمْۚ وَخُلِقَ الْاِنْسَانُ ضَعٖيفًا", "Allah yükünüzü hafifletmek ister; çünkü insan zayıf yaratılmıştır.", "Nisâ 28"),
            Ayet(78, 9, "وَجَعَلْنَا نَوْمَكُمْ سُبَاتًا", "Uykunuzu bir dinlenme kıldık.", "Nebe 9"),
            Ayet(2, 153, "يَٓا اَيُّهَا الَّذٖينَ اٰمَنُوا اسْتَعٖينُوا بِالصَّبْرِ وَالصَّلٰوةِۜ اِنَّ اللّٰهَ مَعَ الصَّابِرٖينَ", "Ey iman edenler! Sabır ve namazla yardım isteyin. Şüphesiz Allah sabredenlerle beraberdir.", "Bakara 153")),
            listOf("Din kolaylıktır." to "Buhârî, Îmân 29 (39)", "Amellerin Allah'a en sevimlisi, az da olsa devamlı olanıdır." to "Buhârî, Rikâk 18; Müslim, Müsâfirîn 216", "Kalk ey Bilâl, bizi namazla rahatlat." to "Ebû Dâvûd, Edeb 78 (4985)", "Bedeninin senin üzerinde hakkı vardır, gözünün senin üzerinde hakkı vardır." to "Buhârî, Savm 55 (1975)"),
            listOf(Yap("Bugün bir işi eksilt; yarına kalması günah değil", "niyet", "Allah kimseye gücünün yettiğinden fazlasını yüklemez.", "Bakara 286"), Yap("Yatarken 33 sübhânallah, 33 elhamdülillah, 34 Allahu ekber", "niyet", "Bu, sizin için bir hizmetçiden daha hayırlıdır.", "Buhârî, Nafakât 7; Müslim, Zikir 80"), Yap("Gözünü kapat, dinle", "dinle"), Yap("Erken yat; sabah namazı seni dinlendirsin", "niyet", "Uykunuzu bir dinlenme kıldık.", "Nebe 9"))),
        Hal("yalniz", "Yalnız", listOf(
            Ayet(2, 186, "وَاِذَا سَاَلَكَ عِبَادٖي عَنّٖي فَاِنّٖي قَرٖيبٌ", "Kullarım sana beni sorarsa, şüphesiz ben çok yakınım.", "Bakara 186"),
            Ayet(50, 16, "وَنَحْنُ اَقْرَبُ اِلَيْهِ مِنْ حَبْلِ الْوَرٖيدِ", "Biz ona şah damarından daha yakınız.", "Kâf 16"),
            Ayet(57, 4, "وَهُوَ مَعَكُمْ اَيْنَ مَا كُنْتُمْ", "Nerede olursanız olun, O sizinle beraberdir.", "Hadîd 4"),
            Ayet(26, 62, "كَلَّاۚ اِنَّ مَعِيَ رَبّٖي سَيَهْدٖينِ", "\"Asla! Rabbim şüphesiz benimledir, bana yol gösterecektir.\"", "Şuarâ 62", 0, "Önünde deniz, arkasında Firavun'un ordusu varken Hz. Mûsâ böyle dedi."),
            Ayet(20, 46, "لَا تَخَافَٓا اِنَّنٖي مَعَكُمَٓا اَسْمَعُ وَاَرٰى", "\"Korkmayın, çünkü ben sizinle beraberim; işitir ve görürüm.\"", "Tâhâ 46", 0, "Firavun'a giderken Hz. Mûsâ ile Hz. Hârûn'a."),
            Ayet(2, 152, "فَاذْكُرُونٖٓي اَذْكُرْكُمْ", "Öyleyse beni anın ki ben de sizi anayım.", "Bakara 152")),
            listOf("Allah buyurur: Kulum beni andığında ben onunla beraberim." to "Buhârî, Tevhîd 15 (7405); Müslim, Zikir 2 (2675)", "Kişi sevdiğiyle beraberdir." to "Buhârî, Edeb 96 (6168); Müslim, Birr 165", "Bir adam, yalnız Allah için sevdiği kardeşini ziyarete gitti. Yolda bir melek ona dedi ki: Sen onu Allah için sevdiğin gibi, Allah da seni seviyor." to "Müslim, Birr 38 (2567), özetle"),
            listOf(Yap("O'nunla konuş; kelimelerin düzgün olması gerekmez", "dua"), Yap("Bir dostunu ara, sesini duy", "ara"), Yap("Bugün bir vakti camide, cemaatle kıl", "niyet", "Rükû edenlerle birlikte siz de rükû edin.", "Bakara 43"), Yap("Rabbine yaz", "yaz"))),
        Hal("uzgun", "Üzgün", listOf(
            Ayet(93, 3, "مَا وَدَّعَكَ رَبُّكَ وَمَا قَلٰى", "Rabbin seni bırakmadı, sana darılmadı da.", "Duhâ 3"),
            Ayet(93, 5, "وَلَسَوْفَ يُعْطٖيكَ رَبُّكَ فَتَرْضٰى", "Şüphesiz Rabbin sana verecek, sen de razı olacaksın.", "Duhâ 5"),
            Ayet(9, 40, "لَا تَحْزَنْ اِنَّ اللّٰهَ مَعَنَا", "Üzülme, şüphesiz Allah bizimle beraberdir.", "Tevbe 40"),
            Ayet(12, 86, "اِنَّمَٓا اَشْكُوا بَثّٖي وَحُزْنٖٓي اِلَى اللّٰهِ", "\"Ben tasamı ve üzüntümü yalnız Allah'a açarım.\"", "Yûsuf 86", 0, "Yıllarca oğlu Yûsuf'un hasretini çeken Hz. Ya'kûb'un sözü."),
            Ayet(21, 88, "فَاسْتَجَبْنَا لَهُۙ وَنَجَّيْنَاهُ مِنَ الْغَمِّۜ وَكَذٰلِكَ نُنْجِي الْمُؤْمِنٖينَ", "Duasını kabul ettik ve onu kederden kurtardık. İşte müminleri böyle kurtarırız.", "Enbiyâ 88", 0, "Hz. Yûnus'un balığın karnındaki duası hakkında."),
            Ayet(2, 156, "اَلَّذٖينَ اِذَٓا اَصَابَتْهُمْ مُصٖيبَةٌۙ قَالُٓوا اِنَّا لِلّٰهِ وَاِنَّٓا اِلَيْهِ رَاجِعُونَ", "Onlar, başlarına bir musibet geldiğinde \"Biz Allah'a aidiz ve O'na döneceğiz\" derler.", "Bakara 156")),
            listOf("Müminin işine şaşılır: her hâli hayırdır. Sevinirse şükreder, darlığa düşerse sabreder; ikisi de onun için hayırdır." to "Müslim, Zühd 64 (2999)", "Müslümana dokunan yorgunluk, hastalık, keder, hatta ayağına batan diken bile günahlarına kefaret olur." to "Buhârî, Merdâ 1 (5641); Müslim, Birr 52", "Göz yaşarır, kalp hüzünlenir; biz ancak Rabbimizin razı olacağı sözü söyleriz." to "Buhârî, Cenâiz 43 (1303), oğlu İbrâhim'in vefatında"),
            listOf(Yap("Ağlamak ayıp değil; ağla", "", "Göz yaşarır, kalp hüzünlenir; biz ancak Rabbimizin razı olacağı sözü söyleriz.", "Buhârî, Cenâiz 43 (1303)"), Yap("Derdini Rabbine aç", "dua"), Yap("Güvendiğin birine anlat", "ara"), Yap("Beş dakika otur", "otur"))),
        Hal("kaygili", "Kaygılı", listOf(
            Ayet(65, 3, "وَمَنْ يَتَوَكَّلْ عَلَى اللّٰهِ فَهُوَ حَسْبُهُ", "Kim Allah'a dayanıp güvenirse, O ona yeter.", "Talâk 3"),
            Ayet(9, 51, "لَنْ يُصٖيبَنَٓا اِلَّا مَا كَتَبَ اللّٰهُ لَنَاۚ هُوَ مَوْلٰينَا", "Allah'ın bizim için yazdığından başkası bize asla erişmez. O bizim mevlâmızdır.", "Tevbe 51"),
            Ayet(3, 173, "حَسْبُنَا اللّٰهُ وَنِعْمَ الْوَكٖيلُ", "Allah bize yeter; O ne güzel vekildir.", "Âl-i İmrân 173"),
            Ayet(39, 36, "اَلَيْسَ اللّٰهُ بِكَافٍ عَبْدَهُ", "Allah kuluna yetmez mi?", "Zümer 36"),
            Ayet(33, 3, "وَتَوَكَّلْ عَلَى اللّٰهِۜ وَكَفٰى بِاللّٰهِ وَكٖيلًا", "Allah'a güven. Vekil olarak Allah yeter.", "Ahzâb 3"),
            Ayet(65, 2, "وَمَنْ يَتَّقِ اللّٰهَ يَجْعَلْ لَهُ مَخْرَجًا", "Kim Allah'a karşı gelmekten sakınırsa, Allah ona bir çıkış yolu açar.", "Talâk 2")),
            listOf("Allah'ım! Kederden ve üzüntüden, âcizlikten ve tembellikten sana sığınırım." to "Buhârî, Daavât 36 (6369)", "Allah'a gereği gibi güvenseydiniz, sabah aç çıkıp akşam tok dönen kuşlar gibi rızıklandırılırdınız." to "Tirmizî, Zühd 33 (2344)", "Bütün insanlar sana zarar vermek için bir araya gelse, ancak Allah'ın yazdığı kadarını yapabilirler." to "Tirmizî, Kıyâmet 59 (2516)"),
            listOf(Yap("\"Hasbünallâhu ve ni'mel vekîl\" de; anlamını düşünerek", "", "Allah bize yeter; O ne güzel vekildir.", "Âl-i İmrân 173"), Yap("Elinden geleni yaz, gerisini O'na bırak", "yaz"), Yap("Kur'an'ı aç, bir sayfa oku", "kuran"), Yap("İki rekât namaz, sonra dua", "dua"))),
        Hal("pisman", "Pişman", listOf(
            Ayet(39, 53, "لَا تَقْنَطُوا مِنْ رَحْمَةِ اللّٰهِ", "Allah'ın rahmetinden ümit kesmeyin.", "Zümer 53"),
            Ayet(4, 110, "وَمَنْ يَعْمَلْ سُٓوءًا اَوْ يَظْلِمْ نَفْسَهُ ثُمَّ يَسْتَغْفِرِ اللّٰهَ يَجِدِ اللّٰهَ غَفُورًا رَحٖيمًا", "Kim bir kötülük yapar ya da kendine yazık eder, sonra Allah'tan bağışlanma dilerse, Allah'ı çok bağışlayan ve merhamet eden bulur.", "Nisâ 110"),
            Ayet(25, 70, "فَاُو۬لٰٓئِكَ يُبَدِّلُ اللّٰهُ سَيِّـَٔاتِهِمْ حَسَنَاتٍ", "Allah onların kötülüklerini iyiliğe çevirir.", "Furkân 70"),
            Ayet(3, 135, "وَالَّذٖينَ اِذَا فَعَلُوا فَاحِشَةً اَوْ ظَلَمُٓوا اَنْفُسَهُمْ ذَكَرُوا اللّٰهَ فَاسْتَغْفَرُوا لِذُنُوبِهِمْ", "Onlar bir kötülük yaptıklarında ya da kendilerine zulmettiklerinde Allah'ı hatırlar, hemen günahlarının bağışlanmasını dilerler.", "Âl-i İmrân 135"),
            Ayet(42, 25, "وَهُوَ الَّذٖي يَقْبَلُ التَّوْبَةَ عَنْ عِبَادِهٖ وَيَعْفُوا عَنِ السَّيِّـَٔاتِ وَيَعْلَمُ مَا تَفْعَلُونَ", "Kullarının tövbesini kabul eden, kötülükleri bağışlayan ve yaptıklarınızı bilen O'dur.", "Şûrâ 25"),
            Ayet(15, 49, "نَبِّئْ عِبَادٖٓي اَنّٖٓي اَنَا۬ الْغَفُورُ الرَّحٖيمُ", "Kullarıma haber ver: Ben çok bağışlayanım, çok merhamet edenim.", "Hicr 49"),
            Ayet(11, 114, "اِنَّ الْحَسَنَاتِ يُذْهِبْنَ السَّيِّـَٔاتِ", "Şüphesiz iyilikler kötülükleri giderir.", "Hûd 114")),
            listOf("Âdemoğlunun her biri hata eder; hata edenlerin en hayırlısı tövbe edenlerdir." to "Tirmizî, Kıyâmet 49 (2499)", "Allah buyurur: Ey Âdemoğlu! Bana dua edip benden umduğun sürece, sende ne olursa olsun seni bağışlarım, aldırmam." to "Tirmizî, Daavât 98 (3540)", "Allah, kulunun tövbesine, çölde kaybettiği devesini ansızın bulan kimseden daha çok sevinir." to "Buhârî, Daavât 4 (6309); Müslim, Tevbe 7"),
            listOf(Yap("Bırak, pişman ol, bir daha dönmemeye niyet et", "niyet", "Allah'ın rahmetinden ümit kesmeyin.", "Zümer 53"), Yap("Abdest al, iki rekât tövbe namazı kıl", "", "Kim bir günah işler, sonra güzelce abdest alıp iki rekât namaz kılar ve Allah'tan bağışlanma dilerse, Allah onu bağışlar.", "Ebû Dâvûd, Vitr 26 (1521); Tirmizî, Salât 181 (406)"), Yap("Bağışlanma dile", "otur"), Yap("Kul hakkı varsa bugün helallik iste", "ara"))),
        Hal("daginik", "Dağınık", listOf(
            Ayet(59, 18, "وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ", "Herkes, yarına ne hazırladığına baksın.", "Haşr 18"),
            Ayet(63, 9, "لَا تُلْهِكُمْ اَمْوَالُكُمْ وَلَٓا اَوْلَادُكُمْ عَنْ ذِكْرِ اللّٰهِ", "Mallarınız ve çocuklarınız sizi Allah'ı anmaktan alıkoymasın.", "Münâfikûn 9"),
            Ayet(94, 7, "فَاِذَا فَرَغْتَ فَانْصَبْۙ وَاِلٰى رَبِّكَ فَارْغَبْ", "Bir işi bitirince diğerine koyul ve yalnız Rabbine yönel.", "İnşirah 7-8", 8),
            Ayet(73, 8, "وَاذْكُرِ اسْمَ رَبِّكَ وَتَبَتَّلْ اِلَيْهِ تَبْتٖيلًا", "Rabbinin adını an ve bütün varlığınla O'na yönel.", "Müzzemmil 8"),
            Ayet(23, 3, "وَالَّذٖينَ هُمْ عَنِ اللَّغْوِ مُعْرِضُونَ", "Onlar boş ve yararsız şeylerden yüz çevirirler.", "Mü'minûn 3", 0, "Kurtuluşa eren müminler anlatılırken, namazdaki huşûdan hemen sonra sayılır.")),
            listOf("İki nimet vardır ki insanların çoğu onda aldanır: sağlık ve boş vakit." to "Buhârî, Rikâk 1 (6412)", "Kimin derdi ahiret olursa Allah onun gönlünü zengin eder, dağınık işlerini toplar." to "Tirmizî, Kıyâmet 30 (2465)", "Kişinin kendisini ilgilendirmeyen şeyi bırakması, Müslümanlığının güzelliğindendir." to "Tirmizî, Zühd 11 (2317)"),
            listOf(Yap("Dur, bir şey düşün", "dusun"), Yap("Bugün için tek iş seç, gerisini yarına yaz", "hedef"), Yap("Telefonu başka odaya koy, yarım saat", "", "İki nimet vardır ki insanların çoğu onda aldanır: sağlık ve boş vakit.", "Buhârî, Rikâk 1 (6412)"), Yap("Bir sayfa Kur'an", "kuran"))),
        Hal("ofkeli", "Öfkeli", listOf(
            Ayet(3, 134, "وَالْكَاظِمٖينَ الْغَيْظَ وَالْعَافٖينَ عَنِ النَّاسِۜ وَاللّٰهُ يُحِبُّ الْمُحْسِنٖينَ", "Onlar öfkelerini yutar, insanları affederler. Allah iyilik edenleri sever.", "Âl-i İmrân 134"),
            Ayet(41, 34, "اِدْفَعْ بِالَّتٖي هِيَ اَحْسَنُ", "Kötülüğü en güzel şekilde sav.", "Fussilet 34"),
            Ayet(42, 37, "وَاِذَا مَا غَضِبُوا هُمْ يَغْفِرُونَ", "Onlar öfkelendikleri zaman da bağışlarlar.", "Şûrâ 37"),
            Ayet(42, 43, "وَلَمَنْ صَبَرَ وَغَفَرَ اِنَّ ذٰلِكَ لَمِنْ عَزْمِ الْاُمُورِ", "Kim sabreder ve bağışlarsa, şüphesiz bu, yapılmaya değer işlerdendir.", "Şûrâ 43"),
            Ayet(7, 200, "وَاِمَّا يَنْزَغَنَّكَ مِنَ الشَّيْطَانِ نَزْغٌ فَاسْتَعِذْ بِاللّٰهِۜ اِنَّهُ سَمٖيعٌ عَلٖيمٌ", "Şeytandan bir dürtü seni dürterse hemen Allah'a sığın. Çünkü O işitendir, bilendir.", "A'râf 200"),
            Ayet(25, 63, "وَعِبَادُ الرَّحْمٰنِ الَّذٖينَ يَمْشُونَ عَلَى الْاَرْضِ هَوْنًا وَاِذَا خَاطَبَهُمُ الْجَاهِلُونَ قَالُوا سَلَامًا", "Rahmân'ın kulları yeryüzünde tevazu ile yürürler; bilgisizler onlara laf attığında \"Selâm\" deyip geçerler.", "Furkân 63")),
            listOf("Biriniz öfkelendiğinde ayaktaysa otursun; geçmezse uzansın." to "Ebû Dâvûd, Edeb 4 (4782)", "Güçlü, güreşte yenen değil; öfkelendiğinde kendine sahip olandır." to "Buhârî, Edeb 76 (6114); Müslim, Birr 107", "Yumuşaklık girdiği her şeyi güzelleştirir, çıktığı her şeyi çirkinleştirir." to "Müslim, Birr 78 (2594)", "Affetmesi sebebiyle Allah, kulun ancak şerefini artırır." to "Müslim, Birr 69 (2588)"),
            listOf(Yap("Sus. Otur. Abdest al", "", "Biriniz öfkelendiğinde ayaktaysa otursun; geçmezse uzansın.", "Ebû Dâvûd, Edeb 4 (4782)"), Yap("Mesajı şimdi gönderme; yaz, yarın bak", "yaz"), Yap("Onun için bir hayır dua et", "dua"))),
        Hal("kararsiz", "Kararsız", listOf(
            Ayet(3, 159, "فَاِذَا عَزَمْتَ فَتَوَكَّلْ عَلَى اللّٰهِ", "Karar verdiğin zaman da artık Allah'a dayan.", "Âl-i İmrân 159"),
            Ayet(2, 216, "وَعَسٰٓى اَنْ تَكْرَهُوا شَيْـًٔا وَهُوَ خَيْرٌ لَكُمْ", "Hoşlanmadığınız bir şey sizin için hayırlı olabilir.", "Bakara 216"),
            Ayet(28, 24, "رَبِّ اِنّٖي لِمَٓا اَنْزَلْتَ اِلَيَّ مِنْ خَيْرٍ فَقٖيرٌ", "Rabbim! Şüphesiz bana indireceğin her hayra muhtacım.", "Kasas 24"),
            Ayet(18, 10, "رَبَّنَٓا اٰتِنَا مِنْ لَدُنْكَ رَحْمَةً وَهَيِّئْ لَنَا مِنْ اَمْرِنَا رَشَدًا", "\"Rabbimiz! Bize katından bir rahmet ver ve şu işimizde bize doğruyu göster.\"", "Kehf 10", 0, "Her şeyi geride bırakıp mağaraya sığınan gençlerin duası."),
            Ayet(11, 88, "وَمَا تَوْفٖيقٖٓي اِلَّا بِاللّٰهِۜ عَلَيْهِ تَوَكَّلْتُ وَاِلَيْهِ اُنٖيبُ", "\"Başarım ancak Allah'ın yardımıyladır. Yalnız O'na dayandım, yalnız O'na yönelirim.\"", "Hûd 88", 0, "Hz. Şuayb'ın kavmine sözü."),
            Ayet(42, 38, "وَاَمْرُهُمْ شُورٰى بَيْنَهُمْ", "Onların işleri, aralarında danışma iledir.", "Şûrâ 38")),
            listOf("Biriniz bir işe niyetlenince farz dışında iki rekât namaz kılsın, sonra istihare duasını okusun." to "Buhârî, Daavât 48 (6382)", "Sana fayda verenin peşinde ol, Allah'tan yardım dile, gevşeme. Başına bir şey gelirse \"Keşke şöyle yapsaydım\" deme; \"Allah'ın takdiri, O dilediğini yapar\" de." to "Müslim, Kader 34 (2664)", "Sana şüphe vereni bırak, şüphe vermeyene bak. Çünkü doğruluk gönül rahatlığı, yalan ise kuşkudur." to "Tirmizî, Kıyâmet 60 (2518)"),
            listOf(Yap("İstihare: iki rekât ve duası", "istihare"), Yap("Bilen birine danış", "ara"), Yap("İki yolu da yaz, yan yana gör", "yaz"))),
        Hal("sukur", "Şükür dolu", listOf(
            Ayet(14, 7, "لَئِنْ شَكَرْتُمْ لَاَزٖيدَنَّكُمْ", "Andolsun, şükrederseniz elbette size nimetimi artırırım.", "İbrahim 7"),
            Ayet(55, 13, "فَبِاَيِّ اٰلَٓاءِ رَبِّكُمَا تُكَذِّبَانِ", "Rabbinizin nimetlerinden hangisini yalanlayabilirsiniz?", "Rahmân 13"),
            Ayet(16, 18, "وَاِنْ تَعُدُّوا نِعْمَةَ اللّٰهِ لَا تُحْصُوهَا", "Allah'ın nimetlerini saymaya kalksanız, sayamazsınız.", "Nahl 18"),
            Ayet(93, 11, "وَاَمَّا بِنِعْمَةِ رَبِّكَ فَحَدِّثْ", "Rabbinin nimetini anlat.", "Duhâ 11"),
            Ayet(31, 12, "وَمَنْ يَشْكُرْ فَاِنَّمَا يَشْكُرُ لِنَفْسِهٖ", "Şükreden, ancak kendisi için şükretmiş olur.", "Lokmân 12"),
            Ayet(14, 34, "وَاٰتٰيكُمْ مِنْ كُلِّ مَا سَاَلْتُمُوهُ", "O, istediğiniz her şeyden size verdi.", "İbrahim 34")),
            listOf("İnsanlara teşekkür etmeyen, Allah'a da şükretmez." to "Ebû Dâvûd, Edeb 11 (4811); Tirmizî, Birr 35", "Allah, kulunun bir şey yiyip de O'na hamd etmesinden, bir şey içip de O'na hamd etmesinden razı olur." to "Müslim, Zikir 89 (2734)", "Biriniz malca ve yaratılışça kendinden üstün olana baktığında, kendinden aşağıda olana da baksın." to "Buhârî, Rikâk 30 (6490); Müslim, Zühd 8 (2963)", "Ayakları şişinceye kadar gece namazı kılar, sebebi sorulunca şöyle buyururdu: Şükreden bir kul olmayayım mı?" to "Buhârî, Teheccüd 6 (1130); Müslim, Münâfikîn 79"),
            listOf(Yap("İki rekât şükür namazı kıl", "", "Kulun Rabbine en yakın olduğu an secde hâlidir; secdede duayı çoğaltın.", "Müslim, Salât 215 (482)"), Yap("Bugünkü nimeti bir cümleyle yaz", "yaz"), Yap("Birine teşekkür et", "ara"), Yap("Küçük de olsa bir sadaka", "niyet", "Allah yolunda ne harcarsanız, O yerine başkasını verir.", "Sebe 39")), "Bugün neye şükrediyorsun?"),
        Hal("huzurlu", "Huzurlu", listOf(
            Ayet(89, 27, "يَٓا اَيَّتُهَا النَّفْسُ الْمُطْمَئِنَّةُۗ اِرْجِعٖٓي اِلٰى رَبِّكِ رَاضِيَةً مَرْضِيَّةً", "Ey huzura ermiş nefis! Sen O'ndan razı, O senden razı olarak Rabbine dön.", "Fecr 27-28", 28),
            Ayet(16, 97, "مَنْ عَمِلَ صَالِحًا مِنْ ذَكَرٍ اَوْ اُنْثٰى وَهُوَ مُؤْمِنٌ فَلَنُحْيِيَنَّهُ حَيٰوةً طَيِّبَةً", "Erkek ya da kadın, kim mümin olarak iyi bir iş yaparsa ona elbette güzel bir hayat yaşatırız.", "Nahl 97"),
            Ayet(106, 3, "فَلْيَعْبُدُوا رَبَّ هٰذَا الْبَيْتِۙ اَلَّذٖٓي اَطْعَمَهُمْ مِنْ جُوعٍ وَاٰمَنَهُمْ مِنْ خَوْفٍ", "Onları açlıktan doyuran ve korkudan emin kılan bu evin Rabbine kulluk etsinler.", "Kureyş 3-4", 4),
            Ayet(10, 62, "اَلَٓا اِنَّ اَوْلِيَٓاءَ اللّٰهِ لَا خَوْفٌ عَلَيْهِمْ وَلَا هُمْ يَحْزَنُونَ", "Bilin ki Allah'ın dostlarına korku yoktur; onlar üzülmeyecekler de.", "Yûnus 62"),
            Ayet(6, 82, "اَلَّذٖينَ اٰمَنُوا وَلَمْ يَلْبِسُٓوا اٖيمَانَهُمْ بِظُلْمٍ اُو۬لٰٓئِكَ لَهُمُ الْاَمْنُ وَهُمْ مُهْتَدُونَ", "İman edip imanlarına zulüm karıştırmayanlar: güven onlarındır, doğru yolda olanlar da onlardır.", "En'âm 82"),
            Ayet(13, 29, "اَلَّذٖينَ اٰمَنُوا وَعَمِلُوا الصَّالِحَاتِ طُوبٰى لَهُمْ وَحُسْنُ مَاٰبٍ", "İman edip iyi işler yapanlara ne mutlu! Varılacak güzel yurt da onlarındır.", "Ra'd 29")),
            listOf("Sizden kim canı güvende, bedeni sağlıklı, günlük yiyeceği de yanında sabaha çıkarsa, sanki bütün dünya ona verilmiş gibidir." to "Tirmizî, Zühd 34 (2346)", "Zenginlik mal çokluğu değildir; asıl zenginlik gönül zenginliğidir." to "Buhârî, Rikâk 15 (6446)", "Müslüman olan, kendisine yetecek kadar rızık verilen ve Allah'ın verdiğine kanaat eden kurtuluşa ermiştir." to "Müslim, Zekât 125 (1054)"),
            listOf(Yap("Bu huzuru bir cümleyle yaz", "yaz"), Yap("Bir sayfa Kur'an", "kuran"), Yap("Bugün birinin yükünü hafiflet", "niyet", "Kim bir müminin dünya sıkıntılarından birini giderirse, Allah da onun kıyamet sıkıntılarından birini giderir.", "Müslim, Zikir 38 (2699)")), "Bu huzur sana verildi. Kimi hatırlamak istersin?"),
        Hal("sevincli", "Sevinçli", listOf(
            Ayet(10, 58, "قُلْ بِفَضْلِ اللّٰهِ وَبِرَحْمَتِهٖ فَبِذٰلِكَ فَلْيَفْرَحُواۜ هُوَ خَيْرٌ مِمَّا يَجْمَعُونَ", "De ki: Allah'ın lütfuyla, rahmetiyle; işte yalnız bununla sevinsinler. O, biriktirdiklerinden daha hayırlıdır.", "Yûnus 58"),
            Ayet(27, 19, "رَبِّ اَوْزِعْنٖٓي اَنْ اَشْكُرَ نِعْمَتَكَ الَّتٖٓي اَنْعَمْتَ عَلَيَّ وَعَلٰى وَالِدَيَّ", "\"Rabbim! Bana ve ana babama verdiğin nimete şükretmeyi bana ilham et.\"", "Neml 19", 0, "Hz. Süleyman gülümsedi ve ilk iş bu duayı etti."),
            Ayet(27, 40, "هٰذَا مِنْ فَضْلِ رَبّٖي۠ لِيَبْلُوَنٖٓي ءَاَشْكُرُ اَمْ اَكْفُرُ", "\"Bu, Rabbimin lütfundandır; şükür mü edeceğim, nankörlük mü, beni denemek için.\"", "Neml 40", 0, "Hz. Süleyman, istediği şey bir anda önüne gelince böyle dedi."),
            Ayet(18, 39, "وَلَوْلَٓا اِذْ دَخَلْتَ جَنَّتَكَ قُلْتَ مَا شَٓاءَ اللّٰهُۙ لَا قُوَّةَ اِلَّا بِاللّٰهِ", "Bağına girdiğinde \"Mâşallah, kuvvet ancak Allah'ındır\" deseydin ya!", "Kehf 39"),
            Ayet(76, 11, "فَوَقٰيهُمُ اللّٰهُ شَرَّ ذٰلِكَ الْيَوْمِ وَلَقّٰيهُمْ نَضْرَةً وَسُرُورًا", "Allah onları o günün kötülüğünden korur, yüzlerine aydınlık, içlerine sevinç verir.", "İnsan 11")),
            listOf("Kardeşinin yüzüne gülümsemen sadakadır." to "Tirmizî, Birr 36 (1956)", "Peygamberimiz ﷺ sevindirici bir haber alınca, Allah'a şükretmek için secdeye kapanırdı." to "Ebû Dâvûd, Cihâd 162 (2774)", "Müminin işine şaşılır: her hâli hayırdır. Sevinirse şükreder, darlığa düşerse sabreder; ikisi de onun için hayırdır." to "Müslim, Zühd 64 (2999)"),
            listOf(Yap("Sevincini birine söyle", "ara"), Yap("Bu nimeti bir cümleyle yaz", "yaz"), Yap("İki rekât şükür namazı kıl", "", "Peygamberimiz ﷺ sevindirici bir haber alınca, Allah'a şükretmek için secdeye kapanırdı.", "Ebû Dâvûd, Cihâd 162 (2774)")), "Bu sevinci kiminle paylaşırsın?"),
        Hal("umutlu", "Umutlu", listOf(
            Ayet(12, 87, "وَلَا تَا۬يْـَٔسُوا مِنْ رَوْحِ اللّٰهِ", "\"Allah'ın rahmetinden ümidinizi kesmeyin.\"", "Yûsuf 87", 0, "Oğlunu yıllardır görmeyen Hz. Ya'kûb, öteki oğullarını onu aramaya böyle gönderdi."),
            Ayet(18, 46, "اَلْمَالُ وَالْبَنُونَ زٖينَةُ الْحَيٰوةِ الدُّنْيَاۚ وَالْبَاقِيَاتُ الصَّالِحَاتُ خَيْرٌ عِنْدَ رَبِّكَ ثَوَابًا وَخَيْرٌ اَمَلًا", "Mal ve evlat dünya hayatının süsüdür. Kalıcı olan iyi işler ise Rabbinin katında sevapça da umutça da daha hayırlıdır.", "Kehf 46"),
            Ayet(7, 56, "اِنَّ رَحْمَتَ اللّٰهِ قَرٖيبٌ مِنَ الْمُحْسِنٖينَ", "Şüphesiz Allah'ın rahmeti iyilik edenlere yakındır.", "A'râf 56"),
            Ayet(93, 4, "وَلَلْاٰخِرَةُ خَيْرٌ لَكَ مِنَ الْاُو۫لٰى", "Senin için sonrası, öncesinden elbette daha hayırlıdır.", "Duhâ 4"),
            Ayet(29, 69, "وَالَّذٖينَ جَاهَدُوا فٖينَا لَنَهْدِيَنَّهُمْ سُبُلَنَاۜ وَاِنَّ اللّٰهَ لَمَعَ الْمُحْسِنٖينَ", "Bizim uğrumuzda çaba gösterenleri elbette yollarımıza eriştiririz. Şüphesiz Allah iyilik edenlerle beraberdir.", "Ankebût 69"),
            Ayet(32, 17, "فَلَا تَعْلَمُ نَفْسٌ مَٓا اُخْفِيَ لَهُمْ مِنْ قُرَّةِ اَعْيُنٍۚ جَزَٓاءً بِمَا كَانُوا يَعْمَلُونَ", "Yaptıklarına karşılık onlar için göz aydınlığı olacak neler saklandığını hiç kimse bilemez.", "Secde 17")),
            listOf("Allah buyurur: Ben, kulumun benim hakkımdaki zannı üzereyim." to "Buhârî, Tevhîd 15 (7405); Müslim, Zikir 21 (2675)", "Allah buyurur: Rahmetim gazabımı geçmiştir." to "Buhârî, Tevhîd 22 (7422); Müslim, Tevbe 15 (2751)", "Allah buyurur: Ey Âdemoğlu! Bana dua edip benden umduğun sürece, sende ne olursa olsun seni bağışlarım, aldırmam." to "Tirmizî, Daavât 98 (3540)"),
            listOf(Yap("Umduğunu bugün bir adıma çevir", "hedef"), Yap("Umudunu Rabbine yaz", "yaz"), Yap("Bir duanı daha söyle", "dualar")), "Bu umudun ilk adımı ne olsun?"))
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
    private val KISA = mapOf("\"Hasbünallâhu ve ni'mel vekîl\" de; anlamını düşünerek" to "Hasbünallâh", "İki rekât kıl, secdesinde uzun kal" to "Secde et", "Gece kalk, iki rekât kıl" to "Gece namazı", "Rabbini an: beş dakika otur" to "Rabbini an", "Beş dakika otur, yalnız O'nu an" to "Rabbini an", "Beş dakika otur" to "Rabbini an", "Derdini O'na aç" to "Dua et", "Derdini Rabbine aç" to "Dua et", "O'nunla konuş; kelimelerin düzgün olması gerekmez" to "Dua et", "Bir duanı daha söyle" to "Dua et", "Abdest al, iki rekât namaz kıl" to "İki rekât kıl", "Kur'an'ı aç, bir sayfa oku" to "Kur'an oku", "Bir sayfa Kur'an" to "Kur'an oku", "İçini Rabbine yaz" to "Rabbine yaz", "Bugün bir işi eksilt; yarına kalması günah değil" to "Bir işi eksilt", "Yatarken 33 sübhânallah, 33 elhamdülillah, 34 Allahu ekber" to "Yatarken tesbih", "Gözünü kapat, dinle" to "Dinle", "Erken yat; sabah namazı seni dinlendirsin" to "Erken yat", "Bir dostunu ara, sesini duy" to "Dostunu ara", "Bugün bir vakti camide, cemaatle kıl" to "Camiye git", "Ağlamak ayıp değil; ağla" to "Ağla", "Güvendiğin birine anlat" to "Birine anlat", "Elinden geleni yaz, gerisini O'na bırak" to "Elinden geleni yaz", "İki rekât namaz, sonra dua" to "Kıl, sonra dua et", "Bırak, pişman ol, bir daha dönmemeye niyet et" to "Günahı bırak", "Abdest al, iki rekât tövbe namazı kıl" to "Tövbe namazı", "Kul hakkı varsa bugün helallik iste" to "Helallik iste", "Dur, bir şey düşün" to "Dur, düşün", "Bugün için tek iş seç, gerisini yarına yaz" to "Tek iş seç", "Telefonu başka odaya koy, yarım saat" to "Telefonu bırak", "Sus. Otur. Abdest al" to "Sus, otur", "Mesajı şimdi gönderme; yaz, yarın bak" to "Yaz, gönderme", "Onun için bir hayır dua et" to "Ona dua et", "İstihare: iki rekât ve duası" to "İstihare", "Bilen birine danış" to "Birine danış", "İki yolu da yaz, yan yana gör" to "İki yolu yaz", "İki rekât şükür namazı kıl" to "Şükür namazı", "Bugünkü nimeti bir cümleyle yaz" to "Nimeti yaz", "Bu nimeti bir cümleyle yaz" to "Nimeti yaz", "Birine teşekkür et" to "Teşekkür et", "Küçük de olsa bir sadaka" to "Sadaka ver", "Bu huzuru bir cümleyle yaz" to "Huzurunu yaz", "Bugün birinin yükünü hafiflet" to "Yardım et", "Sevincini birine söyle" to "Birine söyle", "Umduğunu bugün bir adıma çevir" to "Bir adım at", "Umudunu Rabbine yaz" to "Umudunu yaz", "Bu hâlin zikri" to "Zikir çek")
    /** Sıra her girişte karışır: önce daha görülmeyenler, sonra eskiden görülenler. [tur]: ayet, hadis, dua */
    fun karisik(hal: String, tur: String, n: Int): List<Int> { val g = gorulen(hal, tur).filter { it in 0 until n }; return (0 until n).filter { it !in g }.shuffled() + g }
    private fun gorulen(hal: String, tur: String) = Db.flagStr("hg_${tur}_$hal").split(',').mapNotNull { it.toIntOrNull() }
    fun goruldu(hal: String, tur: String, i: Int, n: Int) { val g = gorulen(hal, tur) - i + i; Db.setFlagStr("hg_${tur}_$hal", (if (g.size >= n) listOf(i) else g).joinToString(",")) }
    /** Çark ortadan açılır: yukarısı iyi hâller, aşağısı ağır hâller (vaktin en olası olanı en yakında) */
    private val IYI = listOf("umutlu", "sevincli", "sukur", "huzurlu")
    val ORTA = IYI.size - 1
    fun haller(v: Int): List<Hal> = (IYI + ONCE[v].filter { it !in IYI }).mapNotNull { hal(it) }.let { it + HAL.filter { h -> h !in it } }

    /** Tefekkür soruları (vakte göre değil, sırayla; her gün başka) */
    val DUSUN = listOf("Bugün hangi nimeti fark etmeden kullandın?", "Kimin gönlünü almadan uyuyorsun?", "Bu telefonu eline aldığında ne arıyordun?", "Yarın sorulsa, bugünden neyi gösterirdin?",
        "Seni yaratan, seni bugün nerede gördü?", "Bir yıl ömrün kalsa neyi bırakırdın?", "Sabah uyanman sana neden verildi?", "En son ne zaman yalnız Allah için bir şey yaptın?",
        "Kalbini en çok ne meşgul ediyor?", "Hangi duan kabul oldu da fark etmedin?", "Annen baban için bugün ne yaptın?", "Neyi kaybetmekten korkuyorsun? O sana kimin emaneti?",
        "Gökyüzüne en son ne zaman baktın?", "Kimse görmese de yapacağın iyilik ne?", "Hangi alışkanlığın seni Rabbinden uzaklaştırıyor?", "Bugün kimin yükünü hafiflettin?",
        "Namazda aklın en çok nereye gidiyor?", "Bir ağaç tesbih ediyorsa, sen bugün ne kadar andın?", "Dünyadan götürebileceğin ne biriktirdin?", "Seni üzen kişiyi affetsen ne hafifler?",
        "Şu nefesi kim veriyor?", "Bugün sana gülümseyen kimdi?", "Neyin peşinde koşuyorsun, sonunda ne var?", "Kabre girerken yanında ne olsun isterdin?")

    /** Düşün: konular. Her birinin başında bir ayet ya da hadis durur, sorular tek tek gelir. Cevap beklenmez, puan yoktur */
    class Tefekkur(val k: String, val ad: String, val soru: List<String>, val ayet: Ayet?, val hadis: Pair<String, String>? = null)
    val TEFEKKUR = listOf(
        Tefekkur("nimet", "Elimdeki nimetler", listOf("Bugün hangi nimeti hiç fark etmeden kullandın?", "Gözlerin bir gün açılmasa, en çok kimi görmeyi özlerdin?", "Musluğu açtın, su aktı. Bunu bulamayan biri şu an ne yapıyor?", "Bugün ağrımayan yerlerini say. Kaç tane?", "On yıl önce dua ettiğin hangi şey bugün elinde?", "Yarın yalnız bugün şükrettiklerin kalsa, elinde ne olurdu?", "Bu nimeti veren, senden ne istiyor?"), Ayet(102, 8, "ثُمَّ لَتُسْـَٔلُنَّ يَوْمَئِذٍ عَنِ النَّعٖيمِ", "Sonra o gün, nimetlerden elbette hesaba çekileceksiniz.", "Tekâsür 8")),
        Tefekkur("ummet", "Ümmetim", listOf("Bir beden gibiyiz. Şu an o bedenin neresi ağrıyor?", "Bu gece aç yatan bir kardeşinin adını bilmiyorsun. O senin hakkında ne düşünürdü?", "Senin mahallende kimin kapısı uzun zamandır çalınmadı?", "Ümmet için yalnız senin yapabileceğin küçük iş ne?", "Son duanda \"biz\" dedin mi, yoksa hep \"ben\" mi?", "Bir Müslümanla kırgınsan, bu kırgınlık kime yarıyor?", "Çocuklarımıza nasıl bir ümmet bırakıyoruz?"), null, "Müminler, birbirini sevmede ve birbirine acımada bir beden gibidir." to "Buhârî, Edeb 27 (6011); Müslim, Birr 66 (2586)"),
        Tefekkur("mazlum", "Mazlumlar", listOf("Şu an evi olmayan bir çocuk, senin odana baksa ne görürdü?", "Onların yerinde sen olsaydın, dünyadan ne beklerdin?", "Haberi görüp geçtiğin gün, içinde ne kaldı?", "Dua, para, söz, bilgi: bugün hangisini verebilirsin?", "Senin yüzünden kimse haksızlığa uğradı mı? Hakkını nasıl verirsin?", "Bir haksızlık gördüğünde en son ne zaman konuştun?", "Allah sana \"O ağlarken sen neredeydin?\" dese?"), null, "Mazlumun bedduasından sakın. Çünkü onun duası ile Allah arasında perde yoktur." to "Buhârî, Mezâlim 9 (2448)"),
        Tefekkur("sahabe", "Sahabe", listOf("Ebû Bekir malının hepsini getirdi. \"Ailene ne bıraktın?\" sorusuna \"Allah'ı ve Resûlünü\" dedi. Sen neyin yarısını verebilirsin?\n(Ebû Dâvûd 1678; Tirmizî 3675)", "Mus'ab Uhud'da şehit olunca kefeni yetmedi: başını örtseler ayakları açıkta kalıyordu. Senin dolabında ne var?\n(Buhârî 1276)", "Bir ev, çocuklarını aç uyutup yemeğini misafire verdi, kandili de söndürdü ki misafir anlamasın. Sen en son kimi kendinden önde tuttun?\n(Buhârî 3798)", "Kâ'b yalan söyleyip kurtulabilirdi; doğruyu söyledi ve günlerce bekledi. Doğru söylemek sana en son neye mal oldu?\n(Buhârî 4418)", "Bilâl işkence altında \"Ehad, Ehad\" diyordu. Seni O'nu anmaktan ne alıkoyuyor?\n(İbn Mâce 150)", "Onlar bir ayet inince hayatlarını değiştirdi. Senin hayatını en son hangi ayet değiştirdi?", "Mahşerde hangisinin yanında durmak isterdin? Bugün ona benzeyen ne yaptın?"), Ayet(9, 100, "رَضِيَ اللّٰهُ عَنْهُمْ وَرَضُوا عَنْهُ", "Allah onlardan razı olmuştur, onlar da Allah'tan razı olmuşlardır.", "Tevbe 100")),
        Tefekkur("peygamber", "Peygamberimiz ﷺ evime gelse", listOf("Kapı çaldı, O geldi. İlk ne hissederdin?", "Evinde hemen kaldırmak isteyeceğin bir şey olur muydu?", "Ona evinin en çok neresini göstermek isterdin?", "Sofranda ne konuşulurdu?", "Çocukların onu tanır mıydı? Onlara onu en son ne zaman anlattın?", "Telefonunu alıp baksa, hangi sayfa açık olsun isterdin?", "Giderken sana bir şey tavsiye etse, sence ne derdi?", "O gelmedi ama sünneti geldi. Evinde hangi sünnet yaşıyor?"), Ayet(9, 128, "عَزٖيزٌۘ عَلَيْهِ مَا عَنِتُّمْ حَرٖيصٌ عَلَيْكُمْ بِالْمُؤْمِنٖينَ رَؤُ۫فٌ رَحٖيمٌ", "Sıkıntıya uğramanız ona çok ağır gelir; size çok düşkündür, müminlere şefkatli ve merhametlidir.", "Tevbe 128")),
        Tefekkur("huzur", "Allah'ın huzurunda", listOf("Arada kimse yok. İlk cümlen ne olur?", "\"Ömrünü nerede tükettin?\" diye sorulunca hangi yılını anlatırdın?", "\"Gençliğini?\" \"Malını?\" \"Bildiğini?\" Hangisi seni en çok düşündürüyor?", "O gün \"keşke\" diyeceğin şeyi bugün yapabilir misin?", "Yanında götürmek istediğin tek amel hangisi?", "Kimin sana hakkını helal etmesi gerekiyor?", "O seni bağışlasa, ilk ne yapardın? Bugün iste."), null, "Rabbiniz, arada tercüman olmadan her birinizle konuşacaktır." to "Buhârî, Rikâk 49 (6539); Tevhîd 36 (7512)"),
        Tefekkur("telefon", "Bu telefon niye elimde?", listOf("Az önce telefonu eline aldığında ne arıyordun? Buldun mu?", "Bugün ekrana bakarken kimin sözünü yarım bıraktın?", "Son bir saatte gördüklerinden hangisini yarın hatırlayacaksın?", "Bu telefon seni bugün kime yaklaştırdı, kimden uzaklaştırdı?", "Onu bıraktığın ilk dakikada içine ne geliyor? Ondan mı kaçıyorsun?", "Elindeki bu alet lehine mi şahitlik eder, aleyhine mi?", "Şimdi bıraksan, yanındaki kim sevinir?"), Ayet(17, 36, "اِنَّ السَّمْعَ وَالْبَصَرَ وَالْفُؤَادَ كُلُّ اُو۬لٰٓئِكَ كَانَ عَنْهُ مَسْؤُ۫لًا", "Şüphesiz kulak, göz ve kalp, bunların hepsi ondan sorumludur.", "İsrâ 36")),
        Tefekkur("aile", "Ailem", listOf("Annenin sesini en son ne zaman, acele etmeden dinledin?", "Evdekiler seni bir kelimeyle anlatsa, hangi kelime olurdu?", "Çocuğun büyüyünce senden neyi hatırlasın istersin?", "Dışarıya gösterdiğin sabrı eve de getirebiliyor musun?", "Söylemeyi ertelediğin güzel söz ne? Kime?", "Vefat etmiş büyüklerin için bugün ne gönderdin?", "Evinde Allah'ın adı en çok ne zaman anılıyor?"), Ayet(17, 24, "رَبِّ ارْحَمْهُمَا كَمَا رَبَّيَانٖي صَغٖيرًا", "Rabbim! Küçükken beni yetiştirdikleri gibi sen de onlara merhamet et.", "İsrâ 24")),
        Tefekkur("kalp", "Kalbim", listOf("Kalbini şu an en çok ne meşgul ediyor?", "Kimin iyiliğine sevinemiyorsun? Neden?", "Kimse görmese de yapar mıydın, dediğin son iyilik hangisi?", "Affetsen kalbinden ne kalkar?", "Namazda aklın en çok nereye gidiyor? Orada ne var?", "Neyi kaybetmekten korkuyorsun? O sana kimin emaneti?", "En son ne zaman Allah için ağladın ya da sevindin?"), Ayet(26, 88, "يَوْمَ لَا يَنْفَعُ مَالٌ وَلَا بَنُونَۙ اِلَّا مَنْ اَتَى اللّٰهَ بِقَلْبٍ سَلٖيمٍ", "O gün ne mal fayda verir ne evlat;\nancak Allah'a temiz bir kalple gelenler başka.", "Şuarâ 88-89", 89)),
        Tefekkur("vakit", "Vaktim", listOf("Bugünün en değerli yarım saati hangisiydi?", "Ne için \"vaktim yok\" diyorsun, ne için hep buluyorsun?", "Bu haftayı bir daha yaşayacak olsan neyi çıkarırdın?", "Ertelediğin hayırlı iş ne? Seni ne tutuyor?", "Bir yıl sonra bugüne bakınca ne yapmış olmayı isterdin?", "Sabah uyanman sana neden verildi?", "Kimin vaktini boşa harcattın?"), Ayet(103, 1, "وَالْعَصْرِۙ اِنَّ الْاِنْسَانَ لَفٖي خُسْرٍ", "Asra yemin olsun ki insan gerçekten ziyan içindedir.", "Asr 1-2", 2)),
        Tefekkur("yaratilis", "Gökyüzü ve yaratılış", listOf("Pencereden bak. Gökyüzünü bu gece kim tutuyor?", "Kalbin sen uyurken de atıyor. Ona kim söylüyor?", "Bir tohum toprağın altında yolunu nasıl buluyor?", "Şu an kaç canlıya rızık veriliyor? Seninki neden gelmesin?", "Yıldızlar bu kadar düzenliyken, hayatın neden başıboş olsun?", "Şu nefesi sen mi aldın, sana mı verildi?", "Bir ağaç O'nu tesbih ediyorsa, sen bugün ne kadar andın?"), Ayet(3, 191, "رَبَّنَا مَا خَلَقْتَ هٰذَا بَاطِلًاۚ سُبْحَانَكَ فَقِنَا عَذَابَ النَّارِ", "Rabbimiz! Sen bunu boşuna yaratmadın. Sen yücesin; bizi ateşin azabından koru.", "Âl-i İmrân 191")),
        Tefekkur("cennet", "Cennet", listOf("Orada ilk kimi görmek isterdin?", "Orada yorgunluk yok. En çok hangi yorgunluğun dinerdi?", "Rabbin \"Benden razı mısın?\" dese ne derdin?", "Orada kiminle komşu olmak istersin? Bugün onunla nasılsın?", "Oraya götüren hangi kapı sana en yakın: namaz, oruç, sadaka, sabır?", "Dünyada vazgeçemediğin şey, onun yanında ne kadar?"), Ayet(32, 17, "فَلَا تَعْلَمُ نَفْسٌ مَٓا اُخْفِيَ لَهُمْ مِنْ قُرَّةِ اَعْيُنٍ", "Onlar için ne mutluluklar saklandığını hiç kimse bilemez.", "Secde 17")),
        Tefekkur("olum", "Ölüm ve sonrası", listOf("Bugün son gün olsaydı, hangi işi bırakır, kimi arardın?", "Ardından insanlar senin için ne desin isterdin? Bugün öyle misin?", "Ölünce de devam edecek bir iyiliğin var mı?", "Kabre girerken yanında ne olsun isterdin?", "Kimden helallik istemen gerekiyor?", "Vasiyetinde ne yazardı?", "Ölüm yarın gelmezse, bugün verdiğin sözü tutacak mısın?"), Ayet(3, 185, "كُلُّ نَفْسٍ ذَٓائِقَةُ الْمَوْتِ", "Her canlı ölümü tadacaktır.", "Âl-i İmrân 185")))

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
