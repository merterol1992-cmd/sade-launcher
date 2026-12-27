package com.humam.sade

/**
 * Günün Arapçası: günlük hayatta gerçekten söylenebilecek ifadeler, nezaket kalıpları ve hikmetli sözler.
 * Her satır: Arapça | okunuş | anlam | ne zaman söylenir | tür | kelime kelime (sırayla, / ile).
 * Kelime kelime karşılık sayısı Arapçadaki kelime sayısına eşittir (test denetler).
 */
object ArapcaGunluk {
    private const val DATA = """
السَّلَامُ عَلَيْكُمْ|es-Selâmu aleyküm|Selam üzerinize olsun.|Biriyle karşılaşınca|Selamlaşma|selam / üzerinize
وَعَلَيْكُمُ السَّلَامُ|Ve aleykümü's-selâm|Selam sizin de üzerinize olsun.|Selama cevap verirken|Selamlaşma|ve üzerinize / selam
صَبَاحَ الْخَيْرِ|Sabâha'l-hayr|Günaydın (hayırlı sabahlar).|Sabah ilk karşılaşmada|Selamlaşma|sabahı / hayrın
صَبَاحَ النُّورِ|Sabâha'n-nûr|Nurlu sabahlar.|"Sabâha'l-hayr" diyene cevap|Selamlaşma|sabahı / nurun
مَسَاءَ الْخَيْرِ|Mesâe'l-hayr|İyi akşamlar.|Akşam karşılaşınca|Selamlaşma|akşamı / hayrın
كَيْفَ حَالُكَ؟|Keyfe hâlük?|Nasılsın?|Hal hatır sorarken|Selamlaşma|nasıl / halin
بِخَيْرٍ، الْحَمْدُ لِلّٰهِ|Bi-hayr, elhamdülillâh|İyiyim, Allah'a hamdolsun.|"Nasılsın?" sorusuna cevap|Selamlaşma|iyiyim / hamd / Allah'a
مَعَ السَّلَامَةِ|Mea's-selâme|Güle güle, selametle.|Ayrılırken|Selamlaşma|ile / selamet
فِي أَمَانِ اللّٰهِ|Fî emânillâh|Allah'ın emanetinde ol.|Yola çıkana, ayrılırken|Selamlaşma|içinde / emanetinin / Allah'ın
تُصْبِحُ عَلَى خَيْرٍ|Tusbihu alâ hayr|İyi geceler (hayır üzere sabahla).|Yatmadan önce|Selamlaşma|sabahlarsın / üzere / hayır
وَأَنْتَ مِنْ أَهْلِهِ|Ve ente min ehlih|Sen de (hayra layıksın).|"Tusbihu alâ hayr" diyene cevap|Selamlaşma|ve sen / -den / ehlinden
شُكْرًا|Şükran|Teşekkürler.|Teşekkür ederken|Nezaket|teşekkürler
جَزَاكَ اللّٰهُ خَيْرًا|Cezâkellâhu hayran|Allah seni hayırla mükâfatlandırsın.|Teşekkürün en güzeli|Nezaket|seni ödüllendirsin / Allah / hayırla
وَإِيَّاكَ|Ve iyyâk|Seni de.|"Cezâkellâhu hayran" diyene cevap|Nezaket|ve seni de
عَفْوًا|Afven|Rica ederim / Affedersin.|Teşekküre cevap verirken ya da özür dilerken|Nezaket|rica ederim
مِنْ فَضْلِكَ|Min fadlik|Lütfen.|Bir şey isterken|Nezaket|-den / lütfun
تَفَضَّلْ|Tefaddal|Buyur.|İkram ederken, yer verirken|Nezaket|buyur
بَارَكَ اللّٰهُ فِيكَ|Bârekellâhu fîk|Allah sana bereket versin.|Teşekkür ederken ya da birini takdir ederken|Nezaket|bereket versin / Allah / sana
لَا بَأْسَ|Lâ be's|Sorun yok, zararı yok.|Biri özür dileyince ya da hasta ziyaretinde|Nezaket|yok / zarar
أُحِبُّكَ فِي اللّٰهِ|Uhibbüke fillâh|Seni Allah için seviyorum.|Bir kardeşine sevgini söylerken|Nezaket|seni seviyorum / içinde / Allah
أَحَبَّكَ الَّذِي أَحْبَبْتَنِي لَهُ|Ehabbeke'llezî ahbebtenî leh|Beni uğrunda sevdiğin Allah da seni sevsin.|"Uhibbüke fillâh" diyene cevap|Nezaket|sevsin seni / o ki / sevdin beni / onun için
بِسْمِ اللّٰهِ|Bismillâh|Allah'ın adıyla.|Her işe başlarken|Günlük zikir|adıyla / Allah'ın
الْحَمْدُ لِلّٰهِ|Elhamdülillâh|Hamd Allah'a mahsustur.|Bir iş bitince, yemekten sonra|Günlük zikir|hamd / Allah'a
مَا شَاءَ اللّٰهُ|Mâşâallah|Allah dilemiş (ne güzel).|Beğendiğin bir şey görünce|Günlük zikir|ne / diledi / Allah
إِنْ شَاءَ اللّٰهُ|İnşâallah|Allah dilerse.|Gelecekteki bir işten bahsederken|Günlük zikir|eğer / dilerse / Allah
سُبْحَانَ اللّٰهِ|Sübhânallah|Allah her eksiklikten uzaktır.|Hayret edince, güzel bir şey görünce|Günlük zikir|tenzih ederim / Allah'ı
أَسْتَغْفِرُ اللّٰهَ|Estağfirullah|Allah'tan bağışlanma dilerim.|Hata edince, gaflete düşünce|Günlük zikir|bağışlanma dilerim / Allah'tan
يَرْحَمُكَ اللّٰهُ|Yerhamükellâh|Allah sana rahmet etsin.|Hapşırıp "elhamdülillah" diyene|Günlük zikir|rahmet etsin sana / Allah
شَفَاكَ اللّٰهُ|Şefâkellâh|Allah şifa versin.|Hasta birine|Günlük zikir|şifa versin sana / Allah
بِالْهَنَاءِ وَالشِّفَاءِ|Bi'l-henâi ve'ş-şifâ|Afiyet olsun.|Yemekte|Günlük zikir|afiyetle / ve şifayla
عِيدٌ مُبَارَكٌ|Îdun mübârek|Bayramın mübarek olsun.|Bayramda|Günlük zikir|bayram / mübarek
أَنَا جَائِعٌ|Ene câi'|Acıktım.|Evde, yemekten önce|Günlük|ben / aç
أَنَا عَطْشَانُ|Ene atşân|Susadım.|Su isterken|Günlük|ben / susamış
أَنَا مُتْعَبٌ|Ene müt'ab|Yorgunum.|Günün sonunda|Günlük|ben / yorgun
أَنَا مَشْغُولٌ الْآنَ|Ene meşğûlun el-ân|Şu an meşgulüm.|Telefonu bırakıp işe dönerken|Günlük|ben / meşgul / şimdi
مَاذَا تَفْعَلُ؟|Mâzâ tef'al?|Ne yapıyorsun?|Birine ne yaptığını sorarken|Günlük|ne / yapıyorsun
هَيَّا بِنَا|Heyyâ binâ|Haydi gidelim.|Bir yere çıkarken|Günlük|haydi / bizimle
انْتَظِرْ قَلِيلًا|İntezır kalîlen|Biraz bekle.|Birini bekletirken|Günlük|bekle / biraz
لَحْظَةً|Lahzaten|Bir dakika (bir an).|Kısa bir süre isterken|Günlük|bir an
هَلْ أَنْتَ مُسْتَعِدٌّ؟|Hel ente müsteidd?|Hazır mısın?|Bir işe başlamadan önce|Günlük|mı / sen / hazır
أَنَا مُسْتَعِدٌّ|Ene müsteidd|Hazırım.|"Hazır mısın?" sorusuna cevap|Günlük|ben / hazır
أَيْنَ الْمَسْجِدُ؟|Eyne'l-mescid?|Mescit nerede?|Yolda, yolculukta|Mescit|nerede / mescit
حَانَ وَقْتُ الصَّلَاةِ|Hâne vaktu's-salâh|Namaz vakti geldi.|Arkadaşlarını namaza çağırırken|Mescit|geldi / vakti / namazın
قُمْ لِلصَّلَاةِ|Kum li's-salâh|Namaza kalk.|Namaz vaktinde birini uyandırırken|Mescit|kalk / namaz için
تَقَبَّلَ اللّٰهُ|Tekabbelallâh|Allah kabul etsin.|Namazdan, oruçtan sonra|Mescit|kabul etsin / Allah
لَا أَفْهَمُ|Lâ efhem|Anlamıyorum.|Derste anlamayınca|Ders|değil / anlarım
أَعِدْ مِنْ فَضْلِكَ|E'id min fadlik|Lütfen tekrar et.|Bir şeyi yeniden duymak isterken|Ders|tekrar et / -den / lütfun
مَا مَعْنَى هٰذَا؟|Mâ ma'nâ hâzâ?|Bunun anlamı ne?|Yeni bir kelime görünce|Ders|ne / anlamı / bunun
افْتَحِ الْكِتَابَ|İftehi'l-kitâb|Kitabı aç.|Derse başlarken|Ders|aç / kitabı
فَهِمْتُ|Fehimtü|Anladım.|Bir şeyi anlayınca|Ders|anladım
مَنْ جَدَّ وَجَدَ|Men cedde vecede|Çalışan bulur.|Ders çalışırken, emek isteyen işte|Hikmet|kim / çalıştı / buldu
مَنْ صَبَرَ ظَفِرَ|Men sabera zafira|Sabreden zafere ulaşır.|Zorlandığında|Hikmet|kim / sabretti / zafer buldu
الْوَقْتُ كَالسَّيْفِ|El-vaktu ke's-seyf|Vakit kılıç gibidir (sen onu kesmezsen o seni keser).|Vakit boşa giderken|Hikmet|vakit / kılıç gibi
الْعِلْمُ نُورٌ|El-ilmu nûr|İlim nurdur.|İlme teşvik ederken|Hikmet|ilim / nur
خَيْرُ الْأُمُورِ أَوْسَطُهَا|Hayru'l-umûri evsatuhâ|İşlerin hayırlısı orta olanıdır.|Aşırıya kaçan birine|Hikmet|hayırlısı / işlerin / ortası
الصَّدِيقُ وَقْتَ الضِّيقِ|Es-sadîku vakte'd-dîk|Dost darda belli olur.|Zor günde yanında olan için|Hikmet|dost / vaktinde / darlığın
لِكُلِّ مَقَامٍ مَقَالٌ|Li-külli makâmin makâl|Her yerin bir sözü vardır.|Söze dikkat etmek gerekince|Hikmet|her için / makam / söz
الْعَقْلُ السَّلِيمُ فِي الْجِسْمِ السَّلِيمِ|El-aklu's-selîm fi'l-cismi's-selîm|Sağlam kafa sağlam vücutta bulunur.|Spora, uykuya özen gösterirken|Hikmet|akıl / sağlam / içinde / beden / sağlam
الْكَلِمَةُ الطَّيِّبَةُ صَدَقَةٌ|El-kelimetu't-tayyibetu sadaka|Güzel söz sadakadır. — Buhârî, Cihâd 128|Birine güzel bir şey söylerken|Hadis|söz / güzel / sadaka
يَسِّرُوا وَلَا تُعَسِّرُوا|Yessirû ve lâ tuassirû|Kolaylaştırın, zorlaştırmayın. — Buhârî, İlim 11|İş zorlaştığında, öğretirken|Hadis|kolaylaştırın / ve değil / zorlaştırın
الْبِرُّ حُسْنُ الْخُلُقِ|El-birru husnu'l-huluk|İyilik, güzel ahlaktır. — Müslim, Birr 14|Ahlaktan söz ederken|Hadis|iyilik / güzelliği / ahlakın
"""

    private var liste: Pair<String, List<Yol.Arapca>>? = null
    val LIST: List<Yol.Arapca> get() = liste?.takeIf { it.first == Dil.kod }?.second ?: oku().also { liste = Dil.kod to it }
    private fun oku(): List<Yol.Arapca> {
        val satir = DATA.trim().lines().filter { it.isNotBlank() }
        val diger = if (Dil.ceviri) Dil.satirlar(Db.appCtx, "arapca.txt")?.takeIf { it.size == satir.size } else null
        return satir.mapIndexed { i, l ->
            val p = if (diger == null) l.split("|") else listOf(l.substringBefore("|")) + diger[i].split("|")
            Yol.Arapca(p[0], p[1], p[2], p[4], p[3], Kelime.split(p[0]).zip(p[5].split("/").map { it.trim() }))
        }
    }
}
