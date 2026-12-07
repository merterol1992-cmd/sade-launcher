package com.humam.sade

import org.json.JSONArray

/**
 * Unutulmuş sünnetler: günün akışına göre gruplanmış sünnet haritası.
 * Kişi "hayatımda var" diye işaretler; haftanın sünneti işaretlemedikleri arasından seçilir ve her gün hatırlatılır.
 * Fezâil için zayıf rivayetler de alınmıştır (uydurma olanlar alınmadı).
 */
object Sunnetler {
    val IHYA = "Kim İslam'da güzel bir çığır açarsa, onun sevabı ve ondan sonra onunla amel edenlerin sevabı kendisine yazılır." to "Müslim, Zekât 69 (1017)"

    val KATEGORI = listOf("Uyanınca ve sabah", "Abdest ve namaz", "Cuma", "Yemek ve içmek", "Giyim ve temizlik", "İnsanlarla", "Evde ve yolda", "Uyumadan önce", "Oruç ve zikir")

    /** (sünnet, nasıl, hadis, kaynak, kategori) */
    val LIST: List<List<String>> = listOf(
        // ---- Uyanınca ve sabah
        listOf("Uyanınca dua", "Uyanınca \"Elhamdü lillâhillezî ahyânâ ba'de mâ emâtenâ ve ileyhi'n-nüşûr\" de.", "Bizi öldürdükten sonra dirilten Allah'a hamd olsun; dönüş O'nadır.", "Buhârî, Daavât 7", "0"),
        listOf("Uyanınca yüzü elle silmek", "Uyanınca uykunun izini elinle yüzünden sil.", "Peygamberimiz uyanınca eliyle yüzünden uykunun izini silerdi.", "Buhârî, Vudû 37; Müslim, Müsâfirîn 182", "0"),
        listOf("Uyanınca misvak", "Uyanınca ağzını misvakla ya da fırçayla temizle.", "Peygamberimiz gece kalktığında ağzını misvakla temizlerdi.", "Buhârî, Vudû 73; Müslim, Tahâret 46", "0"),
        listOf("Ellerini yıkamadan kaba sokmamak", "Uyanınca ellerini üç kez yıkamadan bir kaba daldırma.", "Biriniz uykusundan uyanınca elini üç kez yıkamadan kaba daldırmasın; eli gece nerede kaldı bilemez.", "Buhârî, Vudû 26; Müslim, Tahâret 87", "0"),
        listOf("Âl-i İmrân'ın son ayetleri", "Gece ya da sabah kalkınca Âl-i İmrân 190-200'ü oku.", "Peygamberimiz gece kalkınca gökyüzüne bakar, Âl-i İmrân sûresinin son on ayetini okurdu.", "Buhârî, Vudû 37; Müslim, Müsâfirîn 182", "0"),
        listOf("Sabah sünnetinden sonra uzanmak", "Sabahın sünnetini kıldıktan sonra sağ tarafına kısa bir süre uzan.", "Peygamberimiz sabah namazının iki rekât sünnetini kılınca sağ tarafı üzerine uzanırdı.", "Buhârî, Teheccüd 23", "0"),
        listOf("Sabah namazından sonra oturmak", "Sabah namazından sonra güneş yükselene kadar yerinde zikirle otur.", "Peygamberimiz sabah namazını kıldığı yerde güneş iyice yükselene kadar otururdu.", "Müslim, Mesâcid 287 (670)", "0"),
        listOf("Sabah zikirleri", "Sabah \"Asbahnâ ve asbaha'l-mülkü lillâh…\" ve diğer sabah zikirleri.", "Peygamberimiz sabaha ve akşama bu zikirlerle girerdi.", "Müslim, Zikir 75; Ebû Dâvûd, Edeb 101", "0"),
        listOf("Kuşluk namazı", "Güneş yükseldikten sonra en az iki rekât.", "Her birinizin eklemleri için sadaka gerekir… Kuşluk vakti kılınan iki rekât bunların hepsine yeter.", "Müslim, Müsâfirîn 84 (720)", "0"),

        // ---- Abdest ve namaz
        listOf("Abdeste besmeleyle başlamak", "Abdest alırken \"Bismillâh\" de.", "Allah'ın adını anmayanın abdesti (kâmil) olmaz.", "Ebû Dâvûd, Tahâret 48; Tirmizî, Tahâret 20", "1"),
        listOf("Sağdan başlamak", "Abdestte, giyinmede, her güzel işte sağdan başla.", "Peygamberimiz ayakkabı giymede, taranmada, temizlikte ve bütün işlerinde sağdan başlamayı severdi.", "Buhârî, Vudû 31; Müslim, Tahâret 67", "1"),
        listOf("Parmak aralarını ovmak", "Abdestte el ve ayak parmaklarının arasını ov.", "Abdesti tam al, parmak aralarını hilalle.", "Ebû Dâvûd, Tahâret 55; Tirmizî, Tahâret 30", "1"),
        listOf("Suyu az kullanmak", "Abdestte suyu israf etme; musluğu kıs.", "Peygamberimiz bir müd (yaklaşık bir avuç dolusu dört avuç) su ile abdest alırdı.", "Buhârî, Vudû 47; Müslim, Hayz 51", "1"),
        listOf("Abdestten sonra şehadet", "Abdest bitince \"Eşhedü en lâ ilâhe illallâh ve eşhedü enne Muhammeden abdühû ve rasûlüh\" de.", "Kim abdestini güzelce alıp şehadet getirirse cennetin sekiz kapısı ona açılır, dilediğinden girer.", "Müslim, Tahâret 17 (234)", "1"),
        listOf("Abdestten sonra iki rekât", "Abdest aldıktan sonra iki rekât namaz.", "Hz. Bilâl'in cennette ayak seslerinin duyulmasına vesile olan amel: abdest aldıkça kıldığı namaz.", "Buhârî, Teheccüd 17; Müslim, Fezâilü's-sahâbe 108", "1"),
        listOf("Misvak", "Namazlardan önce dişlerini misvakla temizle.", "Ümmetime zor gelmeseydi her namazda misvak kullanmalarını emrederdim.", "Buhârî, Cuma 8; Müslim, Tahâret 42", "1"),
        listOf("Ezanı tekrarlamak", "Ezanı duyunca müezzinin dediğini tekrarla, sonra salavat getir.", "Müezzini duyduğunuzda onun dediğinin benzerini söyleyin, sonra bana salavat getirin.", "Müslim, Salât 11 (384)", "1"),
        listOf("Ezandan sonra vesile duası", "Ezandan sonra \"Allâhümme rabbe hâzihi'd-da'veti't-tâmmeh…\" duasını oku.", "Ezanı duyunca bu duayı okuyana kıyamet günü şefaatim helal olur.", "Buhârî, Ezân 8 (614)", "1"),
        listOf("Mescide girerken dua", "Sağ ayakla gir, \"Allâhümme'ftah lî ebvâbe rahmetik\" de; çıkarken sol ayakla, \"Allâhümme innî es'elüke min fadlik\".", "Biriniz mescide girince 'Allah'ım bana rahmet kapılarını aç', çıkınca 'Allah'ım senden lütfunu isterim' desin.", "Müslim, Müsâfirîn 68 (713)", "1"),
        listOf("Mescide girince iki rekât", "Camiye girince oturmadan iki rekât.", "Biriniz mescide girdiğinde oturmadan önce iki rekât namaz kılsın.", "Buhârî, Salât 60; Müslim, Müsâfirîn 69", "1"),
        listOf("İlk safta durmak", "Namaza erken git, ön safı doldur.", "İnsanlar ezanda ve ilk safta ne (sevap) olduğunu bilselerdi, kura çekmekten başka yol bulamasalar kura çekerlerdi.", "Buhârî, Ezân 9; Müslim, Salât 129", "1"),
        listOf("Safları sık ve düz tutmak", "Cemaatte omuz omuza, düz saf ol.", "Saflarınızı düzeltin; safları düzeltmek namazın tamamlanmasındandır.", "Buhârî, Ezân 74; Müslim, Salât 124", "1"),
        listOf("Sütre", "Yalnız kılarken önüne bir engel koy.", "Biriniz namaz kılacağı zaman önüne bir sütre koysun ve ona yaklaşsın.", "Ebû Dâvûd, Salât 107; Buhârî, Salât 90", "1"),
        listOf("Namazdan sonra istiğfar", "Selamdan sonra üç kez \"Estağfirullah\", sonra \"Allâhümme ente's-selâm…\".", "Peygamberimiz namazdan çıkınca üç kez istiğfar eder, sonra 'Allâhümme ente's-selâm ve minke's-selâm tebârekte yâ ze'l-celâli ve'l-ikrâm' derdi.", "Müslim, Mesâcid 135 (591)", "1"),
        listOf("Tesbihat", "Her namazdan sonra 33 sübhânallah, 33 elhamdülillah, 33 Allâhu ekber.", "Bunu söyleyenin günahları deniz köpüğü kadar da olsa bağışlanır.", "Müslim, Mesâcid 146 (597)", "1"),
        listOf("Namazdan sonra Âyetü'l-Kürsî", "Her farzdan sonra Âyetü'l-Kürsî'yi oku.", "Her farz namazın ardından Âyetü'l-Kürsî'yi okuyanla cennet arasında ölümden başka engel kalmaz.", "Nesâî, es-Sünenü'l-kübrâ", "1"),
        listOf("Nafileleri evde kılmak", "Sünnet ve nafileleri evinde kıl.", "Ey insanlar, evlerinizde namaz kılın; farz dışında kişinin en faziletli namazı evinde kıldığıdır.", "Buhârî, Ezân 81; Müslim, Müsâfirîn 213", "1"),
        listOf("Gece namazı", "Haftada bir iki gece, yatsıdan sonra ya da sabaha karşı iki rekât.", "Farzdan sonra en faziletli namaz gece namazıdır.", "Müslim, Sıyâm 202 (1163)", "1"),
        listOf("Vitri gecenin sonuna bırakmak", "Uyanacağından eminsen vitri gecenin sonunda kıl.", "Gecenin sonunda kalkamayacağından korkan, vitri gecenin başında kılsın; kalkacağını uman sonunda kılsın.", "Müslim, Müsâfirîn 162 (755)", "1"),

        // ---- Cuma
        listOf("Cuma hazırlığı", "Cuma günü gusül, misvak ve güzel koku.", "Cuma günü gusül her ergene gereklidir; misvak kullanması ve bulabildiği güzel kokuyu sürünmesi de.", "Buhârî, Cuma 3; Müslim, Cuma 7", "2"),
        listOf("Cumaya erken gitmek", "Cumaya ezandan önce git.", "Cuma günü ilk saatte giden bir deve, ikinci saatte giden bir sığır kurban etmiş gibidir…", "Buhârî, Cuma 4; Müslim, Cuma 10", "2"),
        listOf("Cuma günü Kehf", "Cuma günü Kehf sûresini oku.", "Kim cuma günü Kehf sûresini okursa iki cuma arası onun için bir nur olur.", "Hâkim, Müstedrek; Beyhakî", "2"),
        listOf("Cuma günü salavat", "Cuma günü salavatı çoğalt.", "Günlerinizin en faziletlisi cumadır; o gün bana çokça salavat getirin, salavatınız bana arz olunur.", "Ebû Dâvûd, Salât 201 (1047)", "2"),
        listOf("Cumadaki saatte dua", "Cuma günü ikindiden sonra akşama kadar dua et.", "Cuma gününde bir saat vardır ki Müslüman kul o saatte Allah'tan bir hayır isterse Allah onu verir.", "Buhârî, Cuma 37; Müslim, Cuma 13", "2"),

        // ---- Yemek ve içmek
        listOf("Besmeleyle, sağ elle, önünden yemek", "Her yemekte üçünü birden.", "Allah'ın adını an, sağ elinle ye, önünden ye.", "Buhârî, Et'ime 2; Müslim, Eşribe 108", "3"),
        listOf("Unutunca besmele", "Başta unuttuysan \"Bismillâhi evvelehû ve âhirah\" de.", "Biriniz yemeğe başlarken Allah'ın adını anmayı unutursa 'Bismillâhi evvelehû ve âhirah' desin.", "Ebû Dâvûd, Et'ime 15; Tirmizî, Et'ime 47", "3"),
        listOf("Yemekten sonra hamd", "Her yemek ve içecekten sonra \"Elhamdülillah\".", "Allah, kulunun bir lokma yiyip hamd etmesinden, bir yudum içip hamd etmesinden razı olur.", "Müslim, Zikir 89 (2734)", "3"),
        listOf("Yemeği ayıplamamak", "Beğenmediğin yemeği eleştirme; istersen yeme.", "Peygamberimiz hiçbir yemeği ayıplamazdı; canı isterse yer, istemezse bırakırdı.", "Buhârî, Et'ime 21; Müslim, Eşribe 187", "3"),
        listOf("Parmakları ve tabağı temizlemek", "Yemekten sonra parmaklarını yala, tabağı sıyır.", "Bereketin yemeğin hangi kısmında olduğunu bilemezsiniz.", "Müslim, Eşribe 133-136", "3"),
        listOf("Düşen lokmayı almak", "Yere düşen lokmayı temizleyip ye, şeytana bırakma.", "Birinizin lokması düşerse onu alsın, üzerindeki eziyeti gidersin ve yesin.", "Müslim, Eşribe 134 (2033)", "3"),
        listOf("Oturarak içmek", "Suyu oturarak, besmeleyle iç.", "Hiçbiriniz ayakta su içmesin.", "Müslim, Eşribe 116 (2026)", "3"),
        listOf("Üç nefeste içmek", "Suyu üç yudumda, kaptan ağzını ayırarak iç.", "Peygamberimiz içerken üç kez nefes alırdı.", "Buhârî, Eşribe 26; Müslim, Eşribe 123", "3"),
        listOf("Kaba üflememek", "İçeceğe ya da yemeğe üfleme, kaba nefes verme.", "Biriniz bir şey içerken kabın içine nefes vermesin.", "Buhârî, Vudû 18; Müslim, Tahâret 65", "3"),
        listOf("Birlikte yemek", "Yemeği ailece, toplu ye.", "Yemeğinizi toplu yiyin ve Allah'ın adını anın; yemeğiniz bereketli olur.", "Ebû Dâvûd, Et'ime 14 (3764)", "3"),
        listOf("Midenin üçte biri", "Doymadan kalk: üçte bir yemek, üçte bir su, üçte bir nefes.", "Âdemoğlu mideden daha kötü bir kap doldurmamıştır… Üçte biri yemeğe, üçte biri suya, üçte biri nefese.", "Tirmizî, Zühd 47 (2380)", "3"),
        listOf("Sağ elle almak ve vermek", "Bir şey alıp verirken sağ elini kullan.", "Biriniz sağ eliyle yesin, sağ eliyle içsin, sağ eliyle alsın ve versin.", "İbn Mâce, Et'ime 7", "3"),
        listOf("Davete icabet", "Yemeğe davet edildiğinde, engelin yoksa git.", "Biriniz davet edilince icabet etsin.", "Buhârî, Nikâh 71; Müslim, Nikâh 96", "3"),
        listOf("Ev sahibine dua", "Misafir olduğunda ev sahibine \"Allâhümme bârik lehüm fîmâ razaktehüm, vağfir lehüm verhamhüm\" de.", "Allah'ım, onlara verdiğin rızkı bereketli kıl, onları bağışla ve onlara merhamet et.", "Müslim, Eşribe 146 (2042)", "3"),
        listOf("Komşuya ikram", "Yemeğinden komşuna da ayır.", "Çorba pişirdiğinde suyunu çoğalt ve komşularını gözet.", "Müslim, Birr 142 (2625)", "3"),

        // ---- Giyim ve temizlik
        listOf("Ayakkabıyı sağdan giymek", "Giyerken sağdan, çıkarırken soldan başla.", "Biriniz ayakkabı giyince sağdan başlasın, çıkarınca soldan başlasın.", "Buhârî, Libâs 39; Müslim, Libâs 67", "4"),
        listOf("Yeni elbise duası", "Yeni bir şey giyince \"Elhamdü lillâhillezî kesânî hâzâ ve rezakanîhi min ğayri havlin minnî ve lâ kuvveh\".", "Bunu söyleyenin geçmiş günahları bağışlanır.", "Ebû Dâvûd, Libâs 1 (4023)", "4"),
        listOf("Beyaz giymek", "Temiz, sade, tercihen beyaz giyin.", "Elbiselerinizin beyazını giyin; o, elbiselerinizin en hayırlısıdır.", "Tirmizî, Cenâiz 18; Ebû Dâvûd, Libâs 13", "4"),
        listOf("Güzel koku", "Güzel koku sürün; sana ikram edilen kokuyu geri çevirme.", "Kendisine güzel koku ikram edilen onu geri çevirmesin.", "Müslim, Elfâz 20 (2253)", "4"),
        listOf("Saç ve sakal bakımı", "Saçını, sakalını temiz ve düzgün tut.", "Saçı olan ona ikram etsin (bakımını yapsın).", "Ebû Dâvûd, Tereccül 3 (4163)", "4"),
        listOf("Fıtrat sünnetleri", "Tırnak kesmek, bıyığı kısaltmak, koltuk altı ve etek temizliği; kırk günü geçirmeden.", "Beş şey fıtrattandır: sünnet olmak, etek tıraşı, bıyığı kısaltmak, tırnak kesmek, koltuk altını temizlemek.", "Buhârî, Libâs 63; Müslim, Tahâret 49", "4"),
        listOf("Tuvalete girerken dua", "Sol ayakla gir, \"Allâhümme innî e'ûzü bike mine'l-hubsi ve'l-habâis\" de.", "Peygamberimiz tuvalete girerken bu duayı okurdu: Allah'ım, erkek ve dişi şeytanlardan sana sığınırım.", "Buhârî, Vudû 9; Müslim, Hayz 122", "4"),
        listOf("Tuvaletten çıkınca", "Sağ ayakla çık, \"Ğufrâneke\" de.", "Peygamberimiz tuvaletten çıkınca 'Ğufrâneke (bağışlamanı dilerim)' derdi.", "Tirmizî, Tahâret 5; Ebû Dâvûd, Tahâret 17", "4"),
        listOf("Aynaya bakınca dua", "Aynaya bakınca \"Allâhümme kemâ hassente halkî fe hassin hulukî\".", "Allah'ım, yaratılışımı güzel yaptığın gibi ahlakımı da güzelleştir.", "Ahmed b. Hanbel, Müsned", "4"),
        listOf("Hapşırırken ağzı kapatmak", "Hapşırırken elinle ya da mendille ağzını kapat, sesini kıs.", "Peygamberimiz hapşırınca elini ya da elbisesini ağzına koyar, sesini kısardı.", "Ebû Dâvûd, Edeb 98; Tirmizî, Edeb 6", "4"),
        listOf("Esnemeyi bastırmak", "Esnerken elini ağzına koy, mümkün olduğunca bastır.", "Biriniz esneyince elini ağzına koysun.", "Müslim, Zühd 57 (2995)", "4"),

        // ---- İnsanlarla
        listOf("Selamı yaymak", "Tanıdığın tanımadığın herkese önce sen selam ver.", "Size bir şey söyleyeyim mi, yaptığınızda birbirinizi seversiniz: Aranızda selamı yayın.", "Müslim, Îmân 93 (54)", "5"),
        listOf("Selamda önce davranmak", "Karşılaştığında ilk selamı sen ver.", "İnsanların Allah'a en yakın olanı, selamı önce verendir.", "Ebû Dâvûd, Edeb 133 (5197)", "5"),
        listOf("Musafaha", "Karşılaşınca tokalaş.", "İki Müslüman karşılaşıp tokalaşırsa, ayrılmadan önce bağışlanırlar.", "Ebû Dâvûd, Edeb 153; Tirmizî, İsti'zân 31", "5"),
        listOf("Gülümsemek", "Kardeşlerine güler yüzle karşılık ver.", "Kardeşinin yüzüne gülümsemen senin için sadakadır.", "Tirmizî, Birr 36 (1956)", "5"),
        listOf("Hapşırana dua", "Hapşırıp \"Elhamdülillah\" diyene \"Yerhamükellah\" de; o da \"Yehdîkümullah\" desin.", "Biriniz hapşırınca Elhamdülillah desin; kardeşi Yerhamükellah desin; o da Yehdîkümullâhu ve yuslihu bâleküm desin.", "Buhârî, Edeb 126 (6224)", "5"),
        listOf("Seni Allah için seviyorum", "Sevdiğin kardeşine bunu söyle.", "Biriniz kardeşini severse, onu sevdiğini kendisine bildirsin.", "Ebû Dâvûd, Edeb 122; Tirmizî, Zühd 54", "5"),
        listOf("Hasta ziyareti", "Bu hafta bir hastayı ziyaret et; \"Lâ be'se tahûrun inşâallah\" de.", "Hasta bir Müslüman kardeşini ziyaret eden, dönünceye kadar cennet bahçesindedir.", "Müslim, Birr 39; Buhârî, Merdâ 10", "5"),
        listOf("Cenazeye katılmak", "Bir cenaze namazına katıl, defne kadar eşlik et.", "Cenaze namazında bulunana bir kırat, defnedilene kadar bekleyene iki kırat sevap vardır; kırat Uhud dağı gibidir.", "Buhârî, Cenâiz 59; Müslim, Cenâiz 52", "5"),
        listOf("Hediyeleşmek", "Bu hafta birine küçük bir hediye ver.", "Hediyeleşin, birbirinizi seversiniz.", "Buhârî, el-Edebü'l-müfred 594", "5"),
        listOf("Kardeşine gıyabında dua", "Bugün birinin adını anarak, o bilmeden dua et.", "Kardeşine gıyabında dua eden kişiye melek: 'Sana da onun benzeri olsun' der.", "Müslim, Zikir 86 (2732)", "5"),
        listOf("Misafire ikram", "Misafirini güler yüzle karşıla ve ikram et.", "Allah'a ve ahiret gününe iman eden misafirine ikram etsin.", "Buhârî, Edeb 31; Müslim, Îmân 74", "5"),
        listOf("Hayır söylemek ya da susmak", "Konuşmadan önce düşün; hayır değilse sus.", "Allah'a ve ahiret gününe iman eden ya hayır söylesin ya da sussun.", "Buhârî, Edeb 31; Müslim, Îmân 74", "5"),
        listOf("Çocuklara selam ve şefkat", "Çocuklara selam ver, onları öp, sev.", "Peygamberimiz çocukların yanından geçerken onlara selam verirdi.", "Buhârî, İsti'zân 15; Müslim, Selâm 15", "5"),
        listOf("Ev işlerine yardım", "Ailene ev işlerinde yardım et.", "Peygamberimiz evde ailesinin hizmetinde olurdu; namaz vakti girince namaza çıkardı.", "Buhârî, Ezân 44 (676)", "5"),
        listOf("Öfkelenince", "Öfkelenince \"Eûzü billâhi mine'ş-şeytâni'r-racîm\" de; ayaktaysan otur, abdest al.", "Biriniz ayaktayken öfkelenirse otursun; öfkesi geçerse ne âlâ, geçmezse yatsın.", "Buhârî, Edeb 76; Ebû Dâvûd, Edeb 4", "5"),
        listOf("Meclis kefareti", "Bir sohbetten kalkarken \"Sübhânekellâhümme ve bi-hamdik, eşhedü en lâ ilâhe illâ ente, estağfiruke ve etûbü ileyk\".", "Bunu söyleyenin o mecliste geçen (boş sözleri) bağışlanır.", "Tirmizî, Daavât 39; Ebû Dâvûd, Edeb 27", "5"),
        listOf("Üç kez izin istemek", "Bir yere girerken izin iste; üç kez cevap gelmezse dön.", "İzin istemek üç defadır; izin verilirse girersin, verilmezse dönersin.", "Buhârî, İsti'zân 13; Müslim, Âdâb 33", "5"),

        // ---- Evde ve yolda
        listOf("Evden çıkarken dua", "\"Bismillâh, tevekkeltü alallâh, lâ havle ve lâ kuvvete illâ billâh.\"", "Bunu söyleyene: Hidayete erdin, korundun, sana yetildi denir.", "Ebû Dâvûd, Edeb 103; Tirmizî, Daavât 34", "6"),
        listOf("Eve girerken selam", "Eve girerken besmele çek, ev halkına selam ver; kimse yoksa kendine selam ver.", "Evlere girdiğiniz zaman Allah katından mübarek ve güzel bir dirlik dileği olarak kendinize selam verin.", "Nûr 24:61; Müslim, Eşribe 103", "6"),
        listOf("Araca binerken dua", "Araca binince \"Sübhânellezî sahhara lenâ hâzâ ve mâ künnâ lehû mukrinîn, ve innâ ilâ rabbinâ le-munkalibûn\".", "Peygamberimiz bineğine binince üç kez tekbir getirir, sonra bu ayeti okurdu.", "Müslim, Hac 425; Zuhruf 43:13-14", "6"),
        listOf("Yokuşta tekbir, inişte tesbih", "Yokuş çıkarken \"Allâhu ekber\", inerken \"Sübhânallah\" de.", "Yukarı çıkarken tekbir getirir, aşağı inerken tesbih ederdik.", "Buhârî, Cihâd 132 (2993)", "6"),
        listOf("Yoldan eziyeti kaldırmak", "Yolda insanlara zarar verecek bir şeyi kenara çek.", "Yoldan insanlara eziyet veren bir dalı kaldıran adam bu yüzden cennete girdi.", "Müslim, Birr 128; Buhârî, Mezâlim 28", "6"),
        listOf("Yağmur yağınca dua", "\"Allâhümme sayyiben nâfi'â\" (Allah'ım, faydalı bir yağmur kıl).", "Peygamberimiz yağmuru görünce böyle dua ederdi.", "Buhârî, İstiskâ 23 (1032)", "6"),
        listOf("Yeni ayı görünce dua", "Hilali görünce \"Allâhümme ehillehû aleynâ bi'l-yümni ve'l-îmân, ve's-selâmeti ve'l-İslâm, rabbî ve rabbüke'llâh\".", "Peygamberimiz yeni ayı görünce bu duayı okurdu.", "Tirmizî, Daavât 51 (3451)", "6"),
        listOf("Akşam kapıları kapatıp besmele", "Akşam olunca kapıyı besmeleyle kapat, kapları ört.", "Gece olunca kapıları Allah'ın adını anarak kapatın, kaplarınızı örtün.", "Buhârî, Eşribe 22; Müslim, Eşribe 96", "6"),

        // ---- Uyumadan önce
        listOf("Abdestli ve sağ tarafa yatmak", "Yatmadan önce abdest al, sağ tarafına yat.", "Yatağına gireceğin zaman namaz abdesti gibi abdest al, sonra sağ tarafına yat.", "Buhârî, Vudû 75; Müslim, Zikir 56", "7"),
        listOf("Yatağı silkelemek", "Yatağa girmeden önce yatağını silkele.", "Biriniz yatağına gelince onu silkelesin; arkasından üzerine ne geldiğini bilemez.", "Buhârî, Daavât 13; Müslim, Zikir 64", "7"),
        listOf("Üç kul ile meshetmek", "İhlâs, Felak ve Nâs'ı okuyup avuçlarına üfle, elinin yettiği kadar bedenini meshet; üç kez.", "Peygamberimiz her gece yatağına girince böyle yapardı.", "Buhârî, Fezâilü'l-Kur'ân 14 (5017)", "7"),
        listOf("Yatarken Âyetü'l-Kürsî", "Uyumadan önce Âyetü'l-Kürsî'yi oku.", "Yatağına girdiğinde Âyetü'l-Kürsî'yi oku; sabaha kadar Allah tarafından bir koruyucu seninle olur.", "Buhârî, Vekâle 10 (2311)", "7"),
        listOf("Bakara'nın son iki ayeti", "Gece Âmenerrasûlü oku.", "Kim gece Bakara sûresinin son iki ayetini okursa bunlar ona yeter.", "Buhârî, Fezâilü'l-Kur'ân 10; Müslim, Müsâfirîn 255", "7"),
        listOf("Mülk sûresi", "Yatmadan önce Mülk sûresini oku.", "Kur'an'da otuz ayetlik bir sûre vardır ki sahibine bağışlanıncaya kadar şefaat eder: Tebârekellezî biyedihi'l-mülk.", "Tirmizî, Fezâilü'l-Kur'ân 9; Ebû Dâvûd, Salât 327", "7"),
        listOf("Hz. Fâtıma tesbihi", "Yatarken 33 sübhânallah, 33 elhamdülillah, 34 Allâhu ekber.", "Bu, sizin için bir hizmetçiden daha hayırlıdır.", "Buhârî, Nafakât 7; Müslim, Zikir 80", "7"),
        listOf("Uyku duası", "\"Bismike Allâhümme emûtü ve ahyâ.\"", "Allah'ım! Senin adınla ölür (uyur), senin adınla dirilirim.", "Buhârî, Daavât 7", "7"),
        listOf("Yatsıdan sonra boş konuşmamak", "Yatsıdan sonra erken yat, gereksiz sohbeti bırak.", "Peygamberimiz yatsıdan önce uyumayı ve yatsıdan sonra sohbet etmeyi sevmezdi.", "Buhârî, Mevâkît 23 (568)", "7"),
        listOf("Kötü rüya görünce", "Sola üç kez hafifçe tükürüp şeytandan Allah'a sığın, yan değiştir, kimseye anlatma.", "Kötü rüya şeytandandır; görünce sola tükürsün, Allah'a sığınsın; o rüya ona zarar vermez.", "Buhârî, Ta'bîr 46; Müslim, Rüyâ 4", "7"),
        listOf("Kaylûle", "Öğle vakti kısa bir uyku (öğle uykusu).", "Kaylûle yapın; şeytanlar kaylûle yapmaz.", "Taberânî, el-Mu'cemü'l-evsat", "7"),

        // ---- Oruç ve zikir
        listOf("Pazartesi-perşembe orucu", "Haftada bu iki gün oruç tut.", "Ameller pazartesi ve perşembe günleri arz edilir; amelimin oruçluyken arz edilmesini isterim.", "Tirmizî, Savm 44 (747)", "8"),
        listOf("Eyyâm-ı bîz orucu", "Her hicri ayın 13, 14 ve 15'inde oruç.", "Her aydan üç gün oruç tutmak, bütün yılı oruçla geçirmek gibidir.", "Buhârî, Savm 56; Nesâî, Sıyâm 84", "8"),
        listOf("Sahur yapmak", "Oruç tutacaksan az da olsa sahur yap, geciktir.", "Sahur yapın; sahurda bereket vardır.", "Buhârî, Savm 20; Müslim, Sıyâm 45", "8"),
        listOf("Hurma ya da suyla iftar", "Orucunu hurmayla, yoksa suyla aç; vakit girince geciktirme.", "Biriniz oruç açacağı zaman hurma ile açsın; bulamazsa su ile açsın, çünkü o temizdir.", "Ebû Dâvûd, Savm 21; Tirmizî, Savm 10", "8"),
        listOf("Günde yüz istiğfar", "Gün içinde yüz kez \"Estağfirullah ve etûbü ileyh\".", "Ben günde yüz kez Allah'a tövbe ederim.", "Müslim, Zikir 42 (2702)", "8"),
        listOf("Salavatı çoğaltmak", "Gün içinde salavat getir.", "Kim bana bir salavat getirirse Allah ona on rahmet eder.", "Müslim, Salât 70 (408)", "8"),
        listOf("Lâ havle ve lâ kuvvete illâ billâh", "Gün içinde sık sık söyle.", "Bu söz cennet hazinelerinden bir hazinedir.", "Buhârî, Daavât 50; Müslim, Zikir 44", "8"),
        listOf("Yürürken, otururken zikir", "Dilini Allah'ın zikriyle ıslak tut.", "Dilin her an Allah'ın zikriyle ıslak olsun.", "Tirmizî, Daavât 4 (3375)", "8"),
        listOf("Kur'an'ı güzel sesle okumak", "Kur'an'ı tertil ile, sesini güzelleştirerek oku.", "Kur'an'ı seslerinizle güzelleştirin.", "Ebû Dâvûd, Vitir 20; Müzzemmil 73:4", "8"),
    )

    // ---------------------------------------------------------------- hayatımda var

    fun has(): MutableSet<String> = runCatching {
        val a = JSONArray(Yol.text("sunHas", "[]")); (0 until a.length()).map { a.getString(it) }.toMutableSet()
    }.getOrDefault(mutableSetOf())

    fun setHas(title: String, on: Boolean) {
        val h = has(); if (on) h += title else h -= title
        Yol.setText("sunHas", JSONArray(h.toList()).toString())
    }

    // ---------------------------------------------------------------- haftanın sünneti

    private fun weekKey(): Int { val c = java.util.Calendar.getInstance(); return c.get(java.util.Calendar.YEAR) * 100 + c.get(java.util.Calendar.WEEK_OF_YEAR) }

    /** Bu haftanın sünneti: hayatında olmayanlar arasından; hafta boyunca sabit */
    fun current(): List<String> {
        val wk = weekKey()
        val saved = Yol.text("sunWeek", "").split("|")
        if (saved.size == 2 && saved[0] == wk.toString()) LIST.firstOrNull { it[0] == saved[1] }?.let { return it }
        val h = has()
        val pool = LIST.filter { it[0] !in h }.ifEmpty { LIST }
        val pick = pool[Math.floorMod(wk * 7 + 3, pool.size)]
        Yol.setText("sunWeek", "$wk|${pick[0]}")
        return pick
    }

    fun setCurrent(title: String) = Yol.setText("sunWeek", "${weekKey()}|$title")

    /** Bu haftanın sünneti hayatına girdi: işaretle ve sıradakine geç */
    fun adopt() {
        val cur = current()
        setHas(cur[0], true)
        Yol.setText("sunWeek", "")
        current()
    }
}
