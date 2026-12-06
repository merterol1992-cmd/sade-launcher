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
        Section("Sabah ve akşam", "Sabah namazından sonra ve akşam vakti okunur. Okuduğunda işaretle.", listOf(
            Item("Seyyidü'l-istiğfâr", okunus = "Allâhümme ente rabbî, lâ ilâhe illâ ente, halaktenî ve ene abdük, ve ene alâ ahdike ve va'dike me'steta'tü. E'ûzü bike min şerri mâ sana'tü. Ebû'u leke bi-ni'metike aleyye ve ebû'u bi-zenbî, fağfirlî, fe innehû lâ yağfiru'z-zünûbe illâ ente.",
                anlam = "Allah'ım! Sen benim Rabbimsin, senden başka ilah yoktur. Beni sen yarattın, ben senin kulunum. Gücüm yettiğince sana verdiğim söz ve ahdin üzerindeyim. Yaptıklarımın şerrinden sana sığınırım. Bana verdiğin nimetleri ikrar eder, günahımı itiraf ederim. Beni bağışla; çünkü günahları ancak sen bağışlarsın.",
                kaynak = "Buhârî, Daavât 2 (6306): Gündüz yakînen inanarak söyleyip akşamdan önce ölen cennetliktir; gece söyleyip sabahtan önce ölen de öyle."),
            Item("Hiçbir şey zarar veremez (üç kez)", okunus = "Bismillâhillezî lâ yedurru mea'smihî şey'ün fi'l-ardı ve lâ fi's-semâi ve hüve's-semî'u'l-alîm.",
                anlam = "Adıyla birlikte yerde ve gökte hiçbir şeyin zarar veremeyeceği Allah'ın adıyla. O işitendir, bilendir.",
                kaynak = "Ebû Dâvûd, Edeb 101 (5088); Tirmizî, Daavât 13 (3388)"),
            Item("İhlâs, Felak, Nâs (üçer kez)", anlam = "Sabah ve akşam üçer kez okuyana her şeye karşı yeter.", kaynak = "Ebû Dâvûd, Edeb 101 (5082); Tirmizî, Daavât 117 (3575)"),
            Item("Âyetü'l-Kürsî", anlam = "Bakara 255. Yatarken okuyana sabaha kadar Allah'tan bir koruyucu olur.", kaynak = "Buhârî, Vekâle 10 (2311)", ayet = "2:255"),
            Item("Sübhânallâhi ve bihamdihî (yüz kez)", okunus = "Sübhânallâhi ve bihamdihî", anlam = "Allah'ı hamd ile tenzih ederim. Günde yüz kez söyleyenin günahları deniz köpüğü kadar da olsa silinir.", kaynak = "Buhârî, Daavât 65 (6405); Müslim, Zikir 28 (2691)"),
            Item("Tevhid (yüz kez)", okunus = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh, lehü'l-mülkü ve lehü'l-hamdü ve hüve alâ külli şey'in kadîr.",
                anlam = "Allah'tan başka ilah yoktur; O tektir, ortağı yoktur. Mülk O'nundur, hamd O'nadır. O her şeye kadirdir.",
                kaynak = "Buhârî, Daavât 64 (6403); Müslim, Zikir 28 (2691)"),
        )),
        Section("Peygamberimizin duaları", "Okuyunca uzun bas: kopyala ya da paylaş.", listOf(
            Item("En çok yaptığı dua", okunus = "Rabbenâ âtinâ fi'd-dünyâ haseneten ve fi'l-âhirati haseneten ve kınâ azâbe'n-nâr.",
                anlam = "Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.", kaynak = "Buhârî, Daavât 55 (6389); Müslim, Zikir 26"),
            Item("Hidayet ve takva", okunus = "Allâhümme innî es'elüke'l-hüdâ ve't-tükâ ve'l-afâfe ve'l-ğınâ.",
                anlam = "Allah'ım! Senden hidayet, takva, iffet ve gönül zenginliği isterim.", kaynak = "Müslim, Zikir 72 (2721)"),
            Item("Kalp sebatı", okunus = "Yâ mukallibe'l-kulûb, sebbit kalbî alâ dînik.",
                anlam = "Ey kalpleri çeviren Allah'ım! Kalbimi dinin üzere sabit kıl.", kaynak = "Tirmizî, Kader 7 (2140)"),
            Item("Zikir, şükür, güzel ibadet", okunus = "Allâhümme e'innî alâ zikrike ve şükrike ve husni ibâdetik.",
                anlam = "Allah'ım! Seni anmak, sana şükretmek ve sana güzelce ibadet etmek için bana yardım et.", kaynak = "Ebû Dâvûd, Vitir 26 (1522); Nesâî, Sehv 60"),
            Item("Af dilemek", okunus = "Allâhümme inneke afüvvün tühibbü'l-afve fa'fu annî.",
                anlam = "Allah'ım! Sen affedicisin, affetmeyi seversin; beni affet.", kaynak = "Tirmizî, Daavât 84 (3513): Kadir gecesi için öğretilen dua"),
            Item("Faydasız ilimden sığınma", okunus = "Allâhümme innî e'ûzü bike min ilmin lâ yenfa', ve min kalbin lâ yahşa', ve min nefsin lâ teşba', ve min da'vetin lâ yüstecâbü lehâ.",
                anlam = "Allah'ım! Fayda vermeyen ilimden, huşû duymayan kalpten, doymayan nefisten ve kabul olunmayan duadan sana sığınırım.", kaynak = "Müslim, Zikir 73 (2722)"),
            Item("Tasa ve üzüntüden sığınma", okunus = "Allâhümme innî e'ûzü bike mine'l-hemmi ve'l-hazen, ve'l-aczi ve'l-kesel, ve'l-buhli ve'l-cübn, ve dale'i'd-deyni ve ğalebeti'r-ricâl.",
                anlam = "Allah'ım! Tasadan ve üzüntüden, acizlikten ve tembellikten, cimrilikten ve korkaklıktan, borç yükünden ve insanların baskısından sana sığınırım.", kaynak = "Buhârî, Daavât 36 (6369)"),
        )),
        Section("Günlük dualar", "", listOf(
            Item("Uyumadan önce", okunus = "Bismike Allâhümme emûtü ve ahyâ.", anlam = "Allah'ım! Senin adınla ölür (uyur), senin adınla dirilirim (uyanırım).", kaynak = "Buhârî, Daavât 7 (6312)"),
            Item("Uyanınca", okunus = "Elhamdü lillâhillezî ahyânâ ba'de mâ emâtenâ ve ileyhi'n-nüşûr.", anlam = "Bizi öldürdükten (uyuttuktan) sonra dirilten Allah'a hamd olsun; dönüş O'nadır.", kaynak = "Buhârî, Daavât 7 (6312)"),
            Item("Evden çıkarken", okunus = "Bismillâh, tevekkeltü alallâh, lâ havle ve lâ kuvvete illâ billâh.", anlam = "Allah'ın adıyla. Allah'a tevekkül ettim. Güç ve kuvvet ancak Allah'tandır.", kaynak = "Ebû Dâvûd, Edeb 103 (5095); Tirmizî, Daavât 34 (3426)"),
            Item("Yemekten sonra", okunus = "Elhamdü lillâhillezî et'amenî hâzâ ve rezakanîhi min ğayri havlin minnî ve lâ kuvveh.", anlam = "Bana bu yemeği yediren ve benden bir güç ve kuvvet olmaksızın bunu bana rızık olarak veren Allah'a hamd olsun.", kaynak = "Ebû Dâvûd, Libâs 1 (4023); Tirmizî, Daavât 56 (3458)"),
            Item("Ezandan sonra", okunus = "Allâhümme rabbe hâzihi'd-da'veti't-tâmmeh, ve's-salâti'l-kâimeh, âti Muhammeden'il-vesîlete ve'l-fadîleh, veb'ashü makâmen mahmûdenillezî veadteh.",
                anlam = "Ey bu eksiksiz davetin ve kılınacak namazın Rabbi Allah'ım! Muhammed'e vesileyi ve fazileti ver; onu vaat ettiğin makam-ı mahmuda ulaştır.", kaynak = "Buhârî, Ezân 8 (614)"),
            Item("Sıkıntı anında", okunus = "Lâ ilâhe illâ ente sübhâneke innî küntü mine'z-zâlimîn.", anlam = "Senden başka ilah yoktur. Seni tenzih ederim. Ben gerçekten zalimlerden oldum. (Hz. Yûnus'un duası)", kaynak = "Enbiyâ 21:87; Tirmizî, Daavât 81 (3505)"),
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
}
