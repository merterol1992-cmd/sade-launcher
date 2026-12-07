package com.humam.sade

/**
 * Öğretici içerik: namaz (Hanefî), dua ve zikirler, mübarek zamanlar.
 * Kaynaklar sahih/hasen rivayetler ve ayetlerdir. Okunuşlar Latin harfleriyle yaklaşık telaffuzdur.
 */
object Icerik {
    class Item(
        val title: String,
        val okunus: String = "",
        val anlam: String = "",
        val kaynak: String = "",
        val maddeler: List<String> = emptyList(),
        /** Kur'an sûresi: Arapçası ve meali uygulamadaki metinden gösterilir */
        val sure: Int = 0,
        /** Sabah/akşam zikri gibi işaretlenebilir (gün kaydındaki alan) */
        val isaret: String = "",
        /** Tek ayet: "2:255" gibi; Arapçası ve meali gösterilir */
        val ayet: String = "",
    )
    class Section(val title: String, val intro: String, val items: List<Item>)

    const val OKUNUS_NOTU = "Okunuşlar Latin harfleriyle yaklaşık telaffuzdur. Arapçasını doğru telaffuzla bir hocadan öğrenmen en sağlamıdır."

    // ================================================================ NAMAZ (Hanefî)

    val NAMAZ = listOf(
        Section("Abdest", "Namazın şartlarından biri abdestli olmaktır.", listOf(
            Item("Abdestin farzları (dört)", maddeler = listOf(
                "Yüzü bir kez yıkamak", "Kolları dirseklerle birlikte bir kez yıkamak",
                "Başın dörtte birini meshetmek", "Ayakları topuklarla birlikte bir kez yıkamak"),
                kaynak = "Mâide 5:6"),
            Item("Abdest nasıl alınır", maddeler = listOf(
                "Niyet et, \"Bismillâhirrahmânirrahîm\" de.",
                "Ellerini bileklere kadar üç kez yıka.",
                "Sağ elinle ağzına üç kez su alıp çalkala.",
                "Burnuna üç kez su çek, sol elinle temizle.",
                "Yüzünü alnın üstünden çene altına, iki kulak yumuşağına kadar üç kez yıka.",
                "Sağ kolunu, sonra sol kolunu dirseklerle birlikte üç kez yıka.",
                "Ellerini ıslatıp başını meshet.",
                "Kulaklarını meshet: işaret parmaklarıyla içini, başparmaklarla arkasını.",
                "Ellerinin dış yüzüyle boynunu meshet.",
                "Sağ ayağını, sonra sol ayağını topuklarla birlikte, parmak aralarını da ovarak üç kez yıka."),
                kaynak = "Buhârî, Vudû 24; Müslim, Tahâret 3 (Hz. Osman'ın tarif ettiği abdest)"),
            Item("Abdesti bozanlar", maddeler = listOf(
                "Önden ya da arkadan bir şey çıkması (idrar, dışkı, yel)",
                "Vücudun bir yerinden kan, irin gibi akıntının akması",
                "Ağız dolusu kusmak",
                "Yaslanarak ya da yatarak uyumak, bayılmak",
                "Rükû ve secdeli namazda kahkahayla gülmek")),
            Item("Guslün farzları (üç)", maddeler = listOf("Ağza su alıp çalkalamak", "Buruna su çekmek", "Bütün bedeni kuru yer kalmayacak şekilde yıkamak"),
                anlam = "Cünüplük, hayız ve nifas sonrası gusül gerekir."),
        )),
        Section("Namazın farzları", "Namazın on iki farzı vardır: altısı namazdan önce (şartlar), altısı namazın içinde (rükünler).", listOf(
            Item("Dışındakiler (şartlar)", maddeler = listOf(
                "Hadesten taharet: abdestli (gerekiyorsa gusüllü) olmak",
                "Necasetten taharet: beden, elbise ve namaz yerinin temiz olması",
                "Setr-i avret: örtülmesi gereken yerleri örtmek",
                "İstikbâl-i kıble: kıbleye yönelmek",
                "Vakit: namazı vaktinde kılmak",
                "Niyet: hangi namazı kıldığını kalben bilmek")),
            Item("İçindekiler (rükünler)", maddeler = listOf(
                "İftitah tekbiri: \"Allâhu ekber\" diyerek namaza başlamak",
                "Kıyam: ayakta durmak",
                "Kıraat: ayakta Kur'an'dan okumak",
                "Rükû: eğilmek",
                "Secde: alnı, burnu, elleri, dizleri ve ayak parmaklarını yere koymak",
                "Ka'de-i ahîre: son oturuşta Tahiyyât okuyacak kadar oturmak")),
        )),
        Section("Vakitler ve rekâtlar", "Hanefî mezhebine göre beş vaktin rekâtları.", listOf(
            Item("Sabah", maddeler = listOf("2 rekât sünnet", "2 rekât farz")),
            Item("Öğle", maddeler = listOf("4 rekât ilk sünnet", "4 rekât farz", "2 rekât son sünnet")),
            Item("İkindi", maddeler = listOf("4 rekât sünnet", "4 rekât farz")),
            Item("Akşam", maddeler = listOf("3 rekât farz", "2 rekât sünnet")),
            Item("Yatsı", maddeler = listOf("4 rekât ilk sünnet", "4 rekât farz", "2 rekât son sünnet", "3 rekât vitir (vacip)")),
            Item("Cuma", maddeler = listOf("4 rekât ilk sünnet", "Hutbe", "2 rekât farz (cemaatle)", "4 rekât son sünnet")),
        )),
        Section("İki rekâtlı namaz nasıl kılınır", "Örnek: sabah namazının farzı. Sünnetler de aynı şekilde kılınır, sadece niyet değişir.", listOf(
            Item("1. Niyet", anlam = "Kıbleye dön ve kalbinden niyet et. Dille de söylemek güzeldir: \"Niyet ettim Allah rızası için bugünkü sabah namazının farzını kılmaya.\""),
            Item("2. İftitah tekbiri", okunus = "Allâhu ekber", anlam = "Erkekler ellerini kulak hizasına, kadınlar omuz hizasına kaldırarak tekbir alır. Erkekler ellerini göbek altında, kadınlar göğüs üzerinde bağlar."),
            Item("3. Kıyam ve kıraat", anlam = "Ayakta sırayla: Sübhâneke, Eûzü-Besmele, Fâtiha (sonunda içinden \"Âmîn\"), ardından kısa bir sûre ya da en az üç kısa ayet (zamm-ı sûre)."),
            Item("4. Rükû", okunus = "Sübhâne rabbiye'l-azîm (üç kez)", anlam = "\"Allâhu ekber\" diyerek eğil; ellerini dizlerine koy, sırtını düz tut. Anlamı: Yüce Rabbimi tenzih ederim."),
            Item("5. Doğrulma", okunus = "Semiallâhu limen hamideh · Rabbenâ leke'l-hamd", anlam = "Doğrulurken birincisini, tam doğrulunca ikincisini söyle. Anlamı: Allah kendisine hamd edeni işitir. Rabbimiz, hamd sanadır."),
            Item("6. Secde", okunus = "Sübhâne rabbiye'l-a'lâ (üç kez)", anlam = "\"Allâhu ekber\" diyerek secdeye var. Anlamı: Yüceler yücesi Rabbimi tenzih ederim. \"Allâhu ekber\" ile oturup kısa bir an dur, yine tekbirle ikinci secdeye var."),
            Item("7. İkinci rekât", anlam = "\"Allâhu ekber\" ile ayağa kalk. Besmele, Fâtiha, zamm-ı sûre; sonra rükû ve iki secde aynı şekilde."),
            Item("8. Son oturuş", anlam = "İkinci secdeden sonra otur: Tahiyyât, Allâhümme salli, Allâhümme bârik, Rabbenâ âtinâ ve Rabbenağfirlî oku."),
            Item("9. Selam", okunus = "Esselâmü aleyküm ve rahmetullâh", anlam = "Önce sağa, sonra sola başını çevirerek selam ver. Namaz bitti."),
        )),
        Section("Üç ve dört rekâtlı namazlar", "İki rekâtlıdan farkları:", listOf(
            Item("Dört rekâtlı farz (öğle, ikindi, yatsı)", maddeler = listOf(
                "İkinci rekâttan sonra oturup sadece Tahiyyât oku, \"Allâhu ekber\" ile üçüncü rekâta kalk.",
                "Üçüncü ve dördüncü rekâtlarda sadece Fâtiha okunur, zamm-ı sûre okunmaz.",
                "Dördüncü rekâttan sonra son oturuş ve selam, iki rekâtlıdaki gibi.")),
            Item("Dört rekâtlı sünnetler", maddeler = listOf(
                "Dört rekâtın hepsinde Fâtiha'dan sonra zamm-ı sûre okunur.",
                "Öğlenin ilk sünnetinde ilk oturuşta sadece Tahiyyât okunur.",
                "İkindinin ve yatsının ilk sünnetinde ilk oturuşta Salli ve Bârik de okunur; üçüncü rekâta kalkınca Sübhâneke ile başlanır.")),
            Item("Akşam farzı (üç rekât)", maddeler = listOf(
                "İkinci rekâttan sonra oturup Tahiyyât oku ve kalk.",
                "Üçüncü rekâtta sadece Fâtiha okunur, sonra rükû, secdeler, son oturuş ve selam.")),
            Item("Vitir (üç rekât, vacip)", maddeler = listOf(
                "İkinci rekâtta oturup Tahiyyât oku ve kalk.",
                "Üçüncü rekâtta Fâtiha ve zamm-ı sûreden sonra \"Allâhu ekber\" diyerek ellerini kaldır, tekrar bağla.",
                "Kunut dualarını oku, sonra rükûya git; namazı bitir.")),
        )),
        Section("Namazda okunanlar", OKUNUS_NOTU, listOf(
            Item("Sübhâneke", okunus = "Sübhânekellâhümme ve bi hamdik, ve tebârekesmük, ve teâlâ ceddük, ve lâ ilâhe ğayruk.",
                anlam = "Allah'ım! Seni her türlü eksiklikten tenzih eder, seni överim. Adın mübarektir, şanın yücedir. Senden başka ilah yoktur."),
            Item("Eûzü-Besmele", okunus = "Eûzü billâhi mine'ş-şeytâni'r-racîm. Bismillâhirrahmânirrahîm.",
                anlam = "Kovulmuş şeytandan Allah'a sığınırım. Rahmân ve Rahîm olan Allah'ın adıyla."),
            Item("Fâtiha", okunus = "Elhamdü lillâhi rabbi'l-âlemîn. Errahmânirrahîm. Mâliki yevmiddîn. İyyâke na'büdü ve iyyâke neste'în. İhdina's-sırâte'l-müstakîm. Sırâtallezîne en'amte aleyhim ğayri'l-mağdûbi aleyhim ve le'd-dâllîn.", sure = 1),
            Item("Tahiyyât", okunus = "Ettehiyyâtü lillâhi vessalevâtü vettayyibât. Esselâmü aleyke eyyühe'n-nebiyyü ve rahmetullâhi ve berekâtüh. Esselâmü aleynâ ve alâ ibâdillâhi's-sâlihîn. Eşhedü en lâ ilâhe illallâh ve eşhedü enne Muhammeden abdühû ve rasûlüh.",
                anlam = "Bütün tazimler, dualar ve güzel sözler Allah içindir. Ey Peygamber! Allah'ın selamı, rahmeti ve bereketi senin üzerine olsun. Selam bize ve Allah'ın salih kullarına olsun. Şahitlik ederim ki Allah'tan başka ilah yoktur ve yine şahitlik ederim ki Muhammed O'nun kulu ve elçisidir.",
                kaynak = "Buhârî, Ezân 148; Müslim, Salât 55 (İbn Mes'ûd rivayeti)"),
            Item("Allâhümme salli", okunus = "Allâhümme salli alâ Muhammedin ve alâ âli Muhammed, kemâ salleyte alâ İbrâhîme ve alâ âli İbrâhîm, inneke hamîdün mecîd.",
                anlam = "Allah'ım! İbrahim'e ve ailesine rahmet ettiğin gibi Muhammed'e ve ailesine de rahmet et. Şüphesiz sen övülmeye layıksın, şanı yücesin.",
                kaynak = "Buhârî, Enbiyâ 10; Müslim, Salât 66"),
            Item("Allâhümme bârik", okunus = "Allâhümme bârik alâ Muhammedin ve alâ âli Muhammed, kemâ bârekte alâ İbrâhîme ve alâ âli İbrâhîm, inneke hamîdün mecîd.",
                anlam = "Allah'ım! İbrahim'e ve ailesine bereket verdiğin gibi Muhammed'e ve ailesine de bereket ver. Şüphesiz sen övülmeye layıksın, şanı yücesin.",
                kaynak = "Buhârî, Enbiyâ 10; Müslim, Salât 66"),
            Item("Rabbenâ âtinâ", okunus = "Rabbenâ âtinâ fi'd-dünyâ haseneten ve fi'l-âhirati haseneten ve kınâ azâbe'n-nâr.",
                anlam = "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.", kaynak = "Bakara 2:201"),
            Item("Rabbenağfirlî", okunus = "Rabbenağfirlî ve li-vâlideyye ve li'l-mü'minîne yevme yekûmü'l-hisâb.",
                anlam = "Rabbimiz! Hesap gününde beni, anne babamı ve bütün müminleri bağışla.", kaynak = "İbrâhîm 14:41"),
            Item("Kunut duası 1", okunus = "Allâhümme innâ neste'înüke ve nestağfiruke ve nestehdîk. Ve nü'minü bike ve netûbü ileyk. Ve netevekkelü aleyk. Ve nüsnî aleyke'l-hayra küllehû neşkürük. Ve lâ nekfürük. Ve nahle'u ve netrükü men yefcürük.",
                anlam = "Allah'ım! Senden yardım ister, bağışlanma diler, hidayet isteriz. Sana inanır, sana tövbe eder, sana dayanırız. Bütün hayırlarla seni överiz, sana şükrederiz, nimetini inkâr etmeyiz. Sana karşı geleni bırakır, ondan uzaklaşırız.",
                kaynak = "Hz. Ömer'den nakledilir (Beyhakî, es-Sünenü'l-kübrâ)"),
            Item("Kunut duası 2", okunus = "Allâhümme iyyâke na'büdü ve leke nusallî ve nescüdü ve ileyke nes'â ve nahfidü. Nercû rahmeteke ve nahşâ azâbek. İnne azâbeke bi'l-küffâri mülhık.",
                anlam = "Allah'ım! Yalnız sana kulluk eder, senin için namaz kılar, sana secde ederiz. Sana koşar, sana yaklaşmaya çalışırız. Rahmetini umar, azabından korkarız. Şüphesiz azabın kâfirlere ulaşacaktır.",
                kaynak = "Hz. Ömer'den nakledilir (Beyhakî, es-Sünenü'l-kübrâ)"),
        )),
        Section("Kısa sûreler", "Zamm-ı sûre olarak okunabilir. Arapçası ve meali uygulamadaki Kur'an metninden.", listOf(
            Item("Kevser", okunus = "İnnâ a'taynâke'l-kevser. Fesalli li-rabbike venhar. İnne şânieke hüve'l-ebter.", sure = 108),
            Item("İhlâs", okunus = "Kul hüvallâhü ehad. Allâhü's-samed. Lem yelid ve lem yûled. Ve lem yekün lehû küfüven ehad.", sure = 112),
            Item("Felak", okunus = "Kul eûzü bi-rabbi'l-felak. Min şerri mâ halak. Ve min şerri ğâsikın izâ vekab. Ve min şerri'n-neffâsâti fi'l-ukad. Ve min şerri hâsidin izâ hased.", sure = 113),
            Item("Nâs", okunus = "Kul eûzü bi-rabbi'n-nâs. Meliki'n-nâs. İlâhi'n-nâs. Min şerri'l-vesvâsi'l-hannâs. Ellezî yüvesvisü fî sudûri'n-nâs. Mine'l-cinneti ve'n-nâs.", sure = 114),
        )),
        Section("Namazı bozanlar", "", listOf(
            Item("Başlıcaları", maddeler = listOf(
                "Konuşmak, selam vermek ya da selam almak", "Yemek, içmek", "Kıbleden göğsü çevirmek",
                "Dışarıdan bakan namaz kılmadığını sanacak kadar çok hareket (amel-i kesîr)",
                "Abdestin bozulması", "Sesli gülmek", "Bir farzın terk edilmesi")),
        )),
    )

    // ================================================================ DUA VE ZİKİR

    val DUA = listOf(
        Section("Dua etmenin usulü", "\"Dua ibadetin ta kendisidir.\" (Tirmizî, Daavât 1; Ebû Dâvûd, Vitir 23) Allah'la bağ duayla kurulur; dua etmeyi bırakan, Rabbinden uzaklaşır.", listOf(
            Item("Allah yakındır", anlam = "Kullarım beni sana sorduklarında, (bilsinler ki) ben yakınım. Bana dua ettiği zaman dua edenin duasına cevap veririm.", kaynak = "Bakara 2:186"),
            Item("Adım adım", maddeler = listOf(
                "Mümkünse abdestli ve kıbleye dönük ol; ellerini kaldır. Rabbiniz hayâ sahibidir, kerimdir; kulu ellerini kaldırınca onları boş çevirmekten hayâ eder. (Tirmizî, Daavât 104; Ebû Dâvûd, Vitir 23)",
                "Allah'a hamd ve senâ ile başla, sonra Peygamberimize salavat getir, sonra dilediğini iste. (Tirmizî, Daavât 64; Ebû Dâvûd, Vitir 23)",
                "Kesin bir dille iste: \"Dilersen bağışla\" deme; Allah'ı zorlayacak kimse yoktur. (Buhârî, Daavât 21; Müslim, Zikir 8)",
                "Tekrar et: Peygamberimiz dua ettiğinde üç kez tekrar ederdi. (Müslim, Cihâd 107)",
                "Acele etme: \"Dua ettim de kabul olmadı\" demedikçe dua kabul olunur. (Buhârî, Daavât 22; Müslim, Zikir 90)",
                "Kardeşlerine de dua et: gıyabında dua edene melek \"sana da onun benzeri\" der. (Müslim, Zikir 86)",
                "Kur'an'daki ve Peygamberimizin dualarıyla da dua et; kendi dilinle, içinden geldiği gibi de dua et.",
                "Salavat ve \"Âmîn\" ile bitir.")),
            Item("Kabulüne engel olan", anlam = "Peygamberimiz, uzun yolculuk yapmış, saçı başı dağınık, ellerini göğe kaldırıp \"Ya Rabbi! Ya Rabbi!\" diyen; fakat yediği, içtiği, giydiği haram olan, haramla beslenen birini anlattı ve \"Bunun duası nasıl kabul edilir?\" buyurdu.", kaynak = "Müslim, Zekât 65 (1015)"),
        )),
        Section("Duanın kabul vakitleri", "", listOf(
            Item("Secde", anlam = "Kulun Rabbine en yakın olduğu an secde hâlidir; secdede duayı çoğaltın.", kaynak = "Müslim, Salât 215 (482)"),
            Item("Gecenin son üçte biri", anlam = "Rabbimiz her gece, gecenin son üçte biri kalınca: \"Bana dua eden yok mu, kabul edeyim; benden isteyen yok mu, vereyim; bağışlanma dileyen yok mu, bağışlayayım\" buyurur.", kaynak = "Buhârî, Teheccüd 14; Müslim, Müsâfirîn 168"),
            Item("Ezan ile kamet arası", anlam = "Ezan ile kamet arasında yapılan dua geri çevrilmez.", kaynak = "Ebû Dâvûd, Salât 35; Tirmizî, Salât 44"),
            Item("Cuma günündeki saat", anlam = "Cuma gününde bir saat vardır ki Müslüman kul o saatte namaz kılarak Allah'tan bir hayır isterse Allah onu kendisine verir. Âlimlerin bir kısmı bu saati ikindiden sonra, akşama kadar arar.", kaynak = "Buhârî, Cuma 37; Müslim, Cuma 13; Ebû Dâvûd, Salât 207"),
            Item("Kabulünde şüphe olmayan üç dua", anlam = "Mazlumun duası, yolcunun duası ve babanın çocuğuna duası.", kaynak = "Ebû Dâvûd, Vitir 29; Tirmizî, Birr 7"),
            Item("Arefe günü", anlam = "Duaların en hayırlısı Arefe günü yapılan duadır.", kaynak = "Tirmizî, Daavât 122 (3585)"),
        )),
        Section("Sabah ve akşam", "Peygamberimizin sabaha ve akşama girerken okuduğu zikirler. Sabah namazından sonra ve ikindiden sonra okunur; akşam okurken \"asbahnâ\" yerine \"emseynâ\" denir.", listOf(
            Item("Uyanınca", okunus = "Elhamdü lillâhillezî ahyânâ ba'de mâ emâtenâ ve ileyhi'n-nüşûr.", anlam = "Bizi öldürdükten (uyuttuktan) sonra dirilten Allah'a hamd olsun; dönüş O'nadır.", kaynak = "Buhârî, Daavât 7"),
            Item("Asbahnâ", okunus = "Asbahnâ ve asbaha'l-mülkü lillâh, ve'l-hamdü lillâh, lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü ve hüve alâ külli şey'in kadîr. Rabbi es'elüke hayra mâ fî hâze'l-yevmi ve hayra mâ ba'deh, ve e'ûzü bike min şerri mâ fî hâze'l-yevmi ve şerri mâ ba'deh. Rabbi e'ûzü bike mine'l-keseli ve sû'i'l-kiber. Rabbi e'ûzü bike min azâbin fi'n-nâri ve azâbin fi'l-kabr.",
                anlam = "Sabaha erdik, mülk de Allah'ın olarak sabaha erdi. Hamd Allah'adır. Allah'tan başka ilah yoktur, O tektir, ortağı yoktur; mülk O'nundur, hamd O'nadır, O her şeye kadirdir. Rabbim, bu günün ve sonrasının hayrını isterim; bu günün ve sonrasının şerrinden sana sığınırım. Tembellikten ve ihtiyarlığın kötülüğünden, ateşteki ve kabirdeki azaptan sana sığınırım.", kaynak = "Müslim, Zikir 75 (2723)"),
            Item("Seninle sabahladık", okunus = "Allâhümme bike esbahnâ ve bike emseynâ ve bike nahyâ ve bike nemûtü ve ileyke'n-nüşûr. (Akşam: … ve ileyke'l-masîr.)", anlam = "Allah'ım! Seninle sabaha erdik, seninle akşama erdik; seninle yaşar, seninle ölürüz; dönüş sanadır.", kaynak = "Tirmizî, Daavât 13; Ebû Dâvûd, Edeb 101"),
            Item("Seyyidü'l-istiğfâr", okunus = "Allâhümme ente rabbî, lâ ilâhe illâ ente, halaktenî ve ene abdük, ve ene alâ ahdike ve va'dike me'steta'tü. E'ûzü bike min şerri mâ sana'tü. Ebû'u leke bi-ni'metike aleyye ve ebû'u bi-zenbî, fağfirlî, fe innehû lâ yağfiru'z-zünûbe illâ ente.",
                anlam = "Allah'ım! Sen benim Rabbimsin, senden başka ilah yoktur. Beni sen yarattın, ben senin kulunum. Gücüm yettiğince sana verdiğim söz üzerindeyim. Yaptıklarımın şerrinden sana sığınırım. Nimetlerini ikrar eder, günahımı itiraf ederim. Beni bağışla; günahları ancak sen bağışlarsın.",
                kaynak = "Buhârî, Daavât 2 (6306): Yakînen inanarak gündüz söyleyip akşamdan önce ölen cennetliktir; gece söyleyen de öyle."),
            Item("Razı oldum (üç kez)", okunus = "Radîtü billâhi rabben ve bi'l-İslâmi dînen ve bi-Muhammedin sallallâhu aleyhi ve selleme nebiyyâ.", anlam = "Rab olarak Allah'tan, din olarak İslam'dan, peygamber olarak Muhammed'den razı oldum.", kaynak = "Ebû Dâvûd, Edeb 101; Tirmizî, Daavât 12"),
            Item("Âfiyet (üç kez)", okunus = "Allâhümme âfinî fî bedenî, Allâhümme âfinî fî sem'î, Allâhümme âfinî fî basarî, lâ ilâhe illâ ente.", anlam = "Allah'ım! Bedenime, kulağıma, gözüme âfiyet ver. Senden başka ilah yoktur.", kaynak = "Ebû Dâvûd, Edeb 101"),
            Item("Af ve âfiyet", okunus = "Allâhümme innî es'elüke'l-afve ve'l-âfiyete fi'd-dünyâ ve'l-âhirah. Allâhümme innî es'elüke'l-afve ve'l-âfiyete fî dînî ve dünyâye ve ehlî ve mâlî.", anlam = "Allah'ım! Dünyada ve ahirette senden af ve âfiyet isterim; dinimde, dünyamda, ailemde ve malımda af ve âfiyet isterim.", kaynak = "Ebû Dâvûd, Edeb 101; İbn Mâce, Duâ 14"),
            Item("Hasbiyallâh (yedi kez)", okunus = "Hasbiyallâhu lâ ilâhe illâ hû, aleyhi tevekkeltü ve hüve rabbü'l-arşi'l-azîm.", anlam = "Allah bana yeter; O'ndan başka ilah yoktur. O'na tevekkül ettim; O büyük arşın Rabbidir.", kaynak = "Ebû Dâvûd, Edeb 101 (5081); Tevbe 9:129"),
            Item("Yâ Hayyu yâ Kayyûm", okunus = "Yâ Hayyu yâ Kayyûm, bi-rahmetike estağîs, aslih lî şe'nî küllehû ve lâ tekilnî ilâ nefsî tarfete ayn.", anlam = "Ey diri, ey her şeyi ayakta tutan! Rahmetinle yardım dilerim. Bütün işlerimi düzelt; beni göz açıp kapayıncaya kadar bile nefsime bırakma.", kaynak = "Nesâî, es-Sünenü'l-kübrâ; Hâkim, Müstedrek"),
            Item("Hiçbir şey zarar veremez (üç kez)", okunus = "Bismillâhillezî lâ yedurru mea'smihî şey'ün fi'l-ardı ve lâ fi's-semâi ve hüve's-semî'u'l-alîm.", anlam = "Adıyla birlikte yerde ve gökte hiçbir şeyin zarar veremeyeceği Allah'ın adıyla. O işitendir, bilendir.", kaynak = "Ebû Dâvûd, Edeb 101; Tirmizî, Daavât 13"),
            Item("Akşam: kelimât-ı tâmme (üç kez)", okunus = "E'ûzü bi-kelimâtillâhi't-tâmmâti min şerri mâ halak.", anlam = "Yarattığı şeylerin şerrinden Allah'ın eksiksiz kelimelerine sığınırım.", kaynak = "Müslim, Zikir 54 (2709)"),
            Item("İhlâs, Felak, Nâs (üçer kez)", anlam = "Sabah ve akşam üçer kez okuyana her şeye karşı yeter.", kaynak = "Ebû Dâvûd, Edeb 101; Tirmizî, Daavât 117"),
            Item("Âyetü'l-Kürsî", anlam = "Sabah okuyan akşama, akşam okuyan sabaha kadar korunur.", kaynak = "Hâkim, Müstedrek; Buhârî, Vekâle 10", ayet = "2:255"),
            Item("Arşın ağırlığınca tesbih (üç kez)", okunus = "Sübhânallâhi ve bi-hamdihî adede halkıhî ve rızâ nefsihî ve zinete arşihî ve midâde kelimâtih.", anlam = "Allah'ı yarattıklarının sayısınca, kendisinin razı olacağı kadar, arşının ağırlığınca ve kelimelerinin mürekkebi kadar hamd ile tesbih ederim.", kaynak = "Müslim, Zikir 79 (2726)"),
            Item("Sübhânallâhi ve bihamdihî (yüz kez)", okunus = "Sübhânallâhi ve bihamdihî", anlam = "Allah'ı hamd ile tenzih ederim. Günde yüz kez söyleyenin günahları deniz köpüğü kadar da olsa silinir.", kaynak = "Buhârî, Daavât 65; Müslim, Zikir 28"),
            Item("Tevhid (yüz kez)", okunus = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü ve hüve alâ külli şey'in kadîr.", anlam = "Allah'tan başka ilah yoktur; O tektir, ortağı yoktur. Mülk O'nundur, hamd O'nadır. O her şeye kadirdir.", kaynak = "Buhârî, Daavât 64; Müslim, Zikir 28"),
        )),
        Section("Gün içinde", "Günün akışında okunan kısa dualar.", listOf(
            Item("Abdestten sonra", okunus = "Eşhedü en lâ ilâhe illallâhü vahdehû lâ şerîke leh, ve eşhedü enne Muhammeden abdühû ve rasûlüh. Allâhümme'c'alnî mine't-tevvâbîn ve'c'alnî mine'l-mütetahhirîn.", anlam = "Şahitlik ederim ki Allah'tan başka ilah yoktur, O tektir, ortağı yoktur; Muhammed O'nun kulu ve elçisidir. Allah'ım! Beni çok tövbe edenlerden ve temizlenenlerden eyle.", kaynak = "Müslim, Tahâret 17; Tirmizî, Tahâret 41"),
            Item("Ezandan sonra", okunus = "Allâhümme rabbe hâzihi'd-da'veti't-tâmmeh, ve's-salâti'l-kâimeh, âti Muhammeden'il-vesîlete ve'l-fadîleh, veb'ashü makâmen mahmûdenillezî veadteh.", anlam = "Ey bu eksiksiz davetin ve kılınacak namazın Rabbi Allah'ım! Muhammed'e vesileyi ve fazileti ver; onu vaat ettiğin makam-ı mahmuda ulaştır.", kaynak = "Buhârî, Ezân 8 (614)"),
            Item("Mescide girerken ve çıkarken", okunus = "Girerken: Allâhümme'ftah lî ebvâbe rahmetik. · Çıkarken: Allâhümme innî es'elüke min fadlik.", anlam = "Allah'ım, bana rahmet kapılarını aç. · Allah'ım, senden lütfunu isterim.", kaynak = "Müslim, Müsâfirîn 68 (713)"),
            Item("Namazdan sonra", okunus = "Estağfirullah (üç kez). Allâhümme ente's-selâm ve minke's-selâm, tebârekte yâ ze'l-celâli ve'l-ikrâm.", anlam = "Allah'ım! Sen selamsın, selamet sendendir. Ey celal ve ikram sahibi, sen ne yücesin.", kaynak = "Müslim, Mesâcid 135 (591)"),
            Item("Sabah namazından sonra", okunus = "Allâhümme innî es'elüke ilmen nâfiâ, ve rizkan tayyibâ, ve amelen mütekabbelâ.", anlam = "Allah'ım! Senden faydalı ilim, temiz rızık ve kabul olunmuş amel isterim.", kaynak = "İbn Mâce, İkâmetü's-salât 32 (925)"),
            Item("Evden çıkarken", okunus = "Bismillâh, tevekkeltü alallâh, lâ havle ve lâ kuvvete illâ billâh.", anlam = "Allah'ın adıyla. Allah'a tevekkül ettim. Güç ve kuvvet ancak Allah'tandır.", kaynak = "Ebû Dâvûd, Edeb 103; Tirmizî, Daavât 34"),
            Item("Eve girerken", okunus = "Allâhümme innî es'elüke hayra'l-mevleci ve hayra'l-mahrec. Bismillâhi velecnâ ve bismillâhi haracnâ ve alallâhi rabbinâ tevekkelnâ.", anlam = "Allah'ım! Girişin ve çıkışın hayırlısını isterim. Allah'ın adıyla girdik, Allah'ın adıyla çıktık; Rabbimiz Allah'a tevekkül ettik. (Sonra ev halkına selam verilir.)", kaynak = "Ebû Dâvûd, Edeb 103 (5096)"),
            Item("Yemekten sonra", okunus = "Elhamdü lillâhillezî et'amenî hâzâ ve rezakanîhi min ğayri havlin minnî ve lâ kuvveh.", anlam = "Bana bu yemeği yediren ve benden bir güç ve kuvvet olmaksızın bunu bana rızık olarak veren Allah'a hamd olsun.", kaynak = "Ebû Dâvûd, Libâs 1; Tirmizî, Daavât 56"),
            Item("Giyinirken", okunus = "Elhamdü lillâhillezî kesânî hâzâ ve rezakanîhi min ğayri havlin minnî ve lâ kuvveh.", anlam = "Bana bunu giydiren ve benden bir güç ve kuvvet olmaksızın rızık olarak veren Allah'a hamd olsun.", kaynak = "Ebû Dâvûd, Libâs 1 (4023)"),
            Item("Tuvalete girerken ve çıkarken", okunus = "Girerken: Allâhümme innî e'ûzü bike mine'l-hubsi ve'l-habâis. · Çıkarken: Ğufrâneke.", anlam = "Allah'ım! Erkek ve dişi şeytanlardan sana sığınırım. · Bağışlamanı dilerim.", kaynak = "Buhârî, Vudû 9; Tirmizî, Tahâret 5"),
            Item("Araca binince ve yolculukta", okunus = "Sübhânellezî sahhara lenâ hâzâ ve mâ künnâ lehû mukrinîn, ve innâ ilâ rabbinâ le-munkalibûn.", anlam = "Bunu bizim hizmetimize veren Allah'ı tenzih ederiz; yoksa biz buna güç yetiremezdik. Şüphesiz biz Rabbimize döneceğiz.", kaynak = "Zuhruf 43:13-14; Müslim, Hac 425"),
            Item("Çarşıya girince", okunus = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü yuhyî ve yümît ve hüve hayyün lâ yemût, bi-yedihi'l-hayr ve hüve alâ külli şey'in kadîr.", anlam = "Allah'tan başka ilah yoktur… Dirilten ve öldüren O'dur; O diridir, ölmez. Hayır O'nun elindedir; O her şeye kadirdir.", kaynak = "Tirmizî, Daavât 36 (3428)"),
            Item("Aynaya bakınca", okunus = "Allâhümme kemâ hassente halkî fe hassin hulukî.", anlam = "Allah'ım! Yaratılışımı güzel yaptığın gibi ahlakımı da güzelleştir.", kaynak = "Ahmed b. Hanbel, Müsned"),
            Item("Hasta ziyaretinde", okunus = "Lâ be'se tahûrun inşâallah. · Ezhibi'l-be'se rabbe'n-nâs, işfi ente'ş-şâfî, lâ şifâe illâ şifâük, şifâen lâ yüğâdiru sekamâ.", anlam = "Geçmiş olsun, inşallah günahlarına kefaret olur. · Ey insanların Rabbi, sıkıntıyı gider; şifa ver, şifa veren sensin. Senin şifandan başka şifa yoktur; hiçbir hastalık bırakmayan bir şifa ver.", kaynak = "Buhârî, Merdâ 10; Buhârî, Tıb 38; Müslim, Selâm 46"),
            Item("Yağmur yağınca", okunus = "Allâhümme sayyiben nâfi'â.", anlam = "Allah'ım! Faydalı bir yağmur kıl.", kaynak = "Buhârî, İstiskâ 23"),
            Item("Öfkelenince", okunus = "E'ûzü billâhi mine'ş-şeytâni'r-racîm.", anlam = "Kovulmuş şeytandan Allah'a sığınırım. (Ayaktaysan otur.)", kaynak = "Buhârî, Edeb 76; Ebû Dâvûd, Edeb 4"),
            Item("Meclisten kalkarken", okunus = "Sübhânekellâhümme ve bi-hamdik, eşhedü en lâ ilâhe illâ ente, estağfiruke ve etûbü ileyk.", anlam = "Allah'ım! Seni hamdinle tenzih ederim. Senden başka ilah olmadığına şahitlik eder, sana istiğfar eder, sana tövbe ederim.", kaynak = "Tirmizî, Daavât 39; Ebû Dâvûd, Edeb 27"),
        )),
        Section("Akşam ve gece", "Yatarken ve gece uyanınca.", listOf(
            Item("Yatarken", okunus = "Bismike rabbî vada'tü cenbî ve bike erfeuh. İn emsekte nefsî ferhamhâ, ve in erseltehâ fehfazhâ bimâ tahfazu bihî ibâdeke's-sâlihîn.", anlam = "Rabbim! Senin adınla yanımı yere koydum, seninle kaldırırım. Ruhumu tutarsan ona merhamet et; salıverirsen salih kullarını koruduğun şeyle onu koru.", kaynak = "Buhârî, Daavât 13; Müslim, Zikir 64"),
            Item("Uyku duası", okunus = "Bismike Allâhümme emûtü ve ahyâ.", anlam = "Allah'ım! Senin adınla ölür (uyur), senin adınla dirilirim.", kaynak = "Buhârî, Daavât 7"),
            Item("Azabından koru (üç kez)", okunus = "Allâhümme kınî azâbeke yevme teb'asü ibâdek.", anlam = "Allah'ım! Kullarını dirilttiğin gün beni azabından koru.", kaynak = "Ebû Dâvûd, Edeb 98; Tirmizî, Daavât 18"),
            Item("Son söz", okunus = "Allâhümme eslemtü nefsî ileyk, ve veccehtü vechî ileyk, ve fevvadtü emrî ileyk, ve elce'tü zahrî ileyk, rağbeten ve rahbeten ileyk, lâ melce'e ve lâ mencâ minke illâ ileyk. Âmentü bi-kitâbike'llezî enzelt, ve bi-nebiyyike'llezî erselt.",
                anlam = "Allah'ım! Kendimi sana teslim ettim, yüzümü sana çevirdim, işimi sana bıraktım, sırtımı sana dayadım; seni umarak ve senden korkarak. Senden kaçıp sığınılacak yer ancak sensin. İndirdiğin kitaba ve gönderdiğin peygambere iman ettim. (Bunu söyleyip o gece ölen fıtrat üzere ölür.)", kaynak = "Buhârî, Vudû 75; Müslim, Zikir 56"),
            Item("Bakara'nın son iki ayeti", anlam = "Kim gece Bakara sûresinin son iki ayetini okursa bunlar ona yeter.", kaynak = "Buhârî, Fezâilü'l-Kur'ân 10", ayet = "2:285-286"),
            Item("Hz. Fâtıma tesbihi", okunus = "33 sübhânallah, 33 elhamdülillah, 34 Allâhu ekber.", anlam = "Bu, sizin için bir hizmetçiden daha hayırlıdır.", kaynak = "Buhârî, Nafakât 7; Müslim, Zikir 80"),
            Item("Gece uyanınca", okunus = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü ve hüve alâ külli şey'in kadîr. Elhamdü lillâhi ve sübhânallâhi ve lâ ilâhe illallâhü vallâhu ekber, ve lâ havle ve lâ kuvvete illâ billâh. Allâhümme'ğfir lî.", anlam = "Gece uyanıp bunu söyleyen, sonra dua ederse duası kabul olunur; abdest alıp namaz kılarsa namazı kabul olunur.", kaynak = "Buhârî, Teheccüd 21 (1154)"),
            Item("Teheccüde kalkınca", okunus = "Allâhümme leke'l-hamdü ente nûru's-semâvâti ve'l-ardı ve men fîhinn, ve leke'l-hamdü ente kayyimü's-semâvâti ve'l-ardı ve men fîhinn…", anlam = "Allah'ım! Hamd sanadır; göklerin, yerin ve içindekilerin nuru sensin. Hamd sanadır; göklerin, yerin ve içindekilerin idarecisi sensin…", kaynak = "Buhârî, Teheccüd 1 (1120)"),
            Item("Kötü rüya görünce", anlam = "Sola üç kez hafifçe tükür, şeytandan Allah'a sığın, yan değiştir ve kimseye anlatma; o rüya sana zarar vermez.", kaynak = "Buhârî, Ta'bîr 46; Müslim, Rüyâ 4"),
        )),
        Section("Sıkıntı ve hâller", "Daraldığında, korktuğunda, hastalandığında, karar verirken.", listOf(
            Item("Sıkıntı anında", okunus = "Lâ ilâhe illallâhü'l-azîmü'l-halîm. Lâ ilâhe illallâhü rabbü'l-arşi'l-azîm. Lâ ilâhe illallâhü rabbü's-semâvâti ve rabbü'l-ardı ve rabbü'l-arşi'l-kerîm.", anlam = "Azîm ve halîm olan Allah'tan başka ilah yoktur. Büyük arşın Rabbi Allah'tan başka ilah yoktur. Göklerin Rabbi, yerin Rabbi ve kerîm arşın Rabbi Allah'tan başka ilah yoktur.", kaynak = "Buhârî, Daavât 27; Müslim, Zikir 83"),
            Item("Beni nefsime bırakma", okunus = "Allâhümme rahmeteke ercû, fe lâ tekilnî ilâ nefsî tarfete ayn, ve aslih lî şe'nî küllehû, lâ ilâhe illâ ente.", anlam = "Allah'ım! Rahmetini umarım; beni göz açıp kapayıncaya kadar bile nefsime bırakma, bütün işlerimi düzelt. Senden başka ilah yoktur.", kaynak = "Ebû Dâvûd, Edeb 110"),
            Item("Hz. Yûnus'un duası", okunus = "Lâ ilâhe illâ ente sübhâneke innî küntü mine'z-zâlimîn.", anlam = "Senden başka ilah yoktur. Seni tenzih ederim. Ben gerçekten zalimlerden oldum. Bununla dua eden Müslümanın duası kabul olunur.", kaynak = "Enbiyâ 21:87; Tirmizî, Daavât 81"),
            Item("Hasbünallâh", okunus = "Hasbünallâhü ve ni'me'l-vekîl.", anlam = "Allah bize yeter, O ne güzel vekildir. (Hz. İbrahim ateşe atılırken ve Peygamberimiz tehdit edildiğinde böyle dedi.)", kaynak = "Âl-i İmrân 3:173; Buhârî, Tefsîr (Âl-i İmrân) 13"),
            Item("Hüzün ve keder", okunus = "Allâhümme innî abdük, ibnü abdik, ibnü emetik, nâsıyetî bi-yedik, mâdın fiyye hukmük, adlün fiyye kadâük. Es'elüke bi-külli'smin hüve lek… en tec'ale'l-Kur'âne rabîa kalbî, ve nûra sadrî, ve celâe huznî, ve zehâbe hammî.", anlam = "Allah'ım! Ben senin kulunum, kulunun ve cariyenin oğluyum; perçemim senin elindedir, hakkımdaki hükmün geçerlidir, kaderin adalettir. Sana ait her isimle istiyorum: Kur'an'ı kalbimin baharı, göğsümün nuru, hüznümün cilası ve kederimin gidericisi kıl.", kaynak = "Ahmed b. Hanbel, Müsned"),
            Item("Tasa ve üzüntüden sığınma", okunus = "Allâhümme innî e'ûzü bike mine'l-hemmi ve'l-hazen, ve'l-aczi ve'l-kesel, ve'l-buhli ve'l-cübn, ve dale'i'd-deyni ve ğalebeti'r-ricâl.", anlam = "Allah'ım! Tasadan ve üzüntüden, acizlikten ve tembellikten, cimrilikten ve korkaklıktan, borç yükünden ve insanların baskısından sana sığınırım.", kaynak = "Buhârî, Daavât 36 (6369)"),
            Item("Borçtan kurtulmak", okunus = "Allâhümme'kfinî bi-halâlike an harâmik, ve ağninî bi-fadlike ammen sivâk.", anlam = "Allah'ım! Helalinle beni haramından koru; lütfunla beni senden başkasına muhtaç etme.", kaynak = "Tirmizî, Daavât 110 (3563)"),
            Item("Musibet anında", okunus = "İnnâ lillâhi ve innâ ileyhi râciûn. Allâhümme'cürnî fî musîbetî ve ahlif lî hayran minhâ.", anlam = "Biz Allah'a aidiz ve O'na döneceğiz. Allah'ım! Bu musibetimde bana ecir ver ve bana ondan daha hayırlısını ver.", kaynak = "Müslim, Cenâiz 4 (918)"),
            Item("Ağrı ve hastalıkta", okunus = "Elini ağrıyan yere koyup üç kez \"Bismillâh\", yedi kez: E'ûzü bi-izzetillâhi ve kudretihî min şerri mâ ecidü ve uhâzir.", anlam = "Hissettiğim ve korktuğum şeyin şerrinden Allah'ın izzetine ve kudretine sığınırım.", kaynak = "Müslim, Selâm 67 (2202)"),
            Item("Korku anında", okunus = "Allâhümme innâ nec'alüke fî nuhûrihim ve neûzü bike min şürûrihim.", anlam = "Allah'ım! Seni onların karşısına koyar, onların şerlerinden sana sığınırız.", kaynak = "Ebû Dâvûd, Vitir 30 (1537)"),
            Item("İstihare", okunus = "Allâhümme innî esteḫîruke bi-ilmik, ve estakdiruke bi-kudretik, ve es'elüke min fadlike'l-azîm. Fe inneke takdiru ve lâ akdir, ve ta'lemu ve lâ a'lem, ve ente allâmü'l-ğuyûb. Allâhümme in künte ta'lemu enne hâze'l-emra (işini söyle) hayrun lî fî dînî ve meâşî ve âkıbeti emrî, fakdurhü lî ve yessirhü lî, sümme bârik lî fîh. Ve in künte ta'lemu enne hâze'l-emra şerrun lî fî dînî ve meâşî ve âkıbeti emrî, fasrifhü annî vasrifnî anh, vakdur liye'l-hayra haysü kâne, sümme erdınî bih.",
                anlam = "Bir işe karar verirken iki rekât namaz kılıp bu dua okunur: Allah'ım! İlminle senden hayırlısını, kudretinle güç isterim… Bu iş dinim, geçimim ve işimin sonu için hayırlıysa onu bana takdir et, kolaylaştır ve bereketli kıl; hayırlı değilse onu benden, beni ondan uzaklaştır ve hayır nerede ise onu bana takdir et, sonra beni ondan razı kıl.", kaynak = "Buhârî, Teheccüd 25 (1162)"),
        )),
        Section("Peygamberimizin duaları", "Uzun bas: dua defterine ekle, paylaş.", listOf(
            Item("En çok yaptığı dua", okunus = "Rabbenâ âtinâ fi'd-dünyâ haseneten ve fi'l-âhirati haseneten ve kınâ azâbe'n-nâr.",
                anlam = "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.", kaynak = "Buhârî, Daavât 55; Müslim, Zikir 26"),
            Item("Dinimi, dünyamı, ahiretimi düzelt", okunus = "Allâhümme aslih lî dîniye'llezî hüve ismetü emrî, ve aslih lî dünyâye'lletî fîhâ meâşî, ve aslih lî âhıratiye'lletî fîhâ meâdî, ve'c'ali'l-hayâte ziyâdeten lî fî külli hayr, ve'c'ali'l-mevte râhaten lî min külli şerr.",
                anlam = "Allah'ım! İşimin koruyucusu olan dinimi, geçimimin olduğu dünyamı, dönüşümün olduğu ahiretimi düzelt. Hayatı benim için her hayırda artış, ölümü her kötülükten kurtuluş kıl.", kaynak = "Müslim, Zikir 71 (2720)"),
            Item("Hidayet ve takva", okunus = "Allâhümme innî es'elüke'l-hüdâ ve't-tükâ ve'l-afâfe ve'l-ğınâ.",
                anlam = "Allah'ım! Senden hidayet, takva, iffet ve gönül zenginliği isterim.", kaynak = "Müslim, Zikir 72 (2721)"),
            Item("Kalp sebatı", okunus = "Yâ mukallibe'l-kulûb, sebbit kalbî alâ dînik.",
                anlam = "Ey kalpleri çeviren Allah'ım! Kalbimi dinin üzere sabit kıl.", kaynak = "Tirmizî, Kader 7 (2140)"),
            Item("Senin sevgini isterim", okunus = "Allâhümme innî es'elüke hubbek, ve hubbe men yuhibbük, ve'l-amele'llezî yübelliğunî hubbek.",
                anlam = "Allah'ım! Senden sevgini, seni sevenlerin sevgisini ve beni senin sevgine ulaştıracak ameli isterim.", kaynak = "Tirmizî, Daavât 73 (3490)"),
            Item("Zikir, şükür, güzel ibadet", okunus = "Allâhümme e'innî alâ zikrike ve şükrike ve husni ibâdetik.",
                anlam = "Allah'ım! Seni anmak, sana şükretmek ve sana güzelce ibadet etmek için bana yardım et.", kaynak = "Ebû Dâvûd, Vitir 26; Nesâî, Sehv 60"),
            Item("Hz. Ebû Bekir'e öğrettiği", okunus = "Allâhümme innî zalemtü nefsî zulmen kesîrâ, ve lâ yağfiru'z-zünûbe illâ ente, fağfir lî mağfiraten min indik, verhamnî, inneke ente'l-ğafûru'r-rahîm.",
                anlam = "Allah'ım! Ben nefsime çok zulmettim; günahları ancak sen bağışlarsın. Katından bir bağışlama ile beni bağışla ve bana merhamet et; sen bağışlayan, merhamet edensin.", kaynak = "Buhârî, Ezân 149; Müslim, Zikir 48"),
            Item("Hatalarımı bağışla", okunus = "Allâhümme'ğfir lî hatîetî ve cehlî, ve isrâfî fî emrî, ve mâ ente a'lemu bihî minnî.",
                anlam = "Allah'ım! Hatamı, cehaletimi, işimdeki aşırılığımı ve benden daha iyi bildiğin her şeyi bağışla.", kaynak = "Buhârî, Daavât 60; Müslim, Zikir 70"),
            Item("Nimetin gitmesinden sığınma", okunus = "Allâhümme innî e'ûzü bike min zevâli ni'metik, ve tehavvüli âfiyetik, ve fücâeti nikmetik, ve cemî'i sahatik.",
                anlam = "Allah'ım! Nimetinin gitmesinden, âfiyetinin değişmesinden, cezanın ansızın gelmesinden ve bütün gazabından sana sığınırım.", kaynak = "Müslim, Rikâk 96 (2739)"),
            Item("Bana yardım et", okunus = "Rabbi a'innî ve lâ tu'in aleyye, vensurnî ve lâ tensur aleyye, vemkur lî ve lâ temkur aleyye, vehdinî ve yessiri'l-hüdâ lî.",
                anlam = "Rabbim! Bana yardım et, aleyhime yardım etme; bana zafer ver, aleyhime verme; benim lehime tedbir al, aleyhime alma; beni hidayete erdir ve hidayeti bana kolaylaştır.", kaynak = "Tirmizî, Daavât 103 (3551)"),
            Item("Af dilemek", okunus = "Allâhümme inneke afüvvün tühibbü'l-afve fa'fu annî.",
                anlam = "Allah'ım! Sen affedicisin, affetmeyi seversin; beni affet.", kaynak = "Tirmizî, Daavât 84 (3513)"),
            Item("Faydasız ilimden sığınma", okunus = "Allâhümme innî e'ûzü bike min ilmin lâ yenfa', ve min kalbin lâ yahşa', ve min nefsin lâ teşba', ve min da'vetin lâ yüstecâbü lehâ.",
                anlam = "Allah'ım! Fayda vermeyen ilimden, huşû duymayan kalpten, doymayan nefisten ve kabul olunmayan duadan sana sığınırım.", kaynak = "Müslim, Zikir 73 (2722)"),
            Item("Hz. Âdem'in duası", okunus = "Rabbenâ zalemnâ enfüsenâ ve in lem tağfir lenâ ve terhamnâ le-nekûnenne mine'l-hâsirîn.",
                anlam = "Rabbimiz! Biz kendimize zulmettik. Bizi bağışlamaz ve bize merhamet etmezsen mutlaka kaybedenlerden oluruz.", kaynak = "A'râf 7:23"),
            Item("Hz. Mûsâ'nın duası", okunus = "Rabbi'şrah lî sadrî, ve yessir lî emrî, vahlul ukdeten min lisânî, yefkahû kavlî.",
                anlam = "Rabbim! Göğsümü genişlet, işimi kolaylaştır, dilimden düğümü çöz ki sözümü anlasınlar.", kaynak = "Tâhâ 20:25-28"),
            Item("Aile için", okunus = "Rabbenâ heb lenâ min ezvâcinâ ve zürriyyâtinâ kurrate a'yün, vec'alnâ li'l-müttekîne imâmâ.",
                anlam = "Rabbimiz! Eşlerimizi ve çocuklarımızı bize göz aydınlığı kıl ve bizi takva sahiplerine önder eyle.", kaynak = "Furkân 25:74"),
            Item("İlim için", okunus = "Rabbi zidnî ilmâ.", anlam = "Rabbim! İlmimi artır.", kaynak = "Tâhâ 20:114"),
        )),
    )

    // ================================================================ MÜBAREK ZAMANLAR (hicri ay 0: Muharrem … 11: Zilhicce)

    class Zaman(val ay: Int, val gun: Int, val ad: String, val not: String, val kaynak: String, val gece: Boolean = false,
                /** Ayrıntı: Peygamberimiz ne yapardı, yapılacaklar, dua, dikkat, "Plana ekle" eylemi */
                val ne: String = "", val neKaynak: String = "", val yap: List<String> = emptyList(),
                val dua: String = "", val duaKaynak: String = "", val dikkat: String = "", val plan: String = "", val planAd: String = "")

    val ZAMAN = listOf(
        Zaman(0, 1, "Muharrem ve hicri yılbaşı", "Hicret'i ve yeni yılı muhasebeyle karşıla.", "",
            ne = "Ramazan'dan sonra en faziletli oruç, Allah'ın ayı Muharrem'de tutulan oruçtur.", neKaynak = "Müslim, Sıyâm 202 (1163)",
            yap = listOf("Geçen yılın muhasebesi: neyi bıraktım, neyi kazandım", "Bu ay haftada iki gün oruç", "Aşûre orucu: 9 ve 10 Muharrem"),
            plan = "oruc2", planAd = "Bu hafta 2 gün oruç hedefi"),
        Zaman(0, 9, "Aşûre orucu (9-10 Muharrem)", "Peygamberimiz Aşûre orucunun geçmiş bir yılın günahlarına kefaret olmasını umduğunu söylemiş, bir öncesindeki günü de tutmayı istemiştir.", "Müslim, Sıyâm 196 (1162); Müslim, Sıyâm 134 (1134)"),
        Zaman(2, 12, "Mevlid Kandili", "Peygamberimizin doğumunun yıldönümü. Siyerini okumak ve salavat getirmek güzeldir; bu geceye has bir ibadet şekli bildirilmemiştir.", "", gece = true),
        Zaman(6, 1, "Üç aylar başlıyor (Recep)", "Recep, Şaban ve Ramazan. Ramazan'a hazırlık: kaza orucu, Kur'an programı.", "",
            ne = "Recep, haram aylardan biridir. Bu aylarda kendinize zulmetmeyin: günahtan sakınmak ve salih amel daha da önemlidir.", neKaynak = "Tevbe 9:36; Buhârî, Bedü'l-halk 2",
            yap = listOf("Kaza orucun varsa şimdiden başla", "Kur'an programını kur: Ramazan'a kadar günlük sayfanı artır", "Tövbe ve istiğfarı çoğalt", "Kırgınlıkları ve kul hakkını gider"),
            dua = "Allâhümme e'innî alâ zikrike ve şükrike ve husni ibâdetik. (Allah'ım! Seni anmak, sana şükretmek ve sana güzelce ibadet etmek için bana yardım et.)", duaKaynak = "Ebû Dâvûd, Vitir 26",
            dikkat = "Recep'e özel oruç ve namaz rivayetlerinin çoğu zayıftır; Regaib namazı rivayeti uydurma kabul edilir. Bu ayda her zamanki nafile ibadetler yapılır.",
            plan = "kuran5", planAd = "Ramazan'a hazırlık: haftada 5 gün Kur'an"),
        Zaman(6, 27, "Miraç Kandili", "İsrâ ve Miraç'ın yıldönümü; beş vakit namaz bu gecede farz kılınmıştır. Bu geceye has bir ibadet şekli bildirilmemiştir.", "İsrâ 17:1; Buhârî, Salât 1", gece = true),
        Zaman(7, 1, "Şaban", "Peygamberimiz Ramazan dışında en çok Şaban ayında oruç tutardı.", "Buhârî, Savm 52; Müslim, Sıyâm 176",
            ne = "Ramazan dışında en çok Şaban'da oruç tutardı. \"Bu, Recep ile Ramazan arasında insanların gafil olduğu, amellerin Allah'a yükseltildiği bir aydır; amelimin oruçluyken yükseltilmesini isterim\" buyurdu.", neKaynak = "Buhârî, Savm 52; Nesâî, Sıyâm 70",
            yap = listOf("Haftada iki gün oruç (pazartesi-perşembe)", "Kaza orucunu Ramazan'dan önce bitir", "Kur'an'ı her gün biraz daha artır"),
            dua = "Allâhümme innî es'elüke'l-hüdâ ve't-tükâ ve'l-afâfe ve'l-ğınâ. (Allah'ım! Senden hidayet, takva, iffet ve gönül zenginliği isterim.)", duaKaynak = "Müslim, Zikir 72",
            plan = "oruc2", planAd = "Bu hafta 2 gün oruç hedefi"),
        Zaman(7, 15, "Berat Kandili", "Bu geceyle ilgili rivayetlerin bir kısmı zayıftır ve âlimler farklı görüştedir. Genel olarak dua, istiğfar ve gece ibadeti.", "", gece = true),
        Zaman(8, 1, "Ramazan", "Oruç, teravih, Kur'an ve infak ayı. Ahiret Yolum'da Ramazan kartı açılır.", "Bakara 2:183-185",
            ne = "Ramazan'da Cebrâil ile Kur'an'ı karşılıklı okurdu; cömertliği esen rüzgârdan daha fazla olurdu. Son on günde itikâfa girer, gecelerini ihya eder, ailesini uyandırırdı.", neKaynak = "Buhârî, Bed'ü'l-vahy 5; Buhârî, Leyletü'l-Kadr 5; Müslim, İ'tikâf 7",
            yap = listOf("Sahur yap: sahurda bereket vardır (Buhârî, Savm 20)", "Teravih", "Hatim: günde 20 sayfa", "Her gün bir infak, bir iftar ikramı", "Son on gecede gece ibadeti; imkânın varsa itikâf"),
            dua = "Zehebe'z-zameü ve'btelleti'l-urûku ve sebete'l-ecru inşâallah. (Susuzluk gitti, damarlar ıslandı, inşallah ecir de sabit oldu.) İftarda.", duaKaynak = "Ebû Dâvûd, Savm 22",
            plan = "ramazan", planAd = "Ramazan boyunca günde 20 sayfa"),
        Zaman(8, 21, "Ramazan'ın son on gecesi", "Kadir gecesini son on gecenin tek gecelerinde arayın. Dua: \"Allâhümme inneke afüvvün tühibbü'l-afve fa'fu annî.\"", "Buhârî, Leyletü'l-Kadr 3; Tirmizî, Daavât 84"),
        Zaman(8, 27, "Kadir Gecesi (27. gece)", "Bin aydan hayırlı gece. Türkiye'de 27. gece ihya edilir; son on gecenin hepsini değerlendirmek daha temkinlidir.", "Kadr 97:1-5", gece = true),
        Zaman(9, 1, "Ramazan Bayramı", "Fıtır sadakası bayram namazından önce verilir. Bayram günü oruç tutulmaz.", "Buhârî, Zekât 76"),
        Zaman(9, 2, "Şevval'in altı günü", "Ramazan'dan sonra Şevval'den altı gün oruç tutan, bütün yılı oruçlu geçirmiş gibidir.", "Müslim, Sıyâm 204 (1164)"),
        Zaman(11, 1, "Zilhicce'nin ilk on günü", "Allah katında bu on günde yapılan salih amelden daha sevimli amel yoktur.", "Buhârî, İydeyn 11 (969)",
            ne = "Bu günlerde tekbir, tehlil ve tahmidi çoğaltmayı tavsiye etti; sahabe çarşıya çıkıp tekbir getirir, insanlar da onlarla tekbir getirirdi.", neKaynak = "Ahmed b. Hanbel, Müsned; Buhârî, İydeyn 11 (talik)",
            yap = listOf("Tekbir, tehlil, tahmid: Allâhu ekber, lâ ilâhe illallâh, elhamdülillâh", "İlk dokuz gün oruç; hiç değilse Arefe", "Kurban kesecek olan, Zilhicce girince saçını ve tırnağını kesmez (Müslim, Edâhî 39)", "İnfak ve kurban"),
            dua = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü ve hüve alâ külli şey'in kadîr. (Arefe günü söylenen en hayırlı söz)", duaKaynak = "Tirmizî, Daavât 122",
            plan = "tekbir", planAd = "Zikre tekbir-tehlil ekle (100)"),
        Zaman(11, 9, "Arefe günü", "Arefe orucunun geçmiş ve gelecek bir yılın günahlarına kefaret olmasını umarım. Teşrik tekbirleri arefe sabahından bayramın dördüncü günü ikindisine kadar her farzdan sonra.", "Müslim, Sıyâm 196 (1162)"),
        Zaman(11, 10, "Kurban Bayramı", "Kurban kesmek; bayram günlerinde oruç tutulmaz.", "Kevser 108:2"),
    )

    /** Bugünden itibaren gün sayısı içindeki mübarek zamanlar: (kaç gün sonra, zaman) */
    fun yaklasan(gunler: Int = 3): List<Pair<Int, Zaman>> {
        val out = ArrayList<Pair<Int, Zaman>>()
        for (off in 0..gunler) {
            val (d, m, _) = Yol.hijri(off)
            ZAMAN.filter { it.ay == m && it.gun == d }.forEach { out += off to it }
        }
        return out
    }

    // ================================================================ GÜNÜN HADİSİ: dünya ve ahiret

    /** (metin, kaynak) */
    val AHIRET_HADIS = listOf(
        "Dünyada bir garip ya da bir yolcu gibi ol." to "Buhârî, Rikâk 3 (6416)",
        "Ben dünyada bir ağacın altında gölgelenip sonra onu bırakıp giden bir yolcu gibiyim." to "Tirmizî, Zühd 44 (2377)",
        "Dünya müminin zindanı, kâfirin cennetidir." to "Müslim, Zühd 1 (2956)",
        "Dünya ahirete göre, birinizin parmağını denize daldırıp çıkarması gibidir; bakın parmağı ne kadar suyla döner." to "Müslim, Cennet 55 (2858)",
        "Dünyanın Allah katında bir sivrisineğin kanadı kadar değeri olsaydı, kâfire ondan bir yudum su içirmezdi." to "Tirmizî, Zühd 13 (2320)",
        "Zenginlik mal çokluğu değildir; asıl zenginlik gönül zenginliğidir." to "Buhârî, Rikâk 15; Müslim, Zekât 120",
        "Âdemoğlu 'malım, malım' der. Senin malından sana kalan; yiyip tükettiğin, giyip eskittiğin ya da sadaka olarak verip ahirete gönderdiğindir." to "Müslim, Zühd 3 (2958)",
        "Ölüyü üç şey takip eder: ailesi, malı ve ameli. İkisi geri döner, biri onunla kalır: ameli." to "Buhârî, Rikâk 42; Müslim, Zühd 5",
        "İki nimet vardır ki insanların çoğu onlarda aldanmıştır: sağlık ve boş vakit." to "Buhârî, Rikâk 1 (6412)",
        "Beş şey gelmeden önce beş şeyin kıymetini bil: ihtiyarlıktan önce gençliğin, hastalıktan önce sağlığın, fakirlikten önce zenginliğin, meşguliyetten önce boş vaktin, ölümden önce hayatın." to "Hâkim, Müstedrek",
        "Kıyamet günü kul şu dört şeyden sorulmadıkça yerinden ayrılamaz: ömrünü nerede tükettiği, ilmiyle ne yaptığı, malını nereden kazanıp nereye harcadığı, bedenini nerede yıprattığı." to "Tirmizî, Kıyâmet 1 (2417)",
        "Akıllı kişi nefsini hesaba çeken ve ölümden sonrası için çalışandır; âciz ise nefsini arzularına uyduran, sonra da Allah'tan temennilerde bulunandır." to "Tirmizî, Kıyâmet 25 (2459)",
        "Lezzetleri yok edeni, yani ölümü çokça anın." to "Tirmizî, Zühd 4 (2307)",
        "Kim ahireti dert edinirse Allah zenginliği kalbine koyar, işlerini toplar, dünya da ona boyun eğerek gelir. Kim dünyayı dert edinirse Allah fakirliği gözlerinin önüne koyar, işlerini dağıtır; dünyadan da ancak kendisine yazılan gelir." to "Tirmizî, Kıyâmet 30 (2465)",
        "Sizin için fakirlikten korkmuyorum; dünyanın sizden öncekilere açıldığı gibi size de açılmasından, onlar gibi onda yarışmanızdan ve onları helak ettiği gibi sizi de helak etmesinden korkuyorum." to "Buhârî, Rikâk 7; Müslim, Zühd 6",
        "Dünya tatlı ve yeşildir. Allah sizi ona halef kılıp nasıl amel edeceğinize bakacaktır." to "Müslim, Zikir 99 (2742)",
        "Koyun sürüsüne salınan iki aç kurt, kişinin mala ve makama düşkünlüğünün dinine verdiği zarardan daha zararlı değildir." to "Tirmizî, Zühd 43 (2376)",
        "Dünyaya karşı zâhid ol ki Allah seni sevsin; insanların elindekine karşı zâhid ol ki insanlar seni sevsin." to "İbn Mâce, Zühd 1 (4102)",
        "Sizden kim sabaha bedeni sağlıklı, evinde güven içinde ve günlük yiyeceği yanında olarak çıkarsa, sanki dünya ona verilmiş gibidir." to "Tirmizî, Zühd 34 (2346)",
        "Sizden aşağıdakine bakın, üstünüzdekine bakmayın; bu, Allah'ın size verdiği nimeti küçümsememeniz için daha uygundur." to "Müslim, Zühd 9 (2963)",
        "Cennet hoşa gitmeyen şeylerle, cehennem ise nefsin arzularıyla kuşatılmıştır." to "Buhârî, Rikâk 28; Müslim, Cennet 1",
        "Allah sizin suretlerinize ve mallarınıza bakmaz; kalplerinize ve amellerinize bakar." to "Müslim, Birr 34 (2564)",
        "Kim Allah'a kavuşmayı severse, Allah da ona kavuşmayı sever." to "Buhârî, Rikâk 41; Müslim, Zikir 14",
        "Kişi sevdiğiyle beraberdir." to "Buhârî, Edeb 96; Müslim, Birr 165",
        "Allah buyurdu: Salih kullarım için hiçbir gözün görmediği, hiçbir kulağın işitmediği, hiçbir insanın kalbinden geçmeyen nimetler hazırladım." to "Buhârî, Bed'ü'l-halk 8; Müslim, Cennet 2",
        "Müflis kimdir biliyor musunuz? Ümmetimden müflis, kıyamet günü namaz, oruç ve zekâtla gelir; fakat şuna sövmüş, buna iftira etmiş, şunun malını yemiştir. Onun iyilikleri hak sahiplerine verilir…" to "Müslim, Birr 59 (2581)",
        "Kıyamet kopmak üzereyken birinizin elinde bir fidan varsa, kopmadan önce onu dikebiliyorsa diksin." to "Ahmed b. Hanbel, Müsned",
        "Hiç kimse elinin emeğinden daha hayırlı bir yemek yememiştir." to "Buhârî, Büyû' 15 (2072)",
        "Bedeninin senin üzerinde hakkı vardır, gözünün senin üzerinde hakkı vardır, ailenin senin üzerinde hakkı vardır." to "Buhârî, Savm 55; Müslim, Sıyâm 182",
        "Kim bir müminin dünya sıkıntılarından bir sıkıntıyı giderirse, Allah da onun kıyamet günü sıkıntılarından bir sıkıntıyı giderir." to "Müslim, Zikir 38 (2699)",
        "Dünya hayatı ancak bir oyun ve eğlencedir. Ahiret yurdu ise sakınanlar için elbette daha hayırlıdır. Hâlâ akıl erdirmeyecek misiniz?" to "En'âm 6:32",
        "Allah'ın sana verdiği şeylerde ahiret yurdunu ara; dünyadan da nasibini unutma. Allah sana iyilik ettiği gibi sen de iyilik et." to "Kasas 28:77",
        "Mal ve oğullar dünya hayatının süsüdür; kalıcı olan salih ameller ise Rabbinin katında sevapça da daha hayırlıdır, ümit bağlamaya da daha layıktır." to "Kehf 18:46",
        "Her nefis ölümü tadacaktır. Ecirleriniz ancak kıyamet günü tam olarak verilecektir. Kim ateşten uzaklaştırılıp cennete sokulursa o kurtuluşa ermiştir. Dünya hayatı aldatıcı bir metadan başka bir şey değildir." to "Âl-i İmrân 3:185",
    )
}
